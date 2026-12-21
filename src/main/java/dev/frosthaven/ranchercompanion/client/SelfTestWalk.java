package dev.frosthaven.ranchercompanion.client;

import static dev.frosthaven.ranchercompanion.client.SelfTest.close;
import static dev.frosthaven.ranchercompanion.client.SelfTest.cmd;
import static dev.frosthaven.ranchercompanion.client.SelfTest.mc;
import static dev.frosthaven.ranchercompanion.client.SelfTest.quiet;
import static dev.frosthaven.ranchercompanion.client.SelfTest.step;
import static dev.frosthaven.ranchercompanion.client.SelfTest.stepSeen;
import static dev.frosthaven.ranchercompanion.client.SelfTest.stepUntil;
import static dev.frosthaven.ranchercompanion.client.SelfTest.useOn;

import dev.frosthaven.ranchercompanion.compat.minecolonies.ColonyTestKit;
import dev.frosthaven.ranchercompanion.compat.minecolonies.WalkTestKit;
import dev.frosthaven.ranchercompanion.compat.minecolonies.client.ColonyClientKit;
import dev.frosthaven.ranchercompanion.entity.DrekkiEntity;
import java.util.function.Supplier;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.FenceGateBlock;
import net.minecraft.world.level.block.LadderBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;

/**
 * Employed drekki walking in the real game (spec, Employed drekki walk through doors, gates and up ladders; the colony
 * scene calls these): a guard passes a closed fence gate to its post and the gate closes behind it, climbs a ladder to a
 * tower-top post, the hut's Drekki tab shows "No path" for a post it cannot reach, the Recall button (its hover) brings
 * a far-away guard back to the hut, and a courier delivers through a closed wooden door. Pictures: walk_*.
 */
final class SelfTestWalk {
    private SelfTestWalk() {}

    private static <T> T on(Supplier<T> f) {
        var s = mc().getSingleplayerServer();
        return s == null ? null : s.isSameThread() ? f.get() : s.submit(f).join();
    }

    private static ServerLevel level() { var s = mc().getSingleplayerServer(); return s == null ? null : s.overworld(); }

    /** the camera above a spot, looking down at it from the south (spectator: it holds in the air) */
    private static void above(BlockPos at, int up, int back) {
        cmd("gamemode spectator");
        cmd("tp @s " + (at.getX() + 0.5) + " " + (at.getY() + up) + " " + (at.getZ() + back + 0.5) + " facing " + (at.getX() + 0.5) + " " + at.getY() + " " + (at.getZ() + 0.5));
    }

    /** fences round a square (half side r) with a closed gate on its west side (none: no gate), shapes joined */
    private static void ring(BlockPos mid, int r, boolean gate) {
        ServerLevel l = level();
        java.util.List<BlockPos> placed = new java.util.ArrayList<>();
        for (int i = -r; i <= r; i++) for (BlockPos p : new BlockPos[]{mid.offset(i, 0, -r), mid.offset(i, 0, r), mid.offset(-r, 0, i), mid.offset(r, 0, i)}) {
            if (gate && p.equals(mid.offset(-r, 0, 0))) continue;
            l.setBlock(p, Blocks.OAK_FENCE.defaultBlockState(), 3);
            placed.add(p);
        }
        if (gate) l.setBlock(mid.offset(-r, 0, 0), Blocks.OAK_FENCE_GATE.defaultBlockState().setValue(FenceGateBlock.FACING, Direction.EAST).setValue(FenceGateBlock.OPEN, false), 3);
        for (BlockPos p : placed) l.setBlock(p, Block.updateFromNeighbourShapes(l.getBlockState(p), l, p), 2);
    }

    private static int logs;

    /** every fifth check: where the drekki is and what its walk says (the scene's own record of a failure) */
    private static void log(String what, DrekkiEntity d, String more) {
        if (logs++ % 5 != 0) return;
        String info = d == null ? "no drekki" : on(() -> { var s = dev.frosthaven.ranchercompanion.ranch.Ranch.liveOf(d.drekkiId()); return s == null ? "not live" : WalkTestKit.info(s); });
        dev.frosthaven.ranchercompanion.RancherCompanion.LOG.info("[selftest] walk {}: {}; {}", what, info, more);
    }

