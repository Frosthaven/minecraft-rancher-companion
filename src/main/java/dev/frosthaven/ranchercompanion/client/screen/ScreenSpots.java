package dev.frosthaven.ranchercompanion.client.screen;

import static dev.frosthaven.ranchercompanion.client.screen.HatcheryScreen.BAR_Y;
import static dev.frosthaven.ranchercompanion.client.screen.HatcheryScreen.HATCH_X;
import static dev.frosthaven.ranchercompanion.client.screen.HatcheryScreen.HATCH_Y;
import static dev.frosthaven.ranchercompanion.client.screen.HatcheryScreen.IN_X;
import static dev.frosthaven.ranchercompanion.client.screen.HatcheryScreen.LIST_W;
import static dev.frosthaven.ranchercompanion.client.screen.HatcheryScreen.LIST_X;
import static dev.frosthaven.ranchercompanion.client.screen.HatcheryScreen.LIST_Y;
import static dev.frosthaven.ranchercompanion.client.screen.HatcheryScreen.OUT_X;
import static dev.frosthaven.ranchercompanion.client.screen.HatcheryScreen.REL_X;
import static dev.frosthaven.ranchercompanion.client.screen.HatcheryScreen.ROW_H;

/** The hatchery screen's controls by name, for the self test (client/SelfTest*): where a click on each lands, in screen coordinates. */
final class ScreenSpots {
    private ScreenSpots() {}

    /** where a press of a named control clicks, or null */
    static int[] press(HatcheryScreen s, String what) {
        int L = s.getGuiLeft(), T = s.getGuiTop();
        var picker = s.picker; var mentorSettings = s.mentorSettings;
        if (what.startsWith("roweye") || what.startsWith("rowcall") || what.startsWith("rowtake")) return rowIcon(s, what);
        if (what.startsWith("sort_")) return sortIcon(s, what);
        if (what.startsWith("perm_tick")) return s.permissions == null ? null : s.permissions.tickSpot(what.charAt(9) - '0', what.charAt(11) - '0');  /* perm_tick<row>_<group> */
        if (what.equals("perm_mode")) return s.permissions == null ? null : s.permissions.modeSpot();
        if (what.equals("perm_switch")) return s.permissions == null ? null : s.permissions.switchSpot();
        if (what.startsWith("perm_col_")) return s.permissions == null ? null : s.permissions.columnSpot(what.charAt(12) - '0', what.startsWith("perm_col_all"));  /* perm_col_all<g>, perm_col_non<g> */
        return switch (what) {
            case "out", "transfer" -> new int[]{L + OUT_X + 5, T + BAR_Y + 5};
            case "picker" -> picker.buttonSpot();
            case "in" -> new int[]{L + IN_X + 5, T + BAR_Y + 5};
            case "release" -> new int[]{L + REL_X + 5, T + BAR_Y + 5};
            case "pair", "cancel" -> new int[]{L + BreedTab.PAIR_X + 5, T + BAR_Y + 5};
            case "confirm" -> s.confirmYes();
            case "keep" -> s.confirmNo();
            case "hatch" -> new int[]{L + HATCH_X + 5, T + HATCH_Y + 5};
            case "mentor" -> new int[]{L + HATCH_X + 5, T + RosterTab.MENTOR_BTN_Y + 5};
            case "mentor_gear" -> new int[]{L + RosterTab.gearX() + 4, T + RosterTab.MENTOR_TITLE_Y + 4};
            case "raise_done" -> mentorSettings == null ? null : mentorSettings.doneSpot();
            case "tab_roster", "tab_breeding", "perms", "view" -> s.views.buttonSpot(L, T);
            case "perms_add", "perms_done" -> s.permissions == null ? null : s.permissions.buttonSpot(what.equals("perms_add"));
            case "parent0" -> new int[]{L + BreedTab.A_X + 20, T + BreedTab.P_Y + 20};
            case "parent1" -> new int[]{L + BreedTab.B_X + 20, T + BreedTab.P_Y + 20};
            case "gear" -> new int[]{L + BreedTab.GEAR_X + 5, T + BreedTab.GEAR_Y + 5};
            default -> what.startsWith("sitepen") ? picker.penSpot(Integer.parseInt(what.substring(7)))
                : what.startsWith("site") ? picker.rowSpot(Integer.parseInt(what.substring(4)))
                : what.startsWith("pen") ? new int[]{L + LIST_X + LIST_W - 20, T + LIST_Y + Integer.parseInt(what.substring(3)) * ROW_H + 6}
                : what.startsWith("info") ? new int[]{L + LIST_X + LIST_W - 8, T + LIST_Y + Integer.parseInt(what.substring(4)) * ROW_H + 6}
                : what.startsWith("row") ? new int[]{L + LIST_X + 30, T + LIST_Y + Integer.parseInt(what.substring(3)) * ROW_H + 5}
                : what.startsWith("raise") ? (mentorSettings == null ? null : mentorSettings.rowSpot(Integer.parseInt(what.substring(5))))
                : what.startsWith("trait") ? new int[]{L + BreedTab.PICK_X + 20, T + BreedTab.TRAIT_LIST_Y + Integer.parseInt(what.substring(5)) * BreedTab.TRAIT_H + 3}
                : what.startsWith("pick") ? new int[]{L + BreedTab.PICK_X + 30, T + LIST_Y + Integer.parseInt(what.substring(4)) * ROW_H + 5} : null;
        };
    }

