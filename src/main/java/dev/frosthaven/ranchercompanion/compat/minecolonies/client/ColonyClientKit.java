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

    public static int hiredShown() { DrekkiWindow w = tab(); return w == null ? -1 : w.hiredCount(); }

    public static String why() { DrekkiWindow w = tab(); return w == null ? "" : w.whyText(); }

    public static boolean townHallButton() { return TownHallButton.shown(); }

    public static void pressTownHallButton() { TownHallButton.press(); }

    public static int listRows() { return Minecraft.getInstance().screen instanceof DrekkiColonyScreen s ? s.rows() : -1; }
}