    /** the guard's steps, while it is hired at the tower: the gate, the ladder, No path, Recall */
    static void guard(BlockPos c, BlockPos tower, Supplier<Object> colony, Supplier<DrekkiEntity> guard) {
        BlockPos gateMid = c.offset(16, 0, 17), gate = gateMid.offset(-4, 0, 0), towerMid = c.offset(18, 0, 5), post = towerMid.offset(1, 4, 0), closed = c.offset(16, 0, 10);
        quiet("cap_walk_gate", 1, () -> Caption.show("Gates, doors and ladders", "A hired drekki opens wooden doors and fence gates on its way and closes them behind it; it climbs ladders it fits."));
        quiet("walk_gate_setup", 20, () -> { close(); on(() -> { ColonyTestKit.noRandomDoze(); ring(gateMid, 4, true);  /* a random doze stalled these steps */  /* 9 by 9: room for a Mature inside */
            DrekkiEntity g = guard.get(); if (g != null && g.drekkiId() != null) WalkTestKit.wake(dev.frosthaven.ranchercompanion.ranch.Ranch.liveOf(g.drekkiId()));  /* a doze begun earlier in the scene ends */
            WalkTestKit.guardAt(ColonyTestKit.building((com.minecolonies.api.colony.IColony) colony.get(), tower), gateMid); return null; });
            above(gateMid, 12, 10); });
        stepUntil("walk_guard_passes_gate", 20, 60, () -> {}, () -> { DrekkiEntity d = guard.get();  /* at most 60 s */
            boolean open = mc().level.getBlockState(gate).getValue(FenceGateBlock.OPEN);
            log("gate", d, "gate open " + open);
            return d != null && d.blockPosition().distSqr(gateMid) <= 4 && !open; });
        /* a 4-high plank tower, a ladder up its west face, its post on top */
        quiet("walk_ladder_setup", 20, () -> on(() -> { ServerLevel l = level();
            for (int x = -1; x <= 1; x++) for (int z = -1; z <= 1; z++) for (int y = 0; y < 4; y++) l.setBlock(towerMid.offset(x, y, z), Blocks.OAK_PLANKS.defaultBlockState(), 3);
            for (int y = 0; y < 4; y++) l.setBlock(towerMid.offset(-2, y, 0), Blocks.LADDER.defaultBlockState().setValue(LadderBlock.FACING, Direction.WEST), 3);
            WalkTestKit.guardAt(ColonyTestKit.building((com.minecolonies.api.colony.IColony) colony.get(), tower), post); return null; }));
        quiet("walk_ladder_camera", 1, () -> { cmd("gamemode spectator"); cmd("tp @s " + (towerMid.getX() - 7.5) + " " + (towerMid.getY() + 4) + " " + (towerMid.getZ() + 5.5)
            + " facing " + (towerMid.getX() - 1.5) + " " + (towerMid.getY() + 2) + " " + (towerMid.getZ() + 0.5)); });
        stepUntil("walk_guard_climbs_ladder", 2, 600, () -> {}, () -> { DrekkiEntity d = guard.get(); return d != null && d.onClimbable() && d.getY() > towerMid.getY() + 1; });
        stepUntil("walk_guard_on_tower", 20, 60, () -> {}, () -> { DrekkiEntity d = guard.get(); return d != null && d.getY() >= post.getY() - 0.1 && d.blockPosition().distSqr(post) <= 9; });
        /* a post on a 14-high pillar with no ladder: no way there, and the nearest spot it reaches (the ground, or the
           ladder tower's top) is farther than a guard's 8 blocks of slack, so the tab says No path and keeps saying it */
        quiet("walk_nopath_setup", 20, () -> on(() -> { ServerLevel l = level();
            for (int x = -1; x <= 1; x++) for (int z = -1; z <= 1; z++) for (int y = 0; y < 14; y++) l.setBlock(closed.offset(x, y, z), Blocks.STONE.defaultBlockState(), 3);
            WalkTestKit.guardAt(ColonyTestKit.building((com.minecolonies.api.colony.IColony) colony.get(), tower), closed.above(14)); return null; }));
        stepUntil("walk_nopath_state", 20, 60, () -> {}, () -> { DrekkiEntity d = guard.get();
            return d != null && "colony.status.no_path".equals(on(() -> WalkTestKit.tabStatus(d))); });
        quiet("walk_nopath_sync", 100, () -> {});  /* the building's view reaches the game (the tab reads it) */
        quiet("walk_to_tower", 20, () -> { cmd("gamemode creative"); cmd("tp @s " + (tower.getX() + 2.5) + " " + tower.getY() + " " + (tower.getZ() + 0.5) + " 90 20"); });
        step("walk_tab_window", 40, () -> useOn(tower, Direction.UP), ColonyClientKit::anyWindow);
        step("walk_tab_no_path", 30, () -> { Caption.hide(); ColonyClientKit.openTab(tower); }, () -> ColonyClientKit.tab() != null && ColonyClientKit.hiredShown() == 1
            && ColonyClientKit.paneText("detail").contains("No path"));
        step("walk_tab_no_path_hover", 20, () -> { int[] s = ColonyClientKit.spotOf("detail"); if (s != null) SelfTest.hover(s); },
            () -> ColonyClientKit.tab() != null && ColonyClientKit.paneText("detail").contains("No path"));
        /* far away (as a guard lost past a wall), its post back at the tower: Recall brings it to the hut at once */
        quiet("walk_far", 20, () -> { close(); on(() -> { DrekkiEntity d = guard.get(); WalkTestKit.guardAt(ColonyTestKit.building((com.minecolonies.api.colony.IColony) colony.get(), tower), tower.offset(3, 0, 0));
            BlockPos far = tower.offset(40, 0, 30);
            for (int x = -1; x <= 1; x++) for (int z = -1; z <= 1; z++) level().setBlock(far.offset(x, -1, z), Blocks.STONE.defaultBlockState(), 3);
            if (d != null) d.teleportTo(far.getX() + 0.5, far.getY(), far.getZ() + 0.5); return null; }); });
        step("walk_tab_window_again", 40, () -> useOn(tower, Direction.UP), ColonyClientKit::anyWindow);
        step("walk_tab_recall_button", 30, () -> ColonyClientKit.openTab(tower), () -> ColonyClientKit.tab() != null && ColonyClientKit.spotOf("recall") != null);
        step("walk_tab_recall_hover", 20, () -> { int[] s = ColonyClientKit.spotOf("recall"); if (s != null) SelfTest.hover(s);
                dev.frosthaven.ranchercompanion.RancherCompanion.LOG.info("[selftest] recall button spot {}", s == null ? "none" : s[0] + "," + s[1]); },
            () -> ColonyClientKit.tab() != null);
        stepUntil("walk_recalled", 20, 20, () -> { DrekkiEntity d = guard.get(); if (d != null && d.drekkiId() != null)  /* as the button sends it */
                net.neoforged.neoforge.network.PacketDistributor.sendToServer(new dev.frosthaven.ranchercompanion.net.ColonyAct(tower, dev.frosthaven.ranchercompanion.net.ColonyAct.RECALL, 0, d.drekkiId())); },
            () -> { DrekkiEntity d = guard.get(); return d != null && d.blockPosition().distSqr(tower) <= 64; });
        /* the tab again: No path gone with the recall (its post by the tower now) */
        quiet("walk_tab_close", 40, () -> { SelfTest.hover(new int[]{2, 2}); close(); });
        step("walk_tab_window_cleared", 40, () -> useOn(tower, Direction.UP), ColonyClientKit::anyWindow);
        step("walk_tab_no_path_cleared", 30, () -> ColonyClientKit.openTab(tower), () -> ColonyClientKit.tab() != null && ColonyClientKit.hiredShown() == 1
            && !ColonyClientKit.paneText("detail").isEmpty() && !ColonyClientKit.paneText("detail").contains("No path"));
        quiet("walk_guard_end", 10, () -> { SelfTest.hover(new int[]{2, 2}); close(); });
    }

