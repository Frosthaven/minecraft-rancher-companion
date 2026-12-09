package dev.frosthaven.ranchercompanion.ranch;

import dev.frosthaven.ranchercompanion.block.HatcheryBlockEntity;
import dev.frosthaven.ranchercompanion.entity.DrekkiEntity;
import dev.frosthaven.ranchercompanion.ranch.Roster.Entry;
import dev.frosthaven.ranchercompanion.ranch.Roster.Where;
import java.util.List;
import java.util.UUID;
import net.minecraft.core.GlobalPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

/**
 * Who may keep a drekki, and where a drekki out with someone else may go (spec, Owner decides how far access goes). The
 * invariant: nobody keeps, releases, moves away or takes ownership of a drekki without the Owner rights group or being
 * its owner.
 * <ul>
 * <li>Take out (a grantee) or a Lend (a borrower) puts the drekki OUT with its holder (Roster.Entry.holder); it stays its
 *     owner's. Without Owner rights it is checked in only at a hatchery of its owner, at its own base, or at a shared
 *     stable its owner uses; a borrower only at its own base.</li>
 * <li>It comes home when such a holder logs off, or when the holder's Take out ends (the grant changed, a rank lost):
 *     to its base hatchery, else to its owner (online, with nothing out), else to No hatchery.</li>
 * <li>Owner rights: release, file it at any hatchery (the grantee's own too), take ownership; a holder with Owner rights
 *     keeps it over a logout as an owner does.</li>
 * </ul>
 */
public final class Keep {
    private Keep() {}

    /** check out, call back, carriers: its owner or Take out on it */
    public static boolean takeOut(Player p, Entry e) { return e != null && (Access.owner(p, e.owner) || Access.may(p, e, Access.Group.TAKE_OUT)); }

    /** ends a loan (calls a lent drekki home): its owner, or the player with Manage who lent it while they keep Manage */
    public static boolean mayEndLoan(Player p, Entry e) {
        return e != null && (Access.owner(p, e.owner) || p.getUUID().equals(e.lender) && Access.may(p, e, Access.Group.MANAGE));
    }

    /** release, move anywhere, take ownership: its owner or Owner rights on it */
    public static boolean ownerRights(Player p, Entry e) { return e != null && (Access.owner(p, e.owner) || Access.may(p, e, Access.Group.OWNER)); }

    /** the same for a player who may be offline */
    public static boolean ownerRights(MinecraftServer s, UUID player, Entry e) {
        return player != null && (player.equals(e.owner) || Access.may(s, player, e.owner, Access.place(e), Access.Group.OWNER, Access.DREKKI));
    }

    static boolean takeOut(MinecraftServer s, UUID player, Entry e) {
        return player != null && (player.equals(e.owner) || Access.may(s, player, e.owner, Access.place(e), Access.Group.TAKE_OUT, Access.DREKKI));
    }

    /** the owner keeps drekki at this shared stable (owns it, or has drekki filed there) */
    static boolean uses(MinecraftServer s, UUID owner, GlobalPos stable) {
        Hatcheries.Site site = Hatcheries.get(s).get(stable);
        if (site != null && owner.equals(site.owner)) return true;
        for (Entry o : Ranch.roster(s).of(owner)) if (stable.equals(o.home) || stable.equals(o.base)) return true;
        return false;
    }

    /** its base counts as its home for a holder without Owner rights only when the base is its owner's hatchery or a
     *  shared stable: a base at the grantee's own hatchery (filed there with Owner rights once) is not its owner's home */
    static boolean ownBase(MinecraftServer s, Entry e) {
        if (e.base == null) return false;
        if (Stables.shared.test(e.base)) return true;
        Hatcheries.Site site = Hatcheries.get(s).get(e.base);
        return site != null && e.owner.equals(site.owner);
    }

    /** where a drekki coming home goes: its own base (ownBase) with room, else one of its owner's hatcheries with room */
    static GlobalPos homeFor(MinecraftServer s, Entry e) {
        Roster r = Ranch.roster(s);
        if (ownBase(s, e) && r.at(e.base).size() < HatcheryBlockEntity.CAP) return e.base;
        for (Hatcheries.Site site : Hatcheries.get(s).all())
            if (e.owner.equals(site.owner) && !Stables.shared.test(site.pos) && r.at(site.pos).size() < HatcheryBlockEntity.CAP) return site.pos;
        return null;
    }

