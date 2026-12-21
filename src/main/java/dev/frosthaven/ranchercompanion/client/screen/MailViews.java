package dev.frosthaven.ranchercompanion.client.screen;

import dev.frosthaven.ranchercompanion.block.MailMenu;
import dev.frosthaven.ranchercompanion.mail.MailLook;
import dev.frosthaven.ranchercompanion.mail.MailRules;
import dev.frosthaven.ranchercompanion.net.MailAct;
import dev.frosthaven.ranchercompanion.net.MailSync;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.item.ItemStack;

/**
 * The mail window's list and open letter (spec, Mail). A list row: its state glyph (new, opened, returned, in flight, lore),
 * who it is from (or to, in Sent), its attachments small, and its state word at the right; in Sent an unopened letter's
 * row has a Recall word (as the permissions grid's All and None). An open letter: who, its text, its three attachment
 * cells (a click takes one, in the Inbox), "Delivered by" and its courier's mini model (its name and "Click to view"
 * on hover; a click opens the courier's details); the bar has Back, then its action and Reply at the right.
 */
final class MailViews {
    static final int ROW = 13, ROWS = 7, LIST_Y = 25, ROW_X = 11, ROW_W = 200, TEXT_Y = 38, TEXT_LINES = 7, CELL_X = MailMenu.SLOT_X, CELL_Y = MailMenu.SLOT_Y;

    private final MailScreen s;
    int scroll, textScroll;

    MailViews(MailScreen s) { this.s = s; }

    private Font font() { return Minecraft.getInstance().font; }

    void clampScroll() { scroll = Math.max(0, Math.min(scroll, Math.max(0, s.shown().size() - ROWS))); }

    // ---- glyphs, 9 x 7 ----
    private static final String[] CLOSED = {"XXXXXXXXX", "XX.....XX", "X.X...X.X", "X..X.X..X", "X...X...X", "X.......X", "XXXXXXXXX"};
    private static final String[] OPENED = {"....X....", "..XX.XX..", "XX.....XX", "XXX...XXX", "X..X.X..X", "X...X...X", "XXXXXXXXX"};
    private static final String[] RETURNED = {"...X.....", "..XX.....", ".XXXXXXX.", "..XX....X", "...X....X", "........X", "...XXXXX."};
    private static final String[] SEAL = {"....X....", "...XXX...", "XXXXXXXXX", ".XXXXXXX.", "..XXXXX..", ".XX...XX.", "X.......X"};

    static void glyph(GuiGraphics g, String[] rows, int x, int y, int color) {
        for (int r = 0; r < rows.length; r++) for (int c = 0; c < rows[r].length(); c++) if (rows[r].charAt(c) == 'X') g.fill(x + c, y + r, x + c + 1, y + r + 1, color);
    }

    static String time(int seconds) { return seconds / 60 + ":" + String.format("%02d", seconds % 60); }

    /** who a letter is from as a row and the letter say it: a lore sender's name (gold), a returned one "Returned", else the name */
    private Component who(MailSync.Mail m, boolean sentView) {
        if (dev.frosthaven.ranchercompanion.mail.Mail.PARTY.equals(m.lore())) return Component.literal(m.from()).withColor(MailScreen.GOLD);  /* a party's report: the drekki that carried it */
        if (!m.lore().isEmpty()) return Component.translatable("mail.rancher_companion.lore." + m.lore()).withColor(MailScreen.GOLD);  /* a quest letter or a lore sender's ordinary one */
        if (sentView) return Component.literal(m.to());
        if (m.has(MailSync.Mail.RETURNED)) return Component.literal(m.to());
        return Component.literal(m.from());
    }

    /** the state glyph and its color */
    private void stateGlyph(GuiGraphics g, MailSync.Mail m, int x, int y) {
        if (m.has(MailSync.Mail.LORE)) glyph(g, SEAL, x, y, m.has(MailSync.Mail.OPENED) ? Art.DIM : MailScreen.GOLD);
        else if (m.has(MailSync.Mail.IN_FLIGHT)) Art.hourglass(g, x + 2, y - 1);
        else if (m.has(MailSync.Mail.RETURNED)) glyph(g, RETURNED, x, y, m.has(MailSync.Mail.OPENED) ? Art.DIM : Art.WARN);
        else glyph(g, m.has(MailSync.Mail.OPENED) ? OPENED : CLOSED, x, y, m.has(MailSync.Mail.OPENED) ? Art.DIM : Art.GLOW);
    }

