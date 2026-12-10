package dev.frosthaven.ranchercompanion.test;

import dev.frosthaven.ranchercompanion.compat.minecolonies.ColonyTestKit;
import dev.frosthaven.ranchercompanion.compat.minecolonies.WalkTestKit;
import dev.frosthaven.ranchercompanion.compat.minecolonies.stable.StableTestKit;
import dev.frosthaven.ranchercompanion.look.Astral;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.TrapDoorBlock;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.block.state.properties.Half;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * The late-fixes review (review 4) through the real walk: a courier short of its path's end keeps walking (1), the net
 * puts a courier that still has a way onto its target (2), doors shut when the walker unloads (3) and never on someone
 * standing in them (4), a far target the net gave up on stays No path (5), the builder unstick lands on a clear spot (6),
 * a ladder shaft with a closed wooden trapdoor on top is climbed and the trapdoor shut again (10).
 */
@GameTestHolder("rancher_colonies")
@PrefixGameTestTemplate(false)
public final class LateReviewTests {
    private LateReviewTests() {}

    static final BlockPos MID = new BlockPos(JobWalkTests.MID, 1, JobWalkTests.MID);

    /** a stone box round the target (shut), the courier one step outside the nearest reachable cell */
    @GameTest(template = "field", timeoutTicks = 200, batch = "late_short")
    public static void aCourierShortOfItsPathsEndKeepsWalking(GameTestHelper t) {
        if (ColonyJobTests.skip(t)) return;
        t.getLevel().setDayTime(1000);
        ColonyJobTests.Colony k = ColonyJobTests.colony(t, "Short", Astral.SOLAR, 3, true, 5);
        k.d().ownWalkForTests = true;  /* JobWalker's walk (the fallback) */
        JobWalkTests.cleanup(t, k, 200);
        JobWalkTests.ground(t);
        ColonyTestKit.hire(k.p(), k.hutPos(), k.d());
        for (int dx = -1; dx <= 1; dx++) for (int dz = -1; dz <= 1; dz++) for (int y = 0; y <= 2; y++)
            if (dx != 0 || dz != 0 || y == 2) t.setBlock(MID.offset(dx, y, dz), Blocks.STONE);
        String[] said = new String[2];
        t.startSequence()
            .thenExecute(() -> { k.d().setStaying(true); JobNetTests.put(t, k.d(), MID.offset(-3, 0, 0)); })  /* the nearest reachable cell is (-2, 0, 0) */
            .thenIdle(10)  /* on the ground again: a search needs it */
            .thenExecute(() -> said[0] = WalkTestKit.go(k.d(), t.absolutePos(MID), 1, 2))
            .thenExecute(() -> JobNetTests.put(t, k.d(), MID.offset(-2, 0, 0)))
            .thenIdle(10)
            .thenExecute(() -> said[1] = WalkTestKit.go(k.d(), t.absolutePos(MID), 1, 2))
            .thenExecute(() -> {
                t.assertTrue("WALKING".equals(said[0]), "3 from its target, within 1 of the path's end: it walks on, not NEAREST (" + said[0] + ")");
                t.assertTrue("NEAREST".equals(said[1]), "at the path's end, within the slack: NEAREST (" + said[1] + ")");
                ColonyJobTests.done(t, k);
            })
            .thenSucceed();
    }

    /** a courier with a delivery (it still has a way) that the net finds stuck: moved onto its target, the task kept */
    @GameTest(template = "field", timeoutTicks = 600, batch = "late_target")
    public static void theNetPutsACourierWithAWayOntoItsTarget(GameTestHelper t) {
        if (ColonyJobTests.skip(t)) return;
        t.getLevel().setDayTime(1000);
        ColonyJobTests.Colony k = ColonyJobTests.colony(t, "Target", Astral.SOLAR, 3, true, 5);
        JobWalkTests.cleanup(t, k, 600);
        JobWalkTests.ground(t);
        Object home = ColonyTestKit.home(t.getLevel(), k.c(), t.absolutePos(MID), 1);
        ColonyTestKit.hire(k.p(), k.hutPos(), k.d());
        net.neoforged.neoforge.items.ItemHandlerHelper.insertItemStacked(ColonyTestKit.items(k.hut()), new ItemStack(Items.BREAD, 8), false);
        ColonyTestKit.deliver(k.c(), k.hut(), home, new ItemStack(Items.BREAD, 8));
        WalkTestKit.takeNet();
        boolean[] done = {false};
        t.onEachTick(() -> {
            if (done[0] || WalkTestKit.courierTarget(k.d()) == null) return;
            done[0] = true;
            WalkTestKit.stuckLong(k.d());
            WalkTestKit.net(k.d(), k.hut());
        });
        t.succeedWhen(() -> {
            t.assertTrue(done[0], "it took the task: " + WalkTestKit.info(k.d()));
            String m = WalkTestKit.takeNet();
            t.assertTrue(m.endsWith(" target"), "the net moved it onto its target (" + m + ")");
            ColonyJobTests.done(t, k);
        });
    }

