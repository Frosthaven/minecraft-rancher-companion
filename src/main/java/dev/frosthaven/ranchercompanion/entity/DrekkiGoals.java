package dev.frosthaven.ranchercompanion.entity;

import java.util.EnumSet;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.navigation.GroundPathNavigation;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.pathfinder.PathFinder;
import net.minecraft.world.level.pathfinder.PathType;
import net.minecraft.world.level.pathfinder.PathfindingContext;
import net.minecraft.world.level.pathfinder.WalkNodeEvaluator;
import dev.frosthaven.ranchercompanion.ranch.Flood;

/** The live drekki's goals and its pen-aware navigation (spec, Checkout: Wandering; Pup release: follow). */
public final class DrekkiGoals {
    private DrekkiGoals() {}

    /** blocks behind its owner from which a following drekki is caught up (teleported); nearer it walks */
    public static final double CATCH_UP = 16;

    /** a checked-out drekki follows its owner, and teleports next to them when 16 blocks behind */
    static final class Follow extends Goal {
        private final DrekkiEntity d;
        private Player owner;
        private int recalc;
        /** the tick it first found no way to walk to its owner, -1 while it has one */
        private int lost = -1;

        Follow(DrekkiEntity d) { this.d = d; setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK)); }

        @Override
        public boolean canUse() {
            Player p = d.leader();
            if (p == null || !d.isOut() || d.move() != 1 || d.held() || p.isSpectator() || d.distanceToSqr(p) < 4 * 4) return false;
            if (Swim.diveTo(d) != null) return false;  /* under water with its owner: Swim.Dive follows */
            if (d.eating && d.distanceToSqr(p) < 12 * 12) return false;  /* at a trough near its still owner */
            owner = p;
            return true;
        }

        @Override
        public boolean canContinueToUse() {
            return owner != null && owner.isAlive() && d.isOut() && d.move() == 1 && !d.getNavigation().isDone() && d.distanceToSqr(owner) > 2.5 * 2.5 && Swim.diveTo(d) == null;
        }

        @Override
        public void start() { recalc = 0; d.setSleepingLoop(false); }  /* on its way to its owner, by a walk or a jump, it is awake */

        @Override
        public void stop() { owner = null; d.getNavigation().stop(); }

        @Override
        public void tick() {
            boolean far = d.distanceToSqr(owner) >= CATCH_UP * CATCH_UP;  /* nearer, it walks (decided 2026-11-23: 16, was 12) */
            if (!far) d.getLookControl().setLookAt(owner, 10f, d.getMaxHeadXRot());
            if (--recalc > 0) return;
            recalc = adjustedTickDelay(10);
            if (far) { d.teleportNear(owner); lost = -1; return; }
            d.getNavigation().moveTo(owner, d.distanceToSqr(owner) > 8 * 8 ? 1.6 : 1.1);
            /* no way to walk to them: after 2 seconds of that it jumps to them, near as they are, when a catch-up put
               it where it is (always: the landing must be one it can reach them from), or when it is 3 blocks or more
               above or below them (a ledge, a pit, a cave under the floor). One sat 5 blocks under its owner, 8 away,
               and never came (2026-11-21). One that walked up to a closed door or a fence on their level waits: that
               keeps it out, as its owner means */
            var path = d.getNavigation().getPath();
            /* by the clock, not by tries: with no path the goal stops and starts again every tick or two */
            boolean way = path != null && path.canReach();
            if (way) d.landed = false;
            lost = way || !d.landed && Math.abs(owner.getY() - d.getY()) < 3 ? -1 : lost < 0 ? d.tickCount : lost;
            if (lost >= 0 && d.tickCount - lost >= 40) { dev.frosthaven.ranchercompanion.Debug.log("server: {} has no way to walk to its owner, it jumps", dev.frosthaven.ranchercompanion.Debug.of(d)); d.teleportNear(owner); lost = -1; }
        }
    }

    /** a checked-in drekki strolls to a random spot of its pen now and then; one found outside walks back in */
    static final class Stroll extends Goal {
        private final DrekkiEntity d;
        private BlockPos target;

        Stroll(DrekkiEntity d) { this.d = d; setFlags(EnumSet.of(Flag.MOVE)); }

        @Override
        public boolean canUse() {
            if (d.isOut() || dev.frosthaven.ranchercompanion.trail.TrailWalks.walking(d)) return false;
            if (dev.frosthaven.ranchercompanion.ranch.Stables.holdHome.test(d)) return false;  /* its colony is raided: it stays home */
            Set<Long> pen = d.pen();
            if (pen == null || pen.isEmpty()) return false;
            boolean outside = !d.inPen(d.blockPosition());
            if (!outside && d.getRandom().nextInt(adjustedTickDelay(100)) != 0) return false;
            Set<Long> beds = d.bedding();
            if (beds != null && !beds.isEmpty()) {  /* a mail courier's bedding draws no one (Shane, 2026-12-08) */
                Set<Long> open = new java.util.HashSet<>();
                for (long b : beds) if (!Beds.reservedOther(d, new BlockPos(Flood.x(b), Flood.y(b), Flood.z(b)))) open.add(b);
                beds = open;
            }
            Set<Long> from = beds != null && !beds.isEmpty() && d.getRandom().nextInt(4) != 0 ? beds : pen;  /* bedding draws it */
            target = pick(d, from);
            return target != null;
        }

        @Override
        public boolean canContinueToUse() { return !d.getNavigation().isDone() && !d.isOut(); }

        @Override
        public void start() {
            if (!d.getNavigation().moveTo(target.getX() + 0.5, target.getY(), target.getZ() + 0.5, 0.8) && !d.inPen(d.blockPosition()))
                d.goHome();  /* stuck outside with no way back in: back to the hatchery */
        }

        @Override
        public void stop() { target = null; }
    }

    static BlockPos pick(DrekkiEntity d, Set<Long> from) {
        int i = d.getRandom().nextInt(from.size());
        for (long p : from) if (i-- == 0) return new BlockPos(Flood.x(p), Flood.y(p), Flood.z(p));
        return null;
    }

    /** a checked-in drekki sleeps at night: on bedding in its pen when it can reach some, else where it is by the hatchery */
    static final class Sleep extends Goal {
        private final DrekkiEntity d;
        private BlockPos bed;
        private int settle, recheck;
        private final int[] tries = {0};
        /** bedding it could not get onto tonight: never picked again before morning (an unreachable block would wake it
         *  all night) */
        private final Set<BlockPos> gaveUp = new java.util.HashSet<>();

        Sleep(DrekkiEntity d) { this.d = d; setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK, Flag.JUMP)); }

        private boolean night() { return d.restTime(); }   /* night, or day for Lunar, Underworld and Deep eyes */

        /** a free bedding block of its pen, claimed (Beds), or null */
        private BlockPos freeBed() {
            Set<Long> beds = d.bedding();
            if (beds == null || beds.isEmpty()) return null;
            java.util.List<BlockPos> list = new java.util.ArrayList<>();
            for (long p : beds) list.add(new BlockPos(dev.frosthaven.ranchercompanion.ranch.Flood.x(p), dev.frosthaven.ranchercompanion.ranch.Flood.y(p), dev.frosthaven.ranchercompanion.ranch.Flood.z(p)));
            return Beds.pick(d, list, gaveUp);
        }

        @Override
        public boolean canUse() {
            if (d.ghost() || d.isOut() || d.home() == null || !night() || d.pen() == null || dev.frosthaven.ranchercompanion.trail.TrailWalks.walking(d)) return false;  /* a ghost never sleeps (Shane, 2026-11-26) */
            gaveUp.clear();
            bed = freeBed();
            return true;
        }

        @Override
        public boolean canContinueToUse() { return !d.ghost() && !d.isOut() && night() && d.getLastHurtByMob() == null; }

        @Override
        public void start() { settle = 0; tries[0] = 0; recheck = 0; }

        /* every tick: the last step onto the bedding sets the move control's target, which lasts one tick */
        @Override
        public boolean requiresUpdateEveryTick() { return true; }

        @Override
        public void tick() {
            /* asleep off bedding (none was free): about every 5 s it looks again, and gets up for a block that came free */
            if (bed == null && ++recheck % 100 == 0) {
                BlockPos to = freeBed();
                var path = to == null ? null : d.getNavigation().createPath(to, 0);
                if (path != null && path.canReach()) { bed = to; tries[0] = 0; settle = 0; d.setSleepingLoop(false); }
                else if (to != null) { gaveUp.add(to); Beds.release(d); }
            }
            if (bed != null && Beds.reservedOther(d, bed)) {  /* a mail courier was hired onto it: up, and another one */
                gaveUp.add(bed); Beds.release(d); bed = freeBed(); tries[0] = 0; settle = 0; d.setSleepingLoop(false);
            }
            if (d.isSleepingLoop()) return;
            if (bed != null) {
                /* onto its own free bedding block, not beside it (Shane, 2026-11-27: they slept a block short); one it
                   cannot step onto in about 3 s is given up for another free block, or it sleeps where it stands */
                switch (Beds.approach(d, bed, tries)) {
                    case ON -> { if (++settle > 10) { d.getNavigation().stop(); d.setSleepingLoop(true); } }
                    case STUCK -> { gaveUp.add(bed); bed = freeBed(); tries[0] = 0; }
                    case GOING -> { }
                }
                return;
            }
            if (d.getNavigation().isDone() && ++settle > 10) d.setSleepingLoop(true);
        }

        @Override
        public void stop() { d.setSleepingLoop(false); bed = null; Beds.release(d); }
    }

    /** ground navigation whose paths never leave a checked-in drekki's pen; at a colony job it opens doors and gates
     *  and climbs ladders (JobWalker) */
    static final class PenNavigation extends GroundPathNavigation implements JobWalker.JobNav {
        private final JobWalker.Doors doors = new JobWalker.Doors();

        PenNavigation(DrekkiEntity d, Level level) { super(d, level); }

        /** told to stay, it walks nowhere: no chase, no stroll, no trough. It still bites what comes within reach */
        @Override
        public boolean moveTo(net.minecraft.world.level.pathfinder.Path path, double speed) {
            return !(mob instanceof DrekkiEntity d && d.isStaying() && d.wildHome() == null) && super.moveTo(path, speed);  /* a tamed stray staying
                at its old stable still wanders it */
        }

        /** the node budget of one normal search (the mob's follow range times 16) */
        private int maxNodes;

        @Override
        protected PathFinder createPathFinder(int maxVisitedNodes) {
            maxNodes = maxVisitedNodes;
            nodeEvaluator = new PenNodes();
            nodeEvaluator.setCanPassDoors(true);   /* open doors and gates: every age walks through (the wander area still bounds a checked-in one) */
            nodeEvaluator.setCanOpenDoors(false);  /* none opens a closed door (PenNodes: but a colony job's walker) */
            return new PathFinder(nodeEvaluator, maxVisitedNodes);
        }

        /** a colony job's walks cross a colony: a wider search than the pen's 16 blocks (4 times the nodes), for the job
         *  walk's own searches only (JobWalker.jobPath) */
        @Override
        protected net.minecraft.world.level.pathfinder.Path createPath(Set<BlockPos> targets, int regionOffset, boolean offsetUpward, int accuracy) {
            /* a fight's chase keeps the normal search (review 4, finding 10); a job walk's own search and its recomputes
               (a door or gate that opened on the way) take the wide one */
            if (!JobWalker.walker(mob) || !JobWalker.jobSearch() && mob.getTarget() != null) return super.createPath(targets, regionOffset, offsetUpward, accuracy);
            setMaxVisitedNodesMultiplier(JobWalker.NODES);
            try {
                var path = createPath(targets, regionOffset, offsetUpward, accuracy, JobWalker.RANGE);
                /* it ran out of nodes before it had looked everywhere in range: a path that does not reach is the first
                   stretch of a longer way, not a dead end (2026-12-09: Link's walks of 34 to 39 blocks across her colony) */
                JobWalker.exhausted = nodeEvaluator instanceof PenNodes n && n.expanded >= maxNodes * JobWalker.NODES - 1;
                return path;
            }
            finally { resetMaxVisitedNodesMultiplier(); }
        }

        /** on a ladder it follows its path too (off the ground a mob's path waits for it to land) */
        @Override
        protected boolean canUpdatePath() { return super.canUpdatePath() || JobWalker.walker(mob) && mob.onClimbable(); }

        @Override
        public void tick() {
            super.tick();
            if (mob instanceof DrekkiEntity d) { doors.tick(d, path); JobWalker.climb(d, path); }
        }

        /** the doors and gates it opened, shut (moved by the stuck net or Recall, or off the job) */
        @Override
        public void closeDoors() { if (mob instanceof DrekkiEntity d) doors.closeAll(d); }

        /** it holds a door or gate open that it opened on its walk */
        @Override
        public boolean holdsDoors() { return doors.holds(); }

        /** tests: this door or gate opened by its walk */
        @Override
        public void openForTest(BlockPos p) { if (mob instanceof DrekkiEntity d) doors.open(d, p); }
    }

    static final class PenNodes extends WalkNodeEvaluator {
        /** nodes this search expanded (a job walk's search: did it run out of its budget?) */
        int expanded;

        @Override
        public void prepare(net.minecraft.world.level.PathNavigationRegion region, Mob mob) { super.prepare(region, mob); expanded = 0; }

        @Override
        public PathType getPathTypeOfMob(PathfindingContext ctx, int x, int y, int z, Mob mob) {
            if (mob instanceof DrekkiEntity d && !d.isOut() && d.pen() != null && d.inPen(new BlockPos(x, y, z)) == false
                && (dev.frosthaven.ranchercompanion.trail.TrailWalks.walking(d)
                    /* out on a trail: within 3 blocks of a footprint (an anchor's reach, as the hatchery, bedding and dirt
                       paths; 2 until 2026-11-27), so it keeps near the trail (spec, Trails) */
                    ? dev.frosthaven.ranchercompanion.trail.Trails.get((net.minecraft.server.level.ServerLevel) d.level()).nearestPrint(new BlockPos(x, y, z), dev.frosthaven.ranchercompanion.ranch.Ground.ANCHOR) == null
                    : d.inPen(d.blockPosition())))
                return PathType.BLOCKED;
            /* never on a rail or train track if it can help it (a passing train or cart pushes it about; Shane, 2026-11-28):
               a high cost, so it takes a way under or over the line, or a detour, and crosses only where nothing else goes */
            if (mob instanceof DrekkiEntity && Rails.is(ctx.getBlockState(new BlockPos(x, y, z)))) return PathType.RAIL;
            PathType t = super.getPathTypeOfMob(ctx, x, y, z, mob);
            /* a job walker never stands up on a fence, wall or gate from a hay bale or a rack beside it (its feet's cell
               only: the cell over a gate it walks through is its head's) */
            if (JobWalker.walker(mob) && JobWalker.onFenceTop(ctx, x, y, z, t)) return PathType.BLOCKED;
            return t;
        }

        /** a colony job's walker: a closed fence gate it may open is a closed wooden door to the search (it opens it on
         *  the way), and a closed door it may not open (outside its colony) is shut to it */
        @Override
        public PathType getPathType(PathfindingContext ctx, int x, int y, int z) {
            PathType t = super.getPathType(ctx, x, y, z);
            if (!(mob instanceof DrekkiEntity d) || !JobWalker.walker(d)) return t;
            if (JobWalker.solidButPathfindable(ctx, x, y, z, t)) return PathType.BLOCKED;  /* a MineColonies hut block: not ground to walk through */
            if (t != PathType.FENCE && t != PathType.DOOR_WOOD_CLOSED) return t;
            BlockPos p = new BlockPos(x, y, z);
            var s = ctx.getBlockState(p);
            if (!JobWalker.openable(s)) return t;
            return JobWalker.mayOpen.test(d, p) ? PathType.DOOR_WOOD_CLOSED : PathType.DOOR_IRON_CLOSED;
        }

        @Override
        public boolean canOpenDoors() { return super.canOpenDoors() || JobWalker.walker(mob); }

        /** a colony job's walker also goes up and down ladders its hitbox fits in: from a ladder cell to the ladder cell
         *  above or below, and from beside a ladder's top down onto it. Off the top it steps as off any ledge (the
         *  evaluator's own step up), never into the air over the ladder */
        @Override
        public int getNeighbors(net.minecraft.world.level.pathfinder.Node[] out, net.minecraft.world.level.pathfinder.Node node) {
            int n = super.getNeighbors(out, node);
            if (!JobWalker.walker(mob)) return n;
            expanded++;
            var level = currentContext.level();
            n = JobWalker.straightCorners(mob, level, out, n, node);  /* no corner cut past a block, no diagonal through a gate */
            boolean on = JobWalker.ladder(level.getBlockState(new BlockPos(node.x, node.y, node.z)));
            if (on && (JobWalker.ladder(level.getBlockState(new BlockPos(node.x, node.y + 1, node.z)))
                || JobWalker.trapdoor(level.getBlockState(new BlockPos(node.x, node.y + 1, node.z))))) n = climbTo(out, n, node.x, node.y + 1, node.z);  /* a trapdoor over the shaft: opened on the way */
            if (JobWalker.ladder(level.getBlockState(new BlockPos(node.x, node.y - 1, node.z)))) n = climbTo(out, n, node.x, node.y - 1, node.z);
            for (var dir : net.minecraft.core.Direction.Plane.HORIZONTAL) {
                int x = node.x + dir.getStepX(), z = node.z + dir.getStepZ();
                if (JobWalker.ladder(level.getBlockState(new BlockPos(x, node.y - 1, z))) && !JobWalker.ladder(level.getBlockState(new BlockPos(x, node.y, z)))
                    && JobWalker.fits(mob, level, x, node.y, z)) n = climbTo(out, n, x, node.y - 1, z);
            }
            return n;
        }

        /** on a ladder a path starts where it hangs (off the ground the evaluator would start it at the ladder's foot) */
        @Override
        public net.minecraft.world.level.pathfinder.Node getStart() {
            if (JobWalker.walker(mob) && mob.onClimbable()) return getStartNode(mob.blockPosition());
            return super.getStart();
        }

        private int climbTo(net.minecraft.world.level.pathfinder.Node[] out, int n, int x, int y, int z) {
            if (n >= out.length || !JobWalker.fits(mob, currentContext.level(), x, y, z)) return n;
            var to = getNode(x, y, z);
            if (to.closed) return n;
            for (int i = 0; i < n; i++) if (out[i] == to) return n;
            if (to.type == null || to.costMalus < 0) { to.type = PathType.WALKABLE; to.costMalus = 0; }
            out[n++] = to;
            return n;
        }
    }

    /** rails and train tracks: vanilla's rails, and every track in create:tracks (Create's, Steam 'n' Rails', Haven
     *  Compat's), read by tag so no mod is needed for it */
    public static final class Rails {
        private Rails() {}
        /** a step on one costs this many blocks of walking (spec, Paths: rails) */
        public static final float MALUS = 16f;
        private static final net.minecraft.tags.TagKey<net.minecraft.world.level.block.Block> TRACKS = net.minecraft.tags.TagKey.create(
            net.minecraft.core.registries.Registries.BLOCK, net.minecraft.resources.ResourceLocation.fromNamespaceAndPath("create", "tracks"));
        public static boolean is(net.minecraft.world.level.block.state.BlockState s) { return s.is(net.minecraft.tags.BlockTags.RAILS) || s.is(TRACKS); }
    }
}
