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
 * The hatchery's permissions window (spec, Owner decides how far access goes), over the hatchery screen. At the top the
 * hatchery's mode box (a click moves to the next offered mode; a Drekki Stable's is fixed) with an info mark whose hover
 * says which grants count here. Below it one tick grid (TickGrid), six group columns:
 * <ul>
 * <li>Manual, the owner: the players they added, each with a scope (All my hatcheries, This hatchery, No hatchery);</li>
 * <li>a follow mode, the owner: the mode's tiers (Managers, Friends, Everyone else; or Team, Allies, Everyone else), what
 *     each gets for the owner's own drekki and the hatchery (the tier editor);</li>
 * <li>a member of a shared hatchery (drekki of their own here): their own list, for their own drekki.</li>
 * </ul>
 * Add player asks for a name; Done, Escape or a click outside closes it. Each click goes to the server at once
 * (GrantEdit); GrantSync and HatcheryModes follow. Nothing in the window is longer than a label.
 */
final class PermissionsWindow {
    /** the viewer's own list as the server last sent it (GrantSync, client only) */
    static List<Grant> given = List.of();

    /** the header button beside the picker: its width (the people glyph centered, even padding) */
    static final int BUTTON = 19;
    static final int W = TickGrid.W, ROWS = 5;
    private static final int MODE_Y = 18, GRID_Y = 35, ADD_W = 70, BW = 60, MODE_X = 44, INFO = 9;

    private final HatcheryScreen s;
    final int x, y, h;
    private int scroll;

    PermissionsWindow(HatcheryScreen s) {
        this.s = s;
        x = Math.max(2, s.getGuiLeft() + (dev.frosthaven.ranchercompanion.block.HatcheryMenu.W - W) / 2);  /* wider than the hatchery screen */
        y = s.getGuiTop() + 8;
        h = GRID_Y + TickGrid.height(ROWS) + 26;
    }

    private int btnY() { return y + h - 22; }
    private int addX() { return x + 8; }
    private int doneX() { return x + W - BW - 8; }
    private int modeW() { return W - MODE_X - 8 - INFO - 4; }
    private int infoX() { return x + MODE_X + modeW() + 4; }

    private int mode() { var m = s.modesHere(); return m == null ? AccessModes.MANUAL : m.mode(); }
    private int offered() { var m = s.modesHere(); return m == null ? 1 : m.offered(); }
    private boolean fixed() { var m = s.modesHere(); return m != null && m.fixed(); }
    private boolean owner() { return s.access.isOwner(); }
    /** at a Drekki Stable its owner switches between the tiers and their own list (both count there) */
    private boolean ownList;

    /** the tier editor shows: the owner's window in a follow mode (at a stable, unless they switched to their list) */
    private boolean tiers() { return owner() && mode() != AccessModes.MANUAL && !(fixed() && ownList); }

    /** the switch's place, right of the title: the owner's window at a stable */
    private boolean switchShown() { return owner() && fixed(); }
    private int switchX() { return x + W - 8 - 64; }
    int[] switchSpot() { return new int[]{switchX() + 10, y + 8}; }
    private int[] tierBits() { var m = s.modesHere(); return m == null || m.tiers().length < AccessModes.TIERS ? AccessModes.DEFAULT_TIERS : m.tiers(); }

    private List<TickGrid.Row> rows() {
        List<TickGrid.Row> out = new ArrayList<>();
        if (tiers()) {
            int[] t = tierBits();
            for (int i = 0; i < AccessModes.TIERS; i++) out.add(new TickGrid.Row(Component.translatable("screen.rancher_companion.perms.tier." + mode() + "." + i), null, t[i],
                Access.Group.ALL_BITS & ~AccessModes.allowed(i)));
        } else for (Grant g : given) out.add(new TickGrid.Row(Component.literal(g.name), scopeLabel(g), g.groups));
        return out;
    }

    private TickGrid grid() { return new TickGrid(true, tiers() ? "tier" : "player"); }

    private Component scopeLabel(Grant gr) {
        return switch (gr.scope) {
            case Grant.ALL -> Component.translatable("screen.rancher_companion.perms.scope.all");
            case Grant.THIS -> gr.hatchery != null && gr.hatchery.equals(s.access.here()) ? Component.translatable("screen.rancher_companion.perms.scope.this")
                : Component.translatable("screen.rancher_companion.perms.scope.other", gr.hatcheryName);
            default -> Component.translatable("screen.rancher_companion.perms.scope.none");
        };
    }

