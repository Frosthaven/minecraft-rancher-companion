package dev.frosthaven.ranchercompanion.test;

import dev.frosthaven.ranchercompanion.block.HatcheryBlockEntity;
import dev.frosthaven.ranchercompanion.block.TroughBlock;
import dev.frosthaven.ranchercompanion.block.TroughBlockEntity;
import dev.frosthaven.ranchercompanion.compat.minecolonies.ColonyTestKit;
import dev.frosthaven.ranchercompanion.compat.minecolonies.stable.StableBuilderKit;
import dev.frosthaven.ranchercompanion.compat.minecolonies.stable.StableTestKit;
import dev.frosthaven.ranchercompanion.item.CreativeEggItem;
import dev.frosthaven.ranchercompanion.ranch.Ranch;
import dev.frosthaven.ranchercompanion.ranch.Roster;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * A real MineColonies builder builds the Drekki Stable's level 1 and upgrades it to 5 (spec, Part 2): the work orders
 * the hut window makes, a builder citizen fetching each level's materials from racks by its hut. At every level the
 * hatchery's drekki, its egg and the trough's food are still there. The server sprints (the builder places blocks at its
 * own pace). Namespace rancher_colonies, run with -PcolonyTests.
 */
@GameTestHolder("rancher_colonies")
@PrefixGameTestTemplate(false)
public final class StableBuilderTests {
    private StableBuilderTests() {}

    static final BlockPos BUILDER = new BlockPos(6, 1, 26), RACKS = new BlockPos(10, 1, 29);

    @GameTest(template = "field", timeoutTicks = 24000, batch = "stable_real_builder")
    public static void aBuilderBuildsAndUpgradesTheStable(GameTestHelper t) {
        if (ColonyJobTests.skip(t)) return;
        if (!Boolean.getBoolean("rancher_companion.test.real_builder")) { t.succeed(); return; }  /* minutes even sprinting: -PrealBuilder */
        var l = t.getLevel();
        ServerPlayer p = ColonyJobTests.player(t, "RealBuilder");
        Object c = StableTests.colony(t, p);
        Object stable = StableTestKit.hut(l, c, t.absolutePos(StableTests.BUILT_HUT));
        Object builder = StableBuilderKit.builder(l, c, t.absolutePos(BUILDER));
        StableBuilderKit.stock(l, builder, t.absolutePos(RACKS), 1);
        StableBuilderKit.requestUpgrade(stable, p, builder);
        if (Boolean.getBoolean("rancher_companion.test.sprint")) l.getServer().tickRateManager().requestGameToSprint(200000);  /* ends before the timeout */
        int[] level = {1};
        Roster.Entry[] e = {null};
        BlockPos[] tr = {null};
        t.succeedWhen(() -> {
            int now = StableTestKit.level(stable);
            if (now < level[0]) {
                if (t.getTick() % 2000 == 0) org.slf4j.LoggerFactory.getLogger("stable builder test").info("tick {}: {}", t.getTick(), StableBuilderKit.progress(stable, builder));
                throw new net.minecraft.gametest.framework.GameTestAssertException("building level " + level[0] + ": " + StableBuilderKit.progress(stable, builder));
            }
            BlockPos h = StableTestKit.hatchery(stable);
            if (e[0] == null) {  /* level 1 done: a drekki checked in, an egg in the nest, food in a trough */
                e[0] = SiteTests.hatch(t, p, h);
                Ranch.putEgg(p, h, CreativeEggItem.egg(1));
                tr[0] = StableTestKit.troughs(stable).get(0);
                TroughBlock.fill(l, tr[0], new ItemStack(Items.CARROT, 20));
            }
            GlobalPos at = GlobalPos.of(l.dimension(), h);
            if (!e[0].livesAt(at)) throw new AssertionError("level " + now + ": its drekki left (" + e[0].where + ")");
            if (!(l.getBlockEntity(h) instanceof HatcheryBlockEntity be && be.hasEgg())) throw new AssertionError("level " + now + ": the egg is gone");
            if (!(l.getBlockEntity(tr[0]) instanceof TroughBlockEntity tb && tb.items().get(0).getCount() == 20)) throw new AssertionError("level " + now + ": the trough's food is gone");
            if (now < 5) {
                level[0] = now + 1;
                StableBuilderKit.stock(l, builder, t.absolutePos(RACKS).offset(0, 0, 1 + now), level[0]);
                StableBuilderKit.requestUpgrade(stable, p, builder);
                throw new net.minecraft.gametest.framework.GameTestAssertException("upgrading to " + level[0]);
            }
            l.getServer().tickRateManager().stopSprinting();
            SiteTests.cleanUp(t, p);
            ColonyTestKit.delete((com.minecolonies.api.colony.IColony) c);
        });
    }

    /** the rancher at work in a built stable: a citizen walks in from the yard's way in, takes carrots from the hut and
     *  fills the Root drekki's trough */
    @GameTest(template = "field", timeoutTicks = 3000, batch = "stable_rancher")
    public static void theRancherFillsATroughFromTheHut(GameTestHelper t) {
        if (ColonyJobTests.skip(t)) return;
        var l = t.getLevel();
        ServerPlayer p = ColonyJobTests.player(t, "Rancher");
        Object c = StableTests.colony(t, p);
        Object stable = StableTestKit.hut(l, c, t.absolutePos(StableTests.BUILT_HUT));
        int top = Integer.getInteger("rancher_companion.test.stable_level", 5);  /* built level by level, as a colony upgrades it */
        String err = null;
        for (int lv = 1; lv <= top && err == null; lv++) err = StableTestKit.build(stable, lv);
        t.assertTrue(err == null, "built: " + err);
        BlockPos h = StableTestKit.hatchery(stable);
        Roster.Entry e = SiteTests.hatch(t, p, h);
        var d = Ranch.liveOf(e.id);
        d.setLook(2, d.line(), dev.frosthaven.ranchercompanion.look.Diet.ROOT.ordinal(), d.astral(), d.horn());
        Ranch.touch(d);
        StableTestKit.stock(stable, new ItemStack(Items.CARROT, 48));
        dev.frosthaven.ranchercompanion.compat.minecolonies.stable.StableSelfKit.rancher(l, stable);
        t.succeedWhen(() -> {
            boolean filled = StableTestKit.troughs(stable).stream().anyMatch(q -> l.getBlockEntity(q) instanceof TroughBlockEntity tb && tb.items().get(0).is(Items.CARROT));
            if (!filled) throw new net.minecraft.gametest.framework.GameTestAssertException("not filled yet: " + dev.frosthaven.ranchercompanion.compat.minecolonies.stable.StableSelfKit.rancherInfo(stable));
            SiteTests.cleanUp(t, p);
            ColonyTestKit.delete((com.minecolonies.api.colony.IColony) c);
        });
    }
}
