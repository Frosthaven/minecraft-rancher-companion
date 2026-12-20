package dev.frosthaven.ranchercompanion.test;

import dev.frosthaven.ranchercompanion.RancherCompanion;
import dev.frosthaven.ranchercompanion.entity.DrekkiEntity;
import dev.frosthaven.ranchercompanion.life.Ranks;
import dev.frosthaven.ranchercompanion.trait.Downstream;
import dev.frosthaven.ranchercompanion.trait.OpenRoad;
import dev.frosthaven.ranchercompanion.trait.RoamTraits;
import dev.frosthaven.ranchercompanion.trait.Trait;
import java.util.Arrays;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.neoforged.neoforge.common.NeoForgeMod;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * Downstream on its holder and the swim auras (spec, "Downstream on its holder"): the holder swims 1.25 times as far in
 * the same time, unridden and ridden through water; with the Open Road too, 1.25 x 1.1 = 1.375; another holder's aura
 * gives it nothing more. A mob ally swims 1.25 near a Downstream holder and 1.10 near an Open Road holder. Measured
 * against the same swim without it (the "[open road]" log lines).
 */
@GameTestHolder(RancherCompanion.ID)
@PrefixGameTestTemplate(false)
public final class DownstreamTests {
    private DownstreamTests() {}

    static final double BOTH = Downstream.STROKE * OpenRoad.PACE;

    static void stream(DrekkiEntity d) { OpenRoadTests.learn(d, Trait.DOWNSTREAM); }

    /** five channels: plain, a holder (under another holder's aura each tick), a holder of both, and two mob allies under
     *  each aura (a drekki that holds neither: a mob as any other) */
    @GameTest(template = "field", timeoutTicks = 200)
    public static void swimPacesOfHoldersAndAllies(GameTestHelper t) {
        TrailTests.ground(t);
        int[] lanes = {3, 9, 15, 21, 27};
        for (int z : lanes) OpenRoadTests.channel(t, z, 3);
        double[] got = new double[5];
        int[] done = {0};
        List<java.util.function.Consumer<DrekkiEntity>> setups = List.of(
            d -> {},
            d -> { stream(d); RoamTraits.streamOn(d, d); },
            d -> { stream(d); OpenRoadTests.road(d); },
            d -> RoamTraits.streamOn(d, d),
            d -> RoamTraits.roadOn(d, d));
        for (int i = 0; i < 5; i++) { int k = i; OpenRoadTests.swim(t, lanes[i], setups.get(i), v -> { got[k] = v; done[0]++; }); }
        t.succeedWhen(() -> {
            t.assertTrue(done[0] == 5, "swimming");
            RancherCompanion.LOG.info("[open road] swims: plain / Downstream / both / ally near Downstream / ally near Open Road: {}", Arrays.toString(got));
            t.assertTrue(got[0] > 0.2, "it swam: " + got[0]);
            OpenRoadTests.ratio(t, "Downstream holder swimming (another holder's aura on it)", got[0], got[1], Downstream.STROKE);
            OpenRoadTests.ratio(t, "Downstream and Open Road holder swimming", got[0], got[2], BOTH);
            OpenRoadTests.ratio(t, "a mob ally swimming near a Downstream holder", got[0], got[3], Downstream.STROKE);
            OpenRoadTests.ratio(t, "a mob ally swimming near an Open Road holder", got[0], got[4], OpenRoad.PACE);
        });
    }

    /** ridden through water one block deep (it wades: deeper water puts its rider off): the stroke is the swim speed's,
     *  from the rider's keys */
    @GameTest(template = "field", timeoutTicks = 260, batch = "open_road_ride")
    public static void ridingThroughWater(GameTestHelper t) {
        TrailTests.ground(t);
        OpenRoadTests.channel(t, 20, 1);
        OpenRoadTests.ride(t, 20, List.of(d -> {}, OpenRoadTests::road, d -> { TraitTests.room(d); stream(d); d.ranksChanged(); }, OpenRoadTests::road), (d, got) -> {
            t.assertTrue(d.isInWater(), "in the water");
            RancherCompanion.LOG.info("[open road] ridden in water: plain / Open Road / Downstream / both: {}", Arrays.toString(got));
            t.assertTrue(Math.abs(got[0] / dev.frosthaven.ranchercompanion.entity.Swim.PADDLE - 1) < 0.03, "a plain ridden wade is a paddling player's pace (as it swims unridden): " + got[0]);
            OpenRoadTests.ratio(t, "ridden in water, Open Road", got[0], got[1], OpenRoad.PACE);
            OpenRoadTests.ratio(t, "ridden in water, Downstream", got[0], got[2], Downstream.STROKE);
            OpenRoadTests.ratio(t, "ridden in water, both", got[0], got[3], BOTH);
        });
    }

    /** one quarter, set the same however often, never with the aura's modifiers beside it; a ghost holder gets nothing */
    @GameTest(template = "floor", timeoutTicks = 40)
    public static void oneQuarterAndNoneForAGhost(GameTestHelper t) {
        DrekkiEntity d = RancherCompanion.DREKKI.get().create(t.getLevel());
        d.moveTo(t.absolutePos(new BlockPos(6, 1, 6)).getCenter());
        t.getLevel().addFreshEntity(d);
        d.life.ranks = Ranks.average();
        var swim = d.getAttribute(NeoForgeMod.SWIM_SPEED);
        var air = d.getAttribute(Attributes.OXYGEN_BONUS);
        d.ranksChanged();
        double plain = swim.getValue(), breath = air.getValue();
        RoamTraits.streamOn(d, d);  /* the aura from before it learned */
        t.assertTrue(Math.abs(swim.getValue() / plain - Downstream.STROKE) < 1e-9, "the aura alone: a quarter (" + swim.getValue() / plain + ")");
        stream(d);
        d.ranksChanged(); d.ranksChanged();
        RoamTraits.streamOn(d, d);  /* another holder's aura now passes it by */
        t.assertTrue(Math.abs(swim.getValue() / plain - Downstream.STROKE) < 1e-9 && swim.getModifiers().size() == 1 && air.getValue() == breath,
            "a holder: a quarter once, one modifier, no air bonus (" + swim.getValue() / plain + ", " + swim.getModifiers().size() + ", air " + air.getValue() + ")");
        d.life.ghost = true; d.syncLife(); d.ranksChanged();
        t.assertTrue(!Downstream.holds(d) && Math.abs(swim.getValue() - plain) < 1e-9, "a ghost holder: nothing (" + swim.getValue() / plain + ")");
        t.succeed();
    }
}