    /** the self test's spots */
    int[] tickSpot(int i, int g) { return TickGrid.tickSpot(x, y + GRID_Y, i - scroll, g); }
    int[] scopeSpot(int i) { return TickGrid.scopeSpot(x, y + GRID_Y, i - scroll); }
    int[] modeSpot() { return new int[]{x + MODE_X + 10, y + MODE_Y + 5}; }
    int[] headSpot(int g) { return TickGrid.headSpot(x, y + GRID_Y, g); }
    int[] infoSpot() { return new int[]{infoX() + 4, y + MODE_Y + 5}; }
    int[] columnSpot(int g, boolean all) { return TickGrid.columnSpot(x, y + GRID_Y, ROWS, g, all); }
    int[] buttonSpot(boolean add) { return add ? new int[]{addX() + 5, btnY() + 5} : new int[]{doneX() + 5, btnY() + 5}; }

    void render(GuiGraphics g, int mx, int my) {
        Font font = Minecraft.getInstance().font;
        g.pose().pushPose();
        g.pose().translate(0, 0, 500);  /* over the picker list and the slots' items */
        g.fill(0, 0, g.guiWidth(), g.guiHeight(), 0x90100a12);
        g.fill(x, y, x + W, y + h, Art.PANEL);
        g.renderOutline(x, y, W, h, Art.EDGE);
        Component title = Component.translatable(owner() ? "screen.rancher_companion.perms" : "screen.rancher_companion.perms.yours");
        g.drawString(font, title, x + 8, y + 7, Art.THREAD, false);
        if (switchShown()) {
            boolean hs = Art.in(mx, my, switchX(), y + 1, 64, Art.BTN_H);
            Component l = Component.translatable(ownList ? "screen.rancher_companion.perms.show_tiers" : "screen.rancher_companion.perms.show_list");
            Art.button(g, HatcheryScreen.SPR, font, switchX(), y + 1, 64, hs ? Art.Btn.HOVER : Art.Btn.NORMAL, l);
        }
        modeBox(g, font, mx, my);
        List<TickGrid.Row> rows = rows();
        Component nameHead = Component.translatable(tiers() ? "screen.rancher_companion.perms.tier" : "screen.rancher_companion.perms.player");
        grid().render(g, font, x, y + GRID_Y, nameHead, tiers() ? null : Component.translatable("screen.rancher_companion.perms.scope"), rows, scroll, ROWS, mx, my, t -> s.tip = t);
        if (rows.isEmpty()) g.drawString(font, Component.translatable("screen.rancher_companion.perms.empty"), x + 8, y + GRID_Y + 14, Art.DIM, false);
        Art.scrollKnob(g, bar());
        if (!tiers()) {
            boolean ha = Art.in(mx, my, addX(), btnY(), ADD_W, Art.BTN_H);
            Art.button(g, HatcheryScreen.SPR, font, addX(), btnY(), ADD_W, ha ? Art.Btn.HOVER : Art.Btn.NORMAL, Component.translatable("screen.rancher_companion.perms.add"));
            if (ha) s.tip = List.of(Component.translatable("screen.rancher_companion.perms.pruned").withStyle(ChatFormatting.GRAY));
        }
        boolean hd = Art.in(mx, my, doneX(), btnY(), BW, Art.BTN_H);
        Art.button(g, HatcheryScreen.SPR, font, doneX(), btnY(), BW, hd ? Art.Btn.HOVER : Art.Btn.NORMAL, Component.translatable("screen.rancher_companion.name.done"));
        g.pose().popPose();
    }

    /** "Mode", its box (the owner's: a click moves to the next offered mode) and the info mark */
    private void modeBox(GuiGraphics g, Font font, int mx, int my) {
        g.drawString(font, Component.translatable("screen.rancher_companion.perms.mode"), x + 8, y + MODE_Y + 2, Art.DIM, false);
        boolean live = owner() && !fixed() && Integer.bitCount(offered()) > 1;
        boolean hover = Art.in(mx, my, x + MODE_X, y + MODE_Y, modeW(), TickGrid.ROW - 2);
        g.fill(x + MODE_X, y + MODE_Y, x + MODE_X + modeW(), y + MODE_Y + TickGrid.ROW - 2, Art.SUNK);
        g.renderOutline(x + MODE_X, y + MODE_Y, modeW(), TickGrid.ROW - 2, hover && live ? Art.THREAD : Art.EDGE);
        Component label = Component.translatable("screen.rancher_companion.perms.mode." + mode());
        if (fixed()) label = Component.translatable("screen.rancher_companion.perms.mode.fixed", label);
        Art.small(g, font, label, x + MODE_X + 3, y + MODE_Y + 3, modeW() - 6, live ? Art.GLOW : Art.DIM);
        if (hover) s.tip = List.of(label, Component.translatable(fixed() ? "screen.rancher_companion.perms.mode.fixed_tip"
            : live ? "screen.rancher_companion.perms.mode.tip" : "screen.rancher_companion.perms.mode.only_manual").withStyle(ChatFormatting.GRAY));
        boolean hi = Art.in(mx, my, infoX() - 1, y + MODE_Y, INFO + 2, TickGrid.ROW - 2);
        Art.info(g, infoX(), y + MODE_Y + 1, hi ? Art.GLOW : Art.DIM);
        if (hi) s.tip = infoTip();
    }

