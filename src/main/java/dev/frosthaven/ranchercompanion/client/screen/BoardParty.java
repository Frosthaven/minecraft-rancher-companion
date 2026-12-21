package dev.frosthaven.ranchercompanion.client.screen;

import static dev.frosthaven.ranchercompanion.client.screen.BoardScreen.CX;

import dev.frosthaven.ranchercompanion.adventure.BoardData.DrekkiView;
import dev.frosthaven.ranchercompanion.adventure.BoardData.PartyView;
import dev.frosthaven.ranchercompanion.adventure.Risk;
import dev.frosthaven.ranchercompanion.adventure.Route.Member;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;

/**
 * The party row under the stop list (spec, "Drekki Adventure Board": the board screen): four slots, each a member's
 * mini model with its name and one health bar beside it. Before a send the bar ends in red where the picked route is
 * expected to take it (the loss under it, "KO" when it would be knocked out). The mini model is the mod's standard drekki
 * target: its hover the drekki's name and "Click to view", a click the shared details popup (DrekkiInfo). Before a send a
 * click on an empty slot, or on a filled slot's name, opens the picker for the slot. On a party out the bar is its health
 * now, with the knock-out and broken barding marks on the slot.
 */
final class BoardParty {
    static final int PARTY_Y = 206, SLOT = 22, STEP = 62, BAR_X = 25, BAR_W = 33;

    private final BoardScreen s;

    BoardParty(BoardScreen s) { this.s = s; }

    int slotX(int i) { return s.left + CX + 4 + i * STEP; }

    void render(GuiGraphics g, Font font, PartyView p, int mx, int my) {
        int y = s.top + PARTY_Y;
        Risk.Report risk = p == null ? s.risk() : null;
        int mi = 0;  /* the risk's member index: the filled slots in order */
        for (int i = 0; i < 4; i++) {
            int sx = slotX(i);
            boolean hover = Art.in(mx, my, sx, y, SLOT, SLOT);
            DrekkiView dv = member(p, i);
            g.fill(sx, y, sx + SLOT, y + SLOT, Art.SUNK);
            g.renderOutline(sx, y, SLOT, SLOT, hover && (dv != null ? BoardText.viewable(dv) : p == null) ? Art.GLOW : Art.EDGE);
            Member m = null;
            float health = 0;
            boolean ko = false, broke = false;
            if (p != null) {
                if (i < p.members().size()) {
                    m = p.members().get(i);
                    health = Math.max(0, p.revealed().health()[i]);
                    ko = p.revealed().knockedOut()[i];
                    broke = p.revealed().broke()[i];
                }
            } else if (s.party[i] != null) {
                DrekkiView d = s.drekki(s.party[i]);
                if (d != null) { m = d.member(); health = m.health(); }
            }
            if (m == null) {
                if (p == null) {
                    BoardIcons.plus(g, sx + 8, y + 8, hover ? Art.GLOW : Art.DIM);
                    if (hover) s.tip = List.of(Component.translatable(BoardText.K + "slot_empty"), Component.translatable(BoardText.K + "slot_empty.tip").withStyle(ChatFormatting.GRAY));
                }
                continue;
            }
            int k = p != null ? i : mi++;
            s.model(g, "slot" + i, s.drekki(m.id()), sx + 1, y + 1, SLOT - 2, SLOT - 2, 11, false);
            boolean change = p == null && Art.in(mx, my, sx + SLOT, y, STEP - SLOT - 4, 10);
            Art.nameFit(g, font, Component.literal(m.name()), sx + BAR_X, y + 1, BAR_W + 3, change ? Art.GLOW : Art.THREAD);
            if (change) s.tip = List.of(BoardText.name(dv, m), Component.translatable(BoardText.K + "slot_change").withStyle(ChatFormatting.GRAY));
            int bx = sx + BAR_X, by = y + 11;
            float max = Math.max(1, m.maxHealth());
            if (risk != null && k < risk.nodes().get(0).left().length) expected(g, font, risk, k, m, bx, by, max, mx, my);
            else BoardText.healthBar(g, bx, by, BAR_W, 4, health / max);
            g.pose().pushPose();
            g.pose().translate(0, 0, 400);  /* over the mini model */
            if (ko) { g.fill(sx + 1, y + 1, sx + SLOT - 1, y + SLOT - 1, 0x66300808); BoardIcons.cross(g, sx + SLOT - 7, y + 1, Art.WARN); }
            if (broke) BoardIcons.plate(g, sx + 1, y + 1, true);
            g.pose().popPose();
            if (p != null && Art.in(mx, my, bx, by - 1, BAR_W, 6))
                s.tip = List.of(Component.translatable(BoardText.K + "member_health", m.name(), Math.round(health), Math.round(m.maxHealth())));
            if (hover) {
                List<Component> t = new ArrayList<>(BoardText.member(dv, m, health, broke));
                if (ko) t.add(1, Component.translatable(BoardText.K + "knocked_out").withStyle(ChatFormatting.RED));
                if (broke) t.add(1, Component.translatable(BoardText.K + "barding_lost").withStyle(ChatFormatting.RED));
                s.tip = t;
            }
        }
    }

