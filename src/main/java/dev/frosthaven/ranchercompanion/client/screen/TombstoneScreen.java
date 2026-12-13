package dev.frosthaven.ranchercompanion.client.screen;

import dev.frosthaven.ranchercompanion.RancherCompanion;
import dev.frosthaven.ranchercompanion.block.TombstoneBlockEntity;
import dev.frosthaven.ranchercompanion.block.TombstoneMenu;
import dev.frosthaven.ranchercompanion.ranch.Rebirth;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Inventory;

/**
 * A tombstone's screen (spec, Tombstone; the way back): the gear in its well and the date under it. With a Drekki Lotus
 * Blossom in a slot, a cyan meter fills over one Minecraft day (a few pixels from the start); once it is full, "Reclaim
 * fallen drekki" takes its place. Only the drekki's owner can reclaim it (others see why on hover); anyone may take the gear.
 */
public final class TombstoneScreen extends AbstractContainerScreen<TombstoneMenu> implements DrekkiInfo.Host {
    private static final ResourceLocation TEX = ResourceLocation.fromNamespaceAndPath(RancherCompanion.ID, "textures/gui/tombstone.png"),
        SPR = ResourceLocation.fromNamespaceAndPath(RancherCompanion.ID, "textures/gui/hatchery_sprites.png");
    /** the free wood under the slots runs from about 52 to 104 (Shane, 2026-11-26): the message field is centered there, and
     *  "Died ..." sits on its line when there is no field; one status row under it holds the meter, its lines and Reclaim */
    static final int FIELD_Y = 71, FIELD_H = 14, DATE_Y = FIELD_Y + 4, STATUS_Y = 87;
    static final int CYAN = 0xFF40E0E8, BAR_X = 28, BAR_Y = STATUS_Y + 2, BAR_W = 120, BTN_X = 28, BTN_Y = STATUS_Y - 1, BTN_W = 120;
    /** the self test's mouse (a cursor moved by the program does not reach a headless window): screen coordinates, or null */
    public static int[] testMouse;
    private List<Component> tip;
    /** its drekki's info popup, or null: its dates are the button (Shane, 2026-11-28: click them, a hint on hover) */
    private DrekkiInfo info;

    public TombstoneScreen(TombstoneMenu menu, Inventory inv, Component title) {
        super(menu, inv, title);
        imageWidth = 176;
        imageHeight = TombstoneMenu.H;
        inventoryLabelY = 10000;  /* the steel panel needs no label */
    }

    /** a decorative tombstone's message field, under the slots (Shane, 2026-11-26); null on one with a record */
    private net.minecraft.client.gui.components.EditBox message;
    /** Unlocked Typing's "§" and "?" buttons beside the field, when that mod is installed (compat/unlockedtyping) */
    private List<net.minecraft.client.gui.components.AbstractWidget> formatButtons = List.of();
    public boolean formatButtonsShown() { return !formatButtons.isEmpty(); }

    /** it offers the message field (the self test): a stone with no drekki and no dates */
    public boolean takesMessage() { return message != null; }
    private String sent;
    /** the field shows (codes and all) only while the message is being edited; otherwise the message shows styled, as its
     *  hover shows it, with a pencil to edit it (Shane, 2026-12-12: a viewer saw the codes) */
    private boolean editing;
    public boolean editing() { return editing; }

    @Override
    protected void init() {
        super.init();
        TombstoneBlockEntity b = be();
        if (b == null || b.showsRecord() || !b.date().isEmpty()) return;  /* an inscribed one (a found grave too) takes no message */
        /* the names' field: formatting codes typed or pasted, shown dimmed with the text after them in their style; with
           Unlocked Typing its "§" and "?" buttons sit to its right, as on the name popups (Shane, 2026-11-28) */
        message = new CodeBox(font, leftPos + 24, topPos + FIELD_Y, 112, FIELD_H);
        message.setMaxLength(TombstoneBlockEntity.MESSAGE_RAW);
        message.setValue(b.message());
        message.setHint(Component.translatable("screen.rancher_companion.tombstone.message").withStyle(net.minecraft.ChatFormatting.DARK_GRAY));
        sent = b.message();
        addRenderableWidget(message);
        formatButtons = dev.frosthaven.ranchercompanion.compat.unlockedtyping.FormatButtons.add(this, leftPos + 138, leftPos + 154, topPos + FIELD_Y, 14);
        setEditing(editing);  /* a resize keeps the state */
    }

    /** shows or hides the field and its code buttons; editing focuses the field with the cursor at the end */
    private void setEditing(boolean on) {
        editing = on;
        message.visible = on;
        formatButtons.forEach(w -> w.visible = on);
        if (on) { setFocused(message); message.setFocused(true); message.moveCursorToEnd(false); }
        else { message.setFocused(false); if (getFocused() == message) setFocused(null); }
    }

