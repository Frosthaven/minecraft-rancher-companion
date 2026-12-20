package dev.frosthaven.ranchercompanion.client.screen;

import dev.frosthaven.ranchercompanion.ranch.Access;
import java.util.List;
import java.util.function.Consumer;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;

/**
 * The permission tick grid (spec, Owner decides how far access goes: no word dumps): rows (players, or a follow mode's
 * tiers) by the six group columns. A row has a label, an optional scope button, a tick per group and a row All and None;
 * each column has a short head (the group's actions on hover) and a column All and None under it. The same grid is the
 * player list, the tier editor and the Drekki Stable tab's read-only view. Labels only: every explanation is hover text.
 */
public final class TickGrid {
    /** one row: its label, its scope's words (null: no scope column), its ticked groups (Access.Group bits), the groups
     *  it can never get (grayed, untickable: the open tier's Take out and Owner rights) */
    public record Row(Component label, Component scope, int bits, int locked) {
        public Row(Component label, Component scope, int bits) { this(label, scope, bits, 0); }
    }

    /** what a click hit: a row's tick (group), its All or None, its scope, or a column's All or None (row -1) */
    record Hit(int row, int kind, int group) {}
    static final int TICK = 0, ROW_ALL = 1, ROW_NONE = 2, SCOPE = 3, COL_ALL = 4, COL_NONE = 5;

    /* the name column holds a 16-character player name at full size (16 x 6 px); the scope box holds "Only Drekki
       Hatchery" (a stable's own name) at three quarters size, longer hatchery names end in "..."; the six columns share
       SPAN with even gaps between their heads; W fits a 1280-wide game at GUI scale 3 (426) */
    static final int ROW = 13, NAME_X = 6, NAME_W = 96, SCOPE_X = NAME_X + NAME_W + 4, SCOPE_W = 86, TICK_X = SCOPE_X + SCOPE_W + 4, SPAN = 180;
    static final int ALL_X = TICK_X + SPAN + 3, NONE_X = ALL_X + 16, W = NONE_X + 28;  /* None, then the scroll bar, then the edge */
    /** the grid's height for this many rows: heads, rows, the column All and None */
    static int height(int rows) { return 12 + rows * ROW + 24; }

    private final boolean editable;
    /** the words a row's All and None and a column's All and None name ("for every player", "for every tier") */
    private final String colKey;

    TickGrid(boolean editable, String colKey) { this.editable = editable; this.colKey = colKey; }

    private static String key(Access.Group g) { return g.name().toLowerCase(java.util.Locale.ROOT); }
    static Component head(Access.Group g) { return Component.translatable("screen.rancher_companion.access." + key(g) + ".short"); }
    static List<Component> groupTip(Access.Group g) {
        return List.of(Component.translatable("screen.rancher_companion.access." + key(g)).withStyle(ChatFormatting.WHITE),
            Component.translatable("screen.rancher_companion.access." + key(g) + ".tip").withStyle(ChatFormatting.GRAY));
    }

    /**
     * The columns' left edges from TICK_X (one per group and one more: the last is the right edge): each column is its head's width plus one
     * gap, the gap the same for all, so the heads stand evenly apart and each tick sits under its head's middle.
     */
    private static int[] edges() {
        Font font = net.minecraft.client.Minecraft.getInstance().font;
        Access.Group[] gs = Access.Group.values();
        int sum = 0;
        int[] w = new int[gs.length];
        for (Access.Group g : gs) { w[g.ordinal()] = Art.smallWidth(font, head(g)); sum += w[g.ordinal()]; }
        float gap = Math.max(4, (SPAN - sum) / (float) gs.length), at = 0;
        int[] e = new int[gs.length + 1];
        for (int i = 0; i < gs.length; i++) { e[i] = Math.round(at); at += w[i] + gap; }
        e[gs.length] = Math.round(at);
        return e;
    }
    private static int colX(int x, int g) { return x + TICK_X + edges()[g]; }
    private static int colW(int g) { int[] e = edges(); return e[g + 1] - e[g]; }
    private static int tickX(int x, int g) { return colX(x, g) + (colW(g) - 9) / 2; }
    private static int rowY(int y, int i) { return y + 12 + i * ROW; }
    private static int footY(int y, int shown, int k) { return y + 12 + shown * ROW + 2 + k * 11; }

