package dev.frosthaven.ranchercompanion.compat.minecolonies;

import com.minecolonies.api.colony.IColony;
import com.minecolonies.api.colony.buildings.IBuilding;
import dev.frosthaven.ranchercompanion.entity.DrekkiEntity;
import dev.frosthaven.ranchercompanion.ranch.ColonyRules;
import dev.frosthaven.ranchercompanion.ranch.Ground;
import dev.frosthaven.ranchercompanion.ranch.Ranch;
import dev.frosthaven.ranchercompanion.ranch.Roster.Entry;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.phys.Vec3;

/**
 * An employed drekki's walks and the stuck net (spec, Employed drekki walking, the stuck net and Recall). A walk plans
 * a path that fits the drekki (JobWalker: doors, gates, ladders) and never walks to a dead end that is not near its target:
 * that is "No path", the Drekki tab's label. The net: a drekki that is asked to walk and stays within 2 blocks of one spot
 * for {@link #NET_SECONDS} seconds of game time is moved to its hut (a courier with a way to its target, to the target).
 */
public final class ColonyWalk {
    private ColonyWalk() {}

    /** what a walk did: there (or nothing to walk to), on its way, standing at the nearest spot it can reach, or no way */
    public enum Go { THERE, WALKING, NEAREST, NO_PATH }

    /**
     * Seconds of game time without leaving a 2 block spot, while asked to walk, before the net moves it. MineColonies'
     * citizens start their own unstick steps after 5 s without progress along a path and are moved to their goal only
     * after 120 s or more (PathingStuckHandler); vanilla drops a path after 5 s without movement, and our walks plan
     * again every 5 s. 30 s is six such tries: a door, a passing citizen or a crowd at a rack never takes that long.
     */
    public static final int NET_SECONDS = 30;
    /** the spot it must leave, in blocks */
    static final double SPOT = 2;

    static final class Track {
        Vec3 anchor;
        long since, last = Long.MIN_VALUE;
        boolean asked, noPath;
        BlockPos to;
        /** the far target the net gave up on, and until when the walk does not take the long way to it again */
        BlockPos gaveUp;
        long gaveUpUntil;
        /** while No path: the next search, and how long it waits after that one (5, 10, 20 s) */
        long retryAt;
        int backOff;
        /** the last time the tab was told, and a change still to tell */
        long flipped = Long.MIN_VALUE / 2;
        boolean pending;
    }

    /** after the net gave up on a far target, three minutes of No path for it (no 40 s loop of walk, net, walk) */
    static final long GIVE_UP_TICKS = 3 * 60 * 20;
    static final Map<UUID, Track> TRACKS = new HashMap<>();
    /** the last move of the net, for tests: the drekki and where it was moved ("hut" or "target") */
    public static String lastNet = "";

    static Track track(DrekkiEntity d) { return TRACKS.computeIfAbsent(d.drekkiId(), k -> new Track()); }

    /** no way to its job's spot right now (the tab's "No path") */
    public static boolean noPath(UUID id) { Track t = TRACKS.get(id); return t != null && t.noPath; }

    static void clear() { TRACKS.clear(); }

    static void forget(UUID id) { TRACKS.remove(id); }

    // ---- a walk -------------------------------------------------------------------------------------------------------

