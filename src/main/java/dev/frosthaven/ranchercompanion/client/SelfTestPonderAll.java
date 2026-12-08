package dev.frosthaven.ranchercompanion.client;

import static dev.frosthaven.ranchercompanion.client.SelfTest.mc;
import static dev.frosthaven.ranchercompanion.client.SelfTest.quiet;
import static dev.frosthaven.ranchercompanion.client.SelfTest.step;

/**
 * Every Ponder scene of the mod in the real Ponder screen (`./gradlew runSelfTestMail -PwithPonder -Prancher_ponderall`):
 * each item's scenes in their order, three pictures each (its first step and two later ones, where the action is
 * widest), for the plate and shadow check ({@code tools/ponder_scenes.py check}).
 */
final class SelfTestPonderAll {
    private SelfTestPonderAll() {}

    /** item, then its scenes' names in their order (DrekkiPonder.registerScenes) */
    private static final String[][] ITEMS = {
        {"rancher_companion:hatchery", "stable", "trail"},
        {"rancher_companion:trough", "trough_line", "trough_diets", "trough_feeding", "trough_links"},
        {"rancher_companion:mailbox", "mailbox_link", "mailbox_courier", "mailbox_receive"},
        {"rancher_companion:tombstone", "tomb_ghost", "lotus", "reclaim"},
        {"rancher_companion:drekki_whistle", "whistle_commands", "whistle_jobs"},
    };
    /** the ticks into each scene its pictures are taken at */
    private static final int[] AT = {40, 200, 420};

    static void steps() {
        if (!net.neoforged.fml.ModList.get().isLoaded("ponder")) return;
        for (String[] item : ITEMS) {
            quiet("ponder_all_open_" + item[1], 30, () -> { mc().setScreen(null); dev.frosthaven.ranchercompanion.compat.ponder.DrekkiPonder.open(net.minecraft.resources.ResourceLocation.parse(item[0])); });
            for (int i = 1; i < item.length; i++) {
                if (i > 1) quiet("ponder_all_next_" + item[i], 3, dev.frosthaven.ranchercompanion.compat.ponder.DrekkiPonder::next);
                int last = 0;
                for (int k = 0; k < AT.length; k++) {
                    step("ponder_" + item[i] + "_" + (k + 1), AT[k] - last, () -> {}, () -> mc().screen != null && mc().screen.getClass().getSimpleName().equals("PonderUI"));
                    last = AT[k];
                }
            }
        }
        quiet("ponder_all_close", 10, () -> mc().setScreen(null));
    }
}
