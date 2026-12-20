package dev.frosthaven.ranchercompanion.client.screen;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;

/**
 * The shared parts of the mod's screens (tools/screen_textures.py draws them; the numbers here match its sprites):
 * leather, steel and red buttons in four states, the roster row highlight and the scroll knob, and the thread text color.
 */
public final class Art {
    private Art() {}

    static final int THREAD = 0xFFD8C79A, DIM = 0xFF9A8C70, GLOW = 0xFF7FF0DC, WARN = 0xFFE07A6A, ON = 0xFF6AA83E;
    static final int BTN_W = 60, BTN_H = 16, BTN_Y = 200;

    enum Btn { NORMAL, HOVER, DISABLED, DANGER }

    /** a button of any width (the sprite's left part and its 3 px right edge) with its label centered */
    static void button(GuiGraphics g, ResourceLocation tex, Font font, int x, int y, int w, Btn state, Component label) {
        int u = state.ordinal() * BTN_W, left = Math.min(w - 3, BTN_W - 3);
        g.blit(tex, x, y, u, BTN_Y, left, BTN_H);
        for (int dx = left; dx < w - 3; dx += BTN_W - 6) g.blit(tex, x + dx, y, u + 3, BTN_Y, Math.min(BTN_W - 6, w - 3 - dx), BTN_H);  /* wider than the sprite: its middle again */
        g.blit(tex, x + w - 3, y, u + BTN_W - 3, BTN_Y, 3, BTN_H);
        int c = state == Btn.DISABLED ? 0xFF8D939E : THREAD;
        g.drawString(font, label, x + (w - font.width(label)) / 2, y + 4, c, false);
    }

    /** the narrowest tooltip width that keeps every line to 4 rows; wider only when a line needs it */
    static final int TIP_W = 170, TIP_MAX_W = 320, TIP_ROWS = 4;

    /**
     * A tooltip at the game's own text size: with a title, the first line as is; every other line wrapped to the
     * narrowest width from {@link #TIP_W} that keeps it to {@link #TIP_ROWS} rows. No line is shortened.
     */
    public static void tip(GuiGraphics g, Font font, java.util.List<Component> lines, boolean title, int mx, int my) {
        int from = title ? 1 : 0, w = TIP_W;
        while (w < TIP_MAX_W && rows(font, lines, from, w) > TIP_ROWS) w += 10;
        java.util.List<net.minecraft.util.FormattedCharSequence> out = new java.util.ArrayList<>();
        for (int i = 0; i < lines.size(); i++)
            if (i < from) out.add(lines.get(i).getVisualOrderText()); else out.addAll(font.split(lines.get(i), w));
        g.renderTooltip(font, out, mx, my);
    }

    private static int rows(Font font, java.util.List<Component> lines, int from, int w) {
        int most = 0;
        for (int i = from; i < lines.size(); i++) most = Math.max(most, font.split(lines.get(i), w).size());
        return most;
    }

    public static boolean in(double mx, double my, int x, int y, int w, int h) { return mx >= x && my >= y && mx < x + w && my < y + h; }

    /** the eye icon's rows (9 x 7): R rim, I iris, P pupil; the rig's eye in small */
    private static final String[] EYE = {"..RRRRR..", ".RIIIIIR.", "RIIIPIIIR", "RIIIPIIIR", "RIIIPIIIR", ".RIIIIIR.", "..RRRRR.."};
    static final int EYE_W = 9, EYE_H = 7;

    /** an astral as an eye icon in its iris color (Dormant: its matte brown); a two-eyed drekki's two astrals as one icon
     *  split down the pupil, the first astral on the left half, the second on the right (a2 0: one astral) */
    static void eye(GuiGraphics g, int x, int y, int a, int a2) {
        for (int r = 0; r < EYE_H; r++)
            for (int c = 0; c < EYE_W; c++) {
                char ch = EYE[r].charAt(c);
                if (ch == '.') continue;
                int iris = dev.frosthaven.ranchercompanion.look.Astral.iris(a2 != 0 && c > 4 ? a2 : a);
                int col = ch == 'I' ? iris : dev.frosthaven.ranchercompanion.look.Palette.shade(iris, ch == 'P' ? -.7 : -.5);
                g.fill(x + c, y + r, x + c + 1, y + r + 1, 0xFF000000 | col);
            }
    }

