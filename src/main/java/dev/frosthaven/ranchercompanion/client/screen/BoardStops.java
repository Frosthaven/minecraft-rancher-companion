package dev.frosthaven.ranchercompanion.client.screen;

import dev.frosthaven.ranchercompanion.adventure.Hazard;
import dev.frosthaven.ranchercompanion.adventure.QuestGen;
import dev.frosthaven.ranchercompanion.adventure.Risk;
import dev.frosthaven.ranchercompanion.adventure.Route;
import dev.frosthaven.ranchercompanion.adventure.Route.Member;
import dev.frosthaven.ranchercompanion.adventure.Route.Node;
import dev.frosthaven.ranchercompanion.adventure.Route.NodeType;
import dev.frosthaven.ranchercompanion.adventure.Route.Quest;
import dev.frosthaven.ranchercompanion.adventure.Route.Step;
import dev.frosthaven.ranchercompanion.adventure.AdventureMail;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.world.item.ItemStack;

/**
 * The words of a route's stops (spec, "Drekki Adventure Board": the board screen): each stop's short name for the
 * numbered list ("Creepers", "Gathering", "Lava, Cobwebs", the destination's place), the route's name and the hover of a
 * stop: its kind and land, its astral ground, then each hazard by name with who counters it or that nobody does, and on
 * a party out what happened there. Lines, never paragraphs.
 */
final class BoardStops {
    private BoardStops() {}

    static final String K = BoardText.K + "stop.";

    /** a route's name: Short cut, Safe road, Foraging trail */
    static Component route(int r) { return Component.translatable(AdventureMail.routeKey(r)); }

    static Component routeTip(int r) { return Component.translatable(AdventureMail.routeKey(r) + ".tip"); }

    /** a stop's short name */
    static Component name(Quest q, Node n) {
        return switch (n.type()) {
            case DESTINATION -> QuestGen.name(q.structure() != null ? q.structure() : q.biome(), q.structure() != null);
            case FIGHT -> {
                List<Component> foes = new ArrayList<>();
                for (Hazard h : n.hazards()) if (BoardChain.foe(h)) foes.add(BoardText.hazard(h));
                yield foes.isEmpty() ? Component.translatable(K + "fight") : join(foes);
            }
            case HAZARD -> {
                List<Component> hz = new ArrayList<>();
                for (Hazard h : n.hazards()) hz.add(BoardText.hazard(h));
                yield hz.isEmpty() ? Component.translatable(K + "hazard") : join(hz);
            }
            case GATHER -> Component.translatable(K + "gather");
            case TRAVEL -> Component.translatable(K + (n.hazards().contains(Hazard.LONG_ROAD) ? "long_road" : "travel"));
        };
    }

    static Component join(List<Component> parts) {
        MutableComponent c = Component.empty();
        for (int i = 0; i < parts.size(); i++) { if (i > 0) c.append(", "); c.append(parts.get(i)); }
        return c;
    }

    /** a stop kind's word, in its frame's color */
    static Component kind(NodeType t) {
        return Component.translatable("adventure.rancher_companion.node." + t.name().toLowerCase(Locale.ROOT)).withColor(BoardChain.color(t) & 0xFFFFFF);
    }

    /** how a stop's hazards stand: countered by the party (risk or the revealed step), open, or not known yet */
    static BoardChain.Badge badge(Node n, Risk.NodeRisk r, Step step) {
        if (n.hazards().isEmpty()) return BoardChain.Badge.NONE;
        if (r == null && step == null) return BoardChain.Badge.NEUTRAL;
        for (Hazard h : n.hazards()) if (counter(h, r, step) < 0) return BoardChain.Badge.OPEN;
        return BoardChain.Badge.COUNTERED;
    }