    private static void door(GameTestHelper t, BlockPos at) {
        var lower = Blocks.OAK_DOOR.defaultBlockState().setValue(DoorBlock.FACING, Direction.EAST).setValue(DoorBlock.OPEN, false);
        t.setBlock(at, lower.setValue(DoorBlock.HALF, DoubleBlockHalf.LOWER));
        t.setBlock(at.above(), lower.setValue(DoorBlock.HALF, DoubleBlockHalf.UPPER));
    }

    private static boolean open(GameTestHelper t, BlockPos at) { return t.getBlockState(at).getValue(DoorBlock.OPEN); }

    /** a door it opened, someone standing in it: closeAll leaves it open; empty again: shut. Opened again and the walker
     *  unloads: shut */
    @GameTest(template = "field", timeoutTicks = 200, batch = "late_doors")
    public static void doorsShutButNeverOnSomeoneAndOnUnload(GameTestHelper t) {
        if (ColonyJobTests.skip(t)) return;
        ColonyJobTests.Colony k = ColonyJobTests.colony(t, "Doors", Astral.LUNAR, 3, false, 5);
        try {
            JobWalkTests.ground(t);
            ColonyTestKit.hire(k.p(), k.hutPos(), k.d());
            BlockPos d = MID.offset(4, 0, 0);
            door(t, d);
            k.d().openJobDoorForTest(t.absolutePos(d));
            t.assertTrue(open(t, d), "setup: opened by its walk");
            Entity stand = EntityType.ARMOR_STAND.create(t.getLevel());
            BlockPos a = t.absolutePos(d);
            stand.moveTo(a.getX() + 0.5, a.getY(), a.getZ() + 0.5);
            t.getLevel().addFreshEntity(stand);
            k.d().closeJobDoors();
            t.assertTrue(open(t, d), "someone stands in the door: it stays open");
            stand.discard();
            k.d().closeJobDoors();
            t.assertFalse(open(t, d), "empty again: shut");
            k.d().openJobDoorForTest(t.absolutePos(d));
            k.d().remove(Entity.RemovalReason.UNLOADED_TO_CHUNK);
            t.assertFalse(open(t, d), "its chunk unloaded: shut first");
            t.succeed();
        } finally { ColonyJobTests.done(t, k); }
    }

    /** a target beyond one search: the walk takes the long way; once the net gave up on it, No path for a while */
    @GameTest(template = "field", timeoutTicks = 200, batch = "late_far")
    public static void aFarTargetTheNetGaveUpOnStaysNoPath(GameTestHelper t) {
        if (ColonyJobTests.skip(t)) return;
        ColonyJobTests.Colony k = ColonyJobTests.colony(t, "Far", Astral.LUNAR, 3, false, 5);
        k.d().ownWalkForTests = true;  /* JobWalker's walk (the fallback) */
        JobWalkTests.cleanup(t, k, 200);
        JobWalkTests.ground(t);
        ColonyTestKit.hire(k.p(), k.hutPos(), k.d());
        BlockPos far = t.absolutePos(new BlockPos(2 + 44, 1, JobWalkTests.MID));
        net.minecraft.world.level.ChunkPos fc = new net.minecraft.world.level.ChunkPos(far);
        t.getLevel().setChunkForced(fc.x, fc.z, true);  /* its target's chunk ticking, as a colony's land is round a player */
        t.runAtTickTime(199, () -> t.getLevel().setChunkForced(fc.x, fc.z, false));
        for (int x = 0; x < 48; x++) t.getLevel().setBlock(t.absolutePos(new BlockPos(2 + x, 0, JobWalkTests.MID)), Blocks.STONE.defaultBlockState(), 3);
        String[] said = new String[2];
        t.startSequence()
            .thenExecute(() -> { k.d().setStaying(true); JobNetTests.put(t, k.d(), new BlockPos(2, 1, JobWalkTests.MID)); })
            .thenIdle(40)  /* the forced chunk entity-ticking, the drekki on the ground */
            .thenExecute(() -> { said[0] = WalkTestKit.go(k.d(), far, 2, 3); WalkTestKit.gaveUp(k.d(), far); k.d().getNavigation().stop(); said[1] = WalkTestKit.go(k.d(), far, 2, 3); })
            .thenExecute(() -> {
                t.assertTrue("WALKING".equals(said[0]), "beyond one search: the long way (" + said[0] + "): " + WalkTestKit.info(k.d()));
                t.assertTrue("NO_PATH".equals(said[1]) && "colony.status.no_path".equals(WalkTestKit.tabStatus(k.d())), "after the net gave up: No path, not the long way again (" + said[1] + ")");
                ColonyJobTests.done(t, k);
            })
            .thenSucceed();
    }

