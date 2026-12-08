package dev.frosthaven.ranchercompanion.mail;

import dev.frosthaven.ranchercompanion.block.MailboxBlock;
import dev.frosthaven.ranchercompanion.block.MailboxBlockEntity;
import dev.frosthaven.ranchercompanion.entity.DrekkiEntity;
import dev.frosthaven.ranchercompanion.life.Ranks;
import dev.frosthaven.ranchercompanion.ranch.Access;
import dev.frosthaven.ranchercompanion.ranch.ColonyRules;
import dev.frosthaven.ranchercompanion.ranch.Jobs;
import dev.frosthaven.ranchercompanion.ranch.Keep;
import dev.frosthaven.ranchercompanion.ranch.Ranch;
import dev.frosthaven.ranchercompanion.ranch.Roster;
import dev.frosthaven.ranchercompanion.ranch.Roster.Entry;
import dev.frosthaven.ranchercompanion.ranch.Roster.Where;
import dev.frosthaven.ranchercompanion.net.MailRun;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.GlobalPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;

/**
 * A mailbox's courier drekki (spec, Mail): hired at the mailbox by its owner (their own drekki out with them: a Fledgling
 * with a satchel or a Mature with a saddlebag, the colony courier rule), then a WORK record with role {@link #ROLE} and
 * the mailbox as its post, told to stay at a spot beside it. A send it is present for takes it on the trip: the real
 * drekki leaves the world (its record keeps it; nearby players see it run off and poof, MailRun) and comes back at the
 * mailbox when that letter arrives or is recalled. Dismiss (its owner, or Take out on it) or a broken mailbox sends it
 * home to its base hatchery (Jobs.dismiss).
 */
public final class MailCourier {
    private MailCourier() {}

    /** the roster role of a mail courier (after the Create roles and the colony's COURIER 4, GUARD 5) */
    public static final int ROLE = 6;
    /** the hire looks for the drekki within this many blocks of the mailbox */
    public static final int HIRE_REACH = 8;
    /** a courier wandered farther than this from its spot is put back */
    static final double LEASH = 6;
    /** the run off and the run in: this far from the mailbox */
    public static final double RUN = 8;
    /** couriers on their way back in, by roster id: the game time their run ends and they appear at the mailbox */
    private static final Map<UUID, Long> ARRIVING = new HashMap<>();

    /** the mailbox's hired courier's record, or null (a stale id is cleared) */
    public static Entry hired(MailboxBlockEntity be) {
        if (be.getLevel() == null || be.getLevel().getServer() == null || be.courier() == null) return null;
        Entry e = Ranch.roster(be.getLevel().getServer()).get(be.courier());
        if (e != null && e.where == Where.WORK && e.role == ROLE && be.at().equals(e.post)) return e;
        be.setCourier(null);
        return null;
    }

    /** away on a trip: a letter in flight still has it */
    public static boolean away(MinecraftServer s, Entry e) { return MailData.get(s).onTrip(e.id); }

    /** its Speed rank (Ranks: D 0 .. S 4) from its record */
    public static int speed(Entry e) { return Ranks.of(Ranks.valid(e.save.getCompound("Life").getIntArray("ranks")), Ranks.Stat.SPEED); }

    /** why the player may not hire the drekki out with them here, or null when they may (owner only, as a colony hire) */
    public static Component whyNotHire(ServerPlayer p, MailboxBlockEntity be) {
        if (!Access.owner(p, be.owner())) return Component.translatable("screen.rancher_companion.mail.hire_owner");
        if (hired(be) != null) return Component.translatable("screen.rancher_companion.mail.hire_taken");
        Entry e = Ranch.roster(p.server).out(p.getUUID());
        DrekkiEntity d = e == null ? null : Ranch.liveOf(e.id);
        if (e == null || e.where != Where.OUT || !p.getUUID().equals(e.owner) || e.holder != null || d == null)
            return Component.translatable("screen.rancher_companion.mail.hire_none");
        if (d.ghost()) return Component.translatable("screen.rancher_companion.mail.hire_ghost");
        if (d.stage() < 2) return Component.translatable("screen.rancher_companion.mail.hire_pup");
        String bag = ColonyRules.courierBag(d.stage(), d.bag());
        if (bag != null) return Component.translatable("screen.rancher_companion.mail." + (bag.endsWith("saddlebag") ? "hire_saddlebag" : "hire_bag"));
        if (d.level() != be.getLevel() || d.distanceToSqr(Vec3.atCenterOf(be.getBlockPos())) > HIRE_REACH * HIRE_REACH)
            return Component.translatable("screen.rancher_companion.mail.hire_far", HIRE_REACH);
        return null;
    }

