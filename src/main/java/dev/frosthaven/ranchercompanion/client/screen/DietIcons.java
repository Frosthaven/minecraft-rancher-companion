package dev.frosthaven.ranchercompanion.client.screen;

import dev.frosthaven.ranchercompanion.life.DietPick;
import dev.frosthaven.ranchercompanion.look.Diet;
import dev.frosthaven.ranchercompanion.net.PupDiets;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/**
 * A pup's diet pick on screen (spec, Pup diet pick): the Random die and the four diets' icons (the trough plaques'
 * foods: porkchop, cooked chicken, wheat seeds, carrot), the drekki screen's selector row, and the roster's mark.
 */
public final class DietIcons {
    private DietIcons() {}

    /** a selector cell: 11 x 11, its 9 x 9 icon inside a 1 px rim; cells 1 px apart */
    public static final int CELL = 11, STEP = 12, ICON = 9;

    /** the plaques' foods, by Diet index */
    private static final ItemStack[] FOOD = {new ItemStack(Items.PORKCHOP), new ItemStack(Items.COOKED_CHICKEN), new ItemStack(Items.WHEAT_SEEDS), new ItemStack(Items.CARROT)};

    /** a die, 9 x 9 (Random): F its face, P a pip, S its shaded edge */
    private static final String[] DIE = {".FFFFFFF.", "FFFFFFFFS", "FFPFFFPFS", "FFFFFFFFS", "FFFFPFFFS", "FFFFFFFFS", "FFPFFFPFS", "FFFFFFFFS", ".SSSSSSS."};

    static void die(GuiGraphics g, int x, int y) {
        for (int r = 0; r < 9; r++)
            for (int c = 0; c < 9; c++) {
                char ch = DIE[r].charAt(c);
                if (ch != '.') g.fill(x + c, y + r, x + c + 1, y + r + 1, ch == 'F' ? 0xFFF4F0E0 : ch == 'P' ? 0xFF3A2619 : 0xFFB8AC90);
            }
    }

    /** a pick's icon, 9 x 9: the die for Random, else its diet's food */
    public static void icon(GuiGraphics g, int x, int y, int pick) {
        if (pick == DietPick.RANDOM) { die(g, x, y); return; }
        g.pose().pushPose();
        g.pose().translate(x, y, 0);
        g.pose().scale(ICON / 16f, ICON / 16f, 1);
        g.renderItem(FOOD[pick - 1], 0, 0);
        g.pose().popPose();
    }

    /** a pick's name: "Random" or the diet's */
    public static Component name(int pick) {
        return pick == DietPick.RANDOM ? Component.translatable("screen.rancher_companion.drekki.diet_pick.random") : Component.literal(Diet.of(pick - 1).label);
    }

    /** a pick's hover: its name, what it eats, and the reason when the viewer may not pick */
    public static List<Component> tip(int pick, Component locked) {
        String key = pick == DietPick.RANDOM ? "random" : Diet.of(pick - 1).name().toLowerCase(java.util.Locale.ROOT);
        Component desc = Component.translatable("screen.rancher_companion.drekki.diet_pick." + key + ".desc").withStyle(ChatFormatting.GRAY);
        return locked == null ? List.of(name(pick).copy().withStyle(ChatFormatting.WHITE), desc)
            : List.of(name(pick).copy().withStyle(ChatFormatting.WHITE), desc, locked.copy().withStyle(ChatFormatting.RED));
    }

    /** the whole selector's width: Random and the four diets */
    public static int width() { return (Diet.values().length + 1) * STEP - 1; }

    /**
     * The selector row at x, y (its cells' top): every pick in a sunk cell, the current one rimmed green, the hovered one
     * rimmed in thread; dimmed when the viewer may not pick. Returns the hovered pick, or -1.
     */
    public static int selector(GuiGraphics g, int x, int y, int current, boolean live, int rx, int ry) {
        int over = -1;
        for (int p = 0; p <= Diet.values().length; p++) {
            int cx = x + p * STEP;
            boolean hover = Art.in(rx, ry, cx, y, CELL, CELL);
            if (hover) over = p;
            g.fill(cx, y, cx + CELL, y + CELL, Art.SUNK);
            g.renderOutline(cx, y, CELL, CELL, p == current ? Art.ON : hover && live ? Art.THREAD : Art.EDGE);
            icon(g, cx + 1, y + 1, p);
            if (!live) {
                g.pose().pushPose();
                g.pose().translate(0, 0, 250);  /* over the item icons */
                g.fill(cx + 1, y + 1, cx + CELL - 1, y + CELL - 1, 0x99170e1b);
                g.pose().popPose();
            }
        }
        return over;
    }

    // ---- the roster's marks ----

    /** the last PupDiets the server sent */
    private static PupDiets roster;

    public static void roster(PupDiets m) { roster = m; }

    /** a roster pup's pick at this hatchery, -1 when not sent */
    static int rosterPick(net.minecraft.core.BlockPos pos, java.util.UUID id) { return roster != null && roster.pos().equals(pos) ? roster.of(id) : -1; }

    /** a roster row's mark, 9 x 9: its pick's icon; its name and food on hover. True when hovered */
    static boolean mark(GuiGraphics g, int x, int y, int pick, int mx, int my) {
        icon(g, x, y, pick);
        return Art.in(mx, my, x, y, ICON, ICON);
    }
}
