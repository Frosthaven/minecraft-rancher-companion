package dev.frosthaven.ranchercompanion.client.screen;

import dev.frosthaven.ranchercompanion.RancherCompanion;
import dev.frosthaven.ranchercompanion.block.HatcheryMenu;
import dev.frosthaven.ranchercompanion.client.DrekkiRenderer;
import dev.frosthaven.ranchercompanion.entity.DrekkiEntity;
import dev.frosthaven.ranchercompanion.net.HatcheryAction;
import dev.frosthaven.ranchercompanion.net.HatcheryEdit;
import dev.frosthaven.ranchercompanion.net.HatcherySites;
import dev.frosthaven.ranchercompanion.net.HatcheryView;
import dev.frosthaven.ranchercompanion.net.HatcheryView.Row;
import dev.frosthaven.ranchercompanion.ranch.Ranch;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Inventory;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * The hatchery screen (spec, Checkout: Roster on the hatchery screen, the hatchery picker; Breeding: Pairing), two tabs
 * over the player's inventory, for the place the title's drop-down shows ({@link SitePicker}: this hatchery by default,
 * another of the player's, or No hatchery). Roster: {@link RosterTab}. Breeding: {@link BreedTab}. The tab parts are
 * drawn in screen coordinates in {@link #renderBg}; the open drop-down, the confirm box and tooltips after the slots.
 * Against a server without the picker (no {@link HatcherySites}) the title is plain text and the screen works as before.
 */
public final class HatcheryScreen extends AbstractContainerScreen<HatcheryMenu> implements DrekkiInfo.Host {
    static final ResourceLocation TEX = ResourceLocation.fromNamespaceAndPath(RancherCompanion.ID, "textures/gui/hatchery.png"),
        TEX_BREED = ResourceLocation.fromNamespaceAndPath(RancherCompanion.ID, "textures/gui/hatchery_breed.png"),
        SPR = ResourceLocation.fromNamespaceAndPath(RancherCompanion.ID, "textures/gui/hatchery_sprites.png"),
        TABS = ResourceLocation.fromNamespaceAndPath(RancherCompanion.ID, "textures/gui/drekki_sprites.png");
    static final int ROWS = 4, ROW_H = 21, LIST_X = 79, LIST_Y = 34, LIST_W = 138;
    static final int BAR_Y = 124, OUT_X = 10, IN_X = 86, REL_X = 162, BW = 60, HATCH_X = 12, HATCH_Y = 50, HATCH_W = 56;
    static final int TAB_H = 12;
    /** the view drop-down at the header's right (Shane, 2026-12-08: Roster, Breeding and Permissions in one; the two tabs and
     *  the people button before): "Permissions" and the caret need 80 */
    static final int VIEW_W = 80, VIEW_X = dev.frosthaven.ranchercompanion.block.HatcheryMenu.W - 6 - VIEW_W;
    static final int REST = 0xFFE0B860, BREEDING = 0xFFF09AC8;

    HatcheryView view;
    /** the picker's list, or null from a server without it */
    HatcherySites sites;
    /** a list that came before its screen opened */
    private static HatcherySites pending;
    UUID selected;
    boolean confirming;
    /** the name popup (a drekki's or a hatchery's name), or null */
    NameDialog naming;
    /** a roster row's info popup, or null */
    DrekkiInfo info;
    /** the mentor panel's settings popup, or null */
    MentorSettings mentorSettings;
    /** the permissions window (its owner's), or null */
    PermissionsWindow permissions;
    /** a Drekki Stable tab's Permissions button asked for the window: it opens once this screen knows its mode */
    public static boolean openPermissionsNext;
    /** what the viewer may do here (spec, Permissions) */
    final ScreenAccess access = new ScreenAccess(this);
    final BreedTab breed = new BreedTab(this);
    final RosterTab roster = new RosterTab(this);
    /** the drekki lists' sort icons */
    final ScreenSort sort = new ScreenSort(this);
    final SitePicker picker = new SitePicker(this);
    final ScrollBar.Grip grip = new ScrollBar.Grip();  /* the held scroll bar of any of its lists */
    final Dropdown views = new Dropdown(TABS, VIEW_X, VIEW_W);
    /** what the mouse is over this frame, set while drawing, shown after the slots */
    List<Component> tip;

    public HatcheryScreen(HatcheryMenu menu, Inventory inv, Component title) {
        super(menu, inv, title);
        this.view = menu.view;
        menu.pairing = view != null && view.breeding();
        menu.readyEgg = view != null && view.ready();
        imageWidth = HatcheryMenu.W;
        imageHeight = HatcheryMenu.H;
        inventoryLabelY = 10000;  /* the steel panel needs no label */
        titleLabelY = 10000;      /* drawn by renderTitle, clipped before the tabs */
        if (pending != null && view != null && pending.pos().equals(view.pos())) sites(pending);
        pending = null;
        sort.resort();
    }

    /** the player's grants from the server (GrantSync): the held ones for Access, the given ones for the permissions window */
    public static void showGrants(dev.frosthaven.ranchercompanion.net.GrantSync g) {
        dev.frosthaven.ranchercompanion.ranch.Access.held = List.copyOf(g.held());
        PermissionsWindow.given = new java.util.ArrayList<>(g.given());
    }

    /** the last permission mode the server sent (HatcheryModes), for the hatchery at its pos */
    static dev.frosthaven.ranchercompanion.net.HatcheryModes modes;
    /** the mentor panel at a Drekki Stable: its rancher (StableMentor; client) */
    public static volatile dev.frosthaven.ranchercompanion.net.StableMentor stableMentor;

    /** the place shown is a Drekki Stable: its rancher's name (empty: none), else null */
    Component stableRancher() { var m = stableMentor; return m != null && m.stable() && m.pos().equals(view.pos()) ? m.name() : null; }

    public static void showModes(dev.frosthaven.ranchercompanion.net.HatcheryModes m) {
        modes = m;
        /* the rows' notes and owner flags come here, after the view: put them on the open screen's rows */
        if (Minecraft.getInstance().screen instanceof HatcheryScreen s && s.view.pos().equals(m.pos())) {
            try { s.view.rows().replaceAll(m::merge); } catch (UnsupportedOperationException ignored) {}
            s.sort.resort();  /* a note changes the where line */
        }
    }

    /** the viewer's groups on this row's drekki as the server sent them (HatcheryModes), 0 when not sent */
    int groupsOn(java.util.UUID id) { var m = modesHere(); return m == null ? 0 : m.groupsOn(id); }
    int flagsOn(java.util.UUID id) { var m = modesHere(); return m == null ? 0 : m.flagsOn(id); }

    /** the server's mode for this screen's hatchery, or null (a server before modes) */
    dev.frosthaven.ranchercompanion.net.HatcheryModes modesHere() { return modes != null && modes.pos().equals(view.pos()) ? modes : null; }

    /** the picker's list from the server: for this screen when it shows the same hatchery */
    public static void showSites(HatcherySites v) {
        if (Minecraft.getInstance().screen instanceof HatcheryScreen s && s.view.pos().equals(v.pos())) s.sites(v);
        else pending = v;
    }

    private void sites(HatcherySites v) {
        HatcherySites.Place before = sites == null ? null : sites.shownPlace(), now = v.shownPlace();
        sites = v;
        menu.remote = v.remote();
        if (v.remote() && menu.breeding) tab(false);  /* another place has no Breeding tab here */
        if (before != null && now != null && java.util.Objects.equals(before.at(), now.at())) return;
        /* another place: its own list, picks and parents */
        sort.resort();
        roster.scroll = 0;
        confirming = false;
        mentorSettings = null;
        breed.picking = 0;
        breed.a = null; breed.b = null;
        breed.update();
        pickFirst();
    }

    /** the screen shows another place than the hatchery it is open at */
    boolean remote() { return sites != null && sites.remote(); }

    /** the tonic in the slot, none while another place shows (its slot is shut) */
    net.minecraft.world.item.ItemStack tonic() { return remote() ? net.minecraft.world.item.ItemStack.EMPTY : menu.tonic(); }

    List<Component> tooltipOf(net.minecraft.world.item.ItemStack st) { return getTooltipFromContainerItem(st); }

    private void pickFirst() {
        selected = null;
        for (Row r : view.rows()) if (r.where() == HatcheryView.HERE) { selected = r.id(); break; }
        if (selected == null && !view.rows().isEmpty() && remote()) selected = view.rows().get(0).id();
    }

    /** a fresh view from the server: refresh this screen when it shows the same hatchery */
    public static void show(HatcheryView v) {
        if (Minecraft.getInstance().screen instanceof HatcheryScreen s && s.view.pos().equals(v.pos())) s.update(v);
    }

    private void update(HatcheryView v) {
        view = v;
        sort.resort();
        menu.pairing = v.breeding();
        menu.readyEgg = v.ready();
        confirming = false;
        if (selected != null && row(selected) == null) selected = null;
        if (naming != null && naming.target instanceof UUID id && row(id) == null) naming = null;
        roster.scroll = Math.max(0, Math.min(roster.scroll, Math.max(0, v.rows().size() - ROWS)));
        breed.update();
    }

    Row row(UUID id) {
        if (id == null) return null;
        for (Row r : view.rows()) if (r.id().equals(id)) return r;
        return null;
    }

    @Override
    protected void init() {
        super.init();
        if (selected == null) pickFirst();
        /* a resize (GUI scale, window size) moves the screen: popups placed at open follow it, or close as a cancel would */
        naming = null;
        if (permissions != null) permissions = new PermissionsWindow(this);
    }

    @Override
    public boolean isPauseScreen() { return false; }

    boolean breeding() { return menu.breeding; }

    private void tab(boolean toBreeding) {
        if (menu.breeding == toBreeding || toBreeding && remote()) return;
        menu.breeding = toBreeding;
        confirming = false;
        breed.picking = 0;
        if (minecraft != null && minecraft.gameMode != null) minecraft.gameMode.handleInventoryButtonClick(menu.containerId, toBreeding ? 1 : 0);
        click();
    }

    /** a picker action to the server (only one that has the picker sends a list, so only then) */
    /** opens the name popup; done gets the typed name, or null when it is dropped */
    void name(Object target, Component title, Component now, boolean named, java.util.function.Consumer<String> done) {
        naming = new NameDialog(this, target, title, named ? dev.frosthaven.ranchercompanion.ranch.Names.legacy(now) : "", t -> { naming = null; if (t != null) done.accept(t); });
        click();
    }

    /** the plain name popup for a player's name (the permissions' Add player), with every known player as suggestions,
     *  the mail's To field's own (NameDialog.plain) */
    void namePlayer(Component title, java.util.function.Consumer<String> done) {
        naming = NameDialog.plain(leftPos + (dev.frosthaven.ranchercompanion.block.HatcheryMenu.W - NameDialog.W) / 2, topPos + 28, title, () -> NameDialog.mailNames,
            t -> { naming = null; if (t != null) done.accept(t); });
        click();
    }

    /** Unlocked Typing's "§" and "?" buttons for the popup, taken off the screen so the popup draws them over the items */
    List<net.minecraft.client.gui.components.AbstractWidget> formatButtons(int copyX, int helpX, int y, int size) {
        var added = dev.frosthaven.ranchercompanion.compat.unlockedtyping.FormatButtons.add(this, copyX, helpX, y, size);
        for (var w : added) removeWidget(w);
        return added;
    }

    void edit(int op, net.minecraft.core.GlobalPos site, UUID id, String text) {
        PacketDistributor.sendToServer(new HatcheryEdit(view.pos(), op, site, id, text));
        click();
    }

    // ---- drawing ----

    @Override
    protected void renderBg(GuiGraphics g, float pt, int mx, int my) {
        g.blit(breeding() ? TEX_BREED : TEX, leftPos, topPos, 0, 0, imageWidth, imageHeight);
        boolean shut = confirming || picker.open || views.open;
        int cx = shut ? -1 : mx, cy = shut ? -1 : my;
        header(g, confirming ? -1 : mx, confirming ? -1 : my);
        if (breeding()) breed.render(g, cx, cy);
        else roster.render(g, cx, cy);
    }

    @Override
    protected void renderLabels(GuiGraphics g, int mx, int my) {}

    @Override
    public void render(GuiGraphics g, int mx, int my, float pt) {
        if (testMouse != null) { mx = testMouse[0]; my = testMouse[1]; }
        ModelView.pointer(mx, my);
        tip = null;
        super.render(g, mx, my, pt);
        menu.groups = access.groupsHere();  /* the nest and tonic slots */
        menu.sharedMember = access.stable() && access.member();
        if (openPermissionsNext && modesHere() != null) { openPermissionsNext = false; if (access.permsShown() && permissions == null) permissions = new PermissionsWindow(this); }
        if (sites != null) picker.list(g, font, naming != null || permissions != null ? -1 : mx, naming != null || permissions != null ? -1 : my, pt);
        if (views.open) { var t = views.list(g, font, viewEntries(), breeding() ? 1 : 0, leftPos, topPos, mx, my); tip = t; }
        if (permissions != null) {  /* the name popup (Add player) draws over it */
            permissions.render(g, naming != null ? -1 : mx, naming != null ? -1 : my);
            if (naming != null) naming.render(g, mx, my, pt);
            else if (tip != null) { g.pose().pushPose(); g.pose().translate(0, 0, 700); Art.tip(g, font, tip, false, mx, my); g.pose().popPose(); }
            return;
        }
        if (naming != null) { naming.render(g, mx, my, pt); return; }
        if (mentorSettings != null) {
            mentorSettings.render(g, mx, my);
            if (tip != null) { g.pose().pushPose(); g.pose().translate(0, 0, 700); Art.tip(g, font, tip, false, mx, my); g.pose().popPose(); }
            return;
        }
        if (info != null) {
            info.render(g, mx, my);
            if (tip != null) { g.pose().pushPose(); g.pose().translate(0, 0, 700); Art.tip(g, font, tip, true, mx, my); g.pose().popPose(); }  /* over the popup */
            return;
        }
        if (confirming) confirm(g, mx, my, row(selected));
        else if (tip != null) Art.tip(g, font, tip, false, mx, my);
        else renderTooltip(g, mx, my);
    }

    /** the title on the left, clipped before the tabs; a named one says what it is in the dimmer thread (spec, Checkout:
     *  Names). No coordinates: they do not matter to a player (Shane, 2026-11-24) */
    private void header(GuiGraphics g, int mx, int my) {
        if (sites != null) picker.button(g, font, views.open ? -1 : mx, my);
        else {
            int room = VIEW_X - 8 - 6;
            g.drawString(font, font.plainSubstrByWidth(title.getString(), room), leftPos + 8, topPos + 6, Art.THREAD, false);
            Component kind = Component.translatable("block.rancher_companion.hatchery");
            if (view.named() && font.width(title) + 6 + font.width(kind) <= room)
                g.drawString(font, kind, leftPos + 8 + font.width(title) + 6, topPos + 6, Art.DIM, false);
        }
        var t = views.button(g, font, Component.translatable("screen.rancher_companion.tab." + (breeding() ? "breeding" : "roster")),
            Component.translatable("screen.rancher_companion.tab.tip"), leftPos, topPos, picker.open ? -1 : mx, my);
        if (t != null) tip = t;
    }

    /** the view drop-down's entries: Roster; Breeding, shut on another place (breed at that hatchery; Shane, 2026-11-28);
     *  Permissions only where the people button showed (ScreenAccess.permsShown: the owner's screen, a member's) */
    List<Dropdown.Entry> viewEntries() {
        List<Dropdown.Entry> out = new java.util.ArrayList<>();
        out.add(new Dropdown.Entry(Component.translatable("screen.rancher_companion.tab.roster"), null));
        out.add(new Dropdown.Entry(Component.translatable("screen.rancher_companion.tab.breeding"), remote() ? Component.translatable("screen.rancher_companion.tab.breeding_there") : null));
        if (access.permsShown()) out.add(new Dropdown.Entry(Component.translatable("screen.rancher_companion.perms.button"), null));
        return out;
    }

    /** a pick from the view drop-down, as a click on its entry does: 0 Roster, 1 Breeding, 2 Permissions */
    void pickView(int i) {
        if (i == 2) { if (access.permsShown()) { permissions = new PermissionsWindow(this); click(); } }
        else tab(i == 1);
    }


    void bar(GuiGraphics g, int mx, int my, int x, Component label, Component why, boolean danger) { bar(g, mx, my, x, BW, label, why, danger); }

    void bar(GuiGraphics g, int mx, int my, int x, int w, Component label, Component why, boolean danger) {
        int bx = leftPos + x, by = topPos + BAR_Y;
        boolean hover = Art.in(mx, my, bx, by, w, Art.BTN_H);
        Art.Btn st = why != null ? Art.Btn.DISABLED : danger && hover ? Art.Btn.DANGER : hover ? Art.Btn.HOVER : Art.Btn.NORMAL;
        Art.button(g, SPR, font, bx, by, w, st, label);
        if (hover && why != null) tip = List.of(why);
    }

    /** a roster row's highlight: picked, or under the mouse (dimmer) */
    void rowBox(GuiGraphics g, int x, int y, int w, boolean sel, boolean hover) {
        if (!sel && !hover) return;
        g.blit(SPR, x, y, 0, 220, w - 3, ROW_H - 2);
        g.blit(SPR, x + w - 3, y, 137, 220, 3, ROW_H - 2);
        g.blit(SPR, x, y + ROW_H - 2, 0, 243, w, 1);
        if (!sel) g.fill(x + 1, y + 1, x + w - 1, y + ROW_H - 2, 0x66170e1b);
    }

    /** a row's model, turned three quarters, in a 20 x 20 box */
    void portrait(GuiGraphics g, Row r, int x, int y) {
        float k = r.stage() == 1 ? 26 : r.stage() == 2 ? 17 : 11;  /* stage 2 and 3 models are at 75% (Dims.scale) */
        model(g, r.id().toString(), r.stage(), r.line(), r.diet(), r.horn(), r.hat(), r.ghost(), x, y, 20, 20, k);
    }

    /** a drekki model of this look, kept per key, in a w x h box */
    void model(GuiGraphics g, String key, int stage, int line, int horn, int hat, int x, int y, int w, int h, float k) {
        model(g, key, stage, line, 0, horn, hat, false, x, y, w, h, k);
    }

    /** diet: its body (spec, Stages: the diet decides the body; a Pup's is the same for every diet) */
    void model(GuiGraphics g, String key, int stage, int line, int diet, int horn, int hat, boolean ghost, int x, int y, int w, int h, float k) {
        Minecraft mc = Minecraft.getInstance();
        /* models draw above the GUI: none under a box (the confirm box, the picker's list, a popup) */
        if (mc.level == null || confirming && !breeding() || picker.covers(x, y, w, h) || views.covers(leftPos, topPos, viewEntries().size(), x, y, w, h) || naming != null || info != null || mentorSettings != null || permissions != null) return;
        ModelView.draw(g, key, stage, line, diet, horn, hat, ghost, 0, 0, x, y, w, h, k);
    }

    // ---- DrekkiInfo.Host: the info popup over this screen ----
    @Override public int infoLeft() { return leftPos; }
    @Override public int infoTop() { return topPos; }
    @Override public int infoWidth() { return dev.frosthaven.ranchercompanion.block.HatcheryMenu.W; }
    @Override public void infoTip(List<Component> t) { tip = t; }
    @Override public int[] infoRanks(dev.frosthaven.ranchercompanion.net.HatcheryView.Row r) { return StatArt.rowRanks(view.pos(), r.id()); }
    @Override public boolean infoBlood(dev.frosthaven.ranchercompanion.net.HatcheryView.Row r) { return StatArt.rowBlood(view.pos(), r.id()); }
    /** the popup's own model, drawn whatever covers the screen; its eyes in its astral, its body by its diet */
    @Override public void infoModel(GuiGraphics g, Row r, int x, int y, int w, int h, float k) {
        ModelView.draw(g, r.id() + "/info", r.stage(), r.line(), r.diet(), r.horn(), r.hat(), r.ghost(), r.astral(), r.astral2(), x, y, w, h, k);
    }

    private void confirm(GuiGraphics g, int mx, int my, Row sel) {
        g.pose().pushPose();
        g.pose().translate(0, 0, 400);  /* over the slots' items */
        g.fill(leftPos + 3, topPos + 3, leftPos + imageWidth - 3, topPos + imageHeight - 3, 0xC0100a12);
        int px = leftPos + 26, py = topPos + 50, pw = imageWidth - 52, ph = 70;
        g.fill(px, py, px + pw, py + ph, Art.PANEL);
        g.renderOutline(px, py, pw, ph, Art.EDGE);
        Component name = sel == null ? Component.empty() : sel.name();
        List<net.minecraft.util.FormattedCharSequence> lines = font.split(Component.translatable("screen.rancher_companion.release_confirm", name), pw - 12);
        for (int i = 0; i < lines.size(); i++) g.drawString(font, lines.get(i), px + 6, py + 6 + i * 10, Art.THREAD, false);
        boolean hy = Art.in(mx, my, px + 8, py + ph - 22, BW, Art.BTN_H), hn = Art.in(mx, my, px + pw - 8 - BW, py + ph - 22, BW, Art.BTN_H);
        Art.button(g, SPR, font, px + 8, py + ph - 22, BW, hy ? Art.Btn.DANGER : Art.Btn.NORMAL, Component.translatable("screen.rancher_companion.release"));
        Art.button(g, SPR, font, px + pw - 8 - BW, py + ph - 22, BW, hn ? Art.Btn.HOVER : Art.Btn.NORMAL, Component.translatable("screen.rancher_companion.keep"));
        g.pose().popPose();
    }

    // ---- for the self test (client/SelfTest): press a control by name, as a click on it would ----

    public HatcheryView view() { return view; }

    /** the picker's list, or null */
    public HatcherySites sites() { return sites; }

    public boolean pickerOpen() { return picker.open; }

    /** the permissions window is open (the self test) */
    public boolean permissionsOpen() { return permissions != null; }

    /** the permission mode the server says this hatchery is in (AccessModes), -1 before it says */
    public int permissionMode() { var m = modesHere(); return m == null ? -1 : m.mode(); }

    /** the players the permissions window lists, -1 while it is closed */
    public int permissionRows() { return permissions == null ? -1 : PermissionsWindow.given.size(); }

    /** a name field is open */
    public boolean naming() { return naming != null; }
    /** a roster row's info popup is open (the self test) */
    public boolean infoOpen() { return info != null; }
    /** the self test selects a row, as a click on it does */
    public void select(java.util.UUID id) { selected = id; }
    /** the selected row's drekki (the self test) */
    public java.util.UUID selectedId() { return selected; }
    /** the open info popup's trait row i, or null */
    /** scrolls the roster so row i shows (the self test); its index among the shown rows */
    public int showRow(int i) { roster.scroll = Math.max(0, i - ROWS + 1); return i - roster.scroll; }
    /** the self test: the info popup's view, its drop-down's button, and the middle of a part it drew ("coat", "blood", "stat_power") */
    public void infoView(String v) { if (info != null) info.showView(v); }
    public int[] infoViewButton() { return info == null ? null : info.viewButton(); }
    public int[] infoPart(String k) { int[] b = info == null ? null : info.spots.get(k); return b == null ? null : new int[]{b[0] + b[2] / 2, b[1] + b[3] / 2}; }

    public int[] infoTrait(int i) { if (info != null && !info.view().equals("TRAITS")) info.showView("traits"); return info == null ? null : info.traitSpot(i); }

    /** types into the open name popup (as keys or a paste would) */
    public void type(String text) { if (naming != null) naming.set(text); }

    /** the open name popup shows Unlocked Typing's buttons */
    public boolean formatButtonsShown() { return naming != null && naming.hasFormatButtons(); }

    public void enter() { keyPressed(org.lwjgl.glfw.GLFW.GLFW_KEY_ENTER, 0, 0); }

    /** the self test's mouse (a cursor moved by the program does not reach a headless window): screen coordinates, or null */
    public static int[] testMouse;

    /** the names the open parent picker lists, empty when it is closed */
    public List<String> pickerNames() { return breed.picking == 0 || breed.picking == 3 ? List.of() : breed.choiceNames(); }

    /** the open picker's scroll (the parent list, or the Heirloom trait list) */
    public int pickScroll() { return breed.pickScroll(); }

    /** the Heirloom trait picker is open */
    public boolean keepPickerOpen() { return breed.picking == 3; }

    /** parent 0 (A) or 1 (B)'s name, "" when not picked */
    public String parentName(int i) { Row r = row(breed.parent(i)); return r == null ? "" : r.name().getString(); }

    /** the egg slot's center, in GUI pixels */
    public int[] eggCenter() { return new int[]{leftPos + 40, topPos + dev.frosthaven.ranchercompanion.block.HatcheryMenu.NEST_Y + 8}; }

    /** presses a named control, as a click on it would (ScreenSpots) */
    public boolean press(String what) {
        /* the old tabs and people button, now the view drop-down's entries: picked as a click on the entry picks it */
        if (what.equals("tab_roster") || what.equals("tab_breeding") || what.equals("perms")) {
            int i = what.equals("tab_roster") ? 0 : what.equals("tab_breeding") ? 1 : 2;
            if (i == 2 && !access.permsShown() || i == 1 && remote()) return false;
            pickView(i);
            return true;
        }
        if (what.equals("format_help")) { int[] a = spot(what); return a != null && mouseClicked(a[0], a[1], 0); }
        int[] at = ScreenSpots.press(this, what);
        return at != null && mouseClicked(at[0], at[1], 0);
    }

    /** the spot of a named control, for hovering (screen coordinates) */
    public int[] spot(String what) { return ScreenSpots.spot(this, what); }

    public List<Component> shownTip() { return tip; }
    public int[] knob() { var b = ScreenSpots.bar(this); return b == null ? null : b.probe(); }  /* the shown scroll bar's knob (ScrollBar.Bar.probe), or null */

    /** the self test's screenshots: the nest row shows this reason (a key under message.rancher_companion.hatch.) in place
     *  of the first real one, to see a long one wrap */
    public static String reasonForTest;

    /** the self test's screenshots: the mentor settings show every group (a dev run has no Create) */
    public static boolean allGroupsForTest;

    /** the mentor settings popup's ticks as shown (Mentors bits), or -1 when it is closed */
    public int raiseShown() { return mentorSettings == null ? -1 : mentorSettings.raise; }

    /** whether the child's preview showed its coat (false: the "?" badge) */
    public boolean previewKnown() { return breed.lastKnown; }

    /** the eyes the preview showed: "1/2" (one of), "1+2" (one eye each) */
    public String previewEyes() { return breed.lastEyes; }

    /** the Heirloom Tonic's trait picked in the screen, or null */
    public String keepTrait() { return breed.keep; }

    /** the odds the preview's traits tooltip shows, by trait id */
    public java.util.Map<String, Double> previewOdds() { return breed.lastOdds; }

    /** how far the breeding is, 0 to 1, or -1 when none */
    public float breedProgress() { return view.breeding() ? breed.progress() : -1; }

    // ---- input ----

    void send(Ranch.Action a, UUID id, UUID other) { send(a, id, other, ""); }

    void send(Ranch.Action a, UUID id, UUID other, String trait) {
        PacketDistributor.sendToServer(new HatcheryAction(view.pos(), a.ordinal(), id == null ? HatcheryAction.NONE : id, other == null ? HatcheryAction.NONE : other, trait == null ? "" : trait));
        click();
    }

    static void click() {
        Minecraft.getInstance().getSoundManager().play(net.minecraft.client.resources.sounds.SimpleSoundInstance.forUI(net.minecraft.sounds.SoundEvents.UI_BUTTON_CLICK, 1f));
    }

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        if (naming != null) { naming.click(mx, my, button); return true; }
        if (permissions != null) { if (button == 0 && permissions.click(mx, my)) { permissions = null; click(); } return true; }
        if (info != null) { if (info.click(mx, my)) { info = null; click(); } return true; }
        if (mentorSettings != null) { if (mentorSettings.click(mx, my)) { mentorSettings = null; click(); } return true; }
        if (button != 0) return super.mouseClicked(mx, my, button);
        Row sel = row(selected);
        if (confirming) {
            int px = leftPos + 26, py = topPos + 50, pw = imageWidth - 52, ph = 70;
            if (Art.in(mx, my, px + 8, py + ph - 22, BW, Art.BTN_H) && sel != null) send(Ranch.Action.RELEASE, sel.id(), null);
            if (Art.in(mx, my, px + 8, py + ph - 22, BW, Art.BTN_H) || Art.in(mx, my, px + pw - 8 - BW, py + ph - 22, BW, Art.BTN_H)) confirming = false;
            return true;
        }
        if (!picker.open) {
            int v = views.click(mx, my, viewEntries(), leftPos, topPos);
            if (v >= 0) { pickView(v); return true; }
            if (v == -1) { click(); return true; }
        }
        if (sites != null && picker.click(mx, my)) return true;
        if (breeding()) return breed.click(mx, my) || super.mouseClicked(mx, my, button);
        return roster.click(mx, my) || super.mouseClicked(mx, my, button);
    }

    @Override public boolean mouseDragged(double mx, double my, int button, double dx, double dy) { return button == 0 && grip.drag(my) || super.mouseDragged(mx, my, button, dx, dy); }
    @Override public boolean mouseReleased(double mx, double my, int button) { return button == 0 && grip.release() || super.mouseReleased(mx, my, button); }

    @Override
    public boolean mouseScrolled(double mx, double my, double dx, double dy) {
        if (permissions != null) return permissions.scroll(dy);
        if (picker.scroll(dy)) return true;
        if (views.open) return true;  /* nothing under the open view list scrolls */
        if (breeding()) return breed.scroll(dy) || super.mouseScrolled(mx, my, dx, dy);
        return roster.scroll(mx, my, dy) || super.mouseScrolled(mx, my, dx, dy);
    }

    @Override
    public boolean charTyped(char c, int mods) {
        if (naming != null) { naming.typed(c, mods); return true; }
        return super.charTyped(c, mods);
    }

    @Override
    public boolean keyPressed(int key, int scan, int mods) {
        if (naming != null) { naming.key(key, scan, mods); return true; }
        if (key == org.lwjgl.glfw.GLFW.GLFW_KEY_ESCAPE) {
            if (picker.open) { picker.open = false; return true; }
            if (views.open) { views.open = false; return true; }
            if (permissions != null) { permissions = null; return true; }
            if (info != null) { if (!info.closeList()) info = null; return true; }
            if (mentorSettings != null) { mentorSettings = null; return true; }
            if (confirming) { confirming = false; return true; }
            if (breed.picking != 0) { breed.picking = 0; return true; }
        }
        return super.keyPressed(key, scan, mods);
    }
}
