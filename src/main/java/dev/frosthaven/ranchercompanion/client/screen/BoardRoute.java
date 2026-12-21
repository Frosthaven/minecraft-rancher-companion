package dev.frosthaven.ranchercompanion.client.screen;

import static dev.frosthaven.ranchercompanion.client.screen.BoardScreen.CW;
import static dev.frosthaven.ranchercompanion.client.screen.BoardScreen.CX;

import dev.frosthaven.ranchercompanion.adventure.BoardData.DrekkiView;
import dev.frosthaven.ranchercompanion.adventure.BoardData.PartyView;
import dev.frosthaven.ranchercompanion.adventure.BoardData.QuestView;
import dev.frosthaven.ranchercompanion.adventure.Hazard;
import dev.frosthaven.ranchercompanion.adventure.Risk;
import dev.frosthaven.ranchercompanion.adventure.Route;
import dev.frosthaven.ranchercompanion.adventure.Route.Member;
import dev.frosthaven.ranchercompanion.adventure.Route.Node;
import dev.frosthaven.ranchercompanion.adventure.Route.Quest;
import dev.frosthaven.ranchercompanion.adventure.Route.Step;
import dev.frosthaven.ranchercompanion.adventure.Tuning;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;

/**
 * The board's middle column: the route as a path of nodes, one row each (its type, its hazards, its astral place, then
 * the expected damage against the party's health, or on a party out the events of each revealed node), and the party
 * row of four slots under it. Before a send the hazards a member counters and the astral places where a member is at
 * home light up as the party changes (Risk, the server's own formulas). On a party out the current node carries a
 * pointer, cleared nodes a tick, and each slot its member's health now.
 */
final class BoardRoute {
    static final int TITLE_Y = 25, NODE_Y = 38, NODE = 14, PARTY_Y = 164, SLOT = 22, SLOT_STEP = 32;
    /** a node row's parts, from the column's left */
    static final int TYPE_X = 11, HAZ_X = 24, HAZ_STEP = 12, HAZARDS = 4, EYE_X = 74, MORE_X = 86, BAR_W = 50;

    private final BoardScreen s;

    BoardRoute(BoardScreen s) { this.s = s; }

    private Quest shownQuest() {
        PartyView p = s.shownParty();
        if (p != null) return p.quest();
        QuestView q = s.quest();
        return q == null ? null : q.quest();
    }

    void render(GuiGraphics g, int mx, int my) {
        Font font = Minecraft.getInstance().font;
        Quest q = shownQuest();
        int x = s.left + CX;
        if (q == null) return;
        PartyView p = s.shownParty();
        Component name = p != null ? p.name() : s.quest().name();
        if (Art.nameCut(g, font, name, x + 4, s.top + TITLE_Y, CW - 8, Art.THREAD) && Art.in(mx, my, x + 4, s.top + TITLE_Y - 1, CW - 8, 10)) s.tip = List.of(name);
        Risk.Report risk = p == null ? s.risk() : null;
        int shown = p == null ? -1 : p.revealed().steps().size();
        List<Node> nodes = q.nodes();
        int top = s.top + NODE_Y;
        /* the path: a dotted line down the type icons' column */
        for (int y = top + 6; y < top + (nodes.size() - 1) * NODE + 6; y += 2) g.fill(x + TYPE_X + 4, y, x + TYPE_X + 6, y + 1, 0xFF5D4A62);
        for (int k = 0; k < nodes.size(); k++) {
            int y = top + k * NODE;
            Step step = p != null && k < shown ? p.revealed().steps().get(k) : null;
            boolean future = p != null && step == null;
            node(g, font, q, nodes.get(k), k, x, y, risk, step, future, p, mx, my);
            if (p != null && k == shown && !failed(p)) {  /* where the party is now */
                g.fill(x + 1, y - 1, x + CW - 1, y + NODE - 2, 0x227FF0DC);
                BoardIcons.here(g, x + 3, y + 2, Art.GLOW);
                if (Art.in(mx, my, x + 1, y, 8, NODE - 1)) s.tip = List.of(Component.translatable(BoardText.K + "party_here"));
            }
        }
        party(g, font, x, mx, my, p);
    }

    static boolean failed(PartyView p) {
        for (Step st : p.revealed().steps()) if (!st.cleared()) return true;
        return false;
    }