    /** heads at y, then up to `shown` rows from `first`, then the column All and None; tips go to tip */
    void render(GuiGraphics g, Font font, int x, int y, Component nameHead, Component scopeHead, List<Row> rows, int first, int shown, int mx, int my, Consumer<List<Component>> tip) {
        g.drawString(font, nameHead, x + NAME_X + 2, y, Art.DIM, false);
        if (scopeHead != null) g.drawString(font, scopeHead, x + SCOPE_X + 2, y, Art.DIM, false);
        for (Access.Group gr : Access.Group.values()) {
            Component l = head(gr);
            int cx = colX(x, gr.ordinal()), cw = colW(gr.ordinal()), lw = Art.smallWidth(font, l);
            boolean hover = Art.in(mx, my, cx, y - 1, cw, 9);
            Art.small(g, font, l, cx + (cw - lw) / 2, y + 1, cw, hover ? Art.THREAD : Art.DIM);
            if (hover) tip.accept(groupTip(gr));
        }
        for (int i = 0; i < shown && i + first < rows.size(); i++) row(g, font, x, rowY(y, i), rows.get(i + first), mx, my, tip);
        if (!editable) return;
        for (Access.Group a : Access.Group.values()) for (int k = 0; k < 2; k++) {
            String w = k == 0 ? "all" : "none";
            int ww = Art.smallWidth(font, Component.translatable("screen.rancher_companion.perms." + w));
            word(g, font, w, colX(x, a.ordinal()) + (colW(a.ordinal()) - ww) / 2, footY(y, shown, k) + 2, mx, my, tip,
                Component.translatable("screen.rancher_companion.perms." + w + "_col." + colKey, Component.translatable("screen.rancher_companion.access." + key(a))));
        }
    }

    private void row(GuiGraphics g, Font font, int x, int ry, Row r, int mx, int my, Consumer<List<Component>> tip) {
        if (editable && Art.in(mx, my, x + 4, ry - 1, W - 8, ROW)) g.fill(x + 4, ry - 1, x + W - 4, ry + ROW - 1, Art.HOVER);
        int nameW = (r.scope() != null ? SCOPE_X : TICK_X) - NAME_X - 4;  /* NAME_W with a scope: a 16-character name whole */
        g.drawString(font, font.plainSubstrByWidth(r.label().getString(), nameW), x + NAME_X + 2, ry + 2, Art.THREAD, false);
        if (font.width(r.label()) > nameW && Art.in(mx, my, x + NAME_X, ry, nameW, ROW - 2)) tip.accept(List.of(r.label()));
        if (r.scope() != null) {
            boolean hs = editable && Art.in(mx, my, x + SCOPE_X, ry, SCOPE_W, ROW - 2);
            g.fill(x + SCOPE_X, ry, x + SCOPE_X + SCOPE_W, ry + ROW - 2, Art.SUNK);
            g.renderOutline(x + SCOPE_X, ry, SCOPE_W, ROW - 2, hs ? Art.THREAD : Art.EDGE);
            Art.smallCut(g, font, r.scope(), x + SCOPE_X + 3, ry + 3, SCOPE_W - 6, Art.GLOW);  /* only "Only <a long hatchery name>" is cut: "..." and the whole on hover */
            if (hs) tip.accept(List.of(r.scope(), Component.translatable("screen.rancher_companion.perms.scope.tip").withStyle(ChatFormatting.GRAY)));
        }
        for (Access.Group a : Access.Group.values()) {
            int cx = tickX(x, a.ordinal());
            boolean hover = Art.in(mx, my, cx, ry, 10, 10), locked = (r.locked() & a.bit) != 0;
            Art.checkbox(g, cx, ry + 1, (r.bits() & a.bit) != 0, hover && editable && !locked, editable && !locked);
            if (locked) g.fill(cx + 1, ry + 2, cx + 8, ry + 9, 0xFF5A5048);  /* filled gray: never for this row */
            if (hover) tip.accept(locked ? List.of(Component.translatable("screen.rancher_companion.access." + key(a)).withStyle(ChatFormatting.WHITE),
                Component.translatable("screen.rancher_companion.perms.open_locked").withStyle(ChatFormatting.GRAY)) : groupTip(a));
        }
        if (!editable) return;
        word(g, font, "all", x + ALL_X, ry + 3, mx, my, tip, Component.translatable("screen.rancher_companion.perms.all_row", r.label()));
        word(g, font, "none", x + NONE_X, ry + 3, mx, my, tip, Component.translatable("screen.rancher_companion.perms.none_row", r.label()));
    }

