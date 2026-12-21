package dev.frosthaven.ranchercompanion.client.screen;

import dev.frosthaven.ranchercompanion.block.MailMenu;
import dev.frosthaven.ranchercompanion.mail.MailRules;
import dev.frosthaven.ranchercompanion.mail.MailSyncs;
import dev.frosthaven.ranchercompanion.net.MailAct;
import dev.frosthaven.ranchercompanion.net.MailSync;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.MultiLineEditBox;
import net.minecraft.network.chat.Component;

/**
 * The compose view (spec, Mail): To (a name box; a click opens the name popup Lend uses, with every player who joined
 * this world as suggestions (PlayerNames), the server answers whether that
 * player exists, has a mailbox, has room), the letter's text (up to 256 characters) and the compose slots (the menu's real
 * slots: six, three at a server before 0.13.1), the delivery time by the courier's Speed, and the bar's Back and Send (shut with its reason on hover).
 */
final class MailCompose {
    static final int TO_X = 30, TO_Y = 25, TO_W = 120, TEXT_X = 12, TEXT_Y = 40, TEXT_W = 208, TEXT_H = 52;

    private final MailScreen s;
    private Box box;
    String to = "";
    /** this window pressed Send and waits for the server's list with the new letter */
    boolean waiting;

    MailCompose(MailScreen s) { this.s = s; }

    /** the text field in the mod's sunk-field style (the name popup's), its own scroll bar kept */
    private static final class Box extends MultiLineEditBox {
        Box(Font f, int x, int y, int w, int h) { super(f, x, y, w, h, Component.translatable("screen.rancher_companion.mail.text_hint"), Component.empty()); }
        @Override protected void renderBorder(GuiGraphics g, int x, int y, int w, int h) {
            g.fill(x, y, x + w, y + h, Art.SUNK);
            g.renderOutline(x, y, w, h, isFocused() ? Art.GLOW : Art.EDGE);
        }
        /** no count under the box: the view shows its own beside To */
        @Override protected void renderDecorations(GuiGraphics g) {}
    }

    void init() {
        String keep = box == null ? "" : box.getValue();
        box = new Box(Minecraft.getInstance().font, s.getGuiLeft() + TEXT_X, s.getGuiTop() + TEXT_Y, TEXT_W, TEXT_H);
        box.setCharacterLimit(MailRules.TEXT_MAX);
        box.setValue(keep);
        box.visible = s.composing;
        s.widget(box);
    }

    void shown(boolean on) {
        if (box == null) return;
        box.visible = on;
        box.setFocused(on);
        if (on) s.setFocused(box);
    }

    boolean typing() { return box != null && box.visible && box.isFocused(); }

    boolean key(int key, int scan, int mods) { box.keyPressed(key, scan, mods); return true; }

    void setText(String t) { if (box != null) box.setValue(t); }

    void setTo(String name) {
        to = name == null ? "" : name.trim();
        if (!to.isEmpty()) s.act(new MailAct(s.getMenu().pos, MailAct.LOOKUP, null, 0, to, ""));
    }

    /** the server took the letter: a fresh page, and the Sent view shows it */
    void sent() { waiting = false; to = ""; setText(""); s.setComposing(false); s.pick(MailScreen.View.SENT); }

    private int lookState() { MailSync v = s.sync; return v != null && v.lookName().equalsIgnoreCase(to) ? v.lookState() : MailSyncs.LOOK_NONE; }

    /** why Send is shut now, or null */
    private Component whySend() {
        MailSync v = s.sync;
        Component w = MailViews.why(v.sendWhy());
        if (w != null) return w;
        if (to.isEmpty()) return Component.translatable("screen.rancher_companion.mail.send_no_name");
        int st = lookState();
        if (st == MailSyncs.LOOK_UNKNOWN || st == MailSyncs.LOOK_FULL || st == MailSyncs.LOOK_SELF) return lookTip(st);
        if (box.getValue().isBlank() && s.getMenu().composeEmpty()) return Component.translatable("screen.rancher_companion.mail.send_empty");
        int waitingThere = 0, sent = 0, freeable = 0;
        for (MailSync.Mail m : v.letters()) {
            if (!m.in(MailSync.Mail.SENT)) continue;
            sent++;
            if (m.to().equalsIgnoreCase(to) && !m.has(MailSync.Mail.OPENED)) waitingThere++;
            if (!m.hasItems() && m.has(MailSync.Mail.OPENED)) freeable++;
        }
        if (waitingThere >= MailRules.UNOPENED_PER_SENDER) return Component.translatable("screen.rancher_companion.mail.send_too_many", MailRules.UNOPENED_PER_SENDER);
        if (sent >= MailRules.SENT_CAP && freeable == 0) return Component.translatable("screen.rancher_companion.mail.send_sent_full");
        return null;
    }

