package dev.frosthaven.ranchercompanion.client.screen;

import dev.frosthaven.ranchercompanion.ranch.Names;
import java.util.List;
import java.util.function.Consumer;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;
import net.minecraft.util.FormattedCharSequence;

/**
 * The name popup (spec, Checkout: names on the hatchery screen; Shane, 2026-11-28), over the hatchery screen, for a
 * drekki's name (its row's pencil) or a hatchery's (its pencil in the picker). The field shows the formatting codes
 * dimmed and the text in its colors; under it the name as it will show. With Unlocked Typing loaded its "§" and "?"
 * buttons sit at the top right, as on the anvil and signs; a "§" typed or pasted goes in with or without it. Enter or Done
 * keeps the name (empty clears it), Escape or Cancel drops it; clicks elsewhere do nothing while it is open.
 *
 * <p>A player's name (plain: Lend, the mail's To, 0.11.2; the permissions' Add player, 0.11.8) gets suggestions as chat's commands do: a list under the field
 * (over it when the screen has no room below) of the names that match (look/NameMatch), Up and Down to pick, Tab or a
 * click to put the name in the field. Escape closes the list first. Enter and Done keep the field as typed.
 */
final class NameDialog {
    static final int W = 204, H = 84;
    private static final int BW = 60;

    final Object target;
    final int x, y;
    private final Component title;
    private final CodeBox box;
    private final Consumer<String> done;
    private final List<AbstractWidget> extras;
    /** a player's name (the Lend dialog): no formatting, no preview line */
    private final boolean plain;
    /** the names to suggest (plain only), or null */
    private final java.util.function.Supplier<? extends java.util.Collection<String>> names;
    /** the suggestions for the field's text, the picked one (-1: none), the text they are for, hidden by Tab or Escape */
    private List<String> shown = List.of();
    private int sel = -1, first;
    private String query;
    private boolean dismissed;
    /** the list as last drawn: its top, its row count (0: not shown) */
    private int listTop, listRows;
    private static final int ROW = 11, MAX_ROWS = 6, MAX_NAMES = 50;

    /** every player who joined this world (PlayerNames, sent when a mailbox or hatchery window opens; client): the
     *  suggestions of the mail's To and the permissions' Add player */
    static volatile List<String> mailNames = List.of();

    /** the players online now (the client's tab list), but the viewer */
    static java.util.Collection<String> online() {
        var mc = Minecraft.getInstance();
        if (mc.getConnection() == null) return List.of();
        String me = mc.player == null ? "" : mc.player.getGameProfile().getName();
        java.util.List<String> l = new java.util.ArrayList<>();
        for (var info : mc.getConnection().getOnlinePlayers()) if (!info.getProfile().getName().equalsIgnoreCase(me)) l.add(info.getProfile().getName());
        return l;
    }

    NameDialog(HatcheryScreen s, Object target, Component title, String start, Consumer<String> done) {
        this(s.getGuiLeft() + (dev.frosthaven.ranchercompanion.block.HatcheryMenu.W - W) / 2, s.getGuiTop() + 28, target, title, start, done, false, null);
        extras.addAll(s.formatButtons(x + W - 36, x + W - 20, y + 3, 14));
    }

    /** a plain name popup at x, y over any screen (a player's name: the drekki screen's Lend, the mail's To), with these
     *  names as suggestions */
    static NameDialog plain(int x, int y, Component title, java.util.function.Supplier<? extends java.util.Collection<String>> names, Consumer<String> done) {
        return new NameDialog(x, y, "plain", title, "", done, true, names);
    }

    private NameDialog(int x, int y, Object target, Component title, String start, Consumer<String> done, boolean plain,
                       java.util.function.Supplier<? extends java.util.Collection<String>> names) {
        this.target = target; this.title = title; this.done = done; this.plain = plain; this.names = names;
        this.x = x; this.y = y;
        Font font = Minecraft.getInstance().font;
        box = new CodeBox(font, x + 9, y + 23, W - 18, 9);
        box.setBordered(false);
        box.setMaxLength(plain ? 16 : Names.MAX_RAW);
        box.setTextColor(Art.THREAD);
        box.setValue(start);
        box.setFocused(true);
        box.setCanLoseFocus(false);
        extras = new java.util.ArrayList<>();
    }