    /** the unstick's landing: the spot itself when clear; a block at its head height: a clear spot within 2 */
    @GameTest(template = "field", timeoutTicks = 100, batch = "late_unstick")
    public static void theBuilderUnstickLandsOnAClearSpot(GameTestHelper t) {
        JobWalkTests.ground(t);
        var z = t.spawn(EntityType.VILLAGER, MID);
        BlockPos spot = t.absolutePos(MID.offset(3, 0, 0));
        t.assertTrue(spot.equals(StableTestKit.unstickSpot(z, spot)), "a clear spot: itself");
        t.setBlock(MID.offset(3, 1, 0), Blocks.STONE);
        BlockPos alt = StableTestKit.unstickSpot(z, spot);
        t.assertTrue(alt != null && !alt.equals(spot) && alt.distSqr(spot) <= 8 && t.getLevel().noCollision(z, z.getDimensions(z.getPose()).makeBoundingBox(net.minecraft.world.phys.Vec3.atBottomCenterOf(alt))),
            "a block where its head goes: a clear spot within 2 (" + alt + ")");
        t.succeed();
    }

    /** a ladder shaft with a closed oak trapdoor on top: the guard climbs through it to its post, the trapdoor shut again */
    @GameTest(template = "field", timeoutTicks = 1200, batch = "late_trapdoor")
    public static void aGuardClimbsThroughATrapdoor(GameTestHelper t) {
        if (ColonyJobTests.skip(t)) return;
        ColonyJobTests.Colony k = ColonyJobTests.colony(t, "Trap", Astral.LUNAR, 3, false, 5);
        JobWalkTests.cleanup(t, k, 1200);
        JobWalkTests.ground(t);
        BlockPos post = JobWalkTests.tower(t, 4, 0);
        BlockPos trap = new BlockPos(JobWalkTests.MID - 2, 5, JobWalkTests.MID);
        t.setBlock(trap, Blocks.OAK_TRAPDOOR.defaultBlockState().setValue(TrapDoorBlock.HALF, Half.BOTTOM).setValue(TrapDoorBlock.OPEN, false));
        WalkTestKit.guardAt(k.hut(), t.absolutePos(post));
        ColonyTestKit.hire(k.p(), k.hutPos(), k.d());
        boolean[] opened = {false};
        t.onEachTick(() -> { if (t.getBlockState(trap).getValue(TrapDoorBlock.OPEN)) opened[0] = true; });
        BlockPos below = new BlockPos(JobWalkTests.MID + 6, 1, JobWalkTests.MID);
        t.startSequence()
            .thenWaitUntil(() -> t.assertTrue(k.d().blockPosition().distSqr(t.absolutePos(post)) <= 9 && k.d().getY() >= t.absolutePos(post).getY() - 0.1 && k.d().onGround(),
                "on the tower top by its post: " + WalkTestKit.info(k.d())))
            .thenExecute(() -> {
                t.assertTrue(opened[0], "it opened the trapdoor on its way up");
                WalkTestKit.guardAt(k.hut(), t.absolutePos(below));  /* off the tower: it leaves the trapdoor (the way down is the ladder) */
            })
            .thenWaitUntil(() -> t.assertTrue(!t.getBlockState(trap).getValue(TrapDoorBlock.OPEN) && k.d().getY() < t.absolutePos(post).getY() - 1,
                "the trapdoor shut behind it once it went down: " + WalkTestKit.info(k.d())))
            .thenExecute(() -> ColonyJobTests.done(t, k))
            .thenSucceed();
    }

