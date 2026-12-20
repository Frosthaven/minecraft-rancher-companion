package dev.frosthaven.ranchercompanion.compat.minecolonies.client;

import com.ldtteam.blockui.BOScreen;
import com.ldtteam.blockui.Loader;
import com.ldtteam.blockui.Pane;
import com.ldtteam.blockui.controls.Button;
import com.ldtteam.blockui.controls.ButtonImage;
import com.ldtteam.blockui.controls.Text;
import com.ldtteam.blockui.views.BOWindow;
import com.ldtteam.blockui.views.ScrollingList;
import com.ldtteam.blockui.views.View;
import com.minecolonies.api.colony.IColonyManager;
import com.minecolonies.api.colony.permissions.Action;
import dev.frosthaven.ranchercompanion.net.ColonyAct;
import dev.frosthaven.ranchercompanion.net.ColonyRoster;
import dev.frosthaven.ranchercompanion.ranch.ColonyRules;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.client.event.ScreenEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.network.PacketDistributor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Client: the town hall's Citizens page gets a People / Drekki toggle above its left title (Shane, 2026-11-28). On
 * Drekki, the page's own panes are hidden and ours, laid out at the same places (townhall_drekki.xml), show the colony's
 * hired drekki: the counts on the left page; the selected drekki's name, health, mood and food, job, hut and Dismiss on
 * the right, over the list of them. The page is found by its class name; a MineColonies that renames it gets no toggle
 * and one log line.
 */
public final class TownHallDrekki {
    private TownHallDrekki() {}

    static final Logger LOG = LoggerFactory.getLogger("rancher_companion/colonies");
    static final String PAGE = "com.minecolonies.core.client.gui.townhall.WindowCitizenPage";
    /** the Citizens page's own panes, hidden while the Drekki view shows */
    static final String[] THEIRS = {"happinessTitle", "happinessList", "job", "gender", "health", "happinessLevel", "saturation", "entity", "recallone", "search", "citizenList"};
    /** our two pages (townhall_drekki.xml, townhall_drekki_right.xml), shown while the Drekki view shows */
    static final String[] OURS = {"drekkiPage", "drekkiRight"};
    private static boolean drekki, warned;
    private static ColonyRoster roster;
    private static int colony = -1;
    /** the selected drekki, by id (a sort keeps it); null: the first shown */
    private static java.util.UUID selectedId;
    private static BOWindow open;
    private static Component ribbon;

    public static void register() {
        NeoForge.EVENT_BUS.addListener(ScreenEvent.Init.Post.class, TownHallDrekki::onInit);
        NeoForge.EVENT_BUS.addListener(ScreenEvent.Closing.class, e -> { if (e.getScreen() instanceof BOScreen s && s.getWindow() == open) open = null; });
        dev.frosthaven.ranchercompanion.net.DrekkiNet.onColonyRoster = TownHallDrekki::accept;
    }

    static boolean citizensPage(Object window) { return window != null && window.getClass().getName().equals(PAGE); }

    private static void onInit(ScreenEvent.Init.Post e) {
        if (!(e.getScreen() instanceof BOScreen s) || !citizensPage(s.getWindow()) || s.getWindow() == open) return;
        try { install(s.getWindow()); }
        catch (RuntimeException | LinkageError ex) {
            if (!warned) { warned = true; LOG.warn("[colony jobs] no Drekki view on the town hall's Citizens page: its window changed ({})", ex.toString()); }
        }
    }

