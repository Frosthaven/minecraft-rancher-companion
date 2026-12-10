package dev.frosthaven.ranchercompanion.test;

import dev.frosthaven.ranchercompanion.compat.minecolonies.ColonyTestKit;
import dev.frosthaven.ranchercompanion.compat.minecolonies.WalkTestKit;
import dev.frosthaven.ranchercompanion.entity.DrekkiEntity;
import dev.frosthaven.ranchercompanion.look.Astral;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.FenceGateBlock;
import net.minecraft.world.level.block.LadderBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * The haven scenes' courier and guard loops (HavenColonyTests) on two more layouts: MineColonies' own Medieval Oak
 * warehouse (built by Structurize's placer) with homes round it, and a hilly multi-level colony (a plateau up stairs, a
 * house with a closed door on it, a fence pen with a closed gate, a home on a tower top that only a ladder reaches).
 * Run with the haven scenes: {@code ./gradlew runGameTestServer -PhavenTests -Psprint}.
 */
@GameTestHolder("rancher_haven")
@PrefixGameTestTemplate(false)
public final class LayoutSceneTests {
    private LayoutSceneTests() {}

    static final int LOOPS = HavenColonyTests.LOOPS;

    /** a colony with the town hall at (1,1,1), the stable, and a Mature hired at the hut (a warehouse or a guard tower) */
    record Base(Object c, Object hut, BlockPos hutPos, DrekkiEntity d, net.minecraft.server.level.ServerPlayer p) {}

    static Base base(GameTestHelper t, String name, boolean courier, BlockPos hutRel, Runnable build) {
        var l = t.getLevel();
        l.setDayTime(1000);
        var p = ColonyJobTests.player(t, name);
        DrekkiEntity d = ColonyJobTests.mature(t, p, courier ? Astral.SOLAR : Astral.LUNAR, new BlockPos(10, 1, 10));
        JobWalkTests.ground(t);
        build.run();
        var c = ColonyTestKit.colony(l, t.absolutePos(new BlockPos(1, 1, 1)), p);
        BlockPos hutPos = t.absolutePos(hutRel);
        Object hut = courier ? ColonyTestKit.warehouse(l, c, hutPos, 1) : ColonyTestKit.guardTower(l, c, hutPos, 2);
        ColonyJobTests.stable(t, c);
        return new Base(c, hut, hutPos, d, p);
    }

    static void hire(GameTestHelper t, Base b, boolean courier) {
        if (courier) ColonyTestKit.courierBag(b.d());
        BlockPos start = WalkTestKit.free(b.d(), b.hutPos());
        b.d().moveTo(start.getX() + 0.5, start.getY(), start.getZ() + 0.5);
        ColonyTestKit.hire(b.p(), b.hutPos(), b.d());
        t.assertTrue(b.d().atColonyWork(), "hired: " + ColonyTestKit.why(b.p(), b.hutPos(), b.d()));
        if (!courier) WalkTestKit.alwaysDoze(b.d(), false);
    }

    /** 20 loops over the homes, each round from a random spot by the warehouse or by another home */
    static List<HavenColonyTests.Round> rounds(GameTestHelper t, DrekkiEntity d, BlockPos warehouseRel, BlockPos[] homesRel, Random r) {
        List<HavenColonyTests.Round> rounds = new ArrayList<>();
        for (int loop = 0; loop < LOOPS; loop++) for (int h = 0; h < homesRel.length; h++) {
            BlockPos near = r.nextBoolean() ? warehouseRel : homesRel[r.nextInt(homesRel.length)];
            BlockPos spot = WalkTestKit.free(d, t.absolutePos(near.offset(r.nextInt(5) - 2, 0, r.nextInt(5) - 2)));
            rounds.add(new HavenColonyTests.Round(Vec3.atBottomCenterOf(spot).add(r.nextDouble() * 0.6 - 0.3, 0, r.nextDouble() * 0.6 - 0.3), h, "near " + near.toShortString()));
        }
        return rounds;
    }

    static Random random() { return new Random(Long.getLong("rancher_companion.test.seed", 20261209L)); }

    // ---- Medieval Oak warehouse -----------------------------------------------------------------------------------------