    /** a gear glyph, 8 x 8 (the tonic settings button) */
    private static final String[] GEAR = {"...GG...", ".G.GG.G.", "..GGGG..", "GGG..GGG", "GGG..GGG", "..GGGG..", ".G.GG.G.", "...GG..."};

    static void gear(GuiGraphics g, int x, int y, int color) {
        for (int r = 0; r < 8; r++) for (int c = 0; c < 8; c++) if (GEAR[r].charAt(c) == 'G') g.fill(x + c, y + r, x + c + 1, y + r + 1, color);
    }

    /** the screens' panels: a drop-down list or a confirm box, its outline, and a sunk field or track */
    static final int PANEL = 0xFF221428, EDGE = 0xFF5D636E, SUNK = 0xFF170E1B, PICKED = 0x664A2A52, HOVER = 0x44FFFFFF;

    /** a name in its own colors and styles (Names), cut to a width; plain parts in the given color */
    static void name(GuiGraphics g, Font font, Component name, int x, int y, int w, int color) {
        g.drawString(font, net.minecraft.locale.Language.getInstance().getVisualOrder(font.substrByWidth(name, Math.max(0, w))), x, y, color, false);
    }

    /** a name cut to a width with "..." when it does not fit (its styles kept); true when it was cut */
    static boolean nameCut(GuiGraphics g, Font font, Component name, int x, int y, int w, int color) {
        if (font.width(name) <= w) { name(g, font, name, x, y, w, color); return false; }
        var cut = net.minecraft.network.chat.FormattedText.composite(font.substrByWidth(name, Math.max(0, w - font.width("..."))), net.minecraft.network.chat.FormattedText.of("..."));
        g.drawString(font, net.minecraft.locale.Language.getInstance().getVisualOrder(cut), x, y, color, false);
        return true;
    }

    /** a name in a fixed width: whole at the game's text size when it fits, else at the small size (as small()), and
     *  only past that cut with "..."; true when it was cut (the caller shows the full name on hover) */
    static boolean nameFit(GuiGraphics g, Font font, Component name, int x, int y, int w, int color) {
        if (font.width(name) <= w) { name(g, font, name, x, y, w, color); return false; }
        int full = (int) (w / 0.75f);
        boolean cut = font.width(name) > full;
        net.minecraft.network.chat.FormattedText t = cut
            ? net.minecraft.network.chat.FormattedText.composite(font.substrByWidth(name, Math.max(0, full - font.width("..."))), net.minecraft.network.chat.FormattedText.of("...")) : name;
        g.pose().pushPose();
        g.pose().translate(x, y + 1.5f, 0);  /* the small line centered on the full-size one */
        g.pose().scale(0.75f, 0.75f, 1);
        g.drawString(font, net.minecraft.locale.Language.getInstance().getVisualOrder(t), 0, 0, color, false);
        g.pose().popPose();
        return cut;
    }

    /** a pencil glyph, 8 x 8, drawn down to the left (name a drekki or a hatchery): X its body, T its tip */
    private static final String[] PENCIL = {"......XX", ".....XXX", "....XXX.", "...XXX..", "..XXX...", ".XXX....", "TT......", "T......."};

    static void pencil(GuiGraphics g, int x, int y, int color) {
        for (int r = 0; r < 8; r++)
            for (int c = 0; c < 8; c++) {
                char ch = PENCIL[r].charAt(c);
                if (ch != '.') g.fill(x + c, y + r, x + c + 1, y + r + 1, ch == 'T' ? 0xFF000000 | dev.frosthaven.ranchercompanion.look.Palette.shade(color & 0xFFFFFF, -.4) : color);
            }
    }

    /** a house, 9 x 9 (the Home terrain buff): R its roof, W its walls, D the door in shade */
    private static final String[] HOUSE = {"....R....", "...RRR...", "..RRRRR..", ".RRRRRRR.", "RRRRRRRRR", ".WWWWWWW.", ".WWWDWWW.", ".WWWDWWW.", ".WWWDWWW."};

