package dev.frosthaven.ranchercompanion.entity;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.FenceGateBlock;
import net.minecraft.world.level.block.LadderBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.gameevent.GameEvent;
import net.minecraft.world.level.pathfinder.Node;
import net.minecraft.world.level.pathfinder.Path;
import net.minecraft.world.phys.AABB;

/**
 * How an employed drekki walks (spec, Employed drekki walking, the stuck net and Recall): at a colony job it opens wooden
 * doors and fence gates on its path and closes them behind it, as MineColonies' citizens do, and it climbs ladders its
 * hitbox fits. It never places or breaks a block, and never stands on a fence or wall. Any other drekki (a hatchery's, a follower, a Create job, a wild or
 * hostile one) walks as before: no door, no gate, no ladder.
 */
public final class JobWalker {
    private JobWalker() {}

    static final org.slf4j.Logger LOG = org.slf4j.LoggerFactory.getLogger("rancher_companion/colonies/");

    /** a colony job's walker may open doors and gates here (set by the colony compat: inside its colony's land) */
    public static java.util.function.BiPredicate<DrekkiEntity, BlockPos> mayOpen = (d, p) -> false;

    /** the search range of an employed drekki's paths, in blocks (a colony's walks are longer than a pen's) */
    public static final float RANGE = 48;

    /** an employed drekki's search: this many times a pen's nodes (256 for its follow range of 16). 4 until 0.11.6, which
     *  ran out on 34 to 39 block walks across a colony (2026-12-09, Link on the live server: "No path" in open ground) */
    public static final float NODES = 16;

    /** the last job search ran out of nodes before it had looked at everything in range (its path, if it does not reach, is
     *  a first stretch and no proof of a dead end); set by the search, read by the walk right after it */
    public static boolean exhausted;

    public static boolean walker(Mob m) { return m instanceof DrekkiEntity d && d.atColonyWork() && !d.guardian(); }

    /** a job walk's path search is running (the colony walk's own, not a fight's replan): the wide search applies */
    private static final ThreadLocal<Boolean> JOB = ThreadLocal.withInitial(() -> false);

    static boolean jobSearch() { return JOB.get(); }

    /** runs a job walk's path search: 4 times the nodes and the 48 block range (review 4, finding 10: a fight's replans
     *  keep the normal search) */
    public static <T> T jobPath(java.util.function.Supplier<T> search) {
        JOB.set(true);
        try { return search.get(); } finally { JOB.set(false); }
    }

    /** a wooden door (any door a hand opens), a fence gate, or a wooden trapdoor (one over a ladder shaft; MineColonies'
     *  citizens open those too) */
    public static boolean openable(BlockState s) {
        return s.getBlock() instanceof DoorBlock door && door.type().canOpenByHand() || s.getBlock() instanceof FenceGateBlock || trapdoor(s);
    }

    public static boolean trapdoor(BlockState s) { return s.is(net.minecraft.tags.BlockTags.WOODEN_TRAPDOORS) && s.getBlock() instanceof net.minecraft.world.level.block.TrapDoorBlock; }

    public static boolean ladder(BlockState s) { return s.getBlock() instanceof LadderBlock; }

    /** its hitbox stands in this cell without touching a block (for the colony walk's step off a perch) */
    public static boolean fitsAt(Mob m, net.minecraft.world.level.BlockGetter level, BlockPos p) { return fits(m, level, p.getX(), p.getY(), p.getZ()); }

    /** its hitbox stands in this cell (feet on the cell's floor) without touching a block */
    static boolean fits(Mob m, net.minecraft.world.level.BlockGetter level, int x, int y, int z) {
        double w = m.getBbWidth() / 2;
        AABB box = new AABB(x + 0.5 - w, y + 0.001, z + 0.5 - w, x + 0.5 + w, y + m.getBbHeight(), z + 0.5 + w);
        for (BlockPos p : BlockPos.betweenClosed(BlockPos.containing(box.minX, box.minY, box.minZ), BlockPos.containing(box.maxX, box.maxY, box.maxZ))) {
            if (trapdoor(level.getBlockState(p))) continue;  /* a wooden trapdoor in a ladder shaft: opened on the way */
            var shape = level.getBlockState(p).getCollisionShape(level, p);
            if (!shape.isEmpty() && shape.move(p.getX(), p.getY(), p.getZ()).toAabbs().stream().anyMatch(box::intersects)) return false;
        }
        return true;
    }

    /**
     * A walker's diagonal steps, kept only where its hitbox passes: both corner cells beside the step fit it (2026-12-07:
     * a guard cut the corner past a MineColonies hut block by a gate, whose small shape the search took for open ground,
     * and wedged there), and neither end is a door or gate cell, so it meets a gate straight on. Returns the new count.
     */
    static int straightCorners(Mob m, net.minecraft.world.level.BlockGetter level, Node[] out, int n, Node from) {
        int kept = 0;
        for (int i = 0; i < n; i++) {
            Node to = out[i];
            boolean diagonal = to.x != from.x && to.z != from.z;
            if (diagonal && (gateCell(level, from.x, from.y, from.z) || gateCell(level, to.x, to.y, to.z)
                || !fits(m, level, to.x, Math.max(from.y, to.y), from.z) || !fits(m, level, from.x, Math.max(from.y, to.y), to.z))) continue;
            out[kept++] = to;
        }
        for (int i = kept; i < n; i++) out[i] = null;
        return kept;
    }