    /**
     * May this player file this drekki at this hatchery (check in, recall, transfer)? The drekki's side: its owner or Owner
     * rights anywhere; a borrower only at its base; Take out or Manage at its owner's hatcheries, its base, or a shared
     * stable its owner uses. The hatchery's side: the player's own, the drekki owner's own, or a shared stable where the
     * player has Manage by tier.
     */
    public static boolean mayFile(ServerPlayer p, Entry e, GlobalPos dest, UUID destOwner) {
        MinecraftServer s = p.server;
        boolean shared = Stables.shared.test(dest);
        boolean drekkiSide;
        if (ownerRights(p, e)) drekkiSide = true;
        else if (e.lent && p.getUUID().equals(e.holder)) drekkiSide = dest.equals(e.base) && ownBase(s, e);
        else if (takeOut(p, e) || Access.may(p, e, Access.Group.MANAGE))
            drekkiSide = e.owner.equals(destOwner) || dest.equals(e.base) && ownBase(s, e) || shared && uses(s, e.owner, dest);
        else drekkiSide = false;
        if (!drekkiSide) return false;
        if (destOwner == null || p.getUUID().equals(destOwner) || e.owner.equals(destOwner) && !shared) return true;
        return shared && (e.livesAt(dest) || Access.may(s, p.getUUID(), destOwner, dest, Access.Group.MANAGE, Access.HATCHERY));
    }

    /** the action bar's refusal for mayFile */
    static void refuse(ServerPlayer p, Entry e) {
        Ranch.msg(p, "keep.not_here", Ranch.label(e.save), GrantEdits.name(p.server, e.owner));
    }

    /** a live drekki shows who it is out with (DrekkiEntity's deal: the screens, its follow goal) */
    public static void bindDeal(MinecraftServer s, DrekkiEntity d, Entry e) {
        if (d == null) return;
        boolean held = e.holder != null && (e.where == Where.OUT || e.where == Where.CARRIED);
        d.setDeal(held ? e.holder : null, held && e.lent, held ? GrantEdits.name(s, e.holder) : "", held ? GrantEdits.name(s, e.owner) : "");
    }

    /** out with this holder (null: with its owner), its live entity told */
    static void hold(MinecraftServer s, Entry e, UUID holder, boolean lent) {
        Ranch.roster(s).hold(e, holder, lent);
        bindDeal(s, Ranch.live(e.id), e);
    }

    /** a holder whose rights end (logout, grant gone, loan ended): the drekki comes home (see the class comment) */
    public static void goHome(MinecraftServer s, Entry e, String why) {
        if (e.holder == null || e.where != Where.OUT && e.where != Where.CARRIED) return;
        Roster r = Ranch.roster(s);
        UUID holder = e.holder;
        ServerPlayer hp = s.getPlayerList().getPlayer(holder);
        if (e.where == Where.CARRIED && hp != null) { ItemStack c = Carriers.carrierOf(hp, e); if (c != null) Carriers.clearCarrier(c); }
        DrekkiEntity d = Ranch.live(e.id);
        if (d != null) {
            if (d.isPassenger()) d.stopRiding();
            d.ejectPassengers();
            r.snapshot(e, Ranch.save(d));
            Ranch.poof((ServerLevel) d.level(), d.getX(), d.getY(), d.getZ());
            d.discard();
        }
        Follow.STAYS.remove(holder);
        Follow.ARRIVALS.remove(holder);
        ServerPlayer op = s.getPlayerList().getPlayer(e.owner);
        Component name = Ranch.label(e.save);
        Component where;
        GlobalPos to = ownBase(s, e) && r.at(e.base).size() < HatcheryBlockEntity.CAP ? e.base : null;
        if (to != null) { r.move(e, Where.HOME, to); where = Sites.hatcheryName(s, to); }
        else if (op != null && r.out(e.owner) == null) { r.move(e, Where.OUT, null); r.hold(e, null, false); Follow.bringBack(op); where = Component.literal(op.getGameProfile().getName()); }
        else if ((to = homeFor(s, e)) != null) { r.move(e, Where.HOME, to); where = Sites.hatcheryName(s, to); }
        else { r.move(e, Where.NONE, null); where = Component.translatable("screen.rancher_companion.where.none"); }
        if (hp != null && !hp.hasDisconnected()) hp.sendSystemMessage(Component.translatable("message.rancher_companion.keep." + why, name, where));
        Notices.tell(s, e.owner, Component.translatable("message.rancher_companion.keep.home", name, GrantEdits.name(s, holder), where));
    }

    /** a holder logs off: a borrowed drekki, or one taken out without Owner rights, comes home (true); one with Owner
     *  rights leaves with them, as an owner's does (false) */
    public static boolean onLogout(ServerPlayer p) {
        Entry out = Ranch.roster(p.server).out(p.getUUID());
        if (out == null || out.holder == null || !out.holder.equals(p.getUUID())) return false;
        if (!out.lent && ownerRights(p.server, p.getUUID(), out)) return false;
        goHome(p.server, out, "logged_off");
        return true;
    }

