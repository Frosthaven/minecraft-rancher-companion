package dev.frosthaven.ranchercompanion.client.screen;

import dev.frosthaven.ranchercompanion.entity.DrekkiEntity;
import dev.frosthaven.ranchercompanion.life.Ranks;
import dev.frosthaven.ranchercompanion.look.Lineage;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;

/**
 * The drekki screen's Stats view (spec, Drekki stats; 0.11.0): five rows, each the stat's icon, its name and its rank
 * letter large in the rank's color; the hover says what the stat changes and the rank in words. Under them the coat that
 * sets the budget, as a swatch and its tier. No numbers anywhere.
 */
final class StatsView {
    private StatsView() {}

    static final int ROW = 13, TOP = 25, COAT_GAP = 2;

    /** draws the view in the info well (x, w: its left and width, screen-relative); returns the tooltip under the mouse */
    static List<Component> draw(GuiGraphics g, Font font, DrekkiEntity d, int x, int w, int rx, int ry, java.util.function.BiConsumer<String, int[]> spot) {
        int[] ranks = d.ranksSeen();
        if (ranks == null) ranks = Ranks.average();  /* an older server sends none: every drekki then is average */
        List<Component> tip = null;
        for (Ranks.Stat s : Ranks.Stat.values()) {
            int y = TOP + s.ordinal() * ROW, rank = ranks[s.ordinal()];
            boolean hover = Art.in(rx, ry, x, y - 1, w, ROW);
            if (hover) g.fill(x - 2, y - 1, x + w, y + ROW - 1, Art.HOVER);
            StatArt.icon(g, s, x, y + 1, Art.THREAD);
            g.drawString(font, StatArt.name(s), x + 12, y + 2, Art.THREAD, false);
            StatArt.letter(g, font, rank, x + w - 12, y, 1.5f);
            spot.accept("stat_" + s.name().toLowerCase(), new int[]{x, y - 1, w, ROW});
            if (hover) tip = StatArt.tip(s, rank);
        }
        /* the coat that sets the budget: a swatch of its fur and its tier (a rare line: its name); the why on hover */
        int y = TOP + Ranks.COUNT * ROW + COAT_GAP;
        Lineage line = d.lineage();
        Component label = Component.translatable("screen.rancher_companion.drekki.coat", "");
        g.drawString(font, label, x, y, Art.DIM, false);
        int sx = x + font.width(label);
        g.fill(sx, y, sx + 8, y + 8, 0xFF000000 | line.fur());
        g.renderOutline(sx, y, 8, 8, 0xFF000000 | line.trim());
        Component tier = line.rare() ? Component.translatable("screen.rancher_companion.drekki.coat.rare")
            : Component.translatable("screen.rancher_companion.drekki.coat." + Lineage.TIER_NAMES[line.index() % Lineage.TIERS]);
        g.drawString(font, tier, sx + 11, y, Art.THREAD, false);
        int cw = sx + 11 + font.width(tier) - x;
        spot.accept("coat", new int[]{x, y - 1, cw, 10});
        if (Art.in(rx, ry, x, y - 1, cw, 10)) tip = List.of(Component.literal(line.name()).withStyle(st -> st.withColor(line.fur())),
            Component.translatable("screen.rancher_companion.drekki.coat.tip").withStyle(ChatFormatting.GRAY));
        return tip;
    }
}