    /** a block the search calls open (it says it is pathfindable: MineColonies' hut blocks do, for their citizens) that
     *  still stands taller than a step: a walker would wedge on it (2026-12-07, a hut block by a gate) */
    static boolean solidButPathfindable(net.minecraft.world.level.pathfinder.PathfindingContext ctx, int x, int y, int z, net.minecraft.world.level.pathfinder.PathType t) {
        if (t != net.minecraft.world.level.pathfinder.PathType.OPEN && t != net.minecraft.world.level.pathfinder.PathType.WALKABLE) return false;
        BlockPos p = new BlockPos(x, y, z);
        BlockState s = ctx.getBlockState(p);
        if (s.isAir() || openable(s) || ladder(s) || s.is(net.minecraft.tags.BlockTags.CLIMBABLE) || s.getBlock() instanceof DoorBlock) return false;
        var shape = s.getCollisionShape(ctx.level(), p);
        if (shape.isEmpty() || shape.max(net.minecraft.core.Direction.Axis.Y) <= 0.6) return false;
        AABB mid = new AABB(x + 0.25, y + 0.6, z + 0.25, x + 0.75, y + 1, z + 0.75);  /* where a walker's body passes */
        return shape.move(x, y, z).toAabbs().stream().anyMatch(mid::intersects);
    }

    /** a cell over a fence, a wall or a closed fence gate: the search calls it ground (vanilla's evaluator), reached flat
     *  from a hay bale or a rack beside it. A walker that climbed up there stood on the fence for good (2026-12-09: Link on
     *  her farm pen's fences, 3680 70 -1894 and 3678 70 -1892, freed by a push) */
    static boolean onFenceTop(net.minecraft.world.level.pathfinder.PathfindingContext ctx, int x, int y, int z, net.minecraft.world.level.pathfinder.PathType t) {
        if (t != net.minecraft.world.level.pathfinder.PathType.OPEN && t != net.minecraft.world.level.pathfinder.PathType.WALKABLE) return false;
        BlockState below = ctx.getBlockState(new BlockPos(x, y - 1, z));
        return below.is(net.minecraft.tags.BlockTags.FENCES) || below.is(net.minecraft.tags.BlockTags.WALLS) || below.getBlock() instanceof FenceGateBlock
            || below.getBlock() instanceof net.minecraft.world.level.block.FenceBlock || below.getBlock() instanceof net.minecraft.world.level.block.WallBlock;
    }

    /** a door or gate in this cell (its feet or head block) */
    public static boolean gateCell(net.minecraft.world.level.BlockGetter level, int x, int y, int z) {
        return openable(level.getBlockState(new BlockPos(x, y, z))) && !trapdoor(level.getBlockState(new BlockPos(x, y, z)))
            || level.getBlockState(new BlockPos(x, y + 1, z)).getBlock() instanceof DoorBlock;
    }

    // ---- doors and gates on its way ----------------------------------------------------------------------------------

    /** a job walk's navigation that opens doors and gates on its way (ours, or MineColonies' for an employed drekki) */
    public interface JobNav {
        /** the doors and gates it opened, shut now */
        void closeDoors();
        /** it holds a door or gate open that it opened on its walk */
        boolean holdsDoors();
        /** tests: this door or gate opened by its walk */
        void openForTest(BlockPos p);
    }

    /** the doors and gates this walker opened, closed again once it is 2 blocks past them */
    public static final class Doors {
        final List<BlockPos> opened = new ArrayList<>();

        public boolean holds() { return !opened.isEmpty(); }

        public void tick(DrekkiEntity d, Path path) {
            Level l = d.level();
            if (walker(d) && path != null && !path.isDone()) {
                for (int i = Math.max(0, path.getNextNodeIndex() - 1); i <= Math.min(path.getNodeCount() - 1, path.getNextNodeIndex() + 1); i++) {
                    Node n = path.getNode(i);
                    for (int dy = 0; dy <= 1; dy++) {
                        BlockPos p = new BlockPos(n.x, n.y + dy, n.z);
                        BlockState s = l.getBlockState(p);
                        if (!openable(s) || s.getValue(net.minecraft.world.level.block.state.properties.BlockStateProperties.OPEN)) continue;
                        double dx = p.getX() + 0.5 - d.getX(), dz = p.getZ() + 0.5 - d.getZ();
                        if (dx * dx + dz * dz > 2.0 * 2.0 || !mayOpen.test(d, p)) continue;
                        BlockPos at = lower(s, p);
                        set(d, at, true);
                        if (!opened.contains(at)) opened.add(at);
                    }
                }
            }
            opened.removeIf(p -> {
                /* kept open while its path still leads through, or it stands in it; beside it with no path left (it gave up
                   by the gate) it closes it (2026-12-07: a wedged guard left a gate open) */
                AABB cell = new AABB(p).expandTowards(0, 1, 0);
                boolean walking = path != null && !path.isDone();
                if (d.isAlive() && walker(d) && (ahead(path, p) || d.getBoundingBox().intersects(cell) || walking && d.getBoundingBox().inflate(0.3).intersects(cell))) return false;
                if (!l.isLoaded(p) || !openable(l.getBlockState(p))) return true;
                if (!l.getEntities(d, new AABB(p).expandTowards(0, 1, 0), e -> e instanceof net.minecraft.world.entity.LivingEntity).isEmpty())
                    return false;  /* someone else stands in it: closed when they are out (itself: the walker check above) */
                set(d, p, false);
                return true;
            });
        }

