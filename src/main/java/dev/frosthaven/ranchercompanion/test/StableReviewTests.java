package dev.frosthaven.ranchercompanion.test;

import dev.frosthaven.ranchercompanion.block.DrekkiBlocks;
import dev.frosthaven.ranchercompanion.block.HatcheryBlock;
import dev.frosthaven.ranchercompanion.block.HatcheryBlockEntity;
import dev.frosthaven.ranchercompanion.block.TroughBlock;
import dev.frosthaven.ranchercompanion.block.TroughBlockEntity;
import dev.frosthaven.ranchercompanion.compat.minecolonies.ColonyTestKit;
import dev.frosthaven.ranchercompanion.compat.minecolonies.stable.StableTestKit;
import dev.frosthaven.ranchercompanion.ranch.Roster;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * The Drekki Stable's Phase 3 review fixes that need MineColonies (namespace rancher_colonies, run with -PcolonyTests):
 * another player's hatchery on the stable's spot is never the stable's (finding 1); MineColonies' recipe improvement
 * never makes colony barding or bags cheaper (finding 3).
 */
@GameTestHolder("rancher_colonies")
@PrefixGameTestTemplate(false)
public final class StableReviewTests {
    private StableReviewTests() {}

    @GameTest(template = "field", timeoutTicks = 200, batch = "stable_foreign")
    public static void anotherPlayersHatcheryOnTheSpotIsNotTheStables(GameTestHelper t) {
        if (ColonyJobTests.skip(t)) return;
        ServerLevel l = t.getLevel();
        ServerPlayer p = StableTests.player(t, "Mayor"), x = StableTests.player(t, "Neighbor");
        Object c = StableTests.colony(t, p);
        try {
            for (int dx = -3; dx <= 3; dx++) for (int dz = -3; dz <= 3; dz++) t.setBlock(new BlockPos(16 + dx, 0, 16 + dz), net.minecraft.world.level.block.Blocks.STONE);
            BlockPos h = t.absolutePos(new BlockPos(16, 1, 16)), tr = h.offset(2, 0, 0);
            l.setBlockAndUpdate(h, DrekkiBlocks.HATCHERY.get().defaultBlockState());
            ((HatcheryBlockEntity) l.getBlockEntity(h)).claim(x.getUUID());
            l.setBlockAndUpdate(tr, DrekkiBlocks.TROUGH.get().defaultBlockState());
            ((TroughBlockEntity) l.getBlockEntity(tr)).reown(x.getUUID());
            Roster.Entry e = SiteTests.hatch(t, x, h);
            Object b = StableTestKit.stable(l, c, t.absolutePos(new BlockPos(20, 1, 20)), 1, h, List.of(tr));
            t.assertFalse(StableTestKit.registered(b), "the neighbor's hatchery on the spot is not the stable's (no border, raid hold or rancher)");
            t.assertTrue(x.getUUID().equals(((HatcheryBlockEntity) l.getBlockEntity(h)).owner()), "the hatchery stays the neighbor's");
            StableTestKit.destroy(b);
            t.assertTrue(l.getBlockState(h).getBlock() instanceof HatcheryBlock, "the stable's removal leaves the neighbor's hatchery");
            t.assertTrue(l.getBlockState(tr).getBlock() instanceof TroughBlock, "and the neighbor's trough");
            t.assertTrue(e.where == Roster.Where.HOME, "the neighbor's drekki stays at home there (" + e.where + ")");
            SiteTests.cleanUp(t, x);
            t.succeed();
        } finally { ColonyTestKit.delete((com.minecolonies.api.colony.IColony) c); }
    }

    @GameTest(template = "floor", timeoutTicks = 20, batch = "stable_reduce")
    public static void colonyCraftersNeverMakeGearCheaper(GameTestHelper t) {
        if (ColonyJobTests.skip(t)) return;
        var tag = net.minecraft.tags.ItemTags.create(net.minecraft.resources.ResourceLocation.fromNamespaceAndPath("minecolonies", "reduceable_product_excluded"));
        java.util.List<net.minecraft.world.item.Item> gear = new java.util.ArrayList<>();
        dev.frosthaven.ranchercompanion.item.DrekkiItems.BARDING.values().forEach(b -> gear.add(b.get()));
        dev.frosthaven.ranchercompanion.item.DrekkiItems.BAGS.forEach(b -> gear.add(b.get()));
        for (var i : gear) t.assertTrue(new net.minecraft.world.item.ItemStack(i).is(tag), i + " is kept out of MineColonies' recipe improvement");
        t.assertTrue(new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.GLOWSTONE).is(tag), "MineColonies' own entries stay (replace: false)");
        t.succeed();
    }
}
