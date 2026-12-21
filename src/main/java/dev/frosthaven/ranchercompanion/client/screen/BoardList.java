package dev.frosthaven.ranchercompanion.client.screen;

import static dev.frosthaven.ranchercompanion.client.screen.BoardScreen.LW;
import static dev.frosthaven.ranchercompanion.client.screen.BoardScreen.LX;
import static dev.frosthaven.ranchercompanion.client.screen.BoardScreen.WY;

import dev.frosthaven.ranchercompanion.adventure.BoardData.PartyView;
import dev.frosthaven.ranchercompanion.adventure.BoardData.QuestView;
import dev.frosthaven.ranchercompanion.adventure.Route.Member;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;

/**
 * The board's left column: a switch between Quests (the day's list, seven on a colony board) and Active (the parties
 * out), then the rows. A quest row: its place's picture, its name, the tier's pips, its time there and back and Near or
 * Far; a supply run carries the colony's bell; a name the list shows more than once carries its number ("#2").
 * An Active row: the quest's name, the time left and the party's health.
 */
final class BoardList {
    static final int TAB_Y = 25, TAB_W = 52, ROW_Y = 40, ROW = 20, ROWS = 8;

    private final BoardScreen s;
    int scroll;

    BoardList(BoardScreen s) { this.s = s; }

    private int size() { return s.activeList ? s.data.parties().size() : s.data.quests().size(); }

    void clamp() { scroll = Math.max(0, Math.min(scroll, size() - ROWS)); }

    /** the rows' width: the scroll bar takes its room only when the list scrolls */
    private int rowW() { return size() > ROWS ? LW - 12 : LW - 4; }

    ScrollBar.Bar bar() { return new ScrollBar.Bar(s.left + LX + LW - 9, s.top + ROW_Y, ROWS * ROW, ROWS, this::size, () -> scroll, v -> scroll = v); }

    void render(GuiGraphics g, int mx, int my) {
        Font font = Minecraft.getInstance().font;
        tab(g, font, false, mx, my);
        tab(g, font, true, mx, my);
        int x = s.left + LX + 2;
        if (size() == 0) {
            Component none = Component.translatable(s.activeList ? "screen.rancher_companion.board.none_out" : s.data.hatchery() == null
                ? "screen.rancher_companion.board.no_link" : "screen.rancher_companion.board.none_today");
            Art.smallCut(g, font, none, x + 3, s.top + ROW_Y + 4, LW - 10, Art.DIM);
            return;
        }
        for (int i = 0; i < ROWS && i + scroll < size(); i++) {
            int y = s.top + ROW_Y + i * ROW;
            boolean hover = Art.in(mx, my, x, y, rowW(), ROW - 1);
            if (s.activeList) party(g, font, s.data.parties().get(i + scroll), x, y, hover, mx, my);
            else quest(g, font, s.data.quests().get(i + scroll), x, y, hover, mx, my);
        }
        Art.scrollKnob(g, bar());
    }

    /** a switch half: Quests or Active with its count, lit while shown */
    private void tab(GuiGraphics g, Font font, boolean active, int mx, int my) {
        int x = s.left + LX + 2 + (active ? TAB_W : 0), y = s.top + TAB_Y;
        boolean on = s.activeList == active, hover = Art.in(mx, my, x, y, TAB_W, 12);
        Art.tabStrip(g, HatcheryScreen.TABS, x, y, TAB_W, on ? 12 : hover ? 24 : 0);
        int n = active ? s.data.parties().size() : s.data.quests().size();
        Component label = Component.translatable(active ? "screen.rancher_companion.board.active" : "screen.rancher_companion.board.quests", n);
        g.drawString(font, label, x + (TAB_W - font.width(label)) / 2, y + 2, on ? Art.GLOW : Art.THREAD, false);
        if (hover) s.tip = List.of(Component.translatable(active ? "screen.rancher_companion.board.active.tip" : "screen.rancher_companion.board.quests.tip"));
    }

    private void highlight(GuiGraphics g, int x, int y, boolean sel, boolean hover) {
        if (!sel && !hover) return;
        g.fill(x, y, x + rowW(), y + ROW - 1, sel ? Art.PICKED : Art.HOVER);
        if (sel) g.renderOutline(x, y, rowW(), ROW - 1, 0x667FF0DC);
    }

    private void quest(GuiGraphics g, Font font, QuestView q, int x, int y, boolean hover, int mx, int my) {
        int w = rowW();
        highlight(g, x, y, q.quest().slot() == s.questSlot, hover);
        BoardIcons.item(g, q.supply() != null ? BoardIcons.supply() : BoardIcons.place(q.quest()), x + 2, y + 2, 14);
        boolean cut = Art.nameCut(g, font, q.name(), x + 19, y + 1, w - 21, Art.THREAD);
        int ly = y + 11;
        BoardIcons.tier(g, x + 19, ly + 2, q.quest().tier());
        Component time = BoardText.time(s.routeOf(q).ticks());  /* the route picked for it */
        Art.small(g, font, time, x + 35, ly + 1, 30, Art.DIM);
        Component reach = Component.translatable(q.quest().near() ? "screen.rancher_companion.board.near" : "screen.rancher_companion.board.far");
        int rx = x + w - 3 - Art.smallWidth(font, reach);
        Art.small(g, font, reach, rx, ly + 1, 30, q.quest().near() ? Art.GLOW : Art.DIM);
        if (q.supply() != null) BoardIcons.item(g, BoardIcons.supply(), rx - 11, ly - 1, 9);
        /* a repeated name carries its number before Near or Far ("#2"), the name kept whole */
        int rep = s.repeat(q);
        if (rep > 0) {
            Component num = Component.literal("#" + rep);
            Art.small(g, font, num, rx - (q.supply() != null ? 13 : 3) - Art.smallWidth(font, num), ly + 1, 20, Art.THREAD);
        }
        if (!hover) return;
        if (Art.in(mx, my, x + 18, ly, 15, 8)) s.tip = BoardText.tierTip(q.quest().tier());
        else if (Art.in(mx, my, x + 34, ly, 30, 8)) s.tip = BoardText.timeTip(s.routeOf(q));
        else if (Art.in(mx, my, rx, ly, w, 8)) s.tip = BoardText.reachTip(q.quest().near());
        else if (q.supply() != null && Art.in(mx, my, rx - 11, ly - 1, 10, 10)) s.tip = List.of(Component.translatable("screen.rancher_companion.board.colony_badge", q.supply().colonyName()));
        else if (Art.in(mx, my, x + 2, y + 2, 14, 14)) s.tip = BoardText.placeTip(q);
        else if (cut) s.tip = List.of(q.name());
    }