    /** the state word at a row's right, its color, and its hover */
    private Component status(MailSync.Mail m, boolean sentView) {
        if (m.has(MailSync.Mail.IN_FLIGHT)) return Component.literal(time(m.secondsLeft())).withColor(Art.THREAD);
        if (m.has(MailSync.Mail.RETURNED)) return Component.translatable("screen.rancher_companion.mail.returned").withColor(Art.WARN);
        if (m.has(MailSync.Mail.ARCHIVED)) return Component.translatable("screen.rancher_companion.mail.archived").withColor(Art.DIM);
        if (sentView) return Component.translatable(m.has(MailSync.Mail.OPENED) ? "screen.rancher_companion.mail.opened" : "screen.rancher_companion.mail.delivered").withColor(Art.DIM);
        return m.has(MailSync.Mail.OPENED) ? Component.empty() : Component.translatable("screen.rancher_companion.mail.unread").withColor(Art.GLOW);
    }

    private List<Component> statusTip(MailSync.Mail m, boolean sentView) {
        String k = m.has(MailSync.Mail.IN_FLIGHT) ? "in_flight" : m.has(MailSync.Mail.RETURNED) ? "returned" : m.has(MailSync.Mail.ARCHIVED) ? "archived"
            : sentView ? (m.has(MailSync.Mail.OPENED) ? "opened" : "delivered") : m.has(MailSync.Mail.OPENED) ? null : "unread";
        return k == null ? null : List.of(Component.translatable("screen.rancher_companion.mail." + k + ".tip").withStyle(ChatFormatting.GRAY));
    }

    static int itemCount(MailSync.Mail m) { int n = 0; for (ItemStack it : m.items()) if (!it.isEmpty()) n++; return n; }

    /** a letter's attachments drawn small (8 px each, 9 apart) from x, at y */
    private void smallItems(GuiGraphics g, MailSync.Mail m, int x, int y) {
        int i = 0;
        for (ItemStack it : m.items()) {
            if (it.isEmpty()) continue;
            g.pose().pushPose();
            g.pose().translate(x + i * 9, y, 0);
            g.pose().scale(0.5f, 0.5f, 1);
            g.renderItem(it, 0, 0);
            g.pose().popPose();
            i++;
        }
    }

    // ---- the list ----

    int rowY(int i) { return s.getGuiTop() + LIST_Y + i * ROW; }
    int recallX() { return s.getGuiLeft() + ROW_X + ROW_W - 2 - Art.smallWidth(font(), Component.translatable("screen.rancher_companion.mail.recall")); }

    void list(GuiGraphics g, int mx, int my) {
        Font font = font();
        List<MailSync.Mail> rows = s.shown();
        boolean sentView = s.view == MailScreen.View.SENT;
        int x0 = s.getGuiLeft() + ROW_X;
        if (rows.isEmpty()) {
            Component none = Component.translatable("screen.rancher_companion.mail.empty");
            g.drawString(font, none, s.getGuiLeft() + MailScreen.WELL_X + (MailScreen.WELL_W - font.width(none)) / 2, s.getGuiTop() + MailScreen.WELL_Y + 44, Art.DIM, false);
        }
        for (int i = 0; i < ROWS && i + scroll < rows.size(); i++) {
            MailSync.Mail m = rows.get(i + scroll);
            int y = rowY(i);
            boolean hover = Art.in(mx, my, x0, y, ROW_W, ROW);
            if (hover) g.fill(x0, y, x0 + ROW_W, y + ROW, Art.HOVER);
            stateGlyph(g, m, x0 + 3, y + 3);
            boolean recall = sentView && !m.has(MailSync.Mail.OPENED);
            Component st = status(m, sentView);
            int right = recall ? recallX() - 4 : x0 + ROW_W - 2;
            /* right to left, so nothing overlaps (Shane, 2026-12-11: the item icons ran under "Delivered" beside Recall):
               the state word, then the items ending 4 px before it, then the name cut to the room left of them */
            int items = itemCount(m), itemsX = right - font.width(st) - 4 - items * 9;
            smallItems(g, m, itemsX, y + 2);
            Art.nameCut(g, font, who(m, sentView), x0 + 16, y + 3, Math.min(100, itemsX - 4 - (x0 + 16)), Art.THREAD);
            g.drawString(font, st, right - font.width(st), y + 3, -1, false);
            if (Art.in(mx, my, right - font.width(st), y, font.width(st), ROW)) { var t = statusTip(m, sentView); if (t != null) s.tip = t; }
            if (recall) {
                Component r = Component.translatable("screen.rancher_companion.mail.recall");
                boolean hr = Art.in(mx, my, recallX() - 1, y + 1, Art.smallWidth(font, r) + 2, ROW - 2);
                Art.small(g, font, r, recallX(), y + 4, 40, hr ? Art.GLOW : Art.DIM);
                if (hr) s.tip = List.of(Component.translatable("screen.rancher_companion.mail.recall.tip").withStyle(ChatFormatting.GRAY));
            }
        }
        Art.scrollKnob(g, listKnob());  /* on the well's right */
        listBar(g, mx, my);
    }

