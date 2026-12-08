package dev.frosthaven.ranchercompanion.client;

import static dev.frosthaven.ranchercompanion.client.SelfTest.cmd;
import static dev.frosthaven.ranchercompanion.client.SelfTest.ds;
import static dev.frosthaven.ranchercompanion.client.SelfTest.mc;
import static dev.frosthaven.ranchercompanion.client.SelfTest.quiet;
import static dev.frosthaven.ranchercompanion.client.SelfTest.step;
import static dev.frosthaven.ranchercompanion.client.SelfTest.useOn;

import dev.frosthaven.ranchercompanion.RancherCompanion;
import dev.frosthaven.ranchercompanion.client.screen.DrekkiScreen;
import dev.frosthaven.ranchercompanion.client.screen.HatcheryScreen;
import dev.frosthaven.ranchercompanion.entity.DrekkiEntity;
import dev.frosthaven.ranchercompanion.item.CreativeEggItem;
import dev.frosthaven.ranchercompanion.life.Ranks;
import dev.frosthaven.ranchercompanion.look.Astral;
import dev.frosthaven.ranchercompanion.ranch.Ranch;
import dev.frosthaven.ranchercompanion.ranch.Roster;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;

/**
 * 0.11.0's stat ranks in the real game (`./gradlew runSelfTestStats`; spec, Drekki stats): the drekki screen's view
 * drop-down open, the Stats view of a pure drekki (S A B B) and its Power hover, a muted drekki's, the roster's letters
 * and the pairing tab's parents with their shared ranks framed. Each step logs PASS or FAIL and takes a screenshot.
 */
final class SelfTestStats {
    private SelfTestStats() {}

    private static final String[] NAMES = {"Ashford", "Bramble", "Cinder", "Dune"};
    /** budgets muted -2, clear -1, vivid +1, pure +3: pure Slate (S A B B), pure Slate (A A A B), vivid Rose (S B C B),
     *  muted Moss (C A D B) */
    private static final int[][] RANKS = {{4, 3, 2, 2}, {3, 3, 3, 2}, {4, 2, 1, 2}, {1, 3, 0, 2}};
    private static final int[] LINES = {4 + 3, 4 + 3, 8 + 2, 0};

    private static HatcheryScreen hs() { return mc().screen instanceof HatcheryScreen s ? s : null; }

    private static int[] ranksOf(DrekkiEntity d) { return d == null ? null : d.ranksSeen(); }

    private static void hold(String n) { quiet(n + "_hold", 40, () -> {}); }

    /** a herd drekki by name: its line, ranks and rare blood */
    private static void herd(String name, int line, int[] ranks, boolean carries) {
        var server = mc().getSingleplayerServer();
        java.util.UUID me = mc().player.getUUID();
        if (server != null) server.execute(() -> {
            for (var e : Ranch.roster(server).of(me)) {
                DrekkiEntity d = Ranch.liveOf(e.id);
                if (d == null || d.getCustomName() == null || !d.getCustomName().getString().equals(name)) continue;
                d.setLook(3, line, 1, Astral.SOLAR, 1);
                d.life.rareBlood = carries;
                d.life.ranks = ranks.clone();
                d.ranksChanged();
                Ranch.touch(d);
            }
        });
    }

    /** opens the hatchery (reopen: optional) and pairs a with b on the breeding tab */
    private static void pair(BlockPos hatch, String shot, String a, String b, boolean reopen) {
        if (reopen) quiet(shot + "_open", 30, () -> { useOn(hatch, Direction.NORTH); HatcheryScreen.testMouse = new int[]{2, 2}; });
        step(shot, 20, () -> { hs().press("tab_breeding"); hs().press("parent0"); hs().press("pick" + pickIndex(a));
                hs().press("parent1"); hs().press("pick" + pickIndex(b)); HatcheryScreen.testMouse = new int[]{2, 2}; },
            () -> hs() != null && hs().parentName(0).equals(a) && hs().parentName(1).equals(b));
    }

    /** the child preview's star: first in its coat line */
    private static int[] childStar() { return new int[]{hs().getGuiLeft() + 125 + 4 + 3, hs().getGuiTop() + 67 + 4}; }

