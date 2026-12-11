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
        /** MineColonies' navigation: the target of its current plan, and how far the drekki was from it then */
        BlockPos planned;
        double plannedFar;
        /** that plan (MineColonies' PathResult) */
        Object result;
        /** walking a fallback stretch (fallbackStretch) or a way by its hut to this target */
        BlockPos stretching;
        /** the target it already went by way of its hut for (once a target) */
        BlockPos viaFor;
        /** the target it was already set down on free ground for (once a target) */
        BlockPos budgedFor;
        /** the last time the tab was told, and a change still to tell */
        long flipped = Long.MIN_VALUE / 2;
        boolean pending;
    }

    /** after the net gave up on a far target, three minutes of No path for it (no 40 s loop of walk, net, walk) */
    static final long GIVE_UP_TICKS = 3 * 60 * 20;
    static final Map<UUID, Track> TRACKS = new HashMap<>();
    /** walk steps of employed drekki that went the JobWalker way (no MineColonies navigation on them), and the
     *  navigation they had, for the tests */
    public static int FALLBACK;
    public static String fallbackWhy = "";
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
    static Go go(DrekkiEntity d, BlockPos to, int reach, double speed, int slack) { return go(d, to, reach, speed, slack, false); }

    /** a walk that never waits for a pet: a guard retreating at low health or answering a rally banner */
    static Go goUrgent(DrekkiEntity d, BlockPos to, int reach, double speed, int slack) { return go(d, to, reach, speed, slack, true); }

    static Go go(DrekkiEntity d, BlockPos to, int reach, double speed, int slack, boolean urgent) {
        Track t = track(d);
        if (to == null || d.blockPosition().distSqr(to) <= (double) reach * reach) {
            clearNoPath(d, t); t.to = null;
            /* there: MineColonies' finished plan is dropped, so nothing of MineColonies' moves a drekki that stands where its
               job wants it (0.11.7) */
            if (d.getNavigation() instanceof ColonyNavigation m) {
                m.settled = true;
                if (m.getPathResult() != null && !m.getPathResult().isInProgress() && !m.getPathResult().isComputing() && m.isDone()) m.stop();
            }
            return Go.THERE;
        }
        ServerLevel l = (ServerLevel) d.level();
        if (!l.isPositionEntityTicking(to)) {  /* nothing to do there now; not settled at its place (MineColonies' stuck steps as on 0.11.6) */
            if (d.getNavigation() instanceof ColonyNavigation m) m.settled = false;
            return Go.THERE;
        }
        /* every colony job's walk (courier and guard): a citizen coming to pet it is near, so it waits (at most 10 s; not
           asked to walk, so the net does not count it). Never on an urgent walk, nor with a target (CitizenPets.awaited) */
        if (!urgent && CitizenPets.awaited(d)) { if (d.getNavigation() instanceof ColonyNavigation m) m.settled = true; d.getNavigation().stop(); return Go.WALKING; }
        t.asked = true;
        t.to = to;
        var nav = d.getNavigation();
        if (nav instanceof ColonyNavigation m) {
            Go g = goColony(d, t, m, to, speed, slack);
            m.settled = g == Go.NEAREST;  /* where its job wants it, as near as it gets; walking or No path: not settled */
            return g;
        }
        FALLBACK++;  /* JobWalker's walk: MineColonies' navigation could not be made for it */
        fallbackWhy = nav.getClass().getSimpleName();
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
        double left = end == null ? far : Math.hypot(to.getX() - end.getX(), to.getZ() - end.getZ());
        /* beyond one search, or a search that ran out of nodes on the way (not a dead end it saw the whole of) and got nearer */
        boolean stretch = far > dev.frosthaven.ranchercompanion.entity.JobWalker.RANGE - 8 || dev.frosthaven.ranchercompanion.entity.JobWalker.exhausted && left < far - 2;
        if (!gaveUp && end != null && stretch && end.distSqr(d.blockPosition()) > 4) {
            clearNoPath(d, t);  /* its way there starts with this stretch */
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

    /**
     * A walk with MineColonies' navigation (an employed drekki while MineColonies is loaded). Its plans are made off the
     * server thread: while one is made or walked it is WALKING. A walked plan that ends short of the target: planned again
     * while each plan brings it nearer (a long way is several plans), else NEAREST within the slack, else No path (searched
     * again after a back-off of 5, 10, 20 s, as the other walk).
     */
    static Go goColony(DrekkiEntity d, Track t, ColonyNavigation m, BlockPos to, double speed, int slack) {
        long now = d.level().getGameTime();
        double far = Math.sqrt(d.blockPosition().distSqr(to));
        if (t.stretching != null) {  /* a stretch (the fallback's, or by way of its hut): walked to its end before it plans again */
            var sr = m.getPathResult();
            boolean viaHut = t.result != null && sr == t.result;
            if (to.equals(t.stretching) && (viaHut ? sr.isInProgress() || sr.isComputing() || !m.isDone() : !m.isDone())) return Go.WALKING;
            t.stretching = null;
            t.planned = null;
            t.result = null;
        }
        var r = m.getPathResult();
        /* its own last plan, walked to its end: a plan someone else replaced, or one it was moved off (the net, Recall, a
           push), is planned again rather than read as no way */
        boolean ours = r != null && r == t.result;
        boolean walkedOff = ours && !r.isInProgress() && !r.isComputing() && m.isDone() && r.hasPath() && r.getPath().getEndNode() != null
            && d.blockPosition().distSqr(r.getPath().getEndNode().asBlockPos()) > 4;
        if (to.equals(t.planned) && ours && !walkedOff) {
            if (r.isInProgress() || r.isComputing() || !m.isDone()) {  /* planning, or on its way */
                if (t.noPath && r.hasPath() && r.isPathReachingDestination()) clearNoPath(d, t);
                return Go.WALKING;
            }
            /* the plan walked: near enough is work from here; nearer is the next plan; else no way (MineColonies' own
               "reaches" is looser than a drekki's reach and is not read here) */
            if (far <= slack) { clearNoPath(d, t); m.stop(); t.asked = false; return Go.NEAREST; }
            boolean nearer = far < t.plannedFar - 2;
            boolean none = !r.hasPath() || r.getPath().getNodeCount() <= 1;
            if (!nearer && far > slack && none && budge(d, t, to)) return Go.WALKING;
            if (!nearer && far > slack && none && byHut(d, t, m, to, speed)) return Go.WALKING;
            if (!nearer && far > slack && none && fallbackStretch(d, t, m, to, speed, far)) return Go.WALKING;
            if (!nearer) {
                if (t.noPath && now < t.retryAt) return Go.NO_PATH;
                if (!t.noPath) {
                    ColonyCompat.LOG.info("[drekki job] {} no way to {} from {} ({} blocks; plan {} nodes, ends {})", d.getName().getString(), to.toShortString(),
                        d.blockPosition().toShortString(), (int) far, r.hasPath() ? r.getPath().getNodeCount() : 0,
                        r.hasPath() && r.getPath().getEndNode() != null ? r.getPath().getEndNode().asBlockPos().toShortString() : "-");
                    flip(d, t, true);
                    t.noPath = true;
                    t.backOff = Math.min(400, t.backOff == 0 ? 100 : t.backOff * 2);
                    t.retryAt = now + t.backOff;
                    return Go.NO_PATH;
                }
            }
        } else if (t.noPath && to.equals(t.planned) && ours && now < t.retryAt) return Go.NO_PATH;
        if (onFence(d)) {  /* on a fence or a wall (a push or an older walk put it there): a step off it before it plans, as a push frees it */
            BlockPos off = stepOff(d, to);
            if (off != null) setDown(d, off);
        }
        if (t.noPath && now >= t.retryAt) t.retryAt = now + Math.min(400, t.backOff * 2);  /* the next try's back-off, should this one fail */
        t.planned = to;
        t.plannedFar = far;
        t.result = m.plan(to, speed);
        return Go.WALKING;
    }

    /** it stands on a fence, a wall or a fence gate */
    static boolean onFence(DrekkiEntity d) { return fenceLike(d.level().getBlockState(BlockPos.containing(d.getX(), d.getY() - 0.2, d.getZ()))); }

    /** a fence, a wall or a fence gate */
    static boolean fenceLike(net.minecraft.world.level.block.state.BlockState below) {
        return below.is(net.minecraft.tags.BlockTags.FENCES) || below.is(net.minecraft.tags.BlockTags.WALLS) || below.getBlock() instanceof net.minecraft.world.level.block.FenceGateBlock
            || below.getBlock() instanceof net.minecraft.world.level.block.FenceBlock || below.getBlock() instanceof net.minecraft.world.level.block.WallBlock;
    }

    /** set-downs (stepOff moves), for the tests */
    public static int BUDGES;

    /** a step off a perch (a fence, a wall, a post's top): free standing ground within 2 blocks across and up to 3 down,
     *  never up, with nothing solid between its body and there (never through a wall or into a closed room), nearest
     *  the target first; null when there is none */
    static BlockPos stepOff(DrekkiEntity d, BlockPos to) {
        var l = d.level();
        BlockPos at = d.blockPosition();
        BlockPos best = null;
        double bestScore = Double.MAX_VALUE;
        for (int dx = -2; dx <= 2; dx++) for (int dz = -2; dz <= 2; dz++) for (int dy = 0; dy >= -3; dy--) {
            if (dx == 0 && dz == 0) continue;
            BlockPos p = at.offset(dx, dy, dz);
            BlockPos floor = p.below();
            var fs = l.getBlockState(floor);
            if (fs.getCollisionShape(l, floor).isEmpty() || !fs.isFaceSturdy(l, floor, net.minecraft.core.Direction.UP)) continue;
            if (fenceLike(fs)) continue;
            if (!dev.frosthaven.ranchercompanion.entity.JobWalker.fitsAt(d, l, p)) continue;
            Vec3 from = d.position().add(0, d.getBbHeight() * 0.5, 0), there = Vec3.atBottomCenterOf(p).add(0, Math.min(0.9, d.getBbHeight() * 0.5), 0);
            if (l.clip(new net.minecraft.world.level.ClipContext(from, there, net.minecraft.world.level.ClipContext.Block.COLLIDER,
                net.minecraft.world.level.ClipContext.Fluid.NONE, d)).getType() != net.minecraft.world.phys.HitResult.Type.MISS) continue;
            double score = p.distSqr(to) + 4 * dy * dy;
            if (score < bestScore) { bestScore = score; best = p; }
        }
        if (best != null) BUDGES++;
        return best;
    }

    /** MineColonies made no plan at all from where it stands: once a target, set down on free ground nearby, as a
     *  player's push frees it (2026-12-09: on the tops of Domum Ornamentum posts by a house wall, as on her pen's
     *  fences, MineColonies plans nothing; the player found a small push freed it) */
    static boolean budge(DrekkiEntity d, Track t, BlockPos to) {
        if (to.equals(t.budgedFor)) return false;
        t.budgedFor = to;
        BlockPos off = stepOff(d, to);
        if (off == null) return false;
        ColonyCompat.LOG.info("[drekki job] {} no plan to {} from {}: set down at {}", d.getName().getString(), to.toShortString(), d.blockPosition().toShortString(), off.toShortString());
        setDown(d, off);
        return true;
    }

    /** MineColonies made no plan at all to a target: once a target, by way of its own hut (MineColonies' navigation; its
     *  hut is where its walks begin and every way of the haven scenes led from there), then planned again from there
     *  (2026-12-09: from her building sites a plan to a hut 80 blocks off had no nodes, one to her warehouse had) */
    static boolean byHut(DrekkiEntity d, Track t, ColonyNavigation m, BlockPos to, double speed) {
        if (to.equals(t.viaFor)) return false;
        var e = Ranch.roster(d.getServer()).get(d.drekkiId());
        if (e == null || e.post == null) return false;
        BlockPos hut = e.post.pos();
        if (hut.equals(to) || hut.distSqr(d.blockPosition()) <= 36) return false;
        t.viaFor = to;
        ColonyCompat.LOG.info("[drekki job] {} no plan to {} from {}: by way of its hut", d.getName().getString(), to.toShortString(), d.blockPosition().toShortString());
        t.result = m.plan(hut, speed);
        t.planned = null;
        t.stretching = to;
        return true;
    }

    /** MineColonies made no plan at all (a plan of one node, 2026-12-09: from her building sites, 76 to 80 blocks out,
     *  where a drekki does get out): JobWalker's search (its own navigation's evaluator, the fallback) for a first
     *  stretch that brings it nearer, walked by MineColonies' movement. Counted in FALLBACK */
    static boolean fallbackStretch(DrekkiEntity d, Track t, ColonyNavigation m, BlockPos to, double speed, double far) {
        var own = d.ownNavigation();
        if (own == null) return false;
        var path = dev.frosthaven.ranchercompanion.entity.JobWalker.jobPath(() -> own.createPath(to, 1));
        if (path == null || path.getEndNode() == null) return false;
        BlockPos end = path.getEndNode().asBlockPos();
        if (Math.sqrt(end.distSqr(to)) > far - 2) return false;
        FALLBACK++;
        fallbackWhy = "MineColonies made no plan from " + d.blockPosition().toShortString();
        m.moveTo(path, speed);
        t.result = null;  /* not a MineColonies plan: MineColonies plans again from where this ends */
        t.planned = null;
        t.stretching = to;
        return true;
    }

    /** No path ends: the tab told (finding 7: it cleared only on a reopen) */
    static void clearNoPath(DrekkiEntity d, Track t) { if (t.noPath) flip(d, t, false); t.noPath = false; t.viaFor = null; t.budgedFor = null; }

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
    static void begin(DrekkiEntity d) {
        track(d).asked = false;
        /* settled unless its job walks this second (go: a plan or No path); a courier handing over at a hut, a guard at its
           post: no MineColonies stuck step on them (DrekkiStuckHandler) */
        if (d.getNavigation() instanceof ColonyNavigation m) m.settled = true;
    }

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

    /** a step off a perch: its path dropped, the net's clock kept (a step of a block or two is no net move; the net
     *  starts over by itself once it is 2 blocks from its spot) */
    static void setDown(DrekkiEntity d, BlockPos spot) {
        d.getNavigation().stop();
        Track t = track(d);
        t.planned = null;
        t.stretching = null;
        d.moveTo(spot.getX() + 0.5, spot.getY(), spot.getZ() + 0.5, d.getYRot(), d.getXRot());
    }

    /** onto the spot: its open doors shut, its path dropped */
    static void moveTo(DrekkiEntity d, BlockPos spot) {
        d.closeJobDoors();
        d.getNavigation().stop();
        track(d).planned = null;
        track(d).stretching = null;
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
