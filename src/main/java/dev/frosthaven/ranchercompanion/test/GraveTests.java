package dev.frosthaven.ranchercompanion.test;

import dev.frosthaven.ranchercompanion.compat.minecolonies.graves.ColonyGraves;
import dev.frosthaven.ranchercompanion.compat.minecolonies.graves.DecayGraveBlock;
import dev.frosthaven.ranchercompanion.compat.minecolonies.graves.GraveTestKit;
import dev.frosthaven.ranchercompanion.item.LookSwapRecipe;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * The decorative MineColonies graves (Shane, 2026-12-21). Their own namespace: {@code ./gradlew runGameTestServer
 * -PgraveTests} with MineColonies and its libraries in run/mods. The colony test runs three days of game ticks at sprint
 * speed (a grave decays by colony ticks, which the time command does not pass), and adds a day to the clock each 24000.
 */
@GameTestHolder("rancher_graves")
@PrefixGameTestTemplate(false)
public final class GraveTests {
    private GraveTests() {}

    private static final org.slf4j.Logger LOG = org.slf4j.LoggerFactory.getLogger("grave tests");
    static final int DAY = 24000, DAYS = 3;

    static boolean skip(GameTestHelper t) {
        if (ModList.get().isLoaded("minecolonies")) return false;
        t.succeed();
        return true;
    }

    @GameTest(template = "floor", timeoutTicks = 60)
    public static void graveRecipesSwapAndKeepTheirLook(GameTestHelper t) {
        if (skip(t)) return;
        ItemStack p = new ItemStack(Items.POLISHED_ANDESITE), s = new ItemStack(Items.POLISHED_ANDESITE_SLAB), e = ItemStack.EMPTY;
        var g = CraftedTombTests.recipe(t, 3, 3, List.of(e, e, e, p, e, e, s, s, s));
        t.assertTrue(g.isPresent() && g.get().id().equals(ResourceLocation.fromNamespaceAndPath("rancher_companion", "colony_grave")), "the grave's recipe, no other: " + g.map(x -> x.id()));
        ItemStack fresh = CraftedTombTests.craft(t, g.get(), 3, 3, List.of(e, e, e, p, e, e, s, s, s));
        t.assertTrue(fresh.is(ColonyGraves.GRAVE_ITEM.get()) && !LookSwapRecipe.swapped(fresh, DecayGraveBlock.DECAYED), "a fresh grave: " + fresh.getComponentsPatch());
        var n = CraftedTombTests.recipe(t, 3, 3, List.of(s, s, s, e, p, e, s, s, s));
        t.assertTrue(n.isPresent() && n.get().id().equals(ResourceLocation.fromNamespaceAndPath("rancher_companion", "colony_named_grave")), "the named grave's recipe, no other: " + n.map(x -> x.id()));
        ItemStack decayed = CraftedTombTests.swap(t, fresh);
        t.assertTrue(decayed.is(ColonyGraves.GRAVE_ITEM.get()) && LookSwapRecipe.swapped(decayed, DecayGraveBlock.DECAYED), "fresh to decayed");
        t.assertTrue(ItemStack.isSameItemSameComponents(CraftedTombTests.swap(t, decayed), fresh), "decayed to fresh: the same item as before");
        t.assertTrue(CraftedTombTests.alone(t, new ItemStack(ColonyGraves.NAMED_GRAVE_ITEM.get())).isEmpty(), "the named grave has one look: no recipe alone");
        /* placed outside any colony and mined: the same look back; no block entity, so nothing of MineColonies holds it */
        BlockPos a = new BlockPos(1, 0, 2), b = new BlockPos(4, 0, 2), c = new BlockPos(7, 0, 2);
        CraftedTombTests.place(t, CraftedTombTests.miner(t), fresh.copy(), a);
        CraftedTombTests.place(t, CraftedTombTests.miner(t), decayed.copy(), b);
        CraftedTombTests.place(t, CraftedTombTests.miner(t), new ItemStack(ColonyGraves.NAMED_GRAVE_ITEM.get()), c);
        t.assertTrue(!t.getLevel().getBlockState(t.absolutePos(a)).getValue(DecayGraveBlock.DECAYED) && t.getLevel().getBlockState(t.absolutePos(b)).getValue(DecayGraveBlock.DECAYED),
            "each places with its look");
        for (BlockPos r : new BlockPos[]{a, b, c}) t.assertTrue(t.getLevel().getBlockEntity(t.absolutePos(r)) == null, "no block entity at " + r);
        t.assertTrue(ItemStack.isSameItemSameComponents(CraftedTombTests.mine(t, a, ColonyGraves.GRAVE_ITEM.get()), fresh), "mined fresh: fresh");
        t.assertTrue(ItemStack.isSameItemSameComponents(CraftedTombTests.mine(t, b, ColonyGraves.GRAVE_ITEM.get()), decayed), "mined decayed: decayed");
        t.assertTrue(CraftedTombTests.mine(t, c, ColonyGraves.NAMED_GRAVE_ITEM.get()).getCount() == 1, "mined named grave: itself");
        t.succeed();
    }