    static final BlockPos OAK_WAREHOUSE = new BlockPos(12, 1, 14);
    static final BlockPos[] OAK_HOMES = {ColonyJobTests.HOMES[0], ColonyJobTests.HOMES[1], ColonyJobTests.HOMES[6], new BlockPos(28, 1, 28)};
    static final String[] OAK_NAMES = {"home 11,1,1", "home 11,1,5", "home 1,1,5", "home 28,1,28"};

    static Object[] oakHomes(GameTestHelper t, Object c) {
        Object[] homes = new Object[OAK_HOMES.length];
        for (int i = 0; i < OAK_HOMES.length; i++) homes[i] = ColonyTestKit.home(t.getLevel(), (com.minecolonies.api.colony.IColony) c, t.absolutePos(OAK_HOMES[i]), 1);
        return homes;
    }

    @GameTest(template = "field", timeoutTicks = 400_000, batch = "layout_oak_courier")
    public static void aCourierLoopsFromAMedievalOakWarehouse(GameTestHelper t) {
        if (HavenColonyTests.skipped(t, "aCourierLoopsFromAMedievalOakWarehouse") || ColonyJobTests.skip(t)) return;
        Base b = base(t, "OakCourier", true, OAK_WAREHOUSE, () -> {});
        String built = WalkTestKit.build(b.hut(), "Medieval Oak", "craftsmanship/storage/warehouse1.blueprint");
        t.assertTrue(built == null, "the warehouse was built: " + built);
        Object[] homes = oakHomes(t, b.c());
        hire(t, b, true);
        HavenColonyTests.sprint(t);
        HavenColonyTests.courierLoops(t, "oak courier", b.d(), b.hut(), homes, OAK_NAMES, rounds(t, b.d(), OAK_WAREHOUSE, OAK_HOMES, random()), b.c());
    }

    @GameTest(template = "field", timeoutTicks = 400_000, batch = "layout_oak_guard")
    public static void aGuardPatrolsThroughAMedievalOakWarehouse(GameTestHelper t) {
        if (HavenColonyTests.skipped(t, "aGuardPatrolsThroughAMedievalOakWarehouse") || ColonyJobTests.skip(t)) return;
        Base b = base(t, "OakGuard", false, new BlockPos(28, 1, 2), () -> {});
        Object warehouse = ColonyTestKit.warehouse(t.getLevel(), (com.minecolonies.api.colony.IColony) b.c(), t.absolutePos(OAK_WAREHOUSE), 1);
        String built = WalkTestKit.build(warehouse, "Medieval Oak", "craftsmanship/storage/warehouse1.blueprint");
        t.assertTrue(built == null, "the warehouse was built: " + built);
        oakHomes(t, b.c());
        hire(t, b, false);
        HavenColonyTests.sprint(t);
        BlockPos hall = WalkTestKit.free(b.d(), t.absolutePos(OAK_WAREHOUSE)).subtract(t.absolutePos(BlockPos.ZERO));  /* in the hall by its hut block */
        HavenColonyTests.guardLoops(t, "oak guard", b.d(), b.hut(), new BlockPos[]{hall, new BlockPos(13, 1, 3), new BlockPos(3, 1, 7), new BlockPos(26, 1, 26)}, random(), b.c());
    }

    // ---- hilly, multi-level -------------------------------------------------------------------------------------------

    static final BlockPos HILL_WAREHOUSE = new BlockPos(3, 1, 12);
    /** in the house on the plateau, in the pen, on the tower top, on the plateau, on the low ground */
    static final BlockPos[] HILL_HOMES = {new BlockPos(27, 4, 23), new BlockPos(7, 1, 25), new BlockPos(13, 7, 5), new BlockPos(28, 4, 6), new BlockPos(16, 1, 30)};
    static final String[] HILL_NAMES = {"house (door, stairs)", "pen (gate)", "tower (ladder)", "plateau (stairs)", "low ground"};

