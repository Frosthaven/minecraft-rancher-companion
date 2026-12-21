package dev.frosthaven.ranchercompanion.client.screen;

import dev.frosthaven.ranchercompanion.adventure.BoardData.DrekkiView;
import dev.frosthaven.ranchercompanion.adventure.Route.Member;
import dev.frosthaven.ranchercompanion.look.Lineage;
import dev.frosthaven.ranchercompanion.look.ListSort;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;

/**
 * The board's drekki picker for one party slot (spec, "Drekki Adventure Board"): the linked hatchery's Mature drekki of the
 * board's owner, as roster rows (a mini model, the name, health, barding, eyes and the four stat letters), with the
 * drekki lists' sort icons. One that cannot go now is dimmed with the reason on hover; one already in another slot says
 * so. A click on the mini model opens the shared details popup (DrekkiInfo: traits, stats); a click elsewhere on the row
 * puts it in the slot (taking it out of any other); Clear empties the slot.
 */
final class BoardPicker {
    static final int X = BoardScreen.CX, Y = BoardScreen.WY, W = BoardScreen.CW + 4 + BoardScreen.RW, H = BoardScreen.WH;
    static final int LIST_Y = 18, ROW = 21, ROWS = 8;
    static final String SORT = "board";

    private final BoardScreen s;
    final int slot;
    private int scroll;

    BoardPicker(BoardScreen s, int slot) { this.s = s; this.slot = slot; }

    private ListSort.State sort() { return ListSorts.get(ListSorts.key(s.data.hatchery(), SORT)); }

    /** the rows in the list's sort */
    List<DrekkiView> rows() {
        return ListSort.sort(new ArrayList<>(s.data.drekki()), sort(), d -> d.member().name(), d -> Lineage.of(d.look().getInt("Line")).name(), d -> status(d).getString());
    }

    /** a row's state word: in another slot, why it cannot go, or Ready */
    Component status(DrekkiView d) {
        for (int i = 0; i < s.party.length; i++) if (i != slot && d.member().id().equals(s.party[i])) return Component.translatable(BoardText.K + "in_party");
        if (!d.eligible()) return Component.translatable("message.rancher_companion." + d.ineligible(), d.member().name());
        return Component.translatable(BoardText.K + "ready");
    }

    void render(GuiGraphics g, int mx, int my) {
        Font font = Minecraft.getInstance().font;
        int x = s.left + X, y = s.top + Y;
        g.pose().pushPose();
        g.pose().translate(0, 0, 300);
        g.fill(x, y, x + W, y + H, Art.PANEL);
        g.renderOutline(x, y, W, H, Art.EDGE);
        g.drawString(font, Component.translatable(BoardText.K + "picker", slot + 1), x + 5, y + 5, Art.THREAD, false);
        var st = SortBar.draw(g, x + W - 80, y + 5, sort(), mx, my);
        if (st != null) s.tip = st;
        boolean filled = s.party[slot] != null;
        Component clear = Component.translatable(BoardText.K + "clear");
        int cx = x + W - 6 - font.width(clear);
        boolean ch = filled && Art.in(mx, my, cx - 2, y + 3, font.width(clear) + 4, 11);
        g.drawString(font, clear, cx, y + 5, !filled ? 0xFF6F6650 : ch ? Art.GLOW : Art.THREAD, false);
        if (ch) s.tip = List.of(Component.translatable(BoardText.K + "clear.tip"));
        List<DrekkiView> rows = rows();
        if (rows.isEmpty()) Art.smallCut(g, font, Component.translatable(BoardText.K + "picker_none"), x + 6, y + LIST_Y + 4, W - 12, Art.DIM);
        int rw = W - 12;
        for (int i = 0; i < ROWS && i + scroll < rows.size(); i++) {
            DrekkiView d = rows.get(i + scroll);
            int rx = x + 3, ry = y + LIST_Y + i * ROW;
            boolean hover = Art.in(mx, my, rx, ry, rw, ROW - 1), sel = d.member().id().equals(s.party[slot]);
            if (sel || hover) { g.fill(rx, ry, rx + rw, ry + ROW - 1, sel ? Art.PICKED : Art.HOVER); if (sel) g.renderOutline(rx, ry, rw, ROW - 1, 0x667FF0DC); }
            row(g, font, d, rx, ry, rw, hover, mx, my);
        }
        Art.scrollKnob(g, bar());
        g.pose().popPose();
    }

