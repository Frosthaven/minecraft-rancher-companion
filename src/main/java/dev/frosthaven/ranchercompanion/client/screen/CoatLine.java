package dev.frosthaven.ranchercompanion.client.screen;

import dev.frosthaven.ranchercompanion.look.Lineage;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;

/**
 * A drekki's coat as one line (Shane, 2026-12-08; the Details and Stats views both draw it): "Coat:", a swatch of its
 * fur with its trim as the rim, then the bloodline and tier ("Moss Pure"), or a rare line's name ("Glowberry"). The
 * hover: the coat in its fur color, then why it matters to the stats.
 */
final class CoatLine {
    private CoatLine() {}

    static final int H = 10;

    /** "Moss Pure", "Slate Muted"; a rare line by its own name */
    static Component name(Lineage line) {
        if (line.rare()) return Component.literal(line.name());
        return Component.literal(Lineage.familyName(line.index() / Lineage.TIERS) + " " + tier(line.index() % Lineage.TIERS));
    }

    /** a purity tier's name, capitalized ("Vivid") */
    static String tier(int tier) { String t = Lineage.TIER_NAMES[tier]; return Character.toUpperCase(t.charAt(0)) + t.substring(1); }

    /** draws the line at x, y (screen-relative, as the caller draws); its width goes to spot; the tooltip under the mouse or null */
    static List<Component> draw(GuiGraphics g, Font font, Lineage line, boolean blood, int x, int y, int rx, int ry, java.util.function.BiConsumer<String, int[]> spot) {
        return draw(g, font, line, name(line), Art.THREAD, blood ? (dev.frosthaven.ranchercompanion.life.Ranks.bloodAwake(line.index(), true) ? AWAKE : DORMANT) : NONE, x, y, rx, ry, spot);
    }

    /** rare blood on the line: none; carried and awake (pure coat or rare line); carried and dormant; even odds (a preview) */
    static final int NONE = 0, AWAKE = 1, DORMANT = 2, ODDS = 3;
    /** with one of those: the hover line only, the star drawn by the caller (a narrow panel: the breeding preview) */
    static final int NO_STAR = 4;

    /** the same line with its own name: the breeding preview's "Any Vivid" (a swatch of the line shown now) or "Unknown"
     *  (swatch null: no swatch, the name dim) */
    static List<Component> draw(GuiGraphics g, Font font, Lineage swatch, Component name, int color, int x, int y, int rx, int ry, java.util.function.BiConsumer<String, int[]> spot) {
        return draw(g, font, swatch, name, color, NONE, x, y, rx, ry, spot);
    }

    /** the same with rare blood's star after the name (dim for even odds) and its line under the hover's */
    static List<Component> draw(GuiGraphics g, Font font, Lineage swatch, Component name, int color, int blood, int x, int y, int rx, int ry, java.util.function.BiConsumer<String, int[]> spot) {
        Component label = Component.translatable("screen.rancher_companion.drekki.coat", "");
        g.drawString(font, label, x, y, Art.THREAD, false);
        int sx = x + font.width(label);
        if (swatch != null) {
            g.fill(sx, y, sx + 8, y + 8, 0xFF000000 | swatch.fur());
            g.renderOutline(sx, y, 8, 8, 0xFF000000 | swatch.trim());
            sx += 11;
        }
        g.drawString(font, name, sx, y, color, false);
        int w = sx + font.width(name) - x;
        boolean star = (blood & NO_STAR) == 0;
        blood &= ~NO_STAR;
        if (blood != NONE && star) { StatArt.star(g, font, x + w + 3, y, blood == ODDS); w += 3 + font.width(StatArt.STAR); }
        spot.accept("coat", new int[]{x, y - 1, w, H});
        if (!Art.in(rx, ry, x, y - 1, w, H)) return null;
        List<Component> tip = new java.util.ArrayList<>(List.of(swatch == null ? name : name.copy().withStyle(st -> st.withColor(swatch.fur())),
            Component.translatable("screen.rancher_companion.drekki.coat.tip").withStyle(ChatFormatting.GRAY)));
        if (blood != NONE) tip.add(Component.translatable("screen.rancher_companion.drekki.blood." + (blood == AWAKE ? "awake" : blood == DORMANT ? "dormant" : "odds"))
            .withStyle(st -> st.withColor(StatArt.COLOR[4] & 0xFFFFFF)));
        return tip;
    }
}
