package dev.frosthaven.ranchercompanion.client.screen;

import dev.frosthaven.ranchercompanion.RancherCompanion;
import dev.frosthaven.ranchercompanion.adventure.BoardData;
import dev.frosthaven.ranchercompanion.adventure.BoardData.DrekkiView;
import dev.frosthaven.ranchercompanion.adventure.BoardData.PartyView;
import dev.frosthaven.ranchercompanion.adventure.BoardData.QuestView;
import dev.frosthaven.ranchercompanion.adventure.Risk;
import dev.frosthaven.ranchercompanion.adventure.Route.Member;
import dev.frosthaven.ranchercompanion.net.BoardNet;
import dev.frosthaven.ranchercompanion.net.BoardNet.BoardAct;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * The Drekki Adventure Board's window (spec, "Drekki Adventure Board": the board screen), three columns in the mod's
 * screen style: the quest list and the parties out ({@link BoardList}), the selected route with the party ({@link
 * BoardRoute}), the rewards with Send or Recall ({@link BoardRewards}); the drekki picker ({@link BoardPicker}) and a
 * confirm dialog over them. Labels and icons only: every explanation is hover text. All it shows comes from the server's
 * BoardView packets (BoardData); it asks for a fresh view every two seconds while open, so times and revealed steps move
 * on, and keeps its selections across each.
 */
public final class BoardScreen extends Screen {
    static final ResourceLocation TEX = ResourceLocation.fromNamespaceAndPath(RancherCompanion.ID, "textures/gui/board.png");
    /** the window and its three wells (tools/screen_textures.py board(): the same numbers) */
    static final int W = 356, H = 216, TEX_W = 512, TEX_H = 256;
    static final int LX = 9, CX = 121, RX = 265, WY = 22, WH = 186, LW = 108, CW = 140, RW = 82;
    /** a fresh view is asked this often (ticks) */
    static final int REFRESH = 40;

    final BlockPos pos;
    BoardData data;
    /** client ticks since the view came: the shown time moves on between views */
    int age;
    int left, top;
    /** the list shown: false the quests, true the parties out */
    boolean activeList;
    /** the selected quest's slot, or -1; the selected party's id, or null */
    int questSlot = -1;
    UUID partyId;
    /** the party being built: up to four drekki ids (null: an empty slot) */
    final UUID[] party = new UUID[4];
    /** a quest just sent: its party shows once the view has it */
    private int sentSlot = -1;
    private List<UUID> partiesBefore = List.of();
    final BoardList list = new BoardList(this);
    final BoardRoute route = new BoardRoute(this);
    final BoardRewards rewards = new BoardRewards(this);
    /** the drekki picker (one party slot's), or null */
    BoardPicker picker;
    /** the open confirm dialog, or null */
    ConfirmBox confirm;
    final ScrollBar.Grip grip = new ScrollBar.Grip();
    Dropdown link;
    /** what the pointer is over this frame: text lines, or an item's own tooltip */
    List<Component> tip;
    ItemStack tipItem = ItemStack.EMPTY;

    public BoardScreen(BlockPos pos, BoardData data) {
        super(Component.translatable("block.rancher_companion.drekki_adventure_board"));
        this.pos = pos;
        this.data = data;
        pickFirst();
    }

    // ---- the server's views ----

