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
        ScrollingList list = findPaneOfTypeByID("drekki", ScrollingList.class);
        list.setDataProvider(new ScrollingList.DataProvider() {
            @Override public int getElementCount() { return mine.size(); }
            @Override public void updateElement(int i, Pane row) {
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

    /** the tab's read-only tier grid, drawn by our TickGrid in MineColonies' paper colors */
    private final class GridPane extends Pane {
        @Override
        public void drawSelf(com.ldtteam.blockui.BOGuiGraphics g, double mx, double my) {
            java.util.List<dev.frosthaven.ranchercompanion.client.screen.TickGrid.Row> rows = new java.util.ArrayList<>();
            for (int i = 0; i < dev.frosthaven.ranchercompanion.ranch.AccessModes.TIERS && i < moduleView.tiers.length; i++)
                rows.add(new dev.frosthaven.ranchercompanion.client.screen.TickGrid.Row(Component.translatable("screen.rancher_companion.perms.tier.1." + i), null, moduleView.tiers[i],
                    dev.frosthaven.ranchercompanion.ranch.Access.Group.ALL_BITS & ~dev.frosthaven.ranchercompanion.ranch.AccessModes.allowed(i)));
            dev.frosthaven.ranchercompanion.client.screen.TickGrid.renderCompact(g, mc.font, x, y, width, rows, (int) mx, (int) my, 0xFF000000, t -> tip = t);
        }

        @Override
        public void drawSelfLast(com.ldtteam.blockui.BOGuiGraphics g, double mx, double my) {
            if (tip != null && isPointInPane(mx, my)) g.renderComponentTooltip(mc.font, tip, (int) mx, (int) my);
            tip = null;
        }
    }

    private java.util.List<Component> tip;

    /** the self test reads these */
    public int rows() { return moduleView.mine().size(); }
    public String slotsText() { return t("slots", moduleView.used, moduleView.slots).getString(); }
}