    /** a plateau 3 high east of x 20 with stairs up, a stone house on it with a closed oak door, a fence pen with a closed
     *  gate on the low ground, and a plank tower 6 high with a ladder up its west face */
    static void hills(GameTestHelper t) {
        for (int x = 20; x < 33; x++) for (int z = 0; z < 33; z++) for (int y = 1; y <= 3; y++) t.setBlock(new BlockPos(x, y, z), Blocks.STONE);
        for (int z = 13; z <= 15; z++) {  /* stairs up the plateau's west face */
            for (int k = 0; k < 3; k++) {
                for (int y = 1; y < 1 + k; y++) t.setBlock(new BlockPos(17 + k, y, z), Blocks.STONE);
                t.setBlock(new BlockPos(17 + k, 1 + k, z), Blocks.OAK_STAIRS.defaultBlockState().setValue(StairBlock.FACING, Direction.EAST));
            }
        }
        for (int x = 24; x <= 30; x++) for (int z = 20; z <= 26; z++) {  /* the house: stone walls, a roof */
            boolean wall = x == 24 || x == 30 || z == 20 || z == 26;
            for (int y = 4; y <= 6; y++) if (wall) t.setBlock(new BlockPos(x, y, z), Blocks.STONE_BRICKS);
            t.setBlock(new BlockPos(x, 7, z), Blocks.STONE_BRICKS);
        }
        var door = Blocks.OAK_DOOR.defaultBlockState().setValue(DoorBlock.FACING, Direction.EAST).setValue(DoorBlock.OPEN, false);
        t.setBlock(new BlockPos(24, 4, 23), door.setValue(DoorBlock.HALF, DoubleBlockHalf.LOWER));
        t.setBlock(new BlockPos(24, 5, 23), door.setValue(DoorBlock.HALF, DoubleBlockHalf.UPPER));
        List<BlockPos> fences = new ArrayList<>();  /* the pen */
        BlockPos gate = new BlockPos(7, 1, 18);
        for (int x = 2; x <= 12; x++) for (int z = 18; z <= 31; z++) {
            if (x != 2 && x != 12 && z != 18 && z != 31) continue;
            BlockPos p = new BlockPos(x, 1, z);
            if (p.equals(gate)) continue;
            t.setBlock(p, Blocks.OAK_FENCE);
            fences.add(p);
        }
        t.setBlock(gate, Blocks.OAK_FENCE_GATE.defaultBlockState().setValue(FenceGateBlock.FACING, Direction.SOUTH).setValue(FenceGateBlock.OPEN, false));
        JobWalkTests.settle(t, fences);
        for (int x = 12; x <= 14; x++) for (int z = 4; z <= 6; z++) for (int y = 1; y <= 6; y++) t.setBlock(new BlockPos(x, y, z), Blocks.OAK_PLANKS);  /* the tower */
        for (int y = 1; y <= 6; y++) t.setBlock(new BlockPos(11, y, 5), Blocks.LADDER.defaultBlockState().setValue(LadderBlock.FACING, Direction.WEST));
    }

    static Object[] hillHomes(GameTestHelper t, Object c) {
        Object[] homes = new Object[HILL_HOMES.length];
        for (int i = 0; i < HILL_HOMES.length; i++) homes[i] = ColonyTestKit.home(t.getLevel(), (com.minecolonies.api.colony.IColony) c, t.absolutePos(HILL_HOMES[i]), 1);
        return homes;
    }

    @GameTest(template = "field", timeoutTicks = 400_000, batch = "layout_hill_courier")
    public static void aCourierLoopsThroughAHillyColony(GameTestHelper t) {
        if (HavenColonyTests.skipped(t, "aCourierLoopsThroughAHillyColony") || ColonyJobTests.skip(t)) return;
        Base b = base(t, "HillCourier", true, HILL_WAREHOUSE, () -> hills(t));
        Object[] homes = hillHomes(t, b.c());
        hire(t, b, true);
        HavenColonyTests.sprint(t);
        HavenColonyTests.courierLoops(t, "hill courier", b.d(), b.hut(), homes, HILL_NAMES, rounds(t, b.d(), HILL_WAREHOUSE, HILL_HOMES, random()), b.c());
    }

