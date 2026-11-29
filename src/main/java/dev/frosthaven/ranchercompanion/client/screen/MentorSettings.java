package dev.frosthaven.ranchercompanion.client.screen;

import dev.frosthaven.ranchercompanion.net.HatcheryEdit;
import dev.frosthaven.ranchercompanion.ranch.Mentors;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;

/**
 * The mentor panel's settings (its gear; Shane, 2026-11-29), over the hatchery screen: "Automatically raise:" and a check
 * box for each group the hatchery's mentor may raise: drekki at the hatchery, and drekki employed by Create or by
 * MineColonies (each only with that mod loaded). Any, all or none; each click goes to the server at once. The settings
 * stay on the hatchery with no mentor, and raise nobody until one is set again: then the ticks are grey and a line says
 * so (Shane, 2026-11-29). Done, Escape or a click outside closes it.
 */
final class MentorSettings {
    static final int W = 204, ROW = 14;
    private static final int BW = 60, TOP = 34;

    private final HatcheryScreen s;
    final int x, y, h;
    /** the groups shown, in order (Mentors bits) */
    final List<Integer> groups = new ArrayList<>();
    /** the settings as shown: the view's, then each click at once (the server's view follows) */
    int raise;

    MentorSettings(HatcheryScreen s) {
        this.s = s;
        groups.add(Mentors.HOME);
        if (HatcheryScreen.allGroupsForTest || net.neoforged.fml.ModList.get().isLoaded("create")) groups.add(Mentors.CREATE);
        if (HatcheryScreen.allGroupsForTest || net.neoforged.fml.ModList.get().isLoaded("minecolonies")) groups.add(Mentors.COLONY);
        raise = s.view.raise();
        h = TOP + groups.size() * ROW + 40;
        x = s.getGuiLeft() + (dev.frosthaven.ranchercompanion.block.HatcheryMenu.W - W) / 2;
        y = s.getGuiTop() + 20;
    }

    private static String key(int group) {
        return "screen.rancher_companion.mentor.raise." + (group == Mentors.HOME ? "home" : group == Mentors.CREATE ? "create" : "colony");
    }

    private int rowY(int i) { return y + TOP + i * ROW; }
    private int doneX() { return x + W - BW - 8; }
    private int doneY() { return y + h - 22; }

    /** the middle of row i's box (the self test clicks it) */
    int[] rowSpot(int i) { return new int[]{x + 14, rowY(i) + 4}; }
    int[] doneSpot() { return new int[]{doneX() + 5, doneY() + 5}; }

    void render(GuiGraphics g, int mx, int my) {
        Font font = Minecraft.getInstance().font;
        g.pose().pushPose();
        g.pose().translate(0, 0, 500);  /* over the picker list and the slots' items */
        g.fill(0, 0, g.guiWidth(), g.guiHeight(), 0x90100a12);
        g.fill(x, y, x + W, y + h, Art.PANEL);
        g.renderOutline(x, y, W, h, Art.EDGE);
        g.drawString(font, Component.translatable("screen.rancher_companion.mentor.settings"), x + 8, y + 7, Art.THREAD, false);
        g.drawString(font, Component.translatable("screen.rancher_companion.mentor.raise"), x + 8, y + 20, Art.DIM, false);
        boolean live = s.roster.mentorRow() != null;
        for (int i = 0; i < groups.size(); i++) {
            int group = groups.get(i), ry = rowY(i);
            boolean hover = Art.in(mx, my, x + 6, ry - 2, W - 12, ROW - 1);
            if (hover) g.fill(x + 6, ry - 2, x + W - 6, ry + ROW - 3, Art.HOVER);
            Art.checkbox(g, x + 10, ry, (raise & group) != 0, hover, live);
            g.drawString(font, Component.translatable(key(group)), x + 24, ry + 1, Art.THREAD, false);
            if (hover) s.tip = List.of(Component.translatable(key(group) + ".tip").withStyle(ChatFormatting.GRAY));
        }
        if (!live) {
            var lines = font.split(Component.translatable("screen.rancher_companion.mentor.raise.idle"), W - 16);
            for (int i = 0; i < Math.min(2, lines.size()); i++) g.drawString(font, lines.get(i), x + 8, rowY(groups.size()) + 2 + i * 10, Art.WARN, false);
        }
        Art.button(g, HatcheryScreen.SPR, font, doneX(), doneY(), BW, Art.in(mx, my, doneX(), doneY(), BW, Art.BTN_H) ? Art.Btn.HOVER : Art.Btn.NORMAL,
            Component.translatable("screen.rancher_companion.name.done"));
        g.pose().popPose();
    }

    /** a click: a row ticks or unticks its group (sent at once); Done or outside closes it (true) */
    boolean click(double mx, double my) {
        for (int i = 0; i < groups.size(); i++)
            if (Art.in(mx, my, x + 6, rowY(i) - 2, W - 12, ROW - 1)) {
                raise ^= groups.get(i);
                s.edit(HatcheryEdit.RAISE, null, null, Integer.toString(raise));
                return false;
            }
        return Art.in(mx, my, doneX(), doneY(), BW, Art.BTN_H) || !Art.in(mx, my, x, y, W, h);
    }
}
