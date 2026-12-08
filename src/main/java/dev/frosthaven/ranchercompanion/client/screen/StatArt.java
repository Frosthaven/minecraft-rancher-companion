package dev.frosthaven.ranchercompanion.client.screen;

import dev.frosthaven.ranchercompanion.life.Ranks;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;

/**
 * The drekki stat ranks as every screen draws them (spec, Drekki stats): each stat's 8 x 8 icon, the rank letters in
 * their colors (the trait rarity ladder: D grey, C green, B blue, A purple, S orange) and the hover lines. No numbers.
 */
public final class StatArt {
    private StatArt() {}

    /** D the dullest to S the richest: grey, then Trait.Rarity's uncommon, rare, epic and legendary */
    public static final int[] COLOR = {0xFFA0A0A0, 0xFF5FD17A, 0xFF5AA9FF, 0xFFC77DFF, 0xFFFF9D3C};
    /** the rank-in-words line: dimmer than the description, still readable on a tooltip */
    private static final int WORD_DIM = 0x8C8C8C;
    private static final String[] WORD = {"weak", "below", "average", "strong", "exceptional"};

    private static final String[][] ICON = {
        {"XXXXXXXX", "XXXXXXXX", ".XX..XX.", ".XX..XX.", "..X..X..", "..X..X..", "........", "........"},  /* Power: fangs */
        {"X...X...", ".X...X..", "..X...X.", "...X...X", "..X...X.", ".X...X..", "X...X...", "........"},  /* Speed: chevrons */
        {".XX.XX..", "XXXXXXX.", "XXXXXXX.", "XXXXXXX.", ".XXXXX..", "..XXX...", "...X....", "........"},  /* Toughness: a heart */
        {"....XXX.", "...XXXXX", "...XXXXX", "...XXXXX", "..XXXX..", ".XX.....", "XX......", "X......."}}; /* Stamina: a drumstick */

    public static void icon(GuiGraphics g, Ranks.Stat s, int x, int y, int color) {
        String[] rows = ICON[s.ordinal()];
        for (int r = 0; r < rows.length; r++) for (int c = 0; c < 8; c++) if (rows[r].charAt(c) == 'X') g.fill(x + c, y + r, x + c + 1, y + r + 1, color);
    }

    /** a stat tonic's stat on the pairing tab: the letter's cell tinted and framed in green (Greater) or red (Lesser), its
     *  arrow inside at the right; drawn over the letter at x, y */
    static void marked(GuiGraphics g, int x, int y, boolean up) {
        int c = up ? 0xFF60E060 : 0xFFE05050;
        g.fill(x - 2, y - 2, x + 9, y + 9, (c & 0xFFFFFF) | 0x40000000);
        g.renderOutline(x - 2, y - 2, 11, 11, c);
        arrow(g, x + 5, y - 1, up);
    }

    /** a stat tonic's mark, 3 x 4 beside a letter: up (green) for Greater, down (red) for Lesser, as on the tonic's bottle */
    static void arrow(GuiGraphics g, int x, int y, boolean up) {
        String[] rows = up ? new String[]{".a.", "aaa", ".a.", ".a."} : new String[]{".a.", ".a.", "aaa", ".a."};
        int c = up ? 0xFF60E060 : 0xFFE05050;
        for (int r = 0; r < 4; r++) for (int k = 0; k < 3; k++) if (rows[r].charAt(k) == 'a') g.fill(x + k, y + 2 + r, x + k + 1, y + 3 + r, c);
    }

    public static String letter(int rank) { return String.valueOf(Ranks.LETTERS.charAt(rank)); }

    public static Component name(Ranks.Stat s) { return Component.translatable("stat.rancher_companion." + s.name().toLowerCase(java.util.Locale.ROOT)); }

