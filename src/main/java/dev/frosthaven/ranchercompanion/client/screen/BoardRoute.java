package dev.frosthaven.ranchercompanion.client.screen;

import static dev.frosthaven.ranchercompanion.client.screen.BoardScreen.CW;
import static dev.frosthaven.ranchercompanion.client.screen.BoardScreen.CX;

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
import net.minecraft.world.item.ItemStack;

/**
 * The board's middle column (spec, "Drekki Adventure Board": the board screen). For a quest: its three routes as rows,
 * each a left-to-right chain of framed stops (BoardChain) ending at the destination under its flag, with its time and a
 * risk mark; a click picks a row (gold frame). Under them the picked route's stops as a numbered list, each named with
 * its kind's mark and its hazards (green: countered by the party, red: open). A stop where a member is at home (its
 * astral ground) carries a small house on its frame. For a party out: its route's chain with a pointer where the party
 * is, under each passed stop what happened there, and the list right under it. The party row is BoardParty's. Every
 * explanation is a hover.
 */
final class BoardRoute {
    static final int TITLE_Y = 25, ROWS_Y = 36, ROW_H = 24, LIST_Y = 111, LINE = 10;
    /** a party out: the list starts under the results of the passed stops (no band left empty) */
    static final int RUN_LIST_Y = 94;
    /** a row's chain from the column's left; its time and risk mark from the column's right */
    static final int CHAIN_X = 6;
    /** the party out's chain: the pointer above it, results under each stop */
    static final int RUN_Y = ROWS_Y + 9;
    /** a list line's parts: the number, the kind's mark, the name; the hazard icons and the eye from the right */
    static final int MARK_X = 14, NAME_X = 25, HAZ = 9, HAZ_STEP = 11, HAZ_R = 4;

    /** the list's header line and its first stop line (screen y), lower before a send than for a party out */
    int listTop() { return s.top + (s.shownParty() != null ? RUN_LIST_Y : LIST_Y); }
    int lineTop() { return listTop() + 10; }

    private final BoardScreen s;
    final BoardParty party;

    BoardRoute(BoardScreen s) { this.s = s; this.party = new BoardParty(s); }

    void render(GuiGraphics g, int mx, int my) {
        Font font = Minecraft.getInstance().font;
        int x = s.left + CX;
        PartyView p = s.shownParty();
        QuestView qv = s.quest();
        if (p == null && qv == null) return;
        Component name = p != null ? p.name() : s.repeat(qv) > 0 ? qv.name().copy().append(" #" + s.repeat(qv)) : qv.name();
        /* at the title's right: "Choose a route", or on a party out the route it took */
        Component hint = p != null ? BoardStops.route(p.quest().route()) : Component.translatable(BoardText.K + "choose_route");
        int hintW = Art.smallWidth(font, hint) + 6;
        if (Art.nameCut(g, font, name, x + 4, s.top + TITLE_Y, CW - 8 - hintW, Art.THREAD) && Art.in(mx, my, x + 4, s.top + TITLE_Y - 1, CW - 8 - hintW, 10)) s.tip = List.of(name);
        Art.small(g, font, hint, x + CW - 4 - Art.smallWidth(font, hint), s.top + TITLE_Y + 2, hintW, p != null ? BoardChain.PICKED : Art.DIM);
        if (p != null) run(g, font, p, x, mx, my);
        else for (int r = 0; r < qv.routes().size(); r++) row(g, font, qv, r, x, mx, my);
        list(g, font, p, x, mx, my);
        party.render(g, font, p, mx, my);
    }

    // ---- a quest's routes ----

    int rowY(int r) { return s.top + ROWS_Y + r * ROW_H; }

    /** the risk mark of each route (0 low .. 2 high): for the party being built, else the routes against each other */
    int[] marks(QuestView qv) {
        List<Member> m = s.members();
        if (m.isEmpty()) return Risk.ranks(qv.routes());
        int[] out = new int[qv.routes().size()];
        for (int r = 0; r < out.length; r++) out[r] = Risk.level(s.risk(qv.route(r)), m);
        return out;
    }