    private static Component lookTip(int st) {
        return Component.translatable("screen.rancher_companion.mail.look." + switch (st) {
            case MailSyncs.LOOK_UNKNOWN -> "unknown"; case MailSyncs.LOOK_NO_MAILBOX -> "no_mailbox"; case MailSyncs.LOOK_FULL -> "full";
            case MailSyncs.LOOK_SELF -> "self"; default -> "ok";
        });
    }

    void render(GuiGraphics g, int mx, int my) {
        Font font = Minecraft.getInstance().font;
        int l = s.getGuiLeft(), t = s.getGuiTop();
        g.drawString(font, Component.translatable("screen.rancher_companion.mail.to"), l + 14, t + TO_Y + 2, Art.DIM, false);
        int bx = l + TO_X, by = t + TO_Y;
        boolean hover = Art.in(mx, my, bx, by, TO_W, 12);
        g.fill(bx, by, bx + TO_W, by + 12, Art.SUNK);
        g.renderOutline(bx, by, TO_W, 12, hover ? Art.THREAD : Art.EDGE);
        int st = lookState();
        int color = st == MailSyncs.LOOK_UNKNOWN || st == MailSyncs.LOOK_FULL || st == MailSyncs.LOOK_SELF ? Art.WARN : st == MailSyncs.LOOK_NO_MAILBOX ? Art.DIM : Art.THREAD;
        if (to.isEmpty()) g.drawString(font, Component.translatable("screen.rancher_companion.mail.to_pick"), bx + 3, by + 2, Art.DIM, false);
        else g.drawString(font, to, bx + 3, by + 2, color, false);
        if (hover) s.tip = st == MailSyncs.LOOK_NONE ? List.of(Component.translatable("screen.rancher_companion.mail.to.tip").withStyle(ChatFormatting.GRAY))
            : List.of(Component.literal(to), lookTip(st).copy().withStyle(ChatFormatting.GRAY));
        String count = box.getValue().length() + "/" + MailRules.TEXT_MAX;
        g.drawString(font, count, l + 218 - font.width(count), t + TO_Y + 2, Art.DIM, false);
        int slots = s.getMenu().composeSlots();
        for (int i = 0; i < slots; i++)  /* the compose slots' frames: a copy of an inventory slot */
            g.blit(MailScreen.TEX, l + MailMenu.SLOT_X - 1 + i * 20, t + MailMenu.SLOT_Y - 1, MailMenu.INV_X - 1, MailMenu.INV_Y - 1, 18, 18);
        MailSync v = s.sync;
        int hx = l + MailMenu.SLOT_X + slots * 20 + 6, hy = t + MailMenu.SLOT_Y + 4;
        if (v.courierState() != MailSync.NONE) {  /* the delivery time, by the courier's Speed */
            Art.hourglass(g, hx, hy);
            double pace = dev.frosthaven.ranchercompanion.trait.OpenRoad.paceOfLook(v.courierLook());
            Component mins = Component.translatable("screen.rancher_companion.mail.minutes", MailRules.minutesText(v.courierSpeed(), pace));
            g.drawString(font, mins, hx + 8, hy, Art.THREAD, false);
            if (Art.in(mx, my, hx, hy - 2, font.width(mins) + 8, 12)) {
                s.tip = MailViews.delivery(v.courierSpeed(), pace);  /* the courier panel's two lines */
            }
        }
        s.bar(g, mx, my, 10, 50, Component.translatable("screen.rancher_companion.mail.back"), null, false);
        s.bar(g, mx, my, 162, 60, Component.translatable("screen.rancher_companion.mail.send"), whySend(), false);
    }

    boolean click(double mx, double my) {
        int l = s.getGuiLeft(), t = s.getGuiTop();
        if (Art.in(mx, my, l + TO_X, t + TO_Y, TO_W, 12)) {
            s.naming = NameDialog.plain(l + (MailMenu.W - NameDialog.W) / 2, t + 28, Component.translatable("screen.rancher_companion.mail.to_title"), () -> NameDialog.mailNames,
                name -> { s.naming = null; if (name != null) setTo(name); });
            HatcheryScreen.click();
            return true;
        }
        if (s.inBar(mx, my, 10, 50)) { s.setComposing(false); HatcheryScreen.click(); return true; }
        if (s.inBar(mx, my, 162, 60)) {
            if (whySend() == null) { waiting = true; s.act(new MailAct(s.getMenu().pos, MailAct.SEND, null, 0, to, box.getValue())); }
            return true;
        }
        return false;
    }
}
