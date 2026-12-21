package dev.frosthaven.ranchercompanion.client.screen;

import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;

/**
 * The one confirm dialog of the mod's screens: the screen behind it dimmed, a panel with a question, short detail lines
 * under it (a warning in red, names in the dim thread) and two buttons, the action (red on hover) and Keep. Release, a
 * recall from a job or a quest, and the board's Recall use it. The caller draws it last and gives it every click while
 * it is open; models under it are the caller's to skip (they draw above the GUI).
 */
final class ConfirmBox {
    static final int W = 180, BW = 60, PAD = 6, LINE = 10;

    /** a detail line: its text and color */
    record Line(Component text, int color) {}

    private final Component question, yes, no;
    private final List<Line> lines;
    private final Runnable onYes;

    ConfirmBox(Component question, List<Line> lines, Component yes, Component no, Runnable onYes) {
        this.question = question; this.lines = lines; this.yes = yes; this.no = no; this.onYes = onYes;
    }

    /** a box with the Keep button and the action in the danger color */
    static ConfirmBox of(Component question, List<Line> lines, Component yes, Runnable onYes) {
        return new ConfirmBox(question, lines, yes, Component.translatable("screen.rancher_companion.keep"), onYes);
    }

    private static Font font() { return Minecraft.getInstance().font; }

    /** the wrapped rows: the question in the thread, then each detail line in its color */
    private List<Row> rows() {
        Font f = font();
        java.util.ArrayList<Row> out = new java.util.ArrayList<>();
        for (FormattedCharSequence s : f.split(question, W - 2 * PAD)) out.add(new Row(s, Art.THREAD));
        for (Line l : lines) for (FormattedCharSequence s : f.split(l.text(), W - 2 * PAD)) out.add(new Row(s, l.color()));
        return out;
    }

    private record Row(FormattedCharSequence text, int color) {}

    /** the panel's box over an area (x, y, w, h): centered in it */
    private int[] box(int ax, int ay, int aw, int ah) {
        int h = PAD + rows().size() * LINE + 4 + Art.BTN_H + PAD + (lines.isEmpty() ? 0 : 3);
        return new int[]{ax + (aw - W) / 2, ay + (ah - h) / 2, W, h};
    }

    /** draws it over the area (the screen's own box: x, y, w, h), above the slots' items */
    void render(GuiGraphics g, int ax, int ay, int aw, int ah, int mx, int my) {
        g.pose().pushPose();
        g.pose().translate(0, 0, 400);
        g.fill(ax + 3, ay + 3, ax + aw - 3, ay + ah - 3, 0xC0100a12);
        int[] b = box(ax, ay, aw, ah);
        g.fill(b[0], b[1], b[0] + b[2], b[1] + b[3], Art.PANEL);
        g.renderOutline(b[0], b[1], b[2], b[3], Art.EDGE);
        List<Row> rows = rows();
        int y = b[1] + PAD, qRows = font().split(question, W - 2 * PAD).size();
        for (int i = 0; i < rows.size(); i++) {
            if (i == qRows) y += 3;  /* a small gap between the question and its details */
            g.drawString(font(), rows.get(i).text(), b[0] + PAD, y, rows.get(i).color(), false);
            y += LINE;
        }
        int by = b[1] + b[3] - PAD - Art.BTN_H;
        boolean hy = Art.in(mx, my, b[0] + 8, by, BW, Art.BTN_H), hn = Art.in(mx, my, b[0] + b[2] - 8 - BW, by, BW, Art.BTN_H);
        Art.button(g, HatcheryScreen.SPR, font(), b[0] + 8, by, BW, hy ? Art.Btn.DANGER : Art.Btn.NORMAL, yes);
        Art.button(g, HatcheryScreen.SPR, font(), b[0] + b[2] - 8 - BW, by, BW, hn ? Art.Btn.HOVER : Art.Btn.NORMAL, no);
        g.pose().popPose();
    }

    /** a click while it is open: true when it closes (the action ran on its button, Keep or a click outside the panel) */
    boolean click(double mx, double my, int ax, int ay, int aw, int ah) {
        int[] b = box(ax, ay, aw, ah);
        int by = b[1] + b[3] - PAD - Art.BTN_H;
        if (Art.in(mx, my, b[0] + 8, by, BW, Art.BTN_H)) { onYes.run(); return true; }
        if (Art.in(mx, my, b[0] + b[2] - 8 - BW, by, BW, Art.BTN_H)) { HatcheryScreen.click(); return true; }
        return !Art.in(mx, my, b[0], b[1], b[2], b[3]);
    }

    /** for the self tests: the action's and Keep's middles (screen coordinates) */
    int[] yesSpot(int ax, int ay, int aw, int ah) { int[] b = box(ax, ay, aw, ah); return new int[]{b[0] + 8 + BW / 2, b[1] + b[3] - PAD - Art.BTN_H / 2}; }

    int[] noSpot(int ax, int ay, int aw, int ah) { int[] b = box(ax, ay, aw, ah); return new int[]{b[0] + b[2] - 8 - BW / 2, b[1] + b[3] - PAD - Art.BTN_H / 2}; }
}
