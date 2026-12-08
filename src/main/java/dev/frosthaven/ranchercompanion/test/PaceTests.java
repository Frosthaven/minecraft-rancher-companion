package dev.frosthaven.ranchercompanion.test;

import dev.frosthaven.ranchercompanion.RancherCompanion;
import dev.frosthaven.ranchercompanion.entity.DrekkiEntity;
import dev.frosthaven.ranchercompanion.life.Ranks;
import dev.frosthaven.ranchercompanion.ranch.ColonyRules;
import java.util.Arrays;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * Walking pace in blocks a second, measured on a flat lane (spec, Drekki stats: Speed; Colony pace). A mob's pace grows
 * with the square of its speed value, so Speed's share is a square root on the attribute: off duty the pace is the base
 * pace times the share (D 0.90, B 1.0, S 1.10); on a colony job a new colonist's pace times the share (a courier 4.70, a
 * guard 3.89 at B), Fledgling and Mature alike; leaving the job leaves no modifier behind.
 */
@GameTestHolder(RancherCompanion.ID)
@PrefixGameTestTemplate(false)
public class PaceTests {
    /** measured: 43.2 x s^2 blocks a second on grass-like ground (2.70 at the drekki's own 0.25) */
    static final double K = 43.2;

    /** walks a fresh wild drekki of this stage, Speed rank and job along the lane at factor 1.0; its pace from tick 30 to 70 */
    static void pace(GameTestHelper t, int z, int stage, int rank, int job, java.util.function.DoubleConsumer out) {
        BlockPos start = t.absolutePos(new BlockPos(2, 1, z));
        DrekkiEntity d = RancherCompanion.DREKKI.get().create(t.getLevel());
        d.setLook(stage, 4 + 3, 0, 1, 0);
        d.life.ranks = Ranks.average(); d.life.ranks[Ranks.Stat.SPEED.ordinal()] = rank;
        d.moveTo(start.getX() + 0.5, start.getY(), start.getZ() + 0.5, -90, 0);
        t.getLevel().addFreshEntity(d);
        d.setJob(job);
        d.ranksChanged();
        Vec3 goal = Vec3.atBottomCenterOf(start.offset(40, 0, 0));
        Vec3[] at = new Vec3[1];
        int[] tick = {0};
        t.onEachTick(() -> {
            if (tick[0] > 70) return;
            tick[0]++;
            d.getNavigation().moveTo(goal.x, goal.y, goal.z, 1.0);
            if (tick[0] == 30) at[0] = d.position();
            if (tick[0] == 70) { out.accept((d.getX() - at[0].x) / 2.0); d.discard(); }
        });
    }

    /** five lanes at once: D, B, S of one stage and job, then the check */
    static void check(GameTestHelper t, int stage, int job, double basePace) {
        int[] ranks = {Ranks.D, Ranks.B, Ranks.S};
        double[] got = new double[3];
        int[] done = {0};
        for (int i = 0; i < 3; i++) { int k = i; pace(t, 4 + i * 8, stage, ranks[i], job, v -> { got[k] = v; done[0]++; }); }
        t.succeedWhen(() -> {
            t.assertTrue(done[0] == 3, "walking");
            String all = "stage " + stage + ", job " + job + ": D/B/S " + Arrays.toString(got);
            RancherCompanion.LOG.info("[pace] {}", all);
            for (int i = 0; i < 3; i++) {
                double want = basePace * Ranks.more(ranks[i]);
                t.assertTrue(Math.abs(got[i] - want) < want * 0.03, all + ": " + Ranks.LETTERS.charAt(ranks[i]) + " wants " + String.format("%.2f", want));
            }
        });
    }

    @GameTest(template = "field", timeoutTicks = 120) public static void offDutyMature(GameTestHelper t) { check(t, 3, 0, K * 0.25 * 0.25); }
    @GameTest(template = "field", timeoutTicks = 120) public static void offDutyFledgling(GameTestHelper t) { check(t, 2, 0, K * 0.25 * 0.25); }
    @GameTest(template = "field", timeoutTicks = 120) public static void courierMature(GameTestHelper t) { check(t, 3, ColonyRules.COURIER, K * ColonyRules.COURIER_PACE * ColonyRules.COURIER_PACE); }
    @GameTest(template = "field", timeoutTicks = 120) public static void courierFledgling(GameTestHelper t) { check(t, 2, ColonyRules.COURIER, K * ColonyRules.COURIER_PACE * ColonyRules.COURIER_PACE); }
    @GameTest(template = "field", timeoutTicks = 120) public static void guardMature(GameTestHelper t) { check(t, 3, ColonyRules.GUARD, K * ColonyRules.GUARD_PACE * ColonyRules.GUARD_PACE); }
    @GameTest(template = "field", timeoutTicks = 120) public static void guardFledgling(GameTestHelper t) { check(t, 2, ColonyRules.GUARD, K * ColonyRules.GUARD_PACE * ColonyRules.GUARD_PACE); }

    /** on and off duty, and a rank change, leave exactly the modifiers they should: the value is the rule's every time */
    @GameTest(template = "floor", timeoutTicks = 40)
    public static void noStaleModifier(GameTestHelper t) {
        DrekkiEntity d = RancherCompanion.DREKKI.get().create(t.getLevel());
        d.moveTo(t.absolutePos(new BlockPos(6, 1, 6)).getCenter());
        t.getLevel().addFreshEntity(d);
        d.life.ranks = Ranks.average(); d.life.ranks[Ranks.Stat.SPEED.ordinal()] = Ranks.S;
        var a = d.getAttribute(Attributes.MOVEMENT_SPEED);
        double root = Math.sqrt(1.1);
        d.ranksChanged();
        t.assertTrue(Math.abs(a.getValue() - 0.25 * root) < 1e-9, "off duty: " + a.getValue());
        d.setJob(ColonyRules.GUARD);
        t.assertTrue(Math.abs(a.getValue() - 0.30 * root) < 1e-9, "a guard: " + a.getValue());
        d.setJob(ColonyRules.COURIER);
        t.assertTrue(Math.abs(a.getValue() - 0.33 * root) < 1e-9, "a courier: " + a.getValue());
        d.ranksChanged(); d.ranksChanged();
        t.assertTrue(Math.abs(a.getValue() - 0.33 * root) < 1e-9 && a.getModifiers().size() == 2, "twice, the same: " + a.getModifiers().size());
        d.setJob(0);
        t.assertTrue(Math.abs(a.getValue() - 0.25 * root) < 1e-9 && a.getModifiers().size() == 1, "off duty again, the duty modifier gone: " + a.getValue());
        d.life.ranks[Ranks.Stat.SPEED.ordinal()] = Ranks.B;
        d.ranksChanged();
        t.assertTrue(Math.abs(a.getValue() - 0.25) < 1e-9 && a.getModifiers().isEmpty(), "at B: none at all");
        t.succeed();
    }
}