    private void party(GuiGraphics g, Font font, PartyView p, int x, int y, boolean hover, int mx, int my) {
        int w = rowW();
        highlight(g, x, y, p.id().equals(s.partyId), hover);
        BoardIcons.item(g, p.supply() != null ? BoardIcons.supply() : BoardIcons.place(p.quest()), x + 2, y + 2, 14);
        boolean cut = Art.nameCut(g, font, p.name(), x + 19, y + 1, w - 21, Art.THREAD);
        int ly = y + 11;
        long left = p.left(s.now());
        Component time = left > 0 ? BoardText.time(left) : Component.translatable("screen.rancher_companion.board.arriving");
        Art.small(g, font, time, x + 19, ly + 1, 34, Art.DIM);
        float hp = 0, max = 0;
        for (int i = 0; i < p.members().size(); i++) { hp += Math.max(0, p.revealed().health()[i]); max += p.members().get(i).maxHealth(); }
        int bx = x + w - 34;
        BoardText.healthBar(g, bx, ly + 3, 31, 3, max <= 0 ? 0 : hp / max);
        if (!hover) return;
        if (Art.in(mx, my, bx - 1, ly, 33, 8)) {
            List<Component> t = new java.util.ArrayList<>();
            t.add(Component.translatable("screen.rancher_companion.board.party_health"));
            for (int i = 0; i < p.members().size(); i++) {
                Member m = p.members().get(i);
                t.add(Component.translatable("screen.rancher_companion.board.member_health", m.name(), Math.round(Math.max(0, p.revealed().health()[i])), Math.round(m.maxHealth()))
                    .withStyle(p.revealed().knockedOut()[i] ? ChatFormatting.RED : ChatFormatting.GRAY));
            }
            s.tip = t;
        } else if (Art.in(mx, my, x + 18, ly, 34, 8)) s.tip = List.of(Component.translatable("screen.rancher_companion.board.time_left.tip"));
        else if (cut) s.tip = List.of(p.name());
    }

    boolean click(double mx, double my) {
        int x = s.left + LX + 2;
        for (boolean active : new boolean[]{false, true})
            if (Art.in(mx, my, x + (active ? TAB_W : 0), s.top + TAB_Y, TAB_W, 12)) {
                if (s.activeList != active) { s.activeList = active; scroll = 0; HatcheryScreen.click(); }
                return true;
            }
        for (int i = 0; i < ROWS && i + scroll < size(); i++) {
            if (!Art.in(mx, my, x, s.top + ROW_Y + i * ROW, rowW(), ROW - 1)) continue;
            if (s.activeList) s.partyId = s.data.parties().get(i + scroll).id();
            else s.questSlot = s.data.quests().get(i + scroll).quest().slot();
            HatcheryScreen.click();
            return true;
        }
        return s.grip.press(mx, my, bar());
    }

    boolean scroll(double mx, double my, double dy) {
        if (!Art.in(mx, my, s.left + LX, s.top + WY, LW, BoardScreen.WH)) return false;
        scroll = Math.max(0, Math.min(scroll - (int) Math.signum(dy), Math.max(0, size() - ROWS)));
        return true;
    }

    int[] spot(String what) {
        int x = s.left + LX + 2;
        if (what.equals("tab_quests")) return new int[]{x + TAB_W / 2, s.top + TAB_Y + 6};
        if (what.equals("tab_active")) return new int[]{x + TAB_W + TAB_W / 2, s.top + TAB_Y + 6};
        if (what.startsWith("rowbar")) { int[] r = spot("row" + what.substring(6)); return r == null ? null : new int[]{x + rowW() - 18, r[1] + 9}; }
        if (what.startsWith("rowbadge")) {  /* a supply run's colony bell, left of Near / Far */
            int[] r = spot("row" + what.substring(8));
            if (r == null || s.activeList) return null;
            QuestView q = s.data.quests().get(Integer.parseInt(what.substring(8)));
            Component reach = Component.translatable(q.quest().near() ? "screen.rancher_companion.board.near" : "screen.rancher_companion.board.far");
            return new int[]{x + rowW() - 3 - Art.smallWidth(Minecraft.getInstance().font, reach) - 6, r[1] + 9};
        }
        if (what.startsWith("rowtier")) { int[] r = spot("row" + what.substring(7)); return r == null ? null : new int[]{x + 25, r[1] + 8}; }
        if (what.startsWith("row")) {
            int i = Integer.parseInt(what.substring(3));
            if (i < 0 || i >= size()) return null;
            if (i < scroll) scroll = i; else if (i >= scroll + ROWS) scroll = i - ROWS + 1;
            return new int[]{x + 40, s.top + ROW_Y + (i - scroll) * ROW + 5};
        }
        return null;
    }
}
