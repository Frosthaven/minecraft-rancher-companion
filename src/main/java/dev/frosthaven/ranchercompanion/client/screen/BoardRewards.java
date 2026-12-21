package dev.frosthaven.ranchercompanion.client.screen;

import static dev.frosthaven.ranchercompanion.client.screen.BoardScreen.RW;
import static dev.frosthaven.ranchercompanion.client.screen.BoardScreen.RX;

import dev.frosthaven.ranchercompanion.adventure.BoardData.PartyView;
import dev.frosthaven.ranchercompanion.adventure.BoardData.QuestView;
import dev.frosthaven.ranchercompanion.adventure.Risk;
import dev.frosthaven.ranchercompanion.adventure.Route.Quest;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/**
 * The board's right column: the rewards as item cells (a supply run's exact list with counts; on a party out what it found
 * so far), then the picked route's time (there and back, or left), the tier, Near or Far, its stops, its risk mark and
 * its finds on the way, and the column's one button: Send (a lock on it for a player outside the guild) or, on a party
 * out, Recall (it asks first).
 */
final class BoardRewards {
    static final int LABEL_Y = 25, GRID_Y = 36, CELL = 18, COLS = 4, ROWS = 3, INFO_Y = 96, INFO = 13, BTN_Y = 212, BTN_W = 74;

    private final BoardScreen s;

    BoardRewards(BoardScreen s) { this.s = s; }

    void render(GuiGraphics g, int mx, int my) {
        Font font = Minecraft.getInstance().font;
        int x = s.left + RX + 4;
        PartyView p = s.shownParty();
        QuestView q = s.quest();
        if (p == null && q == null) return;
        List<ItemStack> items = p != null ? p.loot() : q.reward();
        boolean supply = (p != null ? p.supply() : q.supply()) != null;
        Component label = Component.translatable(BoardText.K + (p != null ? "found" : supply ? "supplies" : "rewards"));
        g.drawString(font, label, x, s.top + LABEL_Y, Art.THREAD, false);
        if (Art.in(mx, my, x, s.top + LABEL_Y - 1, font.width(label), 10))
            s.tip = List.of(label, Component.translatable(BoardText.K + (p != null ? "found.tip" : supply ? "supplies.tip" : "rewards.tip")).withStyle(ChatFormatting.GRAY));
        for (int i = 0; i < COLS * ROWS; i++) {
            int cx = x + (i % COLS) * CELL, cy = s.top + GRID_Y + (i / COLS) * CELL;
            g.fill(cx, cy, cx + CELL - 1, cy + CELL - 1, Art.SUNK);
            if (i >= items.size()) continue;
            ItemStack it = items.get(i);
            boolean more = i == COLS * ROWS - 1 && items.size() > COLS * ROWS;
            if (more) {  /* the last cell says how many more */
                Component n = Component.literal("+" + (items.size() - COLS * ROWS + 1));
                g.drawString(font, n, cx + (CELL - 1 - font.width(n)) / 2, cy + 5, Art.DIM, false);
                if (Art.in(mx, my, cx, cy, CELL - 1, CELL - 1)) s.tip = List.of(Component.translatable(BoardText.K + "more_items", items.size() - COLS * ROWS + 1));
                continue;
            }
            g.renderItem(it, cx, cy);
            if (supply || p != null) g.renderItemDecorations(font, it, cx, cy);  /* exact counts: a supply's frozen list, the finds */
            if (Art.in(mx, my, cx, cy, CELL - 1, CELL - 1)) s.tipItem = it;
        }
        if (items.isEmpty()) Art.smallCut(g, font, Component.translatable(BoardText.K + (p != null ? "found_none" : "rewards_none")), x + 2, s.top + GRID_Y + 2, RW - 12, Art.DIM);
        info(g, font, x, p, q, mx, my);
        button(g, font, x, p, mx, my);
    }

