package dev.frosthaven.ranchercompanion.ranch;

import dev.frosthaven.ranchercompanion.block.HatcheryBlockEntity;
import dev.frosthaven.ranchercompanion.entity.DrekkiEntity;
import dev.frosthaven.ranchercompanion.ranch.Roster.Entry;
import dev.frosthaven.ranchercompanion.ranch.Roster.Where;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;

/**
 * A drekki at a job (spec, Go here: Employed; MineColonies jobs): a Create seat or a colony hut. Off the player it was out
 * with, on its seat or at its hut, back home when the job ends. Split from Ranch (Owner decides how far access goes).
 */
public final class Jobs {
    private Jobs() {}

    /** sat on a Create job seat (spec, Go here: Employed): no longer with its owner, who may take out another; it
     *  stays in the world while they are offline, and the hatchery screen recalls it */
    public static void employ(DrekkiEntity d, int role) {
        Roster r = Ranch.roster(d.getServer());
        Entry out = d.keeper() == null ? null : r.out(d.keeper());
        if (out == null || !out.id.equals(d.drekkiId()) || out.where != Where.OUT) { Follow.stayHere(d); return; }
        /* out with a borrower, or a holder without Owner rights: it sits there but takes no job (a job keeps it away from
           its owner's reach; spec, Owner decides how far access goes) */
        if (out.holder != null && (out.lent || !Keep.ownerRights(d.getServer(), out.holder, out))) { Follow.stayHere(d); return; }
        r.move(out, Where.WORK, null);
        out.role = role;
        r.stay(out, Roster.at(d.level(), d.blockPosition()));
        Follow.STAYS.remove(d.keeper());
        d.setStaying(true);
        d.setJob(role);
        /* at work it fights nothing: Passive, and its stance stays so until it is recalled (DrekkiMenu) */
        d.setStance(dev.frosthaven.ranchercompanion.life.Life.Stance.PASSIVE);
        Ranch.touch(d);
    }

    /** hired into a colony job (MineColonies compat: the checks are done): off its owner, at the hut, its job's goals
     *  move it from now on. Its stance stays its own (a guard fights) */
    public static void employColony(DrekkiEntity d, int role, int colony, GlobalPos post) {
        Roster r = Ranch.roster(d.getServer());
        Entry e = d.drekkiId() == null ? null : r.get(d.drekkiId());
        if (e == null || e.where != Where.OUT) return;
        if (d.isPassenger()) d.stopRiding();
        r.move(e, Where.WORK, null);
        e.role = role; e.colony = colony; e.post = post; e.hiredAt = Roster.now(d.getServer());
        Follow.STAYS.remove(d.keeper());
        d.goHere = null;
        d.setJob(role);
        d.setColonyWork();
        Ranch.touch(d);
        ColonyRules.onChanged.accept(e);
    }

    /** hired as a mail courier (spec, Mail; the checks are done: its owner's own, out with them): off its owner, told to
     *  stay at its spot by the mailbox (it sits there), Passive, its job synced (the roster's "Mail courier") */
    public static void employMail(DrekkiEntity d, GlobalPos post, BlockPos spot) {
        Roster r = Ranch.roster(d.getServer());
        Entry e = d.drekkiId() == null ? null : r.get(d.drekkiId());
        if (e == null || e.where != Where.OUT) return;
        if (d.isPassenger()) d.stopRiding();
        if (d.isVehicle()) d.ejectPassengers();
        r.move(e, Where.WORK, null);
        e.role = dev.frosthaven.ranchercompanion.mail.MailCourier.ROLE; e.post = post; e.hiredAt = Roster.now(d.getServer());
        r.stay(e, GlobalPos.of(d.level().dimension(), spot));
        Follow.STAYS.remove(d.keeper());
        d.goHere = null;
        d.teleportTo(spot.getX() + 0.5, spot.getY(), spot.getZ() + 0.5);
        d.setStaying(true);
        d.setJob(e.role);
        d.setStance(dev.frosthaven.ranchercompanion.life.Life.Stance.PASSIVE);
        Ranch.touch(d);
    }

    /** once a second for a drekki at a colony job: never a passenger (a boat or cart picks mobs up); the compat does the rest */
    public static void colonyTick(DrekkiEntity d) {
        if (d.tickCount % 20 != 0 || d.drekkiId() == null) return;
        Entry e = Ranch.roster(d.getServer()).get(d.drekkiId());
        if (e == null || e.where != Where.WORK || !ColonyRules.colonyRole(e.role)) { d.setStaying(false); return; }
        if (d.isPassenger()) d.stopRiding();
        ColonyRules.onWork.accept(d);
    }

