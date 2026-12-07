package dev.frosthaven.ranchercompanion.client.screen;

import dev.frosthaven.ranchercompanion.net.GrantEdit;
import dev.frosthaven.ranchercompanion.ranch.Access;
import dev.frosthaven.ranchercompanion.ranch.AccessModes;
import dev.frosthaven.ranchercompanion.ranch.Grant;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * The hatchery's permissions window (spec, Permissions: Part 1; Permission modes per hatchery), over the hatchery
 * screen, its owner's only. At the top the hatchery's mode: Manual, Follow colony permissions (offered inside a
 * MineColonies colony) or Follow chunk permissions (offered on a chunk claimed by the owner's FTB team); a click moves
 * to the next offered mode, a Drekki Stable's is fixed. In Manual: the players the owner added, each with a scope (All
 * my hatcheries, This hatchery, No hatchery; a click moves to the next) and a tick per action group under the group's
 * full name, an All and a None per player row and per group column (the same small words). In a follow mode: the
 * mapping in place of the list. Add player asks for a name; Done, Escape or a click outside closes it. Each click goes to
 * the server at once (GrantEdit) and shows at once; GrantSync and HatcheryModes follow.
 */
final class PermissionsWindow {
    /** the owner's list as the server last sent it (GrantSync, client only) */
    static List<Grant> given = List.of();

    /** the header button beside the picker: its size */
    static final int BUTTON = 12;
    static final int W = 294, ROW = 13, ROWS = 5;
    private static final int NAME_X = 6, SCOPE_X = 60, SCOPE_W = 72, TICK_X = 136, COL = 31, ALL_X = 262, NONE_X = 276, MODE_Y = 18, HEAD_Y = 35, LIST_Y = 47;
    private static final int ADD_W = 70, BW = 60, MODE_X = 70;

    private final HatcheryScreen s;
    final int x, y, h;
    private int scroll;

    PermissionsWindow(HatcheryScreen s) {
        this.s = s;
        x = s.getGuiLeft() + (dev.frosthaven.ranchercompanion.block.HatcheryMenu.W - W) / 2;
        y = s.getGuiTop() + 8;
        h = LIST_Y + ROWS * ROW + 2 * 11 + 22 + 26;  /* the list, the column All and None, the owner-only note (two lines), the buttons */
    }

    private List<Grant> rows() { return given; }
    private int rowY(int i) { return y + LIST_Y + i * ROW; }
    private int footY(int k) { return y + LIST_Y + ROWS * ROW + 2 + k * 11; }
    /** column g's left edge; its tick box sits in its middle */
    private int colX(int g) { return x + TICK_X + g * COL; }
    private int tickX(int g) { return colX(g) + (COL - 9) / 2; }
    private int btnY() { return y + h - 22; }
    private int addX() { return x + 8; }
    private int doneX() { return x + W - BW - 8; }
    private int modeW() { return W - MODE_X - 8; }

    /** the mode the server says this hatchery is in, and what it offers (Manual only before the server answers) */
    private int mode() { var m = s.modesHere(); return m == null ? AccessModes.MANUAL : m.mode(); }
    private int offered() { var m = s.modesHere(); return m == null ? 1 : m.offered(); }
    private boolean fixed() { var m = s.modesHere(); return m != null && m.fixed(); }
    private boolean manual() { return mode() == AccessModes.MANUAL; }

    /** the self test's spots: row i's tick for group g, its scope button, the mode box, a column's All or None */
    int[] tickSpot(int i, int g) { return new int[]{tickX(g) + 4, rowY(i - scroll) + 5}; }
    int[] scopeSpot(int i) { return new int[]{x + SCOPE_X + 10, rowY(i - scroll) + 5}; }
    int[] modeSpot() { return new int[]{x + MODE_X + 10, y + MODE_Y + 5}; }
    int[] columnSpot(int g, boolean all) { return new int[]{colX(g) + COL / 2, footY(all ? 0 : 1) + 3}; }
    int[] buttonSpot(boolean add) { return add ? new int[]{addX() + 5, btnY() + 5} : new int[]{doneX() + 5, btnY() + 5}; }