    /** the list's bar: Write, then the courier (its portrait, name and state) and Hire or Dismiss */
    private void listBar(GuiGraphics g, int mx, int my) {
        Font font = font();
        MailSync v = s.sync;
        s.bar(g, mx, my, 10, 50, Component.translatable("screen.rancher_companion.mail.write"), writeWhy(), false);
        int px = s.getGuiLeft() + COURIER_X, py = s.getGuiTop() + MailScreen.BAR_Y;
        if (v.courierState() == MailSync.NONE) {
            g.drawString(font, Component.translatable("screen.rancher_companion.mail.no_courier_label"), px, py + 4, Art.DIM, false);
            if (Art.in(mx, my, px, py, 90, 16)) s.tip = List.of(Component.translatable("screen.rancher_companion.mail.no_courier.tip").withStyle(ChatFormatting.GRAY));
            s.bar(g, mx, my, 162, 60, Component.translatable("screen.rancher_companion.mail.hire"), why(v.hireWhy()), false);
            return;
        }
        boolean over = Art.in(mx, my, px, py, COURIER_W, 16), inspect = inspectable(v);
        courierBox(g, "mail/courier", v.courierLook(), px, py, over && inspect);
        Art.nameCut(g, font, v.courierName(), px + 20, py, 72, over && inspect ? Art.GLOW : Art.THREAD);
        boolean away = v.courierState() == MailSync.AWAY;
        Art.small(g, font, Component.translatable(away ? "screen.rancher_companion.mail.away" : "screen.rancher_companion.mail.here"), px + 20, py + 10, 72, away ? Art.DIM : Art.ON);
        if (over) {
            List<Component> tp = new java.util.ArrayList<>(); tp.add(v.courierName()); tp.addAll(delivery(v.courierSpeed(), dev.frosthaven.ranchercompanion.trait.OpenRoad.paceOfLook(v.courierLook())));
            if (inspect) tp.add(clickToView());
            s.tip = tp;
        }
        s.bar(g, mx, my, 162, 60, Component.translatable("screen.rancher_companion.mail.dismiss"), why(v.dismissWhy()), true);
    }

    /** a courier's mini model: a sunk 16 px box, its model following the pointer (ModelView, its line's effect too), the
     *  outline lit while the pointer is on it and a click opens its details. The bar's courier and a letter's "Delivered by" */
    void courierBox(GuiGraphics g, String key, net.minecraft.nbt.CompoundTag look, int x, int y, boolean lit) {
        g.fill(x, y, x + 16, y + 16, Art.SUNK);
        g.renderOutline(x, y, 16, 16, lit ? Art.GLOW : Art.EDGE);
        s.model(g, key, look, x, y, 16, 16, look.getInt("Stage") == 1 ? 14 : look.getInt("Stage") == 2 ? 10 : 7);
    }

    /** the hint under a clickable courier's name */
    static Component clickToView() { return Component.translatable("screen.rancher_companion.mail.click_to_view").withStyle(ChatFormatting.GRAY); }

