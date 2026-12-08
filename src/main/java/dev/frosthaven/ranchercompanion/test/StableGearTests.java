package dev.frosthaven.ranchercompanion.test;

import dev.frosthaven.ranchercompanion.compat.minecolonies.ColonyTestKit;
import dev.frosthaven.ranchercompanion.compat.minecolonies.stable.StableReviewKit;
import dev.frosthaven.ranchercompanion.compat.minecolonies.stable.StableSelfKit;
import dev.frosthaven.ranchercompanion.compat.minecolonies.stable.StableTestKit;
import dev.frosthaven.ranchercompanion.entity.DrekkiEntity;
import dev.frosthaven.ranchercompanion.item.Barding;
import dev.frosthaven.ranchercompanion.item.DrekkiItems;
import dev.frosthaven.ranchercompanion.look.Astral;
import dev.frosthaven.ranchercompanion.ranch.ColonyRules;
import dev.frosthaven.ranchercompanion.ranch.Ranch;
import dev.frosthaven.ranchercompanion.ranch.Roster;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * The rancher's gear chores with its real AI (spec, Part 3): it puts colony-given gear only into an EMPTY slot of a
 * drekki at a colony job from its stable (barding for a guard, a bag for a courier), never replaces gear a player put
 * on and never equips a drekki without a job; a guard's barding follows the stable's level (leather, stone, iron,
 * diamond, netherite); from level 1 it repairs worn barding with the tier's material.
 * Namespace rancher_colonies, run with -PcolonyTests.
 */
@GameTestHolder("rancher_colonies")
@PrefixGameTestTemplate(false)
public final class StableGearTests {
    private StableGearTests() {}

    /** a drekki of the stable at this stage with these eyes, hatched there; employed (checked out, hired) when role > 0 */
    static DrekkiEntity drekki(GameTestHelper t, ServerPlayer p, BlockPos h, Object c, int stage, int astral, int role) {
        Roster.Entry e = SiteTests.hatch(t, p, h);
        DrekkiEntity d = Ranch.liveOf(e.id);
        d.setLook(stage, d.line(), d.diet(), astral, d.horn());
        d.applyStageHealth(true);
        Ranch.touch(d);
        if (role > 0) {
            Ranch.act(p, h, Ranch.Action.CHECK_OUT, e.id);
            d = Ranch.liveOf(e.id);
            dev.frosthaven.ranchercompanion.ranch.Jobs.employColony(d, role, ((com.minecolonies.api.colony.IColony) c).getID(), StableTests.at(t, h.offset(3, 0, 3)));
        }
        return d;
    }

    @GameTest(template = "field", timeoutTicks = 2400, batch = "stable_gear")
    public static void theRancherEquipsOnlyEmptySlotsOfEmployedDrekki(GameTestHelper t) {
        if (ColonyJobTests.skip(t)) return;
        t.getLevel().setDayTime(1000);
        ServerPlayer p = StableTests.player(t, "Outfitter");
        Object c = StableTests.colony(t, p);
        Object b = StableTests.handStable(t, c, 1);
        BlockPos h = StableTestKit.hatchery(b);
        DrekkiEntity guard = drekki(t, p, h, c, 3, Astral.LUNAR, ColonyRules.GUARD);
        DrekkiEntity worn = drekki(t, p, h, c, 3, Astral.LUNAR, ColonyRules.GUARD);
        worn.setBardingItem(new ItemStack(DrekkiItems.BARDING.get(Barding.DIAMOND).get()));  /* a player's barding */
        DrekkiEntity courier = drekki(t, p, h, c, 2, Astral.SOLAR, ColonyRules.COURIER);
        ColonyTestKit.satchel(courier);  /* its own bag (a courier must wear one to be hired), which its owner takes off on its screen */
        new dev.frosthaven.ranchercompanion.entity.DrekkiMenu(0, p.getInventory(), courier).clicked(2, 0, net.minecraft.world.inventory.ClickType.QUICK_MOVE, p);
        DrekkiEntity home = drekki(t, p, h, c, 3, Astral.LUNAR, 0);
        StableTestKit.stock(b, new ItemStack(DrekkiItems.BARDING.get(Barding.LEATHER).get(), 3));
        StableTestKit.stock(b, new ItemStack(DrekkiItems.BAGS.get(0).get()));
        StableSelfKit.rancher(t.getLevel(), b, new BlockPos(0, 0, 3));
        t.succeedWhen(() -> {
            t.assertTrue(guard.bardingItem().is(DrekkiItems.BARDING.get(Barding.LEATHER).get()) && StableReviewKit.issued(guard.bardingItem()), "the guard's empty slot gets the level 1 barding, leather, marked as the colony's (" + guard.bardingItem() + "; " + StableSelfKit.rancherInfo(b) + ")");
            t.assertTrue(courier.accessory().is(DrekkiItems.BAGS.get(0).get()), "the stage 2 courier gets a satchel (" + courier.accessory() + ")");
            t.assertTrue(worn.bardingItem().is(DrekkiItems.BARDING.get(Barding.DIAMOND).get()), "a player's barding is never replaced");
            t.assertTrue(home.bardingItem().isEmpty(), "a drekki with no colony job gets nothing");
            SiteTests.cleanUp(t, p);
            ColonyTestKit.delete((com.minecolonies.api.colony.IColony) c);
        });
    }