    static void house(GuiGraphics g, int x, int y, int color) {
        int shade = 0xFF000000 | dev.frosthaven.ranchercompanion.look.Palette.shade(color & 0xFFFFFF, -.45);
        int wall = 0xFF000000 | dev.frosthaven.ranchercompanion.look.Palette.shade(color & 0xFFFFFF, -.2);
        for (int r = 0; r < 9; r++)
            for (int c = 0; c < 9; c++) {
                char ch = HOUSE[r].charAt(c);
                if (ch != '.') g.fill(x + c, y + r, x + c + 1, y + r + 1, ch == 'R' ? color : ch == 'W' ? wall : shade);
            }
    }

    /** a key, 9 x 4 (Take ownership) */
    private static final String[] KEY = {".XX......", "X..XXXXXX", "X..X..X.X", ".XX......"};

    static void key(GuiGraphics g, int x, int y, int color) {
        for (int r = 0; r < KEY.length; r++) for (int c = 0; c < 9; c++) if (KEY[r].charAt(c) == 'X') g.fill(x + c, y + r, x + c + 1, y + r + 1, color);
    }

    /** a roster row's visibility (Hidden), 9 x 7: open, the astral eye's shape in one color (rim, iris in shade, pupil
     *  darker), or shut (a lid with lashes) */
    private static final String[] EYE_SHUT = {".........", ".........", "R.......R", ".RR...RR.", "...RRR...", "..R.R.R..", ".R..R..R."};

    static void seen(GuiGraphics g, int x, int y, boolean open, int color) {
        String[] art = open ? EYE : EYE_SHUT;
        for (int r = 0; r < EYE_H; r++)
            for (int c = 0; c < EYE_W; c++) {
                char ch = art[r].charAt(c);
                if (ch == '.') continue;
                int col = ch == 'R' ? color & 0xFFFFFF : dev.frosthaven.ranchercompanion.look.Palette.shade(color & 0xFFFFFF, ch == 'P' ? -.7 : -.45);
                g.fill(x + c, y + r, x + c + 1, y + r + 1, 0xFF000000 | col);
            }
    }

    /** an "i" glyph, 8 x 8 (a roster row's info) */
    private static final String[] INFO = {"...XX...", "...XX...", "........", "..XXX...", "...XX...", "...XX...", "...XX...", "..XXXX.."};

    public static void info(GuiGraphics g, int x, int y, int color) {
        for (int r = 0; r < 8; r++) for (int c = 0; c < 8; c++) if (INFO[r].charAt(c) == 'X') g.fill(x + c, y + r, x + c + 1, y + r + 1, color);
    }

    /** two people, 9 x 6 (the hatchery's permissions) */
    private static final String[] PEOPLE = {".XX...XX.", ".XX...XX.", ".........", "XXXX.XXXX", "XXXX.XXXX", "XXXX.XXXX"};

    public static void people(GuiGraphics g, int x, int y, int color) {
        for (int r = 0; r < PEOPLE.length; r++) for (int c = 0; c < 9; c++) if (PEOPLE[r].charAt(c) == 'X') g.fill(x + c, y + r, x + c + 1, y + r + 1, color);
    }

    /** text at three quarters size, cut to a width (the permissions window's scope and its All and None) */
    public static void small(GuiGraphics g, Font font, Component t, int x, int y, int w, int color) {
        g.pose().pushPose();
        g.pose().translate(x, y, 0);
        g.pose().scale(0.75f, 0.75f, 1);
        g.drawString(font, font.plainSubstrByWidth(t.getString(), (int) (w / 0.75f)), 0, 0, color, false);
        g.pose().popPose();
    }

    /** small text that shows it is cut: "..." at its end when it does not fit the width */
    public static void smallCut(GuiGraphics g, Font font, Component t, int x, int y, int w, int color) {
        String s = t.getString();
        int full = (int) (w / 0.75f);
        if (font.width(s) > full) s = font.plainSubstrByWidth(s, full - font.width("...")) + "...";
        small(g, font, Component.literal(s), x, y, w, color);
    }

    public static int smallWidth(Font font, Component t) { return Math.round(font.width(t) * 0.75f); }

