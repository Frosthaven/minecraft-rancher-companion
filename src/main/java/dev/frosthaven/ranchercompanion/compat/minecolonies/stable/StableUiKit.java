package dev.frosthaven.ranchercompanion.compat.minecolonies.stable;

import com.ldtteam.blockui.BOScreen;
import com.ldtteam.blockui.Pane;
import com.ldtteam.blockui.controls.Tooltip;
import com.minecolonies.api.colony.IColonyManager;
import dev.frosthaven.ranchercompanion.compat.minecolonies.client.RankStrip;
import dev.frosthaven.ranchercompanion.compat.minecolonies.stable.client.StableWindow;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;

/**
 * The stable UI self test's client side (client/SelfTestStableUi): spots of the Stable tab's grid heads and ticks, a rank
 * letter, and the hire window's skill line, in GUI coordinates for the cursor; the hover text each holds now.
 */
public final class StableUiKit {
    private StableUiKit() {}

    private static BOScreen screen() { return Minecraft.getInstance().screen instanceof BOScreen s ? s : null; }

    /** a spot in the open BlockUI window's own coordinates, as a GUI spot: BlockUI centers the window in the framebuffer
     *  at its own render scale, which is not the game's GUI scale */
    static int[] gui(int wx, int wy) {
        BOScreen s = screen();
        if (s == null) return null;
        double r = s.getRenderScale(), mc = s.getVanillaGuiScale();
        var w = s.getWindow();
        int fw = Math.max(Minecraft.getInstance().getWindow().getWidth(), 320), fh = Math.max(Minecraft.getInstance().getWindow().getHeight(), 240);
        double sx = Math.floor((fw - w.getWidth() * r) / 2), sy = Math.floor((fh - w.getHeight() * r) / 2);
        return new int[]{(int) Math.round((sx + wx * r) / mc), (int) Math.round((sy + wy * r) / mc)};
    }

    /** a pane's spot (offset in it) in window coordinates, summed up through its parents */
    private static int[] in(Pane p, int ox, int oy) {
        int x = ox, y = oy;
        for (Pane q = p; q != null; q = q.getParent()) { x += q.getX(); y += q.getY(); }
        return gui(x, y);
    }

    private static StableWindow tab() { return screen() != null && screen().getWindow() instanceof StableWindow w ? w : null; }

    /** group g's head (row -1) or row i's tick in the Stable tab's grid, as a GUI spot */
    public static int[] gridSpot(int i, int g) {
        StableWindow w = tab();
        if (w == null) return null;
        int[] s = w.gridSpot(i, g);
        return gui(s[0], s[1]);
    }

    public static List<String> gridTip() { StableWindow w = tab(); return w == null ? List.of() : w.gridTip(); }

    private static RankStrip strip() {
        StableWindow w = tab();
        if (w == null) return null;
        var holder = w.findPaneOfTypeByID("ranks", com.ldtteam.blockui.views.View.class);
        return holder == null || holder.getChildren().isEmpty() ? null : (RankStrip) holder.getChildren().get(0);
    }

    /** the first drekki row's last rank letter, as a GUI spot */
    public static int[] rankSpot() {
        RankStrip s = strip();
        if (s == null || s.shown() == 0) return null;
        return in(s, s.getWidth() - 5, s.getHeight() / 2);
    }

    public static List<String> rankTip() { RankStrip s = strip(); return s == null ? List.of() : s.tipText(); }

    /** MineColonies' hire window for the hut, as its Hire workers button opens it */
    public static boolean openHire(BlockPos hut) {
        var mc = Minecraft.getInstance();
        var v = IColonyManager.getInstance().getBuildingView(mc.level.dimension(), hut);
        if (v == null) return false;
        new com.minecolonies.core.client.gui.WindowHireWorker(v.getColony(), hut).open();
        return true;
    }

    public static boolean hireShown() { return screen() != null && screen().getWindow() instanceof com.minecolonies.core.client.gui.WindowHireWorker; }

    private static Pane attributes() {
        return screen() == null ? null : screen().getWindow().findPaneByID("attributes");
    }

    /** the first candidate's skill line (its left part), as a GUI spot */
    public static int[] hireSkillSpot() { Pane p = attributes(); return p == null ? null : in(p, 20, 4); }

    /** the skill line's hover text (MineColonies' own tooltip) */
    public static String hireSkillTip() {
        Pane p = attributes();
        return p != null && p.getHoverPane() instanceof Tooltip t && t.getText() != null ? t.getText().getString() : "";
    }
}