    /** Hire: the drekki out with the owner becomes this mailbox's courier */
    public static void hire(ServerPlayer p, MailboxBlockEntity be) {
        Component why = whyNotHire(p, be);
        if (why != null) { p.displayClientMessage(why, true); return; }
        Entry e = Ranch.roster(p.server).out(p.getUUID());
        DrekkiEntity d = Ranch.liveOf(e.id);
        MailData.get(p.server).endTrips(e.id);  /* an old trip of this drekki (called home mid-trip) is over */
        ARRIVING.remove(e.id);
        Jobs.employMail(d, be.at(), spot(be));
        be.setCourier(e.id);
        Ranch.say(p, "mail.hired", Ranch.label(e.save));
    }

    /** why the player may not dismiss the courier, or null: its owner, or Take out on it (a call back) */
    public static Component whyNotDismiss(ServerPlayer p, MailboxBlockEntity be) {
        Entry e = hired(be);
        if (e == null) return Component.translatable("screen.rancher_companion.mail.no_courier");
        return Keep.takeOut(p, e) ? null : Component.translatable("screen.rancher_companion.mail.dismiss_who");
    }

    public static void dismiss(ServerPlayer p, MailboxBlockEntity be) {
        Component why = whyNotDismiss(p, be);
        if (why != null) { p.displayClientMessage(why, true); return; }
        release(be, Component.translatable("message.rancher_companion.mail.dismissed", Ranch.label(hired(be).save)));
    }

    /** the job ends (Dismiss, the mailbox broken): home to its hatchery; a trip under way still delivers (the letter carries
     *  its look) */
    public static void release(MailboxBlockEntity be, Component why) {
        Entry e = hired(be);
        be.setCourier(null);
        if (e == null) return;
        ARRIVING.remove(e.id);
        MailData.get(be.getLevel().getServer()).endTrips(e.id);  /* home at once; its letters still arrive on their timers */
        Jobs.dismiss(be.getLevel().getServer(), e, why);
    }

    /** where it stays: the free side of the mailbox, its front first */
    static BlockPos spot(MailboxBlockEntity be) {
        Direction f = be.getBlockState().getValue(MailboxBlock.FACING);
        for (Direction d : new Direction[]{f, f.getClockWise(), f.getCounterClockWise(), f.getOpposite()}) {
            BlockPos at = be.getBlockPos().relative(d);
            if (free(be.getLevel(), at)) return at;
        }
        return be.getBlockPos().relative(f);
    }

    private static boolean free(net.minecraft.world.level.Level l, BlockPos at) {
        if (!l.isLoaded(at) || !l.isLoaded(at.below()) || !l.isLoaded(at.above())) return false;  /* mail never loads a chunk */
        return l.getBlockState(at).getCollisionShape(l, at).isEmpty() && l.getBlockState(at.above()).getCollisionShape(l, at.above()).isEmpty()
            && !l.getBlockState(at.below()).getCollisionShape(l, at.below()).isEmpty();
    }

    /** the direction of the run off and the run in: of the four, the one with the most free blocks out to RUN, the front first */
    static Direction runWay(MailboxBlockEntity be) {
        Direction f = be.getBlockState().getValue(MailboxBlock.FACING), best = f;
        int most = -1;
        for (Direction d : new Direction[]{f, f.getClockWise(), f.getCounterClockWise(), f.getOpposite()}) {
            int n = 0;
            for (int i = 1; i <= RUN; i++) { if (!free(be.getLevel(), be.getBlockPos().relative(d, i))) break; n++; }
            if (n > most) { most = n; best = d; }
        }
        return best;
    }

