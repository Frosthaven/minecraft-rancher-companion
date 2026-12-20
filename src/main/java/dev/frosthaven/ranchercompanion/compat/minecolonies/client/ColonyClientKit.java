package dev.frosthaven.ranchercompanion.compat.minecolonies.client;

import com.ldtteam.blockui.BOScreen;
import com.ldtteam.blockui.controls.Button;
import com.minecolonies.api.colony.IColonyManager;
import dev.frosthaven.ranchercompanion.compat.minecolonies.ColonyCompat;
import dev.frosthaven.ranchercompanion.compat.minecolonies.DrekkiModuleView;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;

/** Client helpers for the in-game colony scene (client/SelfTestColonies): MineColonies' windows, our tab, its buttons */
public final class ColonyClientKit {
    private ColonyClientKit() {}

    static Object window() { return Minecraft.getInstance().screen instanceof BOScreen s ? s.getWindow() : null; }

    /** a MineColonies window is open */
    public static boolean anyWindow() { return window() != null; }

    public static boolean townHallWindow() { return window() != null && TownHallButton.townHall(window().getClass()); }

    /** the hut's Drekki tab, as its tab icon opens it */
    public static boolean openTab(BlockPos hut) {
        var mc = Minecraft.getInstance();
        var view = IColonyManager.getInstance().getBuildingView(mc.level.dimension(), hut);
        if (view == null || ColonyCompat.DREKKI == null) return false;
        DrekkiModuleView m = view.getModuleView(ColonyCompat.DREKKI);
        if (m == null) return false;
        m.getWindow().open();
        return true;
    }

    public static DrekkiWindow tab() { return window() instanceof DrekkiWindow w ? w : null; }

    /** the hut's tab icon is among its window's tabs: the main window lists our module */
    public static boolean tabListed(BlockPos hut) {
        var mc = Minecraft.getInstance();
        var view = IColonyManager.getInstance().getBuildingView(mc.level.dimension(), hut);
        return view != null && ColonyCompat.DREKKI != null && view.getModuleView(ColonyCompat.DREKKI) != null;
    }

    /** the tab's Hire, as clicking it */
    public static boolean pressHire() {
        DrekkiWindow w = tab();
        if (w == null) return false;
        Button b = w.findPaneOfTypeByID("hire", Button.class);
        if (b == null || !b.isEnabled()) return false;
        w.onButtonClicked(b);
        return true;
    }

    /** the sort icons on the open hut tab, or on the town hall's Drekki view */
    public static SortPane hutSort() { DrekkiWindow w = tab(); return w == null ? null : w.sortPane(); }
    public static SortPane hallSort() { return TownHallDrekki.sortPane(); }

    public static int hiredShown() { DrekkiWindow w = tab(); return w == null ? -1 : w.hiredCount(); }

    public static String why() { DrekkiWindow w = tab(); return w == null ? "" : w.whyText(); }

    /** the town hall's Citizens page, as its bookmark opens it */
    public static void openCitizensPage() {
        if (window() instanceof com.minecolonies.core.client.gui.AbstractWindowSkeleton w) {
            var b = w.findPaneOfTypeByID("citizens", com.ldtteam.blockui.controls.Button.class);
            if (b != null) w.onButtonClicked(b);
        }
    }

    public static boolean citizensPage() { return TownHallDrekki.citizensPage(window()) && TownHallDrekki.installed(); }

    public static void toggle(boolean drekki) { TownHallDrekki.show(drekki); }

    public static boolean drekkiShown() { return TownHallDrekki.drekkiShown(); }

    public static String paneAt(int x, int y) { return TownHallDrekki.paneAt(x, y); }

    public static int listRows() { return TownHallDrekki.rows(); }

    /** the screen spot (GUI coordinates) of the open window's first pane with this id (a list row's too), its middle,
     *  or null: its offset summed up through its parents, plus the centered window's place on the screen */
    public static int[] spotOf(String id) {
        if (!(window() instanceof com.ldtteam.blockui.views.BOWindow w)) return null;
        com.ldtteam.blockui.Pane p = w.findPaneByID(id);
        if (p == null) return null;
        int x = p.getWidth() / 2, y = p.getHeight() / 2;
        for (com.ldtteam.blockui.Pane q = p; q != null; q = q.getParent()) { x += q.getX(); y += q.getY(); }
        var mc = Minecraft.getInstance();  /* the window sits centered on the screen (its own x and y are 0) */
        x += (mc.getWindow().getGuiScaledWidth() - w.getWidth()) / 2;
        y += (mc.getWindow().getGuiScaledHeight() - w.getHeight()) / 2;
        return new int[]{x, y};
    }

    /** the text of a Text pane in the open BlockUI window ("" when none) */
    public static String paneText(String id) {
        if (!(window() instanceof com.ldtteam.blockui.views.BOWindow w)) return "";
        return w.findPaneByID(id) instanceof com.ldtteam.blockui.controls.Text t && t.getText() != null ? t.getText().getString() : "";
    }
}
