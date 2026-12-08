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
        String tier = Lineage.TIER_NAMES[line.index() % Lineage.TIERS];
        return Component.literal(Lineage.familyName(line.index() / Lineage.TIERS) + " " + Character.toUpperCase(tier.charAt(0)) + tier.substring(1));
    }

    /** draws the line at x, y (screen-relative, as the caller draws); its width goes to spot; the tooltip under the mouse or null */
    static List<Component> draw(GuiGraphics g, Font font, Lineage line, int x, int y, int rx, int ry, java.util.function.BiConsumer<String, int[]> spot) {
        Component label = Component.translatable("screen.rancher_companion.drekki.coat", "");
        g.drawString(font, label, x, y, Art.THREAD, false);
        int sx = x + font.width(label);
        g.fill(sx, y, sx + 8, y + 8, 0xFF000000 | line.fur());
        g.renderOutline(sx, y, 8, 8, 0xFF000000 | line.trim());
        Component name = name(line);
        g.drawString(font, name, sx + 11, y, Art.THREAD, false);
        int w = sx + 11 + font.width(name) - x;
        spot.accept("coat", new int[]{x, y - 1, w, H});
        if (!Art.in(rx, ry, x, y - 1, w, H)) return null;
        return List.of(name.copy().withStyle(st -> st.withColor(line.fur())),
            Component.translatable("screen.rancher_companion.drekki.coat.tip").withStyle(ChatFormatting.GRAY));
    }
}
