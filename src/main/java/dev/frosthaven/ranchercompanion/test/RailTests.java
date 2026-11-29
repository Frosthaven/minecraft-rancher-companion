package dev.frosthaven.ranchercompanion.test;

import dev.frosthaven.ranchercompanion.RancherCompanion;
import dev.frosthaven.ranchercompanion.entity.DrekkiEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.pathfinder.Path;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** drekki keep off rails and train tracks (Shane, 2026-11-28): a way around or under is taken; with none, they cross */
@GameTestHolder(RancherCompanion.ID)
@PrefixGameTestTemplate(false)
public final class RailTests {
    private RailTests() {}

    private static boolean onRail(GameTestHelper t, Path path) {
        for (int i = 0; i < path.getNodeCount(); i++)
            if (t.getLevel().getBlockState(path.getNode(i).asBlockPos()).is(net.minecraft.tags.BlockTags.RAILS)) return true;
        return false;
    }

    @GameTest(template = "floor", timeoutTicks = 40)
    public static void aDrekkiWalksAroundRailsAndCrossesOnlyWhenItMust(GameTestHelper t) {
        /* walled in: the test world has ground all round, so the only ways across are the gap and the rails */
        /* the floor template is 13 x 13 of air on the test world's ground: y 0 is the level it stands at */
        for (int i = -1; i <= 13; i++) for (int y = 0; y <= 2; y++)
            for (BlockPos w : new BlockPos[]{new BlockPos(i, y, -1), new BlockPos(i, y, 13), new BlockPos(-1, y, i), new BlockPos(13, y, i)}) t.setBlock(w, Blocks.BARRIER);
        for (int x = 0; x <= 12; x++) if (x != 2) t.setBlock(new BlockPos(x, 0, 6), Blocks.RAIL);
        DrekkiEntity d = new DrekkiEntity(RancherCompanion.DREKKI.get(), t.getLevel());
        BlockPos from = t.absolutePos(new BlockPos(6, 0, 2)), to = t.absolutePos(new BlockPos(6, 0, 10));
        d.moveTo(from.getX() + 0.5, from.getY(), from.getZ() + 0.5, 0, 0);
        t.getLevel().addFreshEntity(d);
        d.setOnGround(true);  /* ground navigation plans only from the ground; a new entity has not landed yet */
        Path around = d.getNavigation().createPath(to, 0);
        t.assertTrue(around != null && around.canReach(), "a way to the far side");
        t.assertFalse(onRail(t, around), "through the gap, not over the rails");
        t.setBlock(new BlockPos(2, 0, 6), Blocks.RAIL);
        d.getNavigation().stop();
        Path over = d.getNavigation().createPath(to, 0);
        t.assertTrue(over != null && over.canReach() && onRail(t, over), "no gap: it still crosses ("
            + (over == null ? "no path" : "reach " + over.canReach() + ", " + over.getNodeCount() + " nodes to " + over.getEndNode() + ", malus " + d.getPathfindingMalus(net.minecraft.world.level.pathfinder.PathType.RAIL)
            + ", follow " + d.getAttributeValue(net.minecraft.world.entity.ai.attributes.Attributes.FOLLOW_RANGE)) + ")");
        d.discard();
        t.succeed();
    }
}