    private static void install(BOWindow w) {
        int id = TownHallButton.colonyOf(w);
        if (id < 0) return;
        if (id != colony) { roster = null; selectedId = null; }
        colony = id;
        open = w;
        Loader.createFromXMLFile(ResourceLocation.fromNamespaceAndPath("rancher_companion", "gui/townhall_drekki.xml"), w);
        Loader.createFromXMLFile(ResourceLocation.fromNamespaceAndPath("rancher_companion", "gui/townhall_drekki_right.xml"), w);
        Loader.createFromXMLFile(ResourceLocation.fromNamespaceAndPath("rancher_companion", "gui/townhall_drekki_toggle.xml"), w);
        w.findPaneOfTypeByID("togglePeople", ButtonImage.class).setHandler(b -> show(false));
        w.findPaneOfTypeByID("toggleDrekki", ButtonImage.class).setHandler(b -> show(true));
        w.findPaneOfTypeByID("drekkiDismiss", ButtonImage.class).setHandler(b -> dismiss());
        Button ribbonButton = w.findPaneOfTypeByID("citizens1", Button.class);
        ribbon = ribbonButton == null ? null : Component.translatable("com.minecolonies.coremod.gui.townhalltab.citizens");
        apply();
        PacketDistributor.sendToServer(new ColonyRoster.Ask(colony));  /* its count makes the happiness line */
    }

    /** the "Drekki Companions" line on the People side's happiness list. MineColonies keeps only its own lines when it
     *  sends a citizen to the client (HappinessConstants.VALID_HAPPINESS_MODIFIERS), so the server's line (ColonyJobs.
     *  happiness, counted in each citizen's happiness) never reaches this list: it is added here from the colony's drekki
     *  count, with MineColonies' row, icon rule and tooltip. Its value is every citizen's, so the average is the value */
    static final class WithDrekki implements ScrollingList.DataProvider {
        final ScrollingList.DataProvider theirs;
        final double value;
        WithDrekki(ScrollingList.DataProvider theirs, double value) { this.theirs = theirs; this.value = value; }
        @Override public int getElementCount() { return theirs.getElementCount() + 1; }
        @Override public void updateElement(int i, Pane row) {
            if (i < theirs.getElementCount()) { theirs.updateElement(i, row); return; }
            Text name = row.findPaneOfTypeByID("name", Text.class);
            name.setText(Component.translatable("com.minecolonies.coremod.gui.townhall.happiness." + dev.frosthaven.ranchercompanion.compat.minecolonies.ColonyJobs.HAPPINESS));
            row.findPaneOfTypeByID("icon", com.ldtteam.blockui.controls.Image.class).setImage(ResourceLocation.parse(
                value > 1 ? "minecolonies:textures/gui/happy_icon.png" : "minecolonies:textures/gui/satisfied_icon.png"), false);
            com.ldtteam.blockui.PaneBuilders.tooltipBuilder().hoverPane(name)
                .append(Component.translatable("com.minecolonies.coremod.gui.townhall.happiness.desc." + dev.frosthaven.ranchercompanion.compat.minecolonies.ColonyJobs.HAPPINESS)).build();
        }
    }

    private static void happinessLine() {
        BOWindow w = open;
        ColonyRoster r = roster;
        if (w == null || r == null) return;
        ScrollingList list = w.findPaneOfTypeByID("happinessList", ScrollingList.class);
        if (list == null) return;
        try {
            var f = ScrollingList.class.getDeclaredField("dataProvider");
            f.setAccessible(true);
            ScrollingList.DataProvider p = (ScrollingList.DataProvider) f.get(list);
            if (p instanceof WithDrekki mine) p = mine.theirs;
            if (p == null) return;
            int n = r.rows().size();
            list.setDataProvider(n == 0 ? p : new WithDrekki(p, dev.frosthaven.ranchercompanion.compat.minecolonies.ColonyJobs.happinessValue(n)));
            list.refreshElementPanes();
        } catch (ReflectiveOperationException | RuntimeException ex) {
            if (!warned) { warned = true; LOG.warn("[colony jobs] no Drekki Companions line on the happiness list ({})", ex.toString()); }
        }
    }

    /** the toggle */
    public static void show(boolean drekkiView) {
        drekki = drekkiView;
        apply();
        if (drekki) PacketDistributor.sendToServer(new ColonyRoster.Ask(colony));  /* fresh each time it is shown */
    }