    /** the bar's courier (portrait, name, state word): one click target, as wide as the hover */
    static final int COURIER_X = 66, COURIER_W = 92;

    /** the viewer may open the mailbox courier's details: the server sent its whole look (MailSyncs.INSPECT) */
    /** the hired courier's details popup key (its model's cache key) */
    static final java.util.UUID COURIER_KEY = java.util.UUID.nameUUIDFromBytes("rancher_companion:mail/courier".getBytes(java.nio.charset.StandardCharsets.UTF_8));

    static boolean inspectable(MailSync v) { return v.courierState() != MailSync.NONE && v.courierLook().getBoolean(dev.frosthaven.ranchercompanion.mail.MailSyncs.INSPECT); }

    /** the delivery time in two short lines: "Delivers a letter in N minutes" (a tenth faster for an Open Road courier), then dim "Speed:" and the rank letter in
     *  its rank's color (the stats' own colors) */
    static List<Component> delivery(int speed, double pace) {
        String m = MailRules.minutesText(speed, pace);
        int rank = Math.max(0, Math.min(4, speed));
        return List.of(Component.translatable(m.equals("1") ? "screen.rancher_companion.mail.delivers_one" : "screen.rancher_companion.mail.delivers", m),
            Component.translatable("screen.rancher_companion.mail.speed").withStyle(st -> st.withColor(Art.DIM & 0xFFFFFF))
                .append(Component.literal(String.valueOf(dev.frosthaven.ranchercompanion.life.Ranks.LETTERS.charAt(rank))).withStyle(st -> st.withColor(StatArt.COLOR[rank] & 0xFFFFFF))));
    }

    static Component why(Component c) { return c == null || c.getString().isEmpty() ? null : c; }

    /** Write is grayed at a mailbox that is not the viewer's: mail goes out only from one's own mailbox (its courier) */
    private Component writeWhy() {
        var mc = Minecraft.getInstance();
        boolean mine = mc.level != null && mc.level.getBlockEntity(s.getMenu().pos) instanceof dev.frosthaven.ranchercompanion.block.MailboxBlockEntity be
            && dev.frosthaven.ranchercompanion.mail.Mail.maySend(mc.player, be);
        return mine ? null : Component.translatable("screen.rancher_companion.mail.send_not_yours");
    }

    boolean listClick(double mx, double my) {
        if (s.inBar(mx, my, 10, 50)) { if (writeWhy() == null) { s.setComposing(true); HatcheryScreen.click(); } return true; }
        if (s.inBar(mx, my, 162, 60)) {
            MailSync v = s.sync;
            if (v.courierState() == MailSync.NONE) { if (why(v.hireWhy()) == null) s.act(MailAct.HIRE, null, 0); }
            else if (why(v.dismissWhy()) == null) s.act(MailAct.DISMISS, null, 0);
            return true;
        }
        if (inspectable(s.sync) && Art.in(mx, my, s.getGuiLeft() + COURIER_X, s.getGuiTop() + MailScreen.BAR_Y, COURIER_W, 16)) {
            s.details(COURIER_KEY, s.sync.courierLook());
            return true;
        }
        List<MailSync.Mail> rows = s.shown();
        int x0 = s.getGuiLeft() + ROW_X;
        for (int i = 0; i < ROWS && i + scroll < rows.size(); i++) {
            int y = rowY(i);
            if (!Art.in(mx, my, x0, y, ROW_W, ROW)) continue;
            MailSync.Mail m = rows.get(i + scroll);
            if (s.view == MailScreen.View.SENT && !m.has(MailSync.Mail.OPENED) && Art.in(mx, my, recallX() - 1, y, 40, ROW)) { s.act(MailAct.RECALL, m.id(), 0); return true; }
            s.openLetter(m);
            return true;
        }
        return s.grip.press(mx, my, listKnob());
    }

    /** the list's scroll bar (ScrollBar), shown while the list is */
    ScrollBar.Bar listKnob() {
        return new ScrollBar.Bar(s.getGuiLeft() + KNOB_X, s.getGuiTop() + LIST_Y, ROWS * ROW, ROWS, () -> s.open == null && !s.composing ? s.shown().size() : -1, () -> scroll, v -> scroll = v);
    }