    private void node(GuiGraphics g, Font font, Quest q, Node n, int k, int x, int y, Risk.Report risk, Step step, boolean future, PartyView p, int mx, int my) {
        if (step != null && step.cleared()) BoardIcons.tick(g, x + 2, y + 3, Art.ON);
        if (step != null && !step.cleared()) BoardIcons.back(g, x + 2, y + 3, Art.WARN);
        var icon = BoardIcons.node(n.type(), q);
        if (icon == null) BoardIcons.sign(g, x + TYPE_X, y + 1); else BoardIcons.item(g, icon, x + TYPE_X, y, 10);
        if (Art.in(mx, my, x + TYPE_X, y, 10, 11)) {
            List<Component> t = new ArrayList<>();
            t.add(Component.translatable("adventure.rancher_companion.node." + n.type().name().toLowerCase(java.util.Locale.ROOT)));
            t.add(BoardText.biome(n.biome()).copy().withStyle(ChatFormatting.GRAY));
            if (step != null) t.add(Component.translatable(BoardText.K + (step.cleared() ? "cleared" : "not_cleared")).withStyle(step.cleared() ? ChatFormatting.GREEN : ChatFormatting.RED));
            s.tip = t;
        }
        Risk.NodeRisk r = risk == null ? null : risk.nodes().get(k);
        List<Member> party = p != null ? p.members() : s.members();
        for (int i = 0; i < n.hazards().size() && i < HAZARDS; i++) hazard(g, n.hazards().get(i), r == null ? null : r.threats().get(i), step, party, x + HAZ_X + i * HAZ_STEP, y, mx, my);
        /* the astral place: by the step's own time once revealed, by the risk's for a preview, else by the time now */
        int astral = step != null ? step.astral() : r != null ? r.astral() : Tuning.astralAt(n, s.data.dayTime() + s.age);
        boolean[] home = step != null ? step.home() : r != null ? r.home() : new boolean[0];
        boolean anyHome = false;
        for (boolean h : home) anyHome |= h;
        int ex = x + EYE_X, ey = y + 2;
        if (anyHome) { g.fill(ex - 2, ey - 2, ex + 11, ey + 9, 0x557FF0DC); g.renderOutline(ex - 2, ey - 2, 13, 11, Art.GLOW); }
        if (astral != dev.frosthaven.ranchercompanion.look.Astral.DORMANT) Art.eye(g, ex, ey, astral, 0);
        if (Art.in(mx, my, ex - 2, ey - 2, 13, 11)) {
            List<Component> t = new ArrayList<>();
            t.add(Component.translatable(BoardText.K + "astral", BoardText.astral(astral)));
            t.add(anyHome ? Component.translatable(BoardText.K + "at_home", BoardText.names(party, home)).withStyle(ChatFormatting.GREEN)
                : Component.translatable(BoardText.K + "astral.tip").withStyle(ChatFormatting.GRAY));
            s.tip = t;
        }
        if (future) g.fill(x + TYPE_X - 1, y - 1, x + CW - 2, y + NODE - 2, 0x88170E1B);  /* not reached yet: dimmed */
        if (step != null) events(g, step, party, x + MORE_X, y, mx, my);
        else if (r != null) bar(g, r, x + MORE_X, y, mx, my);
    }

    /** a hazard: its picture; before a send a green frame and tick when a member counters it, a red frame when none
     *  does; on a party out the revealed node's counter */
    private void hazard(GuiGraphics g, Hazard h, Risk.Threat threat, Step step, List<Member> party, int hx, int y, int mx, int my) {
        Route.Event counter = null;
        if (step != null) for (Route.Event e : step.events()) if (e.kind() == Route.Kind.COUNTERED && e.hazard() == h) counter = e;
        boolean shown = threat != null || step != null;
        boolean ok = threat != null ? threat.countered() : counter != null;
        if (shown) {
            g.fill(hx - 1, y - 1, hx + 11, y + 11, ok ? 0x556AA83E : 0x44E07A6A);
            g.renderOutline(hx - 1, y - 1, 12, 12, ok ? Art.ON : 0xFF8E3A44);
        }
        BoardIcons.item(g, BoardIcons.hazard(h), hx, y, 10);
        if (!Art.in(mx, my, hx - 1, y - 1, 12, 12)) return;
        List<Component> t = new ArrayList<>();
        t.add(BoardText.hazard(h));
        int who = threat != null ? threat.member() : counter != null ? counter.member() : -1;
        String trait = threat != null ? threat.trait() : counter != null ? counter.trait() : null;
        if (who >= 0 && who < party.size())
            t.add(Component.translatable(BoardText.K + "countered", party.get(who).name(), BoardText.trait(trait)).withStyle(ChatFormatting.GREEN));
        else if (shown) t.add(Component.translatable(BoardText.K + "not_countered").withStyle(ChatFormatting.RED));
        t.add(BoardText.counters(h));
        s.tip = t;
    }

