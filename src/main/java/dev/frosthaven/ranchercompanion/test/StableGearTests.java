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
 * on and never equips a drekki without a job; from level 3 (not at 2) it repairs worn barding with the tier's material.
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

    @GameTest(template = "field", timeoutTicks = 2400, batch = "stable_repair")
    public static void fromLevel3TheRancherRepairsWornBarding(GameTestHelper t) { repair(t, 3, "Mender3"); }

    @GameTest(template = "field", timeoutTicks = 2400, batch = "stable_repair2")
    public static void atLevel2TheRancherRepairsNothing(GameTestHelper t) { repair(t, 2, "Mender2"); }

    private static void repair(GameTestHelper t, int level, String name) {
        if (ColonyJobTests.skip(t)) return;
        t.getLevel().setDayTime(1000);
        ServerPlayer p = StableTests.player(t, name);
        Object c = StableTests.colony(t, p);
        Object b = StableTests.handStable(t, c, level);
        BlockPos h = StableTestKit.hatchery(b);
        DrekkiEntity d = drekki(t, p, h, c, 3, Astral.LUNAR, 0);
        ItemStack iron = new ItemStack(DrekkiItems.BARDING.get(Barding.IRON).get());
        iron.setDamageValue(iron.getMaxDamage() / 2);
        d.setBardingItem(iron);
        int worn = d.bardingItem().getDamageValue();
        StableTestKit.stock(b, new ItemStack(Items.IRON_INGOT, 4));
        StableSelfKit.rancher(t.getLevel(), b, new BlockPos(0, 0, 3));
        if (level >= 3) t.succeedWhen(() -> {
            t.assertTrue(d.bardingItem().getDamageValue() < worn, "level " + level + ": worn iron barding repaired with iron ingots (" + d.bardingItem().getDamageValue() + " of " + worn + "; " + StableSelfKit.rancherInfo(b) + ")");
            t.assertTrue(ColonyTestKit.count(b, Items.IRON_INGOT) < 4, "the ingots came from the hut");
            SiteTests.cleanUp(t, p);
            ColonyTestKit.delete((com.minecolonies.api.colony.IColony) c);
        });
        else {  /* the rancher must be seen working (it equips a guard, a chore it does at level 2) before "no repair" counts */
            DrekkiEntity guard = drekki(t, p, h, c, 3, Astral.LUNAR, ColonyRules.GUARD);
            StableTestKit.stock(b, new ItemStack(DrekkiItems.BARDING.get(Barding.STONE).get()));
            t.startSequence()
                .thenWaitUntil(() -> t.assertTrue(!guard.bardingItem().isEmpty(), "level 2: the rancher works (it equips the guard; " + StableSelfKit.rancherInfo(b) + ")"))
                .thenIdle(200)
                .thenExecute(() -> {
                    t.assertTrue(d.bardingItem().getDamageValue() == worn && ColonyTestKit.count(b, Items.IRON_INGOT) == 4, "level 2: no repair");
                    SiteTests.cleanUp(t, p);
                    ColonyTestKit.delete((com.minecolonies.api.colony.IColony) c);
                })
                .thenSucceed();
        }
    }
}