    void render(GuiGraphics g, int mx, int my, float pt) {
        Font font = Minecraft.getInstance().font;
        g.pose().pushPose();
        g.pose().translate(0, 0, 500);  /* over the picker list and the slots' items */
        g.fill(0, 0, g.guiWidth(), g.guiHeight(), 0x90100a12);
        g.fill(x, y, x + W, y + H, Art.PANEL);
        g.renderOutline(x, y, W, H, Art.EDGE);
        g.drawString(font, font.plainSubstrByWidth(title.getString(), W - 50), x + 8, y + 7, Art.THREAD, false);
        g.fill(x + 6, y + 20, x + W - 6, y + 34, Art.SUNK);
        g.renderOutline(x + 6, y + 20, W - 12, 14, Art.GLOW);
        box.render(g, mx, my, pt);
        if (!plain) preview(g, font);
        int dx = x + W / 2 - BW - 3, cx = x + W / 2 + 3, by = y + H - 24;
        Art.button(g, HatcheryScreen.SPR, font, dx, by, BW, Art.in(mx, my, dx, by, BW, Art.BTN_H) ? Art.Btn.HOVER : Art.Btn.NORMAL, Component.translatable("screen.rancher_companion.name.done"));
        Art.button(g, HatcheryScreen.SPR, font, cx, by, BW, Art.in(mx, my, cx, by, BW, Art.BTN_H) ? Art.Btn.HOVER : Art.Btn.NORMAL, Component.translatable("screen.rancher_companion.name.cancel"));
        for (AbstractWidget w : extras) w.render(g, mx, my, pt);
        suggestions(g, font, mx, my);
        g.pose().popPose();
    }

    // ---- name suggestions (plain) ----

    /** the suggestions for the field's text now (a new text shows the list again) */
    private void refresh() {
        if (names == null) return;
        String v = box.getValue();
        if (v.equals(query)) return;
        query = v; dismissed = false; sel = -1; first = 0;
        shown = dev.frosthaven.ranchercompanion.look.NameMatch.suggest(names.get(), v, MAX_NAMES);
    }

    /** the list shows: names match and the field is not already the one match */
    private boolean listed() {
        refresh();
        return names != null && !dismissed && !shown.isEmpty() && !(shown.size() == 1 && shown.get(0).equals(query));
    }

    /** the list under the field, or over it when the screen has no room below; rows cut to the room there is */
    private void suggestions(GuiGraphics g, Font font, int mx, int my) {
        listRows = 0;
        if (!listed()) return;
        int want = Math.min(MAX_ROWS, shown.size());
        int below = (g.guiHeight() - 2 - (y + 35)) / ROW, above = (y + 19 - 2) / ROW;
        boolean under = below >= want || below >= above;
        int rows = Math.max(1, Math.min(want, under ? below : above));
        if (sel >= 0) { if (sel < first) first = sel; if (sel >= first + rows) first = sel - rows + 1; }
        first = Math.max(0, Math.min(first, shown.size() - rows));
        listTop = under ? y + 35 : y + 19 - rows * ROW;
        listRows = rows;
        int lx = x + 6, w = W - 12;
        g.fill(lx, listTop, lx + w, listTop + rows * ROW, Art.PANEL);
        g.renderOutline(lx, listTop, w, rows * ROW, Art.EDGE);
        for (int i = 0; i < rows; i++) {
            int n = first + i, ry = listTop + i * ROW;
            boolean over = Art.in(mx, my, lx, ry, w, ROW), on = n == sel;
            if (on || over) g.fill(lx + 1, ry + 1, lx + w - 1, ry + ROW, Art.SUNK);
            g.drawString(font, shown.get(n), lx + 3, ry + 2, on ? Art.GLOW : Art.THREAD, false);
        }
        if (first > 0) g.drawString(font, "^", lx + w - 8, listTop + 2, Art.DIM, false);
        if (first + rows < shown.size()) g.drawString(font, "v", lx + w - 8, listTop + (rows - 1) * ROW + 2, Art.DIM, false);
    }