    private static void word(GuiGraphics g, Font font, String key, int wx, int wy, int mx, int my, Consumer<List<Component>> tip, Component tipText) {
        Component t = Component.translatable("screen.rancher_companion.perms." + key);
        boolean hover = Art.in(mx, my, wx - 1, wy - 2, Art.smallWidth(font, t) + 2, 9);
        Art.small(g, font, t, wx, wy, 18, hover ? Art.GLOW : Art.DIM);
        if (hover) tip.accept(List.of(tipText));
    }

    /** what a click at (mx, my) hit, or null */
    Hit click(int x, int y, List<Row> rows, int first, int shown, double mx, double my) {
        if (!editable) return null;
        for (int i = 0; i < shown && i + first < rows.size(); i++) {
            int ry = rowY(y, i);
            if (rows.get(i + first).scope() != null && Art.in(mx, my, x + SCOPE_X, ry, SCOPE_W, ROW - 2)) return new Hit(i + first, SCOPE, -1);
            for (Access.Group a : Access.Group.values()) if (Art.in(mx, my, tickX(x, a.ordinal()), ry, 10, 10))
                return (rows.get(i + first).locked() & a.bit) != 0 ? null : new Hit(i + first, TICK, a.ordinal());
            if (Art.in(mx, my, x + ALL_X - 1, ry, NONE_X - ALL_X, ROW - 2)) return new Hit(i + first, ROW_ALL, -1);
            if (Art.in(mx, my, x + NONE_X - 1, ry, W - 7 - NONE_X, ROW - 2)) return new Hit(i + first, ROW_NONE, -1);  /* ends before the scroll bar's click area */
        }
        for (Access.Group a : Access.Group.values()) {
            if (Art.in(mx, my, colX(x, a.ordinal()), footY(y, shown, 0), colW(a.ordinal()), 10)) return new Hit(-1, COL_ALL, a.ordinal());
            if (Art.in(mx, my, colX(x, a.ordinal()), footY(y, shown, 1), colW(a.ordinal()), 10)) return new Hit(-1, COL_NONE, a.ordinal());
        }
        return null;
    }

    /** a row's bits after a hit on it (TICK, ROW_ALL, ROW_NONE) or on its column (COL_ALL, COL_NONE) */
    static int apply(Hit h, int bits) {
        int b = h.group() >= 0 ? Access.Group.values()[h.group()].bit : 0;
        return switch (h.kind()) {
            case TICK -> bits ^ b;
            case ROW_ALL -> Access.Group.ALL_BITS;
            case ROW_NONE -> 0;
            case COL_ALL -> bits | b;
            case COL_NONE -> bits & ~b;
            default -> bits;
        };
    }

