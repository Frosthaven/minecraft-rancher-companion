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

    NameDialog(HatcheryScreen s, Object target, Component title, String start, Consumer<String> done) {
        this(s.getGuiLeft() + (dev.frosthaven.ranchercompanion.block.HatcheryMenu.W - W) / 2, s.getGuiTop() + 28, target, title, start, done, false);
        extras.addAll(s.formatButtons(x + W - 36, x + W - 20, y + 3, 14));
    }

    /** a plain name popup at x, y over any screen (the drekki screen's Lend: a player's name) */
    static NameDialog plain(int x, int y, Component title, Consumer<String> done) { return new NameDialog(x, y, "plain", title, "", done, true); }

    private NameDialog(int x, int y, Object target, Component title, String start, Consumer<String> done, boolean plain) {
        this.target = target; this.title = title; this.done = done; this.plain = plain;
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
        g.pose().popPose();
    }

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
        for (AbstractWidget w : extras) if (w.mouseClicked(mx, my, button)) return;
        if (Art.in(mx, my, x + 6, y + 20, W - 12, 14)) { box.mouseClicked(mx, my, button); return; }
        int by = y + H - 24;
        if (Art.in(mx, my, x + W / 2 - BW - 3, by, BW, Art.BTN_H)) keep();
        else if (Art.in(mx, my, x + W / 2 + 3, by, BW, Art.BTN_H)) { HatcheryScreen.click(); done.accept(null); }
    }

    void keep() { done.accept(box.getValue()); }

    /** a key while open: Enter keeps, Escape drops; every other key is the field's (none reaches the game) */
    void key(int key, int scan, int mods) {
        if (key == org.lwjgl.glfw.GLFW.GLFW_KEY_ENTER || key == org.lwjgl.glfw.GLFW.GLFW_KEY_KP_ENTER) keep();
        else if (key == org.lwjgl.glfw.GLFW.GLFW_KEY_ESCAPE) done.accept(null);
        else box.keyPressed(key, scan, mods);
    }

    void typed(char c, int mods) { box.charTyped(c, mods); }

    // for the self test: as typed (a pasted "§" too)
    void set(String text) { box.setValue(""); box.insertText(text); }

    boolean hasFormatButtons() { return !extras.isEmpty(); }
}
