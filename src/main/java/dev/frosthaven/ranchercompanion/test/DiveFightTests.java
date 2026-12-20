package dev.frosthaven.ranchercompanion.test;

import dev.frosthaven.ranchercompanion.RancherCompanion;
import dev.frosthaven.ranchercompanion.combat.Abilities;
import dev.frosthaven.ranchercompanion.combat.CombatGoals;
import dev.frosthaven.ranchercompanion.entity.DrekkiEntity;
import dev.frosthaven.ranchercompanion.entity.GoHere;
import dev.frosthaven.ranchercompanion.entity.Swim;
import dev.frosthaven.ranchercompanion.life.Life;
import dev.frosthaven.ranchercompanion.look.Diet;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.monster.Drowned;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * A Downstream holder's orders and fights under water (entity/Swim: orderSpot, steer): an attack order, Aggressive and
 * Reactive fights, Go here, its abilities there (the Pounce's swim lunge, the breath, the ball); a drekki without the
 * trait stays at the surface. The ridden wade's pace and its way in and out of the water.
 */
@GameTestHolder(RancherCompanion.ID)
@PrefixGameTestTemplate(false)
public final class DiveFightTests {
    private DiveFightTests() {}

    /** the pool (SwimTests.pool), a stone pillar at (22, 1..2, 22) and a still drowned on it, 5.9 under the surface */
    static Drowned drowned(GameTestHelper t) {
        TrailTests.ground(t);
        SwimTests.pool(t);
        for (int y = 1; y <= 2; y++) t.setBlock(new BlockPos(22, y, 22), Blocks.STONE);
        Drowned z = t.spawn(EntityType.DROWNED, new BlockPos(22, 3, 22));
        z.setNoAi(true);
        z.setItemSlot(net.minecraft.world.entity.EquipmentSlot.MAINHAND, ItemStack.EMPTY);
        return z;
    }

    /** a drekki of this stage, diet and stance at the surface over (17, 18), its owner on the bank; ability not ready */
    static DrekkiEntity fighter(GameTestHelper t, ServerPlayer p, int stage, Diet diet, Life.Stance stance, boolean holder) {
        DrekkiEntity d = CombatTests.out(t, p, stage, diet, stance);
        TraitTests.room(d);
        if (holder) DownstreamTests.stream(d);
        d.abilityAt = Long.MAX_VALUE;
        BlockPos s = t.absolutePos(new BlockPos(17, 8, 18)), o = t.absolutePos(new BlockPos(9, 1, 20));
        d.teleportTo(s.getX() + 0.5, s.getY(), s.getZ() + 0.5);
        p.teleportTo(o.getX() + 0.5, o.getY(), o.getZ() + 0.5);
        return d;
    }

    static void hurt(GameTestHelper t, Drowned z, String what, long from) {
        t.assertTrue(z.getHealth() < z.getMaxHealth(), what + ": the drowned 5.9 under was hit (" + z.getHealth() + ")");
        RancherCompanion.LOG.info("[dive fight] {}: hit after {} ticks", what, t.getTick() - from);
    }

    @GameTest(template = "field", timeoutTicks = 300)
    public static void anAttackOrderDivesToItsTarget(GameTestHelper t) {
        ServerPlayer p = LifeTests.player(t);
        Drowned z = drowned(t);
        DrekkiEntity d = fighter(t, p, 3, Diet.RAW, Life.Stance.PASSIVE, true);
        long from = t.getTick();
        t.runAfterDelay(5, () -> GoHere.attack(d, z));
        t.succeedWhen(() -> hurt(t, z, "attack order", from));
    }

    @GameTest(template = "field", timeoutTicks = 200)
    public static void withoutDownstreamAnOrderStaysUp(GameTestHelper t) {
        ServerPlayer p = LifeTests.player(t);
        Drowned z = drowned(t);
        DrekkiEntity d = fighter(t, p, 3, Diet.RAW, Life.Stance.PASSIVE, false);
        double[] low = {Double.MAX_VALUE};
        t.runAfterDelay(5, () -> GoHere.attack(d, z));
        t.onEachTick(() -> { if (t.getTick() > 40) low[0] = Math.min(low[0], d.getY()); });
        t.runAtTickTime(180, () -> {
            double under = SwimTests.surface(t) - low[0];
            RancherCompanion.LOG.info("[dive fight] no Downstream, ordered at a drowned 5.9 under: lowest {} under the surface", String.format("%.2f", under));
            t.assertTrue(under < 1.6 && z.getHealth() == z.getMaxHealth(), "no dive: lowest " + under + " under, drowned " + z.getHealth());
            t.succeed();
        });
    }

    @GameTest(template = "field", timeoutTicks = 300)
    public static void anAggressiveHolderDivesAtAMonster(GameTestHelper t) {
        ServerPlayer p = LifeTests.player(t);
        Drowned z = drowned(t);
        DrekkiEntity d = fighter(t, p, 2, Diet.RAW, Life.Stance.AGGRESSIVE, true);
        long from = t.getTick();
        t.succeedWhen(() -> hurt(t, z, "Aggressive", from));
    }

    /** its owner under water, hit by a drowned: a Reactive holder answers it there */
    @GameTest(template = "field", timeoutTicks = 400)
    public static void aReactiveHolderAnswersItsOwnersAttacker(GameTestHelper t) {
        ServerPlayer p = LifeTests.player(t);
        Drowned z = drowned(t);
        DrekkiEntity d = fighter(t, p, 2, Diet.RAW, Life.Stance.REACTIVE, true);
        BlockPos o = t.absolutePos(new BlockPos(20, 3, 22));
        p.teleportTo(o.getX() + 0.5, o.getY(), o.getZ() + 0.5);
        long[] from = {0};
        t.runAfterDelay(70, () -> {  /* after a new player's spawn protection */
            p.hurt(p.damageSources().mobAttack(z), 1);
            from[0] = t.getTick();
        });
        t.succeedWhen(() -> {
            t.assertTrue(from[0] > 0 && d.getTarget() == z, "it answers the drowned: target " + d.getTarget());
            hurt(t, z, "Reactive", from[0]);
        });
    }

    /** Go here 5 blocks under: it swims to the spot and holds there */
    @GameTest(template = "field", timeoutTicks = 400)
    public static void goHereUnderWater(GameTestHelper t) {
        ServerPlayer p = LifeTests.player(t);
        TrailTests.ground(t);
        SwimTests.pool(t);
        for (int y = 1; y <= 3; y++) t.setBlock(new BlockPos(26, y, 26), Blocks.STONE);
        DrekkiEntity d = fighter(t, p, 3, Diet.RAW, Life.Stance.PASSIVE, true);
        BlockPos spot = t.absolutePos(new BlockPos(26, 4, 26));
        long[] at = {-1};
        t.runAfterDelay(5, () -> GoHere.sendTo(d, spot));
        t.onEachTick(() -> {
            if (at[0] < 0 && t.getTick() > 6 && d.goHere == null && d.blockPosition().equals(spot)) at[0] = t.getTick();
        });
        t.succeedWhen(() -> {
            t.assertTrue(at[0] > 0, "it reached the spot 4.9 under: at " + d.blockPosition().toShortString() + ", order " + d.goHere);
            RancherCompanion.LOG.info("[dive fight] Go here 4.9 under: there after {} ticks", at[0] - 5);
        });
    }

    /** the Pounce under water: a swim lunge in biting reach, the Pounce's bite (twice a bite) and its cooldown */
    @GameTest(template = "field", timeoutTicks = 300)
    public static void thePounceIsASwimLunge(GameTestHelper t) {
        ServerPlayer p = LifeTests.player(t);
        Drowned z = drowned(t);
        DrekkiEntity d = fighter(t, p, 3, Diet.RAW, Life.Stance.AGGRESSIVE, true);
        d.abilityAt = 0;
        float[] first = {0};
        double[] gap = {0};
        t.onEachTick(() -> {
            if (first[0] == 0 && z.getHealth() < z.getMaxHealth()) { first[0] = z.getMaxHealth() - z.getHealth(); gap[0] = d.distanceTo(z); }
        });
        t.succeedWhen(() -> {
            t.assertTrue(first[0] > 0, "hit");
            RancherCompanion.LOG.info("[dive fight] Pounce under water: first hit {} (a bite is {}), {} blocks apart, in water {}",
                first[0], CombatGoals.BITE, String.format("%.2f", gap[0]), d.isInWater());
            t.assertTrue(first[0] > CombatGoals.BITE * 1.5f && d.abilityAt > 0 && d.isInWater(), "the first hit was the Pounce's: " + first[0] + ", cooldown at " + d.abilityAt);
        });
    }

    /** the breath under water: a Cooked Mature swims in to breath range while it is ready (the dash) and breathes */
    @GameTest(template = "field", timeoutTicks = 300)
    public static void theBreathWorksUnderWater(GameTestHelper t) {
        ServerPlayer p = LifeTests.player(t);
        Drowned z = drowned(t);
        DrekkiEntity d = fighter(t, p, 3, Diet.COOKED, Life.Stance.AGGRESSIVE, true);
        d.abilityAt = 0;
        boolean[] breathed = {false};
        List<Float> hits = new ArrayList<>();
        float[] last = {z.getMaxHealth()};
        t.onEachTick(() -> {
            if (Abilities.breathing(d)) breathed[0] = true;
            if (z.getHealth() < last[0]) { if (breathed[0]) hits.add(last[0] - z.getHealth()); last[0] = z.getHealth(); }
        });
        t.succeedWhen(() -> {
            t.assertTrue(breathed[0] && hits.size() >= 2, "it breathed on the drowned: breathed " + breathed[0] + ", hits " + hits);
            RancherCompanion.LOG.info("[dive fight] breath under water: hits {} (one breath hit is {})", hits, Abilities.breathTick(d));
        });
    }

    /** the ball under water: from its spacing, the ball reaches the target with its whole damage */
    @GameTest(template = "field", timeoutTicks = 300)
    public static void theBallFliesUnderWater(GameTestHelper t) {
        ServerPlayer p = LifeTests.player(t);
        Drowned z = drowned(t);
        DrekkiEntity d = fighter(t, p, 2, Diet.COOKED, Life.Stance.AGGRESSIVE, true);
        double[] gap = {0};
        t.onEachTick(() -> { if (gap[0] == 0 && z.getHealth() < z.getMaxHealth()) gap[0] = d.distanceTo(z); });
        t.succeedWhen(() -> {
            t.assertTrue(z.getHealth() <= z.getMaxHealth() - 3, "the ball hit for 3: " + z.getHealth());
            RancherCompanion.LOG.info("[dive fight] ball under water: hit from {} blocks", String.format("%.2f", gap[0]));
        });
    }

    /** a plain ridden wade is a paddling player's pace; on the shores just before and after it the ride is the land ride.
     *  The shores are slabs: level ground beside the water would let it flow out, and its current pushes the ride */
    @GameTest(template = "field", timeoutTicks = 300, batch = "open_road_ride")
    public static void theRiddenWadeHasNoLurch(GameTestHelper t) {
        TrailTests.ground(t);
        OpenRoadTests.channel(t, 20, 1);
        for (int x = 1; x <= 31; x++) for (int dz = -1; dz <= 1; dz++)
            if (x < 12 || x > 19) t.setBlock(new BlockPos(x, 1, 20 + dz), Blocks.STONE_SLAB);  /* a shore half a block up (a slab holds
                                                                                                  back the water's flow), water from x 12 to 19, a shore */
        ServerPlayer p = LifeTests.player(t);
        DrekkiEntity d = CombatTests.out(t, p, 3, Diet.RAW, Life.Stance.PASSIVE);
        TraitTests.room(d);
        d.setSaddle(new ItemStack(Items.SADDLE));
        ServerPlayer rider = OpenRoadTests.localRider(t);
        BlockPos start = t.absolutePos(new BlockPos(1, 1, 20));
        List<double[]> track = new ArrayList<>();  /* x, in water (1/0), per tick */
        int[] tick = {-1};
        t.runAfterDelay(5, () -> {
            d.teleportTo(start.getX() + 0.5, start.getY() + 0.5, start.getZ() + 0.5);  /* on the slab */
            rider.startRiding(d, true);
            tick[0] = 0;
        });
        t.onEachTick(() -> {
            if (tick[0] < 0) return;
            rider.setYRot(-90); rider.zza = 1; rider.xxa = 0;
            tick[0]++;
            track.add(new double[] {d.getX() - t.absolutePos(BlockPos.ZERO).getX(), d.isInWater() ? 1 : 0});
        });
        t.succeedWhen(() -> {
            t.assertTrue(track.size() > 10 && track.get(track.size() - 1)[0] > 29, "across: x " + (track.isEmpty() ? 0 : track.get(track.size() - 1)[0]));
            StringBuilder profile = new StringBuilder();
            List<Double> land = new ArrayList<>(), water = new ArrayList<>(), after = new ArrayList<>();
            for (int i = 5; i < track.size(); i += 5) {
                double v = (track.get(i)[0] - track.get(i - 5)[0]) * 4, x = track.get(i)[0];
                boolean wet = track.get(i)[1] > 0 && track.get(i - 5)[1] > 0;
                profile.append(String.format("%.1f:%.2f%s ", x, v, wet ? "w" : ""));
                if (x < 11 && i > 10) land.add(v);
                else if (wet && x > 13.5 && x < 18.5) water.add(v);
                else if (x > 21 && track.get(i - 5)[0] > 20.5) after.add(v);
            }
            RancherCompanion.LOG.info("[dive fight] ridden land, water, land (x:blocks a second, w in water): {}", profile);
            double wade = water.stream().sorted().toList().get(water.size() / 2);
            t.assertTrue(Math.abs(wade / Swim.PADDLE - 1) < 0.03, "the wade is a paddling player's pace: " + wade + " against " + Swim.PADDLE);
            double top = land.stream().mapToDouble(Double::doubleValue).max().orElse(0);
            for (double v : water) t.assertTrue(v <= top * 1.02, "no surge in the water: " + v + " against the land ride's " + top);
            for (double v : after) t.assertTrue(v <= top * 1.02 && v >= wade * 0.9, "out of the water: no surge and no stall " + v);
            rider.stopRiding();
            t.getLevel().getServer().getPlayerList().remove(rider);
        });
    }
}
