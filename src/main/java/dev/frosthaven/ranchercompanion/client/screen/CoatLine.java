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

    /** draws the line at x, y (screen-relative, as the caller draws); its width goes to spot; the tooltip under the mouse
     *  (the star's own, or the coat's) or null */
    static List<Component> draw(GuiGraphics g, Font font, Lineage line, boolean blood, int maxW, int x, int y, int rx, int ry, java.util.function.BiConsumer<String, int[]> spot) {
        return draw(g, font, line, null, name(line), Art.THREAD, BloodStar.of(blood, line.index()), maxW, true, x, y, rx, ry, spot);
    }

    /** the same line with its own name: the breeding preview's "Any Vivid" (a swatch of the line shown now), "Either"
     *  (two swatches: a rare line's pairing) or "Unknown" (swatch null: no swatch, the name dim); blood: a BloodStar kind
     *  (before the swatch); maxW: the room it has (0: any), a longer name is cut with "..." (the hover has it whole);
     *  label: "Coat:" first (the breeding preview leaves it out: its panel is too narrow for a pure name with the star) */
    static List<Component> draw(GuiGraphics g, Font font, Lineage swatch, Lineage second, Component name, int color, int blood, int maxW, boolean label, int x, int y, int rx, int ry, java.util.function.BiConsumer<String, int[]> spot) {
        int sx = x;
        if (label) {
            Component l = Component.translatable("screen.rancher_companion.drekki.coat", "");
            g.drawString(font, l, x, y, Art.THREAD, false);
            sx += font.width(l);
        }
        List<Component> starTip = null;
        if (blood != BloodStar.NONE) {  /* the star's own hover area: spot "blood" */
            starTip = BloodStar.draw(g, font, blood, sx, y, rx, ry);
            spot.accept("blood", new int[]{sx - 1, y - 1, BloodStar.width(font) + 2, H});
            sx += BloodStar.width(font) + 3;
        }
        for (Lineage sw : new Lineage[]{swatch, second}) {
            if (sw == null) continue;
            g.fill(sx, y, sx + 8, y + 8, 0xFF000000 | sw.fur());
            g.renderOutline(sx, y, 8, 8, 0xFF000000 | sw.trim());
            sx += 11;
        }
        int room = maxW > 0 ? maxW - (sx - x) : font.width(name);
        Art.nameCut(g, font, name, sx, y, room, color);
        int w = sx + Math.min(room, font.width(name)) - x;
        spot.accept("coat", new int[]{x, y - 1, w, H});
        if (starTip != null) return starTip;
        if (!Art.in(rx, ry, x, y - 1, w, H)) return null;
        return List.of(swatch == null ? name : name.copy().withStyle(st -> st.withColor(swatch.fur())),
            Component.translatable("screen.rancher_companion.drekki.coat.tip").withStyle(ChatFormatting.GRAY));
    }
}
