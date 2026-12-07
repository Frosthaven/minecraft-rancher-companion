package dev.frosthaven.ranchercompanion.ranch;

import dev.frosthaven.ranchercompanion.entity.DrekkiEntity;
import dev.frosthaven.ranchercompanion.entity.DrekkiMenu;
import dev.frosthaven.ranchercompanion.net.LendAct;
import dev.frosthaven.ranchercompanion.ranch.Roster.Entry;
import dev.frosthaven.ranchercompanion.ranch.Roster.Where;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;

/**
 * Lend (spec, Owner decides how far access goes: Lend): its owner lends one drekki to any player online, by name, with
 * no grant needed. It checks out to the borrower and follows them (Roster holder, lent); it stays the owner's. The
 * borrower has Care and Handle on it while it is lent (Access.lendGives) and nothing else: no check in but at its own
 * base, no release, breeding, lending on, job or carrier. It comes home (Keep.goHome: its base hatchery, else its
 * owner) when its owner calls it back (Return home), when the borrower sends it back (Return home on their screen), or
 * when the borrower logs off. An owner who goes offline leaves the loan running. One borrower per drekki; an owner may
 * lend several drekki to different players. From the hatchery (a drekki at home) or out with its owner.
 */
public final class Lends {
    private Lends() {}

    /** a drekki screen's deal, from that drekki's open screen */
    public static void apply(ServerPlayer p, LendAct a) {
        if (!(p.containerMenu instanceof DrekkiMenu m) || m.drekki == null || m.drekki.drekkiId() == null || !a.drekki().equals(m.drekki.getUUID())) return;
        Entry e = Ranch.roster(p.server).get(m.drekki.drekkiId());
        if (e == null) return;
        if (a.op() == LendAct.TAKE) { if (Keep.takeOwnership(p, e)) p.closeContainer(); return; }
        if (a.op() == LendAct.LEND && lend(p, e, a.text().trim())) p.closeContainer();
    }

    /** starts a loan; false (with the reason on the action bar) when it cannot */
    public static boolean lend(ServerPlayer p, Entry e, String name) {
        ServerPlayer to = name.isEmpty() ? null : p.server.getPlayerList().getPlayerByName(name);
        if (to == null) { Ranch.msg(p, "lend.offline", name); return false; }
        return lend(p, e, to);
    }

    /** the same, to a player found */
    public static boolean lend(ServerPlayer p, Entry e, ServerPlayer to) {
        if (!Access.owner(p, e.owner)) { Ranch.msg(p, "lend.owner_only", GrantEdits.name(p.server, e.owner)); return false; }
        Component label = Ranch.label(e.save);
        if (to == p) { Ranch.msg(p, "grants.self"); return false; }
        Roster r = Ranch.roster(p.server);
        boolean out = e.where == Where.OUT && e.holder == null;
        if (e.where != Where.HOME && !out) { Ranch.msg(p, "lend.where", label); return false; }
        long now = Roster.now(p.server);
        if (e.where == Where.HOME) {
            if (Mentors.mentoring(p.server, e)) { Ranch.msg(p, "checkout.mentoring", label); return false; }
            if (e.breeding(now)) { Ranch.msg(p, "checkout.breeding", label); return false; }
            if (e.restDays(now) > 0) { Ranch.msg(p, "checkout.resting", label, e.restDays(now)); return false; }
        }
        if (r.out(to.getUUID()) != null) { Ranch.msg(p, "lend.busy", to.getGameProfile().getName()); return false; }
        DrekkiEntity d = Ranch.live(e.id);
        if (d != null) {
            if (d.isPassenger()) d.stopRiding();
            d.ejectPassengers();
            r.snapshot(e, Ranch.save(d));
            d.discard();
        }
        Follow.STAYS.remove(p.getUUID());
        Follow.ARRIVALS.remove(p.getUUID());
        dev.frosthaven.ranchercompanion.trail.TrailWalks.get(p.server).end(e.id);
        r.move(e, Where.OUT, null);
        r.hold(e, to.getUUID(), true);
        Follow.bringBack(to);  /* beside the borrower, wherever they are (the recall path) */
        Ranch.msg(p, "lend.done", label, to.getGameProfile().getName());
        to.sendSystemMessage(Component.translatable("message.rancher_companion.lend.got", label, p.getGameProfile().getName()));
        return true;
    }
}
