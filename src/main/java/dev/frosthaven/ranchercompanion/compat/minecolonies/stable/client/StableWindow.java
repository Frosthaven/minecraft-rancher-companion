package dev.frosthaven.ranchercompanion.compat.minecolonies.stable.client;

import com.ldtteam.blockui.Pane;
import com.ldtteam.blockui.controls.Text;
import com.ldtteam.blockui.views.ScrollingList;
import com.minecolonies.core.client.gui.AbstractModuleWindow;
import dev.frosthaven.ranchercompanion.compat.minecolonies.stable.StableModuleView;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;

/**
 * Client: the Drekki Stable's own tab (spec, Part 2), in MineColonies' look (BlockUI, the builder paper): the stable's
 * drekki of the viewer and where each is (a count of all), its job slots, whether a rancher works there, and what each
 * colony tier gets at its hatchery as the permission grid (TickGrid, read only; what each group covers on hover) with a
 * Permissions button that opens the hatchery's permissions window. No sentences (spec, Owner decides how far access goes).
 */
public class StableWindow extends AbstractModuleWindow<StableModuleView> {
    private static final int GRAY = 0x555555;

    public StableWindow(StableModuleView view) {
        super(view, ResourceLocation.fromNamespaceAndPath("rancher_companion", "gui/layoutdrekkistable.xml"));
        registerButton("perms", b -> {
            dev.frosthaven.ranchercompanion.client.screen.HatcheryScreen.openPermissionsNext = true;
            net.neoforged.neoforge.network.PacketDistributor.sendToServer(new dev.frosthaven.ranchercompanion.net.ColonyAct(view.getBuildingView().getPosition(),
                dev.frosthaven.ranchercompanion.net.ColonyAct.PERMS, 0, dev.frosthaven.ranchercompanion.net.ColonyAct.NONE));
        });
    }

    private static Component t(String key, Object... args) { return Component.translatable("screen.rancher_companion.stable." + key, args); }

    /** the view update the rows were last asked for */
    private int asked = -1;

    @Override
    public void onOpened() {
        super.onOpened();
        fill();
    }

    @Override
    public void onUpdate() {
        super.onUpdate();
        fill();
    }

    private void fill() {
        if (asked != moduleView.version) { asked = moduleView.version; moduleView.ask(); }  /* the viewer's own rows, by their own packet */
        findPaneOfTypeByID("title", Text.class).setText(t("title"));
        findPaneOfTypeByID("slots", Text.class).setText(t("slots", moduleView.used, moduleView.slots));
        Text rancher = findPaneOfTypeByID("rancher", Text.class), count = findPaneOfTypeByID("count", Text.class);
        Component rl = t(moduleView.rancher ? "rancher_yes" : "rancher_no");
        rancher.setText(rl);
        dev.frosthaven.ranchercompanion.compat.minecolonies.client.DrekkiWindow.tip(rancher, rl);
        var mine = moduleView.mine();
        Component cl = moduleView.hasHatchery ? t("count_mine", moduleView.total, mine.size()) : t("no_hatchery");
        count.setText(cl);
        dev.frosthaven.ranchercompanion.compat.minecolonies.client.DrekkiWindow.tip(count, cl);
        /* the sort icons over the list (SortPane; Shane, 2026-12-20): row i's id is the i-th the server sent (RowRanks), so
           the rows are sorted as their indexes */
        var pos = moduleView.getBuildingView().getPosition();
        var sort = dev.frosthaven.ranchercompanion.compat.minecolonies.client.SortPane.put(findPaneOfTypeByID("sort", com.ldtteam.blockui.views.View.class),
            () -> dev.frosthaven.ranchercompanion.compat.minecolonies.client.SortPane.key(pos, "stable"), this::fill);
        java.util.List<Integer> order = new java.util.ArrayList<>();
        for (int i = 0; i < mine.size(); i++) order.add(i);
        order = dev.frosthaven.ranchercompanion.look.ListSort.sort(order, sort.state(), i -> mine.get(i).name().getString(),
            i -> dev.frosthaven.ranchercompanion.client.screen.Coats.name(dev.frosthaven.ranchercompanion.client.screen.StatArt.rowId(pos, i)), i -> mine.get(i).where().getString());
        shown = order;
        ScrollingList list = findPaneOfTypeByID("drekki", ScrollingList.class);
        java.util.List<Integer> rowsInOrder = order;
        list.setDataProvider(new ScrollingList.DataProvider() {
            @Override public int getElementCount() { return rowsInOrder.size(); }
            @Override public void updateElement(int at, Pane row) {
                int i = rowsInOrder.get(at);
                var r = mine.get(i);
                java.util.UUID id = dev.frosthaven.ranchercompanion.client.screen.StatArt.rowId(moduleView.getBuildingView().getPosition(), i);
                var strip = dev.frosthaven.ranchercompanion.compat.minecolonies.client.RankStrip.put(row.findPaneOfTypeByID("ranks", com.ldtteam.blockui.views.View.class),
                    moduleView.getBuildingView().getPosition(), id == null ? new java.util.UUID(0, 0) : id);
                dev.frosthaven.ranchercompanion.compat.minecolonies.client.DrekkiWindow.name(row.findPaneOfTypeByID("name", Text.class), r.name(), 155 - (strip.shown() > 0 ? strip.shown() + 3 : 0));  /* the list's scroll bar takes the right 7 */
                Text d = row.findPaneOfTypeByID("detail", Text.class);
                d.setText(r.where());
                d.setColors(GRAY);
            }
        });
        com.ldtteam.blockui.views.View holder = findPaneOfTypeByID("grid", com.ldtteam.blockui.views.View.class);
        if (holder.getChildren().isEmpty()) {
            GridPane grid = new GridPane();
            grid.setSize(holder.getWidth(), holder.getHeight());
            holder.addChild(grid);
        }
    }

