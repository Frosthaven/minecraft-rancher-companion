package dev.frosthaven.ranchercompanion.compat.minecolonies.client;

import com.ldtteam.blockui.BOGuiGraphics;
import com.ldtteam.blockui.Pane;
import com.ldtteam.blockui.views.View;
import dev.frosthaven.ranchercompanion.client.screen.BloodStar;
import dev.frosthaven.ranchercompanion.client.screen.StatArt;
import dev.frosthaven.ranchercompanion.life.Ranks;
import java.util.List;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;

/**
 * A drekki's four rank letters in a MineColonies row (the Drekki tab's hired rows, the Stable tab's rows), as the
 * hatchery roster shows them: the rare blood star first where it applies, then the letters in stat order in the rank
 * colors, on a chip of the mod's own panel color (the colors are made for it; MineColonies' paper washed out D and the
 * gray star). Hover: a letter names its stat and rank, the star gives the Rare Blood tooltip.
 * Nothing drawn without ranks (an older server, or none sent yet).
 */
public final class RankStrip extends Pane {
    /** the chip's padding each side */
    static final int PAD = 3;
    /** the room it takes at most: the chip around the star, a gap and four letters */
    public static final int W = PAD + 11 + StatArt.STRIP_W + PAD - 2;

    private int[] ranks;
    private int blood;
    private final PaneTip tip = new PaneTip();

    /** this row's strip in its holder view (made once per row pane), filled from the last RowRanks for this hut */
    public static RankStrip put(View holder, BlockPos hut, UUID id) {
        RankStrip s = holder.getChildren().isEmpty() ? null : (RankStrip) holder.getChildren().get(0);
        if (s == null) {
            s = new RankStrip();
            s.setSize(holder.getWidth(), holder.getHeight());
            holder.addChild(s);
        }
        s.ranks = StatArt.rowRanks(hut, id);
        s.blood = s.ranks == null ? BloodStar.NONE : StatArt.rowBloodState(hut, id);
        return s;
    }

    /** the width it draws now (0 without ranks), so the name beside it can be cut to the rest */
    public int shown() { return ranks == null ? 0 : PAD + StatArt.STRIP_W + (blood != BloodStar.NONE ? 11 : 0) + PAD - 2; }

    @Override
    public void drawSelf(BOGuiGraphics g, double mx, double my) {
        List<Component> over = null;
        if (ranks == null) { tip.set(this, null); return; }
        int lx = x + width - (PAD - 2) - StatArt.STRIP_W + 1, ty = y + (height - 8) / 2 + 1;
        g.fill(x + width - shown(), y, x + width, y + height, StatArt.CHIP);  /* the chip: the roster's colors as they are */
        if (blood != BloodStar.NONE) over = BloodStar.draw(g, mc.font, blood, lx - 11, ty, (int) mx, (int) my);
        int cell = StatArt.strip(g, mc.font, ranks, lx, ty, StatArt.STRIP_STEP, (int) mx, (int) my);
        if (cell >= 0 && ty <= my && my < ty + 9) over = StatArt.cellTip(Ranks.Stat.values()[cell], ranks[cell]);
        tip.set(this, isPointInPane(mx, my) ? over : null);  /* BlockUI's tooltip (PaneTip), not the game's: see there */
    }

    /** the self test reads the hover text now */
    public List<String> tipText() { return tip.text(); }
}
