package dev.frosthaven.ranchercompanion.client.screen;

import dev.frosthaven.ranchercompanion.net.HatcheryEdit;
import dev.frosthaven.ranchercompanion.net.HatcherySites;
import dev.frosthaven.ranchercompanion.net.HatcherySites.Place;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;

/**
 * The hatchery screen's title as a drop-down (spec, Checkout: the hatchery picker; Shane, 2026-11-28): closed, the place
 * the screen shows with a caret at its end; open, a list under it: this hatchery ("Here"), the viewer's other
 * hatcheries by name, and No hatchery last when any drekki are there, each with its count against the cap, and a pencil
 * on each hatchery whose name the viewer may change. A pick shows that place's Roster and Breeding tabs.
 */
final class SitePicker {
    static final int X = 6, Y = 4, W = 112, H = 12, LIST_Y = 17, LIST_W = 176, ROW = 14, ROWS = 7;
    /** the pencil's spot from a list row's right end */
    private static final int PEN = 12;

    private final HatcheryScreen s;
    boolean open;
    private int scroll;

    SitePicker(HatcheryScreen s) { this.s = s; }

    /** the closed button's width: narrower while the permissions button sits beside it (its owner's screen) */
    int w() { return s.access.permsShown() ? W - PermissionsWindow.BUTTON - 2 : W; }

    private List<Place> places() { return s.sites.places(); }

    private int shownRows() { return Math.min(ROWS, places().size()); }

    /** the open list's box, in screen coordinates: x, y, w, h */
    int[] box() { return new int[]{s.getGuiLeft() + X, s.getGuiTop() + LIST_Y, LIST_W, shownRows() * ROW + 4}; }

    /** the open list covers this box (models draw above the GUI: none under the list) */
    boolean covers(int x, int y, int w, int h) {
        if (!open) return false;
        int[] b = box();
        return x < b[0] + b[2] && x + w > b[0] && y < b[1] + b[3] && y + h > b[1];
    }

    /** the closed button, drawn as the tabs are (the 40 px tab sprite widened), the name clipped before the caret */
    void button(GuiGraphics g, Font font, int mx, int my) {
        int bx = s.getGuiLeft() + X, by = s.getGuiTop() + Y, W = w();
        boolean hover = Art.in(mx, my, bx, by, W, H);
        int v = open ? HatcheryScreen.TAB_H : hover ? HatcheryScreen.TAB_H * 2 : 0;
        g.blit(HatcheryScreen.TABS, bx, by, 0, v, 37, H);
        for (int dx = 37; dx < W - 3; dx += 34) g.blit(HatcheryScreen.TABS, bx + dx, by, 3, v, Math.min(34, W - 3 - dx), H);
        g.blit(HatcheryScreen.TABS, bx + W - 3, by, 37, v, 3, H);
        Place p = s.sites.shownPlace();
        Component name = p == null ? s.getTitle() : p.name();
        int room = W - 8 - 10;
        boolean cut = Art.nameFit(g, font, name, bx + 5, by + 2, room, Art.THREAD);  /* "Drekki Hatchery" whole (small when needed); a longer one cut, whole on hover */
        Component kind = Component.translatable("block.rancher_companion.hatchery");
        if (p != null && p.named() && font.width(name) + 5 + font.width(kind) <= room)
            g.drawString(font, kind, bx + 5 + font.width(name) + 5, by + 2, Art.DIM, false);
        Art.caret(g, bx + W - 10, by + 5, open, hover || open ? Art.THREAD : Art.DIM);
        if (hover && !open) s.tip = cut ? List.of(name, Component.translatable("screen.rancher_companion.picker.tip").withStyle(ChatFormatting.GRAY))
            : List.of(Component.translatable("screen.rancher_companion.picker.tip"));
    }

