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
 * never makes colony barding or bags cheaper (finding 3); the Stable tab sends each viewer only their own drekki (finding
 * 6); a builder's finished REMOVE work order and a whole citizen's reload (finding 10).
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

    @GameTest(template = "field", timeoutTicks = 200, batch = "stable_rows")
    public static void theStableTabSendsEachViewerOnlyTheirOwn(GameTestHelper t) {
        if (ColonyJobTests.skip(t)) return;
        ServerLevel l = t.getLevel();
        ServerPlayer p = StableTests.player(t, "Viewer"), q = StableTests.player(t, "Other");
        Object c = StableTests.colony(t, p);
        try {
            Object b = StableTests.handStable(t, c, 1);
            BlockPos h = StableTestKit.hatchery(b), own = t.absolutePos(new BlockPos(4, 1, 4));
            for (int dx = -2; dx <= 2; dx++) for (int dz = -2; dz <= 2; dz++) t.setBlock(new BlockPos(4 + dx, 0, 4 + dz), net.minecraft.world.level.block.Blocks.STONE);
            l.setBlockAndUpdate(own, DrekkiBlocks.HATCHERY.get().defaultBlockState());
            ((HatcheryBlockEntity) l.getBlockEntity(own)).claim(q.getUUID());
            SiteTests.hatch(t, p, h);
            Roster.Entry theirs = SiteTests.hatch(t, q, own);
            var r = dev.frosthaven.ranchercompanion.ranch.Ranch.roster(l.getServer());
            r.move(theirs, Roster.Where.HOME, StableTestKit.at(b));  /* the other player's drekki checked in at the stable */
            int[] v = StableTestKit.view(b);
            t.assertTrue(v[0] == 2 && v[1] == 0, "the view every member gets: the count only, no names, owners or places (" + v[0] + " drekki, " + v[1] + " bytes more)");
            t.assertTrue(StableTestKit.rows(b, p.getUUID()) == 1 && StableTestKit.rows(b, q.getUUID()) == 1, "each viewer's own packet: their own drekki");
            SiteTests.cleanUp(t, p);
            SiteTests.cleanUp(t, q);
            t.succeed();
        } finally { ColonyTestKit.delete((com.minecolonies.api.colony.IColony) c); }
    }

    @GameTest(template = "field", timeoutTicks = 200, batch = "stable_remove_order")
    public static void aBuildersRemoveOrderClearsTheStable(GameTestHelper t) {
        if (ColonyJobTests.skip(t)) return;
        ServerLevel l = t.getLevel();
        ServerPlayer p = StableTests.player(t, "Wrecker");
        Object c = StableTests.colony(t, p);
        try {
            Object b = StableTests.handStable(t, c, 1);
            BlockPos h = StableTestKit.hatchery(b);
            Roster.Entry home = SiteTests.hatch(t, p, h);
            var worker = StableGearTests.drekki(t, p, h, c, 3, dev.frosthaven.ranchercompanion.look.Astral.LUNAR, dev.frosthaven.ranchercompanion.ranch.ColonyRules.GUARD);
            Roster.Entry job = dev.frosthaven.ranchercompanion.ranch.Ranch.roster(l.getServer()).get(worker.drekkiId());
            t.assertTrue(job.where == Roster.Where.WORK, "employed from the stable");
            dev.frosthaven.ranchercompanion.compat.minecolonies.stable.StableReviewKit.removeOrderDone(b);
            t.assertTrue(home.where == Roster.Where.NONE, "the REMOVE order done: its drekki at No hatchery (" + home.where + ")");
            t.assertTrue(job.where != Roster.Where.WORK, "and the job of the one based there ended (" + job.where + ")");
            t.assertFalse(l.getBlockState(h).getBlock() instanceof HatcheryBlock, "no working hatchery left");
            t.assertFalse(StableTestKit.registered(b), "the stable no longer known by its hatchery");
            SiteTests.cleanUp(t, p);
            t.succeed();
        } finally { ColonyTestKit.delete((com.minecolonies.api.colony.IColony) c); }
    }

    @GameTest(template = "floor", timeoutTicks = 40, batch = "stable_citizen_reload")
    public static void drekkiHappinessSurvivesACitizenReload(GameTestHelper t) {
        if (ColonyJobTests.skip(t)) return;
        ServerPlayer p = StableTests.player(t, "Mayor2");
        var c = ColonyTestKit.colony(t.getLevel(), t.absolutePos(new BlockPos(1, 1, 1)), p);
        try {
            Object citizen = dev.frosthaven.ranchercompanion.compat.minecolonies.stable.StableReviewKit.happyCitizen(c);
            double[] v = dev.frosthaven.ranchercompanion.compat.minecolonies.stable.StableReviewKit.afterCitizenReload(citizen, t.getLevel().registryAccess());
            t.assertTrue(Math.abs(v[0] - ColonyTestKit.expectedHappiness(1)) < 1e-6, "Drekki Companions kept over the citizen's save and load (" + v[0] + ")");
            t.assertTrue(Math.abs(v[1] - 1.5) < 1e-6, "Petted a drekki kept over the citizen's save and load (" + v[1] + ")");
            t.succeed();
        } finally { ColonyTestKit.delete(c); }
    }
}