    private static void apply() {
        BOWindow w = open;
        if (w == null) return;
        for (String id : THEIRS) { Pane p = w.findPaneByID(id); if (p != null && !(id.equals("entity") && !drekki)) p.setVisible(!drekki); }
        for (String id : OURS) { Pane page = w.findPaneByID(id); if (page != null) page.setVisible(drekki); }
        Button ribbonButton = w.findPaneOfTypeByID("citizens1", Button.class);
        if (ribbonButton != null && ribbon != null) ribbonButton.setText(drekki ? Component.translatable("screen.rancher_companion.colony.toggle_drekki") : ribbon);
        mark("togglePeople", !drekki);
        mark("toggleDrekki", drekki);
        if (drekki) fill();
    }

    /** the active side of the toggle shows pressed, as the citizen list's selected name (its disabled look) */
    private static void mark(String id, boolean on) {
        ButtonImage b = open.findPaneOfTypeByID(id, ButtonImage.class);
        if (b != null) b.setEnabled(!on);
    }

    static void accept(ColonyRoster r) {
        roster = r;
        happinessLine();
        if (open != null && drekki) fill();
    }

    private static Component t(String key, Object... args) { return Component.translatable("screen.rancher_companion.colony." + key, args); }

    private static void fill() {
        BOWindow w = open;
        w.findPaneOfTypeByID("drekkiTitle", Text.class).setText(t("hall_title"));
        List<Component> lines = new ArrayList<>();
        ColonyRoster r = roster;
        if (r == null) lines.add(t("hall_loading"));
        else {
            lines.add(t("hall_hired", r.used(), r.limit()));
            lines.add(t("hall_built", r.built()));  /* the colony's Drekki Stables */
            lines.add(t("hall_per"));
            lines.add(t("hall_more"));
            lines.add(Component.empty());
            long guards = r.rows().stream().filter(x -> x.role() == ColonyRules.GUARD).count();
            lines.add(t("hall_guards", guards));
            lines.add(t("hall_couriers", r.rows().size() - guards));
        }
        ScrollingList summary = w.findPaneOfTypeByID("drekkiSummary", ScrollingList.class);
        summary.setDataProvider(new ScrollingList.DataProvider() {
            @Override public int getElementCount() { return lines.size(); }
            @Override public void updateElement(int i, Pane row) { row.findPaneOfTypeByID("line", Text.class).setText(lines.get(i)); }
        });
        /* the sort icons over the list (SortPane; Shane, 2026-12-20), remembered under the town hall's position */
        SortPane.put(w.findPaneOfTypeByID("drekkiSort", com.ldtteam.blockui.views.View.class), () -> SortPane.key(hallPos(), "hall"), TownHallDrekki::fill);
        List<ColonyRoster.Row> rows = shown();
        boolean none = rows.isEmpty();
        ColonyRoster.Row s = none ? null : picked(rows);
        w.findPaneOfTypeByID("drekkiName", Text.class).setText(none ? t("hall_none") : s.name());
        w.findPaneOfTypeByID("drekkiHealth", Text.class).setText(Component.literal(none ? "" : Math.round(s.health()) + "/" + Math.round(s.maxHealth())));
        w.findPaneOfTypeByID("drekkiMood", Text.class).setText(Component.literal(none ? "" : Math.round(s.mood() / 10f) + "/10"));
        w.findPaneOfTypeByID("drekkiFood", Text.class).setText(Component.literal(none ? "" : Math.round(s.food()) + "/10"));
        w.findPaneOfTypeByID("drekkiJob", Text.class).setText(none ? Component.empty()
            : job(s));
        w.findPaneOfTypeByID("drekkiWhere", Text.class).setText(none ? Component.empty()
            : t("list_detail", s.owner(), t("hut_" + s.hut(), s.at().getX(), s.at().getY(), s.at().getZ())));
        ButtonImage dismiss = w.findPaneOfTypeByID("drekkiDismiss", ButtonImage.class);
        dismiss.setVisible(!none);
        dismiss.setEnabled(!none && mayManage());
        ScrollingList list = w.findPaneOfTypeByID("drekkiList", ScrollingList.class);
        list.setDataProvider(new ScrollingList.DataProvider() {
            @Override public int getElementCount() { return rows.size(); }
            @Override public void updateElement(int i, Pane row) {
                ButtonImage b = row.findPaneOfTypeByID("name", ButtonImage.class);
                b.setText(rows.get(i).name());
                b.setEnabled(rows.get(i) != s);  /* the selected one shows pressed, as the citizen list does */
                b.setHandler(x -> { int at = list.getListElementIndexByPane(x); if (at >= 0 && at < rows.size()) selectedId = rows.get(at).id(); fill(); });
            }
        });
    }

