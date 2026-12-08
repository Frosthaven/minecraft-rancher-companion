package dev.frosthaven.ranchercompanion.client.screen;

import dev.frosthaven.ranchercompanion.entity.DrekkiEntity;
import dev.frosthaven.ranchercompanion.life.Ranks;
import java.util.List;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;

/**
 * The drekki screen's Stats view (spec, Drekki stats; 0.11.0): four rows, each the stat's icon, its name and its rank
 * letter large in the rank's color; the hover says what the stat changes and the rank in words. Above them the coat that
 * sets the budget (CoatLine). No numbers anywhere.
 */
final class StatsView {
    private StatsView() {}

    static final int ROW = 13, TOP = 26, COAT_GAP = 2;

    /** draws the view in the info well (x, w: its left and width, screen-relative); returns the tooltip under the mouse */
    static List<Component> draw(GuiGraphics g, Font font, DrekkiEntity d, int x, int w, int rx, int ry, java.util.function.BiConsumer<String, int[]> spot) {
        int[] ranks = d.ranksSeen();  /* null: none sent yet (or an older server): dashes, no letters */
        /* the coat that sets the budget, on top (CoatLine, the same line as Details) */
        List<Component> tip = CoatLine.draw(g, font, d.lineage(), d.rareBloodSeen(), w, x, TOP, rx, ry, spot);
        for (Ranks.Stat s : Ranks.Stat.values()) {
            int y = TOP + CoatLine.H + COAT_GAP + s.ordinal() * ROW, rank = ranks == null ? Ranks.B : ranks[s.ordinal()];
            boolean hover = Art.in(rx, ry, x, y - 1, w, ROW);
            if (hover) g.fill(x - 2, y - 1, x + w, y + ROW - 1, Art.HOVER);
            StatArt.icon(g, s, x, y + 1, Art.THREAD);
            g.drawString(font, StatArt.name(s), x + 12, y + 2, Art.THREAD, false);
            if (ranks != null) StatArt.letter(g, font, rank, x + w - 12, y, 1.5f);
            else g.drawString(font, "-", x + w - 10, y + 2, Art.DIM, false);
            spot.accept("stat_" + s.name().toLowerCase(java.util.Locale.ROOT), new int[]{x, y - 1, w, ROW});
            if (hover) tip = ranks != null ? StatArt.tip(s, rank) : List.of(StatArt.name(s));
        }
        return tip;
    }
}
