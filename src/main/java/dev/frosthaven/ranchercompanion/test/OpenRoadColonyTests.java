package dev.frosthaven.ranchercompanion.test;

import dev.frosthaven.ranchercompanion.compat.minecolonies.ColonyTestKit;
import dev.frosthaven.ranchercompanion.entity.DrekkiEntity;
import dev.frosthaven.ranchercompanion.life.Ranks;
import dev.frosthaven.ranchercompanion.look.Astral;
import dev.frosthaven.ranchercompanion.trait.OpenRoad;
import dev.frosthaven.ranchercompanion.trait.Trait;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * The Open Road on a colony job's walk with MineColonies' navigation and move control (spec, "The Open Road on its
 * holder"): a hired guard walks back to its tower, a hired courier back to its warehouse, from 29 blocks out, first
 * without the trait and then with it; the holder's pace in blocks a second is 1.10 of its own plain pace.
 */
@GameTestHolder("rancher_colonies")
@PrefixGameTestTemplate(false)
public final class OpenRoadColonyTests {
    private OpenRoadColonyTests() {}

    static final int TIMEOUT = 1400;

    @GameTest(template = "field", timeoutTicks = TIMEOUT, batch = "open_road_guard")
    public static void aGuardsWalkHomeIsATenthFaster(GameTestHelper t) { walkHome(t, false); }

    @GameTest(template = "field", timeoutTicks = TIMEOUT, batch = "open_road_courier")
    public static void aCouriersWalkHomeIsATenthFaster(GameTestHelper t) { walkHome(t, true); }

    static void walkHome(GameTestHelper t, boolean courier) {
        if (ColonyJobTests.skip(t)) return;
        t.getLevel().setDayTime(1000);
        ColonyJobTests.Colony k = ColonyJobTests.colony(t, courier ? "RoadCourier" : "RoadGuard", courier ? Astral.SOLAR : Astral.LUNAR, 3, courier, 2);  /* no homes: no citizen comes to pet it on its way */
        JobWalkTests.cleanup(t, k, TIMEOUT);
        try { setup(t, k, courier); } catch (RuntimeException ex) { ColonyTestKit.delete((com.minecolonies.api.colony.IColony) k.c()); throw ex; }
    }

    /** the steady walk: the median of the windows within 5 % of the fastest (MineColonies' plans now and then stop or
     *  slow a walk for a few windows: a repath, a turn round a corner it cut; 2026-12-20 a guard's run had half its
     *  windows so, at the same top pace) */
    static double steady(List<Double> w) {
        if (w.isEmpty()) return 0;
        double top = Collections.max(w);
        List<Double> s = new ArrayList<>();
        for (double v : w) if (v >= top * 0.95) s.add(v);
        Collections.sort(s);
        return s.get(s.size() / 2);
    }

    static void setup(GameTestHelper t, ColonyJobTests.Colony k, boolean courier) {
        JobWalkTests.ground(t);
        DrekkiEntity d = k.d();
        ColonyTestKit.hire(k.p(), k.hutPos(), d);
        t.assertTrue(d.atColonyWork() && ColonyNavTests.colonyNav(d), "hired on MineColonies' navigation: " + ColonyNavTests.nav(d) + " " + ColonyTestKit.why(k.p(), k.hutPos(), d));
        TraitTests.room(d);
        d.life.ranks = Ranks.average();
        d.ranksChanged();
        BlockPos out = t.absolutePos(new BlockPos(30, 1, ColonyJobTests.HUT.getZ()));
        int hutX = k.hutPos().getX();
        double[] got = new double[2];
        int[] run = {0}, tick = {-1};
        double[] last = {Double.NaN, 0};  /* x from the hut, z */
        List<Double> w = new ArrayList<>();
        Runnable place = () -> {
            d.getNavigation().stop();
            d.moveTo(out.getX() + 0.5, out.getY(), out.getZ() + 0.5);
            tick[0] = 0; last[0] = Double.NaN; w.clear();
        };
        t.runAfterDelay(20, place);
        t.onEachTick(() -> {
            if (run[0] > 1 || tick[0] < 0) return;  /* from its placing out there */
            tick[0]++;
            double from = d.getX() - hutX;
            if (tick[0] % 10 == 0) {  /* blocks a second over each 10 ticks of the walk's middle */
                /* its ground covered, x and z (a plan may cross the lane at a slant), while walking home (a stop is no pace) */
                if (!Double.isNaN(last[0]) && from > 6 && last[0] < 25 && last[0] - from > 0.25) w.add(Math.hypot(last[0] - from, last[1] - d.getZ()) * 2);
                last[0] = from; last[1] = d.getZ();
            }
            if (from <= 6 || tick[0] >= 500) {
                got[run[0]] = steady(w);
                org.slf4j.LoggerFactory.getLogger("open road").info("[open road] {} run {}: windows {}", courier ? "courier" : "guard", run[0], w);
                run[0]++;
                if (run[0] == 1) {
                    TraitTests.give(d, Trait.OPEN_ROAD);
                    d.ranksChanged();
                    place.run();
                }
            }
        });
        t.succeedWhen(() -> {
            t.assertTrue(run[0] == 2, "walked home twice");
            double r = got[1] / got[0];
            org.slf4j.LoggerFactory.getLogger("open road").info("[open road] a colony {}'s walk (MineColonies' navigation): {} -> {} blocks a second, ratio {}",
                courier ? "courier" : "guard", String.format("%.3f", got[0]), String.format("%.3f", got[1]), String.format("%.3f", r));
            t.assertTrue(got[0] > 1, "it walked: " + got[0]);
            t.assertTrue(Math.abs(r - OpenRoad.PACE) < 0.05, "1.10 of its pace on MineColonies' navigation, got " + String.format("%.3f", r));
            ColonyJobTests.done(t, k);
        });
    }
}