    /** the colony's rows in the remembered sort: name, coat (RowCoats), status (the job line the right page shows) */
    static List<ColonyRoster.Row> shown() {
        ColonyRoster r = roster;
        if (r == null) return List.of();
        View holder = open == null ? null : open.findPaneOfTypeByID("drekkiSort", View.class);
        var st = holder != null && !holder.getChildren().isEmpty() && holder.getChildren().get(0) instanceof SortPane p ? p.state()
            : dev.frosthaven.ranchercompanion.look.ListSort.State.DEFAULT;
        return dev.frosthaven.ranchercompanion.look.ListSort.sort(r.rows(), st, x -> x.name().getString(),
            x -> dev.frosthaven.ranchercompanion.client.screen.Coats.name(x.id()), x -> job(x).getString());
    }

    /** the selected row among the shown ones: by id, else the first */
    private static ColonyRoster.Row picked(List<ColonyRoster.Row> rows) {
        for (var x : rows) if (x.id().equals(selectedId)) return x;
        return rows.get(0);
    }

    private static Component job(ColonyRoster.Row s) {
        return t("hall_job", t(s.role() == ColonyRules.GUARD ? "job_guard" : "job_courier"), Component.translatable("message.rancher_companion." + s.status()));
    }

    /** the town hall's position (the colony's center), the key of its list's sort */
    private static net.minecraft.core.BlockPos hallPos() {
        var mc = Minecraft.getInstance();
        var view = mc.level == null ? null : IColonyManager.getInstance().getColonyView(colony, mc.level.dimension());
        return view == null ? null : view.getCenter();
    }

    /** the self test: the sort icons and the names in the shown order */
    public static SortPane sortPane() {
        View holder = open == null ? null : open.findPaneOfTypeByID("drekkiSort", View.class);
        return holder == null || holder.getChildren().isEmpty() ? null : (SortPane) holder.getChildren().get(0);
    }
    public static List<String> shownNames() { return shown().stream().map(x -> x.name().getString()).toList(); }

    private static boolean mayManage() {
        var mc = Minecraft.getInstance();
        var view = mc.level == null ? null : IColonyManager.getInstance().getColonyView(colony, mc.level.dimension());
        return view != null && mc.player != null && view.getPermissions().hasPermission(mc.player, Action.MANAGE_HUTS);
    }

    private static void dismiss() {
        List<ColonyRoster.Row> rows = shown();
        if (rows.isEmpty()) return;
        var s = picked(rows);
        PacketDistributor.sendToServer(new ColonyAct(s.at(), ColonyAct.DISMISS, 0, s.id()));
        PacketDistributor.sendToServer(new ColonyRoster.Ask(colony));
    }

    /** for the in-game scene */
    public static boolean drekkiShown() { return open != null && drekki && open.findPaneByID("drekkiPage") != null && open.findPaneByID("drekkiPage").isVisible(); }
    public static int rows() { return roster == null ? -1 : roster.rows().size(); }
    /** the id of the window's pane that takes a click or a wheel step at this spot of the window ("" for none) */
    public static String paneAt(int x, int y) {
        if (open == null) return "";
        Pane p = open.findPaneForClick(x, y);
        return p == null || p.getID() == null ? "" : p.getID();
    }
    public static boolean installed() { return open != null && open.findPaneByID("toggleDrekki") != null; }
}