    private void row(GuiGraphics g, Font font, DrekkiView d, int x, int y, int w, boolean hover, int mx, int my) {
        Member m = d.member();
        s.model(g, "pick", d, x + 1, y, 20, 20, 11, true);
        g.pose().pushPose();
        g.pose().translate(0, 0, 200);  /* the text over the model's box */
        Component status = status(d);
        boolean free = d.eligible() && status.getString().equals(Component.translatable(BoardText.K + "ready").getString());
        Art.nameCut(g, font, Component.literal(m.name()), x + 23, y + 2, 92, free ? Art.THREAD : Art.DIM);
        int ly = y + 12;
        BoardText.healthBar(g, x + 23, ly + 2, 24, 3, m.maxHealth() <= 0 ? 0 : m.health() / m.maxHealth());
        Art.small(g, font, Component.literal(Math.round(m.health()) + "/" + Math.round(m.maxHealth())), x + 50, ly + 1, 30, Art.DIM);
        if (m.barding() != null) {
            BoardIcons.item(g, new ItemStack(dev.frosthaven.ranchercompanion.item.DrekkiItems.BARDING.get(m.barding()).get()), x + 76, ly - 2, 9);
        }
        Art.eye(g, x + 88, ly, m.astral(), m.astral2() != m.astral() ? m.astral2() : 0);
        Art.smallCut(g, font, status, x + 100, ly + 1, w - 100 - StatArt.STRIP_W - 6, free ? Art.GLOW : d.eligible() ? Art.DIM : Art.WARN);
        int over = StatArt.strip(g, font, m.ranks(), x + w - StatArt.STRIP_W - 2, y + 11, mx, my);
        g.pose().popPose();
        if (!free) g.fill(x, y, x + w, y + ROW - 1, 0x66170e1b);
        if (!hover) return;
        if (over >= 0) { s.tip = StatArt.cellTip(dev.frosthaven.ranchercompanion.life.Ranks.Stat.values()[over], m.ranks()[over]); return; }
        boolean model = Art.in(mx, my, x + 1, y, 20, 20);
        if (model && BoardText.viewable(d)) g.renderOutline(x + 1, y, 20, ROW - 1, Art.GLOW);
        /* the standard drekki hover on the model (name, Click to view); the rest of the row picks it */
        List<Component> t = new ArrayList<>(BoardText.member(model ? d : null, m, m.health(), false));
        t.set(0, BoardText.name(d, m));
        if (!free) t.add(1, status.copy().withStyle(d.eligible() ? ChatFormatting.GRAY : ChatFormatting.RED));
        if (!model && d.eligible()) t.add(Component.translatable(BoardText.K + "pick.tip").withStyle(ChatFormatting.GRAY));
        s.tip = t;
    }

    ScrollBar.Bar bar() {
        return new ScrollBar.Bar(s.left + X + W - 8, s.top + Y + LIST_Y, ROWS * ROW, ROWS, () -> rows().size(), () -> scroll, v -> scroll = v);
    }

    void click(double mx, double my) {
        int x = s.left + X, y = s.top + Y;
        if (!Art.in(mx, my, x, y, W, H)) { s.picker = null; HatcheryScreen.click(); return; }  /* outside: closed */
        var key = SortBar.hit(mx, my, x + W - 80, y + 5);
        if (key != null) { ListSorts.set(ListSorts.key(s.data.hatchery(), SORT), sort().click(key)); HatcheryScreen.click(); return; }
        Font font = Minecraft.getInstance().font;
        int cw = font.width(Component.translatable(BoardText.K + "clear"));
        if (s.party[slot] != null && Art.in(mx, my, x + W - 6 - cw - 2, y + 3, cw + 4, 11)) { s.party[slot] = null; s.picker = null; HatcheryScreen.click(); return; }
        if (s.grip.press(mx, my, bar())) return;
        List<DrekkiView> rows = rows();
        for (int i = 0; i < ROWS && i + scroll < rows.size(); i++) {
            if (!Art.in(mx, my, x + 3, y + LIST_Y + i * ROW, W - 12, ROW - 1)) continue;
            DrekkiView d = rows.get(i + scroll);
            if (Art.in(mx, my, x + 4, y + LIST_Y + i * ROW, 20, 20) && s.details(d)) return;  /* its mini model: the details, over the picker */
            if (!d.eligible()) return;  /* stays open: the reason shows on hover */
            UUID id = d.member().id();
            for (int k = 0; k < s.party.length; k++) if (id.equals(s.party[k])) s.party[k] = null;
            s.party[slot] = id;
            s.picker = null;
            HatcheryScreen.click();
            return;
        }
    }

    boolean scroll(double dy) {
        scroll = Math.max(0, Math.min(scroll - (int) Math.signum(dy), Math.max(0, rows().size() - ROWS)));
        return true;
    }

    /** a row's spot by its index in the shown sort (scrolled into view) */
    int[] rowSpot(int i) {
        if (i < scroll) scroll = i; else if (i >= scroll + ROWS) scroll = i - ROWS + 1;
        return new int[]{s.left + X + 60, s.top + Y + LIST_Y + (i - scroll) * ROW + 6};
    }

    /** the index of a drekki in the shown sort, or -1 */
    int indexOf(UUID id) {
        List<DrekkiView> rows = rows();
        for (int i = 0; i < rows.size(); i++) if (rows.get(i).member().id().equals(id)) return i;
        return -1;
    }
}
