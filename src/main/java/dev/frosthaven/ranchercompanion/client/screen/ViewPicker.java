package dev.frosthaven.ranchercompanion.client.screen;

import java.util.List;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;

/**
 * The drekki screen's view drop-down at its top left (spec, Drekki stats; 0.11.0), in the hatchery picker's style
 * (SitePicker: the widened tab sprite with a caret, a dark list with the shown row marked): Details, Traits, Stats. The
 * pick is kept for the game session (a static), as the drekki screen's tab choice never was saved.
 */
final class ViewPicker {
    enum View { DETAILS, TRAITS, STATS }

    static final int X = 6, Y = 4, W = 56, H = 12, ROW = 14;
    /** the last pick, for the next drekki screen this session */
    static View last = View.DETAILS;

    private final ResourceLocation tex;
    View view;
    boolean open;

    ViewPicker(ResourceLocation tex, View start) { this.tex = tex; this.view = start; }

    static Component label(View v) { return Component.translatable("screen.rancher_companion.drekki." + v.name().toLowerCase()); }

    /** the closed button at the screen's left and top (screen coordinates); its tip when hovered, else null */
    List<Component> button(GuiGraphics g, Font font, int left, int top, int mx, int my) {
        int bx = left + X, by = top + Y;
        boolean hover = Art.in(mx, my, bx, by, W, H);
        Art.tabStrip(g, tex, bx, by, W, open ? 12 : hover ? 24 : 0);
        g.drawString(font, label(view), bx + 5, by + 2, Art.THREAD, false);
        Art.caret(g, bx + W - 10, by + 5, open, hover || open ? Art.THREAD : Art.DIM);
        return hover && !open ? List.of(Component.translatable("screen.rancher_companion.drekki.view.tip")) : null;
    }

    /** the list box: x, y, w, h (screen coordinates) */
    int[] box(int left, int top) { return new int[]{left + X, top + Y + H + 1, W, View.values().length * ROW + 4}; }

    /** the open list, over everything */
    void list(GuiGraphics g, Font font, int left, int top, int mx, int my) {
        if (!open) return;
        g.pose().pushPose();
        g.pose().translate(0, 0, 400);
        int[] b = box(left, top);
        g.fill(b[0], b[1], b[0] + b[2], b[1] + b[3], Art.PANEL);
        g.renderOutline(b[0], b[1], b[2], b[3], Art.EDGE);
        for (View v : View.values()) {
            int x = b[0] + 2, y = b[1] + 2 + v.ordinal() * ROW, w = b[2] - 4;
            boolean shown = v == view, hover = Art.in(mx, my, x, y, w, ROW);
            if (shown || hover) g.fill(x, y, x + w, y + ROW, shown ? Art.PICKED : Art.HOVER);
            g.drawString(font, label(v), x + 3, y + 3, shown ? Art.GLOW : Art.THREAD, false);
        }
        g.pose().popPose();
    }

    /** a click: the button opens or closes the list; with it open every click is the list's (outside closes it). True
     *  when the click was the picker's; a pick changes {@link #view} */
    boolean click(double mx, double my, int left, int top) {
        if (Art.in(mx, my, left + X, top + Y, W, H)) { open = !open; return true; }
        if (!open) return false;
        int[] b = box(left, top);
        open = false;
        for (View v : View.values())
            if (Art.in(mx, my, b[0] + 2, b[1] + 2 + v.ordinal() * ROW, b[2] - 4, ROW)) { view = v; last = v; return true; }
        return true;
    }

    /** for the self test: the button's and a row's centers (screen coordinates) */
    int[] buttonSpot(int left, int top) { return new int[]{left + X + W / 2, top + Y + H / 2}; }

    int[] rowSpot(View v, int left, int top) { int[] b = box(left, top); return new int[]{b[0] + b[2] / 2, b[1] + 2 + v.ordinal() * ROW + ROW / 2}; }
}
