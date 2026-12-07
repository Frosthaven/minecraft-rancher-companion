package dev.frosthaven.ranchercompanion.compat.minecolonies.stable;

import com.ldtteam.blockui.BOScreen;
import com.minecolonies.api.colony.IColony;
import com.minecolonies.api.colony.IColonyManager;
import com.minecolonies.api.colony.buildings.IBuilding;
import dev.frosthaven.ranchercompanion.compat.minecolonies.ColonyTestKit;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;

/**
 * The real-game Drekki Stable scene's helpers (client/SelfTestStable, with MineColonies loaded): the colony and the
 * stable on the server side, the hut window's tabs on the client side. Everything crosses as Object or plain types, so
 * the scene's class never names a MineColonies type.
 */
public final class StableSelfKit {
    private StableSelfKit() {}

    /** a fresh colony: an earlier run's colonies in this world go first */
    public static Object colony(ServerLevel l, BlockPos hall, ServerPlayer p) {
        for (IColony c : java.util.List.copyOf(IColonyManager.getInstance().getColonies(l))) ColonyTestKit.delete(c);
        return ColonyTestKit.colony(l, hall, p);
    }

    public static Object tower(ServerLevel l, Object colony, BlockPos at) { return ColonyTestKit.guardTower(l, (IColony) colony, at, 1); }

    /** a rancher hired at the stable, arriving at the yard's way in (a citizen walks in from the colony) */
    public static void rancher(ServerLevel l, Object stable) { rancher(l, stable, false); }

    /** the same, standing in the stall (the real-game scene: there the rancher did not find its way in from the yard in
     *  that world, where the GameTest's does; see spec, Part 2 as built) */
    public static void rancher(ServerLevel l, Object stable, boolean inside) {
        StableBuilding b = (StableBuilding) stable;
        var data = b.getColony().getCitizenManager().createAndRegisterCivilianData();
        b.getModule(StableCompat.WORK).assignCitizen(data);
        b.getColony().getCitizenManager().spawnOrCreateCitizen(data, l, b.hatchery().offset(0, 0, inside ? 3 : 18));
    }

    /** an item into the stable's hut (a delivery) */
    public static void deliver(Object stable, net.minecraft.world.item.ItemStack s) { StableTestKit.stock(stable, s); }

    /** where the rancher is, or null */
    public static BlockPos rancherAt(Object stable) {
        var m = ((StableBuilding) stable).getModule(StableCompat.WORK);
        if (m == null || m.getAssignedCitizen().isEmpty()) return null;
        return m.getAssignedCitizen().get(0).getEntity().map(e -> e.blockPosition()).orElse(null);
    }

    /** the rancher as the server sees it, for the scene's log: entity, job, AI state, the hut's stock, the troughs */
    public static String rancherInfo(Object stable) {
        StableBuilding b = (StableBuilding) stable;
        var m = b.getModule(StableCompat.WORK);
        if (m == null || m.getAssignedCitizen().isEmpty()) return "no rancher";
        var data = m.getAssignedCitizen().get(0);
        var job = data.getJob();
        var ai = job instanceof RancherJob rj ? rj.getWorkerAI() : null;
        var l = (ServerLevel) b.getColony().getWorld();
        String nav = data.getEntity().map(e -> "nav done " + e.getNavigation().isDone() + " to " + (e.getNavigation().getTargetPos() == null ? "none" : e.getNavigation().getTargetPos().toShortString())
            + ", corners " + b.getCorners().getA().toShortString() + " / " + b.getCorners().getB().toShortString() + ", hut " + b.getPosition().toShortString()).orElse("");
        return nav + "; entity " + data.getEntity().map(e -> e.blockPosition().toShortString()).orElse("none") + ", job " + (job == null ? "none" : job.getClass().getSimpleName())
            + ", state " + (ai == null ? "none" : ai.getState()) + ", serving " + StableFood.serving(l, b) + ", hut carrots "
            + com.minecolonies.api.util.InventoryUtils.hasItemInProvider(b, s -> s.is(net.minecraft.world.item.Items.CARROT));
    }

    // ---- the client: the hut window and its tabs ----

    static Object window() { return Minecraft.getInstance().screen instanceof BOScreen s ? s.getWindow() : null; }

    public static boolean anyWindow() { return window() != null; }

    private static com.minecolonies.api.colony.buildings.views.IBuildingView view(BlockPos hut) {
        var mc = Minecraft.getInstance();
        return IColonyManager.getInstance().getBuildingView(mc.level.dimension(), hut);
    }

    /** our Stable tab, as its icon opens it */
    public static boolean openStableTab(BlockPos hut) {
        var v = view(hut);
        var m = v == null ? null : v.getModuleView(StableCompat.STABLE);
        if (m == null) return false;
        m.getWindow().open();
        return true;
    }

    /** the Settings tab (the colour) */
    public static boolean openSettingsTab(BlockPos hut) {
        var v = view(hut);
        var m = v == null ? null : v.getModuleView(StableCompat.SETTINGS);
        if (m == null) return false;
        m.getWindow().open();
        return true;
    }

    public static boolean stableTabShown() { return window() instanceof dev.frosthaven.ranchercompanion.compat.minecolonies.stable.client.StableWindow; }

    public static int stableRows() { return window() instanceof dev.frosthaven.ranchercompanion.compat.minecolonies.stable.client.StableWindow w ? w.rows() : -1; }

    public static boolean settingsShown() { return window() != null && window().getClass().getSimpleName().contains("Setting"); }

    public static int level(Object stable) { return ((IBuilding) stable).getBuildingLevel(); }
}