    /** the message as it shows (codes as style; ranch/Names, as the hover and the item show it), or null with none */
    private Component shown() { return dev.frosthaven.ranchercompanion.ranch.Names.parse(message.getValue()); }

    /** the styled message's box and the pencil after it, centered on the field's row (screen-relative) */
    private static final int VIEW_W = 128, PEN = 8;
    private int viewTextW() {
        Component c = shown();
        return Math.min(VIEW_W - PEN - 3, font.width(c != null ? c : Component.translatable("screen.rancher_companion.tombstone.message")));
    }
    private int viewX() { return (imageWidth - (viewTextW() + 3 + PEN)) / 2; }
    private int viewW() { return viewTextW() + 3 + PEN; }
    private boolean overView(double mx, double my) { return Art.in(mx, my, leftPos + viewX() - 2, topPos + FIELD_Y, viewW() + 4, FIELD_H); }

    /** not editing: the message as the tombstone has it now (another player's edit, or ours as the server kept it) */
    @Override
    protected void containerTick() {
        super.containerTick();
        TombstoneBlockEntity b = message == null || editing ? null : be();
        if (b != null && !b.message().equals(sent)) { sent = b.message(); message.setValue(sent); }
    }

    /** sends the message when it changed (Enter, or the screen closing) */
    public void sendMessage() {
        if (message == null || message.getValue().equals(sent)) return;
        sent = message.getValue();
        net.neoforged.neoforge.network.PacketDistributor.sendToServer(new dev.frosthaven.ranchercompanion.net.TombMessage(menu.pos, sent));
    }

    @Override
    public boolean keyPressed(int key, int scan, int mods) {
        if (info != null && key == org.lwjgl.glfw.GLFW.GLFW_KEY_ESCAPE) { if (!info.closeList()) info = null; return true; }
        if (message != null && message.isFocused()) {
            if (key == org.lwjgl.glfw.GLFW.GLFW_KEY_ENTER || key == org.lwjgl.glfw.GLFW.GLFW_KEY_KP_ENTER) { sendMessage(); setEditing(false); return true; }
            if (key != org.lwjgl.glfw.GLFW.GLFW_KEY_ESCAPE) return message.keyPressed(key, scan, mods) || true;  /* typing: no inventory key */
        }
        return super.keyPressed(key, scan, mods);
    }

    @Override
    public void removed() {
        sendMessage();
        super.removed();
    }

    /** for the self test: types into the field */
    public void typeMessage(String text) { if (message != null) message.setValue(text); }
    /** for the self test: the middle of the styled message and its pencil (a click there starts editing), or null */
    public int[] messageSpot() { return message == null || editing ? null : new int[]{leftPos + viewX() + viewW() - PEN / 2, topPos + FIELD_Y + FIELD_H / 2}; }

    private TombstoneBlockEntity be() { return menu.level.getBlockEntity(menu.pos) instanceof TombstoneBlockEntity b ? b : null; }

    /** the meter, 0 to 1, on the client's day time from the start the tombstone sent */
    public float progress() {
        TombstoneBlockEntity b = be();
        var level = Minecraft.getInstance().level;
        return b == null || level == null ? 0 : Rebirth.progress(b, level.getDayTime());
    }

    /** the blossom's day is done: Reclaim shows */
    public boolean ready() { TombstoneBlockEntity b = be(); return b != null && b.showsRecord() && b.reviveStart() != 0 && progress() >= 1; }

    /** a blossom in, its candle not lit yet: "The candle is ready to be lit." */
    public boolean unlit() {
        TombstoneBlockEntity b = be();
        if (b == null || !b.showsRecord() || b.reviveStart() != 0) return false;
        for (int i = 0; i < TombstoneBlockEntity.SLOTS; i++) if (menu.getSlot(i).getItem().is(dev.frosthaven.ranchercompanion.item.DrekkiItems.LOTUS_BLOSSOM.get())) return true;
        return false;
    }

    /** the meter shows: a blossom's day running */
    public boolean running() { TombstoneBlockEntity b = be(); return b != null && b.showsRecord() && b.reviveStart() != 0 && progress() < 1; }

    /** why Reclaim does nothing (client side: what it knows; the server checks again), or null */
    public Component buttonWhy() { return menu.owner ? null : Component.translatable("message.rancher_companion.tomb.not_owner"); }

    @Override
    protected void renderBg(GuiGraphics g, float pt, int mx, int my) {
        g.blit(TEX, leftPos, topPos, 0, 0, imageWidth, imageHeight);
        if (running()) {  /* the blossom's day: a cyan meter on the wood, a few pixels from the start so it reads as a meter */
            int x = leftPos + BAR_X, y = topPos + BAR_Y;
            g.fill(x, y, x + BAR_W, y + 6, 0xFF170E1B);
            g.renderOutline(x - 1, y - 1, BAR_W + 2, 8, 0xFF5D636E);
            g.fill(x + 1, y + 1, x + 1 + Math.max(3, Math.round((BAR_W - 2) * progress())), y + 5, CYAN);
        }
    }

