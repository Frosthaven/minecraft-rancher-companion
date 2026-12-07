package dev.frosthaven.ranchercompanion.test;

import dev.frosthaven.ranchercompanion.RancherCompanion;
import dev.frosthaven.ranchercompanion.entity.DrekkiEntity;
import dev.frosthaven.ranchercompanion.item.CreativeEggItem;
import dev.frosthaven.ranchercompanion.look.Astral;
import dev.frosthaven.ranchercompanion.ranch.ColonyRules;
import dev.frosthaven.ranchercompanion.ranch.ColonyRules.Hut;
import dev.frosthaven.ranchercompanion.ranch.Notices;
import dev.frosthaven.ranchercompanion.ranch.Ranch;
import dev.frosthaven.ranchercompanion.ranch.Roster;
import java.util.List;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** MineColonies job rules that need no MineColonies code (spec, MineColonies jobs; Shane, 2026-11-28) */
@GameTestHolder(RancherCompanion.ID)
@PrefixGameTestTemplate(false)
public final class ColonyTests {
    private ColonyTests() {}

    @GameTest(template = "floor", timeoutTicks = 20)
    public static void colonyJobsGoByStageAndAnyEye(GameTestHelper t) {
        int G = ColonyRules.GUARD, C = ColonyRules.COURIER;
        t.assertTrue(ColonyRules.why(G, 3, Astral.LUNAR, 0, false) == null, "a Mature Lunar guards");
        t.assertTrue(ColonyRules.why(G, 3, Astral.SOLAR, Astral.DEEP, false) == null, "a second nighttime eye is enough");
        t.assertTrue("colony.guard_night".equals(ColonyRules.why(G, 3, Astral.SOLAR, 0, false)), "a Solar cannot guard");
        t.assertTrue("colony.guard_night".equals(ColonyRules.why(G, 3, Astral.DORMANT, 0, false)), "Dormant eyes cannot guard");
        t.assertTrue("colony.guard_mature".equals(ColonyRules.why(G, 2, Astral.LUNAR, 0, false)), "a Fledgling cannot guard");
        t.assertTrue(ColonyRules.why(C, 2, Astral.SOLAR, 0, false) == null, "a Fledgling Solar carries");
        t.assertTrue(ColonyRules.why(C, 3, Astral.DORMANT, 0, false) == null, "Dormant eyes carry");
        t.assertTrue(ColonyRules.why(C, 3, Astral.LUNAR, Astral.END, false) == null, "a second daytime eye is enough");
        t.assertTrue("colony.courier_day".equals(ColonyRules.why(C, 3, Astral.UNDERWORLD, Astral.DEEP, false)), "two night eyes cannot carry");
        t.assertTrue("colony.courier_stage".equals(ColonyRules.why(C, 1, Astral.SOLAR, 0, false)), "a pup takes no job");
        t.assertTrue("colony.ghost".equals(ColonyRules.why(G, 3, Astral.LUNAR, 0, true)), "a ghost takes no job");
        t.assertTrue(ColonyRules.why(C, 3, Astral.SOLAR, Astral.LUNAR, false) == null && ColonyRules.why(G, 3, Astral.SOLAR, Astral.LUNAR, false) == null,
            "Solar and Lunar: either job");
        t.succeed();
    }

    @GameTest(template = "floor", timeoutTicks = 20)
    public static void stableSlotsAndBuildingCaps(GameTestHelper t) {
        int[] slots = {0, 2, 3, 4, 5, 6};  /* a Drekki Stable's job slots by level (Part 2) */
        for (int lv = 0; lv <= 5; lv++) t.assertTrue(ColonyRules.stableSlots(lv) == slots[lv], "stable level " + lv + ": " + ColonyRules.stableSlots(lv));
        t.assertTrue(ColonyRules.buildingCap(Hut.GUARD_TOWER, 1) == 1 && ColonyRules.buildingCap(Hut.GUARD_TOWER, 5) == 1, "a guard tower holds 1");
        int[] barracks = {0, 1, 1, 2, 2, 3};
        for (int lv = 0; lv <= 5; lv++) t.assertTrue(ColonyRules.buildingCap(Hut.BARRACKS_TOWER, lv) == barracks[lv], "barracks tower level " + lv);
        for (int lv = 0; lv <= 5; lv++) t.assertTrue(ColonyRules.buildingCap(Hut.WAREHOUSE, lv) == lv, "warehouse level " + lv);
        t.succeed();
    }

    /** a colony job ended while the owner is away: home when the hatchery has room, the line waits for their login */
    @GameTest(template = "floor", timeoutTicks = 100)
    public static void aColonyDismissalWorksWithTheOwnerAway(GameTestHelper t) {
        BlockPos h = LifeTests.stable(t);
        ServerPlayer p = LifeTests.player(t);
        var server = t.getLevel().getServer();
        dev.frosthaven.ranchercompanion.ranch.Nest.putEgg(p, h, CreativeEggItem.egg(4)); dev.frosthaven.ranchercompanion.ranch.Nest.hatch(p, h);
        List<DrekkiEntity> mine = t.getLevel().getEntitiesOfClass(DrekkiEntity.class, new AABB(h).inflate(20), d -> p.getUUID().equals(d.owner()));
        Roster r = Ranch.roster(server);
        Roster.Entry e = r.get(mine.get(0).drekkiId());
        UUID away = UUID.randomUUID();
        Roster.Entry other = r.add(UUID.randomUUID(), away, e.save.copy(), Roster.Where.HOME, e.home);  /* its base: this hatchery */
        r.move(other, Roster.Where.WORK, null);
        other.role = ColonyRules.COURIER; other.colony = 7;
        t.assertTrue(dev.frosthaven.ranchercompanion.ranch.Jobs.dismissFromColony(server, other, Component.literal("The warehouse is gone.")), "dismissed");
        t.assertTrue(other.where == Roster.Where.HOME && e.home.equals(other.home) && other.colony == 0 && other.role == 0, "home, the job cleared");
        t.assertTrue(Notices.waiting(server, away) == 1, "the line waits for the owner's login");
        t.assertFalse(dev.frosthaven.ranchercompanion.ranch.Jobs.dismissFromColony(server, other, Component.literal("again")), "not in a colony job any more");
        r.remove(other.id); r.remove(e.id);
        t.succeed();
    }
}