    private void row(GuiGraphics g, Font font, QuestView qv, int r, int x, int mx, int my) {
        Quest q = qv.route(r);
        int y = rowY(r), w = CW - 4;
        boolean picked = r == s.route(), hover = Art.in(mx, my, x + 2, y, w, ROW_H - 1);
        if (picked) { g.fill(x + 2, y, x + 2 + w, y + ROW_H - 1, 0x33F2C94C); g.renderOutline(x + 2, y, w, ROW_H - 1, BoardChain.PICKED); g.renderOutline(x + 3, y + 1, w - 2, ROW_H - 3, 0x66F2C94C); }
        else if (hover) g.fill(x + 2, y, x + 2 + w, y + ROW_H - 1, Art.HOVER);
        Risk.Report risk = s.members().isEmpty() ? null : s.risk(q);
        chain(g, q, x + CHAIN_X, y + 2, risk, null, -1, mx, my, s.members());
        /* right-aligned after the chain: the route's name, under it the time and the risk mark */
        int ix = x + CHAIN_X + q.nodes().size() * BoardChain.STEP, right = x + CW - 6;
        Component name = BoardStops.route(r);
        Art.smallCut(g, font, name, right - Math.min(right - ix, Art.smallWidth(font, name)), y + 3, right - ix, picked ? BoardChain.PICKED : Art.DIM);
        Component time = BoardText.time(risk != null ? risk.ticks() : q.ticks());
        g.drawString(font, time, right - 20 - font.width(time), y + 12, picked ? Art.THREAD : Art.DIM, false);
        int mark = marks(qv)[r];
        riskPips(g, right - 17, y + 14, mark);
        if (Art.in(mx, my, ix, y, right - ix + 4, ROW_H - 1)) s.tip = rowTip(qv, r, risk, mark);
    }

    /** three pips: as many lit as the risk (one low, three high), green, gold or red; 17 x 5 */
    static void riskPips(GuiGraphics g, int x, int y, int mark) {
        int c = mark <= 0 ? Art.ON : mark == 1 ? 0xFFE0A84A : Art.WARN;
        for (int i = 0; i < 3; i++) {
            int px = x + i * 6;
            g.fill(px, y, px + 5, y + 5, i <= mark ? c : 0xFF3A2A40);
            g.renderOutline(px, y, 5, 5, 0xFF0E0810);
        }
    }

    static final String[] RISK = {"risk.low", "risk.some", "risk.high"};

    List<Component> rowTip(QuestView qv, int r, Risk.Report risk, int mark) {
        Quest q = qv.route(r);
        List<Component> t = new ArrayList<>();
        t.add(BoardStops.route(r).copy().withColor(BoardChain.PICKED & 0xFFFFFF));
        t.add(BoardStops.routeTip(r).copy().withStyle(ChatFormatting.GRAY));
        t.add(Component.translatable(BoardText.K + "duration", BoardText.time(risk != null ? risk.ticks() : q.ticks())));
        int c = (mark <= 0 ? Art.ON : mark == 1 ? 0xFFE0A84A : Art.WARN) & 0xFFFFFF;
        t.add(Component.translatable(BoardText.K + RISK[Math.max(0, Math.min(2, mark))]).withColor(c));
        t.add(Component.translatable(BoardText.K + (risk != null ? "risk.party" : "risk.compare")).withStyle(ChatFormatting.GRAY));
        if (risk != null) {
            t.add(Component.translatable(BoardText.K + "risk.need", Math.round(risk.ratio() * 100)).withColor(c));
            t.add(Component.translatable(BoardText.K + (mark >= 2 ? "risk.need.below" : "risk.need.half")).withStyle(ChatFormatting.GRAY));
        }
        t.add(Component.translatable(BoardText.K + "finds", Tuning.finds(q, qv.supply() != null)).withStyle(ChatFormatting.GOLD));
        if (r != s.route()) t.add(Component.translatable(BoardText.K + "route.pick").withStyle(ChatFormatting.DARK_GRAY));
        return t;
    }