    @Override
    protected void renderLabels(GuiGraphics g, int mx, int my) {
        g.drawString(font, title, 8, 6, Art.THREAD, false);
        TombstoneBlockEntity b = be();
        if (b != null && !b.date().isEmpty()) {
            boolean two = !b.born().isEmpty();  /* a wild drekki's: born and died, one under the other */
            int color = hasInfo(b) && Art.in(mx, my, leftPos + datesX(b), topPos + datesY(b), datesW(b), datesH(b)) ? Art.GLOW : Art.DIM;  /* a button: lit on hover */
            Component d = Component.translatable("screen.rancher_companion.tombstone.date", b.date());
            if (two) {
                Component bo = Component.translatable("screen.rancher_companion.tombstone.born", b.born());
                g.drawString(font, bo, (imageWidth - font.width(bo)) / 2, DATE_Y - 5, color, false);
            }
            g.drawString(font, d, (imageWidth - font.width(d)) / 2, two ? DATE_Y + 4 : DATE_Y, color, false);
        }
        if (unlit()) {  /* a blossom in, the candle not lit yet (Shane, 2026-11-26); off soul soil, it says so instead */
            Component c = Component.translatable(b.onSoulSoil() ? "screen.rancher_companion.tombstone.unlit" : "screen.rancher_companion.tombstone.soul_soil");
            g.drawString(font, c, (imageWidth - font.width(c)) / 2, STATUS_Y + 2, Art.THREAD, false);
        }
        if (message != null && !editing) {  /* the message as it shows, no codes; the pencil lights on hover */
            Component c = shown();
            int x = viewX(), y = FIELD_Y + 3;
            boolean hover = overView(mx, my);
            if (c == null) Art.name(g, font, Component.translatable("screen.rancher_companion.tombstone.message"), x, y, viewTextW(), Art.DIM);
            else Art.nameFit(g, font, c, x, y, viewTextW(), Art.THREAD);
            Art.pencil(g, x + viewTextW() + 3, y, hover ? Art.GLOW : Art.DIM);
        }
    }

    @Override
    public void render(GuiGraphics g, int mx, int my, float pt) {
        if (testMouse != null) { mx = testMouse[0]; my = testMouse[1]; }
        ModelView.pointer(mx, my);
        tip = null;
        super.render(g, mx, my, pt);
        if (ready()) {
            Component why = buttonWhy();
            int x = leftPos + BTN_X, y = topPos + BTN_Y;
            boolean hover = Art.in(mx, my, x, y, BTN_W, Art.BTN_H);
            Art.button(g, SPR, font, x, y, BTN_W, why != null ? Art.Btn.DISABLED : hover ? Art.Btn.HOVER : Art.Btn.NORMAL,
                Component.translatable("screen.rancher_companion.tombstone.reclaim"));
            if (hover && why != null) tip = List.of(why);
        }
        if (message != null && !editing && info == null && overView(mx, my)) {  /* the pencil's tip; a cut message in full above it */
            Component c = shown();
            tip = c != null && font.width(c) > viewTextW()
                ? List.of(c, Component.translatable("screen.rancher_companion.tombstone.edit"))
                : List.of(Component.translatable("screen.rancher_companion.tombstone.edit"));
        }
        TombstoneBlockEntity b = be();
        if (info == null && b != null && hasInfo(b) && Art.in(mx, my, leftPos + datesX(b), topPos + datesY(b), datesW(b), datesH(b)))
            tip = List.of(Component.translatable("screen.rancher_companion.tombstone.info"));
        if (info != null) { tip = null; info.render(g, mx, my); }
        if (tip != null) { g.pose().pushPose(); g.pose().translate(0, 0, 700); Art.tip(g, font, tip, false, mx, my); g.pose().popPose(); }  /* over the info popup (z 500 to 600) */
        else if (info == null) renderTooltip(g, mx, my);
    }

    /** the popup: the drekki as it was in life (never its ghost's look), its trait count but not the traits, and a coat the
     *  viewer never had as "?" (Shane, 2026-11-28) */
    private DrekkiInfo openInfo(TombstoneBlockEntity b) {
        var i = b.clientInfo();
        var row = new dev.frosthaven.ranchercompanion.net.HatcheryView.Row(i.getUUID("Id"), dev.frosthaven.ranchercompanion.ranch.Names.parse(b.name()),
            menu.line, i.getInt("Horn"), i.getInt("Hat"), Math.max(1, i.getInt("Stage")), 0, Component.empty(), 0, false, false, List.of(),
            i.getInt("Astral"), i.getInt("Astral2"), 0, false, i.getBoolean("Horizons"), i.getInt("Diet"), false, Component.empty(), true);
        boolean known = menu.line >= 0;  /* the server sends its line only to a viewer who had that coat (Breeding.known) */
        return new DrekkiInfo(this, row, i.getInt("Traits"), known);
    }