    /** the expected health of the party after this node, against its health at the start: what is left in its color,
     *  this node's loss in red after it */
    private void bar(GuiGraphics g, Risk.NodeRisk r, int bx, int y, int mx, int my) {
        List<Member> party = s.members();
        float max = 0, left = 0, loss = 0;
        for (int i = 0; i < party.size(); i++) { max += party.get(i).health(); left += r.left()[i]; loss += r.loss()[i]; }
        if (max <= 0) return;
        int by = y + 3, w = BAR_W;
        g.fill(bx, by, bx + w, by + 5, Art.SUNK);
        int lw = Math.round(w * left / max), dw = Math.round(w * loss / max);
        if (lw > 0) g.fill(bx, by, bx + lw, by + 5, BoardText.healthColor(left / max));
        if (dw > 0) g.fill(bx + lw, by, Math.min(bx + w, bx + lw + dw), by + 5, 0xFFB03030);
        if (!Art.in(mx, my, bx - 1, y, w + 2, NODE - 2)) return;
        List<Component> t = new ArrayList<>();
        t.add(Component.translatable(BoardText.K + "expected", Math.round(loss), Math.round(left), Math.round(max)));
        for (int i = 0; i < party.size(); i++)
            t.add(Component.translatable(BoardText.K + "expected_member", party.get(i).name(), Math.round(r.loss()[i]), Math.round(r.left()[i]))
                .withStyle(r.left()[i] <= 0 ? ChatFormatting.RED : ChatFormatting.GRAY));
        t.add(Component.translatable(BoardText.K + "expected.tip").withStyle(ChatFormatting.DARK_GRAY));
        s.tip = t;
    }

    /** a revealed node's events as small icons: at home, a counter, tired, barding saved or broken, knocked out, turned back */
    private void events(GuiGraphics g, Step step, List<Member> party, int ex, int y, int mx, int my) {
        int i = 0;
        boolean[] home = new boolean[party.size()];
        boolean anyHome = false;
        for (Route.Event e : step.events()) if (e.kind() == Route.Kind.HOME_GROUND && e.member() >= 0 && e.member() < home.length) { home[e.member()] = true; anyHome = true; }
        if (anyHome) {  /* one house for every member at home there */
            Art.house(g, ex, y + 1, 0xFFE0B860);
            if (Art.in(mx, my, ex - 1, y, 11, 11)) s.tip = List.of(Component.translatable(BoardText.K + "event.home_ground", BoardText.names(party, home)).withStyle(ChatFormatting.GREEN));
            i++;
        }
        for (Route.Event e : step.events()) {
            if (e.kind() == Route.Kind.HOME_GROUND) continue;
            int x = ex + i * 10;
            if (x > s.left + CX + CW - 10) break;
            switch (e.kind()) {
                case COUNTERED -> BoardIcons.tick(g, x, y + 3, Art.ON);
                case TIRED, EXHAUSTED -> BoardIcons.tired(g, x, y + 3, e.kind() == Route.Kind.TIRED ? Art.DIM : 0xFFE0A84A);
                case BARDING_SAVED -> BoardIcons.plate(g, x, y + 3, false);
                case BARDING_BROKE -> BoardIcons.plate(g, x, y + 3, true);
                case KNOCKED_OUT -> BoardIcons.cross(g, x, y + 3, Art.WARN);
                case FAILED -> BoardIcons.back(g, x, y + 3, Art.WARN);
                default -> {}
            }
            if (Art.in(mx, my, x - 1, y + 1, 9, 10)) s.tip = eventTip(e, party);
            i++;
        }
    }

    static List<Component> eventTip(Route.Event e, List<Member> party) {
        String who = e.member() >= 0 && e.member() < party.size() ? party.get(e.member()).name() : "";
        String k = BoardText.K + "event." + e.kind().name().toLowerCase(java.util.Locale.ROOT);
        return switch (e.kind()) {
            case COUNTERED -> List.of(Component.translatable(k, BoardText.hazard(e.hazard())).withStyle(ChatFormatting.GREEN),
                Component.translatable(BoardText.K + "countered", who, BoardText.trait(e.trait())).withStyle(ChatFormatting.GRAY));
            case FAILED -> List.of(Component.translatable(k).withStyle(ChatFormatting.RED));
            default -> List.of(Component.translatable(k, who));
        };
    }

