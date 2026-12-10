package dev.frosthaven.ranchercompanion.test;

import dev.frosthaven.ranchercompanion.compat.minecolonies.ColonyTestKit;
import dev.frosthaven.ranchercompanion.compat.minecolonies.WalkTestKit;
import dev.frosthaven.ranchercompanion.entity.DrekkiEntity;
import dev.frosthaven.ranchercompanion.look.Astral;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.FenceGateBlock;
import net.minecraft.world.level.block.LadderBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** Employed drekki walking (spec, Employed drekki walking, the stuck net and Recall; Pom Pom's report, 0.9.7): a guard
 *  through a closed fence gate and round to a gate aside, a courier through closed doors and a one-wide doorway, a
 *  courier in a real warehouse, and ladders. Colony run; each its own batch (their colonies' claims would overlap) */
@GameTestHolder("rancher_colonies")
@PrefixGameTestTemplate(false)
public final class JobWalkTests {
    private JobWalkTests() {}

    /** the ring's corners and its middle (the post or the home) */
    static final int LO = 18, HI = 26, MID = 22;
    static final BlockPos INSIDE = new BlockPos(MID, 1, MID);

    /** stone under the whole field (the colony's helpers lay only the stable's 13 by 13) */
    static void ground(GameTestHelper t) {
        for (int x = 0; x < 33; x++) for (int z = 0; z < 33; z++) t.setBlock(new BlockPos(x, 0, z), Blocks.STONE);
    }

    /** a fence ring round the middle with one closed gate in it at {@code gate} */
    static void ring(GameTestHelper t, BlockPos gate, Block fence, Block gateBlock) {
        java.util.List<BlockPos> placed = new java.util.ArrayList<>();
        for (int i = LO; i <= HI; i++) for (BlockPos p : new BlockPos[]{new BlockPos(i, 1, LO), new BlockPos(i, 1, HI), new BlockPos(LO, 1, i), new BlockPos(HI, 1, i)}) {
            if (p.equals(gate)) continue;
            t.setBlock(p, fence); placed.add(p);
        }
        Direction facing = gate.getX() == LO || gate.getX() == HI ? Direction.EAST : Direction.SOUTH;
        t.setBlock(gate, gateBlock.defaultBlockState().setValue(FenceGateBlock.FACING, facing).setValue(FenceGateBlock.OPEN, false));
        settle(t, placed);
    }

    /** fences and walls take their joined shapes */
    static void settle(GameTestHelper t, java.util.List<BlockPos> rel) {
        var l = t.getLevel();
        for (BlockPos r : rel) { BlockPos p = t.absolutePos(r); l.setBlock(p, Block.updateFromNeighbourShapes(l.getBlockState(p), l, p), 2); }
    }

    /** a 3-high stone room round the middle with a closed door in its west wall, reached through a one-wide passage */
    static void room(GameTestHelper t, Block door) {
        for (int i = LO; i <= HI; i++) for (int y = 1; y <= 3; y++)
            for (BlockPos p : new BlockPos[]{new BlockPos(i, y, LO), new BlockPos(i, y, HI), new BlockPos(LO, y, i), new BlockPos(HI, y, i)}) t.setBlock(p, Blocks.STONE);
        for (int i = LO; i <= HI; i++) for (int k = LO; k <= HI; k++) t.setBlock(new BlockPos(i, 4, k), Blocks.STONE);
        for (int x = LO - 3; x < LO; x++) for (int y = 1; y <= 3; y++) {  /* the passage: one wide, two high, 3 long */
            t.setBlock(new BlockPos(x, y, MID - 1), Blocks.STONE); t.setBlock(new BlockPos(x, y, MID + 1), Blocks.STONE);
            if (y == 3) t.setBlock(new BlockPos(x, y, MID), Blocks.STONE);
        }
        t.setBlock(new BlockPos(LO, 3, MID), Blocks.STONE);
        BlockState lower = door.defaultBlockState().setValue(DoorBlock.FACING, Direction.EAST).setValue(DoorBlock.OPEN, false);
        t.setBlock(new BlockPos(LO, 1, MID), lower.setValue(DoorBlock.HALF, DoubleBlockHalf.LOWER));
        t.setBlock(new BlockPos(LO, 2, MID), lower.setValue(DoorBlock.HALF, DoubleBlockHalf.UPPER));
    }

    /** its colony deleted just before the timeout, so a failing test leaves no claim for the next batch */
    static void cleanup(GameTestHelper t, ColonyJobTests.Colony k, int timeout) { t.runAtTickTime(timeout - 3, () -> ColonyJobTests.done(t, k)); }

    /** a block of another mod; missing (that mod not loaded) the test fails, it never runs on a stand-in */
    static Block block(String id) {
        var b = BuiltInRegistries.BLOCK.get(ResourceLocation.parse(id));
        if (b == Blocks.AIR) throw new net.minecraft.gametest.framework.GameTestAssertException(id + " is not loaded: this test needs Domum Ornamentum (run/mods-colony)");
        return b;
    }

    // ---- guards and gates ---------------------------------------------------------------------------------------------

    static void guardBehindAGate(GameTestHelper t, BlockPos gate, Block fence, Block gateBlock) {
        if (ColonyJobTests.skip(t)) return;
        ColonyJobTests.Colony k = ColonyJobTests.colony(t, "Gate", Astral.LUNAR, 3, false, 5);
        cleanup(t, k, 1200);
        ground(t);
        ring(t, gate, fence, gateBlock);
        WalkTestKit.guardAt(k.hut(), t.absolutePos(INSIDE));
        ColonyTestKit.hire(k.p(), k.hutPos(), k.d());
        boolean[] in = {false};
        t.onEachTick(() -> { if (k.d().blockPosition().distSqr(t.absolutePos(INSIDE)) <= 9) in[0] = true; });
        t.runAtTickTime(1150, () -> { if (!in[0]) org.slf4j.LoggerFactory.getLogger("job walk").warn("[gate] guard never got in: {}", WalkTestKit.info(k.d())); });
        t.succeedWhen(() -> {
            t.assertTrue(in[0], "the guard reached its post inside the fence ring: " + WalkTestKit.info(k.d()));
            t.assertFalse(t.getBlockState(gate).getValue(FenceGateBlock.OPEN), "the gate it opened is closed behind it");
            ColonyJobTests.done(t, k);
        });
    }

    @GameTest(template = "field", timeoutTicks = 1200, batch = "walk_gate")
    public static void aGuardPassesAClosedGateToItsPost(GameTestHelper t) {
        guardBehindAGate(t, new BlockPos(LO, 1, MID), Blocks.OAK_FENCE, Blocks.OAK_FENCE_GATE);
    }

    @GameTest(template = "field", timeoutTicks = 1200, batch = "walk_gate_aside")
    public static void aGuardWalksRoundToAGateAside(GameTestHelper t) {
        guardBehindAGate(t, new BlockPos(HI, 1, MID), Blocks.OAK_FENCE, Blocks.OAK_FENCE_GATE);
    }

    @GameTest(template = "field", timeoutTicks = 1200, batch = "walk_gate_do")
    public static void aGuardPassesADomumOrnamentumGate(GameTestHelper t) {
        guardBehindAGate(t, new BlockPos(LO, 1, MID), Blocks.SPRUCE_FENCE, block("domum_ornamentum:vanilla_fence_gate_compat"));
    }

    /** a block diagonally beside the cell in front of the west gate (outside), north or south of it: a MineColonies hut
     *  block, as by a live colony's gate (2026-12-07: the guard cut the corner past it, wedged, left the gate open, and its
     *  tab showed no "No path"), or a full stone block */
    static void guardPastABlockByTheGate(GameTestHelper t, String block, int side) {
        if (ColonyJobTests.skip(t)) return;
        BlockPos gate = new BlockPos(LO, 1, MID);
        ColonyJobTests.Colony k = ColonyJobTests.colony(t, "Corner", Astral.LUNAR, 3, false, 5);
        cleanup(t, k, 1200);
        ground(t);
        ring(t, gate, Blocks.OAK_FENCE, Blocks.OAK_FENCE_GATE);
        Block b = block.equals("stone") ? Blocks.STONE : block(block);
        t.setBlock(gate.offset(-2, 0, side), b);
        WalkTestKit.guardAt(k.hut(), t.absolutePos(INSIDE));
        ColonyTestKit.hire(k.p(), k.hutPos(), k.d());
        boolean[] in = {false};
        t.onEachTick(() -> { if (k.d().blockPosition().distSqr(t.absolutePos(INSIDE)) <= 9) in[0] = true; });
        t.runAtTickTime(1150, () -> { if (!in[0]) org.slf4j.LoggerFactory.getLogger("job walk").warn("[corner] guard never got in: {}", WalkTestKit.info(k.d())); });
        t.succeedWhen(() -> {
            t.assertTrue(in[0], "the guard reached its post past the " + block + " by the gate: " + WalkTestKit.info(k.d()));
            t.assertFalse(t.getBlockState(gate).getValue(FenceGateBlock.OPEN), "the gate it opened is closed behind it");
            ColonyJobTests.done(t, k);
        });
    }

    @GameTest(template = "field", timeoutTicks = 1200, batch = "walk_corner_hut_n")
    public static void aGuardPassesAHutBlockNorthOfTheGate(GameTestHelper t) { guardPastABlockByTheGate(t, "minecolonies:blockhutfletcher", -1); }

    @GameTest(template = "field", timeoutTicks = 1200, batch = "walk_corner_hut_s")
    public static void aGuardPassesAHutBlockSouthOfTheGate(GameTestHelper t) { guardPastABlockByTheGate(t, "minecolonies:blockhutfletcher", 1); }

    @GameTest(template = "field", timeoutTicks = 1200, batch = "walk_corner_stone_n")
    public static void aGuardPassesStoneNorthOfTheGate(GameTestHelper t) { guardPastABlockByTheGate(t, "stone", -1); }

    @GameTest(template = "field", timeoutTicks = 1200, batch = "walk_corner_stone_s")
    public static void aGuardPassesStoneSouthOfTheGate(GameTestHelper t) { guardPastABlockByTheGate(t, "stone", 1); }

    /** the gate's inside walled off: no way in. Its post is within a guard's 8 block slack of the gate, so it waits at the
     *  nearest spot (a far post is No path: JobNetTests); the gate it opened trying is closed again, not left open */
    @GameTest(template = "field", timeoutTicks = 1200, batch = "walk_corner_none")
    public static void aGuardWithNoWayInLeavesTheGateClosed(GameTestHelper t) {
        if (ColonyJobTests.skip(t)) return;
        BlockPos gate = new BlockPos(LO, 1, MID);
        ColonyJobTests.Colony k = ColonyJobTests.colony(t, "NoWay", Astral.LUNAR, 3, false, 5);
        cleanup(t, k, 1200);
        ground(t);
        ring(t, gate, Blocks.OAK_FENCE, Blocks.OAK_FENCE_GATE);
        for (int y = 1; y <= 2; y++) t.setBlock(gate.offset(1, y - 1, 0), Blocks.STONE);
        t.setBlock(gate.offset(-2, 0, -1), block("minecolonies:blockhutfletcher"));
        WalkTestKit.guardAt(k.hut(), t.absolutePos(INSIDE));
        ColonyTestKit.hire(k.p(), k.hutPos(), k.d());
        t.runAtTickTime(900, () -> {
            t.assertTrue(k.d().blockPosition().distSqr(t.absolutePos(INSIDE)) <= 8 * 8, "it waits as near as it gets: " + WalkTestKit.info(k.d()));
            t.assertFalse(t.getBlockState(gate).getValue(FenceGateBlock.OPEN), "the gate is not left open: " + WalkTestKit.info(k.d()));
            ColonyJobTests.done(t, k);
            t.succeed();
        });
    }

    /** manual patrol between a point outside the ring and one inside it: both visited */
    @GameTest(template = "field", timeoutTicks = 1800, batch = "walk_patrol")
    public static void aGuardPatrolsThroughAGate(GameTestHelper t) {
        if (ColonyJobTests.skip(t)) return;
        ColonyJobTests.Colony k = ColonyJobTests.colony(t, "Patrol", Astral.LUNAR, 3, false, 5);
        cleanup(t, k, 1800);
        ground(t);
        ring(t, new BlockPos(LO, 1, MID), Blocks.OAK_FENCE, Blocks.OAK_FENCE_GATE);
        BlockPos out = new BlockPos(12, 1, MID);
        WalkTestKit.patrol(k.hut(), t.absolutePos(out), t.absolutePos(INSIDE));
        ColonyTestKit.hire(k.p(), k.hutPos(), k.d());
        int[] seen = {0};  /* 1: inside, 2: inside then out again */
        t.onEachTick(() -> {
            BlockPos at = k.d().blockPosition();
            if (seen[0] == 0 && at.distSqr(t.absolutePos(INSIDE)) <= 9) seen[0] = 1;
            if (seen[0] == 1 && at.distSqr(t.absolutePos(out)) <= 9) seen[0] = 2;
        });
        t.succeedWhen(() -> {
            t.assertTrue(seen[0] == 2, "patrolled in through the gate and out again (" + seen[0] + "): " + WalkTestKit.info(k.d()));
            ColonyJobTests.done(t, k);
        });
    }

    // ---- couriers and doors -------------------------------------------------------------------------------------------

    static void courierThroughADoor(GameTestHelper t, int stage, Block door) {
        if (ColonyJobTests.skip(t)) return;
        t.getLevel().setDayTime(1000);
        ColonyJobTests.Colony k = ColonyJobTests.colony(t, "Door", Astral.SOLAR, stage, true, 5);
        cleanup(t, k, 1600);
        ground(t);
        room(t, door);
        Object home = ColonyTestKit.home(t.getLevel(), k.c(), t.absolutePos(INSIDE), 1);
        ColonyTestKit.hire(k.p(), k.hutPos(), k.d());
        net.neoforged.neoforge.items.ItemHandlerHelper.insertItemStacked(ColonyTestKit.items(k.hut()), new ItemStack(Items.BREAD, 8), false);
        Object token = ColonyTestKit.deliver(k.c(), k.hut(), home, new ItemStack(Items.BREAD, 8));
        t.succeedWhen(() -> {
            t.assertTrue(ColonyTestKit.count(home, Items.BREAD) == 8, "the home behind the door has the bread (" + ColonyTestKit.count(home, Items.BREAD) + ", "
                + ColonyTestKit.state(k.c(), token) + "): " + WalkTestKit.info(k.d()));
            t.assertFalse(t.getBlockState(new BlockPos(LO, 1, MID)).getValue(DoorBlock.OPEN), "the door it opened is closed behind it");
            ColonyJobTests.done(t, k);
        });
    }

    @GameTest(template = "field", timeoutTicks = 1600, batch = "walk_door_mature")
    public static void aMatureCourierPassesAClosedDoor(GameTestHelper t) { courierThroughADoor(t, 3, Blocks.OAK_DOOR); }

    @GameTest(template = "field", timeoutTicks = 1600, batch = "walk_door_fledgling")
    public static void aFledglingCourierPassesAClosedDoor(GameTestHelper t) { courierThroughADoor(t, 2, Blocks.OAK_DOOR); }

    @GameTest(template = "field", timeoutTicks = 1600, batch = "walk_door_do")
    public static void aCourierPassesADomumOrnamentumDoor(GameTestHelper t) {
        courierThroughADoor(t, 3, block("domum_ornamentum:vanilla_doors_compat"));
    }

    /** a courier delivers to a home inside a fence ring whose only way in is a closed gate (the home is 5 blocks inside:
     *  beyond its reach from the fence); the gate is shut behind it */
    @GameTest(template = "field", timeoutTicks = 1600, batch = "walk_gate_courier")
    public static void aCourierPassesAClosedGate(GameTestHelper t) {
        if (ColonyJobTests.skip(t)) return;
        t.getLevel().setDayTime(1000);
        ColonyJobTests.Colony k = ColonyJobTests.colony(t, "GateCourier", Astral.SOLAR, 3, true, 5);
        cleanup(t, k, 1600);
        ground(t);
        BlockPos gate = new BlockPos(LO, 1, MID);
        ring(t, gate, Blocks.OAK_FENCE, Blocks.OAK_FENCE_GATE);
        Object home = ColonyTestKit.home(t.getLevel(), k.c(), t.absolutePos(INSIDE), 1);
        ColonyTestKit.hire(k.p(), k.hutPos(), k.d());
        net.neoforged.neoforge.items.ItemHandlerHelper.insertItemStacked(ColonyTestKit.items(k.hut()), new ItemStack(Items.BREAD, 8), false);
        Object token = ColonyTestKit.deliver(k.c(), k.hut(), home, new ItemStack(Items.BREAD, 8));
        t.succeedWhen(() -> {
            t.assertTrue(ColonyTestKit.count(home, Items.BREAD) == 8, "the home inside the ring has the bread (" + ColonyTestKit.state(k.c(), token) + "): " + WalkTestKit.info(k.d()));
            t.assertFalse(t.getBlockState(gate).getValue(FenceGateBlock.OPEN), "the gate it opened is closed behind it");
            ColonyJobTests.done(t, k);
        });
    }

    /** her farm pen (2026-12-09): hay bales inside against the fence. The search called the top of the fence ground, level
     *  with the hay, and the courier stood on the fence; it leaves by the gate and never stands on a fence */
    @GameTest(template = "field", timeoutTicks = 1600, batch = "walk_fence_top")
    public static void aCourierNeverClimbsOntoAFenceFromHay(GameTestHelper t) {
        if (ColonyJobTests.skip(t)) return;
        t.getLevel().setDayTime(1000);
        ColonyJobTests.Colony k = ColonyJobTests.colony(t, "FenceTop", Astral.SOLAR, 3, true, 5);
        cleanup(t, k, 1600);
        ground(t);
        BlockPos gate = new BlockPos(LO, 1, MID);
        ring(t, gate, Blocks.OAK_FENCE, Blocks.OAK_FENCE_GATE);
        for (int z = LO + 1; z < HI; z++) t.setBlock(new BlockPos(HI - 1, 1, z), Blocks.HAY_BLOCK);
        Object home = ColonyTestKit.home(t.getLevel(), k.c(), t.absolutePos(new BlockPos(HI + 5, 1, MID)), 1);
        ColonyTestKit.hire(k.p(), k.hutPos(), k.d());
        net.neoforged.neoforge.items.ItemHandlerHelper.insertItemStacked(ColonyTestKit.items(k.hut()), new ItemStack(Items.BREAD, 8), false);
        BlockPos onHay = t.absolutePos(new BlockPos(HI - 1, 2, MID));
        boolean[] onFence = {false}, placed = {false};
        Object[] token = {null};
        t.onEachTick(() -> {
            /* the bread fetched (its first leg done): onto the hay by the east fence, the home beyond it */
            if (!placed[0] && token[0] == null) token[0] = ColonyTestKit.deliver(k.c(), k.hut(), home, new ItemStack(Items.BREAD, 8));
            if (!placed[0] && dev.frosthaven.ranchercompanion.compat.minecolonies.couriers.CourierWork.empty(k.d().bagStorage()) == false) {
                placed[0] = true;
                k.d().getNavigation().stop();
                k.d().moveTo(onHay.getX() + 0.5, onHay.getY(), onHay.getZ() + 0.5);
            }
            BlockPos below = k.d().blockPosition().below();
            if (placed[0] && t.getLevel().getBlockState(below).getBlock() instanceof net.minecraft.world.level.block.FenceBlock) onFence[0] = true;
        });
        t.succeedWhen(() -> {
            t.assertTrue(ColonyTestKit.count(home, Items.BREAD) == 8, "the home past the fence has the bread (" + ColonyTestKit.state(k.c(), token[0]) + "): " + WalkTestKit.info(k.d()));
            t.assertFalse(onFence[0], "it never stood on the fence");
            ColonyJobTests.done(t, k);
        });
    }

    /** a courier delivers to a home on a tower top that only a ladder reaches (out of its reach from the ground) */
    static void courierUpALadder(GameTestHelper t, int stage) {
        if (ColonyJobTests.skip(t)) return;
        t.getLevel().setDayTime(1000);
        ColonyJobTests.Colony k = ColonyJobTests.colony(t, "LadderCourier", Astral.SOLAR, stage, true, 5);
        cleanup(t, k, 1600);
        ground(t);
        BlockPos stand = tower(t, 6, 0);
        Object home = ColonyTestKit.home(t.getLevel(), k.c(), t.absolutePos(new BlockPos(MID, 7, MID)), 1);
        ColonyTestKit.hire(k.p(), k.hutPos(), k.d());
        net.neoforged.neoforge.items.ItemHandlerHelper.insertItemStacked(ColonyTestKit.items(k.hut()), new ItemStack(Items.BREAD, 8), false);
        Object token = ColonyTestKit.deliver(k.c(), k.hut(), home, new ItemStack(Items.BREAD, 8));
        t.succeedWhen(() -> {
            t.assertTrue(ColonyTestKit.count(home, Items.BREAD) == 8, "the home on the tower has the bread (" + ColonyTestKit.state(k.c(), token) + "), stand "
                + t.absolutePos(stand).toShortString() + ": " + WalkTestKit.info(k.d()));
            ColonyJobTests.done(t, k);
        });
    }

    @GameTest(template = "field", timeoutTicks = 1600, batch = "walk_ladder_courier_mature")
    public static void aMatureCourierClimbsALadder(GameTestHelper t) { courierUpALadder(t, 3); }

    @GameTest(template = "field", timeoutTicks = 1600, batch = "walk_ladder_courier_fledgling")
    public static void aFledglingCourierClimbsALadder(GameTestHelper t) { courierUpALadder(t, 2); }

    /** a courier inside MineColonies' own warehouse (Medieval Oak, level 1): its racks, counters and doors, out to a home
     *  and back with a pickup */
    static void courierInAWarehouse(GameTestHelper t, int stage) {
        if (ColonyJobTests.skip(t)) return;
        t.getLevel().setDayTime(1000);
        var p = ColonyJobTests.player(t, "Warehouse");
        DrekkiEntity d = ColonyJobTests.mature(t, p, Astral.SOLAR, new BlockPos(10, 1, 10));
        if (stage != 3) d.setLook(stage, d.line(), d.diet(), d.astral(), d.horn());
        ground(t);
        var l = t.getLevel();
        BlockPos hutPos = t.absolutePos(new BlockPos(12, 1, 14));
        var c = ColonyTestKit.colony(l, t.absolutePos(new BlockPos(1, 1, 1)), p);
        ColonyJobTests.Colony k = new ColonyJobTests.Colony(c, ColonyTestKit.warehouse(l, c, hutPos, 1), hutPos, d, p);
        cleanup(t, k, 2400);
        try {
            for (int i : new int[]{0, 1, 6}) ColonyTestKit.home(l, c, t.absolutePos(ColonyJobTests.HOMES[i]), 1);
            ColonyJobTests.stable(t, c);
            String built = WalkTestKit.build(k.hut(), "Medieval Oak", "craftsmanship/storage/warehouse1.blueprint");
            t.assertTrue(built == null, "the warehouse was built: " + built);
            ColonyTestKit.courierBag(d);
            BlockPos inside = WalkTestKit.free(d, hutPos);  /* by its hut block, inside the hall */
            d.moveTo(inside.getX() + 0.5, inside.getY(), inside.getZ() + 0.5);
            ColonyTestKit.hire(p, hutPos, d);
            t.assertTrue(d.atColonyWork(), "hired: " + ColonyTestKit.why(p, hutPos, d));
            Object home = ColonyTestKit.building(c, t.absolutePos(ColonyJobTests.HOMES[0]));
            net.neoforged.neoforge.items.ItemHandlerHelper.insertItemStacked(ColonyTestKit.items(k.hut()), new ItemStack(Items.BREAD, 8), false);
            Object token = ColonyTestKit.deliver(c, k.hut(), home, new ItemStack(Items.BREAD, 8));
            t.succeedWhen(() -> {
                t.assertTrue(ColonyTestKit.count(home, Items.BREAD) == 8, "the home has the bread from the warehouse (" + ColonyTestKit.state(k.c(), token) + "): " + WalkTestKit.info(k.d()));
                ColonyJobTests.done(t, k);
            });
        } catch (RuntimeException ex) { ColonyJobTests.done(t, k); throw ex; }
    }

    @GameTest(template = "field", timeoutTicks = 2400, batch = "walk_warehouse_mature")
    public static void aMatureCourierWorksInAWarehouse(GameTestHelper t) { courierInAWarehouse(t, 3); }

    @GameTest(template = "field", timeoutTicks = 2400, batch = "walk_warehouse_fledgling")
    public static void aFledglingCourierWorksInAWarehouse(GameTestHelper t) { courierInAWarehouse(t, 2); }

    // ---- ladders ------------------------------------------------------------------------------------------------------

    /** a plank tower 3 by 3 with its top at y {@code top} (one stands at top + 1), a ladder up its west face, and a roof
     *  {@code room} blocks above its top (0: none) */
    static BlockPos tower(GameTestHelper t, int top, int room) {
        for (int x = MID - 1; x <= MID + 1; x++) for (int z = MID - 1; z <= MID + 1; z++) {
            for (int y = 1; y <= top; y++) t.setBlock(new BlockPos(x, y, z), Blocks.OAK_PLANKS);
            if (room > 0) t.setBlock(new BlockPos(x, top + 1 + room, z), Blocks.OAK_PLANKS);
        }
        for (int y = 1; y <= top; y++) t.setBlock(new BlockPos(MID - 2, y, MID), Blocks.LADDER.defaultBlockState().setValue(LadderBlock.FACING, Direction.WEST));
        return new BlockPos(MID + 1, top + 1, MID);
    }

    /** a guard whose post is on top of a tower with only a ladder up: it climbs (its hitbox fits), and stands there */
    @GameTest(template = "field", timeoutTicks = 1200, batch = "walk_ladder")
    public static void aGuardClimbsALadderToItsPost(GameTestHelper t) {
        if (ColonyJobTests.skip(t)) return;
        ColonyJobTests.Colony k = ColonyJobTests.colony(t, "Ladder", Astral.LUNAR, 3, false, 5);
        cleanup(t, k, 1200);
        ground(t);
        BlockPos post = tower(t, 4, 0);
        WalkTestKit.guardAt(k.hut(), t.absolutePos(post));
        ColonyTestKit.hire(k.p(), k.hutPos(), k.d());
        t.succeedWhen(() -> {
            t.assertTrue(k.d().blockPosition().distSqr(t.absolutePos(post)) <= 9 && k.d().getY() >= t.absolutePos(post).getY() - 0.1 && k.d().onGround(),
                "on the tower top by its post: " + WalkTestKit.info(k.d()));
            ColonyJobTests.done(t, k);
        });
    }

    /** the same tower with a roof one block over its top: a Mature does not fit up there. It waits at the ladder's
     *  foot, near enough to guard from (no "No path"), and neither hangs on the ladder nor is moved by the net */
    @GameTest(template = "field", timeoutTicks = 1400, batch = "walk_ladder_low")
    public static void aGuardTooLargeForTheTowerTopWaitsBelow(GameTestHelper t) {
        if (ColonyJobTests.skip(t)) return;
        ColonyJobTests.Colony k = ColonyJobTests.colony(t, "Low", Astral.LUNAR, 3, false, 5);
        cleanup(t, k, 1400);
        ground(t);
        BlockPos post = tower(t, 4, 1);
        WalkTestKit.guardAt(k.hut(), t.absolutePos(post));
        ColonyTestKit.hire(k.p(), k.hutPos(), k.d());
        WalkTestKit.takeNet();
        BlockPos postAbs = t.absolutePos(post);
        t.runAtTickTime(1300, () -> {
            try {
                /* 0.11.6 (MineColonies' navigation): it waits on the ground below, within a guard's reach of its post (it
                   sees and fights from there); JobWalker's walk waited exactly at the ladder's foot */
                t.assertTrue(k.d().blockPosition().distSqr(postAbs) <= 64 && k.d().onGround() && !k.d().onClimbable(), "waits on the ground below its post: " + WalkTestKit.info(k.d()));
                t.assertTrue(!"colony.status.no_path".equals(WalkTestKit.tabStatus(k.d())), "near enough to guard: no No path (" + WalkTestKit.tabStatus(k.d()) + ")");
                t.assertTrue(WalkTestKit.takeNet().isEmpty(), "the net left it there");
                t.succeed();
            } finally { ColonyJobTests.done(t, k); }
        });
    }

    /** only a drekki at a colony job plans through a closed gate or up a ladder: the same drekki before its hire plans
     *  neither (a hatchery's, a follower's or a Create job's walk is unchanged) */
    @GameTest(template = "field", timeoutTicks = 200, batch = "walk_only_employed")
    public static void onlyAnEmployedDrekkiPlansThroughGatesAndUpLadders(GameTestHelper t) {
        if (ColonyJobTests.skip(t)) return;
        ColonyJobTests.Colony k = ColonyJobTests.colony(t, "Only", Astral.LUNAR, 3, false, 5);
        k.d().ownWalkForTests = true;  /* JobWalker's evaluator (the walk without MineColonies' navigation) */
        cleanup(t, k, 200);
        ground(t);
        ring(t, new BlockPos(LO, 1, MID), Blocks.OAK_FENCE, Blocks.OAK_FENCE_GATE);
        BlockPos top = new BlockPos(MID - 8, 4 + 1, MID - 8);  /* a second tower west of the ring, a ladder up its west face */
        for (int x = top.getX() - 1; x <= top.getX() + 1; x++) for (int z = top.getZ() - 1; z <= top.getZ() + 1; z++) for (int y = 1; y <= 4; y++) t.setBlock(new BlockPos(x, y, z), Blocks.OAK_PLANKS);
        for (int y = 1; y <= 4; y++) t.setBlock(new BlockPos(top.getX() - 2, y, top.getZ()), Blocks.LADDER.defaultBlockState().setValue(LadderBlock.FACING, Direction.WEST));
        BlockPos start = new BlockPos(12, 1, MID);
        k.d().setStaying(true);  /* the unemployed one stays put, so it plans from the same spot */
        JobNetTests.put(t, k.d(), start);
        boolean[][] seen = new boolean[2][];
        t.runAtTickTime(20, () -> {
            seen[0] = new boolean[]{reaches(k.d(), t.absolutePos(INSIDE)), reaches(k.d(), t.absolutePos(top))};
            k.d().setStaying(false);
            JobNetTests.put(t, k.d(), ColonyJobTests.BESIDE);
            ColonyTestKit.hire(k.p(), k.hutPos(), k.d());
            JobNetTests.put(t, k.d(), start);
        });
        t.runAtTickTime(40, () -> {
            try {
                seen[1] = new boolean[]{reaches(k.d(), t.absolutePos(INSIDE)), reaches(k.d(), t.absolutePos(top))};
                t.assertTrue(k.d().atColonyWork(), "hired");
                t.assertFalse(seen[0][0] || seen[0][1], "unemployed: no way through the closed gate (" + seen[0][0] + ") nor up the ladder (" + seen[0][1] + ")");
                t.assertTrue(seen[1][0] && seen[1][1], "employed: through the gate (" + seen[1][0] + ") and up the ladder (" + seen[1][1] + ")");
                t.succeed();
            } finally { ColonyJobTests.done(t, k); }
        });
    }

    static boolean reaches(DrekkiEntity d, BlockPos to) {
        d.getNavigation().stop();
        var path = dev.frosthaven.ranchercompanion.entity.JobWalker.jobPath(() -> d.getNavigation().createPath(to, 0));  /* a job walk's search */
        return path != null && path.canReach();
    }
}