    /** the member who counters a hazard on this stop (by the risk before a send, by the revealed step after), or -1 */
    static int counter(Hazard h, Risk.NodeRisk r, Step step) {
        if (step != null) { for (Route.Event e : step.events()) if (e.kind() == Route.Kind.COUNTERED && e.hazard() == h) return e.member(); return -1; }
        if (r != null) for (Risk.Threat t : r.threats()) if (t.hazard() == h) return t.member();
        return -1;
    }

    static String trait(Hazard h, Risk.NodeRisk r, Step step) {
        if (step != null) { for (Route.Event e : step.events()) if (e.kind() == Route.Kind.COUNTERED && e.hazard() == h) return e.trait(); return null; }
        if (r != null) for (Risk.Threat t : r.threats()) if (t.hazard() == h) return t.trait();
        return null;
    }

    /**
     * A stop's hover: number and name, kind and land, astral ground (who is at home there), each hazard with its counter
     * or the traits that would counter it; on a party out what happened there and what it found.
     */
    static List<Component> tip(Quest q, int k, List<Member> party, Risk.NodeRisk r, Step step, int astral, boolean[] home, List<ItemStack> found, boolean reached) {
        Node n = q.nodes().get(k);
        List<Component> t = new ArrayList<>();
        t.add(Component.literal((k + 1) + " ").append(name(q, n)));
        t.add(Component.empty().append(kind(n.type())).append(Component.literal("  ")).append(BoardText.biome(n.biome()).copy().withStyle(ChatFormatting.GRAY)));
        if (astral != dev.frosthaven.ranchercompanion.look.Astral.DORMANT) {
            String who = BoardText.names(party, home);
            t.add(who.isEmpty() ? Component.translatable(BoardText.K + "astral", BoardText.astral(astral)).withStyle(ChatFormatting.GRAY)
                : Component.translatable(BoardText.K + "astral", BoardText.astral(astral)).append(Component.literal("  "))
                    .append(Component.translatable(BoardText.K + "at_home", who).withStyle(ChatFormatting.GREEN)));
        }
        for (Hazard h : n.hazards()) {
            int who = counter(h, r, step);
            MutableComponent line = Component.literal("- ").withStyle(ChatFormatting.DARK_GRAY).append(BoardText.hazard(h).copy().withStyle(ChatFormatting.WHITE)).append(": ");
            if (who >= 0 && who < party.size())
                line.append(Component.translatable(BoardText.K + "countered", party.get(who).name(), BoardText.trait(trait(h, r, step))).withStyle(ChatFormatting.GREEN));
            else if (r != null || step != null) line.append(Component.translatable(BoardText.K + "open").withStyle(ChatFormatting.RED))
                .append(Component.literal("  ")).append(BoardText.counters(h));
            else line.append(BoardText.counters(h));
            t.add(line);
        }
        if (n.hazards().isEmpty()) t.add(Component.translatable(K + "no_hazards").withStyle(ChatFormatting.GRAY));
        if (step != null) {
            t.add(Component.translatable(BoardText.K + (step.cleared() ? "cleared" : "not_cleared")).withStyle(step.cleared() ? ChatFormatting.GREEN : ChatFormatting.RED));
            for (int i = 0; i < party.size() && i < step.damage().length; i++)
                if (step.damage()[i] > 0.5f) t.add(Component.translatable(K + "lost", party.get(i).name(), Math.round(step.damage()[i])).withStyle(ChatFormatting.GRAY));
            for (Route.Event e : step.events())
                if (e.kind() != Route.Kind.COUNTERED && e.kind() != Route.Kind.HOME_GROUND && e.kind() != Route.Kind.FAILED) t.add(BoardRoute.eventTip(e, party).get(0));
            if (!found.isEmpty()) {
                List<Component> items = new ArrayList<>();
                for (ItemStack it : found) items.add(Component.literal(it.getCount() + " ").append(it.getHoverName()));
                t.add(Component.translatable(K + "found", join(items)).withStyle(ChatFormatting.GOLD));
            }
        } else if (!reached) t.add(Component.translatable(K + "ahead").withStyle(ChatFormatting.DARK_GRAY));
        return t;
    }
}
