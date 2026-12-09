package dev.frosthaven.ranchercompanion.mail;

import dev.frosthaven.ranchercompanion.block.DrekkiBlocks;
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
 * the mailbox as its post, told to stay on its own Straw Bedding within {@link #BED_REACH} blocks of the mailbox (none free:
 * no hire; its bedding gone and no other free: dismissed). It sits there, sleeps there at its bedtime, faces the mailbox
 * and is not pushed (DrekkiEntity.atMailPost). A send it is present for takes it on the trip: the real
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
    /** its Straw Bedding lies at most this far from the mailbox: Chebyshev distance, every axis (Shane, 2026-12-08) */
    public static final int BED_REACH = 2;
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
        /* its own Straw Bedding within 2 blocks first (Shane, 2026-12-08): the screen's hover says so before anything else */
        if (beds(be, null).isEmpty()) return Component.translatable(anyBedding(be) ? "screen.rancher_companion.mail.hire_bedding_taken" : "screen.rancher_companion.mail.hire_bedding", BED_REACH);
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
        BlockPos bed = beds(be, e.id).get(0);
        Jobs.employMail(d, be.at(), bed);
        changed();
        d.facePost(facing(be, bed));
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
        changed();
        MailData.get(be.getLevel().getServer()).endTrips(e.id);  /* home at once; its letters still arrive on their timers */
        Jobs.dismiss(be.getLevel().getServer(), e, why);
    }

    /**
     * The Straw Bedding blocks it may take at this mailbox: within BED_REACH on every axis, loaded, with room to sit on
     * (ground under it, nothing solid in it or over it), and not another mail courier's (any mailbox's). {@code self}
     * keeps its own. Nearest first (by distance, then the mailbox's front side), so the pick is stable.
     */
    public static java.util.List<BlockPos> beds(MailboxBlockEntity be, UUID self) {
        var level = be.getLevel();
        java.util.Set<BlockPos> others = new java.util.HashSet<>();
        for (Entry o : Ranch.roster(level.getServer()).all())
            if (o.where == Where.WORK && o.role == ROLE && !o.id.equals(self) && o.stay != null && o.stay.dimension().equals(level.dimension())) others.add(o.stay.pos());
        BlockPos m = be.getBlockPos();
        BlockPos front = m.relative(be.getBlockState().getValue(MailboxBlock.FACING));
        java.util.List<BlockPos> out = new java.util.ArrayList<>();
        for (BlockPos b : BlockPos.betweenClosed(m.offset(-BED_REACH, -BED_REACH, -BED_REACH), m.offset(BED_REACH, BED_REACH, BED_REACH)))
            if (bed(level, b) && !others.contains(b)) out.add(b.immutable());
        out.sort(java.util.Comparator.<BlockPos>comparingDouble(b -> b.distSqr(m)).thenComparingDouble(b -> b.distSqr(front))
            .thenComparingLong(BlockPos::asLong));
        return out;
    }

    /** any Straw Bedding in reach at all (a refusal says whether it is missing or all taken) */
    private static boolean anyBedding(MailboxBlockEntity be) {
        BlockPos m = be.getBlockPos();
        for (BlockPos b : BlockPos.betweenClosed(m.offset(-BED_REACH, -BED_REACH, -BED_REACH), m.offset(BED_REACH, BED_REACH, BED_REACH)))
            if (be.getLevel().isLoaded(b) && be.getLevel().getBlockState(b).is(DrekkiBlocks.STRAW_BEDDING.get())) return true;
        return false;
    }

    /** a Straw Bedding block a courier can sit on */
    static boolean bed(net.minecraft.world.level.Level l, BlockPos b) { return free(l, b) && l.getBlockState(b).is(DrekkiBlocks.STRAW_BEDDING.get()); }

    /** within BED_REACH of the mailbox on every axis */
    static boolean inReach(MailboxBlockEntity be, BlockPos b) {
        BlockPos m = be.getBlockPos();
        return Math.max(Math.abs(b.getX() - m.getX()), Math.max(Math.abs(b.getY() - m.getY()), Math.abs(b.getZ() - m.getZ()))) <= BED_REACH;
    }

    /** the yaw from its bedding to the mailbox (straight over or under it: the mailbox's own facing) */
    static float facing(MailboxBlockEntity be, BlockPos bed) {
        double dx = be.getBlockPos().getX() - bed.getX(), dz = be.getBlockPos().getZ() - bed.getZ();
        if (dx == 0 && dz == 0) return be.getBlockState().getValue(MailboxBlock.FACING).toYRot();
        return (float) Math.toDegrees(Math.atan2(-dx, dz));
    }

    /**
     * Its bedding is still there (Shane, 2026-12-08): the bedding it holds, else another free one in reach (it moves
     * over), else it is dismissed as Dismiss does it, its owner told why (now, or at their next login). A courier hired
     * before 0.11.2 holds the spot beside the mailbox, no bedding: the same rule on its first check. Returns false when
     * dismissed. An unloaded bedding spot is not judged.
     */
    static boolean keepBed(MailboxBlockEntity be, Entry e) {
        ServerLevel level = (ServerLevel) be.getLevel();
        BlockPos held = e.stay != null && e.stay.dimension().equals(level.dimension()) ? e.stay.pos() : null;
        if (held != null && !level.isLoaded(held)) return true;
        if (held != null && inReach(be, held) && bed(level, held)) return true;
        var free = beds(be, e.id);
        if (free.isEmpty()) {
            release(be, Component.translatable("message.rancher_companion.mail.no_bedding", Ranch.label(e.save)));
            return false;
        }
        BlockPos to = free.get(0);
        roster(level.getServer()).stay(e, GlobalPos.of(level.dimension(), to));
        changed();
        DrekkiEntity d = Ranch.liveOf(e.id);
        if (d != null) d.teleportTo(to.getX() + 0.5, to.getY(), to.getZ() + 0.5);
        return true;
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
        d.setSleepingLoop(false);  /* a send wakes it */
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
        Vec3 to = Vec3.atBottomCenterOf(e.stay != null ? e.stay.pos() : be.getBlockPos().relative(way));  /* back onto its bedding */
        MailRun.send(level, MailRun.IN, MailLook.forRun(MailLook.of(s, e.save)), to, way, RUN);
        ARRIVING.put(id, level.getGameTime() + MailRun.legTicks(e.save.getInt("Stage"), RUN));
    }

    /** once a second per loaded mailbox: its bedding is still there (keepBed); a courier not away is in the world on its
     *  bedding (after its run in), stays exactly there facing the mailbox, and sleeps there at its bedtime */
    public static void upkeep(MailboxBlockEntity be) {
        Entry e = hired(be);
        if (e == null || !keepBed(be, e)) return;
        ServerLevel level = (ServerLevel) be.getLevel();
        MinecraftServer s = level.getServer();
        Long in = ARRIVING.get(e.id);
        if (in != null && level.getGameTime() < in) return;
        ARRIVING.remove(e.id);
        if (away(s, e)) return;
        DrekkiEntity d = Ranch.liveOf(e.id);
        if (e.stay == null || !e.stay.dimension().equals(level.dimension())) return;
        BlockPos at = e.stay.pos();
        if (d == null) {
            if (!level.isLoaded(at)) return;
            d = Ranch.placeAt(level, e, at);
            if (d == null) return;
        }
        if (d.level() != level) return;
        if (d.postYaw != facing(be, at)) d.facePost(facing(be, at));
        /* not pushed, but a teleport, a hit or a block can still move it: back onto its bedding */
        if (!d.blockPosition().equals(at) || d.distanceToSqr(Vec3.atBottomCenterOf(at)) > 0.3 * 0.3) d.teleportTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5);
        if (d.isSleepingLoop() != d.restTime()) d.setSleepingLoop(d.restTime());  /* its own bedtime: night, or day for Lunar, Underworld and Deep eyes */
    }

    /** a letter arrived: the courier that carried it (its look as it left) runs in to this mailbox, waits and runs off */
    static void visit(MailboxBlockEntity be, net.minecraft.nbt.CompoundTag look) {
        Direction way = runWay(be);
        MailRun.send((ServerLevel) be.getLevel(), MailRun.VISIT, MailLook.forRun(look), Vec3.atBottomCenterOf(be.getBlockPos().relative(way)), way, RUN);
    }

    /** every hired mail courier's stay spot (its bedding) by level and position: rebuilt from the roster at most once a
     *  second, and at once after a hire, a move to other bedding or a dismissal here */
    private static final Map<net.minecraft.resources.ResourceKey<net.minecraft.world.level.Level>, Map<Long, UUID>> RESERVED = new HashMap<>();
    private static long reservedAt;
    private static boolean reservedStale = true;
    private static MinecraftServer reservedFor;

    /** the mail courier whose bedding this block is, or null: reserved from the hire until it is dismissed, also while it
     *  is away on a trip (Shane, 2026-12-08; entity/Beds asks it for every sleep and rest pick) */
    public static UUID reservedBy(MinecraftServer s, net.minecraft.resources.ResourceKey<net.minecraft.world.level.Level> dim, BlockPos b) {
        long now = s.getTickCount();
        if (reservedStale || reservedFor != s || now < reservedAt || now - reservedAt >= 20) {
            RESERVED.clear();
            for (Entry o : Ranch.roster(s).all())
                if (o.where == Where.WORK && o.role == ROLE && o.stay != null) RESERVED.computeIfAbsent(o.stay.dimension(), k -> new HashMap<>()).put(o.stay.pos().asLong(), o.id);
            reservedAt = now; reservedFor = s; reservedStale = false;
        }
        var m = RESERVED.get(dim);
        return m == null ? null : m.get(b.asLong());
    }

    /** the couriers' bedding changed: the next question rebuilds the index */
    static void changed() { reservedStale = true; }

    /** tests: forget the run-in waits */
    public static void clearForTest() { ARRIVING.clear(); RESERVED.clear(); reservedFor = null; changed(); }

    /** where it eats (spec, Mail: the linked hatchery's troughs, from where it sits), or null: the mailbox's link */
    public static GlobalPos mealPlace(MinecraftServer s, Entry e) {
        if (e.post == null) return null;
        ServerLevel level = s.getLevel(e.post.dimension());
        return level != null && level.isLoaded(e.post.pos()) && level.getBlockEntity(e.post.pos()) instanceof MailboxBlockEntity be ? be.link() : null;
    }

    static Roster roster(MinecraftServer s) { return Ranch.roster(s); }
}
