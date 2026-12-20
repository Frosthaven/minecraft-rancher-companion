package dev.frosthaven.ranchercompanion.test;

import dev.frosthaven.ranchercompanion.RancherCompanion;
import dev.frosthaven.ranchercompanion.entity.DrekkiEntity;
import dev.frosthaven.ranchercompanion.entity.Swim;
import dev.frosthaven.ranchercompanion.life.Life;
import dev.frosthaven.ranchercompanion.life.Ranks;
import dev.frosthaven.ranchercompanion.look.Diet;
import dev.frosthaven.ranchercompanion.trait.Trait;
import java.util.Arrays;
import java.util.function.Consumer;
import java.util.function.DoubleConsumer;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * Swimming (spec, "Drekki swim as fast as players" and "Downstream lets it dive"): a player's paces in water, measured
 * with the game's own player physics, against a drekki's; a Downstream holder dives with its owner and comes up with
 * them, any other drekki floats; a drekki gets out of the water onto a bank.
 */
@GameTestHolder(RancherCompanion.ID)
@PrefixGameTestTemplate(false)
public final class SwimTests {
    private SwimTests() {}

    /** a player swims three ways along a 6-deep channel (its own physics run by the server, OpenRoadTests.localRider):
     *  paddling at the surface (jump held), under water, sprint-swimming; drekki swim the same water meanwhile: at a
     *  walk's factor (1.0) at the surface and under a glass ceiling, and at its follow factors (1.1 near, 1.6 far). A
     *  drekki's stroke is the same at the surface and under water; a player's is slower under water (2026-12-20: 1.96
     *  against 2.24 paddling), so under water the drekki is a little faster than the player */
    @GameTest(template = "field", timeoutTicks = 300, batch = "open_road_ride")
    public static void aDrekkiSwimsAsFastAsAPlayer(GameTestHelper t) {
        TrailTests.ground(t);
        OpenRoadTests.channel(t, 28, 6);
        for (int z : new int[]{3, 9, 15, 21}) OpenRoadTests.channel(t, z, 3);
        for (int x = 1; x <= 31; x++) for (int dz = -1; dz <= 1; dz++) t.setBlock(new BlockPos(x, 3, 9 + dz), Blocks.GLASS);  /* under a ceiling: 2 deep, no air */
        double[] player = new double[3], drekki = new double[4];
        int[] done = {0};
        OpenRoadTests.swim(t, 3, 1.0, d -> {}, v -> { drekki[0] = v; done[0]++; });  /* the steady stroke, as the trait tests measure it */
        lane(t, 9, 1.0, d -> {}, v -> { drekki[1] = v; done[0]++; });
        OpenRoadTests.swim(t, 15, 1.1, d -> {}, v -> { drekki[2] = v; done[0]++; });
        lane(t, 21, 1.6, d -> {}, v -> { drekki[3] = v; done[0]++; });
        ServerPlayer p = OpenRoadTests.localRider(t);
        int[] mode = {0}, tick = {0};
        double[] last = {0};
        double[] w = new double[6];
        Runnable place = () -> {
            BlockPos at = t.absolutePos(new BlockPos(1, mode[0] == 0 ? 6 : 3, 28));
            p.teleportTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5);
            p.setDeltaMovement(net.minecraft.world.phys.Vec3.ZERO);
            tick[0] = 0;
        };
        place.run();
        t.onEachTick(() -> {
            if (mode[0] > 2) return;
            p.setYRot(-90); p.setXRot(0);
            p.zza = 1; p.xxa = 0;
            p.setJumping(mode[0] == 0);
            p.setSprinting(mode[0] == 2);
            p.doTick();
            tick[0]++;
            if (tick[0] >= 20 && tick[0] % 5 == 0) {
                if (tick[0] > 20) w[tick[0] / 5 - 5] = (p.getX() - last[0]) * 4;
                last[0] = p.getX();
            }
            if (tick[0] == 50) {
                double[] s = w.clone(); Arrays.sort(s);
                player[mode[0]] = (s[2] + s[3]) / 2;
                mode[0]++;
                if (mode[0] <= 2) place.run();
            }
        });
        t.succeedWhen(() -> {
            t.assertTrue(mode[0] == 3 && done[0] == 4, "swum");
            RancherCompanion.LOG.info("[swim] player paddle / under water / sprint-swim: {}; drekki at 1.0 surface / 1.0 under a ceiling / 1.1 / 1.6: {}", Arrays.toString(player), Arrays.toString(drekki));
            OpenRoadTests.ratio(t, "a drekki at a walk's factor, at the surface, against a paddling player", player[0], drekki[0], 1);
            t.assertTrue(drekki[1] >= player[1], "under water at a walk's factor it is not slower than a player under water: " + drekki[1] + " against " + player[1]);
            OpenRoadTests.ratio(t, "a drekki at the near follow factor, against a paddling player (1.1 squared)", player[0], drekki[2], 1.21);
            t.assertTrue(drekki[3] > player[2], "following from far (1.6) it outswims a sprint-swimming player: " + drekki[3] + " against " + player[2]);
            t.getLevel().getServer().getPlayerList().remove(p);
        });
    }

    /** a fresh wild Fledgling (Speed B) swims a channel at this factor, its move control asked each tick; its pace in
     *  blocks a second, the median of six 5-tick windows from tick 15 */
    static void lane(GameTestHelper t, int z, double factor, Consumer<DrekkiEntity> setup, DoubleConsumer out) {
        BlockPos start = t.absolutePos(new BlockPos(2, 1, z));
        DrekkiEntity d = RancherCompanion.DREKKI.get().create(t.getLevel());
        d.setLook(2, 7, 0, 1, 0);
        d.life.ranks = Ranks.average();
        d.moveTo(start.getX() + 0.5, start.getY() + 0.5, start.getZ() + 0.5, -90, 0);
        t.getLevel().addFreshEntity(d);
        d.ranksChanged();
        double[] w = new double[6];
        double[] last = {0};
        int[] tick = {0};
        t.onEachTick(() -> {
            if (tick[0] > 45) return;
            tick[0]++;
            setup.accept(d);
            d.getMoveControl().setWantedPosition(start.getX() + 29.5, d.getY(), start.getZ() + 0.5, factor);
            if (tick[0] >= 15 && tick[0] % 5 == 0) {
                if (tick[0] > 15) w[tick[0] / 5 - 4] = (d.getX() - last[0]) * 4;
                last[0] = d.getX();
            }
            if (tick[0] == 45) { double[] s = w.clone(); Arrays.sort(s); out.accept((s[2] + s[3]) / 2); d.discard(); }
        });
    }

    /** a glass-walled pool, 8 deep (water y 1 to 8), x and z 14 to 30 inside */
    static void pool(GameTestHelper t) {
        for (int x = 13; x <= 31; x++) for (int z = 13; z <= 31; z++) for (int y = 1; y <= 9; y++)
            t.setBlock(new BlockPos(x, y, z), x == 13 || x == 31 || z == 13 || z == 31 ? Blocks.GLASS : y == 9 ? Blocks.AIR : Blocks.WATER);
    }

    /** its owner (a mock player: it stays where it is put) 6 blocks under the surface; the drekki out with them, at the
     *  surface 8 blocks off */
    static DrekkiEntity diveScene(GameTestHelper t, ServerPlayer p, boolean holder) {
        TrailTests.ground(t);
        DrekkiEntity d = CombatTests.out(t, p, 2, Diet.RAW, Life.Stance.PASSIVE);
        TraitTests.room(d);
        if (holder) DownstreamTests.stream(d);
        pool(t);
        BlockPos o = t.absolutePos(new BlockPos(24, 2, 24)), s = t.absolutePos(new BlockPos(18, 8, 18));
        p.teleportTo(o.getX() + 0.5, o.getY() + 0.2, o.getZ() + 0.5);
        d.teleportTo(s.getX() + 0.5, s.getY(), s.getZ() + 0.5);
        return d;
    }

    static double surface(GameTestHelper t) { return t.absolutePos(BlockPos.ZERO).getY() + 9 - 0.11; }

    /** without Downstream it stays at the surface over its owner */
    @GameTest(template = "field", timeoutTicks = 200)
    public static void aDrekkiWithoutDownstreamFloats(GameTestHelper t) {
        ServerPlayer p = LifeTests.player(t);
        DrekkiEntity d = diveScene(t, p, false);
        double[] low = {Double.MAX_VALUE};
        t.onEachTick(() -> { if (t.getTick() > 40) low[0] = Math.min(low[0], d.getY()); });
        t.runAtTickTime(160, () -> {
            RancherCompanion.LOG.info("[swim] no Downstream, owner 6 under: its lowest {} blocks under the surface, {} blocks from its owner",
                String.format("%.2f", surface(t) - low[0]), String.format("%.2f", d.distanceTo(p)));
            t.assertTrue(surface(t) - low[0] < 1.6, "it floats: lowest " + (surface(t) - low[0]) + " blocks under the surface");
            t.succeed();
        });
    }

    /** a Downstream holder dives to its owner 6 under, stays with them, and comes up when they are out of the water */
    @GameTest(template = "field", timeoutTicks = 400)
    public static void aDownstreamHolderDivesWithItsOwner(GameTestHelper t) {
        ServerPlayer p = LifeTests.player(t);
        DrekkiEntity d = diveScene(t, p, true);
        long[] reached = {-1}, up = {-1};
        int[] phase = {0};
        t.onEachTick(() -> {
            if (phase[0] == 0 && d.distanceTo(p) <= 3.5) { reached[0] = t.getTick(); phase[0] = 1; }
            if (phase[0] == 1 && t.getTick() >= reached[0] + 40) {
                t.assertTrue(d.distanceTo(p) <= 4, "it stays with its owner under water: " + d.distanceTo(p));
                BlockPos out = t.absolutePos(new BlockPos(24, 10, 24));  /* its owner over the water, eyes out of it */
                p.teleportTo(out.getX() + 0.5, out.getY(), out.getZ() + 0.5);
                phase[0] = 2; up[0] = t.getTick();
            }
            if (phase[0] == 2 && surface(t) - d.getY() < 1.2) { phase[0] = 3; up[0] = t.getTick() - up[0]; }
        });
        t.succeedWhen(() -> {
            t.assertTrue(phase[0] == 3, "dived and came up: phase " + phase[0] + ", at " + String.format("%.2f", surface(t) - d.getY()) + " under, " + String.format("%.2f", d.distanceTo(p)) + " from its owner");
            RancherCompanion.LOG.info("[swim] Downstream holder: reached its owner 6 under in {} ticks, back at the surface {} ticks after the owner left the water", reached[0], up[0]);
        });
    }

    /** from deep water to its owner on the bank a block above the surface: it climbs out */
    @GameTest(template = "field", timeoutTicks = 300)
    public static void aDrekkiGetsOutOntoABank(GameTestHelper t) {
        TrailTests.ground(t);
        ServerPlayer p = LifeTests.player(t);
        DrekkiEntity d = CombatTests.out(t, p, 3, Diet.RAW, Life.Stance.PASSIVE);
        TraitTests.room(d);
        for (int x = 12; x <= 31; x++) for (int z = 14; z <= 30; z++) for (int y = 1; y <= 3; y++)
            t.setBlock(new BlockPos(x, y, z), x <= 22 && x > 12 && z > 14 && z < 30 ? Blocks.WATER : Blocks.STONE);
        BlockPos o = t.absolutePos(new BlockPos(28, 4, 22)), s = t.absolutePos(new BlockPos(15, 2, 22));
        p.teleportTo(o.getX() + 0.5, o.getY(), o.getZ() + 0.5);
        d.teleportTo(s.getX() + 0.5, s.getY(), s.getZ() + 0.5);
        long start = t.getTick();
        t.succeedWhen(() -> {
            t.assertTrue(!d.isInWater() && d.getY() >= o.getY() - 0.01 && d.distanceTo(p) < 4.5, "out on the bank by its owner: in water " + d.isInWater() + ", y "
                + String.format("%.2f", d.getY() - o.getY()) + ", " + String.format("%.2f", d.distanceTo(p)) + " away");
            RancherCompanion.LOG.info("[swim] out onto the bank after {} ticks", t.getTick() - start);
        });
    }
}