    /** once a second and after each permission edit: a holder whose Take out ended (and who has no Owner rights) loses it */
    public static void recheck(MinecraftServer s) {
        for (Entry e : List.copyOf(Ranch.roster(s).held())) {
            if (e.lent) continue;  /* a loan ends by its owner, its Manage lender, its borrower or a logout */
            if (!takeOut(s, e.holder, e) && !ownerRights(s, e.holder, e)) goHome(s, e, "grant_gone");
        }
    }

    /**
     * The owner calls home a drekki that is out with someone else (a loan or a Take out), from a hatchery's roster; a
     * grantee with Take out may too when it is not lent, and the Manage player who lent it when it is (mayEndLoan). It goes home as at its holder's logout (goHome). False: not a
     * drekki out with someone other than this player.
     */
    public static boolean callBack(ServerPlayer p, Entry e) {
        if (e == null || e.holder == null || p.getUUID().equals(e.holder) || e.where != Where.OUT && e.where != Where.CARRIED) return false;
        if (e.lent ? !mayEndLoan(p, e) : !takeOut(p, e)) { Ranch.denied(p, e.owner, e.lent ? Access.Group.MANAGE : Access.Group.TAKE_OUT); return true; }
        goHome(p.server, e, "called_back");
        if (!Access.owner(p, e.owner)) Ranch.msg(p, "keep.called", Ranch.label(e.save));
        return true;
    }

    /**
     * At the server's start: a loan, or a hold without Owner rights, saved while its holder was online (a crash or a kill
     * sent no logout) ends, as the logout would have (review 3b, finding 6). Holders are all offline at a start.
     */
    public static void endOrphanHolds(MinecraftServer s) {
        for (Entry e : List.copyOf(Ranch.roster(s).held()))
            if (s.getPlayerList().getPlayer(e.holder) == null && (e.lent || !ownerRights(s, e.holder, e))) goHome(s, e, "logged_off");
    }

    /** Take ownership (Owner rights): the drekki becomes the player's in every respect and comes OUT with them (it leaves
     *  the old owner's hatchery and frees its room; review 3b, finding 10). Not while it breeds, mentors, works, is out
     *  with someone else (its owner included), or while the taker has another drekki out */
    public static boolean takeOwnership(ServerPlayer p, Entry e) {
        if (e == null || Access.owner(p, e.owner)) return false;
        if (!Access.may(p, e, Access.Group.OWNER)) { Ranch.denied(p, e.owner, Access.Group.OWNER); return false; }
        Component name = Ranch.label(e.save);
        long now = Roster.now(p.server);
        if (e.breeding(now)) { Ranch.msg(p, "checkout.breeding", name); return false; }
        if (Mentors.mentoring(p.server, e)) { Ranch.msg(p, "checkout.mentoring", name); return false; }
        if (e.where == Where.WORK || e.where == Where.TOMB) { Ranch.msg(p, "own.busy", name); return false; }
        if ((e.where == Where.OUT || e.where == Where.CARRIED) && !p.getUUID().equals(e.holder)) { Ranch.msg(p, "own.out", name, GrantEdits.name(p.server, e.keeper())); return false; }
        Roster r = Ranch.roster(p.server);
        boolean withTaker = (e.where == Where.OUT || e.where == Where.CARRIED) && p.getUUID().equals(e.holder);
        Entry other = r.out(p.getUUID());
        if (!withTaker && other != null && other != e) { Ranch.msg(p, "own.has_out", name, Ranch.label(other.save)); return false; }
        UUID old = e.owner;
        r.setOwner(e, p.getUUID());
        if (withTaker) r.hold(e, null, false);
        else {  /* from its hatchery (or No hatchery) out to the taker, as a check out */
            DrekkiEntity d = Ranch.live(e.id);
            if (d != null) {
                r.snapshot(e, Ranch.save(d));
                Ranch.poof((ServerLevel) d.level(), d.getX(), d.getY(), d.getZ());
                d.discard();
            }
            r.move(e, Where.OUT, null);
            r.hold(e, null, false);
            Follow.bringBack(p);
        }
        DrekkiEntity d = Ranch.live(e.id);
        if (d != null) { d.bind(p.getUUID(), e.id, d.home()); bindDeal(p.server, d, e); Ranch.touch(d); }
        Ranch.msg(p, "own.done", name);
        Notices.tell(p.server, old, Component.translatable("message.rancher_companion.own.taken", name, p.getGameProfile().getName()));
        return true;
    }

    /** a carrier on this drekki: the player it is out with, who may take it out (not a borrower) */
    public static boolean mayCarry(Player p, DrekkiEntity d) {
        if (p.level().isClientSide) return p.getUUID().equals(d.keeper()) && !d.lent();
        Entry e = d.drekkiId() == null || p.getServer() == null ? null : Ranch.roster(p.getServer()).get(d.drekkiId());
        return e != null && e.where == Where.OUT && p.getUUID().equals(e.keeper()) && !e.lent && takeOut(p, e);
    }
}
