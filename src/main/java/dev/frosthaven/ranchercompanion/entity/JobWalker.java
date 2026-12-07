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
 * hitbox fits. It never places or breaks a block. Any other drekki (a hatchery's, a follower, a Create job, a wild or
 * hostile one) walks as before: no door, no gate, no ladder.
 */
public final class JobWalker {
    private JobWalker() {}

    /** a colony job's walker may open doors and gates here (set by the colony compat: inside its colony's land) */
    public static java.util.function.BiPredicate<DrekkiEntity, BlockPos> mayOpen = (d, p) -> false;

    /** the search range of an employed drekki's paths, in blocks (a colony's walks are longer than a pen's) */
    public static final float RANGE = 48;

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

    // ---- doors and gates on its way ----------------------------------------------------------------------------------

    /** the doors and gates this walker opened, closed again once it is 2 blocks past them */
    static final class Doors {
        final List<BlockPos> opened = new ArrayList<>();

        void tick(DrekkiEntity d, Path path) {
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
                if (d.isAlive() && walker(d) && (ahead(path, p) || d.getBoundingBox().inflate(0.3).intersects(new AABB(p).expandTowards(0, 1, 0)))) return false;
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
        void open(DrekkiEntity d, BlockPos p) {
            BlockPos at = lower(d.level().getBlockState(p), p);
            set(d, at, true);
            if (!opened.contains(at)) opened.add(at);
        }

        /** every one it opened, shut now (the job ended, it was moved, it unloads); one someone stands in stays open and
         *  on the list, closed by the next tick that finds it empty (review 4, finding 4) */
        void closeAll(DrekkiEntity d) {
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