    /** in a colony with a gravedigger, beside a real grave: three days on, ours stand as placed and the colony never lists
     *  them; the real grave decays and goes, as always. A GameTest colony is inactive (no member near), so the test runs
     *  MineColonies' grave tick itself every 500 ticks; the live colony with a player and a working gravedigger is the
     *  client run's (client/SelfTestCrafted) */
    @GameTest(template = "floor", timeoutTicks = DAY * DAYS + 2000, batch = "graves_days")
    public static void craftedGravesStayInAColonyWithAGravedigger(GameTestHelper t) {
        if (skip(t)) return;
        ServerPlayer owner = ColonyJobTests.player(t, "Mourner");
        Object colony = GraveTestKit.colonyWithGravedigger(t.getLevel(), t.absolutePos(new BlockPos(1, 1, 1)), t.absolutePos(new BlockPos(8, 1, 8)), owner);
        BlockPos real = GraveTestKit.citizenDies(t.getLevel(), colony, t.absolutePos(new BlockPos(2, 0, 6)));
        t.assertTrue(real != null && GraveTestKit.listed(colony).contains(real), "a citizen's death made a real grave, which the colony lists: " + real);
        ItemStack fresh = new ItemStack(ColonyGraves.GRAVE_ITEM.get()), decayed = LookSwapRecipe.other(fresh, DecayGraveBlock.DECAYED);
        BlockPos[] ours = {new BlockPos(5, 0, 3), new BlockPos(6, 0, 3), new BlockPos(7, 0, 3)};
        CraftedTombTests.place(t, owner, fresh.copy(), ours[0]);
        CraftedTombTests.place(t, owner, decayed.copy(), ours[1]);
        CraftedTombTests.place(t, owner, new ItemStack(ColonyGraves.NAMED_GRAVE_ITEM.get()), ours[2]);
        var states = java.util.Arrays.stream(ours).map(r -> t.getLevel().getBlockState(t.absolutePos(r))).toList();
        t.assertTrue(states.get(0).is(ColonyGraves.GRAVE.get()) && states.get(1).getValue(DecayGraveBlock.DECAYED) && states.get(2).is(ColonyGraves.NAMED_GRAVE.get()), "placed: " + states);
        t.getLevel().getServer().tickRateManager().requestGameToSprint(DAY * DAYS + 1000);
        long start = t.getLevel().getGameTime();
        long[] realGone = {-1};
        t.onEachTick(() -> {
            long n = t.getLevel().getGameTime() - start;
            if (n > 0 && n % DAY == 0) t.getLevel().setDayTime(t.getLevel().getDayTime() + DAY);  /* a day on the clock too */
            if (n > 0 && n % 500 == 0) GraveTestKit.graveTick(colony);  /* the colony's grave tick, as with a member near */
            for (BlockPos r : ours) {
                BlockPos at = t.absolutePos(r);
                if (GraveTestKit.listed(colony).contains(at)) t.fail("the colony lists our grave at " + r + " after " + n + " ticks");
            }
            if (realGone[0] < 0 && !GraveTestKit.realGrave(t.getLevel(), real)) {
                realGone[0] = n;
                LOG.info("[grave test] the real grave left after {} ticks (buried in the graveyard: {})", n, GraveTestKit.buried(t.getLevel(), t.absolutePos(new BlockPos(8, 1, 8))));
            }
        });
        t.runAfterDelay(DAY * DAYS, () -> {
            for (int i = 0; i < ours.length; i++)
                t.assertTrue(t.getLevel().getBlockState(t.absolutePos(ours[i])).equals(states.get(i)), "after " + DAYS + " days, grave " + i + " as placed: " + t.getLevel().getBlockState(t.absolutePos(ours[i])));
            t.assertTrue(realGone[0] > 0, "the real grave went its usual way (it did not stay)");
            LOG.info("[grave test] {} days ({} ticks): our 3 graves as placed, never listed; the real grave left after {} ticks", DAYS, DAY * DAYS, realGone[0]);
            t.getLevel().getServer().tickRateManager().stopSprinting();
            dev.frosthaven.ranchercompanion.compat.minecolonies.ColonyTestKit.deleteIn(t.getLevel(), t.getBounds().inflate(1));
            t.succeed();
        });
    }
}