    /** a shown roster row's Return home (rowcall<i>) or Take ownership (rowtake<i>) icon, or null when it has none */
    /** a row's icon right to left as RosterTab draws them: roweye, rowcall, rowtake */
    private static int[] rowIcon(HatcheryScreen s, String what) {
        boolean eye = what.startsWith("roweye"), call = what.startsWith("rowcall");
        int i = Integer.parseInt(what.substring(eye ? 6 : 7)), at = i + s.roster.scroll;
        var rows = s.view.rows();
        if (at >= rows.size()) return null;
        var r = rows.get(at);
        if (eye ? !s.roster.eyeShown(r) : call ? !s.roster.callShown(r) : !s.roster.takeShown(r)) return null;
        int x = s.getGuiLeft() + LIST_X + LIST_W - 36;
        if (!eye && s.roster.eyeShown(r)) x -= 12;
        if (!eye && !call && s.roster.callShown(r)) x -= 12;
        return new int[]{x + 4, s.getGuiTop() + LIST_Y + i * ROW_H + 6};
    }

    /** a sort icon over the list shown (sort_name, sort_coat, sort_status): the breeding pick list's while it lists, else the roster's */
    static int[] sortIcon(HatcheryScreen s, String what) {
        var k = dev.frosthaven.ranchercompanion.look.ListSort.Key.valueOf(what.substring(5).toUpperCase(java.util.Locale.ROOT));
        int x = s.breeding() && s.breed.picking != 0 && s.breed.picking != 3 ? ScreenSort.BREED_X : ScreenSort.ROSTER_X;
        return SortBar.spot(s.getGuiLeft() + x, s.getGuiTop() + ScreenSort.Y, k);
    }

    /** the spot of a named control, for hovering, or null */
    /** the scroll bar the screen shows now: the permissions', the picker's, the breeding pick lists', else the roster's */
    static ScrollBar.Bar bar(HatcheryScreen s) {
        if (s.permissions != null) return s.permissions.bar();
        if (s.picker.open) return s.picker.bar();
        if (s.breeding()) return s.breed.picking == 3 ? s.breed.traitBar() : s.breed.picking != 0 ? s.breed.choiceBar() : null;
        return s.roster.bar();
    }

    static int[] spot(HatcheryScreen s, String what) {
        int L = s.getGuiLeft(), T = s.getGuiTop();
        var picker = s.picker; var naming = s.naming;
        if (what.startsWith("roweye") || what.startsWith("rowcall") || what.startsWith("rowtake")) return rowIcon(s, what);
        if (what.startsWith("sort_")) return sortIcon(s, what);
        if (what.startsWith("perm_scope")) return s.permissions == null ? null : s.permissions.scopeSpot(what.charAt(10) - '0');
        if (what.equals("perm_mode")) return s.permissions == null ? null : s.permissions.modeSpot();
        if (what.equals("perm_switch")) return s.permissions == null ? null : s.permissions.switchSpot();
        if (what.equals("perm_info")) return s.permissions == null ? null : s.permissions.infoSpot();
        if (what.startsWith("perm_head")) return s.permissions == null ? null : s.permissions.headSpot(what.charAt(9) - '0');  /* perm_head<g> */
        if (what.startsWith("perm_col_")) return s.permissions == null ? null : s.permissions.columnSpot(what.charAt(12) - '0', what.startsWith("perm_col_all"));
        if (what.startsWith("rowwhere")) return new int[]{L + LIST_X + 64, T + LIST_Y + Integer.parseInt(what.substring(8)) * ROW_H + 14};  /* a row's where line, right of its text (the tooltip leaves it in view) */
        return switch (what) {
            case "kept" -> new int[]{L + BreedTab.C_X + 20, T + BreedTab.TRAITS_Y + 14};
            case "eyes" -> new int[]{L + BreedTab.C_X + 40, T + 87 + 3};
            case "pair", "transfer" -> new int[]{L + BreedTab.PAIR_X + 5 - (what.equals("transfer") ? BreedTab.PAIR_X - OUT_X : 0), T + BAR_Y + 5};
            case "picker" -> picker.buttonSpot();
            case "tab_breeding", "view" -> s.views.buttonSpot(L, T);
            case "out" -> new int[]{L + OUT_X + 5, T + BAR_Y + 5};
            case "perms" -> s.views.buttonSpot(L, T);
            case "view_roster", "view_breeding", "view_perms" -> s.views.rowSpot(what.equals("view_roster") ? 0 : what.equals("view_breeding") ? 1 : 2, s.viewEntries().size(), L, T);
            case "mentor" -> new int[]{L + HATCH_X + 5, T + RosterTab.MENTOR_BTN_Y + 5};
            case "mentor_gear" -> new int[]{L + RosterTab.gearX() + 4, T + RosterTab.MENTOR_TITLE_Y + 4};
            case "hatch" -> new int[]{L + HATCH_X + 5, T + HATCH_Y + 5};
            case "format_help" -> naming == null ? null : new int[]{naming.x + NameDialog.W - 20 + 7, naming.y + 3 + 7};
            default -> what.startsWith("sitepen") ? picker.penSpot(Integer.parseInt(what.substring(7)))
                : what.startsWith("site") ? picker.rowSpot(Integer.parseInt(what.substring(4)))
                : what.startsWith("pen") ? new int[]{L + LIST_X + LIST_W - 20, T + LIST_Y + Integer.parseInt(what.substring(3)) * ROW_H + 6}
                : what.startsWith("info") ? new int[]{L + LIST_X + LIST_W - 8, T + LIST_Y + Integer.parseInt(what.substring(4)) * ROW_H + 6}
                : what.startsWith("row") ? new int[]{L + LIST_X + 30, T + LIST_Y + Integer.parseInt(what.substring(3)) * ROW_H + 5} : null;
        };
    }
}
