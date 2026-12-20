package dev.frosthaven.ranchercompanion.client.screen;

import dev.frosthaven.ranchercompanion.look.ListSort.Key;
import dev.frosthaven.ranchercompanion.look.ListSort.State;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;

/**
 * The sort icons over every drekki list (Shane, 2026-12-20), one form everywhere: a name tag (name), a paw (coat) and a
 * pin (status line), each 8 x 8 in an 18 px slot. The active one is bright with the drop-downs' caret beside it (up: A to
 * Z, down: Z to A); the others are dim and show no caret; the one under the pointer glows. Its name on hover.
 */
public final class SortBar {
    private SortBar() {}

    public static final int SLOT = 18, W = 3 * SLOT - 4, H = 9;
    /** the colors on MineColonies' paper (its black text): active, inactive, under the pointer. The mod's own thread
     *  colors are light for its dark wells and do not show on paper; the same steps, darker */
    public static final int PAPER_ON = 0xFF000000, PAPER_DIM = 0xFF8C8270, PAPER_GLOW = 0xFF1C6E66;

    private static final String[] TAG = {"..XXXXXX", ".XXXXXXX", "XX.XXXXX", ".XXXXXXX", "..XXXXXX"};
    private static final String[] PAW = {"..X..X..", "..X..X..", "X......X", "X..XX..X", "..XXXX..", ".XXXXXX.", ".XXXXXX.", "..X..X.."};
    private static final String[] PIN = {"..XXXX..", ".XX..XX.", ".X....X.", ".XX..XX.", "..XXXX..", "...XX...", "...XX...", "...XX..."};

    private static String[] art(Key k) { return switch (k) { case NAME -> TAG; case COAT -> PAW; case STATUS -> PIN; }; }

    /** draws the bar with its left edge at x, its icons' top at y; the hover text under the pointer, else null */
    static List<Component> draw(GuiGraphics g, int x, int y, State st, int mx, int my) { return draw(g, x, y, st, mx, my, Art.THREAD, Art.DIM, Art.GLOW); }

    /** the same bar in other colors (active, inactive, hover): PAPER_* on a MineColonies window */
    public static List<Component> draw(GuiGraphics g, int x, int y, State st, int mx, int my, int onColor, int dimColor, int glowColor) {
        List<Component> tip = null;
        for (Key k : Key.values()) {
            int sx = x + k.ordinal() * SLOT;
            boolean on = k == st.key(), hover = over(mx, my, sx, y);
            int c = hover ? glowColor : on ? onColor : dimColor;
            String[] a = art(k);
            int top = y + (9 - a.length) / 2;  /* the 5-row tag centered on the caret, the 8-row icons from the top */
            for (int r = 0; r < a.length; r++)
                for (int col = 0; col < 8; col++) if (a[r].charAt(col) == 'X') g.fill(sx + col, top + r, sx + col + 1, top + r + 1, c);
            if (on) Art.caret(g, sx + 9, y + 3, !st.descending(), c);
            if (hover) {
                Component name = Component.translatable("screen.rancher_companion.sort." + k.name().toLowerCase(java.util.Locale.ROOT));
                tip = on ? List.of(name, Component.translatable(st.descending() ? "screen.rancher_companion.sort.desc" : "screen.rancher_companion.sort.asc").withStyle(ChatFormatting.GRAY))
                    : List.of(name);
            }
        }
        return tip;
    }

    /** the icon a click at (mx, my) hits, or null */
    public static Key hit(double mx, double my, int x, int y) {
        for (Key k : Key.values()) if (over(mx, my, x + k.ordinal() * SLOT, y)) return k;
        return null;
    }

    /** an icon's hit spot: the icon and its caret, a pixel round */
    private static boolean over(double mx, double my, int sx, int y) { return Art.in(mx, my, sx - 1, y - 1, SLOT - 1, H + 1); }

    /** an icon's middle (the self tests hover and click it) */
    static int[] spot(int x, int y, Key k) { return new int[]{x + k.ordinal() * SLOT + 4, y + 4}; }
}