    /** a rank letter at a scale (1 the font's own size), its top left at x, y */
    public static void letter(GuiGraphics g, Font font, int rank, float x, float y, float scale) {
        g.pose().pushPose();
        g.pose().translate(x, y, 0);
        g.pose().scale(scale, scale, 1);
        g.drawString(font, letter(rank), 0, 0, COLOR[rank], true);
        g.pose().popPose();
    }

    /** a stat's hover: its name and rank in the rank's color, what it changes, the rank in words (dim) */
    public static List<Component> tip(Ranks.Stat s, int rank) {
        String k = "stat.rancher_companion." + s.name().toLowerCase(java.util.Locale.ROOT);
        return List.of(Component.translatable("stat.rancher_companion.title", name(s), letter(rank)).withStyle(st -> st.withColor(COLOR[rank] & 0xFFFFFF)),
            Component.translatable(k + ".desc").withStyle(ChatFormatting.GRAY),
            Component.translatable("stat.rancher_companion.rank." + WORD[rank]).withStyle(st -> st.withColor(WORD_DIM)));
    }

    /** a cell's hover in a list (the roster): the stat's name and rank only */
    public static List<Component> cellTip(Ranks.Stat s, int rank) {
        return List.of(Component.translatable("stat.rancher_companion.title", name(s), letter(rank)).withStyle(st -> st.withColor(COLOR[rank] & 0xFFFFFF)));
    }

    /** four small letters in stat order, STRIP_STEP apart, from x; the stat under the mouse (or -1) */
    public static int strip(GuiGraphics g, Font font, int[] ranks, int x, int y, int mx, int my) { return strip(g, font, ranks, x, y, STRIP_STEP, mx, my); }

    public static int strip(GuiGraphics g, Font font, int[] ranks, int x, int y, int step, int mx, int my) { return strip(g, font, ranks, x, y, step, mx, my, false); }

    /** the same, with the text shadow (on MineColonies' light paper) */
    public static int strip(GuiGraphics g, Font font, int[] ranks, int x, int y, int step, int mx, int my, boolean shadow) {
        int over = -1;
        for (int i = 0; i < Ranks.COUNT; i++) {
            int cx = x + i * step;
            g.drawString(font, letter(ranks[i]), cx, y, COLOR[ranks[i]], shadow);
            if (Art.in(mx, my, cx - 1, y - 1, step, 10)) over = i;
        }
        return over;
    }

    /** the last RowRanks the server sent (the roster's and the pairing tab's letters) */
    private static dev.frosthaven.ranchercompanion.net.RowRanks rows;

    public static void rows(dev.frosthaven.ranchercompanion.net.RowRanks m) { rows = m; }

    /** a roster row's ranks at this hatchery screen, or null (an older server, or none sent) */
    public static int[] rowRanks(net.minecraft.core.BlockPos pos, java.util.UUID id) { return rows != null && rows.pos().equals(pos) ? rows.of(id) : null; }

    /** a roster row's drekki carries rare blood */
    /** a hut row's rare blood (RowRanks.sendIds): a BloodStar kind */
    public static int rowBloodState(net.minecraft.core.BlockPos pos, java.util.UUID id) { return rows != null && rows.pos().equals(pos) ? rows.bloodState(id) : BloodStar.NONE; }

    /** the id of the i-th row sent for this hut (the Stable tab's rows come in the same order), or null */
    public static java.util.UUID rowId(net.minecraft.core.BlockPos pos, int i) { return rows != null && rows.pos().equals(pos) && i < rows.rows().size() ? rows.rows().get(i).id() : null; }

    /** the server sent a row for this drekki here (with or without ranks) */
    public static boolean hasRow(net.minecraft.core.BlockPos pos, java.util.UUID id) { return rows != null && rows.pos().equals(pos) && rows.rows().stream().anyMatch(r -> r.id().equals(id)); }

    public static boolean rowBlood(net.minecraft.core.BlockPos pos, java.util.UUID id) { return rows != null && rows.pos().equals(pos) && rows.blood(id); }



    public static final int STRIP_STEP = 7, STRIP_W = STRIP_STEP * Ranks.COUNT;
}