    /** the open letter's scroll bar, shown while that letter is open; null without a letter */
    ScrollBar.Bar letterKnob(MailSync.Mail m) {
        if (m == null) return null;
        int shown = textLines(m);
        return new ScrollBar.Bar(s.getGuiLeft() + KNOB_X, s.getGuiTop() + TEXT_Y, textBarH(shown), shown, () -> {
            MailSync.Mail now = s.composing ? null : s.letter(s.open);
            return now == null || !now.id().equals(m.id()) ? -1 : lines(now).size();
        }, () -> textScroll, v -> textScroll = v);
    }

    boolean scroll(double dy) {
        if (s.open != null) { textScroll = Math.max(0, textScroll - 3 * (int) Math.signum(dy)); return true; }  /* three lines a notch */
        int before = scroll;
        scroll -= (int) Math.signum(dy);
        clampScroll();
        return before != scroll || s.shown().size() > ROWS;
    }

    // ---- an open letter ----

    private boolean takeable(MailSync.Mail m) { return m.in(MailSync.Mail.INBOX) && s.view != MailScreen.View.SENT; }

    private Component body(MailSync.Mail m) {
        if (!m.lore().isEmpty() && m.loreLetter().isEmpty()) {  /* a lore sender's report (the D.A.G.'s quest reports): its text is a component */
            Component c = null;
            try { c = Component.Serializer.fromJson(m.text(), net.minecraft.client.Minecraft.getInstance().level.registryAccess()); } catch (RuntimeException ignored) {}
            return c != null ? c : Component.literal(m.text());
        }
        return !m.lore().isEmpty() ? Component.translatable("mail.rancher_companion.lore." + m.lore() + "." + m.loreLetter()) : Component.literal(m.text());
    }

    void letter(GuiGraphics g, MailSync.Mail m, int mx, int my) {
        if (m == null) return;
        Font font = font();
        int l = s.getGuiLeft(), t = s.getGuiTop();
        boolean sentView = s.view == MailScreen.View.SENT;
        Component label = Component.translatable(sentView ? "screen.rancher_companion.mail.to" : m.has(MailSync.Mail.RETURNED) ? "screen.rancher_companion.mail.returned_from" : "screen.rancher_companion.mail.from");
        g.drawString(font, label, l + 14, t + 26, Art.DIM, false);
        Art.nameCut(g, font, who(m, sentView), l + 14 + font.width(label) + 4, t + 26, 110, Art.THREAD);
        Component st = status(m, sentView);
        g.drawString(font, st, l + 218 - font.width(st), t + 26, -1, false);
        if (Art.in(mx, my, l + 218 - font.width(st), t + 24, font.width(st), 11)) { var tp = statusTip(m, sentView); if (tp != null) s.tip = tp; }
        /* the text at the small size, the mod's own (TickGrid's scope); the wheel scrolls a long one, the lists' scroll
           bar at its right */
        boolean bare = bare(m);  /* lore without items: the text takes the cells' room, but for the "Delivered by" line */
        int shown = textLines(m);
        List<FormattedCharSequence> lines = lines(m);
        textScroll = Math.max(0, Math.min(textScroll, Math.max(0, lines.size() - shown)));
        g.pose().pushPose();
        g.pose().translate(l + TEXT_X, t + TEXT_Y, 0);
        g.pose().scale(TEXT_K, TEXT_K, 1);
        for (int i = 0; i < shown && i + textScroll < lines.size(); i++) g.drawString(font, lines.get(i + textScroll), 0, i * 11, !m.lore().isEmpty() ? 0xFFE8DCC0 : Art.THREAD, false);
        g.pose().popPose();
        if (lines.size() > shown) {
            int h = textBarH(shown);
            Art.scrollTrack(g, l + KNOB_X, t + TEXT_Y, t + TEXT_Y + h);
            Art.scrollKnob(g, letterKnob(m));
        }
        /* the three attachment cells (slot frames), a click takes one */
        for (int i = 0; i < MailRules.ATTACH && !bare; i++) {
            int cx = l + CELL_X + i * 20, cy = t + CELL_Y;
            g.blit(MailScreen.TEX, cx - 1, cy - 1, MailMenu.INV_X - 1, MailMenu.INV_Y - 1, 18, 18);
            ItemStack it = i < m.items().size() ? m.items().get(i) : ItemStack.EMPTY;
            if (it.isEmpty()) continue;
            g.renderItem(it, cx, cy);
            g.renderItemDecorations(font, it, cx, cy);
            if (Art.in(mx, my, cx, cy, 16, 16)) {
                g.fill(cx, cy, cx + 16, cy + 16, 0x80FFFFFF);
                List<Component> tp = new java.util.ArrayList<>(net.minecraft.client.gui.screens.Screen.getTooltipFromItem(Minecraft.getInstance(), it));
                tp.add(Component.translatable(takeable(m) ? "screen.rancher_companion.mail.take.tip" : "screen.rancher_companion.mail.attached.tip").withStyle(ChatFormatting.GRAY));
                s.tip = tp;
            }
        }
        int[] c = courierRect(m);
        if (c != null) {  /* "Delivered by", then the courier's mini model: its name and "Click to view" on hover, a click opens its details */
            boolean over = Art.in(mx, my, c[0], c[1], c[2], c[3]);
            g.drawString(font, byLabel(m), byX(m), t + CELL_Y + 4, Art.DIM, false);
            courierBox(g, "mail/letter", m.courier(), c[0], c[1], over);
            if (over) s.tip = List.of(courierName(m), clickToView());
        }
        letterBar(g, m, mx, my);
    }