    /** once a second for a staying drekki. On a seat that moves (a train) its spot moves with it, so a chunk loading it
     *  on the way keeps it. Employed and off its seat for 2 seconds (the train taken apart, the seat broken): it goes
     *  home to its hatchery, or to No hatchery without one */
    public static void workTick(DrekkiEntity d) {
        if (d.tickCount % 20 != 0 || d.drekkiId() == null) return;
        Roster r = Ranch.roster(d.getServer());
        Entry e = r.get(d.drekkiId());
        if (e == null || e.stay == null) return;
        if (e.where == Where.WORK && e.role == dev.frosthaven.ranchercompanion.mail.MailCourier.ROLE) return;  /* a mail courier: its mailbox keeps it (MailCourier.upkeep) */
        if (e.where == Where.WORK && !d.isPassenger()) {
            if (Seats.get().reseat(d)) { d.offJob = 0; return; }  /* dropped at a portal: back on its train seat */
            if ((d.offJob += 20) < 40) return;
            r.snapshot(e, Ranch.save(d));
            d.discard();
            r.move(e, e.base != null ? Where.HOME : Where.NONE, e.base);  /* its hatchery puts it back (syncHatchery) */
            ServerPlayer p = d.getServer().getPlayerList().getPlayer(e.owner);
            if (p != null) Ranch.msg(p, "gohere.job_ended", Ranch.label(e.save));
            return;
        }
        d.offJob = 0;
        if (e.where == Where.WORK) {
            Seats.get().seated(d);
            java.util.UUID w = Seats.get().workplace(d);
            if (w != null && !w.equals(e.workplace)) { e.workplace = w; r.setDirty(); }
        }
        if (d.isPassenger() && (!e.stay.dimension().equals(d.level().dimension()) || e.stay.pos().distSqr(d.blockPosition()) > 4 * 4))
            r.stay(e, Roster.at(d.level(), d.blockPosition()));
    }

    /** employed in a Create role (Where.WORK) */
    public static boolean employed(DrekkiEntity d) {
        Entry e = d.drekkiId() == null || d.getServer() == null ? null : Ranch.roster(d.getServer()).get(d.drekkiId());
        return e != null && e.where == Where.WORK;
    }


    /** the drekki screen's Recall from job (spec, Go here: Employed): off its seat, checked out with its owner again and
     *  following; when they have another drekki out, home to its hatchery instead */
    public static void recallFromJob(ServerPlayer p, DrekkiEntity d) {
        Roster r = Ranch.roster(p.server);
        Entry e = d.drekkiId() == null ? null : r.get(d.drekkiId());
        if (e == null || e.where != Where.WORK) return;
        if (e.role == dev.frosthaven.ranchercompanion.mail.MailCourier.ROLE) { Ranch.msg(p, "mail.courier_busy", Ranch.label(e.save)); return; }  /* tied to its mailbox: Dismiss there */
        if (!Keep.takeOut(p, e)) { Ranch.denied(p, e.owner, Access.Group.TAKE_OUT); return; }  /* a call back: its owner or Take out */
        if (!ColonyRules.colonyRole(e.role)) Seats.get().returnTools(p, e.workplace != null ? e.workplace : Seats.get().workplace(d), d.getUUID());
        if (d.isPassenger()) d.stopRiding();
        d.setJob(0);
        d.goHere = null;
        if (r.out(p.getUUID()) != null) {  /* the player has another out: home to its hatchery (syncHatchery puts it there) */
            r.snapshot(e, Ranch.save(d));
            d.discard();
            r.move(e, e.base != null ? Where.HOME : Where.NONE, e.base);
            Ranch.msg(p, e.base != null ? "gohere.recall_home" : "gohere.recall_none", Ranch.label(e.save));
            return;
        }
        r.move(e, Where.OUT, null);  /* with the player again (its owner, or the grantee as holder); the move clears the stay spot */
        Keep.hold(p.server, e, p.getUUID(), false);
        d.setStaying(false);
        Ranch.msg(p, "stay.off", Ranch.label(e.save));
    }

    /** a colony job ends without a player (the hut removed, the colony deleted, the hiring rank lost, the colony limit or
     *  the eye rule): home to its hatchery when it has room, else to No hatchery; works on a drekki that is not loaded
     *  (as data). Its owner hears why (Notices: now, or at their next login). Returns false for a drekki not in a colony job */
    public static boolean dismissFromColony(MinecraftServer s, Entry e, Component why) {
        if (e == null || e.where != Where.WORK || !ColonyRules.colonyRole(e.role)) return false;
        dismiss(s, e, why);
        return true;
    }

    /** any job ends without a player's call back (a colony job's end, a mail courier's mailbox broken or its Dismiss): home to
     *  its hatchery when it has room, else to No hatchery, as data when it is not loaded; its owner hears why (Notices) */
    public static void dismiss(MinecraftServer s, Entry e, Component why) {
        if (e == null || e.where != Where.WORK) return;
        Roster r = Ranch.roster(s);
        GlobalPos to = e.base != null && r.at(e.base).size() < HatcheryBlockEntity.CAP ? e.base : null;
        DrekkiEntity d = Ranch.live(e.id);
        if (d != null) {
            if (d.isPassenger()) d.stopRiding();
            d.setJob(0); d.goHere = null;
            r.snapshot(e, Ranch.save(d));
            Ranch.poof((ServerLevel) d.level(), d.getX(), d.getY(), d.getZ());
            d.discard();
        }
        r.move(e, to != null ? Where.HOME : Where.NONE, to);
        Component where = to != null ? Component.translatable("message.rancher_companion.colony.home", Ranch.label(e.save), Sites.hatcheryName(s, to))
            : Component.translatable("message.rancher_companion.colony.none", Ranch.label(e.save));
        Notices.tell(s, e.owner, why.copy().append(" ").append(where));
    }

}
