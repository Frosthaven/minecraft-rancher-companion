package dev.frosthaven.ranchercompanion.client.screen;

import dev.frosthaven.ranchercompanion.adventure.Hazard;
import dev.frosthaven.ranchercompanion.adventure.Route.Node;
import dev.frosthaven.ranchercompanion.adventure.Route.NodeType;
import dev.frosthaven.ranchercompanion.adventure.Route.Quest;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/**
 * A route drawn as a chain (spec, "Drekki Adventure Board": the board screen): each stop a framed 16 px picture, the
 * frame's color its kind (fight red, gathering green, hazard orange, travel blue with boots, the destination teal under
 * a flag),
 * arrows between them. A corner badge on a stop says whether its hazards are met: red open, green countered by the
 * party, amber before a party is picked. Pictures only; names and explanations are the stop list's and the hovers'.
 */
final class BoardChain {
    private BoardChain() {}

    /** a stop's frame, its picture inside, and the step from one stop to the next (the arrow between) */
    static final int CELL = 20, ICON = 16, STEP = 25;
    static final int FIGHT = 0xFFC4473F, GATHER = 0xFF5FA83A, HAZARD = 0xFFE0892E, TRAVEL = 0xFF4F86E0, GOAL = Art.GLOW;
    /** the selected route's frame */
    static final int PICKED = 0xFFF2C94C;

    enum Badge { NONE, NEUTRAL, OPEN, COUNTERED }

    /** a stop kind's frame color */
    static int color(NodeType t) {
        return switch (t) { case FIGHT -> FIGHT; case GATHER -> GATHER; case HAZARD -> HAZARD; case TRAVEL -> TRAVEL; case DESTINATION -> GOAL; };
    }

    /** a stop's picture: a fight's foe when a hazard names one, a hazard stop's first hazard, the destination's place */
    static ItemStack icon(Quest q, Node n) {
        return switch (n.type()) {
            case FIGHT -> {
                for (Hazard h : n.hazards()) if (foe(h)) yield BoardIcons.hazard(h);
                yield new ItemStack(Items.IRON_SWORD);
            }
            case HAZARD -> n.hazards().isEmpty() ? new ItemStack(Items.TRIPWIRE_HOOK) : BoardIcons.hazard(n.hazards().get(0));
            case GATHER -> new ItemStack(Items.WHEAT);
            case TRAVEL -> new ItemStack(Items.LEATHER_BOOTS);
            case DESTINATION -> BoardIcons.place(q);
        };
    }

    /** a hazard that is a kind of mob: a fight's foe */
    static boolean foe(Hazard h) {
        return h == Hazard.CREEPERS || h == Hazard.ENDERMEN || h == Hazard.HOGLINS || h == Hazard.PIGLINS || h == Hazard.GHASTS;
    }

    /** one framed stop with its top left at x, y: a dark edge, the kind's 2 px frame, a dark inside tinted by it, the picture */
    static void cell(GuiGraphics g, int x, int y, int color, ItemStack icon) {
        g.fill(x, y, x + CELL, y + CELL, color);
        g.renderOutline(x, y, CELL, CELL, 0xFF0E0810);
        int inner = 0xFF000000 | dev.frosthaven.ranchercompanion.look.Palette.shade(color & 0xFFFFFF, -.78);
        g.fill(x + 2, y + 2, x + CELL - 2, y + CELL - 2, inner);
        g.fill(x + 1, y + 1, x + CELL - 1, y + 2, 0x40FFFFFF);  /* lit from the top */
        g.renderItem(icon, x + 2, y + 2);
    }

    /** a stop not reached yet, or a route not taken: dimmed */
    static void dim(GuiGraphics g, int x, int y) {
        g.pose().pushPose();
        g.pose().translate(0, 0, 200);
        g.fill(x, y, x + CELL, y + CELL, 0x99170E1B);
        g.pose().popPose();
    }

    /** the arrow from a stop to the next, in the gap after the cell at x */
    private static final String[] ARROW = {"X...", "XX..", ".XX.", "..XX", ".XX.", "XX..", "X..."};

    static void arrow(GuiGraphics g, int x, int y, int color) { glyph(g, ARROW, x + CELL + 1, y + (CELL - ARROW.length) / 2, color); }

    /** the destination's flag, 7 x 7, standing on its frame's top left corner (the hazard badge has the right one) */
    private static final String[] FLAG = {"XFFFF..", "XFFFFF.", "XFFFF..", "X......", "X......", "X......", "X......"};

    static void flag(GuiGraphics g, int x, int y) {
        g.pose().pushPose();
        g.pose().translate(0, 0, 250);
        for (int r = 0; r < FLAG.length; r++)
            for (int c = 0; c < 7; c++) {
                char ch = FLAG[r].charAt(c);
                if (ch != '.') g.fill(x + 1 + c, y - 5 + r, x + 2 + c, y - 4 + r, ch == 'X' ? Art.THREAD : GOAL);
            }
        g.pose().popPose();
    }

    /** the hazard badge on a stop's top right corner, 7 x 7: a tick on green (all countered), a mark on red (one is open),
     *  a mark on amber (hazards, no party yet) */
    private static final String[] MARK = {"..X..", "..X..", "..X..", ".....", "..X.."};
    private static final String[] TICK = {"....X", "...XX", "X.XX.", "XXX..", ".X..."};

    static void badge(GuiGraphics g, int x, int y, Badge b) {
        if (b == Badge.NONE) return;
        int bx = x + CELL - 6, by = y - 1, bg = b == Badge.COUNTERED ? 0xFF3E7A2A : b == Badge.OPEN ? 0xFFB0302A : 0xFFC08A2A;
        g.pose().pushPose();
        g.pose().translate(0, 0, 250);
        g.fill(bx, by, bx + 7, by + 7, bg);
        g.renderOutline(bx, by, 7, 7, 0xFF0E0810);
        glyph(g, b == Badge.COUNTERED ? TICK : MARK, bx + 1, by + 1, 0xFFFFFFFF);
        g.pose().popPose();
    }

    /** a stop where a member is at home (its astral ground): a small house, 7 x 6, inside the frame's bottom left corner,
     *  in the astral's iris color on a dark edge */
    private static final String[] HOME = {"...X...", "..XXX..", ".XXXXX.", "XXXXXXX", ".XX.XX.", ".XX.XX."};

    static void home(GuiGraphics g, int x, int y, int astral) {
        int c = 0xFF000000 | dev.frosthaven.ranchercompanion.look.Astral.iris(astral), hx = x + 1, hy = y + CELL - 7;
        g.pose().pushPose();
        g.pose().translate(0, 0, 250);
        for (int r = 0; r < HOME.length; r++)
            for (int k = 0; k < 7; k++)
                if (HOME[r].charAt(k) == 'X') g.fill(hx + k - 1, hy + r - 1, hx + k + 2, hy + r + 2, 0xFF0E0810);
        glyph(g, HOME, hx, hy, c);
        g.pose().popPose();
    }

    /** the party's place on the route: a pointer above the stop, 7 x 4 */
    private static final String[] HERE = {"XXXXXXX", ".XXXXX.", "..XXX..", "...X..."};

    static void here(GuiGraphics g, int x, int y, int color) { glyph(g, HERE, x + (CELL - 7) / 2, y - 6, color); }

    static void glyph(GuiGraphics g, String[] rows, int x, int y, int color) {
        for (int r = 0; r < rows.length; r++)
            for (int c = 0; c < rows[r].length(); c++) if (rows[r].charAt(c) == 'X') g.fill(x + c, y + r, x + c + 1, y + r + 1, color);
    }
}