    /** the room's walls stand this far from the home (its door's wall one further): a courier hands over within
     *  CourierWork.WORK (5) blocks, so from outside it cannot reach the home and must come in through the door */
    private static final int ROOM = 5;

    /** a 3-high stone room (open above, for the camera) round a home, its one way in a closed oak door in the north wall */
    private static void room(BlockPos mid) {
        ServerLevel l = level();
        int n = -ROOM - 1;
        for (int y = 0; y < 3; y++) {
            for (int x = -ROOM; x <= ROOM; x++) for (int z : new int[]{n, ROOM}) l.setBlock(mid.offset(x, y, z), Blocks.STONE.defaultBlockState(), 3);
            for (int z = n; z <= ROOM; z++) for (int x : new int[]{-ROOM, ROOM}) l.setBlock(mid.offset(x, y, z), Blocks.STONE.defaultBlockState(), 3);
        }
        BlockState lower = Blocks.OAK_DOOR.defaultBlockState().setValue(DoorBlock.FACING, Direction.SOUTH).setValue(DoorBlock.OPEN, false);
        l.setBlock(mid.offset(0, 0, n), lower.setValue(DoorBlock.HALF, DoubleBlockHalf.LOWER), 3);
        l.setBlock(mid.offset(0, 1, n), lower.setValue(DoorBlock.HALF, DoubleBlockHalf.UPPER), 3);
    }