    /** the bar before a send: the health it ends the route with in its color, the expected loss in red after it, the
     *  loss under the bar ("KO" when it is expected to be knocked out) */
    private void expected(GuiGraphics g, Font font, Risk.Report risk, int k, Member m, int bx, int by, float max, int mx, int my) {
        float start = m.health(), end = Math.max(0, risk.nodes().get(risk.nodes().size() - 1).left()[k]), loss = Math.max(0, start - end);
        boolean ko = risk.knockedOut()[k];
        g.fill(bx, by, bx + BAR_W, by + 4, Art.SUNK);
        int ew = Math.round(BAR_W * end / max), sw = Math.round(BAR_W * start / max);
        if (ew > 0) g.fill(bx, by, bx + ew, by + 4, BoardText.healthColor(end / max));
        if (sw > ew) g.fill(bx + ew, by, bx + sw, by + 4, 0xFFB03030);
        Component under = ko ? Component.translatable(BoardText.K + "ko") : Component.literal("-" + Math.round(loss));
        Art.small(g, font, under, bx, by + 6, BAR_W, ko || loss > start / 2 ? Art.WARN : Art.DIM);
        if (!Art.in(mx, my, bx, by - 1, BAR_W, 13)) return;
        List<Component> t = new ArrayList<>();
        t.add(Component.translatable(BoardText.K + "expected_member", m.name(), Math.round(loss), Math.round(end)));
        if (ko) t.add(Component.translatable(BoardText.K + "expected_ko").withStyle(ChatFormatting.RED));
        t.add(Component.translatable(BoardText.K + "expected.tip").withStyle(ChatFormatting.GRAY));
        s.tip = t;
    }

    /** slot i's drekki as the board knows it (its look for the model and the details), or null */
    private DrekkiView member(PartyView p, int i) {
        if (p != null) return i < p.members().size() ? s.drekki(p.members().get(i).id()) : null;
        return s.party[i] != null ? s.drekki(s.party[i]) : null;
    }

    /** the mini model opens the details; before a send an empty slot or a filled slot's name opens the picker */
    boolean click(double mx, double my) {
        PartyView p = s.shownParty();
        if (p == null && s.quest() == null) return false;
        int y = s.top + PARTY_Y;
        for (int i = 0; i < 4; i++) {
            int sx = slotX(i);
            DrekkiView d = member(p, i);
            if (Art.in(mx, my, sx, y, SLOT, SLOT) && d != null && s.details(d)) return true;
            if (p == null && Art.in(mx, my, sx, y, d != null ? STEP - 4 : SLOT, SLOT) && (d == null || !Art.in(mx, my, sx, y, SLOT, SLOT))) {
                s.picker = new BoardPicker(s, i); HatcheryScreen.click(); return true;
            }
        }
        return false;
    }

    /** "slot<i>" a party slot (its mini model), "name<i>" its name, "bar<i>" its bar, "change<i>" where a click opens its picker */
    int[] spot(String what) {
        try {
            if (what.startsWith("slot")) return new int[]{slotX(Integer.parseInt(what.substring(4))) + SLOT / 2, s.top + PARTY_Y + SLOT / 2};
            if (what.startsWith("change")) {  /* where a click opens the picker: an empty slot's box, a filled one's name */
                int i = Integer.parseInt(what.substring(6));
                return s.party[i] == null ? spot("slot" + i) : spot("name" + i);
            }
            if (what.startsWith("name")) return new int[]{slotX(Integer.parseInt(what.substring(4))) + BAR_X + 8, s.top + PARTY_Y + 5};
            if (what.startsWith("bar")) return new int[]{slotX(Integer.parseInt(what.substring(3))) + BAR_X + BAR_W / 2, s.top + PARTY_Y + 13};
        } catch (RuntimeException ignored) {}
        return null;
    }
}
