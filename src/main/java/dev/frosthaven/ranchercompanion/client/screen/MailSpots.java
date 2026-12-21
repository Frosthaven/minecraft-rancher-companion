package dev.frosthaven.ranchercompanion.client.screen;

/** The mail window's controls by name, for the self tests (screen coordinates of their middles; ScreenSpots' twin). */
final class MailSpots {
    private MailSpots() {}

    static int[] spot(MailScreen s, String what) {
        int l = s.getGuiLeft(), t = s.getGuiTop(), bar = t + MailScreen.BAR_Y + 8;
        if (what.startsWith("row")) { int i = Integer.parseInt(what.substring(3)); return new int[]{l + MailViews.ROW_X + 40, t + MailViews.LIST_Y + i * MailViews.ROW + 6}; }
        if (what.startsWith("recall")) { int i = Integer.parseInt(what.substring(6)); return new int[]{s.list.recallX() + 8, t + MailViews.LIST_Y + i * MailViews.ROW + 6}; }
        if (what.startsWith("cell")) {  /* a letter's cell by slot (null while scrolled out) */
            var m = s.letter(s.open);
            int[] c = m == null ? null : s.list.cells.cell(m, Integer.parseInt(what.substring(4)));
            return c == null ? null : new int[]{c[0] + 8, c[1] + 8};
        }
        if (what.startsWith("pick_")) {
            int i = MailScreen.View.valueOf(what.substring(5).toUpperCase()).ordinal();
            return s.views.rowSpot(i, MailScreen.View.values().length, l, t);
        }
        return switch (what) {
            case "views" -> s.views.buttonSpot(l, t);
            case "write", "back" -> new int[]{l + 35, bar};
            case "action" -> { var m = s.letter(s.open); yield m == null ? null : new int[]{l + s.list.actionX(m) + 20, bar}; }
            case "reply" -> new int[]{l + MailViews.REPLY_X + MailViews.REPLY_W / 2, bar};
            case "hire", "dismiss", "send" -> new int[]{l + 192, bar};
            case "view" -> { var c = s.list.courierRect(s.letter(s.open)); yield c == null ? null : new int[]{c[0] + c[2] / 2, c[1] + c[3] / 2}; }  /* the letter's courier mini model */
            case "courier" -> new int[]{l + MailViews.COURIER_X + 30, bar};
            case "to" -> new int[]{l + MailCompose.TO_X + 20, t + MailCompose.TO_Y + 6};
            case "minutes" -> new int[]{l + dev.frosthaven.ranchercompanion.block.MailMenu.SLOT_X + s.getMenu().composeSlots() * 20 + 12, t + dev.frosthaven.ranchercompanion.block.MailMenu.SLOT_Y + 8};
            case "new" -> new int[]{l + 70, t + 9};
            default -> null;
        };
    }
}
