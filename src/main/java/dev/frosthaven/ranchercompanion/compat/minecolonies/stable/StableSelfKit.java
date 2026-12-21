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
    public static void rancher(ServerLevel l, Object stable, boolean inside) { rancher(l, stable, new BlockPos(0, 0, inside ? 3 : 18)); }

    /** a rancher hired at the stable, arriving at this spot (relative to the hatchery; north of the stall is -z) */
    public static void rancher(ServerLevel l, Object stable, BlockPos rel) {
        StableBuilding b = (StableBuilding) stable;
        var data = b.getColony().getCitizenManager().createAndRegisterCivilianData();
        b.getModule(StableCompat.WORK).assignCitizen(data);
        b.getColony().getCitizenManager().spawnOrCreateCitizen(data, l, b.hatchery().offset(rel));
    }

    /** the rancher put at this spot (as if it came from there) */
    public static void moveRancher(Object stable, BlockPos at) {
        var m = ((StableBuilding) stable).getModule(StableCompat.WORK);
        if (m != null && !m.getAssignedCitizen().isEmpty()) m.getAssignedCitizen().get(0).getEntity().ifPresent(e -> { e.getNavigation().stop(); e.teleportTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5); });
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
            + ", path " + pathInfo(e.getNavigation())
            + ", corners " + b.getCorners().getA().toShortString() + " / " + b.getCorners().getB().toShortString() + ", hut " + b.getPosition().toShortString()).orElse("");
        return nav + "; entity " + data.getEntity().map(e -> e.blockPosition().toShortString()).orElse("none") + ", job " + (job == null ? "none" : job.getClass().getSimpleName())
            + ", state " + (ai == null ? "none" : ai.getState()) + ", serving " + StableFood.serving(l, b) + ", hut carrots "
            + com.minecolonies.api.util.InventoryUtils.hasItemInProvider(b, s -> s.is(net.minecraft.world.item.Items.CARROT)) + ", requests " + requests(b, data.getId())
            + ", why " + (ai instanceof RancherAI r ? r.said() : "-") + ", held " + StableFood.serving(l, b).keySet().stream().map(q -> q.toShortString() + "=" + StableFood.held(l, q)).toList()
            + ", carrots in colony " + StableFood.inColony(b.getColony(), net.minecraft.world.item.Items.CARROT);
    }

    /** MineColonies' own path search (as a citizen walks) from one spot to another, run at once: "ok" when it reaches
     *  the spot, else where the best path ends */
    public static String path(Object stable, BlockPos from, BlockPos to) {
        StableBuilding b = (StableBuilding) stable;
        var m = b.getModule(StableCompat.WORK);
        var e = m == null || m.getAssignedCitizen().isEmpty() ? null : m.getAssignedCitizen().get(0).getEntity().orElse(null);
        if (e == null) return "no citizen";
        for (int i = 0; i < 4 && e.level().getBlockState(from.below()).getCollisionShape(e.level(), from.below()).isEmpty(); i++) from = from.below();  /* on the ground */
        var job = new com.minecolonies.core.entity.pathfinding.pathjobs.PathJobMoveToLocation(e.level(), from, to, 1, e);
        job.setPathingOptions(((com.minecolonies.core.entity.pathfinding.navigation.MinecoloniesAdvancedPathNavigate) e.getNavigation()).getPathingOptions());
        var p = job.call();
        if (p == null || p.getEndNode() == null) return "no path";
        BlockPos end = p.getEndNode().asBlockPos();
        return end.distManhattan(to) <= 1 ? "ok" : "ends at " + end.toShortString() + " (" + end.subtract(b.hatchery()).toShortString() + " from the hatchery)";
    }

    /** the stall's depth (its front row is depth + 1) and the yard's way-in row at a level, from the hatchery
     *  (tools/stable_blueprints.py: depth, and depth + 2 + yard) */
    public static int depth(int level) { return new int[]{3, 3, 4, 4, 6, 7}[level]; }
    public static int gate(int level) { return depth(level) + 2 + new int[]{4, 4, 5, 6, 7, 9}[level]; }

    /** the probe of legs from the yard's way in to the hut (as the GameTest's), for the real-game log */
    public static String probe(Object stable) {
        StableBuilding b = (StableBuilding) stable;
        BlockPos h = b.hatchery();
        int lv = b.getBuildingLevel();
        int depth = depth(lv), gate = gate(lv);
        StringBuilder out = new StringBuilder();
        for (BlockPos[] leg : new BlockPos[][]{{h.offset(0, 0, gate + 2), h.offset(0, 0, gate - 1)}, {h.offset(0, 0, gate - 1), h.offset(0, 0, depth + 2)},
                {h.offset(0, 0, depth + 2), h.offset(0, 0, depth)}, {h.offset(0, 0, depth), h.offset(-4, 0, 3)}, {h.offset(0, 0, gate + 2), h.offset(-4, 0, 3)}, {h.offset(0, 0, -6), h.offset(-4, 0, 3)}})
            out.append(leg[0].subtract(h).toShortString()).append(" -> ").append(leg[1].subtract(h).toShortString()).append(": ").append(path(stable, leg[0], leg[1])).append("; ");
        var l = b.getColony().getWorld();
        for (int z = gate - 1; z <= gate + 2; z++) {  /* the way in, column x 0, y -2 to 2 */
            out.append("\n z+").append(z).append(':');
            for (int y = -2; y <= 2; y++) out.append(' ').append(y).append('=').append(net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(l.getBlockState(h.offset(0, y, z)).getBlock()).getPath());
        }
        return out.toString();
    }

    /** the rancher's open requests: what, its state, who resolves it */
    static String requests(StableBuilding b, int citizen) {
        StringBuilder out = new StringBuilder("[");
        for (var r : b.getOpenRequests(citizen)) {
            String resolver;
            try { var res = b.getColony().getRequestManager().getResolverForRequest(r.getId()); resolver = res == null ? "none" : res.getClass().getSimpleName(); }
            catch (IllegalArgumentException ex) { resolver = "none"; }
            out.append(r.getShortDisplayString().getString()).append(' ').append(r.getState()).append(' ').append(resolver).append("; ");
        }
        return out.append(']').toString();
    }

    /** the last path job: its kind, whether it reached its goal, the nodes searched, where the path ends */
    static String pathInfo(net.minecraft.world.entity.ai.navigation.PathNavigation nav) {
        if (!(nav instanceof com.minecolonies.core.entity.pathfinding.navigation.MinecoloniesAdvancedPathNavigate m) || m.getPathResult() == null) return "none";
        var r = m.getPathResult();
        var p = r.getPath();
        return (r.getJob() == null ? "?" : r.getJob().getClass().getSimpleName()) + " " + r.getStatus() + " reaches " + r.isPathReachingDestination()
            + " searched " + r.searchedNodes + " end " + (p == null || p.getEndNode() == null ? "none" : p.getEndNode().asBlockPos().toShortString())
            + " safe " + (m.getSafeDestination() == null ? "none" : m.getSafeDestination().toShortString());
    }

    /** the stable's mailbox and board as the server holds them: null when the mailbox (from level 3) is the colony
     *  owner's and the board (from level 4) a whole, ownerless colony board offering 7 quests to this member; else why not */
    public static String postCorner(Object stable, ServerPlayer member) {
        StableBuilding b = (StableBuilding) stable;
        ServerLevel l = (ServerLevel) b.getColony().getWorld();
        int lv = b.getBuildingLevel();
        var mail = b.getLocationsFromTag("mailbox");
        if (lv >= 3) {
            if (mail.size() != 1 || !(l.getBlockEntity(mail.get(0)) instanceof dev.frosthaven.ranchercompanion.block.MailboxBlockEntity mb)) return "no mailbox at " + mail;
            if (!java.util.Objects.equals(mb.owner(), StableSite.realOwner(b))) return "the mailbox is " + mb.owner() + "'s";
        }
        var boards = b.getLocationsFromTag("adventure_board");
        if (lv >= 4) {
            if (boards.size() != 1 || !(l.getBlockEntity(boards.get(0)) instanceof dev.frosthaven.ranchercompanion.block.AdventureBoardBlockEntity be)) return "no board at " + boards;
            if (be.owner() != null) return "the board is " + be.owner() + "'s";
            if (dev.frosthaven.ranchercompanion.adventure.ColonyBoards.at(l, be.getBlockPos()) == null) return "not a colony board";
            int n = dev.frosthaven.ranchercompanion.adventure.BoardViews.of(member, be).quests().size();
            if (n != 7) return n + " quests";
        }
        return null;
    }

    /** the builder's resource list (its hut's resources module, as the client's view has it) names this item */
    public static boolean builderNeeds(BlockPos builderHut, net.minecraft.world.item.Item item) {
        var v = view(builderHut);
        var m = v == null ? null : v.getModuleViews(com.minecolonies.core.colony.buildings.moduleviews.BuildingResourcesModuleView.class).stream().findFirst().orElse(null);
        return m != null && m.getResources().values().stream().anyMatch(r -> r.getItemStack().is(item));
    }

    /** the builder's resource window opened (its hut's resources tab) */
    public static boolean openBuilderResources(BlockPos builderHut) {
        var v = view(builderHut);
        var m = v == null ? null : v.getModuleViews(com.minecolonies.core.colony.buildings.moduleviews.BuildingResourcesModuleView.class).stream().findFirst().orElse(null);
        dev.frosthaven.ranchercompanion.RancherCompanion.LOG.info("[selftest] builder hut {}: view {}, resources view {}, {} resources", builderHut,
            v == null ? null : v.getClass().getSimpleName(), m == null ? null : m.getClass().getSimpleName(), m == null ? -1 : m.getResources().size());
        if (m == null) return false;
        m.getWindow().open();
        return true;
    }

    /** the open resource window scrolled so this item's row shows; true when the window lists it */
    public static boolean scrollResourcesTo(net.minecraft.world.item.Item item) {
        if (!(window() instanceof com.minecolonies.core.client.gui.modules.building.WindowBuilderResModule w)) {
            dev.frosthaven.ranchercompanion.RancherCompanion.LOG.info("[selftest] builder resources: the screen is {}", Minecraft.getInstance().screen);
            return false;
        }
        try {
            var f = com.minecolonies.core.client.gui.modules.building.WindowBuilderResModule.class.getDeclaredField("resources");
            f.setAccessible(true);
            @SuppressWarnings("unchecked") var rows = (java.util.List<com.minecolonies.core.colony.buildings.utils.BuildingBuilderResource>) f.get(w);
            int i = 0;
            while (i < rows.size() && !rows.get(i).getItemStack().is(item)) i++;
            if (i == rows.size()) return false;
            var list = w.findPaneOfTypeByID("resources", com.ldtteam.blockui.views.ScrollingList.class);
            list.refreshElementPanes();
            var box = list.getContainer();
            box.computeContentHeight();
            int rowH = rows.isEmpty() ? 0 : box.getContentHeight() / rows.size();
            box.setScrollY(Math.max(0, Math.min(box.getMaxScrollY(), (i - 1) * rowH)));
            dev.frosthaven.ranchercompanion.RancherCompanion.LOG.info("[selftest] builder resources: {} rows, {} at row {}", rows.size(), item, i);
            return true;
        } catch (ReflectiveOperationException ex) { return false; }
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

    /** the Settings tab (the color) */
    public static boolean openSettingsTab(BlockPos hut) {
        var v = view(hut);
        var m = v == null ? null : v.getModuleView(StableCompat.SETTINGS);
        if (m == null) return false;
        m.getWindow().open();
        return true;
    }

    /** the citizen's happiness page (MineColonies' own window) */
    public static boolean openHappiness(int colony, int citizen) {
        var mc = Minecraft.getInstance();
        var cv = IColonyManager.getInstance().getColonyView(colony, mc.level.dimension());
        var view = cv == null ? null : cv.getCitizen(citizen);
        if (view == null) return false;
        new com.minecolonies.core.client.gui.citizen.HappinessWindowCitizen(view).open();
        return true;
    }

    /** the hut's crafting tab whose recipes include ours (the Blacksmith's, the Fletcher's), opened; how many of ours */
    public static int openCrafter(BlockPos hut) {
        var v = view(hut);
        if (v == null) return -1;
        for (var m : v.getModuleViews(com.minecolonies.core.colony.buildings.moduleviews.CraftingModuleView.class)) {
            int ours = (int) m.getRecipes().stream().filter(r -> net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(r.getPrimaryOutput().getItem()).getNamespace().equals("rancher_companion")).count();
            if (ours > 0) {
                m.getWindow().open();
                firstOurs = 0;
                dev.frosthaven.ranchercompanion.RancherCompanion.LOG.info("[selftest] crafter view: {} recipes, first {}", m.getRecipes().size(),
                    m.getRecipes().isEmpty() ? "-" : m.getRecipes().get(0).getPrimaryOutput());
                for (var r : m.getRecipes()) { if (net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(r.getPrimaryOutput().getItem()).getNamespace().equals("rancher_companion")) break; firstOurs++; }
                return ours;
            }
        }
        return 0;
    }

    private static int firstOurs;

    /** the open recipe list scrolled to our first recipe (rows are 100 px) */
    public static void scrollToOurs() {
        if (Minecraft.getInstance().screen instanceof BOScreen sc) {
            var list = sc.getWindow().findPaneOfTypeByID("recipes", com.ldtteam.blockui.views.ScrollingList.class);
            if (list == null) return;
            list.refreshElementPanes();
            var box = list.getContainer();
            box.computeContentHeight();
            int rowH = 100;
            box.setScrollY(Math.min(box.getMaxScrollY(), firstOurs * rowH));
            dev.frosthaven.ranchercompanion.RancherCompanion.LOG.info("[selftest] recipe list scrolled to row {} ({} of {}, content {})", firstOurs, box.getScrollY(), box.getMaxScrollY(), box.getContentHeight());
        }
    }

    public static boolean happinessShown() { return window() != null && window().getClass().getSimpleName().contains("Happiness"); }

    public static boolean stableTabShown() { return window() instanceof dev.frosthaven.ranchercompanion.compat.minecolonies.stable.client.StableWindow; }

    /** the Stable tab's grid: what colony tier i gets, as the client's view last got it (-1: no view) */
    public static int tabTier(BlockPos hut, int i) {
        var v = view(hut);
        var m = v == null ? null : v.getModuleView(StableCompat.STABLE);
        return m == null || i >= m.tiers.length ? -1 : m.tiers[i];
    }

    /** the Stable tab's sort icons, or null */
    public static dev.frosthaven.ranchercompanion.compat.minecolonies.client.SortPane stableSort() {
        return window() instanceof dev.frosthaven.ranchercompanion.compat.minecolonies.stable.client.StableWindow w ? w.sortPane() : null;
    }

    public static int stableRows() { return window() instanceof dev.frosthaven.ranchercompanion.compat.minecolonies.stable.client.StableWindow w ? w.rows() : -1; }

    public static boolean settingsShown() { return window() != null && window().getClass().getSimpleName().contains("Setting"); }

    public static int level(Object stable) { return ((IBuilding) stable).getBuildingLevel(); }

    /** presses the Stable tab's Permissions button (its registered handler, as a click does) */
    public static boolean pressStablePerms() {
        if (!(window() instanceof dev.frosthaven.ranchercompanion.compat.minecolonies.stable.client.StableWindow w)) return false;
        var b = w.findPaneOfTypeByID("perms", com.ldtteam.blockui.controls.Button.class);
        if (b == null) return false;
        w.onButtonClicked(b);
        return true;
    }

    /** the stable's hatchery handed to another owner (null: back to before), so the player sees it as a member: their
     *  own list for their own drekki there. Returns the owner it had */
    public static java.util.UUID hatcheryOwner(Object stable, java.util.UUID owner) {
        StableBuilding b = (StableBuilding) stable;
        net.minecraft.core.GlobalPos at = b.hatcheryAt();
        var l = b.getColony().getWorld().getServer().getLevel(at.dimension());
        if (!(l.getBlockEntity(at.pos()) instanceof dev.frosthaven.ranchercompanion.block.HatcheryBlockEntity be)) return null;
        java.util.UUID was = be.owner();
        be.claim(owner);
        var site = dev.frosthaven.ranchercompanion.ranch.Hatcheries.get(l.getServer()).get(at);
        if (site != null) site.owner = owner;
        return was;
    }
}