    /**
     * One chain at x, y (the cells' top): every stop framed, arrows between, the destination's flag, each stop's hazard
     * badge (risk before a send; on a party out the revealed steps). Passed steps (party) are bright, those ahead dim.
     */
    private void chain(GuiGraphics g, Quest q, int x, int y, Risk.Report risk, PartyView p, int shown, int mx, int my, List<Member> members) {
        List<Node> nodes = q.nodes();
        for (int k = 0; k < nodes.size(); k++) {
            Node n = nodes.get(k);
            int cx = x + k * BoardChain.STEP;
            Step step = p != null && k < shown ? p.revealed().steps().get(k) : null;
            Risk.NodeRisk nr = risk == null ? null : risk.nodes().get(k);
            BoardChain.cell(g, cx, y, BoardChain.color(n.type()), BoardChain.icon(q, n));
            if (k < nodes.size() - 1) BoardChain.arrow(g, cx, y, p != null && k + 1 < shown ? Art.THREAD : Art.DIM);
            else BoardChain.flag(g, cx, y);
            BoardChain.badge(g, cx, y, BoardStops.badge(n, nr, step));
            boolean[] home = step != null ? step.home() : nr != null ? nr.home() : new boolean[0];
            boolean anyHome = false;
            for (boolean h : home) anyHome |= h;
            if (anyHome) BoardChain.home(g, cx, y, step != null ? step.astral() : nr.astral());
            if (p != null && k >= shown) BoardChain.dim(g, cx, y);
            if (Art.in(mx, my, cx, y, BoardChain.CELL, BoardChain.CELL)) s.tip = stopTip(q, k, members, nr, step, p, shown);
        }
    }

    List<Component> stopTip(Quest q, int k, List<Member> members, Risk.NodeRisk nr, Step step, PartyView p, int shown) {
        Node n = q.nodes().get(k);
        int astral = step != null ? step.astral() : nr != null ? nr.astral() : Tuning.astralAt(n, s.data.dayTime() + s.age);
        boolean[] home = step != null ? step.home() : nr != null ? nr.home() : new boolean[0];
        return BoardStops.tip(q, k, members, nr, step, astral, home, p == null ? List.of() : p.found(k), p == null || k < shown);
    }

    // ---- a party out ----

    private void run(GuiGraphics g, Font font, PartyView p, int x, int mx, int my) {
        Quest q = p.quest();
        int shown = p.revealed().steps().size(), y = s.top + RUN_Y, cx0 = x + CHAIN_X;
        chain(g, q, cx0, y, null, p, shown, mx, my, p.members());
        boolean failed = failed(p);
        if (shown < q.nodes().size() && !failed) {  /* where the party is now */
            int hx = cx0 + shown * BoardChain.STEP;
            g.pose().pushPose();
            g.pose().translate(0, 0, 260);
            g.renderOutline(hx - 1, y - 1, BoardChain.CELL + 2, BoardChain.CELL + 2, Art.GLOW);
            BoardChain.here(g, hx, y, Art.GLOW);
            g.pose().popPose();
            if (Art.in(mx, my, hx, y - 7, BoardChain.CELL, 7)) s.tip = List.of(Component.translatable(BoardText.K + "party_here"));
        }
        for (int k = 0; k < shown; k++) result(g, font, p, k, cx0 + k * BoardChain.STEP, y + BoardChain.CELL + 2, mx, my);
    }

    static boolean failed(PartyView p) {
        for (Step st : p.revealed().steps()) if (!st.cleared()) return true;
        return false;
    }

    /** under a passed stop: the party's health lost there, then marks for a knock-out, a broken barding, finds; a stop
     *  not cleared its turned-back arrow */
    private void result(GuiGraphics g, Font font, PartyView p, int k, int x, int y, int mx, int my) {
        Step st = p.revealed().steps().get(k);
        int lost = 0;  /* the members' losses as the hover names them (each rounded) */
        for (float d : st.damage()) if (d > 0.5f) lost += Math.round(d);
        Component dmg = Component.literal(lost > 0 ? "-" + lost : "0");
        g.drawString(font, dmg, x + (BoardChain.CELL - font.width(dmg)) / 2 + 1, y, lost > 0 ? Art.WARN : Art.DIM, false);
        int ix = x, iy = y + 10;
        boolean ko = false, broke = false;
        for (Route.Event e : st.events()) { ko |= e.kind() == Route.Kind.KNOCKED_OUT; broke |= e.kind() == Route.Kind.BARDING_BROKE; }
        if (!st.cleared()) { BoardIcons.back(g, ix, iy, Art.WARN); ix += 7; }
        if (ko) { BoardIcons.cross(g, ix, iy, Art.WARN); ix += 7; }
        if (broke) { BoardIcons.plate(g, ix, iy, true); ix += 8; }
        if (!p.found(k).isEmpty() && ix <= x + BoardChain.CELL - 6) BoardIcons.sack(g, ix, iy, 0xFFE0B860);
        if (Art.in(mx, my, x, y - 1, BoardChain.CELL, 18)) s.tip = stopTip(p.quest(), k, p.members(), null, st, p, p.revealed().steps().size());
    }