    /** walks toward {@code to} until within {@code reach}; a spot it cannot reach is good enough within {@code slack}
     *  blocks (a guard sees and fights from there; a courier's slack is its reach) */
    static Go go(DrekkiEntity d, BlockPos to, int reach, double speed, int slack) {
        Track t = track(d);
        if (to == null || d.blockPosition().distSqr(to) <= (double) reach * reach) { clearNoPath(d, t); t.to = null; return Go.THERE; }
        ServerLevel l = (ServerLevel) d.level();
        if (!l.isPositionEntityTicking(to)) return Go.THERE;  /* nothing to do there now */
        t.asked = true;
        t.to = to;
        var nav = d.getNavigation();
        double sp = speed;  /* a steady pace, a colonist's (Vitals.speedRank on duty); no run when far (Shane, 2026-12-08) */
        BlockPos had = nav.getTargetPos();
        if (!nav.isDone() && had != null && had.distSqr(to) <= 4 && d.tickCount % 100 >= 20) return Go.WALKING;  /* on its way: planned anew every 5 s */
        long now = l.getGameTime();
        if (t.noPath && to.equals(t.to) && now < t.retryAt) return Go.NO_PATH;  /* No path: searched again after a back-off */
        boolean gaveUp = to.equals(t.gaveUp) && now < t.gaveUpUntil;
        var path = dev.frosthaven.ranchercompanion.entity.JobWalker.jobPath(() -> nav.createPath(to, Math.max(0, reach - 1)));
        if (path != null && path.canReach()) { clearNoPath(d, t); t.backOff = 0; nav.moveTo(path, sp); return Go.WALKING; }
        if (path != null) offLadder(d, path);  /* a dead end never hangs on a ladder: it waits at the ladder's foot */
        if (path != null) offGate(d, path);  /* nor stands in a door or gate it opened (2026-12-07: left open) */
        BlockPos end = path == null || path.getEndNode() == null ? null : path.getEndNode().asBlockPos();
        double far = Math.hypot(to.getX() - d.getX(), to.getZ() - d.getZ());
        if (!gaveUp && end != null && far > dev.frosthaven.ranchercompanion.entity.JobWalker.RANGE - 8 && end.distSqr(d.blockPosition()) > 4) {
            clearNoPath(d, t);  /* beyond one search: its way there starts with this stretch */
            nav.moveTo(path, sp);
            return Go.WALKING;
        }
        if (end != null && end.distSqr(to) <= (double) slack * slack) {
            clearNoPath(d, t);
            /* as near as it gets: it does its job from here, only when IT stands within the slack (a walk that stopped
               short of the path's end keeps walking, and the net sees it; review 4, finding 1) */
            if (d.blockPosition().distSqr(to) <= (double) slack * slack && end.distSqr(d.blockPosition()) <= 2) { nav.stop(); t.asked = false; return Go.NEAREST; }
            nav.moveTo(path, sp);
            return Go.WALKING;
        }
        /* no way: it does not walk into the dead end (a corner, a fence, the foot of a ladder it does not fit) */
        nav.stop();
        if (!t.noPath) flip(d, t, true);  /* the tab shows it */
        t.noPath = true;
        t.backOff = Math.min(400, t.backOff == 0 ? 100 : t.backOff * 2);
        t.retryAt = now + t.backOff;
        return Go.NO_PATH;
    }

    /** No path ends: the tab told (finding 7: it cleared only on a reopen) */
    static void clearNoPath(DrekkiEntity d, Track t) { if (t.noPath) flip(d, t, false); t.noPath = false; }

    /** the tab's row changes, at most once every 2 s per drekki (each change resends the building's view) */
    static void flip(DrekkiEntity d, Track t, boolean on) {
        long now = d.level().getGameTime();
        if (now - t.flipped < 40) { t.pending = true; return; }
        t.flipped = now; t.pending = false;
        ColonyJobs.changed(Ranch.roster(d.getServer()).get(d.drekkiId()));
    }

    /** a path that cannot reach its target and ends on a ladder (a drekki too large for the way off its top): cut back
     *  to the last node off the ladder */
    static void offLadder(DrekkiEntity d, net.minecraft.world.level.pathfinder.Path path) {
        int keep = path.getNodeCount();
        while (keep > 1 && dev.frosthaven.ranchercompanion.entity.JobWalker.ladder(d.level().getBlockState(path.getNodePos(keep - 1)))) keep--;
        if (keep < path.getNodeCount()) path.truncateNodes(keep);
    }

    /** a path that cannot reach its target and ends in a door or gate: cut back to the node before it */
    static void offGate(DrekkiEntity d, net.minecraft.world.level.pathfinder.Path path) {
        int keep = path.getNodeCount();
        while (keep > 1) {
            var n = path.getNode(keep - 1);
            if (!dev.frosthaven.ranchercompanion.entity.JobWalker.gateCell(d.level(), n.x, n.y, n.z)) break;
            keep--;
        }
        if (keep < path.getNodeCount()) path.truncateNodes(keep);
    }

    // ---- the net ------------------------------------------------------------------------------------------------------

    /** before its job's second: nothing asked yet */
    static void begin(DrekkiEntity d) { track(d).asked = false; }