    /**
     * A letter leaves: it records the courier's look and name as they are now; a courier at the mailbox takes the trip
     * (out of the world, the run off shown to players near), one already away does not (no limit on letters at once).
     */
    static void depart(MailboxBlockEntity be, Entry e, Letter l) {
        MinecraftServer s = be.getLevel().getServer();
        DrekkiEntity d = Ranch.liveOf(e.id);
        if (d != null) Ranch.touch(d);
        l.courier = MailLook.of(s, e.save);
        if (away(s, e) || ARRIVING.containsKey(e.id)) return;
        MailData.get(s).startTrip(e.id, l);
        if (d == null) return;
        Vec3 from = d.position();
        Direction way = runWay(be);
        Ranch.roster(s).snapshot(e, saveOf(d));
        d.discard();
        MailRun.send((ServerLevel) be.getLevel(), MailRun.OFF, MailLook.forRun(l.courier), from, way, RUN);
    }

    private static net.minecraft.nbt.CompoundTag saveOf(DrekkiEntity d) { net.minecraft.nbt.CompoundTag t = new net.minecraft.nbt.CompoundTag(); d.saveWithoutId(t); return t; }

    /** its trip is over (the letter arrived or was recalled): it runs back in to its mailbox, if it still works there */
    static void back(MinecraftServer s, UUID id) {
        Entry e = Ranch.roster(s).get(id);
        if (e == null || e.where != Where.WORK || e.role != ROLE || e.post == null || away(s, e)) return;
        ServerLevel level = s.getLevel(e.post.dimension());
        if (level == null || !level.isLoaded(e.post.pos()) || !(level.getBlockEntity(e.post.pos()) instanceof MailboxBlockEntity be)) return;  /* upkeep puts it there once loaded */
        Direction way = runWay(be);
        Vec3 to = Vec3.atBottomCenterOf(e.stay != null ? e.stay.pos() : be.getBlockPos().relative(way));
        MailRun.send(level, MailRun.IN, MailLook.forRun(MailLook.of(s, e.save)), to, way, RUN);
        ARRIVING.put(id, level.getGameTime() + MailRun.legTicks(e.save.getInt("Stage"), RUN));
    }

    /** once a second per loaded mailbox: a courier not away is in the world at its spot (after its run in), and stays near */
    public static void upkeep(MailboxBlockEntity be) {
        Entry e = hired(be);
        if (e == null) return;
        ServerLevel level = (ServerLevel) be.getLevel();
        MinecraftServer s = level.getServer();
        Long in = ARRIVING.get(e.id);
        if (in != null && level.getGameTime() < in) return;
        ARRIVING.remove(e.id);
        if (away(s, e)) return;
        DrekkiEntity d = Ranch.liveOf(e.id);
        BlockPos at = e.stay != null && e.stay.dimension().equals(level.dimension()) ? e.stay.pos() : spot(be);
        if (d == null) {
            if (!level.isLoaded(at)) return;
            Ranch.placeAt(level, e, at);
            return;
        }
        if (d.level() == level && d.distanceToSqr(Vec3.atBottomCenterOf(at)) > LEASH * LEASH) d.teleportTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5);
    }

    /** a letter arrived: the courier that carried it (its look as it left) runs in to this mailbox, waits and runs off */
    static void visit(MailboxBlockEntity be, net.minecraft.nbt.CompoundTag look) {
        Direction way = runWay(be);
        MailRun.send((ServerLevel) be.getLevel(), MailRun.VISIT, MailLook.forRun(look), Vec3.atBottomCenterOf(be.getBlockPos().relative(way)), way, RUN);
    }

    /** tests: forget the run-in waits */
    public static void clearForTest() { ARRIVING.clear(); }

    /** where it eats (spec, Mail: the linked hatchery's troughs, from where it sits), or null: the mailbox's link */
    public static GlobalPos mealPlace(MinecraftServer s, Entry e) {
        if (e.post == null) return null;
        ServerLevel level = s.getLevel(e.post.dimension());
        return level != null && level.isLoaded(e.post.pos()) && level.getBlockEntity(e.post.pos()) instanceof MailboxBlockEntity be ? be.link() : null;
    }

    static Roster roster(MinecraftServer s) { return Ranch.roster(s); }
}