    // ---- the stop list ----

    /** the route the list names: the party's, or the quest's picked one */
    Quest listed() {
        PartyView p = s.shownParty();
        if (p != null) return p.quest();
        QuestView qv = s.quest();
        return qv == null ? null : qv.route(s.route());
    }

    private void list(GuiGraphics g, Font font, PartyView p, int x, int mx, int my) {
        Quest q = listed();
        if (q == null) return;
        int shown = p == null ? -1 : p.revealed().steps().size();
        List<Member> members = p != null ? p.members() : s.members();
        Risk.Report risk = p == null && !members.isEmpty() ? s.risk(q) : null;
        Component head = Component.empty().append(BoardStops.route(q.route()).copy().withColor(BoardChain.PICKED & 0xFFFFFF))
            .append(Component.literal("   ")).append(Component.translatable(BoardText.K + "stops", q.nodes().size()).withColor(Art.DIM & 0xFFFFFF));
        g.drawString(font, head, x + 5, listTop(), Art.THREAD, false);
        if (Art.in(mx, my, x + 5, listTop() - 1, font.width(head), 10))
            s.tip = List.of(BoardStops.route(q.route()), BoardStops.routeTip(q.route()).copy().withStyle(ChatFormatting.GRAY),
                Component.translatable(BoardText.K + "stops.tip", q.legs(), q.nodes().size() - q.legs()).withStyle(ChatFormatting.GRAY));
        for (int k = 0; k < q.nodes().size(); k++) line(g, font, q, k, x, lineTop() + k * LINE, risk, p, shown, members, mx, my);
    }

    private void line(GuiGraphics g, Font font, Quest q, int k, int x, int y, Risk.Report risk, PartyView p, int shown, List<Member> members, int mx, int my) {
        Node n = q.nodes().get(k);
        Step step = p != null && k < shown ? p.revealed().steps().get(k) : null;
        boolean ahead = p != null && step == null, here = p != null && k == shown && !failed(p);
        Risk.NodeRisk nr = risk == null ? null : risk.nodes().get(k);
        if (here) g.fill(x + 2, y - 1, x + CW - 2, y + LINE - 1, 0x227FF0DC);
        else if (Art.in(mx, my, x + 2, y - 1, CW - 4, LINE)) g.fill(x + 2, y - 1, x + CW - 2, y + LINE - 1, Art.HOVER);
        Component num = Component.literal(String.valueOf(k + 1));
        g.drawString(font, num, x + 11 - font.width(num), y, ahead ? 0xFF5D4A62 : Art.DIM, false);
        int kc = BoardChain.color(n.type());
        g.fill(x + MARK_X, y + 1, x + MARK_X + 7, y + 8, ahead ? Art.dim(kc) : kc);
        g.renderOutline(x + MARK_X, y + 1, 7, 7, 0xFF0E0810);
        /* at the right: the hazards (the astral ground and who is at home there: the hover and the chain's house) */
        int hz0 = hazX(x, n);
        for (int j = 0; j < n.hazards().size(); j++) {
            Hazard h = n.hazards().get(j);
            int hx = hz0 + j * HAZ_STEP + 4;
            BoardIcons.item(g, BoardIcons.hazard(h), hx, y, HAZ);
            boolean known = nr != null || step != null;
            int c = !known ? 0xFF6A5A70 : BoardStops.counter(h, nr, step) >= 0 ? Art.ON : 0xFFD04A40;
            g.fill(hx, y + HAZ, hx + HAZ, y + HAZ + 1, c);
        }
        /* the name, then its land when there is room */
        int nameW = hz0 - (x + NAME_X);
        Component name = BoardStops.name(q, n);
        int col = ahead ? 0xFF7A6A80 : n.type() == Route.NodeType.DESTINATION ? Art.GLOW : Art.THREAD;
        Art.nameFit(g, font, name, x + NAME_X, y, nameW, col);
        int used = Math.min(font.width(name), nameW) + 6;
        if (n.type() != Route.NodeType.DESTINATION) {
            Component land = BoardText.biome(n.biome());
            if (Art.smallWidth(font, land) <= nameW - used) Art.small(g, font, land, x + NAME_X + used, y + 2, nameW - used, ahead ? 0xFF5D4A62 : 0xFF7A6A80);
        }
        if (Art.in(mx, my, x + 2, y - 1, CW - 4, LINE)) s.tip = stopTip(q, k, members, nr, step, p, shown);
    }