    /** after its job's second: asked to walk and still on its spot for NET_SECONDS: moved. Never while it rests, eats,
     *  fights, carries a rider or rides, or was not ticking (an unloaded spell does not count) */
    static void check(DrekkiEntity d, Entry e, IColony c, IBuilding hut) {
        Track t = track(d);
        long now = d.level().getGameTime();
        if (t.pending && now - t.flipped >= 40) flip(d, t, t.noPath);  /* a change held back by the rate limit */
        boolean gap = now - t.last > 40;
        t.last = now;
        boolean still = !t.asked || d.isSleepingLoop() || d.eating() || d.getTarget() != null || d.isVehicle() || d.isPassenger();
        if (still || gap || t.anchor == null || d.position().distanceTo(t.anchor) > SPOT) { t.anchor = d.position(); t.since = now; return; }
        if (now - t.since < NET_SECONDS * 20L) return;
        long secs = (now - t.since) / 20;
        t.anchor = null;
        BlockPos was = d.blockPosition();
        boolean noPath = t.noPath;
        BlockPos to = t.to;
        /* a courier that had a way: onto its target, where it can finish the task (read before the task is given up) */
        BlockPos target = noPath || e.role != ColonyRules.COURIER ? null : dev.frosthaven.ranchercompanion.compat.minecolonies.couriers.CourierWork.target(e.id);
        boolean handed = target == null && e.role == ColonyRules.COURIER && dev.frosthaven.ranchercompanion.compat.minecolonies.couriers.CourierWork.giveUp(e, c, hut, noPath);
        if (handed) ColonyCompat.LOG.info("[drekki job] {} has no path to {}: its request goes to the colony's other couriers", Ranch.label(e.save).getString(), to == null ? "?" : to.toShortString());
        if (e.role != ColonyRules.COURIER) { var s = ColonyGuards.STATES.get(e.id); if (s != null) s.goal = null; }
        BlockPos spot = target != null ? spot(d, target) : null;
        if (target != null && spot == null && e.role == ColonyRules.COURIER) dev.frosthaven.ranchercompanion.compat.minecolonies.couriers.CourierWork.giveUp(e, c, hut, noPath);
        String where = spot != null ? "target" : "hut";
        if (spot == null) {
            if (noPath && d.blockPosition().distSqr(hut.getPosition()) <= 8 * 8) return;  /* by its hut already: it waits there, "No path" */
            spot = spot(d, hut.getPosition());
        }
        if (spot == null) return;  /* no room by its hut either: it stays, "No path" */
        if (where.equals("hut") && to != null) { t.gaveUp = to; t.gaveUpUntil = now + GIVE_UP_TICKS; }  /* not again at once (finding 5) */
        moveTo(d, spot);
        lastNet = e.id + " " + where;
        ColonyCompat.LOG.info("[drekki job] {} was stuck at {},{},{} for {} s: moved to its {}", Ranch.label(e.save).getString(), was.getX(), was.getY(), was.getZ(), secs, where);
    }

    /** a free spot for its size within 3 blocks of this block, one it can walk to from there (the hatchery's placement
     *  rule), or null */
    static BlockPos spot(DrekkiEntity d, BlockPos near) {
        if (!d.level().isLoaded(near)) return null;
        return new Ground(d.level()).place(near, d.stage());
    }

    /** onto the spot: its open doors shut, its path dropped */
    static void moveTo(DrekkiEntity d, BlockPos spot) {
        d.closeJobDoors();
        d.jumpTo(Vec3.atBottomCenterOf(spot));
        Track t = track(d);
        t.anchor = null;
    }

    /** the hut's Recall: at its hut at once, its job's second started over (a courier's task back in the queue, a
     *  guard's patrol and doze reset) */
    static boolean recall(DrekkiEntity d, Entry e, IColony c, IBuilding hut) {
        BlockPos spot = spot(d, hut.getPosition());
        if (spot == null) return false;
        if (e.role == ColonyRules.COURIER) dev.frosthaven.ranchercompanion.compat.minecolonies.couriers.CourierWork.giveUp(e, c, hut, false);
        ColonyGuards.STATES.remove(e.id);
        d.setSleepingLoop(false);
        d.setTarget(null);
        moveTo(d, spot);
        TRACKS.remove(e.id);
        ColonyJobs.STATUS.put(e.id, "colony.status.on_duty");
        ColonyJobs.changed(e);
        return true;
    }
}
