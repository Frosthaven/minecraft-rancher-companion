package dev.frosthaven.ranchercompanion.client;

import static dev.frosthaven.ranchercompanion.client.SelfTest.at;
import static dev.frosthaven.ranchercompanion.client.SelfTest.cmd;
import static dev.frosthaven.ranchercompanion.client.SelfTest.mc;
import static dev.frosthaven.ranchercompanion.client.SelfTest.quiet;
import static dev.frosthaven.ranchercompanion.client.SelfTest.step;

import dev.frosthaven.ranchercompanion.RancherCompanion;
import dev.frosthaven.ranchercompanion.item.DrekkiItems;
import dev.frosthaven.ranchercompanion.item.DrekkiPotions;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.item.ItemStack;

/**
 * Drekki tonics and potions in Lootr chests, in the real game (-Drancher_companion.selftest.lootr=true, Lootr in run/mods;
 * item/ChestLoot): 135 Lootr chests on the dungeon table, each with its own seed, opened one by one as the player does;
 * the drekki items in them are counted (at 3.6% about 5; none at all would happen 0.7% of the time).
 */
final class SelfTestLootr {
    private SelfTestLootr() {}

    private static int opened, hits;
    private static final List<String> FOUND = new ArrayList<>();

    static void steps(BlockPos o) {
        List<BlockPos> chests = new ArrayList<>();
        for (int z = -8; z <= 8; z += 2) for (int x = -7; x <= 7; x++) chests.add(o.offset(x, 6, z));
        quiet("lootr_build", 60, () -> {
            SelfTest.close();
            cmd("fill " + at(o.offset(-8, 5, -9)) + " " + at(o.offset(8, 5, 9)) + " glass");
            cmd("fill " + at(o.offset(-8, 6, -9)) + " " + at(o.offset(8, 8, 9)) + " air");
            long seed = 1000;
            for (BlockPos c : chests) cmd("setblock " + at(c) + " lootr:lootr_chest[facing=south]{LootTable:\"minecraft:chests/simple_dungeon\",LootTableSeed:" + (seed++) + "L}");
        });
        for (BlockPos c : chests) {
            quiet("lootr_walk", 3, () -> cmd("tp @s " + (c.getX() + 0.5) + " " + c.getY() + " " + (c.getZ() + 1.5) + " 180 30"));
            quiet("lootr_open", 4, () -> { SelfTest.select(8); SelfTest.useOn(c, Direction.SOUTH); });
            quiet("lootr_read", 3, () -> {
                if (mc().screen instanceof net.minecraft.client.gui.screens.inventory.AbstractContainerScreen<?> sc && mc().player.containerMenu.slots.size() > 27) {
                    opened++;
                    for (int s = 0; s < 27; s++) {
                        ItemStack st = mc().player.containerMenu.getSlot(s).getItem();
                        if (DrekkiItems.TONICS.stream().anyMatch(t -> st.is(t.get())) || DrekkiItems.STAT_TONICS.stream().anyMatch(t -> st.is(t.get())) || DrekkiPotions.step(st) > 0) { hits++; FOUND.add(st.getHoverName().getString()); }
                    }
                }
                SelfTest.close();
            });
        }
        step("lootr_chests_hold_drekki_brews", 5, () -> {}, () -> {
            RancherCompanion.LOG.info("[selftest] lootr: {} chests opened, {} drekki items: {}", opened, hits, FOUND);
            return opened == chests.size() && hits > 0;
        });
    }
}