    private static String key(Access.Group g) { return g.name().toLowerCase(java.util.Locale.ROOT); }
    private static Component group(Access.Group g) { return Component.translatable("screen.rancher_companion.access." + key(g)); }
    private static List<Component> groupTip(Access.Group g) {
        return List.of(group(g).copy().withStyle(ChatFormatting.WHITE), Component.translatable("screen.rancher_companion.access." + key(g) + ".tip").withStyle(ChatFormatting.GRAY));
    }

    private Component scopeLabel(Grant gr) {
        return switch (gr.scope) {
            case Grant.ALL -> Component.translatable("screen.rancher_companion.perms.scope.all");
            case Grant.THIS -> gr.hatchery != null && gr.hatchery.equals(s.access.here()) ? Component.translatable("screen.rancher_companion.perms.scope.this")
                : Component.translatable("screen.rancher_companion.perms.scope.other", gr.hatcheryName);
            default -> Component.translatable("screen.rancher_companion.perms.scope.none");
        };
    }

    void render(GuiGraphics g, int mx, int my) {
        Font font = Minecraft.getInstance().font;
        g.pose().pushPose();
        g.pose().translate(0, 0, 500);  /* over the picker list and the slots' items */
        g.fill(0, 0, g.guiWidth(), g.guiHeight(), 0x90100a12);
        g.fill(x, y, x + W, y + h, Art.PANEL);
        g.renderOutline(x, y, W, h, Art.EDGE);
        g.drawString(font, Component.translatable("screen.rancher_companion.perms"), x + 8, y + 7, Art.THREAD, false);
        modeBox(g, font, mx, my);
        if (manual()) list(g, font, mx, my); else mapping(g, font);
        var note = font.split(Component.translatable("screen.rancher_companion.perms.owner_only"), W - 16);
        for (int i = 0; i < Math.min(2, note.size()); i++) g.drawString(font, note.get(i), x + 8, footY(2) + 1 + i * 10, Art.DIM, false);
        boolean hd = Art.in(mx, my, doneX(), btnY(), BW, Art.BTN_H);
        if (manual()) {
            boolean ha = Art.in(mx, my, addX(), btnY(), ADD_W, Art.BTN_H);
            Art.button(g, HatcheryScreen.SPR, font, addX(), btnY(), ADD_W, ha ? Art.Btn.HOVER : Art.Btn.NORMAL, Component.translatable("screen.rancher_companion.perms.add"));
            if (ha) s.tip = List.of(Component.translatable("screen.rancher_companion.perms.pruned").withStyle(ChatFormatting.GRAY));
        }
        Art.button(g, HatcheryScreen.SPR, font, doneX(), btnY(), BW, hd ? Art.Btn.HOVER : Art.Btn.NORMAL, Component.translatable("screen.rancher_companion.name.done"));
        g.pose().popPose();
    }

    /** "Mode" and the mode's box: a click moves to the next offered mode; gray when nothing else is offered or fixed */
    private void modeBox(GuiGraphics g, Font font, int mx, int my) {
        g.drawString(font, Component.translatable("screen.rancher_companion.perms.mode"), x + 8, y + MODE_Y + 2, Art.DIM, false);
        boolean live = !fixed() && Integer.bitCount(offered()) > 1;
        boolean hover = Art.in(mx, my, x + MODE_X, y + MODE_Y, modeW(), ROW - 2);
        g.fill(x + MODE_X, y + MODE_Y, x + MODE_X + modeW(), y + MODE_Y + ROW - 2, Art.SUNK);
        g.renderOutline(x + MODE_X, y + MODE_Y, modeW(), ROW - 2, hover && live ? Art.THREAD : Art.EDGE);
        Component label = Component.translatable("screen.rancher_companion.perms.mode." + mode());
        if (fixed()) label = Component.translatable("screen.rancher_companion.perms.mode.fixed", label);
        Art.small(g, font, label, x + MODE_X + 3, y + MODE_Y + 3, modeW() - 6, live ? Art.GLOW : Art.DIM);
        if (hover) s.tip = List.of(label, Component.translatable(fixed() ? "screen.rancher_companion.perms.mode.fixed_tip"
            : live ? "screen.rancher_companion.perms.mode.tip" : "screen.rancher_companion.perms.mode.only_manual").withStyle(ChatFormatting.GRAY));
    }

