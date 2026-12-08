package dev.frosthaven.ranchercompanion.client.screen;

import dev.frosthaven.ranchercompanion.life.Ranks;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;

/**
 * Rare blood's star (Shane, 2026-12-08) with its own hover, "Rare Blood" then what it means: yellow, awake (a pure coat
 * or a rare line); gray, carried and dormant; a hollow yellow outline, a preview where one parent carries (possible). Drawn in the coat line (Details, Stats, the breeding preview) and, small, by a roster row's letters and a
 * breeding parent's panel (those two may go: each is one call).
 */
public final class BloodStar {
    private BloodStar() {}

    /** none; carried and awake (pure coat or rare line); carried, dormant; a preview with one carrier parent */
    public static final int NONE = 0, AWAKE = 1, DORMANT = 2, POSSIBLE = 3;
    static final int YELLOW = 0xFF000000 | ChatFormatting.YELLOW.getColor(), GRAY = 0xFF000000 | ChatFormatting.GRAY.getColor();
    static final String STAR = "\u2605", HOLLOW = "\u2606";

    /** a drekki of this line that does or does not carry */
    public static int of(boolean carries, int line) { return !carries ? NONE : Ranks.bloodAwake(line, true) ? AWAKE : DORMANT; }

    public static int width(Font font) { return font.width(STAR); }

    /** draws the star at x, y; its tooltip when the mouse is on it, else null */
    public static List<Component> draw(GuiGraphics g, Font font, int kind, int x, int y, int mx, int my) { return draw(g, font, kind, x, y, mx, my, false); }

    /** the same, with the text shadow (on MineColonies' light paper) */
    public static List<Component> draw(GuiGraphics g, Font font, int kind, int x, int y, int mx, int my, boolean shadow) {
        if (kind == NONE) return null;
        g.drawString(font, kind == POSSIBLE ? HOLLOW : STAR, x, y, kind == DORMANT ? GRAY : YELLOW, shadow);
        return Art.in(mx, my, x - 1, y - 1, width(font) + 2, 10) ? tip(kind) : null;
    }

    static List<Component> tip(int kind) {
        String k = kind == AWAKE ? "awake" : kind == DORMANT ? "dormant" : "possible";
        int c = (kind == DORMANT ? GRAY : YELLOW) & 0xFFFFFF;
        return List.of(Component.translatable("screen.rancher_companion.drekki.blood").withStyle(st -> st.withColor(c)),
            Component.translatable("screen.rancher_companion.drekki.blood." + k).withStyle(ChatFormatting.GRAY));
    }
}