    /** the ladder's two top levels (Shane, 2026-12-07: diamond at 4, netherite at 5; gold left it), with every tier in
     *  the hut, so the rancher must pick the level's own */
    @GameTest(template = "field", timeoutTicks = 2400, batch = "stable_ladder4")
    public static void atLevel4AGuardGetsDiamondBarding(GameTestHelper t) { ladder(t, 4, Barding.DIAMOND, "Ladder4"); }

    @GameTest(template = "field", timeoutTicks = 2400, batch = "stable_ladder5")
    public static void atLevel5AGuardGetsNetheriteBarding(GameTestHelper t) { ladder(t, 5, Barding.NETHERITE, "Ladder5"); }

    private static void ladder(GameTestHelper t, int level, Barding want, String name) {
        if (ColonyJobTests.skip(t)) return;
        t.getLevel().setDayTime(1000);
        ServerPlayer p = StableTests.player(t, name);
        Object c = StableTests.colony(t, p);
        Object b = StableTests.handStable(t, c, level);
        BlockPos h = StableTestKit.hatchery(b);
        DrekkiEntity guard = drekki(t, p, h, c, 3, Astral.LUNAR, ColonyRules.GUARD);
        for (Barding tier : Barding.values()) StableTestKit.stock(b, new ItemStack(DrekkiItems.BARDING.get(tier).get()));
        StableSelfKit.rancher(t.getLevel(), b, new BlockPos(0, 0, 3));
        t.succeedWhen(() -> {
            t.assertTrue(guard.bardingItem().is(DrekkiItems.BARDING.get(want).get()) && StableReviewKit.issued(guard.bardingItem()), "level " + level + ": the guard gets " + want + " barding (" + guard.bardingItem() + "; " + StableSelfKit.rancherInfo(b) + ")");
            SiteTests.cleanUp(t, p);
            ColonyTestKit.delete((com.minecolonies.api.colony.IColony) c);
        });
    }

    /** a gear request from before the ladder changed (gold barding at level 4) is cancelled, and the level's own (diamond)
     *  asked for */
    @GameTest(template = "field", timeoutTicks = 2400, batch = "stable_ladder_stale")
    public static void aStaleGearRequestIsCancelled(GameTestHelper t) {
        if (ColonyJobTests.skip(t)) return;
        t.getLevel().setDayTime(1000);
        ServerPlayer p = StableTests.player(t, "Stale4");
        Object c = StableTests.colony(t, p);
        Object b = StableTests.handStable(t, c, 4);
        BlockPos h = StableTestKit.hatchery(b);
        drekki(t, p, h, c, 3, Astral.LUNAR, ColonyRules.GUARD);
        StableSelfKit.rancher(t.getLevel(), b, new BlockPos(0, 0, 3));
        StableReviewKit.askGear(b, DrekkiItems.BARDING.get(Barding.GOLD).get());
        t.succeedWhen(() -> {
            t.assertFalse(StableReviewKit.asked(b, StableReviewKit.gearKey(), DrekkiItems.BARDING.get(Barding.GOLD).get()), "the old gold barding request is cancelled (" + StableSelfKit.rancherInfo(b) + ")");
            t.assertTrue(StableReviewKit.asked(b, StableReviewKit.gearKey(), DrekkiItems.BARDING.get(Barding.DIAMOND).get()), "diamond barding is asked for (" + StableSelfKit.rancherInfo(b) + ")");
            SiteTests.cleanUp(t, p);
            ColonyTestKit.delete((com.minecolonies.api.colony.IColony) c);
        });
    }

    /** repair from level 1 (Shane, 2026-12-07; from level 3 before 0.10.1) */
    @GameTest(template = "field", timeoutTicks = 2400, batch = "stable_repair")
    public static void atLevel1TheRancherRepairsWornBarding(GameTestHelper t) {
        if (ColonyJobTests.skip(t)) return;
        t.getLevel().setDayTime(1000);
        ServerPlayer p = StableTests.player(t, "Mender1");
        Object c = StableTests.colony(t, p);
        Object b = StableTests.handStable(t, c, 1);
        BlockPos h = StableTestKit.hatchery(b);
        DrekkiEntity d = drekki(t, p, h, c, 3, Astral.LUNAR, 0);
        ItemStack iron = new ItemStack(DrekkiItems.BARDING.get(Barding.IRON).get());
        iron.setDamageValue(iron.getMaxDamage() / 2);
        d.setBardingItem(iron);
        int worn = d.bardingItem().getDamageValue();
        StableTestKit.stock(b, new ItemStack(Items.IRON_INGOT, 4));
        StableSelfKit.rancher(t.getLevel(), b, new BlockPos(0, 0, 3));
        t.succeedWhen(() -> {
            t.assertTrue(d.bardingItem().getDamageValue() < worn, "level 1: worn iron barding repaired with iron ingots (" + d.bardingItem().getDamageValue() + " of " + worn + "; " + StableSelfKit.rancherInfo(b) + ")");
            t.assertTrue(ColonyTestKit.count(b, Items.IRON_INGOT) < 4, "the ingots came from the hut");
            SiteTests.cleanUp(t, p);
            ColonyTestKit.delete((com.minecolonies.api.colony.IColony) c);
        });
    }
}
