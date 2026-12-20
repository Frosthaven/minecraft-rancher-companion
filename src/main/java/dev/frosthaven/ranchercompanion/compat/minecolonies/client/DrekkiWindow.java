package dev.frosthaven.ranchercompanion.compat.minecolonies.client;

import com.ldtteam.blockui.Pane;
import com.ldtteam.blockui.PaneBuilders;
import com.ldtteam.blockui.controls.Button;
import com.ldtteam.blockui.controls.Text;
import com.ldtteam.blockui.views.ScrollingList;
import com.minecolonies.api.colony.permissions.Action;
import com.minecolonies.core.client.gui.AbstractModuleWindow;
import dev.frosthaven.ranchercompanion.compat.minecolonies.DrekkiModuleView;
import dev.frosthaven.ranchercompanion.entity.DrekkiEntity;
import dev.frosthaven.ranchercompanion.net.ColonyAct;
import dev.frosthaven.ranchercompanion.ranch.ColonyRules;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * Client: a hut's Drekki tab (spec, MineColonies jobs). The colony's and the hut's counts (the colony's with "Build X
 * more to hire another" on hover), the drekki working here with Dismiss, and the drekki travelling with the player
 * within 5 blocks of the hut block with Hire, or why not. The server checks everything again.
 */
public class DrekkiWindow extends AbstractModuleWindow<DrekkiModuleView> {
    private static final int GRAY = 0x555555, RED = 0xAA0000;
    private int ticks;

    public DrekkiWindow(DrekkiModuleView view) {
        super(view, ResourceLocation.fromNamespaceAndPath("rancher_companion", "gui/layoutdrekki.xml"));
        registerButton("dismiss", this::dismiss);
        registerButton("recall", this::recall);
        registerButton("hire", this::hire);
    }

    private static Component t(String key, Object... args) { return Component.translatable("screen.rancher_companion.colony." + key, args); }

    private boolean mayManage() {
        var mc = Minecraft.getInstance();
        return mc.player != null && moduleView.getColony().getPermissions().hasPermission(mc.player, Action.MANAGE_HUTS);
    }

    @Override
    public void onOpened() {
        super.onOpened();
        PacketDistributor.sendToServer(new ColonyAct(buildingView.getPosition(), ColonyAct.REFRESH, 0, ColonyAct.NONE));  /* fresh counts */
        fill();
    }

    @Override
    public void onUpdate() {
        super.onUpdate();
        if (++ticks % 10 == 0) fill();
        /* a hired drekki without its row of ranks (just hired): the tab asks again, at most every 2 s */
        if (ticks % 40 == 0 && moduleView.hired.stream().anyMatch(h -> !dev.frosthaven.ranchercompanion.client.screen.StatArt.hasRow(buildingView.getPosition(), h.id())))
            PacketDistributor.sendToServer(new ColonyAct(buildingView.getPosition(), ColonyAct.REFRESH, 0, ColonyAct.NONE));
    }

    private void fill() {
        boolean guard = moduleView.role == ColonyRules.GUARD;
        findPaneOfTypeByID("title", Text.class).setText(t(guard ? "title_guards" : "title_couriers"));
        Text colony = findPaneOfTypeByID("colonyCount", Text.class);
        colony.setText(t("colony_count", moduleView.used, moduleView.limit));
        PaneBuilders.tooltipBuilder().hoverPane(colony)
            .append(t("colony_tip", moduleView.built)).newLine()
            .append(t("build_more")).build();
        findPaneOfTypeByID("hutCount", Text.class).setText(t("hut_count", moduleView.hired.size(), moduleView.cap));
        boolean manage = mayManage();
        /* the sort icons over the list (SortPane; Shane, 2026-12-20): the rows in the hut's remembered sort */
        SortPane sort = SortPane.put(findPaneOfTypeByID("sort", com.ldtteam.blockui.views.View.class), () -> SortPane.key(buildingView.getPosition(), "hut"), this::fill);
        shown = dev.frosthaven.ranchercompanion.look.ListSort.sort(moduleView.hired, sort.state(), h -> h.name().getString(),
            h -> dev.frosthaven.ranchercompanion.client.screen.Coats.name(h.id()), h -> detail(h).getString());
        ScrollingList list = findPaneOfTypeByID("hired", ScrollingList.class);
        list.setDataProvider(new ScrollingList.DataProvider() {
            @Override public int getElementCount() { return shown.size(); }
            @Override public void updateElement(int i, Pane row) {
                var h = shown.get(i);
                var strip = RankStrip.put(row.findPaneOfTypeByID("ranks", com.ldtteam.blockui.views.View.class), buildingView.getPosition(), h.id());
                name(row.findPaneOfTypeByID("name", Text.class), h.name(), NAME_W - (strip.shown() > 0 ? strip.shown() + 3 + 3 : 0));  /* 3 to the buttons, 3 to the name */  /* the name gives way to its letters */
                Text detail = row.findPaneOfTypeByID("detail", Text.class);
                Component status = Component.translatable("message.rancher_companion." + h.status());
                detail.setText(detail(h));
                detail.setColors(GRAY);
                tip(detail, status);  /* "No path": what to do about it */
                row.findPaneOfTypeByID("dismiss", Button.class).setEnabled(manage);
                Button recall = row.findPaneOfTypeByID("recall", Button.class);
                recall.setEnabled(manage || mine(h.owner()));  /* as Dismiss, and its owner */
                PaneBuilders.tooltipBuilder().hoverPane(recall).append(t("recall.tip")).build();
            }
        });
        DrekkiEntity mine = candidate();
        Text cand = findPaneOfTypeByID("candidate", Text.class), why = findPaneOfTypeByID("why", Text.class);
        Button hire = findPaneOfTypeByID("hire", Button.class);
        why.setColors(RED);
        if (mine == null) {
            cand.setText(t("none_near"));  /* a label (no sentences in a window); how near, on hover */
            PaneBuilders.tooltipBuilder().hoverPane(cand).append(t("none_near.tip", ColonyRules.HIRE_REACH)).build();
            why.setText(Component.empty());
            hire.setEnabled(false);
            lastWhy = "none";
            return;
        }
        cand.setHoverPane(null);
        /* its name, or its bloodline for an unnamed one, as the hatchery shows it */
        cand.setText(mine.hasCustomName() ? mine.getCustomName() : Component.literal(dev.frosthaven.ranchercompanion.look.Lineage.of(mine.line()).name()));
        String reason = ColonyRules.why(moduleView.role, mine.stage(), mine.astral(), mine.astral2(), mine.ghost());
        if (reason == null && moduleView.role == ColonyRules.COURIER) reason = ColonyRules.courierBag(mine.stage(), mine.bag());  /* its bag carries the load: a satchel on a Fledgling, a saddlebag on a Mature */
        /* a label each (no sentences in a window); the server's refusal on a click says the whole reason in chat */
        Component whyText = !manage ? Component.translatable("screen.rancher_companion.colony.why.no_permission")
            : reason != null ? Component.translatable("screen.rancher_companion.colony.why." + reason.substring("colony.".length()))
            : moduleView.used >= moduleView.limit ? Component.translatable("screen.rancher_companion.colony.why.limit")
            : moduleView.hired.size() >= moduleView.cap ? Component.translatable("screen.rancher_companion.colony.why.hut_full") : Component.empty();
        why.setText(whyText);
        tip(why, whyText);
        lastWhy = whyText.getString();
        hire.setEnabled(whyText.getString().isEmpty());
    }