    /**
     * The read-only compact grid (the Drekki Stable's hut tab: a BlockUI tab is 164 wide): the same rows and six columns,
     * the heads staggered in two lines so each short word fits in the permissions window's head color, the row labels in
     * the given color (MineColonies' paper). The
     * heads and ticks show what they cover on hover. Height: 20 + rows * 12.
     */
    public static void renderCompact(GuiGraphics g, Font font, int x, int y, int w, List<Row> rows, int mx, int my, int text, Consumer<List<Component>> tip) {
        int label = compactLabel(font, rows), col = (w - label) / Access.Group.values().length;
        for (Access.Group gr : Access.Group.values()) {
            Component l = head(gr);
            int cx = x + label + gr.ordinal() * col, lw = Art.smallWidth(font, l), hy = y + (gr.ordinal() % 2) * 8;
            int hx = Math.max(x + label, Math.min(cx + (col - lw) / 2, x + w - lw - 2));  /* inside the pane: the last head off the edge */
            Art.small(g, font, l, hx, hy, lw + 2, Art.DIM);  /* the permissions window's head color (0x555555 was faint) */
            if (Art.in(mx, my, cx, y, col, 18)) tip.accept(groupTip(gr));
        }
        for (int i = 0; i < rows.size(); i++) {
            int ry = y + 20 + i * 12;
            Art.small(g, font, rows.get(i).label(), x, ry + 2, label - 2, text);
            for (Access.Group a : Access.Group.values()) {
                int cx = x + label + a.ordinal() * col + (col - 9) / 2;
                boolean locked = (rows.get(i).locked() & a.bit) != 0;
                Art.checkbox(g, cx, ry, (rows.get(i).bits() & a.bit) != 0, false, !locked);
                if (locked) g.fill(cx + 1, ry + 1, cx + 8, ry + 8, 0xFF5A5048);  /* never for this row, as in the window */
                if (Art.in(mx, my, cx, ry, 10, 10)) tip.accept(locked ? List.of(Component.translatable("screen.rancher_companion.access." + key(a)).withStyle(ChatFormatting.WHITE),
                    Component.translatable("screen.rancher_companion.perms.open_locked").withStyle(ChatFormatting.GRAY)) : groupTip(a));
            }
        }
    }

    /** the compact grid's row names' column: as wide as the widest name (no cut "Everyone else"), 40 to 70 */
    private static int compactLabel(Font font, List<Row> rows) {
        int label = 0;
        for (Row r : rows) label = Math.max(label, Art.smallWidth(font, r.label()) + 4);
        return Math.min(70, Math.max(40, label));
    }

    /** the self test's spot in the compact grid (from its x, y, width): group g's head (row -1), or row i's tick */
    public static int[] compactSpot(Font font, int w, List<Row> rows, int i, int g) {
        int label = compactLabel(font, rows), col = (w - label) / Access.Group.values().length;
        if (i < 0) {
            int lw = Art.smallWidth(font, head(Access.Group.values()[g])), hx = Math.max(label, Math.min(label + g * col + (col - lw) / 2, w - lw - 2));
            return new int[]{hx + lw / 2, (g % 2) * 8 + 3};
        }
        return new int[]{label + g * col + (col - 9) / 2 + 4, 20 + i * 12 + 4};
    }

    /** the self test's spot of row i's tick for group g, and a column's All or None */
    static int[] tickSpot(int x, int y, int i, int g) { return new int[]{tickX(x, g) + 4, rowY(y, i) + 5}; }
    static int[] scopeSpot(int x, int y, int i) { return new int[]{x + SCOPE_X + 10, rowY(y, i) + 5}; }
    static int[] columnSpot(int x, int y, int shown, int g, boolean all) { return new int[]{colX(x, g) + colW(g) / 2, footY(y, shown, all ? 0 : 1) + 3}; }
    /** the self test's spot of group g's head */
    static int[] headSpot(int x, int y, int g) { return new int[]{colX(x, g) + colW(g) / 2, y + 3}; }
}