    /** where a line's hazard icons start (they end at the column's right edge) */
    static int hazX(int x, Node n) { return x + CW - HAZ_R - 4 - n.hazards().size() * HAZ_STEP; }

    static List<Component> eventTip(Route.Event e, List<Member> party) {
        String who = e.member() >= 0 && e.member() < party.size() ? party.get(e.member()).name() : "";
        String k = BoardText.K + "event." + e.kind().name().toLowerCase(java.util.Locale.ROOT);
        return switch (e.kind()) {
            case COUNTERED -> List.of(Component.translatable(k, BoardText.hazard(e.hazard())).withStyle(ChatFormatting.GREEN),
                Component.translatable(BoardText.K + "countered", who, BoardText.trait(e.trait())).withStyle(ChatFormatting.GRAY));
            case FAILED -> List.of(Component.translatable(k).withStyle(ChatFormatting.RED));
            case KNOCKED_OUT, BARDING_BROKE -> List.of(Component.translatable(k, who).withStyle(ChatFormatting.RED));
            default -> List.of(Component.translatable(k, who).withStyle(ChatFormatting.GRAY));
        };
    }

    // ---- input ----

    boolean click(double mx, double my) {
        QuestView qv = s.quest();
        if (s.shownParty() == null && qv != null)
            for (int r = 0; r < qv.routes().size(); r++)
                if (Art.in(mx, my, s.left + CX + 2, rowY(r), CW - 4, ROW_H - 1)) {
                    if (s.route() != r) { s.pickRoute(r); HatcheryScreen.click(); }
                    return true;
                }
        return party.click(mx, my);
    }

    /** "route<r>" a row, "risk<r>" its mark, "stop<r>_<k>" a stop of row r (a party out: its one chain, r 0),
     *  "line<k>" a list line, "hazard<k>_<j>" a hazard on it, "result<k>" under a passed stop;
     *  the party's: BoardParty.spot */
    int[] spot(String what) {
        int x = s.left + CX;
        try {
            if (what.startsWith("route")) return new int[]{x + CW / 2, rowY(Integer.parseInt(what.substring(5))) + ROW_H / 2};
            if (what.startsWith("risk")) return new int[]{x + CW - 14, rowY(Integer.parseInt(what.substring(4))) + 16};
            if (what.startsWith("stop")) {
                String[] rk = what.substring(4).split("_");
                int r = Integer.parseInt(rk[0]), k = Integer.parseInt(rk[1]);
                int y = s.shownParty() != null ? s.top + RUN_Y : rowY(r) + 2;
                return new int[]{x + CHAIN_X + k * BoardChain.STEP + BoardChain.CELL / 2, y + BoardChain.CELL / 2};
            }
            if (what.startsWith("result")) {
                int k = Integer.parseInt(what.substring(6));
                return new int[]{x + CHAIN_X + k * BoardChain.STEP + BoardChain.CELL / 2, s.top + RUN_Y + BoardChain.CELL + 6};
            }
            if (what.startsWith("line")) return new int[]{x + NAME_X + 8, lineTop() + Integer.parseInt(what.substring(4)) * LINE + 4};
            if (what.startsWith("hazard")) {
                String[] kj = what.substring(6).split("_");
                int k = Integer.parseInt(kj[0]), j = Integer.parseInt(kj[1]);
                Quest q = listed();
                if (q == null || k >= q.nodes().size() || j >= q.nodes().get(k).hazards().size()) return null;
                int hz0 = hazX(x, q.nodes().get(k));
                return new int[]{hz0 + j * HAZ_STEP + 4 + HAZ / 2, lineTop() + k * LINE + 4};
            }
        } catch (RuntimeException ignored) {}
        return party.spot(what);
    }
}