    /** the letter's text: x, scale, the knob's x (the list's), the room between the text and the bar */
    static final int TEXT_X = 14, KNOB_X = ROW_X + ROW_W + 3, TEXT_GAP = 4;
    static final float TEXT_K = 0.75f;

    /** the lines a letter shows at once: three more for lore without items or courier */
    static int textLines(MailSync.Mail m) { return bare(m) && m.courier().isEmpty() ? TEXT_LINES + 3 : TEXT_LINES; }

    /** a letter's text wrapped to the whole well; when that is longer than the page, wrapped again to end TEXT_GAP px
     *  before the scroll bar (the narrower wrap is never shorter, so the bar stays) */
    List<FormattedCharSequence> lines(MailSync.Mail m) {
        Font font = font();
        List<FormattedCharSequence> lines = font.split(body(m), (int) ((MailScreen.WELL_W - 12) / TEXT_K));
        return lines.size() <= textLines(m) ? lines : font.split(body(m), (int) ((KNOB_X - TEXT_GAP - TEXT_X) / TEXT_K));
    }

    /** the bar's height beside shown lines: from the first line's top to the last line's bottom */
    static int textBarH(int shown) { return (int) Math.ceil(((shown - 1) * 11 + 9) * TEXT_K); }

    /** lore without items: no attachment cells */
    private static boolean bare(MailSync.Mail m) { return m.has(MailSync.Mail.LORE) && !m.hasItems(); }

    private static Component byLabel(MailSync.Mail m) {
        return Component.translatable(m.has(MailSync.Mail.IN_FLIGHT) ? "screen.rancher_companion.mail.carried_by" : "screen.rancher_companion.mail.delivered_by");
    }

    private static Component courierName(MailSync.Mail m) { return MailLook.name(m.courier(), Minecraft.getInstance().level.registryAccess()); }

    /** where "Delivered by" starts: after the three cells, or at the text's left without them */
    private int byX(MailSync.Mail m) { return s.getGuiLeft() + (bare(m) ? 14 : CELL_X + 3 * 20 + 6); }

    /** the courier's mini model after "Delivered by", the click target (x, y, w, h), or null without a courier */
    int[] courierRect(MailSync.Mail m) {
        if (m == null || m.courier().isEmpty()) return null;
        return new int[]{byX(m) + font().width(byLabel(m)) + 4, s.getGuiTop() + CELL_Y, 16, 16};
    }

    /** the letter's one action: Archive (lore), Recall (sent, not opened), Delete (no items left), or none */
    private String action(MailSync.Mail m) {
        if (m.has(MailSync.Mail.LORE)) return m.has(MailSync.Mail.ARCHIVED) || s.view == MailScreen.View.QUEST && !m.in(MailSync.Mail.INBOX) ? null : "archive";
        if (s.view == MailScreen.View.SENT && !m.has(MailSync.Mail.OPENED)) return "recall";
        return "delete";
    }