    /** a view from the server: opens the window (a click) or refreshes the open one at that board */
    public static void show(BoardNet.BoardView v) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;
        BoardData d = BoardData.load(v.data(), mc.level.registryAccess());
        if (mc.screen instanceof BoardScreen s && s.pos.equals(v.pos())) s.update(d);
        else if (v.open()) mc.setScreen(new BoardScreen(v.pos(), d));
    }

    void update(BoardData d) {
        data = d;
        age = 0;
        if (sentSlot >= 0 && quest(sentSlot) == null) {  /* the quest sent left the list: show its party */
            for (PartyView p : d.parties()) if (!partiesBefore.contains(p.id())) { activeList = true; partyId = p.id(); java.util.Arrays.fill(party, null); }
            sentSlot = -1;
        }
        if (questSlot >= 0 && quest(questSlot) == null) questSlot = -1;
        if (partyId != null && partyView(partyId) == null) partyId = null;
        for (int i = 0; i < party.length; i++) if (party[i] != null && eligible(party[i]) == null) party[i] = null;
        pickFirst();
        list.clamp();
    }

    private void pickFirst() {
        if (questSlot < 0 && !data.quests().isEmpty()) questSlot = data.quests().get(0).quest().slot();
        if (partyId == null && !data.parties().isEmpty()) partyId = data.parties().get(0).id();
        if (activeList && data.parties().isEmpty()) activeList = false;
    }

    QuestView quest(int slot) {
        for (QuestView q : data.quests()) if (q.quest().slot() == slot) return q;
        return null;
    }

    PartyView partyView(UUID id) {
        if (id == null) return null;
        for (PartyView p : data.parties()) if (p.id().equals(id)) return p;
        return null;
    }

    /** the quest the middle and right columns show (the quest list's pick), or null */
    QuestView quest() { return activeList ? null : quest(questSlot); }

    /** the party the middle and right columns show (the Active list's pick), or null */
    PartyView shownParty() { return activeList ? partyView(partyId) : null; }

    DrekkiView drekki(UUID id) {
        for (DrekkiView d : data.drekki()) if (d.member().id().equals(id)) return d;
        return null;
    }

    /** an eligible drekki by id, or null */
    DrekkiView eligible(UUID id) { DrekkiView d = drekki(id); return d != null && d.eligible() ? d : null; }

    /** the party being built, in slot order */
    List<Member> members() {
        List<Member> out = new ArrayList<>();
        for (UUID id : party) { DrekkiView d = id == null ? null : drekki(id); if (d != null) out.add(d.member()); }
        return out;
    }

    /** the risk of the selected quest for the party being built (Risk, the server's own formulas), or null */
    Risk.Report risk() {
        QuestView q = quest();
        List<Member> m = members();
        return q == null || m.isEmpty() ? null : Risk.of(q.quest(), m, data.dayTime() + age);
    }

    /** the game time now, moved on from the view's */
    long now() { return data.gameTime() + age; }

    // ---- actions ----

    void act(int action, int slot, List<UUID> ids, net.minecraft.core.GlobalPos at) {
        PacketDistributor.sendToServer(new BoardAct(pos, action, slot, 0, ids, at));
        HatcheryScreen.click();
    }

    /** Send: the selected quest with the party built */
    void send() {
        QuestView q = quest();
        List<UUID> ids = new ArrayList<>();
        for (UUID id : party) if (id != null) ids.add(id);
        if (q == null || ids.isEmpty()) return;
        sentSlot = q.quest().slot();
        partiesBefore = data.parties().stream().map(PartyView::id).toList();
        act(BoardAct.SEND, q.quest().slot(), ids, null);
    }

    /** Recall: asks first, then the shown party comes home and its quest ends */
    void askRecall() {
        PartyView p = shownParty();
        if (p == null) return;
        List<ConfirmBox.Line> lines = new ArrayList<>();
        lines.add(new ConfirmBox.Line(Component.translatable("screen.rancher_companion.recall.quest_ends"), Art.WARN));
        lines.add(new ConfirmBox.Line(Component.translatable("screen.rancher_companion.recall.party",
            String.join(", ", p.members().stream().map(Member::name).toList())), Art.DIM));
        confirm = ConfirmBox.of(Component.translatable("screen.rancher_companion.board.recall_ask", p.name()), lines,
            Component.translatable("screen.rancher_companion.recall"), () -> act(BoardAct.RECALL, 0, List.of(p.id()), null));
        HatcheryScreen.click();
    }

    // ---- frame ----

    @Override
    protected void init() {
        left = (width - W) / 2;
        top = (height - H) / 2;
        link = new Dropdown(HatcheryScreen.TABS, W - 6 - LINK_W, LINK_W);
    }

    static final int LINK_W = 130;

    @Override public boolean isPauseScreen() { return false; }

    @Override
    public void tick() {
        age++;
        if (age % REFRESH == 0) PacketDistributor.sendToServer(BoardAct.of(pos, BoardAct.REFRESH));
    }

    @Override
    public void removed() {
        PacketDistributor.sendToServer(BoardAct.of(pos, BoardAct.CLOSE));
        super.removed();
    }

    /** the self tests' pointer (screen coordinates), or null */
    public static int[] testMouse;

    /** a popup covers the columns: models and hovers under it are off */
    boolean covered() { return picker != null || confirm != null || link != null && link.open; }

    @Override
    public void render(GuiGraphics g, int mx, int my, float pt) {
        if (testMouse != null) { mx = testMouse[0]; my = testMouse[1]; }
        ModelView.pointer(mx, my);
        tip = null;
        tipItem = ItemStack.EMPTY;
        renderTransparentBackground(g);
        g.blit(TEX, left, top, 0, 0, W, H, TEX_W, TEX_H);
        int cx = covered() ? -1 : mx, cy = covered() ? -1 : my;
        header(g, confirm != null || picker != null ? -1 : mx, my);
        list.render(g, cx, cy);
        route.render(g, cx, cy);
        rewards.render(g, cx, cy);
        if (link.open) { var t = link.list(g, font, linkEntries(), linkShown(), left, top, mx, my); if (t != null) tip = t; }
        if (picker != null) picker.render(g, confirm != null ? -1 : mx, confirm != null ? -1 : my);
        if (confirm != null) { confirm.render(g, left, top, W, H, mx, my); return; }
        g.pose().pushPose();
        g.pose().translate(0, 0, 500);
        if (!tipItem.isEmpty()) g.renderTooltip(font, tipItem, mx, my);
        else if (tip != null) Art.tip(g, font, tip, true, mx, my);
        g.pose().popPose();
    }

    @Override
    public void renderBackground(GuiGraphics g, int mx, int my, float pt) {}

    /** the title (a colony board's colony) and the linked hatchery: a drop-down when the viewer may move the link */
    private void header(GuiGraphics g, int mx, int my) {
        Component title = data.colonyBoard() ? Component.translatable("screen.rancher_companion.board.colony_title", data.colony()) : this.title;
        Art.nameCut(g, font, title, left + 8, top + 6, W - LINK_W - 20, Art.THREAD);
        Component name = data.hatchery() == null ? Component.translatable("screen.rancher_companion.board.no_link") : data.hatcheryName();
        if (linkable()) {
            var t = link.button(g, font, Component.empty(), null, left, top, mx, my);
            boolean cut = Art.nameCut(g, font, name, left + link.x + 5, top + Dropdown.Y + 2, link.w - 18, Art.THREAD);
            if (t != null || Art.in(mx, my, left + link.x, top + Dropdown.Y, link.w, Dropdown.H) && !link.open)
                tip = cut ? List.of(name, Component.translatable("screen.rancher_companion.board.link.tip").withStyle(net.minecraft.ChatFormatting.GRAY))
                    : List.of(Component.translatable("screen.rancher_companion.board.link"), Component.translatable("screen.rancher_companion.board.link.tip").withStyle(net.minecraft.ChatFormatting.GRAY));
        } else {
            int w = Math.min(font.width(name), LINK_W - 8), x = left + W - 8 - w;
            Art.nameCut(g, font, name, x, top + 6, LINK_W - 8, Art.DIM);
            if (Art.in(mx, my, x, top + 5, w, 10)) tip = List.of(Component.translatable("screen.rancher_companion.board.link"), name.copy().withStyle(net.minecraft.ChatFormatting.GRAY));
        }
    }

    /** the viewer may move the link and has somewhere to move it */
    boolean linkable() { return data.mayLink() && !data.hatcheries().isEmpty(); }

    List<Dropdown.Entry> linkEntries() {
        List<Dropdown.Entry> out = new ArrayList<>();
        for (BoardData.Site s : data.hatcheries()) out.add(new Dropdown.Entry(s.name(), null));
        return out;
    }

    int linkShown() {
        for (int i = 0; i < data.hatcheries().size(); i++) if (data.hatcheries().get(i).pos().equals(data.hatchery())) return i;
        return -1;
    }

    /** a drekki's mini model from its look, in a box; nothing while a popup covers the columns (models draw above the GUI) */
    void model(GuiGraphics g, String key, DrekkiView d, int x, int y, int w, int h, float k, boolean always) {
        if (d == null || d.look() == null || d.look().isEmpty() || !always && covered()) return;
        ModelView.drawLook(g, "board/" + key + "/" + d.member().id(), d.look(), x, y, w, h, k);
    }

    // ---- input ----

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        if (confirm != null) { ConfirmBox open = confirm; if (open.click(mx, my, left, top, W, H) && confirm == open) confirm = null; return true; }
        if (picker != null) { if (button == 0) picker.click(mx, my); return true; }
        if (button != 0) return super.mouseClicked(mx, my, button);
        if (linkable()) {
            int v = link.click(mx, my, linkEntries(), left, top);
            if (v >= 0) { act(BoardAct.LINK, 0, List.of(), data.hatcheries().get(v).pos()); return true; }
            if (v == -1) { HatcheryScreen.click(); return true; }
        }
        return list.click(mx, my) || route.click(mx, my) || rewards.click(mx, my) || super.mouseClicked(mx, my, button);
    }

    @Override public boolean mouseDragged(double mx, double my, int button, double dx, double dy) { return button == 0 && grip.drag(my) || super.mouseDragged(mx, my, button, dx, dy); }
    @Override public boolean mouseReleased(double mx, double my, int button) { return button == 0 && grip.release() || super.mouseReleased(mx, my, button); }

    @Override
    public boolean mouseScrolled(double mx, double my, double dx, double dy) {
        if (confirm != null) return true;
        if (picker != null) return picker.scroll(dy);
        return list.scroll(mx, my, dy) || super.mouseScrolled(mx, my, dx, dy);
    }

    @Override
    public boolean keyPressed(int key, int scan, int mods) {
        if (key == org.lwjgl.glfw.GLFW.GLFW_KEY_ESCAPE) {
            if (confirm != null) { confirm = null; return true; }
            if (picker != null) { picker = null; return true; }
            if (link != null && link.open) { link.open = false; return true; }
        }
        if (minecraft != null && minecraft.options.keyInventory.matches(key, scan) && confirm == null && picker == null) { onClose(); return true; }
        return super.keyPressed(key, scan, mods);
    }

    // ---- the self tests: state and named spots (screen coordinates), pressed as a click on them would ----

    public BoardData data() { return data; }
    public boolean pickerOpen() { return picker != null; }
    public boolean confirmOpen() { return confirm != null; }
    public boolean showsActive() { return activeList; }
    public int questSlot() { return questSlot; }
    public UUID partyId() { return partyId; }
    public List<UUID> partyIds() { List<UUID> l = new ArrayList<>(); for (UUID u : party) if (u != null) l.add(u); return l; }
    public List<Component> shownTip() { return tip; }
    /** the picker row of a drekki in its shown sort, or -1 */
    public int pickIndex(UUID id) { return picker == null ? -1 : picker.indexOf(id); }
    /** the index of a quest in the Quests list, or -1 */
    public int questRow(int slot) { for (int i = 0; i < data.quests().size(); i++) if (data.quests().get(i).quest().slot() == slot) return i; return -1; }

    /** the spot of a named control: "tab_quests", "tab_active", "row<i>", "node<i>", "hazard<i>_<j>", "astral<i>",
     *  "bar<i>", "event<i>_<j>", "slot<i>", "pick<i>" (a picker row), "reward<i>", "tier", "send", "recall", "link",
     *  "link<i>", "yes", "no" */
    public int[] spot(String what) {
        if (what.equals("yes")) return confirm == null ? null : confirm.yesSpot(left, top, W, H);
        if (what.equals("no")) return confirm == null ? null : confirm.noSpot(left, top, W, H);
        if (what.equals("link")) return link.buttonSpot(left, top);
        if (what.startsWith("link")) return link.rowSpot(Integer.parseInt(what.substring(4)), linkEntries().size(), left, top);
        if (what.startsWith("pick")) return picker == null ? null : picker.rowSpot(Integer.parseInt(what.substring(4)));
        int[] a = list.spot(what);
        if (a == null) a = route.spot(what);
        if (a == null) a = rewards.spot(what);
        return a;
    }

    /** presses a named control */
    public boolean press(String what) { int[] a = spot(what); return a != null && mouseClicked(a[0], a[1], 0); }

    /** points at a named control (its hover shows in the next frame) */
    public boolean hover(String what) { int[] a = spot(what); if (a == null) return false; testMouse = a; return true; }
}
