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
 * drekki of the viewer and where each is (a count of all), its job slots, whether a rancher works there, and who may do what here (the
 * colony's ranks: managers all four groups, Friend Care, everyone else nothing; owner-only actions stay with each
 * drekki's owner).
 */
public class StableWindow extends AbstractModuleWindow<StableModuleView> {
    private static final int GRAY = 0x555555;

    public StableWindow(StableModuleView view) {
        super(view, ResourceLocation.fromNamespaceAndPath("rancher_companion", "gui/layoutdrekkistable.xml"));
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
        findPaneOfTypeByID("rancher", Text.class).setText(t(moduleView.rancher ? "rancher_yes" : "rancher_no"));
        var mine = moduleView.mine();
        findPaneOfTypeByID("count", Text.class).setText(moduleView.hasHatchery ? t("count_mine", moduleView.total, mine.size()) : t("no_hatchery"));
        ScrollingList list = findPaneOfTypeByID("drekki", ScrollingList.class);
        list.setDataProvider(new ScrollingList.DataProvider() {
            @Override public int getElementCount() { return mine.size(); }
            @Override public void updateElement(int i, Pane row) {
                var r = mine.get(i);
                row.findPaneOfTypeByID("name", Text.class).setText(r.name());
                Text d = row.findPaneOfTypeByID("detail", Text.class);
                d.setText(r.where());
                d.setColors(GRAY);
            }
        });
        findPaneOfTypeByID("ranks", Text.class).setText(t("ranks"));
    }

    /** the self test reads these */
    public int rows() { return moduleView.mine().size(); }
    public String slotsText() { return t("slots", moduleView.used, moduleView.slots).getString(); }
}