    private void info(GuiGraphics g, Font font, int x, PartyView p, QuestView qv, int mx, int my) {
        Quest q = p != null ? p.quest() : s.shownRoute();
        int y = s.top + INFO_Y;
        BoardIcons.item(g, new ItemStack(Items.CLOCK), x, y - 1, 10);
        Component time;
        List<Component> tip;
        if (p != null) {
            long left = p.left(s.now());
            time = left > 0 ? Component.translatable(BoardText.K + "left", BoardText.time(left)) : Component.translatable(BoardText.K + "arriving");
            tip = List.of(Component.translatable(BoardText.K + "time_left.tip"));
        } else {
            Risk.Report r = s.risk();
            time = BoardText.time(r != null ? r.ticks() : q.ticks());
            tip = r != null ? List.of(Component.translatable(BoardText.K + "duration", time), Component.translatable(BoardText.K + "duration.party").withStyle(ChatFormatting.GRAY))
                : BoardText.timeTip(q);
        }
        g.drawString(font, time, x + 13, y, Art.THREAD, false);
        if (Art.in(mx, my, x, y - 2, RW - 8, 11)) s.tip = tip;
        y += INFO;
        BoardIcons.tier(g, x + 1, y + 3, q.tier());
        Component tier = Component.translatable(BoardText.K + "tier", q.tier());
        g.drawString(font, tier, x + 18, y, BoardIcons.tierColor(q.tier()), false);
        if (Art.in(mx, my, x, y - 2, RW - 8, 11)) s.tip = BoardText.tierTip(q.tier());
        y += INFO;
        Component reach = Component.translatable(BoardText.K + (q.near() ? "near" : "far"));
        g.drawString(font, reach, x, y, q.near() ? Art.GLOW : Art.DIM, false);
        if (Art.in(mx, my, x, y - 2, RW - 8, 11)) s.tip = BoardText.reachTip(q.near());
        int stops = q.nodes().size();
        y += INFO;
        Component n = Component.translatable(BoardText.K + "stops", stops);
        g.drawString(font, n, x, y, Art.DIM, false);
        if (Art.in(mx, my, x, y - 2, RW - 8, 11)) s.tip = List.of(n, Component.translatable(BoardText.K + "stops.tip", q.legs(), stops - q.legs()).withStyle(ChatFormatting.GRAY));
        if (p != null) return;
        /* the picked route's risk mark and finds on the way (they follow the row picked in the middle) */
        y += INFO;
        int mark = s.route.marks(qv)[s.route()];
        BoardRoute.riskPips(g, x + 1, y + 1, mark);
        Component risk = Component.translatable(BoardText.K + BoardRoute.RISK[Math.max(0, Math.min(2, mark))]);
        Art.nameFit(g, font, risk, x + 21, y, RW - 29, mark <= 0 ? Art.ON : mark == 1 ? 0xFFE0A84A : Art.WARN);
        if (Art.in(mx, my, x, y - 2, RW - 8, 11)) s.tip = s.route.rowTip(qv, s.route(), s.risk(), mark);
        y += INFO;
        BoardIcons.sack(g, x + 2, y + 1, 0xFFE0B860);
        Component finds = Component.translatable(BoardText.K + "finds_short", dev.frosthaven.ranchercompanion.adventure.Tuning.finds(q, qv.supply() != null));
        g.drawString(font, finds, x + 13, y, Art.THREAD, false);
        if (Art.in(mx, my, x, y - 2, RW - 8, 11))
            s.tip = List.of(Component.translatable(BoardText.K + "finds", dev.frosthaven.ranchercompanion.adventure.Tuning.finds(q, qv.supply() != null)),
                Component.translatable(BoardText.K + "finds.tip").withStyle(ChatFormatting.GRAY));
    }

    /** why Send cannot go now, or null */
    Component sendWhy() {
        if (!s.data.member()) return Component.translatable(BoardText.K + "guild_only");
        if (s.members().isEmpty()) return Component.translatable(BoardText.K + "send.pick");
        return null;
    }

    private void button(GuiGraphics g, Font font, int x, PartyView p, int mx, int my) {
        int y = s.top + BTN_Y;
        boolean hover = Art.in(mx, my, x, y, BTN_W, Art.BTN_H);
        if (p != null) {
            Art.button(g, HatcheryScreen.SPR, font, x, y, BTN_W, hover ? Art.Btn.DANGER : Art.Btn.NORMAL, Component.translatable("screen.rancher_companion.recall"));
            if (hover) s.tip = List.of(Component.translatable("screen.rancher_companion.recall"), Component.translatable(BoardText.K + "recall.tip").withStyle(ChatFormatting.GRAY));
            return;
        }
        Component why = sendWhy();
        boolean locked = !s.data.member();
        Art.button(g, HatcheryScreen.SPR, font, x, y, BTN_W, why != null ? Art.Btn.DISABLED : hover ? Art.Btn.HOVER : Art.Btn.NORMAL,
            Component.translatable(BoardText.K + "send"));
        if (locked) BoardIcons.lock(g, x + 6, y + 4, 0xFFE0B860);
        if (hover) s.tip = why != null ? List.of(why) : List.of(Component.translatable(BoardText.K + "send"), Component.translatable(BoardText.K + "send.tip").withStyle(ChatFormatting.GRAY));
    }

    boolean click(double mx, double my) {
        int x = s.left + RX + 4, y = s.top + BTN_Y;
        if (!Art.in(mx, my, x, y, BTN_W, Art.BTN_H)) return false;
        if (s.shownParty() != null) { s.askRecall(); return true; }
        if (s.quest() != null && sendWhy() == null) { s.send(); return true; }
        return true;
    }

    int[] spot(String what) {
        int x = s.left + RX + 4;
        if (what.equals("send") || what.equals("recall")) return new int[]{x + BTN_W / 2, s.top + BTN_Y + 8};
        if (what.equals("tier")) return new int[]{x + 20, s.top + INFO_Y + INFO + 4};
        if (what.equals("time")) return new int[]{x + 20, s.top + INFO_Y + 4};
        if (what.equals("risk")) return new int[]{x + 20, s.top + INFO_Y + 4 * INFO + 4};
        if (what.equals("finds")) return new int[]{x + 20, s.top + INFO_Y + 5 * INFO + 4};
        if (what.startsWith("reward")) {
            int i = Integer.parseInt(what.substring(6));
            return new int[]{x + (i % COLS) * CELL + 8, s.top + GRID_Y + (i / COLS) * CELL + 8};
        }
        return null;
    }
}