    private Component actionWhy(MailSync.Mail m, String a) {
        if ((a.equals("delete") || a.equals("archive")) && m.hasItems()) return Component.translatable(s.view == MailScreen.View.SENT ? "screen.rancher_companion.mail.delete_held" : "screen.rancher_companion.mail.delete_items");
        return null;
    }

    /** the letter bar: Back 10..60 at the left; the action and Reply at the right edge (222), as Hire and Dismiss: the
     *  action 162..222 alone, or 128..178 beside Reply 182..222, 4 px apart */
    static final int RIGHT = 222, REPLY_W = 40, REPLY_X = RIGHT - REPLY_W;

    /** a letter from a player in this viewer's Inbox: Reply. Lore and Benefactor letters (signed), returned ones, Sent: none */
    static boolean replies(MailSync.Mail m, MailScreen.View view) {
        return view != MailScreen.View.SENT && m.in(MailSync.Mail.INBOX) && m.lore().isEmpty() && !m.has(MailSync.Mail.RETURNED) && !m.from().isBlank();
    }

    private int actionW(MailSync.Mail m) { return replies(m, s.view) ? 50 : 60; }

    int actionX(MailSync.Mail m) { return replies(m, s.view) ? REPLY_X - 4 - actionW(m) : RIGHT - actionW(m); }

    private void letterBar(GuiGraphics g, MailSync.Mail m, int mx, int my) {
        s.bar(g, mx, my, 10, 50, Component.translatable("screen.rancher_companion.mail.back"), null, false);
        String a = action(m);
        if (a != null) {
            boolean hover = s.bar(g, mx, my, actionX(m), actionW(m), Component.translatable("screen.rancher_companion.mail." + a), actionWhy(m, a), a.equals("delete"));
            if (hover && actionWhy(m, a) == null) s.tip = List.of(Component.translatable("screen.rancher_companion.mail." + a + ".tip").withStyle(ChatFormatting.GRAY));
        }
        if (replies(m, s.view)) {  /* grayed at a mailbox that is not the viewer's, as Write */
            boolean hover = s.bar(g, mx, my, REPLY_X, REPLY_W, Component.translatable("screen.rancher_companion.mail.reply"), writeWhy(), false);
            if (hover && writeWhy() == null) s.tip = List.of(Component.translatable("screen.rancher_companion.mail.reply.tip", m.from()).withStyle(ChatFormatting.GRAY));
        }
    }

    boolean letterClick(double mx, double my) {
        MailSync.Mail m = s.letter(s.open);
        if (m == null) { s.open = null; return true; }
        if (s.inBar(mx, my, 10, 50)) { s.open = null; HatcheryScreen.click(); return true; }
        if (replies(m, s.view) && s.inBar(mx, my, REPLY_X, REPLY_W)) {
            if (writeWhy() == null) { s.setComposing(true); s.compose.setTo(m.from()); HatcheryScreen.click(); }
            return true;
        }
        String a = action(m);
        if (a != null && s.inBar(mx, my, actionX(m), actionW(m))) {
            if (actionWhy(m, a) != null) return true;
            switch (a) {
                case "archive" -> s.act(MailAct.ARCHIVE, m.id(), 0);
                case "recall" -> s.act(MailAct.RECALL, m.id(), 0);
                default -> { s.act(MailAct.DELETE, m.id(), s.view == MailScreen.View.SENT ? 1 : 0); s.open = null; }
            }
            return true;
        }
        int[] c = courierRect(m);
        if (c != null && Art.in(mx, my, c[0], c[1], c[2], c[3])) { s.details(m.id(), m.courier()); return true; }
        for (int i = 0; i < MailRules.ATTACH && !bare(m); i++)
            if (Art.in(mx, my, s.getGuiLeft() + CELL_X + i * 20, s.getGuiTop() + CELL_Y, 16, 16)) {
                if (takeable(m) && i < m.items().size() && !m.items().get(i).isEmpty()) s.act(MailAct.TAKE, m.id(), i);
                return true;
            }
        return s.grip.press(mx, my, letterKnob(m));
    }
}