    @GameTest(template = "field", timeoutTicks = 400_000, batch = "layout_hill_guard")
    public static void aGuardPatrolsAHillyColony(GameTestHelper t) {
        if (HavenColonyTests.skipped(t, "aGuardPatrolsAHillyColony") || ColonyJobTests.skip(t)) return;
        Base b = base(t, "HillGuard", false, new BlockPos(16, 1, 2), () -> hills(t));
        ColonyTestKit.warehouse(t.getLevel(), (com.minecolonies.api.colony.IColony) b.c(), t.absolutePos(HILL_WAREHOUSE), 1);
        hire(t, b, false);
        HavenColonyTests.sprint(t);
        HavenColonyTests.guardLoops(t, "hill guard", b.d(), b.hut(), new BlockPos[]{new BlockPos(27, 4, 22), new BlockPos(7, 1, 24), new BlockPos(13, 7, 4),
            new BlockPos(28, 4, 8), new BlockPos(16, 1, 28)}, random(), b.c());
    }

    /** the same points for a MineColonies citizen (its own navigation, as its guards walk) and a drekki guard (sent to each
     *  as its guard position): the tower top by the ladder, the house behind its door, the pen behind its gate, the
     *  plateau up the stairs, and a point in mid-air above the ladder (no floor: nobody stands there). The drekki reaches
     *  every point the citizen reaches */
    static final BlockPos[] COMPARE = {new BlockPos(13, 7, 5), new BlockPos(27, 4, 22), new BlockPos(7, 1, 24), new BlockPos(28, 4, 8), new BlockPos(11, 10, 5)};

    @GameTest(template = "field", timeoutTicks = 12_000, batch = "layout_hill_compare")
    public static void aDrekkiGuardReachesWhatACitizenReaches(GameTestHelper t) {
        if (HavenColonyTests.skipped(t, "aDrekkiGuardReachesWhatACitizenReaches") || ColonyJobTests.skip(t)) return;
        Base b = base(t, "HillCompare", false, new BlockPos(16, 1, 2), () -> hills(t));
        hire(t, b, false);
        Object citizen = ColonyTestKit.citizen((com.minecolonies.api.colony.IColony) b.c(), t.getLevel(), t.absolutePos(new BlockPos(16, 1, 6)));
        int[] at = {0};
        long[] since = {0};
        boolean[][] got = new boolean[2][COMPARE.length];
        t.onEachTick(() -> {
            if (at[0] >= COMPARE.length) return;
            BlockPos p = t.absolutePos(COMPARE[at[0]]);
            var c = ColonyTestKit.citizenEntity(citizen);
            if (t.getTick() % 20 == 0) {
                WalkTestKit.guardAt(b.hut(), p);
                if (c instanceof net.minecraft.world.entity.Mob m) m.getNavigation().moveTo(p.getX() + 0.5, p.getY(), p.getZ() + 0.5, 1.0);
            }
            if (c != null && c.blockPosition().distSqr(p) <= 9) got[0][at[0]] = true;
            if (b.d().blockPosition().distSqr(p) <= 9) got[1][at[0]] = true;
            if (got[0][at[0]] && got[1][at[0]] || t.getTick() - since[0] > 2000) {
                HavenColonyTests.LOG.info("[haven scene] compare point {} {}: citizen {}, drekki {}", at[0], COMPARE[at[0]].toShortString(), got[0][at[0]], got[1][at[0]]);
                at[0]++;
                since[0] = t.getTick();
                for (Object o : new Object[]{b.d(), c}) if (o instanceof net.minecraft.world.entity.Mob m) { BlockPos s0 = t.absolutePos(new BlockPos(16, 1, 6)); m.getNavigation().stop(); m.moveTo(s0.getX() + 0.5, s0.getY(), s0.getZ() + 0.5); }
            }
        });
        t.onEachTick(() -> {
            if (at[0] < COMPARE.length) return;
            at[0] = Integer.MAX_VALUE / 2;
            HavenColonyTests.delete(b.c());
            StringBuilder bad = new StringBuilder();
            for (int i = 0; i < COMPARE.length; i++) if (got[0][i] && !got[1][i]) bad.append(' ').append(COMPARE[i].toShortString());
            if (bad.length() == 0) t.succeed(); else t.fail("the citizen reached but the drekki did not:" + bad);
        });
    }
}
