package dev.frosthaven.ranchercompanion.test;

import dev.frosthaven.ranchercompanion.compat.minecolonies.ColonyTestKit;
import dev.frosthaven.ranchercompanion.item.DrekkiItems;
import dev.frosthaven.ranchercompanion.look.Astral;
import dev.frosthaven.ranchercompanion.ranch.ColonyRules;
import dev.frosthaven.ranchercompanion.ranch.Roster;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * The courier's bag by stage (Shane, 2026-12-07: "Fledglings should be able to be couriers as long as they have a
 * satchel. Mature need saddlebags to be couriers."), through the hut window's hire path (ColonyJobs.act): a Fledgling
 * with a satchel is hired, without a bag refused; a Mature with a saddlebag is hired, with a satchel refused ("Needs a
 * saddlebag"); a Mature hired with a satchel before the rule keeps its job across a save and load and the colony's
 * sweeps, but is not hired again that way. Namespace rancher_colonies (-PcolonyTests).
 */
@GameTestHolder("rancher_colonies")
@PrefixGameTestTemplate(false)
public final class CourierBagTests {
    private CourierBagTests() {}

    static ItemStack satchel() { return new ItemStack(DrekkiItems.BAGS.get(0).get()); }
    static ItemStack saddlebag() { return new ItemStack(DrekkiItems.BAGS.get(1).get()); }

    @GameTest(template = "floor", timeoutTicks = 200, batch = "colony_courier_fledgling")
    public static void aFledglingCourierNeedsASatchel(GameTestHelper t) {
        if (ColonyJobTests.skip(t)) return;
        ColonyJobTests.Colony k = ColonyJobTests.colony(t, "Fledge", Astral.SOLAR, 2, true, 5);
        try {
            Roster.Entry e = ColonyJobTests.entry(t, k.d());
            k.d().setAccessory(ItemStack.EMPTY);
            ColonyTestKit.hire(k.p(), k.hutPos(), k.d());
            t.assertTrue(e.where == Roster.Where.OUT && ColonyTestKit.why(k.p(), k.hutPos(), k.d()).contains("colony.courier_bag"), "a Fledgling with no bag: refused (" + ColonyTestKit.why(k.p(), k.hutPos(), k.d()) + ")");
            k.d().setAccessory(satchel());
            ColonyTestKit.night(k.d());
            ColonyTestKit.hire(k.p(), k.hutPos(), k.d());
            t.assertTrue(e.where == Roster.Where.WORK && e.role == ColonyRules.COURIER, "a Fledgling with a satchel: hired (" + e.where + ")");
            t.succeed();
        } finally { ColonyJobTests.done(t, k); }
    }

    @GameTest(template = "floor", timeoutTicks = 200, batch = "colony_courier_mature")
    public static void aMatureCourierNeedsASaddlebag(GameTestHelper t) {
        if (ColonyJobTests.skip(t)) return;
        ColonyJobTests.Colony k = ColonyJobTests.colony(t, "Saddle", Astral.SOLAR, 3, true, 5);
        try {
            Roster.Entry e = ColonyJobTests.entry(t, k.d());
            k.d().setAccessory(satchel());
            ColonyTestKit.hire(k.p(), k.hutPos(), k.d());
            String why = ColonyTestKit.why(k.p(), k.hutPos(), k.d());
            t.assertTrue(e.where == Roster.Where.OUT && why.contains("colony.courier_saddlebag"), "a Mature with a satchel: refused, Needs a saddlebag (" + why + ")");
            t.assertTrue(ColonyRules.courierBag(3, k.d().bag()) != null && "colony.courier_saddlebag".equals(ColonyRules.courierBag(3, k.d().bag())), "the tab's label key is the same");
            k.d().setAccessory(saddlebag());
            ColonyTestKit.night(k.d());
            ColonyTestKit.hire(k.p(), k.hutPos(), k.d());
            t.assertTrue(e.where == Roster.Where.WORK && e.role == ColonyRules.COURIER, "a Mature with a saddlebag: hired (" + e.where + ")");
            t.succeed();
        } finally { ColonyJobTests.done(t, k); }
    }

    /** hired under the old rule (a Mature with a satchel): it stays employed through a save and load and the sweeps */
    @GameTest(template = "floor", timeoutTicks = 200, batch = "colony_courier_old")
    public static void anOldSatchelCourierKeepsItsJob(GameTestHelper t) {
        if (ColonyJobTests.skip(t)) return;
        ColonyJobTests.Colony k = ColonyJobTests.colony(t, "OldBag", Astral.SOLAR, 3, true, 5);
        try {
            Roster.Entry e = ColonyJobTests.entry(t, k.d());
            ColonyTestKit.night(k.d());
            ColonyTestKit.hire(k.p(), k.hutPos(), k.d());  /* with a saddlebag, then the satchel it wore under the old rule */
            t.assertTrue(e.where == Roster.Where.WORK, "setup: hired");
            k.d().setAccessory(satchel());
            dev.frosthaven.ranchercompanion.ranch.Ranch.touch(k.d());
            k.d().load(k.d().saveWithoutId(new CompoundTag()));
            ColonyTestKit.sweepLater(t.getLevel().getServer());
            t.assertTrue(e.where == Roster.Where.WORK && e.role == ColonyRules.COURIER && k.d().bag() == 1, "a Mature courier with a satchel keeps its job after a save and load and the sweeps (" + e.where + ")");
            ColonyTestKit.dismiss(k.p(), k.hutPos(), e.id);
            t.assertTrue(e.where != Roster.Where.WORK, "dismissed");
            t.succeed();
        } finally { ColonyJobTests.done(t, k); }
    }
}