    // ---- DrekkiInfo.Host ----
    @Override public int infoLeft() { return leftPos; }
    @Override public int infoTop() { return topPos; }
    @Override public int infoWidth() { return imageWidth; }
    @Override public void infoTip(List<Component> t) { tip = t; }
    /* its ranks and rare blood as the menu brought them (the record's, or the one-time roll a revive would give); a coat
       the viewer never had: none sent, dashes and no star */
    @Override public int[] infoRanks(dev.frosthaven.ranchercompanion.net.HatcheryView.Row r) { return menu.ranks < 0 ? null : dev.frosthaven.ranchercompanion.life.Ranks.unpack(menu.ranks); }
    @Override public boolean infoBlood(dev.frosthaven.ranchercompanion.net.HatcheryView.Row r) { return menu.blood; }
    @Override public void infoModel(GuiGraphics g, dev.frosthaven.ranchercompanion.net.HatcheryView.Row r, int x, int y, int w, int h, float k) {
        ModelView.draw(g, "tomb/" + r.id(), r.stage(), r.line(), r.diet(), r.horn(), r.hat(), false, r.astral(), r.astral2(), x, y, w, h, k);
    }

    /** the self test: the info popup's view, its drop-down's button, and the middle of a part it drew ("coat", "blood", "stat_power") */
    public void infoView(String v) { if (info != null) info.showView(v); }
    public int[] infoViewButton() { return info == null ? null : info.viewButton(); }
    public int[] infoPart(String k) { int[] b = info == null ? null : info.spots.get(k); return b == null ? null : new int[]{b[0] + b[2] / 2, b[1] + b[3] / 2}; }

    /** the info popup is open (the self test) */
    public boolean infoOpen() { return info != null; }
    public int[] infoSpot() { TombstoneBlockEntity b = be(); return b == null ? new int[]{0, 0} : new int[]{leftPos + datesX(b) + datesW(b) / 2, topPos + datesY(b) + datesH(b) / 2}; }

    /** a stone that holds a drekki: its dates open the info popup */
    private static boolean hasInfo(TombstoneBlockEntity b) { return b.showsRecord() && !b.clientInfo().isEmpty() && !b.date().isEmpty(); }

    /** the dates' box in the screen (one line, or born over died), as renderLabels draws them */
    private int datesW(TombstoneBlockEntity b) {
        int w = font.width(Component.translatable("screen.rancher_companion.tombstone.date", b.date()));
        if (!b.born().isEmpty()) w = Math.max(w, font.width(Component.translatable("screen.rancher_companion.tombstone.born", b.born())));
        return w + 4;
    }
    private int datesX(TombstoneBlockEntity b) { return (imageWidth - datesW(b)) / 2; }
    private int datesY(TombstoneBlockEntity b) { return (b.born().isEmpty() ? DATE_Y : DATE_Y - 5) - 2; }
    private int datesH(TombstoneBlockEntity b) { return b.born().isEmpty() ? 12 : 21; }

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        TombstoneBlockEntity b = be();
        if (info != null) { if (info.click(mx, my)) { info = null; HatcheryScreen.click(); } return true; }
        if (button == 0 && b != null && hasInfo(b) && Art.in(mx, my, leftPos + datesX(b), topPos + datesY(b), datesW(b), datesH(b))) {
            info = openInfo(b);
            HatcheryScreen.click();
            return true;
        }
        if (message != null && !editing && button == 0 && overView(mx, my)) {
            setEditing(true);
            HatcheryScreen.click();
            return true;
        }
        if (message != null && editing && !message.isMouseOver(mx, my) && formatButtons.stream().noneMatch(w -> w.isMouseOver(mx, my))) {
            sendMessage();  /* a click elsewhere ends editing, as Enter does */
            setEditing(false);
        }
        if (button == 0 && ready() && Art.in(mx, my, leftPos + BTN_X, topPos + BTN_Y, BTN_W, Art.BTN_H)) {
            if (buttonWhy() == null && minecraft != null && minecraft.gameMode != null) {
                minecraft.gameMode.handleInventoryButtonClick(menu.containerId, 1);
                HatcheryScreen.click();
            }
            return true;
        }
        return super.mouseClicked(mx, my, button);
    }

    // ---- for the self test ----

    public int[] buttonSpot() { return new int[]{leftPos + BTN_X + 10, topPos + BTN_Y + 5}; }

    public List<Component> shownTip() { return tip; }
}
