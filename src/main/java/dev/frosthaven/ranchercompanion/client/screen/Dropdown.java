package dev.frosthaven.ranchercompanion.client.screen;

import java.util.List;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;

/**
 * A header drop-down at the top right of a screen (0.11.0), in the hatchery picker's style (SitePicker: the widened tab
 * sprite with a caret, a dark list with the shown row marked): the drekki screen's Details / Traits / Stats and the
 * hatchery screen's Roster / Breeding / Permissions. Closed, it names the shown entry; open, it lists the entries; a
 * shut entry is dim and says why on hover.
 */
final class Dropdown {
    static final int Y = 4, H = 12, ROW = 14;

    /** one entry: its label, and why it is shut (null: open) */
    record Entry(Component label, Component shut) {}

    private final ResourceLocation tex;
    /** x from the screen's left, and the width */
    final int x, w;
    boolean open;

    Dropdown(ResourceLocation tex, int x, int w) { this.tex = tex; this.x = x; this.w = w; }

    /** the closed button showing this label (screen coordinates); its tip when hovered, else null */
    List<Component> button(GuiGraphics g, Font font, Component shown, Component tip, int left, int top, int mx, int my) {
        int bx = left + x, by = top + Y;
        boolean hover = Art.in(mx, my, bx, by, w, H);
        Art.tabStrip(g, tex, bx, by, w, open ? 12 : hover ? 24 : 0);
        g.drawString(font, shown, bx + 5, by + 2, Art.THREAD, false);
        Art.caret(g, bx + w - 10, by + 5, open, hover || open ? Art.THREAD : Art.DIM);
        return hover && !open && tip != null ? List.of(tip) : null;
    }

    /** the list box: x, y, w, h (screen coordinates) */
    int[] box(int left, int top, int n) { return new int[]{left + x, top + Y + H + 1, w, n * ROW + 4}; }

    /** the open list over everything, the shown entry marked; the tip of a shut entry under the mouse, else null */
    List<Component> list(GuiGraphics g, Font font, List<Entry> entries, int shown, int left, int top, int mx, int my) {
        if (!open) return null;
        List<Component> tip = null;
        g.pose().pushPose();
        g.pose().translate(0, 0, 400);
        int[] b = box(left, top, entries.size());
        g.fill(b[0], b[1], b[0] + b[2], b[1] + b[3], Art.PANEL);
        g.renderOutline(b[0], b[1], b[2], b[3], Art.EDGE);
        for (int i = 0; i < entries.size(); i++) {
            Entry e = entries.get(i);
            int ex = b[0] + 2, ey = b[1] + 2 + i * ROW, ew = b[2] - 4;
            boolean on = i == shown, hover = Art.in(mx, my, ex, ey, ew, ROW);
            if (on || hover && e.shut() == null) g.fill(ex, ey, ex + ew, ey + ROW, on ? Art.PICKED : Art.HOVER);
            g.drawString(font, e.label(), ex + 3, ey + 3, e.shut() != null ? 0xFF6F6650 : on ? Art.GLOW : Art.THREAD, false);
            if (hover && e.shut() != null) tip = List.of(e.shut());
        }
        g.pose().popPose();
        return tip;
    }

    /** a click (screen coordinates): -2 not the drop-down's; -1 taken (opened, closed, a shut entry); else the picked
     *  entry. With the list open every click is the list's (outside closes it) */
    int click(double mx, double my, List<Entry> entries, int left, int top) {
        if (Art.in(mx, my, left + x, top + Y, w, H)) { open = !open; return -1; }
        if (!open) return -2;
        int[] b = box(left, top, entries.size());
        for (int i = 0; i < entries.size(); i++)
            if (Art.in(mx, my, b[0] + 2, b[1] + 2 + i * ROW, b[2] - 4, ROW)) {
                if (entries.get(i).shut() != null) return -1;  /* stays open: the reason shows on hover */
                open = false;
                return i;
            }
        open = false;
        return -1;
    }

    /** the open list covers this box (models draw above the GUI: none under the list) */
    boolean covers(int left, int top, int n, int bx, int by, int bw, int bh) {
        if (!open) return false;
        int[] b = box(left, top, n);
        return bx < b[0] + b[2] && bx + bw > b[0] && by < b[1] + b[3] && by + bh > b[1];
    }

    /** for the self tests: the button's and an entry's centers (screen coordinates) */
    int[] buttonSpot(int left, int top) { return new int[]{left + x + w / 2, top + Y + H / 2}; }

    int[] rowSpot(int i, int n, int left, int top) { int[] b = box(left, top, n); return new int[]{b[0] + b[2] / 2, b[1] + 2 + i * ROW + ROW / 2}; }
}