        /** the path still leads through this door or gate */
        private static boolean ahead(Path path, BlockPos p) {
            if (path == null || path.isDone()) return false;
            for (int i = Math.max(0, path.getNextNodeIndex() - 1); i < path.getNodeCount(); i++) {
                Node n = path.getNode(i);
                if (n.x == p.getX() && n.z == p.getZ() && (n.y == p.getY() || n.y == p.getY() + 1)) return true;
            }
            return false;
        }

        /** opens this one as its walk does, on its list */
        public void open(DrekkiEntity d, BlockPos p) {
            BlockPos at = lower(d.level().getBlockState(p), p);
            set(d, at, true);
            if (!opened.contains(at)) opened.add(at);
        }

        /** every one it opened, shut now (the job ended, it was moved, it unloads); one someone stands in stays open and
         *  on the list, closed by the next tick that finds it empty (review 4, finding 4) */
        public void closeAll(DrekkiEntity d) {
            opened.removeIf(p -> {
                Level l = d.level();
                if (!l.isLoaded(p) || !openable(l.getBlockState(p))) return true;
                if (!l.getEntities(d, new AABB(p).expandTowards(0, 1, 0), e -> e instanceof net.minecraft.world.entity.LivingEntity).isEmpty()) return false;
                set(d, p, false);
                return true;
            });
        }

        private static BlockPos lower(BlockState s, BlockPos p) {
            return s.getBlock() instanceof DoorBlock && s.getValue(DoorBlock.HALF) == DoubleBlockHalf.UPPER ? p.below() : p;
        }

        private static void set(DrekkiEntity d, BlockPos p, boolean open) {
            Level l = d.level();
            BlockState s = l.getBlockState(p);
            if (s.getBlock() instanceof DoorBlock door) { door.setOpen(d, l, s, p, open); return; }  /* both halves, its sound and event */
            if (trapdoor(s)) {
                if (s.getValue(net.minecraft.world.level.block.TrapDoorBlock.OPEN) == open) return;
                l.setBlock(p, s.setValue(net.minecraft.world.level.block.TrapDoorBlock.OPEN, open), 10);
                l.playSound(null, p, open ? SoundEvents.WOODEN_TRAPDOOR_OPEN : SoundEvents.WOODEN_TRAPDOOR_CLOSE, SoundSource.BLOCKS, 1f, l.getRandom().nextFloat() * 0.1f + 0.9f);
                l.gameEvent(d, open ? GameEvent.BLOCK_OPEN : GameEvent.BLOCK_CLOSE, p);
                return;
            }
            if (!(s.getBlock() instanceof FenceGateBlock) || s.getValue(FenceGateBlock.OPEN) == open) return;
            l.setBlock(p, s.setValue(FenceGateBlock.OPEN, open), 10);
            l.playSound(null, p, open ? SoundEvents.FENCE_GATE_OPEN : SoundEvents.FENCE_GATE_CLOSE, SoundSource.BLOCKS, 1f, l.getRandom().nextFloat() * 0.1f + 0.9f);
            l.gameEvent(d, open ? GameEvent.BLOCK_OPEN : GameEvent.BLOCK_CLOSE, p);
        }
    }

    // ---- ladders ------------------------------------------------------------------------------------------------------

    /** on a ladder with the next node straight above or below: it climbs (0.2 a tick up, as a player's climb) or lets
     *  itself down, pulled to the ladder's column so it does not slide off the side */
    static void climb(DrekkiEntity d, Path path) {
        if (path == null || path.isDone() || !walker(d) || !d.onClimbable()) return;
        Node next = path.getNextNode();
        double cx = next.x + 0.5 - d.getX(), cz = next.z + 0.5 - d.getZ();
        if (Math.abs(cx) > 0.8 || Math.abs(cz) > 0.8) return;  /* stepping off it sideways: the move control does that */
        double dy = next.y - d.getY();
        if (dy > 0.05) d.setDeltaMovement(cx * 0.3, 0.2, cz * 0.3);
        else if (dy < -0.5) d.setDeltaMovement(cx * 0.3, -0.15, cz * 0.3);
        else return;
        d.getMoveControl().setWantedPosition(next.x + 0.5, next.y, next.z + 0.5, 0);  /* no walking into the wall meanwhile */
    }
}