    private static boolean tip(java.util.List<Component> t, String title, String line) {
        return t != null && t.size() == 2 && t.get(0).getString().equals(title) && t.get(1).getString().equals(line);
    }

    static void steps(BlockPos hatch) {
        /* the checked-out pup becomes a pure Mature with mixed ranks */
        quiet("stats_pure", 30, () -> SelfTest.life(d -> {
            d.setCustomName(Component.literal("Sapphire"));
            d.setLook(3, LINES[0], 1, Astral.SOLAR, 2);
            d.life.ranks = RANKS[0].clone();
            d.applyStageHealth(true);
            Ranch.touch(d);
        }));
        step("stats_screen_open", 30, () -> { SelfTest.close(); SelfTest.near(SelfTest.pup()); SelfTest.interact("open its screen"); }, () -> ds() != null);
        step("drekki_screen_selector_open", 20, () -> { int[] b = ds().viewButton(); SelfTest.hover(b); DrekkiScreen.testMouse = b; ds().mouseClicked(b[0], b[1], 0); },
            () -> ds() != null && ds().spot("view") != null);
        step("drekki_screen_stats", 20, () -> { int[] r = ds().viewRow("stats"); ds().mouseClicked(r[0], r[1], 0); DrekkiScreen.testMouse = new int[]{2, 2}; },
            () -> ds() != null && ds().spot("stat_power") != null && java.util.Arrays.equals(ranksOf(SelfTest.pup()), RANKS[0]));
        /* every model follows the pointer: the pointer parked left of the screen, then right */
        step("drekki_screen_model_follow_left", 10, () -> DrekkiScreen.testMouse = new int[]{ds().getGuiLeft() - 60, ds().getGuiTop() + 40}, () -> ds() != null);
        step("drekki_screen_model_follow_right", 10, () -> DrekkiScreen.testMouse = new int[]{ds().getGuiLeft() + 260, ds().getGuiTop() + 40}, () -> ds() != null);
        quiet("drekki_screen_model_park", 2, () -> DrekkiScreen.testMouse = new int[]{2, 2});
        step("drekki_screen_stats_hover_power", 20, () -> { int[] c = ds().spot("stat_power"); DrekkiScreen.testMouse = new int[]{c[0] - 45, c[1]}; },
            () -> ds() != null && ds().shownTip() != null && ds().shownTip().get(0).getString().startsWith("Power: S"));
        quiet("stats_muted", 30, () -> { DrekkiScreen.testMouse = new int[]{2, 2}; SelfTest.life(d -> { d.setLook(3, LINES[3], 1, Astral.SOLAR, 2); d.life.ranks = RANKS[3].clone(); d.applyStageHealth(true); }); });
        step("drekki_screen_stats_muted", 10, () -> DrekkiScreen.testMouse = new int[]{2, 2},
            () -> ds() != null && java.util.Arrays.equals(ranksOf(SelfTest.pup()), RANKS[3]));
        step("drekki_screen_stats_coat_hover", 10, () -> DrekkiScreen.testMouse = ds().spot("coat"), () -> ds() != null && ds().shownTip() != null);
        step("drekki_screen_details_coat_line", 10, () -> { DrekkiScreen.testMouse = new int[]{2, 2}; ds().showView("details"); }, () -> ds() != null && ds().spot("coat") != null);
        step("drekki_screen_details_coat_hover", 10, () -> DrekkiScreen.testMouse = ds().spot("coat"),
            () -> ds() != null && ds().shownTip() != null && ds().shownTip().size() == 2);
        /* rare blood on the coat line: a pure carrier (awake, S S A B), then a vivid one (dormant) */
        quiet("rare_blood_pure", 30, () -> { DrekkiScreen.testMouse = new int[]{2, 2}; SelfTest.life(d -> {
            d.setLook(3, LINES[0], 1, Astral.SOLAR, 2); d.life.rareBlood = true; d.life.ranks = new int[]{4, 4, 3, 2}; d.ranksChanged(); }); });
        step("coat_line_rare_blood", 15, () -> { ds().showView("stats"); DrekkiScreen.testMouse = new int[]{2, 2}; },
            () -> ds() != null && SelfTest.pup() != null && SelfTest.pup().rareBloodSeen() && java.util.Arrays.equals(ranksOf(SelfTest.pup()), new int[]{4, 4, 3, 2}));
        step("coat_line_rare_blood_hover_active", 10, () -> DrekkiScreen.testMouse = ds().spot("blood"),
            () -> ds() != null && tip(ds().shownTip(), "Rare Blood", "Stats are higher than normal."));
        step("coat_line_rare_blood_hover_coat", 10, () -> { int[] c = ds().spot("coat"); DrekkiScreen.testMouse = new int[]{c[0] + 20, c[1]}; },
            () -> ds() != null && ds().shownTip() != null && ds().shownTip().size() == 2 && ds().shownTip().get(1).getString().startsWith("Higher purity"));
        quiet("rare_blood_vivid", 30, () -> { DrekkiScreen.testMouse = new int[]{2, 2}; SelfTest.life(d -> {
            d.setLook(3, LINES[2], 1, Astral.SOLAR, 2); d.life.ranks = RANKS[2].clone(); d.ranksChanged(); }); });
        step("coat_line_rare_blood_hover_dormant", 15, () -> DrekkiScreen.testMouse = ds().spot("blood"),
            () -> ds() != null && tip(ds().shownTip(), "Rare Blood", "Carrier of rare blood, which may activate on pure coat descendants."));
        /* the longest coat names with the star: a rare line (Glowberry) and Lavender Pure, Stats and Details */
        quiet("rare_blood_long", 30, () -> { DrekkiScreen.testMouse = new int[]{2, 2}; SelfTest.life(d -> {
            d.setLook(3, dev.frosthaven.ranchercompanion.look.Lineage.BLOODLINES + 1, 1, Astral.SOLAR, 2); d.life.ranks = new int[]{4, 4, 3, 2}; d.ranksChanged(); }); });
        step("coat_line_long_rare", 15, () -> DrekkiScreen.testMouse = new int[]{2, 2}, () -> ds() != null && SelfTest.pup().lineage().rare());
        step("coat_line_long_rare_details", 10, () -> ds().showView("details"), () -> ds() != null && ds().spot("blood") != null);
        quiet("rare_blood_lavender", 30, () -> SelfTest.life(d -> { d.setLook(3, 6 * 4 + 3, 1, Astral.SOLAR, 2); d.ranksChanged(); }));
        step("coat_line_long_lavender_details", 15, () -> DrekkiScreen.testMouse = new int[]{2, 2}, () -> ds() != null && !SelfTest.pup().lineage().rare());
        step("coat_line_long_lavender", 10, () -> ds().showView("stats"), () -> ds() != null && ds().spot("blood") != null);
        quiet("rare_blood_off", 20, () -> { DrekkiScreen.testMouse = new int[]{2, 2}; SelfTest.life(d -> { d.life.rareBlood = false; d.ranksChanged(); }); });
        /* four Matures at the hatchery with set ranks, for the roster and the pairing tab */
        quiet("stats_herd", 60, () -> {
            DrekkiScreen.testMouse = null;
            SelfTest.close();
            cmd("tp @s " + (hatch.getX() - 3.5) + " " + hatch.getY() + " " + (hatch.getZ() + 0.5) + " 90 60");  /* facing away from the herd: a calm background */
            var server = mc().getSingleplayerServer();
            java.util.UUID me = mc().player.getUUID();
            if (server != null) server.execute(() -> {
                var p = server.getPlayerList().getPlayer(me);
                Roster r = Ranch.roster(server);
                for (int i = 0; i < NAMES.length; i++) {
                    dev.frosthaven.ranchercompanion.ranch.Nest.putEgg(p, hatch, CreativeEggItem.egg(4));
                    dev.frosthaven.ranchercompanion.ranch.Nest.hatch(p, hatch);
                    var mine = r.of(me);
                    DrekkiEntity d = Ranch.liveOf(mine.get(mine.size() - 1).id);
                    if (d == null) { RancherCompanion.LOG.warn("[selftest] no live drekki for {}", NAMES[i]); continue; }
                    d.setCustomName(Component.literal(NAMES[i]));
                    d.setLook(3, LINES[i], 1, Astral.SOLAR, i % 3);
                    d.life.ranks = RANKS[i].clone();
                    d.applyStageHealth(true);
                    d.syncLife();
                    Ranch.touch(d);
                }
                p.closeContainer();
            });
        });
        step("roster_stat_letters", 30, () -> { SelfTest.close(); useOn(hatch, Direction.NORTH); HatcheryScreen.testMouse = new int[]{2, 2}; },
            () -> hs() != null && hs().view().rows().size() >= 4);
        step("hatchery_view_dropdown_open", 15, () -> { int[] b = hs().spot("view"); HatcheryScreen.testMouse = b; hs().mouseClicked(b[0], b[1], 0); },
            () -> hs() != null);
        quiet("hatchery_view_dropdown_close", 5, () -> { int[] b = hs().spot("view"); hs().mouseClicked(b[0], b[1], 0); HatcheryScreen.testMouse = new int[]{2, 2}; });
        step("roster_stat_letter_hover", 15, () -> { int[] r = hs().spot("row0"); HatcheryScreen.testMouse = new int[]{hs().getGuiLeft() + 79 + 138 - 35 - 3 + 1 + 7, r[1] + 7}; },
            () -> hs() != null);
        step("pairing_tab", 15, () -> { HatcheryScreen.testMouse = new int[]{2, 2}; hs().press("tab_breeding"); }, () -> hs() != null && hs().getMenu().breeding);
        step("pairing_pick_a", 15, () -> { hs().press("parent0"); hs().press("pick" + pickIndex("Ashford")); }, () -> hs().parentName(0).equals("Ashford"));
        step("pairing_parent_stats", 15, () -> { hs().press("parent1"); hs().press("pick" + pickIndex("Bramble")); HatcheryScreen.testMouse = new int[]{2, 2}; },
            () -> hs().parentName(1).equals("Bramble"));
        step("pairing_parent_stats_hover", 15, () -> { int[] a = hs().spot("parent0"); HatcheryScreen.testMouse = new int[]{hs().getGuiLeft() + 9 + 27 - 16 + 9 + 2, hs().getGuiTop() + 22 + 60 + 3}; },
            () -> hs() != null);
        hold("pairing_parent_stats");
        /* the stat tonics in the slot: an arrow on that stat's letter on both parents, its hover */
        quiet("tonic_give", 10, () -> { SelfTest.hotbar(0, "rancher_companion:tonic_greater_power"); SelfTest.hotbar(1, "rancher_companion:tonic_lesser_speed"); });
        step("pairing_stat_tonic_greater", 20, () -> { HatcheryScreen.testMouse = new int[]{2, 2}; SelfTest.shiftClick(28); },
            () -> hs() != null && !hs().getMenu().tonic().isEmpty());
        step("pairing_stat_tonic_greater_hover", 15, () -> HatcheryScreen.testMouse = new int[]{hs().getGuiLeft() + 9 + 27 - 16 + 2, hs().getGuiTop() + 22 + 60 + 3},
            () -> hs() != null && hs().shownTip() != null);
        step("pairing_stat_tonic_lesser", 20, () -> { HatcheryScreen.testMouse = new int[]{2, 2}; SelfTest.shiftClick(0); SelfTest.shiftClick(29); },
            () -> hs() != null && hs().getMenu().tonic().is(dev.frosthaven.ranchercompanion.item.DrekkiItems.statTonic(dev.frosthaven.ranchercompanion.life.Ranks.Stat.SPEED, false)));
        step("pairing_stat_tonic_lesser_hover", 15, () -> HatcheryScreen.testMouse = new int[]{hs().getGuiLeft() + 9 + 27 - 16 + 9 + 2, hs().getGuiTop() + 22 + 60 + 3},
            () -> hs() != null && hs().shownTip() != null);
        quiet("tonic_out", 10, () -> { HatcheryScreen.testMouse = new int[]{2, 2}; SelfTest.shiftClick(0); });
        /* the tonics' tooltips in the player's inventory */
        step("stat_tonic_tooltip_greater", 20, () -> { SelfTest.close(); cmd("gamemode survival");
            mc().setScreen(new net.minecraft.client.gui.screens.inventory.InventoryScreen(mc().player)); SelfTest.hover(invSlot(8)); }, () -> mc().screen != null);
        step("stat_tonic_tooltip_lesser", 15, () -> SelfTest.hover(invSlot(7)), () -> mc().screen != null);
        quiet("tonic_tooltips_end", 10, () -> { SelfTest.close(); cmd("gamemode creative"); });
        /* rare blood at the hatchery: Ashford and Bramble carry (pure, +5); the roster's star, then the pairing with both and
         *  with one carrier */
        quiet("rare_blood_herd", 30, () -> { SelfTest.close();
            herd(NAMES[0], LINES[0], new int[]{4, 4, 3, 2}, true); herd(NAMES[1], LINES[1], new int[]{4, 3, 3, 3}, true);
            herd(NAMES[3], LINES[3], RANKS[3], true); });  /* Dune: a muted carrier, the gray star */
        step("roster_rare_blood_star", 30, () -> { useOn(hatch, Direction.NORTH); HatcheryScreen.testMouse = new int[]{2, 2}; },
            () -> hs() != null && hs().view().rows().size() >= 4);
        step("roster_model_follow_left", 10, () -> HatcheryScreen.testMouse = new int[]{hs().getGuiLeft() - 60, hs().getGuiTop() + 60}, () -> hs() != null);
        step("roster_model_follow_right", 10, () -> HatcheryScreen.testMouse = new int[]{hs().getGuiLeft() + 300, hs().getGuiTop() + 60}, () -> hs() != null);
        step("roster_rare_blood_star_gray_hover", 15, () -> { int[] r = hs().spot("row3"); HatcheryScreen.testMouse = r == null ? null : new int[]{hs().getGuiLeft() + 79 + 138 - 35 - 6, r[1] + 7}; },
            () -> hs() != null && tip(hs().shownTip(), "Rare Blood", "Carrier of rare blood, which may activate on pure coat descendants."));
        quiet("roster_hover_off", 5, () -> HatcheryScreen.testMouse = new int[]{2, 2});
        /* the roster's "i" popup: its view drop-down, the Stats view (shared coat line, rare blood's star, four rows) */
        step("roster_info_details", 20, () -> hs().press("info0"), () -> hs() != null && hs().infoOpen() && hs().infoPart("coat") != null);
        step("roster_info_dropdown", 10, () -> { int[] b = hs().infoViewButton(); HatcheryScreen.testMouse = b; hs().mouseClicked(b[0], b[1], 0); }, () -> hs() != null && hs().infoOpen());
        step("roster_info_stats", 10, () -> { hs().keyPressed(org.lwjgl.glfw.GLFW.GLFW_KEY_ESCAPE, 0, 0); hs().infoView("stats"); HatcheryScreen.testMouse = new int[]{2, 2}; },
            () -> hs() != null && hs().infoOpen() && hs().infoPart("stat_power") != null);
        step("roster_info_model_follow_left", 10, () -> HatcheryScreen.testMouse = new int[]{hs().getGuiLeft() - 60, hs().getGuiTop() + 60}, () -> hs() != null);
        step("roster_info_model_follow_right", 10, () -> HatcheryScreen.testMouse = new int[]{hs().getGuiLeft() + 300, hs().getGuiTop() + 60}, () -> hs() != null);
        step("roster_info_stats_star_hover", 10, () -> HatcheryScreen.testMouse = hs().infoPart("blood"),
            () -> hs() != null && tip(hs().shownTip(), "Rare Blood", "Stats are higher than normal."));
        step("roster_info_stats_row_hover", 10, () -> HatcheryScreen.testMouse = hs().infoPart("stat_speed"),
            () -> hs() != null && hs().shownTip() != null && hs().shownTip().get(0).getString().startsWith("Speed: "));
        quiet("roster_info_close", 10, () -> { HatcheryScreen.testMouse = new int[]{2, 2}; hs().keyPressed(org.lwjgl.glfw.GLFW.GLFW_KEY_ESCAPE, 0, 0); });
        pair(hatch, "pairing_rare_blood_both", NAMES[0], NAMES[1], false);
        step("pairing_model_follow_left", 10, () -> HatcheryScreen.testMouse = new int[]{hs().getGuiLeft() - 60, hs().getGuiTop() + 60}, () -> hs() != null);
        step("pairing_model_follow_right", 10, () -> HatcheryScreen.testMouse = new int[]{hs().getGuiLeft() + 300, hs().getGuiTop() + 60}, () -> hs() != null);
        step("pairing_rare_blood_both_hover", 15, () -> HatcheryScreen.testMouse = new int[]{hs().getGuiLeft() + 9 + 54 - 3 - 3, hs().getGuiTop() + 22 + 6},
            () -> hs() != null && tip(hs().shownTip(), "Rare Blood", "Stats are higher than normal."));
        step("pairing_rare_blood_both_child_hover", 15, () -> HatcheryScreen.testMouse = childStar(),
            () -> hs() != null && tip(hs().shownTip(), "Rare Blood", "Stats are higher than normal."));
        quiet("rare_blood_one", 30, () -> { SelfTest.close(); herd(NAMES[1], LINES[1], RANKS[1], false); });
        pair(hatch, "pairing_rare_blood_one", NAMES[0], NAMES[1], true);
        step("pairing_rare_blood_one_hover", 15, () -> HatcheryScreen.testMouse = childStar(),
            () -> hs() != null && tip(hs().shownTip(), "Rare Blood", "Possible."));
        /* a rare line with a pure Slate non-carrier: both outcomes */
        quiet("rare_cross", 30, () -> { SelfTest.close(); herd(NAMES[0], LINES[0], RANKS[0], false);
            herd(NAMES[2], dev.frosthaven.ranchercompanion.look.Lineage.BAKENEKO, new int[]{4, 4, 3, 2}, true); });
        pair(hatch, "pairing_rare_cross_preview", NAMES[0], NAMES[2], true);
        step("pairing_rare_cross_model_follow_left", 10, () -> HatcheryScreen.testMouse = new int[]{hs().getGuiLeft() - 60, hs().getGuiTop() + 60}, () -> hs() != null);
        step("pairing_rare_cross_model_follow_right", 10, () -> HatcheryScreen.testMouse = new int[]{hs().getGuiLeft() + 300, hs().getGuiTop() + 60}, () -> hs() != null);
        step("pairing_rare_cross_preview_hover", 15, () -> HatcheryScreen.testMouse = new int[]{hs().getGuiLeft() + 125 + 4 + 60, hs().getGuiTop() + 67 + 4},
            () -> hs() != null && hs().shownTip() != null && hs().shownTip().stream().anyMatch(c -> c.getString().equals("Either parent's line")));
        /* the longest preview coat with the star: two Lavender Pure carriers */
        quiet("rare_long", 30, () -> { SelfTest.close(); herd(NAMES[0], 6 * 4 + 3, new int[]{4, 4, 3, 2}, true); herd(NAMES[1], 6 * 4 + 3, new int[]{4, 3, 3, 3}, true); });
        pair(hatch, "pairing_rare_blood_long_name", NAMES[0], NAMES[1], true);
        quiet("rare_blood_herd_off", 20, () -> { SelfTest.close(); for (int i = 0; i < 4; i++) herd(NAMES[i], LINES[i], RANKS[i], false); });
        /* a long hatchery name with the picker on the left and the drop-down on the right */
        quiet("stats_long_name", 30, () -> {
            SelfTest.close();
            var server = mc().getSingleplayerServer();
            if (server != null) server.execute(() -> { if (server.overworld().getBlockEntity(hatch) instanceof dev.frosthaven.ranchercompanion.block.HatcheryBlockEntity be)
                be.setName(Component.literal("Whispering Willows North Paddock")); });
        });
        step("hatchery_view_dropdown_long_name", 30, () -> { useOn(hatch, Direction.NORTH); HatcheryScreen.testMouse = new int[]{2, 2}; }, () -> hs() != null);
        step("hatchery_view_dropdown_long_name_hover", 15, () -> HatcheryScreen.testMouse = hs().spot("picker"), () -> hs() != null && hs().shownTip() != null);
        quiet("stats_name_back", 10, () -> { HatcheryScreen.testMouse = null; SelfTest.close();
            var server = mc().getSingleplayerServer();
            if (server != null) server.execute(() -> { if (server.overworld().getBlockEntity(hatch) instanceof dev.frosthaven.ranchercompanion.block.HatcheryBlockEntity be) be.setName(null); }); });
        /* the Elemental breath as a channel, mid-breath (0.11.0): a Cooked Mature breathing on a standing husk, from the side */
        quiet("breath_setup", 40, () -> {
            HatcheryScreen.testMouse = null; SelfTest.close();
            BlockPos f = hatch.offset(-12, 0, 8);
            cmd("fill " + SelfTest.at(f.offset(-6, -1, -6)) + " " + SelfTest.at(f.offset(6, -1, 6)) + " grass_block");
            cmd("fill " + SelfTest.at(f.offset(-6, 0, -6)) + " " + SelfTest.at(f.offset(6, 5, 6)) + " air");
            cmd("difficulty easy");
            cmd("tp @s " + (f.getX() + 1.5) + " " + (f.getY() + 1) + " " + (f.getZ() - 6.5) + " 0 15");
            var server = mc().getSingleplayerServer();
            java.util.UUID me = mc().player.getUUID();
            DrekkiEntity c = SelfTest.pup();
            if (server == null || c == null) return;
            java.util.UUID id = c.getUUID();
            server.execute(() -> {
                var l = server.overworld();
                if (!(l.getEntity(id) instanceof DrekkiEntity d)) return;
                d.setLook(3, LINES[0], dev.frosthaven.ranchercompanion.look.Diet.COOKED.ordinal(), Astral.SOLAR, 2);
                d.setStaying(true);
                d.moveTo(f.getX() - 1.5, f.getY(), f.getZ() + 0.5, -90, 0);
                d.setYBodyRot(-90); d.setYHeadRot(-90);
                var h = net.minecraft.world.entity.EntityType.HUSK.create(l);
                h.moveTo(f.getX() + 1.5, f.getY(), f.getZ() + 0.5, 90, 0);
                h.setNoAi(true); h.setPersistenceRequired();
                h.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.MAX_HEALTH).setBaseValue(200); h.setHealth(200);
                l.addFreshEntity(h);
            });
        });
        quiet("breath_go", 2, () -> SelfTest.life(d -> { d.act(dev.frosthaven.ranchercompanion.look.Anim.BREATH, 60); d.breathIn = dev.frosthaven.ranchercompanion.combat.Abilities.BREATH_LEN; }));
        step("breath_channel", 22, () -> {}, () -> SelfTest.pup() != null);
        quiet("breath_done", 40, () -> cmd("kill @e[type=husk]"));
        quiet("stats_end", 10, () -> { HatcheryScreen.testMouse = null; SelfTest.close(); });
    }

    /** a hotbar slot's GUI spot in the survival inventory screen (176 by 166, centered) */
    private static int[] invSlot(int i) {
        var w = mc().getWindow();
        int left = (w.getGuiScaledWidth() - 176) / 2, top = (w.getGuiScaledHeight() - 166) / 2;
        return new int[]{left + 8 + i * 18 + 8, top + 142 + 8};
    }

    /** the picker row of a named drekki among the fit ones (the list the right well shows) */
    private static int pickIndex(String name) {
        var rows = hs().view().rows().stream().filter(dev.frosthaven.ranchercompanion.net.HatcheryView.Row::fit).toList();
        int other = -1;
        for (int i = 0; i < rows.size(); i++) if (rows.get(i).name().getString().equals(hs().parentName(0)) && !name.equals(hs().parentName(0))) other = i;
        for (int i = 0, k = 0; i < rows.size(); i++) {
            if (i == other) continue;
            if (rows.get(i).name().getString().equals(name)) return k;
            k++;
        }
        return 0;
    }
}