    /** a check box, 9 x 9: a sunk square, its tick in green when on (gray when it does nothing now) */
    private static final String[] TICK = {"......X", ".....XX", "X...XX.", "XX.XX..", ".XXX...", "..X...."};

    public static void checkbox(GuiGraphics g, int x, int y, boolean on, boolean hover, boolean live) {
        g.fill(x, y, x + 9, y + 9, SUNK);
        g.renderOutline(x, y, 9, 9, hover ? THREAD : EDGE);
        if (on) for (int r = 0; r < 6; r++) for (int c = 0; c < 7; c++) if (TICK[r].charAt(c) == 'X') g.fill(x + 1 + c, y + 2 + r, x + 2 + c, y + 3 + r, live ? ON : DIM);
    }

    /** the 40 px tab sprite of drekki_sprites at any width: its left part, its middle again, its 3 px right edge; v picks
     *  the state row (0 normal, 12 on or open, 24 hover). The hatchery's tabs and both drop-downs (the hatchery picker,
     *  the drekki screen's view) */
    static void tabStrip(GuiGraphics g, ResourceLocation tex, int x, int y, int w, int v) {
        g.blit(tex, x, y, 0, v, Math.min(37, w - 3), 12);
        for (int dx = 37; dx < w - 3; dx += 34) g.blit(tex, x + dx, y, 3, v, Math.min(34, w - 3 - dx), 12);
        g.blit(tex, x + w - 3, y, 37, v, 3, 12);
    }

    /** a drop-down's caret, 5 x 3: pointing down while closed, up while open */
    static void caret(GuiGraphics g, int x, int y, boolean up, int color) {
        for (int r = 0; r < 3; r++) {
            int row = up ? 2 - r : r;
            g.fill(x + row, y + r, x + 5 - row, y + r + 1, color);
        }
    }

    /** the scroll bar of every list and long text (the roster's): the 6 x 15 knob over a 2 px track in the well's dark
     *  tone (the roster's track is in its texture). x is the knob's left edge. Its pointer rules: ScrollBar */
    static final int KNOB_W = ScrollBar.KNOB_W, KNOB_H = ScrollBar.KNOB_H, TRACK = 0xFF170E1B;

    /** the track under a knob at x, from top to bottom */
    static void scrollTrack(GuiGraphics g, int x, int top, int bottom) { g.fill(x + 2, top, x + 4, bottom, TRACK); }

    /** the knob of a list of size rows that shows rows of them from at, moving over h px from y; nothing when all show */
    static void scrollKnob(GuiGraphics g, int x, int y, int h, int size, int rows, int at) {
        if (size <= rows) return;
        g.blit(HatcheryScreen.SPR, x, ScrollBar.knobY(y, h, size, rows, at), 144, 220, KNOB_W, KNOB_H);
    }

    /** the knob of a list's bar, as it is now */
    static void scrollKnob(GuiGraphics g, ScrollBar.Bar b) { scrollKnob(g, b.x(), b.y(), b.h(), b.size().getAsInt(), b.rows(), b.at().getAsInt()); }

    /** a rarity color at about half strength toward the info well: a trait that is recharging */
    static int dim(int argb) {
        int r = (argb >> 16 & 255), gr = (argb >> 8 & 255), b = (argb & 255);
        return 0xFF000000 | (0x2a + (r - 0x2a) * 55 / 100) << 16 | (0x1a + (gr - 0x1a) * 55 / 100) << 8 | (0x33 + (b - 0x33) * 55 / 100);
    }

    /** a 5 x 8 gold hourglass: the trait is recharging */
    static void hourglass(GuiGraphics g, int x, int y) {
        int c = 0xFFE0A84A, s = 0xFFB87A2A;
        g.fill(x, y, x + 5, y + 1, c); g.fill(x, y + 7, x + 5, y + 8, c);
        g.fill(x + 1, y + 1, x + 4, y + 2, s); g.fill(x + 2, y + 2, x + 3, y + 3, s);
        g.fill(x + 2, y + 5, x + 3, y + 6, s); g.fill(x + 1, y + 6, x + 4, y + 7, s);
        g.fill(x + 2, y + 3, x + 3, y + 5, c);
    }

}