    /** the courier's step, while it is hired at the warehouse: bread from the warehouse to a home behind a closed door */
    static void courier(BlockPos warehouse, BlockPos home, Supplier<Object> colony, Supplier<DrekkiEntity> courier) {
        BlockPos door = home.offset(0, 0, -ROOM - 1);
        quiet("walk_door_setup", 20, () -> { close(); on(() -> { room(home); var col = (com.minecolonies.api.colony.IColony) colony.get();
            Object wh = ColonyTestKit.building(col, warehouse), h = ColonyTestKit.building(col, home);
            net.neoforged.neoforge.items.ItemHandlerHelper.insertItemStacked(ColonyTestKit.items(wh), new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.BREAD, 8), false);
            ColonyTestKit.deliver(col, (com.minecolonies.api.colony.buildings.IBuilding) wh, h, new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.BREAD, 8)); return null; });
            cmd("gamemode spectator"); cmd("tp @s " + (door.getX() + 7.5) + " " + (door.getY() + 7) + " " + (door.getZ() - 4.5) + " facing " + (home.getX() + 0.5) + " " + home.getY() + " " + (home.getZ() - 1.5)); });
        /* in the doorway or inside the walls, seen once: the walls are solid and 3 high, so the door is its only way there.
           Tried every tick (at most 150 s): it may stand in the doorway for less than a second */
        stepSeen("walk_courier_through_door", 2, 150, () -> {}, () -> { DrekkiEntity d = courier.get();
            BlockPos at = d == null ? null : on(d::blockPosition);
            boolean seen = at != null && Math.abs(at.getY() - home.getY()) <= 1 && Math.abs(at.getX() - home.getX()) < ROOM
                && at.getZ() - home.getZ() < ROOM && at.getZ() - home.getZ() >= -ROOM - 1;
            if (seen) dev.frosthaven.ranchercompanion.RancherCompanion.LOG.info("[selftest] walk door: courier at {}, {} (door {}, open {})", at,
                at.equals(door) ? "in the doorway" : "inside the room", door, on(() -> level().getBlockState(door).getValue(DoorBlock.OPEN)));
            else if (mc().level.getGameTime() % 20 == 0) log("door", d, "door open " + mc().level.getBlockState(door).getValue(DoorBlock.OPEN) + ", target " + on(() -> d == null ? null : WalkTestKit.courierTarget(d)));
            return seen; });
        stepUntil("walk_courier_delivered", 20, 60, () -> {}, () -> Boolean.TRUE.equals(on(() -> ColonyTestKit.count(ColonyTestKit.building((com.minecolonies.api.colony.IColony) colony.get(), home), net.minecraft.world.item.Items.BREAD) == 8))
            && !mc().level.getBlockState(door).getValue(DoorBlock.OPEN));
        quiet("walk_courier_end", 10, () -> cmd("gamemode creative"));
    }
}
