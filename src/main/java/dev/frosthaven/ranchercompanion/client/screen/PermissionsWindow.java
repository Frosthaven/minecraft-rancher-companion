package dev.frosthaven.ranchercompanion.client.screen;

import dev.frosthaven.ranchercompanion.net.GrantEdit;
import dev.frosthaven.ranchercompanion.ranch.Access;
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
 * The hatchery's permissions window (spec, Permissions: Part 1), over the hatchery screen, its owner's only: the players
 * the owner added, each with a scope (All my hatcheries, This hatchery, No hatchery; a click on it moves to the next) and
 * a tick per action group (Care, Handle, Manage, Breed), an All and a None per player row, and an All and a None row
 * under the group columns. Add player asks for a name (the name popup); Done, Escape or a click outside closes it. Each
 * click goes to the server at once (GrantEdit) and shows at once; the server's GrantSync follows. A player left with
 * nothing ticked leaves the list the next time the owner opens a hatchery.
 */
final class PermissionsWindow {
    /** the owner's list as the server last sent it (GrantSync, client only) */
    static List<Grant> given = List.of();

    /** the header button beside the picker: its size */
    static final int BUTTON = 12;
    static final int W = 226, ROW = 13, ROWS = 5;
    private static final int NAME_X = 6, SCOPE_X = 64, SCOPE_W = 76, TICK_X = 144, TICK_DX = 12, ALL_X = 192, NONE_X = 204, LIST_Y = 34;
    private static final int ADD_W = 70, BW = 60;

    private final HatcheryScreen s;
    final int x, y, h;
    private int scroll;

    PermissionsWindow(HatcheryScreen s) {
        this.s = s;
        x = s.getGuiLeft() + (dev.frosthaven.ranchercompanion.block.HatcheryMenu.W - W) / 2;
        y = s.getGuiTop() + 14;
        h = LIST_Y + ROWS * ROW + 2 * 12 + 22 + 26;  /* the list, All and None, the owner-only note (two lines), the buttons */
    }

    private List<Grant> rows() { return given; }
    private int rowY(int i) { return y + LIST_Y + i * ROW; }
    private int footY(int k) { return y + LIST_Y + ROWS * ROW + 2 + k * 12; }
    private int tickX(int g) { return x + TICK_X + g * TICK_DX; }
    private int btnY() { return y + h - 22; }
    private int addX() { return x + 8; }
    private int doneX() { return x + W - BW - 8; }

    /** the self test's spots: row i's tick for group g, its scope button */
    int[] tickSpot(int i, int g) { return new int[]{tickX(g) + 4, rowY(i - scroll) + 5}; }
    int[] scopeSpot(int i) { return new int[]{x + SCOPE_X + 10, rowY(i - scroll) + 5}; }

    int[] buttonSpot(boolean add) { return add ? new int[]{addX() + 5, btnY() + 5} : new int[]{doneX() + 5, btnY() + 5}; }