    /** puts the suggestion in the field; the list hides until the text changes */
    private void complete(int i) {
        if (i < 0 || i >= shown.size()) return;
        box.setValue(shown.get(i));
        query = box.getValue();
        dismissed = true;
    }

    /** a click on a suggestion row: true when it took the click */
    private boolean clickList(double mx, double my) {
        if (listRows == 0 || !listed()) return false;
        if (!Art.in(mx, my, x + 6, listTop, W - 12, listRows * ROW)) return false;
        complete(first + (int) ((my - listTop) / ROW));
        HatcheryScreen.click();
        return true;
    }

    /** Up, Down, Tab and Escape while the list shows: true when the list took the key */
    private boolean listKey(int key) {
        if (!listed()) return false;
        switch (key) {
            case org.lwjgl.glfw.GLFW.GLFW_KEY_DOWN -> sel = (sel + 1) % shown.size();
            case org.lwjgl.glfw.GLFW.GLFW_KEY_UP -> sel = sel <= 0 ? shown.size() - 1 : sel - 1;
            case org.lwjgl.glfw.GLFW.GLFW_KEY_TAB -> complete(Math.max(sel, 0));
            case org.lwjgl.glfw.GLFW.GLFW_KEY_ESCAPE -> dismissed = true;
            default -> { return false; }
        }
        return true;
    }

    /** the self test and GameTest-free checks: the names suggested now (empty when the list is hidden) */
    List<String> suggested() { return listed() ? shown : List.of(); }

    /** "Shows as" and the name as it will show, with its length */
    private void preview(GuiGraphics g, Font font) {
        Component shown = Names.parse(box.getValue());
        Component label = Component.translatable("screen.rancher_companion.name.preview");
        g.drawString(font, label, x + 8, y + 40, Art.DIM, false);
        int px = x + 8 + font.width(label) + 4;
        if (shown != null) Art.name(g, font, shown, px, y + 40, x + W - 34 - px, Art.THREAD);
        else g.drawString(font, Component.translatable("screen.rancher_companion.name.none"), px, y + 40, Art.DIM, false);
        String count = (shown == null ? 0 : shown.getString().length()) + "/" + Names.MAX;
        g.drawString(font, count, x + W - 8 - font.width(count), y + 40, Art.DIM, false);
    }

    /** a click while open: the field, the buttons; nothing under the popup */
    void click(double mx, double my, int button) {
        if (clickList(mx, my)) return;
        for (AbstractWidget w : extras) if (w.mouseClicked(mx, my, button)) return;
        if (Art.in(mx, my, x + 6, y + 20, W - 12, 14)) { box.mouseClicked(mx, my, button); return; }
        int by = y + H - 24;
        if (Art.in(mx, my, x + W / 2 - BW - 3, by, BW, Art.BTN_H)) keep();
        else if (Art.in(mx, my, x + W / 2 + 3, by, BW, Art.BTN_H)) { HatcheryScreen.click(); done.accept(null); }
    }

    void keep() { done.accept(box.getValue()); }

    /** a key while open: the suggestion list's keys first; Enter keeps, Escape drops; every other key is the field's (none
     *  reaches the game) */
    void key(int key, int scan, int mods) {
        if (listKey(key)) return;
        if (key == org.lwjgl.glfw.GLFW.GLFW_KEY_ENTER || key == org.lwjgl.glfw.GLFW.GLFW_KEY_KP_ENTER) keep();
        else if (key == org.lwjgl.glfw.GLFW.GLFW_KEY_ESCAPE) done.accept(null);
        else box.keyPressed(key, scan, mods);
    }

    void typed(char c, int mods) { box.charTyped(c, mods); }

    // for the self test: as typed (a pasted "§" too)
    void set(String text) { box.setValue(""); box.insertText(text); }

    boolean hasFormatButtons() { return !extras.isEmpty(); }
}