    /** a follow mode: who gets what, in place of the player list */
    private void mapping(GuiGraphics g, Font font) {
        String m = "screen.rancher_companion.perms.map." + mode();
        int ly = y + HEAD_Y;
        for (String k : new String[]{".all", ".care", ".none"}) {
            for (var line : font.split(Component.translatable(m + k), W - 16)) { g.drawString(font, line, x + 8, ly, Art.THREAD, false); ly += 10; }
            ly += 3;
        }
        String last = fixed() ? "screen.rancher_companion.perms.map.fixed" : "screen.rancher_companion.perms.map.grants";
        for (var line : font.split(Component.translatable(last), W - 16)) { g.drawString(font, line, x + 8, ly, Art.DIM, false); ly += 10; }
    }

    /** Manual: the column heads, the players' rows and the column All and None */
    private void list(GuiGraphics g, Font font, int mx, int my) {
        g.drawString(font, Component.translatable("screen.rancher_companion.perms.player"), x + NAME_X + 2, y + HEAD_Y, Art.DIM, false);
        g.drawString(font, Component.translatable("screen.rancher_companion.perms.scope"), x + SCOPE_X + 2, y + HEAD_Y, Art.DIM, false);
        for (Access.Group gr : Access.Group.values()) {  /* each column's full name, its actions on hover */
            Component l = group(gr);
            int cx = colX(gr.ordinal()), lw = Art.smallWidth(font, l);
            boolean hover = Art.in(mx, my, cx, y + HEAD_Y - 1, COL, 9);
            Art.small(g, font, l, cx + (COL - lw) / 2, y + HEAD_Y + 1, COL, hover ? Art.THREAD : Art.DIM);
            if (hover) s.tip = groupTip(gr);
        }
        List<Grant> rows = rows();
        if (rows.isEmpty()) g.drawString(font, Component.translatable("screen.rancher_companion.perms.empty"), x + 8, rowY(0) + 2, Art.DIM, false);
        for (int i = 0; i < ROWS && i + scroll < rows.size(); i++) row(g, font, rows.get(i + scroll), rowY(i), mx, my);
        if (rows.size() > ROWS) {
            int track = ROWS * ROW - 15;
            g.blit(HatcheryScreen.SPR, x + W - 7, rowY(0) + track * scroll / (rows.size() - ROWS), 144, 220, 6, 15);
        }
        /* a column's All and None: the same small words as a row's, under each group (All above None) */
        Art.small(g, font, Component.translatable("screen.rancher_companion.perms.every"), x + SCOPE_X + 2, footY(0) + 2, SCOPE_W, Art.DIM);
        for (Access.Group a : Access.Group.values()) for (int k = 0; k < 2; k++) {
            String key = k == 0 ? "all" : "none";
            int ww = Art.smallWidth(font, Component.translatable("screen.rancher_companion.perms." + key));
            word(g, font, key, colX(a.ordinal()) + (COL - ww) / 2, footY(k) + 2, mx, my,
                Component.translatable("screen.rancher_companion.perms." + key + "_col", group(a)));
        }
    }

    /** a player's row: name, scope button, a tick per group, All and None */
    private void row(GuiGraphics g, Font font, Grant gr, int ry, int mx, int my) {
        if (Art.in(mx, my, x + 4, ry - 1, W - 8, ROW)) g.fill(x + 4, ry - 1, x + W - 4, ry + ROW - 1, Art.HOVER);
        g.drawString(font, font.plainSubstrByWidth(gr.name, SCOPE_X - NAME_X - 4), x + NAME_X + 2, ry + 2, Art.THREAD, false);
        boolean hs = Art.in(mx, my, x + SCOPE_X, ry, SCOPE_W, ROW - 2);
        g.fill(x + SCOPE_X, ry, x + SCOPE_X + SCOPE_W, ry + ROW - 2, Art.SUNK);
        g.renderOutline(x + SCOPE_X, ry, SCOPE_W, ROW - 2, hs ? Art.THREAD : Art.EDGE);
        Component scope = scopeLabel(gr);
        Art.small(g, font, scope, x + SCOPE_X + 3, ry + 3, SCOPE_W - 6, gr.scope == Grant.NONE ? Art.DIM : Art.GLOW);
        if (hs) s.tip = List.of(scope, Component.translatable("screen.rancher_companion.perms.scope.tip").withStyle(ChatFormatting.GRAY));
        for (Access.Group a : Access.Group.values()) {
            int cx = tickX(a.ordinal());
            boolean hover = Art.in(mx, my, cx, ry, 10, 10);
            Art.checkbox(g, cx, ry + 1, (gr.groups & a.bit) != 0, hover, true);
            if (hover) s.tip = groupTip(a);
        }
        word(g, font, "all", x + ALL_X, ry + 3, mx, my, Component.translatable("screen.rancher_companion.perms.all_row", gr.name));
        word(g, font, "none", x + NONE_X, ry + 3, mx, my, Component.translatable("screen.rancher_companion.perms.none_row", gr.name));
    }