    /** the builder unstick's stall rule: under a spot 3 up, not moving, no block placed for 10 s: stalled (and a clear
     *  landing next to the spot); working from 3 blocks away on its level with the progress moving on: never stalled */
    @GameTest(template = "field", timeoutTicks = 100, batch = "late_unstick_rule")
    public static void theBuilderUnstickActsOnAStallNotOnWork(GameTestHelper t) {
        JobWalkTests.ground(t);
        BlockPos under = t.absolutePos(MID), spot = under.offset(-1, 3, 0);
        for (int y = 0; y < 3; y++) t.setBlock(MID.offset(-1, y, 0), Blocks.OAK_PLANKS);  /* a 3-high wall, its top the spot */
        java.util.List<Object[]> stuck = new java.util.ArrayList<>(), working = new java.util.ArrayList<>();
        BlockPos p0 = new BlockPos(1, 5, 4);
        for (long tick = 0; tick <= 220; tick += 20) {
            stuck.add(new Object[]{under, p0, tick});  /* bouncing in place under the spot, no block placed */
            working.add(new Object[]{under.offset(3, 0, 0), new BlockPos(1 + (int) (tick / 20), 5, 4), tick});  /* 3 away, a block placed each second */
        }
        t.assertTrue(StableTestKit.unstickStalled(stuck), "under a spot 3 up, nothing placed for 11 s: stalled");
        t.assertFalse(StableTestKit.unstickStalled(working), "3 blocks from its spot on its level, placing: never stalled");
        t.assertFalse(StableTestKit.unstickStalled(stuck.subList(0, 9)), "8 s: not yet");
        var z = t.spawn(EntityType.VILLAGER, MID.offset(3, 0, 0));
        BlockPos to = StableTestKit.unstickSpot(z, spot);
        t.assertTrue(to != null && to.distSqr(spot) <= 8, "a clear landing on or by the wall top: " + to);
        t.succeed();
    }

    /** final pass review, finding 4: with every doze roll dozing, a guard standing in a gate it opened does not doze there
     *  (a doze stops its walk where it is: the gate stayed open for the whole doze); sent on, once through and the gate
     *  shut behind it, it dozes */
    @GameTest(template = "field", timeoutTicks = 600, batch = "late_doze")
    public static void aGuardDozesNeverInAGateItHolds(GameTestHelper t) {
        if (ColonyJobTests.skip(t)) return;
        ColonyJobTests.Colony k = ColonyJobTests.colony(t, "Dozer", Astral.LUNAR, 3, false, 5);
        JobWalkTests.cleanup(t, k, 600);
        JobWalkTests.ground(t);
        BlockPos gate = MID, beyond = MID.offset(7, 0, 0);
        t.setBlock(gate, Blocks.OAK_FENCE_GATE.defaultBlockState().setValue(net.minecraft.world.level.block.FenceGateBlock.FACING, Direction.EAST));
        WalkTestKit.guardAt(k.hut(), t.absolutePos(gate));
        ColonyTestKit.hire(k.p(), k.hutPos(), k.d());
        JobNetTests.put(t, k.d(), gate);
        k.d().openJobDoorForTest(t.absolutePos(gate));
        WalkTestKit.alwaysDoze(k.d(), true);
        boolean[] dozedInGate = {false};
        t.onEachTick(() -> { if (k.d().isSleepingLoop() && k.d().atJobDoor()) dozedInGate[0] = true; });
        t.runAtTickTime(80, () -> {
            t.assertTrue(k.d().atJobDoor() && t.getBlockState(gate).getValue(net.minecraft.world.level.block.FenceGateBlock.OPEN), "setup: it stands in the gate it opened: " + WalkTestKit.info(k.d()));
            t.assertFalse(dozedInGate[0] || k.d().isSleepingLoop(), "no doze in the gate it holds open (rolls at every work second)");
            WalkTestKit.guardAt(k.hut(), t.absolutePos(beyond));  /* sent on through it */
            WalkTestKit.alwaysDoze(k.d(), true);
        });
        t.runAtTickTime(596, () -> WalkTestKit.alwaysDoze(k.d(), false));  /* off again (and at every colony test's start: ColonyTestKit.clearStale) */
        t.succeedWhen(() -> {
            t.assertTrue(t.getTick() > 100 && k.d().isSleepingLoop(), "through the gate, it dozes: " + WalkTestKit.info(k.d()));
            t.assertFalse(dozedInGate[0], "never in the gate");
            t.assertFalse(t.getBlockState(gate).getValue(net.minecraft.world.level.block.FenceGateBlock.OPEN), "the gate is shut behind it");
            WalkTestKit.alwaysDoze(k.d(), false);
            ColonyJobTests.done(t, k);
        });
    }
}
