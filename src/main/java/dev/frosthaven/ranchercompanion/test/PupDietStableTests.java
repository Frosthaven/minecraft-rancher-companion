package dev.frosthaven.ranchercompanion.test;

import dev.frosthaven.ranchercompanion.block.TroughBlockEntity;
import dev.frosthaven.ranchercompanion.compat.minecolonies.ColonyTestKit;
import dev.frosthaven.ranchercompanion.compat.minecolonies.stable.StableTestKit;
import dev.frosthaven.ranchercompanion.entity.DrekkiEntity;
import dev.frosthaven.ranchercompanion.life.DietPick;
import dev.frosthaven.ranchercompanion.look.Diet;
import dev.frosthaven.ranchercompanion.ranch.Ranch;
import dev.frosthaven.ranchercompanion.ranch.Roster;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * A pup's diet pick at a Drekki Stable (spec, Pup diet pick; Shane, 2026-12-07: "If random we shouldn't just grab
 * seeds"): a Random pup makes every diet needed, so the rancher keeps all four troughs, one diet each; a picked pup
 * counts only for its pick; a diet the colony lacks leaves only its own trough empty. Namespace rancher_colonies
 * (-PcolonyTests).
 */
@GameTestHolder("rancher_colonies")
@PrefixGameTestTemplate(false)
public final class PupDietStableTests {
    private PupDietStableTests() {}

    @GameTest(template = "field", timeoutTicks = 200, batch = "stable_diet_pick")
    public static void aRandomPupNeedsEveryDietAPickedOneItsPick(GameTestHelper t) {
        if (ColonyJobTests.skip(t)) return;
        var l = t.getLevel();
        ServerPlayer p = StableTests.player(t, "DietChief");
        Object c = StableTests.colony(t, p);
        try {
            Object b = StableTestKit.hut(l, c, t.absolutePos(StableTests.BUILT_HUT));
            t.assertTrue(StableTestKit.build(b, 1) == null, "level 1 built (four troughs)");
            BlockPos h = StableTestKit.hatchery(b);
            t.assertTrue(StableTestKit.troughs(b).size() == 4, "four troughs: " + StableTestKit.troughs(b).size());
            t.assertTrue(StableTestKit.needed(b).isEmpty(), "no drekki: nothing needed");
            Roster.Entry one = SiteTests.hatch(t, p, h);
            t.assertTrue(StableTestKit.needed(b).equals(EnumSet.allOf(Diet.class)), "one Random pup: every diet " + StableTestKit.needed(b));
            var serving = StableTestKit.serving(b);
            t.assertTrue(serving.size() == 4 && new HashSet<>(serving.values()).size() == 4, "all four troughs, one diet each: " + serving);
            DrekkiEntity d = Ranch.liveOf(one.id);
            t.assertTrue(DietPick.set(p, d, Diet.COOKED.ordinal() + 1), "its owner picks Cooked");
            t.assertTrue(StableTestKit.needed(b).equals(EnumSet.of(Diet.COOKED)), "only picked pups: only their picks " + StableTestKit.needed(b));
            Roster.Entry two = SiteTests.hatch(t, p, h);
            DietPick.set(p, Ranch.liveOf(two.id), Diet.ROOT.ordinal() + 1);
            t.assertTrue(StableTestKit.needed(b).equals(EnumSet.of(Diet.COOKED, Diet.ROOT)), "two picks: both " + StableTestKit.needed(b));
            t.assertTrue(StableTestKit.serving(b).values().containsAll(List.of(Diet.COOKED, Diet.ROOT)), "a trough serves each pick: " + StableTestKit.serving(b));
            DietPick.set(p, Ranch.liveOf(two.id), DietPick.RANDOM);
            t.assertTrue(StableTestKit.needed(b).equals(EnumSet.allOf(Diet.class)), "one back on Random: every diet again");
            SiteTests.cleanUp(t, p);
            t.succeed();
        } finally { ColonyTestKit.delete((com.minecolonies.api.colony.IColony) c); }
    }

    /** the real rancher with a Random pup: beef, wheat and carrots in the hut, no cooked food anywhere: three troughs
     *  fill, the Cooked one stays empty and does not hold the others up */
    @GameTest(template = "field", timeoutTicks = 4000, batch = "stable_diet_rancher")
    public static void aMissingDietLeavesOnlyItsTroughEmpty(GameTestHelper t) {
        if (ColonyJobTests.skip(t)) return;
        var l = t.getLevel();
        ServerPlayer p = ColonyJobTests.player(t, "DietRancher");
        Object c = StableTests.colony(t, p);
        Object stable = StableTestKit.hut(l, c, t.absolutePos(StableBuilderTests.NORTH_HUT));
        t.assertTrue(StableTestKit.build(stable, 1) == null, "level 1 built");
        SiteTests.hatch(t, p, StableTestKit.hatchery(stable));
        for (var food : List.of(Items.BEEF, Items.WHEAT, Items.CARROT)) StableTestKit.stock(stable, new ItemStack(food, 64));
        dev.frosthaven.ranchercompanion.compat.minecolonies.stable.StableSelfKit.rancher(l, stable, new BlockPos(0, 0, -6));
        t.succeedWhen(() -> {
            EnumSet<Diet> held = EnumSet.noneOf(Diet.class);
            for (BlockPos q : StableTestKit.troughs(stable))
                if (l.getBlockEntity(q) instanceof TroughBlockEntity tb && !tb.items().get(0).isEmpty()) held.add(dev.frosthaven.ranchercompanion.FoodDiets.of(tb.items().get(0)));
            if (!held.equals(EnumSet.of(Diet.RAW, Diet.SEED, Diet.ROOT)))
                throw new GameTestAssertException("filled so far " + held + ": " + dev.frosthaven.ranchercompanion.compat.minecolonies.stable.StableSelfKit.rancherInfo(stable));
            SiteTests.cleanUp(t, p);
            ColonyTestKit.delete((com.minecolonies.api.colony.IColony) c);
        });
    }
}