    /** the party row: four slots, each a member's mini model with its health under it; an empty one a plus. Before a send a
     *  click opens the picker for that slot */
    private void party(GuiGraphics g, Font font, int x, int mx, int my, PartyView p) {
        int y = s.top + PARTY_Y;
        Art.small(g, font, Component.translatable(BoardText.K + (p != null ? "party_out" : "party")), x + 4, y - 9, CW - 8, Art.DIM);
        for (int i = 0; i < 4; i++) {
            int sx = x + 8 + i * SLOT_STEP;
            boolean hover = Art.in(mx, my, sx, y, SLOT, SLOT);
            g.fill(sx, y, sx + SLOT, y + SLOT, Art.SUNK);
            g.renderOutline(sx, y, SLOT, SLOT, hover && p == null ? Art.GLOW : Art.EDGE);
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
                if (p == null) BoardIcons.plus(g, sx + 8, y + 8, hover ? Art.GLOW : Art.DIM);
                if (hover && p == null) s.tip = List.of(Component.translatable(BoardText.K + "slot_empty"), Component.translatable(BoardText.K + "slot_empty.tip").withStyle(ChatFormatting.GRAY));
                continue;
            }
            s.model(g, "slot" + i, s.drekki(m.id()), sx + 1, y + 1, SLOT - 2, SLOT - 2, 11, false);
            BoardText.healthBar(g, sx, y + SLOT + 2, SLOT, 2, m.maxHealth() <= 0 ? 0 : health / m.maxHealth());
            g.pose().pushPose();
            g.pose().translate(0, 0, 400);  /* over the mini model */
            if (ko) { g.fill(sx + 1, y + 1, sx + SLOT - 1, y + SLOT - 1, 0x66300808); BoardIcons.cross(g, sx + SLOT - 7, y + 1, Art.WARN); }
            if (broke) BoardIcons.plate(g, sx + 1, y + 1, true);
            g.pose().popPose();
            if (hover) {
                List<Component> t = new ArrayList<>(BoardText.member(m, health, broke));
                if (ko) t.add(1, Component.translatable(BoardText.K + "knocked_out").withStyle(ChatFormatting.RED));
                if (broke) t.add(1, Component.translatable(BoardText.K + "barding_lost").withStyle(ChatFormatting.RED));
                if (p == null) t.add(Component.translatable(BoardText.K + "slot_change").withStyle(ChatFormatting.DARK_GRAY));
                s.tip = t;
            }
        }
    }

    boolean click(double mx, double my) {
        if (s.shownParty() != null || s.quest() == null) return false;
        int x = s.left + BoardScreen.CX, y = s.top + PARTY_Y;
        for (int i = 0; i < 4; i++)
            if (Art.in(mx, my, x + 8 + i * SLOT_STEP, y, SLOT, SLOT)) { s.picker = new BoardPicker(s, i); HatcheryScreen.click(); return true; }
        return false;
    }

    int[] spot(String what) {
        int x = s.left + CX, top = s.top + NODE_Y;
        try {
            if (what.startsWith("slot")) return new int[]{x + 8 + Integer.parseInt(what.substring(4)) * SLOT_STEP + SLOT / 2, s.top + PARTY_Y + SLOT / 2};
            if (what.startsWith("hazard")) {
                String[] ij = what.substring(6).split("_");
                return new int[]{x + HAZ_X + Integer.parseInt(ij[1]) * HAZ_STEP + 5, top + Integer.parseInt(ij[0]) * NODE + 5};
            }
            if (what.startsWith("astral")) return new int[]{x + EYE_X + 4, top + Integer.parseInt(what.substring(6)) * NODE + 5};
            if (what.startsWith("bar")) return new int[]{x + MORE_X + 20, top + Integer.parseInt(what.substring(3)) * NODE + 5};
            if (what.startsWith("event")) {
                String[] ij = what.substring(5).split("_");
                return new int[]{x + MORE_X + Integer.parseInt(ij[1]) * 10 + 3, top + Integer.parseInt(ij[0]) * NODE + 6};
            }
            if (what.startsWith("node")) return new int[]{x + TYPE_X + 5, top + Integer.parseInt(what.substring(4)) * NODE + 5};
        } catch (RuntimeException ignored) {}
        return null;
    }
}