    private void word(GuiGraphics g, Font font, String key, int wx, int wy, int mx, int my, Component tip) {
        Component t = Component.translatable("screen.rancher_companion.perms." + key);
        boolean hover = Art.in(mx, my, wx - 1, wy - 2, Art.smallWidth(font, t) + 2, 9);
        Art.small(g, font, t, wx, wy, 18, hover ? Art.GLOW : Art.DIM);
        if (hover) s.tip = List.of(tip);
    }

    // ---- input ----

    private void send(int op, Grant gr, String text, int value) {
        PacketDistributor.sendToServer(new GrantEdit(s.view.pos(), op, gr == null ? null : gr.who, text, value));
        HatcheryScreen.click();
    }

    private void setGroups(Grant gr, int bits) { gr.groups = bits; send(GrantEdit.GROUPS, gr, "", bits); }

    /** the next offered mode after the current one */
    private int nextMode() {
        int bits = offered();
        for (int k = 1; k <= AccessModes.COUNT; k++) { int id = (mode() + k) % AccessModes.COUNT; if ((bits & 1 << id) != 0) return id; }
        return mode();
    }

    /** a click: the mode, a scope, a tick, an All or None; Add player opens the name popup; Done or outside closes it (true) */
    boolean click(double mx, double my) {
        if (Art.in(mx, my, x + MODE_X, y + MODE_Y, modeW(), ROW - 2)) {
            if (!fixed() && nextMode() != mode()) send(GrantEdit.MODE, null, "", nextMode());
            return false;
        }
        if (manual() && listClick(mx, my)) return false;
        if (manual() && Art.in(mx, my, addX(), btnY(), ADD_W, Art.BTN_H)) {
            s.name("add_player", Component.translatable("screen.rancher_companion.perms.add_title"), Component.empty(), false, t -> send(GrantEdit.ADD, null, t, 0));
            return false;
        }
        return Art.in(mx, my, doneX(), btnY(), BW, Art.BTN_H) || !Art.in(mx, my, x, y, W, h);
    }

    /** a click in Manual's list: true when it hit something */
    private boolean listClick(double mx, double my) {
        List<Grant> rows = rows();
        for (int i = 0; i < ROWS && i + scroll < rows.size(); i++) {
            Grant gr = rows.get(i + scroll);
            int ry = rowY(i);
            if (Art.in(mx, my, x + SCOPE_X, ry, SCOPE_W, ROW - 2)) {
                int next = Grant.next(gr.scope);
                gr.scope = next; gr.hatchery = next == Grant.THIS ? s.access.here() : null;
                send(GrantEdit.SCOPE, gr, "", next);
                return true;
            }
            for (Access.Group a : Access.Group.values())
                if (Art.in(mx, my, tickX(a.ordinal()), ry, 10, 10)) { setGroups(gr, gr.groups ^ a.bit); return true; }
            if (Art.in(mx, my, x + ALL_X - 1, ry, NONE_X - ALL_X, ROW - 2)) { setGroups(gr, Access.Group.ALL_BITS); return true; }
            if (Art.in(mx, my, x + NONE_X - 1, ry, W - 4 - NONE_X, ROW - 2)) { setGroups(gr, 0); return true; }
        }
        for (Access.Group a : Access.Group.values()) {
            boolean all = Art.in(mx, my, colX(a.ordinal()), footY(0), COL, 10), none = Art.in(mx, my, colX(a.ordinal()), footY(1), COL, 10);
            if (!all && !none) continue;
            for (Grant gr : new ArrayList<>(rows)) setGroups(gr, all ? gr.groups | a.bit : gr.groups & ~a.bit);
            return true;
        }
        return false;
    }

    boolean scroll(double dy) {
        scroll = Math.max(0, Math.min(scroll - (int) Math.signum(dy), Math.max(0, rows().size() - ROWS)));
        return true;
    }
}