    private static final int NAME_W = 118;

    /** the hired list in the shown order (the sort icons) */
    private java.util.List<DrekkiModuleView.Hired> shown = java.util.List.of();

    /** a row's second line: its owner and status (the Status sort reads it) */
    private static Component detail(DrekkiModuleView.Hired h) { return t("detail", h.ownerName(), Component.translatable("message.rancher_companion." + h.status())); }

    /** the self test: the sort icons and the names in the shown order */
    public SortPane sortPane() { var v = findPaneOfTypeByID("sort", com.ldtteam.blockui.views.View.class); return v.getChildren().isEmpty() ? null : (SortPane) v.getChildren().get(0); }
    public java.util.List<String> shownNames() { return shown.stream().map(h -> h.name().getString()).toList(); }

    /** a row's name cut to w with "..." (the whole name on hover when cut); the rank letters keep their room */
    public static void name(Text pane, Component name, int w) {
        var font = Minecraft.getInstance().font;
        String plain = name.getString();  /* plain text in the pane's own color (a custom name's saved style drew it white on the paper) */
        if (font.width(plain) <= w) { pane.setText(Component.literal(plain)); pane.setHoverPane(null); return; }
        pane.setText(Component.literal(font.plainSubstrByWidth(plain, w - font.width("...")) + "..."));
        PaneBuilders.tooltipBuilder().hoverPane(pane).append(Component.literal(plain)).build();
    }

    /** a label's explanation on hover: its key's ".tip", when there is one */
    public static void tip(Text pane, Component label) {
        if (label.getContents() instanceof net.minecraft.network.chat.contents.TranslatableContents tc && net.minecraft.client.resources.language.I18n.exists(tc.getKey() + ".tip"))
            PaneBuilders.tooltipBuilder().hoverPane(pane).append(Component.translatable(tc.getKey() + ".tip")).build();
        else pane.setHoverPane(null);  /* a reused pane keeps no old hover (review 4, finding 7) */
    }

    public int hiredCount() { return moduleView.hired.size(); }

    private String lastWhy = "";

    /** the reason under the candidate, as last shown ("" when it can be hired; "none" without a candidate) */
    public String whyText() { return lastWhy; }

    /** the player's own drekki that travels with them (follows, no job), within reach of the hut block */
    private DrekkiEntity candidate() {
        var mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null) return null;
        Vec3 hut = Vec3.atCenterOf(buildingView.getPosition());
        for (DrekkiEntity d : mc.level.getEntitiesOfClass(DrekkiEntity.class, new AABB(buildingView.getPosition()).inflate(ColonyRules.HIRE_REACH + 1)))
            if (mc.player.getUUID().equals(d.owner()) && d.move() == 1 && d.job() == 0 && d.position().distanceTo(hut) <= ColonyRules.HIRE_REACH + 0.5) return d;
        return null;
    }

    private void hire(Button b) {
        DrekkiEntity d = candidate();
        if (d != null) PacketDistributor.sendToServer(new ColonyAct(buildingView.getPosition(), ColonyAct.HIRE, d.getId(), ColonyAct.NONE));
    }

    private static boolean mine(java.util.UUID owner) {
        var mc = Minecraft.getInstance();
        return mc.player != null && mc.player.getUUID().equals(owner);
    }

    private void recall(Button b) {
        int i = findPaneOfTypeByID("hired", ScrollingList.class).getListElementIndexByPane(b);
        if (i >= 0 && i < shown.size())
            PacketDistributor.sendToServer(new ColonyAct(buildingView.getPosition(), ColonyAct.RECALL, 0, shown.get(i).id()));
    }

    private void dismiss(Button b) {
        int i = findPaneOfTypeByID("hired", ScrollingList.class).getListElementIndexByPane(b);
        if (i >= 0 && i < shown.size())
            PacketDistributor.sendToServer(new ColonyAct(buildingView.getPosition(), ColonyAct.DISMISS, 0, shown.get(i).id()));
    }
}