    /** the open list, over everything (after the slots' items) */
    void list(GuiGraphics g, Font font, int mx, int my, float pt) {
        if (!open) return;
        g.pose().pushPose();
        g.pose().translate(0, 0, 400);
        int[] b = box();
        g.fill(b[0], b[1], b[0] + b[2], b[1] + b[3], Art.PANEL);
        g.renderOutline(b[0], b[1], b[2], b[3], Art.EDGE);
        List<Place> ps = places();
        for (int i = 0; i < shownRows() && i + scroll < ps.size(); i++) {
            Place p = ps.get(i + scroll);
            int x = b[0] + 2, y = b[1] + 2 + i * ROW, w = b[2] - 4;
            boolean shown = i + scroll == s.sites.shown(), hover = Art.in(mx, my, x, y, w, ROW);
            if (shown || hover) g.fill(x, y, x + w, y + ROW, shown ? Art.PICKED : Art.HOVER);
            String count = p.none() ? String.valueOf(p.count()) : p.count() + "/20";
            int right = x + w - PEN - 4, cx = right - font.width(count);
            g.drawString(font, count, cx, y + 3, Art.DIM, false);
            Component tag = Component.translatable("screen.rancher_companion.picker.here");
            int tx = cx - 6 - font.width(tag);
            if (p.here()) g.drawString(font, tag, tx, y + 3, Art.GLOW, false);
            boolean cut = Art.nameCut(g, font, p.name(), x + 3, y + 3, (p.here() ? tx : cx) - x - 8, p.none() ? Art.DIM : Art.THREAD);
            if (cut && hover && !Art.in(mx, my, x + w - PEN, y + 2, 10, 10)) s.tip = List.of(p.name());  /* the full name of a cut one */
            if (p.mine()) {
                boolean ph = Art.in(mx, my, x + w - PEN, y + 2, 10, 10);
                Art.pencil(g, x + w - PEN + 1, y + 3, ph ? Art.GLOW : p.named() ? Art.DIM : Art.THREAD);
                if (ph) s.tip = List.of(Component.translatable(p.named() ? "screen.rancher_companion.picker.rename" : "screen.rancher_companion.picker.name"));
            }
        }
        if (ps.size() > ROWS) {
            int track = ROWS * ROW - 15;
            g.blit(HatcheryScreen.SPR, b[0] + b[2] - 1, b[1] + 2 + track * scroll / (ps.size() - ROWS), 144, 220, 6, 15);
        }
        g.pose().popPose();
    }

    /** a click: on the button it opens or closes the list; with the list open every click is the list's (outside it
     *  closes it) */
    boolean click(double mx, double my) {
        int bx = s.getGuiLeft() + X, by = s.getGuiTop() + Y;
        if (Art.in(mx, my, bx, by, w(), H)) { open = !open; scroll = Math.max(0, Math.min(s.sites.shown() - ROWS + 1, places().size() - ROWS)); HatcheryScreen.click(); return true; }
        if (!open) return false;
        int[] b = box();
        List<Place> ps = places();
        for (int i = 0; i < shownRows() && i + scroll < ps.size(); i++) {
            int x = b[0] + 2, y = b[1] + 2 + i * ROW, w = b[2] - 4;
            if (!Art.in(mx, my, x, y, w, ROW)) continue;
            Place p = ps.get(i + scroll);
            if (p.mine() && Art.in(mx, my, x + w - PEN, y, PEN, ROW)) {
                open = false;
                s.name(p.at(), Component.translatable(p.named() ? "screen.rancher_companion.name.hatchery" : "screen.rancher_companion.name.hatchery_new", p.name()),
                    p.name(), p.named(), t -> s.edit(HatcheryEdit.NAME_HATCHERY, p.at(), null, t));
                return true;
            }
            open = false;
            if (i + scroll != s.sites.shown()) s.edit(HatcheryEdit.VIEW, p.at(), null, "");
            else HatcheryScreen.click();
            return true;
        }
        open = false;
        return true;
    }

    boolean scroll(double dy) {
        if (!open) return false;
        scroll = Math.max(0, Math.min(scroll - (int) Math.signum(dy), Math.max(0, places().size() - ROWS)));
        return true;
    }

    // ---- for the self test: the spot of a list row or its pencil (screen coordinates) ----

    /** scrolls the list so place i shows, as the wheel would */
    private void reveal(int i) { if (i < scroll) scroll = i; else if (i >= scroll + ROWS) scroll = i - ROWS + 1; }

    int[] rowSpot(int i) { reveal(i); int[] b = box(); return new int[]{b[0] + 20, b[1] + 2 + (i - scroll) * ROW + 5}; }

    int[] penSpot(int i) { reveal(i); int[] b = box(); return new int[]{b[0] + b[2] - 2 - PEN + 4, b[1] + 2 + (i - scroll) * ROW + 6}; }

    int[] buttonSpot() { return new int[]{s.getGuiLeft() + X + 20, s.getGuiTop() + Y + 5}; }
}
