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
        /* -PrealBuilderFrom=N -PrealBuilderTo=M: the levels below N placed at once, the builder builds N to M */
        int from = Integer.getInteger("rancher_companion.test.real_builder_from", 1), to = Integer.getInteger("rancher_companion.test.real_builder_to", 5);
        for (int lv = 1; lv < from; lv++) t.assertTrue(StableTestKit.build(stable, lv) == null, "level " + lv + " placed");
        StableBuilderKit.stock(l, builder, t.absolutePos(RACKS), from);
        StableBuilderKit.requestUpgrade(stable, p, builder);
        if (Boolean.getBoolean("rancher_companion.test.sprint")) l.getServer().tickRateManager().requestGameToSprint(200000);  /* ends before the timeout */
        int[] level = {from};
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
                dev.frosthaven.ranchercompanion.ranch.Nest.putEgg(p, h, CreativeEggItem.egg(1));
                tr[0] = StableTestKit.troughs(stable).get(0);
                TroughBlock.fill(l, tr[0], new ItemStack(Items.CARROT, 20));
            }
            GlobalPos at = GlobalPos.of(l.dimension(), h);
            if (!e[0].livesAt(at)) throw new AssertionError("level " + now + ": its drekki left (" + e[0].where + ")");
            if (!(l.getBlockEntity(h) instanceof HatcheryBlockEntity be && be.hasEgg())) throw new AssertionError("level " + now + ": the egg is gone");
            if (!(l.getBlockEntity(tr[0]) instanceof TroughBlockEntity tb && tb.items().get(0).getCount() == 20)) throw new AssertionError("level " + now + ": the trough's food is gone");
            /* the mailbox from level 3 (the colony owner's), the board from level 4 (ownerless, 7 quests), one each */
            String post = dev.frosthaven.ranchercompanion.compat.minecolonies.stable.StableSelfKit.postCorner(stable, p);
            if (post != null) throw new AssertionError("level " + now + ": " + post);
            if (now >= 3 && StableBoardTests.find(l, stable, dev.frosthaven.ranchercompanion.block.MailboxBlock.class).size() != 1) throw new AssertionError("level " + now + ": not one mailbox");
            if (now >= 4 && StableBoardTests.find(l, stable, dev.frosthaven.ranchercompanion.block.AdventureBoardBlock.class).size() != 6) throw new AssertionError("level " + now + ": not one board of six parts");
            org.slf4j.LoggerFactory.getLogger("stable builder test").info("level {} built by the builder: {}", now, StableBuilderKit.progress(stable, builder));
            if (now < to) {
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

    /** a citizen's path (MineColonies' own search) from outside the yard's way in to the hut, leg by leg, at levels 1 and
     *  5: a stall the colony's pathing cannot enter leaves the rancher behind the back wall */
    @GameTest(template = "field", timeoutTicks = 400, batch = "stable_paths")
    public static void aCitizenWalksFromTheGateToTheHut(GameTestHelper t) {
        if (ColonyJobTests.skip(t)) return;
        var l = t.getLevel();
        ServerPlayer p = ColonyJobTests.player(t, "Walker");
        Object c = StableTests.colony(t, p);
        Object stable = StableTestKit.hut(l, c, t.absolutePos(StableTests.BUILT_HUT));
        StringBuilder bad = new StringBuilder();
        boolean spawned = false;
        for (int lv = 1; lv <= 5; lv++) {
            t.assertTrue(StableTestKit.build(stable, lv) == null, "level " + lv + " built");
            if (!spawned) { dev.frosthaven.ranchercompanion.compat.minecolonies.stable.StableSelfKit.rancher(l, stable); spawned = true; }
            if (lv != 1 && lv != 5) continue;
            org.slf4j.LoggerFactory.getLogger("stable paths").info("level {} probe {}", lv, dev.frosthaven.ranchercompanion.compat.minecolonies.stable.StableSelfKit.probe(stable));
            BlockPos h = StableTestKit.hatchery(stable);
            int depth = dev.frosthaven.ranchercompanion.compat.minecolonies.stable.StableSelfKit.depth(lv), gate = dev.frosthaven.ranchercompanion.compat.minecolonies.stable.StableSelfKit.gate(lv);
            BlockPos[][] legs = {{h.offset(0, 0, gate + 2), h.offset(0, 0, gate - 1)}, {h.offset(0, 0, gate - 1), h.offset(0, 0, depth + 2)},
                {h.offset(0, 0, depth + 2), h.offset(0, 0, depth)}, {h.offset(0, 0, depth), h.offset(-4, 0, 3)}, {h.offset(0, 0, gate + 2), h.offset(-4, 0, 3)}};  /* from the north: the rancher tests below (this hut has no ground north of it) */
            for (BlockPos[] leg : legs) {
                String r = dev.frosthaven.ranchercompanion.compat.minecolonies.stable.StableSelfKit.path(stable, leg[0], leg[1]);
                org.slf4j.LoggerFactory.getLogger("stable paths").info("level {} {} -> {}: {}", lv, leg[0].subtract(h).toShortString(), leg[1].subtract(h).toShortString(), r);
                if (!r.equals("ok")) bad.append("L").append(lv).append(' ').append(leg[0].subtract(h).toShortString()).append(" -> ").append(leg[1].subtract(h).toShortString()).append(": ").append(r).append("; ");
            }
        }
        SiteTests.cleanUp(t, p);
        ColonyTestKit.delete((com.minecolonies.api.colony.IColony) c);
        t.assertTrue(bad.isEmpty(), bad.toString());
        t.succeed();
    }

    /** the rancher at work in a built stable: a citizen arriving from behind the stall (north, where the closed back wall
     *  once stopped MineColonies' path search: Part 2 review, finding 7) walks in, takes carrots from the hut and fills
     *  the Root drekki's trough standing by it; at level 1, then again after the upgrades to level 5 */
    @GameTest(template = "field", timeoutTicks = 4000, batch = "stable_rancher")
    public static void theRancherFillsATroughFromTheHut(GameTestHelper t) {
        if (ColonyJobTests.skip(t)) return;
        var l = t.getLevel();
        ServerPlayer p = ColonyJobTests.player(t, "Rancher");
        Object c = StableTests.colony(t, p);
        Object stable = StableTestKit.hut(l, c, t.absolutePos(NORTH_HUT));
        t.assertTrue(StableTestKit.build(stable, 1) == null, "level 1 built");
        BlockPos h = StableTestKit.hatchery(stable);
        Roster.Entry e = SiteTests.hatch(t, p, h);
        var d = Ranch.liveOf(e.id);
        d.setLook(2, d.line(), dev.frosthaven.ranchercompanion.look.Diet.ROOT.ordinal(), d.astral(), d.horn());
        Ranch.touch(d);
        StableTestKit.stock(stable, new ItemStack(Items.CARROT, 48));
        dev.frosthaven.ranchercompanion.compat.minecolonies.stable.StableSelfKit.rancher(l, stable, new BlockPos(0, 0, -6));
        int[] level = {1};
        t.succeedWhen(() -> {
            BlockPos filled = StableTestKit.troughs(stable).stream().filter(q -> l.getBlockEntity(q) instanceof TroughBlockEntity tb && tb.items().get(0).is(Items.CARROT)).findFirst().orElse(null);
            if (filled == null) throw new net.minecraft.gametest.framework.GameTestAssertException("level " + level[0] + " not filled yet: " + dev.frosthaven.ranchercompanion.compat.minecolonies.stable.StableSelfKit.rancherInfo(stable));
            BlockPos r = dev.frosthaven.ranchercompanion.compat.minecolonies.stable.StableSelfKit.rancherAt(stable);
            t.assertTrue(r != null && r.distSqr(filled) <= 16, "level " + level[0] + ": filled standing by the trough (" + r + " to " + filled + ")");
            if (level[0] == 1) {  /* upgrades to 5 (the troughs kept), the food taken out, the rancher sent behind the stall again */
                for (int lv = 2; lv <= 5; lv++) t.assertTrue(StableTestKit.build(stable, lv) == null, "level " + lv + " built");
                for (BlockPos q : StableTestKit.troughs(stable)) if (l.getBlockEntity(q) instanceof TroughBlockEntity tb) tb.items().set(0, ItemStack.EMPTY);
                StableTestKit.stock(stable, new ItemStack(Items.CARROT, 48));
                dev.frosthaven.ranchercompanion.compat.minecolonies.stable.StableSelfKit.moveRancher(stable, h.offset(0, 0, -6));
                level[0] = 5;
                throw new net.minecraft.gametest.framework.GameTestAssertException("level 5 next");
            }
            SiteTests.cleanUp(t, p);
            ColonyTestKit.delete((com.minecolonies.api.colony.IColony) c);
        });
    }

    static final BlockPos NORTH_HUT = new BlockPos(10, 1, 12);
}