    /** the grid's rows: each colony tier, its groups, the groups it can never get */
    private java.util.List<dev.frosthaven.ranchercompanion.client.screen.TickGrid.Row> tierRows() {
        java.util.List<dev.frosthaven.ranchercompanion.client.screen.TickGrid.Row> rows = new java.util.ArrayList<>();
        for (int i = 0; i < dev.frosthaven.ranchercompanion.ranch.AccessModes.TIERS && i < moduleView.tiers.length; i++)
            rows.add(new dev.frosthaven.ranchercompanion.client.screen.TickGrid.Row(Component.translatable("screen.rancher_companion.perms.tier.1." + i), null, moduleView.tiers[i],
                dev.frosthaven.ranchercompanion.ranch.Access.Group.ALL_BITS & ~dev.frosthaven.ranchercompanion.ranch.AccessModes.allowed(i)));
        return rows;
    }

    /** the tab's read-only tier grid, drawn by our TickGrid in MineColonies' paper colors; its hovers by BlockUI (PaneTip) */
    private final class GridPane extends Pane {
        final dev.frosthaven.ranchercompanion.compat.minecolonies.client.PaneTip tip = new dev.frosthaven.ranchercompanion.compat.minecolonies.client.PaneTip();

        @Override
        public void drawSelf(com.ldtteam.blockui.BOGuiGraphics g, double mx, double my) {
            java.util.List<java.util.List<Component>> over = new java.util.ArrayList<>(1);
            dev.frosthaven.ranchercompanion.client.screen.TickGrid.renderCompact(g, mc.font, x, y, width, tierRows(), (int) mx, (int) my, 0xFF000000, over::add);
            tip.set(this, over.isEmpty() || !isPointInPane(mx, my) ? null : over.get(over.size() - 1));
        }
    }

    /** the rows' indexes in the shown order (the sort icons) */
    private java.util.List<Integer> shown = java.util.List.of();

    /** the self test reads these */
    public int rows() { return moduleView.mine().size(); }
    public dev.frosthaven.ranchercompanion.compat.minecolonies.client.SortPane sortPane() {
        var v = findPaneOfTypeByID("sort", com.ldtteam.blockui.views.View.class);
        return v.getChildren().isEmpty() ? null : (dev.frosthaven.ranchercompanion.compat.minecolonies.client.SortPane) v.getChildren().get(0);
    }
    public java.util.List<String> shownNames() { var mine = moduleView.mine(); return shown.stream().filter(i -> i < mine.size()).map(i -> mine.get(i).name().getString()).toList(); }
    /** the self test's spot (window coordinates) of group g's head (row -1) or of row i's tick in the grid */
    public int[] gridSpot(int i, int g) {
        var holder = findPaneOfTypeByID("grid", com.ldtteam.blockui.views.View.class);
        int[] s = dev.frosthaven.ranchercompanion.client.screen.TickGrid.compactSpot(mc.font, holder.getWidth(), tierRows(), i, g);
        return new int[]{holder.getX() + s[0], holder.getY() + s[1]};
    }

    /** the self test reads the grid's hover text now (one string per line; empty: none) */
    public java.util.List<String> gridTip() {
        var holder = findPaneOfTypeByID("grid", com.ldtteam.blockui.views.View.class);
        return holder.getChildren().isEmpty() || !(holder.getChildren().get(0) instanceof GridPane gp) ? java.util.List.of() : gp.tip.text();
    }
    public String slotsText() { return t("slots", moduleView.used, moduleView.slots).getString(); }
}