    private static Component group(Access.Group g) { return Component.translatable("screen.rancher_companion.access." + g.name().toLowerCase(java.util.Locale.ROOT)); }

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
        g.drawString(font, Component.translatable("screen.rancher_companion.perms.player"), x + NAME_X + 2, y + 21, Art.DIM, false);
        g.drawString(font, Component.translatable("screen.rancher_companion.perms.scope"), x + SCOPE_X + 2, y + 21, Art.DIM, false);
        for (Access.Group gr : Access.Group.values()) {  /* each column's initial, its name and actions on hover */
            String l = group(gr).getString().substring(0, 1);
            int cx = tickX(gr.ordinal());
            boolean hover = Art.in(mx, my, cx - 2, y + 19, 13, 11);
            g.drawString(font, l, cx + 5 - font.width(l) / 2, y + 21, hover ? Art.THREAD : Art.DIM, false);
            if (hover) s.tip = List.of(group(gr).copy().withStyle(ChatFormatting.WHITE),
                Component.translatable("screen.rancher_companion.access." + gr.name().toLowerCase(java.util.Locale.ROOT) + ".tip").withStyle(ChatFormatting.GRAY));
        }
        List<Grant> rows = rows();
        if (rows.isEmpty()) g.drawString(font, Component.translatable("screen.rancher_companion.perms.empty"), x + 8, rowY(0) + 2, Art.DIM, false);
        for (int i = 0; i < ROWS && i + scroll < rows.size(); i++) row(g, font, rows.get(i + scroll), rowY(i), mx, my);
        if (rows.size() > ROWS) {
            int track = ROWS * ROW - 15;
            g.blit(HatcheryScreen.SPR, x + W - 7, rowY(0) + track * scroll / (rows.size() - ROWS), 144, 220, 6, 15);
        }
        foot(g, font, 0, mx, my);
        foot(g, font, 1, mx, my);
        var note = font.split(Component.translatable("screen.rancher_companion.perms.owner_only"), W - 16);
        for (int i = 0; i < Math.min(2, note.size()); i++) g.drawString(font, note.get(i), x + 8, footY(2) + 1 + i * 10, Art.DIM, false);
        boolean ha = Art.in(mx, my, addX(), btnY(), ADD_W, Art.BTN_H), hd = Art.in(mx, my, doneX(), btnY(), BW, Art.BTN_H);
        Art.button(g, HatcheryScreen.SPR, font, addX(), btnY(), ADD_W, ha ? Art.Btn.HOVER : Art.Btn.NORMAL, Component.translatable("screen.rancher_companion.perms.add"));
        Art.button(g, HatcheryScreen.SPR, font, doneX(), btnY(), BW, hd ? Art.Btn.HOVER : Art.Btn.NORMAL, Component.translatable("screen.rancher_companion.name.done"));
        if (ha) s.tip = List.of(Component.translatable("screen.rancher_companion.perms.pruned").withStyle(ChatFormatting.GRAY));
        g.pose().popPose();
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
            if (hover) s.tip = List.of(group(a).copy().withStyle(ChatFormatting.WHITE), Component.translatable("screen.rancher_companion.access."
                + a.name().toLowerCase(java.util.Locale.ROOT) + ".tip").withStyle(ChatFormatting.GRAY));
        }
        word(g, font, "all", x + ALL_X, ry + 3, mx, my, Component.translatable("screen.rancher_companion.perms.all_row", gr.name));
        word(g, font, "none", x + NONE_X, ry + 3, mx, my, Component.translatable("screen.rancher_companion.perms.none_row", gr.name));
    }

    /** the All (k 0) and None (k 1) rows under the group columns: a filled and an empty box per column */
    private void foot(GuiGraphics g, Font font, int k, int mx, int my) {
        int fy = footY(k);
        g.drawString(font, Component.translatable(k == 0 ? "screen.rancher_companion.perms.all" : "screen.rancher_companion.perms.none"), x + TICK_X - 4 - font.width(
            Component.translatable(k == 0 ? "screen.rancher_companion.perms.all" : "screen.rancher_companion.perms.none")), fy + 1, Art.DIM, false);
        for (Access.Group a : Access.Group.values()) {
            int cx = tickX(a.ordinal());
            boolean hover = Art.in(mx, my, cx, fy, 10, 10);
            Art.checkbox(g, cx, fy, k == 0, hover, true);
            if (hover) s.tip = List.of(Component.translatable(k == 0 ? "screen.rancher_companion.perms.all_col" : "screen.rancher_companion.perms.none_col", group(a)));
        }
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

    /** a click: a scope, a tick, an All or None; Add player opens the name popup; Done or outside closes it (true) */
    boolean click(double mx, double my) {
        List<Grant> rows = rows();
        for (int i = 0; i < ROWS && i + scroll < rows.size(); i++) {
            Grant gr = rows.get(i + scroll);
            int ry = rowY(i);
            if (Art.in(mx, my, x + SCOPE_X, ry, SCOPE_W, ROW - 2)) {
                int next = Grant.next(gr.scope);
                gr.scope = next; gr.hatchery = next == Grant.THIS ? s.access.here() : null;
                send(GrantEdit.SCOPE, gr, "", next);
                return false;
            }
            for (Access.Group a : Access.Group.values())
                if (Art.in(mx, my, tickX(a.ordinal()), ry, 10, 10)) { setGroups(gr, gr.groups ^ a.bit); return false; }
            if (Art.in(mx, my, x + ALL_X - 1, ry, NONE_X - ALL_X, ROW - 2)) { setGroups(gr, Access.Group.ALL_BITS); return false; }
            if (Art.in(mx, my, x + NONE_X - 1, ry, W - 4 - NONE_X, ROW - 2)) { setGroups(gr, 0); return false; }
        }
        for (int k = 0; k < 2; k++)
            for (Access.Group a : Access.Group.values())
                if (Art.in(mx, my, tickX(a.ordinal()), footY(k), 10, 10)) {
                    for (Grant gr : new ArrayList<>(rows)) setGroups(gr, k == 0 ? gr.groups | a.bit : gr.groups & ~a.bit);
                    return false;
                }
        if (Art.in(mx, my, addX(), btnY(), ADD_W, Art.BTN_H)) {
            s.name("add_player", Component.translatable("screen.rancher_companion.perms.add_title"), Component.empty(), false, t -> send(GrantEdit.ADD, null, t, 0));
            return false;
        }
        return Art.in(mx, my, doneX(), btnY(), BW, Art.BTN_H) || !Art.in(mx, my, x, y, W, h);
    }

    boolean scroll(double dy) {
        scroll = Math.max(0, Math.min(scroll - (int) Math.signum(dy), Math.max(0, rows().size() - ROWS)));
        return true;
    }
}
