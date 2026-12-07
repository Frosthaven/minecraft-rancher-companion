package dev.frosthaven.ranchercompanion.client;

import static dev.frosthaven.ranchercompanion.client.SelfTest.at;
import static dev.frosthaven.ranchercompanion.client.SelfTest.cmd;
import static dev.frosthaven.ranchercompanion.client.SelfTest.mc;
import static dev.frosthaven.ranchercompanion.client.SelfTest.quiet;
import static dev.frosthaven.ranchercompanion.client.SelfTest.step;

import net.minecraft.core.BlockPos;

/**
 * The Drekki Stable's hut block (tools/hut_model.py) in the real game, part of SelfTestStable after level 1: close up
 * from the front and a three-quarter view on a pad, in the level 1 stall, beside a MineColonies hut block, and as an
 * item in the hotbar and inventory.
 */
final class SelfTestHut {
    private SelfTestHut() {}

    private static final int HOLD = Integer.getInteger("rancher_companion.selftest.hold", 40);

    /** the camera's EYE at x y z looking at a point: tp moves the feet (the eye is 1.62 above them; a spectator's feet may
     *  be in the ground) and aims from the eye */
    private static void cam(double x, double y, double z, double tx, double ty, double tz) {
        double eye = 1.62;
        cmd("tp @s " + x + " " + (y - eye) + " " + z + " facing " + tx + " " + (ty - eye) + " " + tz);  /* tp aims from the feet: the target goes down with them */
    }

    static void steps(BlockPos c, BlockPos hut) {
        BlockPos p = c.offset(34, 0, -6), mine = p, theirs = p.offset(-2, 0, 0);
        quiet("hut_pad", 20, () -> {
            cmd("gamemode spectator");
            cmd("fill " + at(p.offset(-4, -1, -4)) + " " + at(p.offset(3, -1, 3)) + " minecraft:spruce_planks");
            cmd("setblock " + at(mine) + " rancher_companion:blockhutdrekkistable[facing=north]");
            cmd("setblock " + at(theirs) + " minecolonies:blockhutfletcher[facing=north]");
            cmd("time set 6000");
        });
        double mx = mine.getX() + 0.5, my = mine.getY(), mz = mine.getZ() + 0.5;
        step("hut_block_closeup_front", 30, () -> cam(mx, my + 1.2, mz - 1.5, mx, my + 0.65, mz), () -> mc().level.getBlockState(mine).getBlock() != net.minecraft.world.level.block.Blocks.AIR);
        quiet("hut_block_closeup_front_hold", HOLD, () -> {});
        step("hut_block_closeup_three_quarter", 20, () -> cam(mx + 1.25, my + 1.5, mz - 1.25, mx, my + 0.6, mz), () -> true);
        quiet("hut_block_closeup_three_quarter_hold", HOLD, () -> {});
        step("hut_block_beside_minecolonies_hut", 20, () -> cam(mx - 1, my + 1.6, mz - 2.8, mx - 1, my + 0.6, mz), () -> true);
        quiet("hut_block_beside_hold", HOLD, () -> {});
        /* in the level 1 stall, from the yard side and from the stall */
        step("hut_block_in_stable_level1", 20, () -> cam(hut.getX() + 2.8, hut.getY() + 1.8, hut.getZ() + 2.8, hut.getX() + 0.5, hut.getY() + 0.6, hut.getZ() + 0.5), () -> true);
        step("hut_block_in_stable_level1_b", 20, () -> cam(hut.getX() - 1.8, hut.getY() + 1.8, hut.getZ() - 1.8, hut.getX() + 0.5, hut.getY() + 0.6, hut.getZ() + 0.5), () -> true);
        quiet("hut_item_give", 20, () -> {
            cmd("gamemode survival");
            cmd("item replace entity @s hotbar.0 with rancher_companion:blockhutdrekkistable");
            cmd("item replace entity @s hotbar.1 with minecolonies:blockhutfletcher");
            mc().player.getInventory().selected = 0;
            cam(p.getX() + 0.5, p.getY(), p.getZ() + 6.5, p.getX() + 0.5, p.getY() + 0.5, p.getZ() + 10.5);
        });
        step("hut_block_item_in_hand", 20, () -> {}, () -> mc().player.getMainHandItem().getItem() != net.minecraft.world.item.Items.AIR);
        step("hut_block_item_in_inventory", 20, () -> mc().setScreen(new net.minecraft.client.gui.screens.inventory.InventoryScreen(mc().player)),
            () -> mc().screen instanceof net.minecraft.client.gui.screens.inventory.InventoryScreen);
        quiet("hut_block_item_hold", HOLD, () -> {});
        quiet("hut_end", 10, () -> { SelfTest.close(); cmd("clear @s rancher_companion:blockhutdrekkistable"); cmd("clear @s minecolonies:blockhutfletcher"); cmd("gamemode creative"); });
    }
}
