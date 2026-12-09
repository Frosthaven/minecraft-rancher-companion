package dev.frosthaven.ranchercompanion.ranch;

import dev.frosthaven.ranchercompanion.entity.DrekkiEntity;
import dev.frosthaven.ranchercompanion.entity.DrekkiMenu;
import dev.frosthaven.ranchercompanion.net.LendAct;
import dev.frosthaven.ranchercompanion.ranch.Roster.Entry;
import dev.frosthaven.ranchercompanion.ranch.Roster.Where;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;

/**
 * Lend (spec, Owner decides how far access goes: Lend; 0.11.2): its owner, or a player with Manage on it, lends one drekki
 * to any player online, by name, with no grant needed. It checks out to the borrower and follows them (Roster holder,
 * lent); it stays the owner's. The borrower has Care and Handle on it while it is lent (Access.lendGives), its bag and its
 * barding (Access.borrower), and nothing else: no check in but at its own base, no release, breeding, lending on, job or
 * carrier. It comes home (Keep.goHome: its base hatchery, else its owner) when its owner calls it back (Return home),
 * when a Manage player who lent it ends the loan (Keep.mayEndLoan, Roster.Entry.lender), when the borrower sends it back
 * (Return home on their screen), or when the borrower logs off. An owner who goes offline leaves the loan running. One
 * borrower per drekki; an owner may lend several drekki to different players. From the drekki's screen only: at home, or
 * out with the lender (its owner; a Manage player who has it out by Take out). The borrower stands within 5 blocks of the
 * drekki, in the same world.
 */
public final class Lends {
    private Lends() {}

    /** a drekki screen's deal, from that drekki's open screen */
    public static void apply(ServerPlayer p, LendAct a) {
        if (!(p.containerMenu instanceof DrekkiMenu m) || m.drekki == null || m.drekki.drekkiId() == null || !a.drekki().equals(m.drekki.getUUID())) return;
        Entry e = Ranch.roster(p.server).get(m.drekki.drekkiId());
        if (e == null) return;
        if (a.op() == LendAct.TAKE) { if (Keep.takeOwnership(p, e)) p.closeContainer(); return; }
        if (a.op() == LendAct.LEND && lend(p, e, a.text().trim(), m.drekki)) p.closeContainer();
    }

    /** the borrower stands at most this far from the drekki (Shane, 2026-12-08) */
    public static final double NEAR = 5;

    /** starts a loan of the drekki on the open screen; false (with the reason on the action bar) when it cannot */
    public static boolean lend(ServerPlayer p, Entry e, String name, DrekkiEntity at) {
        ServerPlayer to = name.isEmpty() ? null : p.server.getPlayerList().getPlayerByName(name);
        if (to == null) { Ranch.msg(p, "lend.offline", name); return false; }
        return lend(p, e, to, at);
    }

    /** the same, to a player found, by the drekki in the world (its live entity) */
    public static boolean lend(ServerPlayer p, Entry e, ServerPlayer to) { return lend(p, e, to, Ranch.live(e.id)); }

    /** the loan's checks and the loan; at: the drekki the borrower must stand near */
    public static boolean lend(ServerPlayer p, Entry e, ServerPlayer to, DrekkiEntity at) {
        boolean owner = Access.owner(p, e.owner);
        if (!owner && !Access.may(p, e, Access.Group.MANAGE)) { Ranch.denied(p, e.owner, Access.Group.MANAGE); return false; }
        Component label = Ranch.label(e.save);
        if (to == p) { Ranch.msg(p, "grants.self"); return false; }
        if (to.getUUID().equals(e.owner)) { Ranch.msg(p, "lend.to_owner", to.getGameProfile().getName(), label); return false; }
        Roster r = Ranch.roster(p.server);
        /* out with the lender: its owner's own (no holder), or a Manage player's Take out (not a loan) */
        boolean out = e.where == Where.OUT && (owner ? e.holder == null : p.getUUID().equals(e.holder) && !e.lent);
        if (e.where != Where.HOME && !out) { Ranch.msg(p, "lend.where", label); return false; }
        long now = Roster.now(p.server);
        if (e.where == Where.HOME) {
            if (Mentors.mentoring(p.server, e)) { Ranch.msg(p, "checkout.mentoring", label); return false; }
            if (e.breeding(now)) { Ranch.msg(p, "checkout.breeding", label); return false; }
            if (e.restDays(now) > 0) { Ranch.msg(p, "checkout.resting", label, e.restDays(now)); return false; }
        }
        if (r.out(to.getUUID()) != null) { Ranch.msg(p, "lend.busy", to.getGameProfile().getName()); return false; }
        DrekkiEntity d = Ranch.live(e.id);
        if (at == null || at != d || to.level() != at.level() || to.distanceToSqr(at) > NEAR * NEAR) {
            Ranch.msg(p, "lend.far", to.getGameProfile().getName(), label); return false;
        }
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
        if (!owner) { e.lender = p.getUUID(); r.setDirty(); }  /* a Manage player's loan: they may end it too */
        Follow.bringBack(to);  /* beside the borrower, wherever they are (the recall path) */
        Ranch.msg(p, "lend.done", label, to.getGameProfile().getName());
        if (!owner) Notices.tell(p.server, e.owner, Component.translatable("message.rancher_companion.lend.by", p.getGameProfile().getName(), label, to.getGameProfile().getName()));
        to.sendSystemMessage(Component.translatable("message.rancher_companion.lend.got", label, p.getGameProfile().getName()));
        return true;
    }
}
