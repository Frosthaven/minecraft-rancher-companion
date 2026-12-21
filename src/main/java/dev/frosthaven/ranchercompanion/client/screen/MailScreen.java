package dev.frosthaven.ranchercompanion.client.screen;

import dev.frosthaven.ranchercompanion.RancherCompanion;
import dev.frosthaven.ranchercompanion.block.MailMenu;
import dev.frosthaven.ranchercompanion.net.HatcheryView;
import dev.frosthaven.ranchercompanion.net.MailAct;
import dev.frosthaven.ranchercompanion.net.MailLetter;
import dev.frosthaven.ranchercompanion.net.MailList;
import dev.frosthaven.ranchercompanion.net.MailSync;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Inventory;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * The mail window (spec, Mail), over the player's inventory, in the hatchery screen's frame: the title, the view drop-down
 * (Inbox, Sent, Quest; the hatchery's header drop-down), one well that shows the list, an open letter or the compose view
 * ({@link MailViews}, {@link MailCompose}), and the bar under it (Write, the courier with Hire or Dismiss; in a letter Back,
 * its action and Reply at the right; the courier, here or in a letter, opens its details). Labels only: every explanation is hover text. The list is the server's (MailSync); every action
 * goes to the server (MailAct), which checks it again. A 0.13.2 server sends light rows (MailList) and the opened letter
 * whole on request (MailLetter, asked by MailAct.READ); an older one its whole list (MailSync).
 */
public final class MailScreen extends AbstractContainerScreen<MailMenu> implements DrekkiInfo.Host {
    static final ResourceLocation TEX = ResourceLocation.fromNamespaceAndPath(RancherCompanion.ID, "textures/gui/mail.png");
    static final int WELL_X = 9, WELL_Y = 22, WELL_W = 214, WELL_H = 98, BAR_Y = 124, BW = 60, VIEW_W = 72, VIEW_X = MailMenu.W - 6 - VIEW_W;
    static final int GOLD = 0xFFE0B860;

    enum View { INBOX, SENT, QUEST }

    /** a mailbox opens on its Inbox */
    View view = View.INBOX;
    MailSync sync;
    /** the letter shown, or null (the list) */
    UUID open;
    boolean composing;
    final Dropdown views = new Dropdown(HatcheryScreen.TABS, VIEW_X, VIEW_W);
    final MailViews list = new MailViews(this);
    final MailCompose compose = new MailCompose(this);
    /** the held scroll bar: the list's or the open letter's (ScrollBar) */
    final ScrollBar.Grip grip = new ScrollBar.Grip();
    NameDialog naming;
    DrekkiInfo info;
    /** what the mouse is over this frame, shown after everything */
    List<Component> tip;

    public MailScreen(MailMenu menu, Inventory inv, Component title) {
        super(menu, inv, title);
        imageWidth = MailMenu.W;
        imageHeight = MailMenu.H;
        inventoryLabelY = 10000;
        titleLabelY = 10000;
    }

    /** every player who joined this world: the To field's suggestions (PlayerNames) */
    public static void names(java.util.List<String> l) { NameDialog.mailNames = java.util.List.copyOf(l); }

    /** the server's list: for the open window at that mailbox (an older server's whole list) */
    public static void show(MailSync s) {
        if (Minecraft.getInstance().screen instanceof MailScreen m && m.menu.pos.equals(s.pos())) { m.rows = null; m.update(s); }
    }

    /** the light list of a 0.13.2 server (MailList): the opened letter keeps what came of it (detail) */
    public static void showList(MailList l) {
        if (Minecraft.getInstance().screen instanceof MailScreen m && m.menu.pos.equals(l.head().pos())) { m.rows = l; m.update(l.model(m.detail)); }
    }

    /** a part of the letter this window reads (MailLetter) */
    public static void showLetter(MailLetter l) {
        if (!(Minecraft.getInstance().screen instanceof MailScreen m) || !m.menu.pos.equals(l.pos())) return;
        m.readWait = 0;
        m.incoming = MailLetter.Detail.add(m.incoming, l);
        /* a letter sent again (after a take) is shown whole when its last part came; a letter seen first, part by part */
        if (m.incoming == null) return;
        if (m.incoming.whole() || m.detail == null || !m.detail.id().equals(m.incoming.id())) m.detail = m.incoming;
        if (m.incoming.whole()) m.incoming = null;
        if (m.rows != null) m.update(m.rows.model(m.detail));
    }

    /** the last light list (null: the server sent the whole MailSync), the letter read last as shown, and the parts of it
     *  still coming */
    private MailList rows;
    private MailLetter.Detail detail, incoming;
    /** ticks since this window last asked for its open letter or got a part of it */
    private int readWait;

    /** the server sends a letter's contents on request (MailLetter, 0.13.2); an older server sent them in its list */
    static boolean reads() {
        var c = Minecraft.getInstance().getConnection();
        return c != null && c.hasChannel(MailLetter.TYPE);
    }

    /** asks for a letter's whole contents (null: none) */
    private void read(UUID id) {
        readWait = 0;
        PacketDistributor.sendToServer(MailAct.of(menu.pos, MailAct.READ, id, 0));
    }

    /** back from a letter to the list: the server stops sending it */
    void closeLetter() {
        if (open != null && reads()) read(null);
        open = null;
    }

    @Override
    protected void containerTick() {
        super.containerTick();
        MailSync.Mail m = open == null || composing ? null : letter(open);
        if (m != null && !m.loaded() && reads() && ++readWait >= 100) read(open);  /* no part for 5 s (a READ over the server's rate): ask again */
    }

    private void update(MailSync s) {
        int sentBefore = sync == null ? -1 : count(View.SENT);
        sync = s;
        if (open != null && letter(open) == null) open = null;
        if (composing && compose.waiting && sentBefore >= 0 && count(View.SENT) > sentBefore) compose.sent();  /* this viewer's own send only: another window's send leaves this draft */
        list.clampScroll();
    }

    @Override
    protected void init() {
        super.init();
        compose.init();
        naming = null;  /* a resize moves the screen: the name popup placed at open closes, as a cancel would */
    }

    @Override
    public boolean isPauseScreen() { return false; }

    /** a widget of this screen (the compose view's text) */
    void widget(net.minecraft.client.gui.components.AbstractWidget w) { addRenderableWidget(w); }

    // ---- the list ----

    MailSync.Mail letter(UUID id) {
        if (sync == null || id == null) return null;
        for (MailSync.Mail m : sync.letters()) if (m.id().equals(id)) return m;
        return null;
    }

    static int bit(View v) { return v == View.INBOX ? MailSync.Mail.INBOX : v == View.SENT ? MailSync.Mail.SENT : MailSync.Mail.QUEST; }

    /** the letters the view shows, in the server's order (newest first) */
    List<MailSync.Mail> shown() {
        List<MailSync.Mail> out = new ArrayList<>();
        if (sync != null) for (MailSync.Mail m : sync.letters()) if (m.in(bit(view))) out.add(m);
        return out;
    }

    int count(View v) { int n = 0; if (sync != null) for (MailSync.Mail m : sync.letters()) if (m.in(bit(v))) n++; return n; }

    int unread() { int n = 0; if (sync != null) for (MailSync.Mail m : sync.letters()) if (m.in(MailSync.Mail.INBOX) && !m.has(MailSync.Mail.OPENED)) n++; return n; }

    void act(int op, UUID letter, int value) { PacketDistributor.sendToServer(MailAct.of(menu.pos, op, letter, value)); HatcheryScreen.click(); }

    void act(net.minecraft.network.protocol.common.custom.CustomPacketPayload a) { PacketDistributor.sendToServer(a); HatcheryScreen.click(); }

    /** opens a letter (the Inbox's unread ones are marked read on the server) */
    void openLetter(MailSync.Mail m) {
        open = m.id();
        list.textScroll = 0;
        list.cells.scroll = 0;
        if (reads()) { read(m.id()); HatcheryScreen.click(); }  /* the server marks it read and sends it whole */
        else if (m.in(MailSync.Mail.INBOX) && !m.has(MailSync.Mail.OPENED)) act(MailAct.OPEN, m.id(), 0); else HatcheryScreen.click();
    }

    void pick(View v) { view = v; closeLetter(); list.scroll = 0; setComposing(false); }

    void setComposing(boolean on) {
        if (composing == on) return;
        composing = on;
        menu.composing = on;
        if (minecraft != null && minecraft.gameMode != null) minecraft.gameMode.handleInventoryButtonClick(menu.containerId, on ? 1 : 0);
        compose.shown(on);
    }

    // ---- drawing ----

    @Override
    protected void renderBg(GuiGraphics g, float pt, int mx, int my) {
        g.blit(TEX, leftPos, topPos, 0, 0, imageWidth, imageHeight);
        boolean shut = views.open || naming != null || info != null;
        int cx = shut ? -1 : mx, cy = shut ? -1 : my;
        header(g, naming != null || info != null ? -1 : mx, my);
        if (sync == null) return;
        if (composing) compose.render(g, cx, cy);
        else if (open != null) list.letter(g, letter(open), cx, cy);
        else list.list(g, cx, cy);
    }

    @Override
    protected void renderLabels(GuiGraphics g, int mx, int my) {}

    private void header(GuiGraphics g, int mx, int my) {
        Component title = sync == null || sync.owner().equals(Minecraft.getInstance().player.getGameProfile().getName())
            ? Component.translatable("block.rancher_companion.mailbox") : Component.translatable("screen.rancher_companion.mail.of", sync.owner());
        int room = VIEW_X - 8 - 6;
        g.drawString(font, font.plainSubstrByWidth(title.getString(), room - 40), leftPos + 8, topPos + 6, Art.THREAD, false);
        int n = unread();
        if (n > 0) {  /* a chip with the unread count, the new mail's color */
            Component c = Component.translatable("screen.rancher_companion.mail.new", n);
            int x = leftPos + 8 + Math.min(font.width(title), room - 40) + 6;
            g.drawString(font, c, x, topPos + 6, Art.GLOW, false);
            if (Art.in(mx, my, x, topPos + 4, font.width(c), 11)) tip = List.of(Component.translatable("screen.rancher_companion.mail.new.tip", n));
        }
        Component shown = composing ? Component.translatable("screen.rancher_companion.mail.new_letter") : label(view);  /* a letter keeps the view it came from */
        var t = views.button(g, font, shown, Component.translatable("screen.rancher_companion.mail.view.tip"), leftPos, topPos, mx, my);
        if (t != null) tip = t;
    }

    static Component label(View v) { return Component.translatable("screen.rancher_companion.mail." + v.name().toLowerCase(java.util.Locale.ROOT)); }

    List<Dropdown.Entry> entries() {
        List<Dropdown.Entry> out = new ArrayList<>();
        for (View v : View.values()) out.add(new Dropdown.Entry(label(v), null));
        return out;
    }

    /** a bar button: its tip when it is shut and hovered (why) */
    boolean bar(GuiGraphics g, int mx, int my, int x, int w, Component label, Component why, boolean danger) {
        int bx = leftPos + x, by = topPos + BAR_Y;
        boolean hover = Art.in(mx, my, bx, by, w, Art.BTN_H);
        Art.Btn st = why != null ? Art.Btn.DISABLED : danger && hover ? Art.Btn.DANGER : hover ? Art.Btn.HOVER : Art.Btn.NORMAL;
        Art.button(g, HatcheryScreen.SPR, font, bx, by, w, st, label);
        if (hover && why != null) tip = List.of(why);
        return hover;
    }

    boolean inBar(double mx, double my, int x, int w) { return Art.in(mx, my, leftPos + x, topPos + BAR_Y, w, Art.BTN_H); }

    @Override
    public void render(GuiGraphics g, int mx, int my, float pt) {
        if (testMouse != null) { mx = testMouse[0]; my = testMouse[1]; }
        ModelView.pointer(mx, my);
        tip = null;
        super.render(g, mx, my, pt);
        if (views.open) { var t = views.list(g, font, entries(), view.ordinal(), leftPos, topPos, mx, my); if (t != null) tip = t; }
        if (naming != null) { naming.render(g, mx, my, pt); return; }
        if (info != null) {
            info.render(g, mx, my);
            if (tip != null) { g.pose().pushPose(); g.pose().translate(0, 0, 700); Art.tip(g, font, tip, true, mx, my); g.pose().popPose(); }
            return;
        }
        if (tip != null) { g.pose().pushPose(); g.pose().translate(0, 0, 400); Art.tip(g, font, tip, false, mx, my); g.pose().popPose(); }
        else renderTooltip(g, mx, my);
    }

    /** a drekki model in a box, when nothing covers it (models draw above the GUI) */
    void model(GuiGraphics g, String key, CompoundTag look, int x, int y, int w, int h, float k) {
        if (look == null || look.isEmpty() || views.covers(leftPos, topPos, View.values().length, x, y, w, h) || naming != null || info != null) return;
        ModelView.drawLook(g, key, look, x, y, w, h, k);
    }

    // ---- the courier's details (DrekkiInfo.Host): "Delivered by" and the bar's portrait ----

    /** the read-only details of a courier as a letter keeps it */
    void details(UUID key, CompoundTag look) {
        if (look == null || look.isEmpty()) return;
        infoLook = look;
        info = new DrekkiInfo(this, DrekkiInfo.row(key, look));
        HatcheryScreen.click();
    }

    private CompoundTag infoLook;

    @Override public int infoLeft() { return leftPos; }
    @Override public int infoTop() { return topPos; }
    @Override public int infoWidth() { return MailMenu.W; }
    @Override public void infoTip(List<Component> t) { tip = t; }
    @Override public int[] infoRanks(HatcheryView.Row r) { return DrekkiInfo.ranks(infoLook); }
    @Override public boolean infoBlood(HatcheryView.Row r) { return DrekkiInfo.blood(infoLook); }
    @Override public void infoModel(GuiGraphics g, HatcheryView.Row r, int x, int y, int w, int h, float k) {
        ModelView.drawLook(g, r.id() + "/mailinfo", infoLook, x, y, w, h, k);  /* with its gear, as the letter keeps it */
    }

    // ---- input ----

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        if (naming != null) { naming.click(mx, my, button); return true; }
        if (info != null) { if (info.click(mx, my)) { info = null; HatcheryScreen.click(); } return true; }
        if (button == 0) {
            int v = views.click(mx, my, entries(), leftPos, topPos);
            if (v >= 0) { pick(View.values()[v]); HatcheryScreen.click(); return true; }
            if (v == -1) { HatcheryScreen.click(); return true; }
            if (sync != null) {
                if (composing ? compose.click(mx, my) : open != null ? list.letterClick(mx, my) : list.listClick(mx, my)) return true;
            }
        }
        return super.mouseClicked(mx, my, button);
    }

    @Override
    public boolean mouseDragged(double mx, double my, int button, double dx, double dy) {
        return button == 0 && grip.drag(my) || super.mouseDragged(mx, my, button, dx, dy);
    }

    @Override
    public boolean mouseReleased(double mx, double my, int button) {
        return button == 0 && grip.release() || super.mouseReleased(mx, my, button);
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double dx, double dy) {
        if (naming != null || info != null || views.open) return true;
        if (!composing && list.scroll(dy, mx, my)) return true;
        return super.mouseScrolled(mx, my, dx, dy);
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
            if (views.open) { views.open = false; return true; }
            if (info != null) { if (!info.closeList()) info = null; return true; }
            if (composing) { setComposing(false); return true; }
            if (open != null) { closeLetter(); return true; }
        }
        /* the letter's text takes every other key (E, the number keys) while it is being typed */
        if (composing && compose.typing()) return compose.key(key, scan, mods);
        return super.keyPressed(key, scan, mods);
    }

    // ---- for the self test ----

    /** the self test's mouse (screen coordinates), or null */
    public static int[] testMouse;
    /** the self test's Shift held (a click on a letter's cell takes all) */
    public static boolean testShift;

    public MailSync sync() { return sync; }
    /** the open letter's id, or null */
    public UUID openId() { return open; }
    public String viewName() { return composing ? "COMPOSE" : open != null ? "LETTER" : view.name(); }
    public boolean infoOpen() { return info != null; }
    /** the open details popup's view (DETAILS, TRAITS, STATS) */
    public void infoView(String v) { if (info != null) info.showView(v); }
    /** the self test: the pointer at the details' model (its center moved by dx, dy), so the model faces the viewer */
    public void pointAtInfoModel(int dx, int dy) { if (info != null) testMouse = new int[]{info.x + 6 + DrekkiInfo.MODEL / 2 + dx, info.y + 6 + (DrekkiInfo.MODEL + 14) / 2 + dy}; }
    public boolean naming() { return naming != null; }
    public List<Component> shownTip() { return tip; }

    /** presses or points at a named control (MailSpots) */
    public boolean press(String what) { int[] a = MailSpots.spot(this, what); return a != null && mouseClicked(a[0], a[1], 0); }
    public int[] spot(String what) { return MailSpots.spot(this, what); }
    public void showView(String v) { pick(View.valueOf(v)); }
    public void openFirst() { var s = shown(); if (!s.isEmpty()) openLetter(s.get(0)); }
    public void openLetter(UUID id) { var m = letter(id); if (m != null) openLetter(m); }
    public void type(String text) { if (naming != null) naming.set(text); else compose.setText(text); }
    public void enter() { if (naming != null) naming.keep(); }
    public void writeTo(String name, String text) { compose.setTo(name); compose.setText(text); }
    /** the compose view's To */
    public String composeTo() { return compose.to; }
    /** the shown scroll bar's knob (ScrollBar.Bar.probe: its middle, at, the last at, the travel), or null */
    public int[] knob() { var b = composing ? null : open != null ? list.letterKnob(letter(open)) : list.listKnob(); return b == null ? null : b.probe(); }
    /** the open letter's cells' scroll bar knob (as knob), or null */
    public int[] cellKnob() { var b = composing || open == null ? null : list.cells.knob(letter(open)); return b == null ? null : b.probe(); }
    /** the open letter's cells: shown rows, all rows, the cells' scroll */
    public int[] cells() { var m = open == null ? null : letter(open); return m == null ? null : new int[]{MailCells.shownRows(m), MailCells.rows(m), list.cells.scroll}; }
    /** the open letter's text: scroll, lines, lines shown, the widest line's right edge and the knob's left (window x), or null */
    public int[] letterText() {
        MailSync.Mail m = open == null ? null : letter(open);
        if (m == null) return null;
        var ls = list.lines(m);
        int w = 0;
        for (var l : ls) w = Math.max(w, font.width(l));
        return new int[]{list.textScroll, ls.size(), MailViews.textLines(m), MailViews.TEXT_X + (int) Math.ceil(w * MailViews.TEXT_K), MailViews.KNOB_X};
    }
}