    /** which grants count here, as a short list on the info mark */
    private List<Component> infoTip() {
        String k = "screen.rancher_companion.perms.info." + (!owner() ? "member" : mode() == AccessModes.MANUAL ? "manual" : fixed() ? "stable" : "follow");
        List<Component> t = new ArrayList<>();
        t.add(Component.translatable(k).withStyle(ChatFormatting.WHITE));
        for (int i = 1; i <= 3; i++) t.add(Component.translatable(k + "." + i).withStyle(ChatFormatting.GRAY));
        return t;
    }

    // ---- input ----

    private void send(int op, java.util.UUID who, String text, int value) {
        PacketDistributor.sendToServer(new GrantEdit(s.view.pos(), op, who, text, value));
        HatcheryScreen.click();
    }

    private int nextMode() {
        int bits = offered();
        for (int k = 1; k <= AccessModes.COUNT; k++) { int id = (mode() + k) % AccessModes.COUNT; if ((bits & 1 << id) != 0) return id; }
        return mode();
    }

    /** a click: the mode, a grid cell, Add player; Done or outside closes it (true) */
    boolean click(double mx, double my) {
        if (switchShown() && Art.in(mx, my, switchX(), y + 1, 64, Art.BTN_H)) { ownList = !ownList; scroll = 0; HatcheryScreen.click(); return false; }
        if (Art.in(mx, my, x + MODE_X, y + MODE_Y, modeW(), TickGrid.ROW - 2)) {
            if (owner() && !fixed() && nextMode() != mode()) send(GrantEdit.MODE, null, "", nextMode());
            return false;
        }
        List<TickGrid.Row> rows = rows();
        TickGrid.Hit hit = grid().click(x, y + GRID_Y, rows, scroll, ROWS, mx, my);
        if (hit != null) { gridClick(hit, rows); return false; }
        if (s.grip.press(mx, my, bar())) return false;
        if (!tiers() && Art.in(mx, my, addX(), btnY(), ADD_W, Art.BTN_H)) {
            s.namePlayer(Component.translatable("screen.rancher_companion.perms.add_title"), t -> send(GrantEdit.ADD, null, t, 0));
            return false;
        }
        return Art.in(mx, my, doneX(), btnY(), BW, Art.BTN_H) || !Art.in(mx, my, x, y, W, h);
    }

    private void gridClick(TickGrid.Hit hit, List<TickGrid.Row> rows) {
        if (tiers()) {
            int[] t = tierBits();
            for (int i = 0; i < AccessModes.TIERS; i++) {
                if (hit.row() >= 0 && hit.row() != i) continue;
                int now = TickGrid.apply(hit, t[i]) & AccessModes.allowed(i);  /* All ticks only what the tier may hold */
                if (now != t[i]) send(GrantEdit.TIER, null, "", i << 8 | now);
            }
            return;
        }
        if (hit.kind() == TickGrid.SCOPE) {
            Grant gr = given.get(hit.row());
            int next = Grant.next(gr.scope);
            gr.scope = next; gr.hatchery = next == Grant.THIS ? s.access.here() : null;
            send(GrantEdit.SCOPE, gr.who, "", next);
            return;
        }
        for (int i = 0; i < given.size(); i++) {
            if (hit.row() >= 0 && hit.row() != i) continue;
            Grant gr = given.get(i);
            int now = TickGrid.apply(hit, gr.groups);
            if (now != gr.groups) { gr.groups = now; send(GrantEdit.GROUPS, gr.who, "", now); }
        }
    }

    /** the grid's scroll bar (ScrollBar), shown while this window is open */
    ScrollBar.Bar bar() { return new ScrollBar.Bar(x + W - 7, y + GRID_Y + 12, ROWS * TickGrid.ROW, ROWS, () -> s.permissions == this ? rows().size() : -1, () -> scroll, v -> scroll = v); }

    boolean scroll(double dy) {
        scroll = Math.max(0, Math.min(scroll - (int) Math.signum(dy), Math.max(0, rows().size() - ROWS)));
        return true;
    }
}
