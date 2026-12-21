package dev.frosthaven.ranchercompanion.adventure;

import dev.frosthaven.ranchercompanion.adventure.Route.Node;
import dev.frosthaven.ranchercompanion.adventure.Route.NodeType;
import dev.frosthaven.ranchercompanion.adventure.Route.Quest;
import dev.frosthaven.ranchercompanion.adventure.Route.Style;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import java.util.SplittableRandom;
import java.util.function.Function;

/**
 * Builds a quest's route from plain inputs and a seeded random (spec, "Drekki Adventure Board": quest list). The world
 * side (QuestGen) gathers the places and destinations; this decides nodes and hazards. Pure, deterministic per seed.
 */
public final class RouteGen {
    private RouteGen() {}

    /** a biome as a route sees it: its id, astral place (Route.SURFACE or an Astral index), land hazards and mob hazards */
    public record Place(String biome, int astral, Set<Hazard> land, Set<Hazard> mobs) {}

    /** a destination: a structure (or null for a plain biome quest), the biomes it may stand in, its tier (Danger), the
     *  structure's own hazards, and the hazards a datapack rule adds or removes */
    public record Destination(String structure, List<String> biomes, int tier, Set<Hazard> own, Set<Hazard> add, Set<Hazard> remove) {}

    /** the tiers of a day's five quests */
    public static final int[] DAY_TIERS = {1, 1, 2, 2, 3};

    private static <T> T pick(List<T> l, SplittableRandom r) { return l.get(r.nextInt(l.size())); }

    private static List<Hazard> some(Set<Hazard> from, int max, SplittableRandom r) {
        List<Hazard> pool = new ArrayList<>(from), out = new ArrayList<>();
        for (int i = 0; i < max && !pool.isEmpty(); i++) out.add(pool.remove(r.nextInt(pool.size())));
        return out;
    }

    /** a middle stop's type by the route's weights (Tuning.ROUTE_MIDDLE: HAZARD, FIGHT, GATHER, TRAVEL) */
    private static NodeType middle(Style style, SplittableRandom r) {
        int[] w = Tuning.ROUTE_MIDDLE[style.ordinal()];
        int x = r.nextInt(w[0] + w[1] + w[2] + w[3]);
        return x < w[0] ? NodeType.HAZARD : x < w[0] + w[1] ? NodeType.FIGHT : x < w[0] + w[1] + w[2] ? NodeType.GATHER : NodeType.TRAVEL;
    }

    /** a route's seed from the quest's: each route its own stream, the same on every side and after a restart */
    static long routeSeed(long seed, int route) { return seed ^ 0x9E3779B97F4A7C15L * (route + 1); }

    /**
     * A quest's three routes to one destination (spec, "Routes"), in Route.Style order, all from one seed: the
     * destination stop is decided once and is the same on every route, the rest by each route's style. The short cut: the
     * fewest legs and site stops, mostly fights and hazards, always one fight. The safe road: the usual legs without
     * hazard legs, few hazards, a fight only from tier 2. The foraging trail: the most site stops, at least two of them
     * gathering, whose finds roll more. Each route's time is the base time (journey and site) times its share.
     */
    public static List<Quest> routes(int slot, int tier, Destination d, String biome, Function<String, Place> places, List<String> path,
                                     String dimension, long travel, long site, boolean near, long seed) {
        Place there = places.apply(biome);
        Node dest = destination(d, there, new SplittableRandom(seed));
        List<Quest> out = new ArrayList<>();
        for (Style st : Style.values())
            out.add(route(slot, tier, d, there, places, path, dimension, travel, site, near, st, dest, new SplittableRandom(routeSeed(seed, st.ordinal()))));
        return List.copyOf(out);
    }

    /** the destination stop: the structure's own and added hazards, a mob of the biome, wounds at a structure */
    static Node destination(Destination d, Place there, SplittableRandom r) {
        List<Hazard> hz = new ArrayList<>();
        Set<Hazard> own = keep(d.own(), d);
        own.addAll(keep(d.add(), d));
        hz.addAll(some(own, 2, r));
        for (Hazard h : some(keep(there.mobs(), d), 1, r)) if (!hz.contains(h)) hz.add(h);
        if (d.structure() != null && !hz.contains(Hazard.WOUNDS) && !d.remove().contains(Hazard.WOUNDS)) hz.add(Hazard.WOUNDS);
        hz.removeIf(d.remove()::contains);
        return new Node(NodeType.DESTINATION, there.biome(), astral(there.astral(), hz, NodeType.DESTINATION, r), List.copyOf(hz));
    }

    /** one route: the journey's legs, the site's middle stops, then the shared destination stop */
    static Quest route(int slot, int tier, Destination d, Place there, Function<String, Place> places, List<String> path, String dimension,
                       long travel, long site, boolean near, Style style, Node dest, SplittableRandom r) {
        int i = Tuning.tierIndex(tier);
        boolean shortCut = style == Style.SHORT, safe = style == Style.SAFE;
        int legs = near ? Tuning.LEGS_NEAR : shortCut ? Tuning.LEGS_FAR_MIN : Tuning.LEGS_FAR_MIN + r.nextInt(Tuning.LEGS_FAR_MAX - Tuning.LEGS_FAR_MIN + 1);
        int count = style == Style.FORAGE ? Tuning.SITE_MAX[i] : Tuning.SITE_MIN[i];
        List<NodeType> types = new ArrayList<>();
        for (int k = 0; k < legs; k++) types.add(k == 0 || safe ? NodeType.TRAVEL : shortCut || r.nextBoolean() ? NodeType.HAZARD : NodeType.TRAVEL);
        for (int k = 1; k < count; k++) types.add(middle(style, r));
        List<NodeType> mid = types.subList(legs, types.size());
        if ((tier >= 2 || shortCut) && !mid.isEmpty() && !mid.contains(NodeType.FIGHT)) mid.set(mid.size() - 1, NodeType.FIGHT);
        if (style == Style.FORAGE) {  /* at least FORAGE_GATHERS gathering stops; the one fight of tier 2 and up stays */
            int fight = tier >= 2 ? mid.lastIndexOf(NodeType.FIGHT) : -1;
            for (int k = 0; k < mid.size() && mid.stream().filter(t -> t == NodeType.GATHER).count() < Tuning.FORAGE_GATHERS; k++)
                if (k != fight) mid.set(k, NodeType.GATHER);
        }
        Set<Hazard> landThere = keep(there.land(), d), mobsThere = keep(there.mobs(), d);
        int many = tier == 1 ? 1 : 2;
        List<Node> nodes = new ArrayList<>();
        for (int k = 0; k < types.size(); k++) {
            NodeType t = types.get(k);
            List<Hazard> hz = new ArrayList<>();
            Place at = there;
            if (k < legs) {
                if (!path.isEmpty()) at = places.apply(pick(path, r));
                int land = safe ? (r.nextDouble() < Tuning.SAFE_LAND ? 1 : 0) : t == NodeType.HAZARD && (tier >= 2 || shortCut) ? 2 : 1;
                hz.addAll(some(keep(at.land(), d), land, r));
                if (!near && t == NodeType.TRAVEL) hz.add(Hazard.LONG_ROAD);
            } else switch (t) {
                case TRAVEL -> { if (!safe || r.nextDouble() < Tuning.SAFE_LAND) hz.addAll(some(landThere, 1, r)); }
                case HAZARD -> {
                    Set<Hazard> both = EnumSet.noneOf(Hazard.class);
                    both.addAll(landThere);
                    both.addAll(keep(d.own(), d));
                    hz.addAll(some(both, safe ? 1 : many, r));
                }
                case FIGHT -> { hz.add(Hazard.WOUNDS); hz.addAll(some(mobsThere, safe ? 1 : many, r)); }
                case GATHER -> { if (r.nextInt(10) < 3) hz.addAll(some(landThere, 1, r)); }
                default -> {}
            }
            hz.removeIf(d.remove()::contains);
            NodeType kind = t == NodeType.HAZARD && hz.isEmpty() ? (k < legs ? NodeType.TRAVEL : NodeType.GATHER) : t;
            nodes.add(new Node(kind, at.biome(), astral(at.astral(), hz, kind, r), List.copyOf(hz)));
        }
        nodes.add(dest);
        long tr = Tuning.routeTime(travel, style), si = Tuning.routeTime(site, style);
        return new Quest(slot, dimension, d.structure(), there.biome(), tier, List.copyOf(nodes), tr + si, legs, tr, near, style.ordinal());
    }

    /**
     * A node's astral place from its terrain (life/Places' rules: below ground Deep, high up Aero, else Solar or Lunar by
     * the time it is reached): a surface place's dark node goes underground (Deep), a falls node up the heights (Aero),
     * and a middle node sometimes takes a cave or a ridge on the way, so one route mixes astrals. A fixed place (the
     * Nether, the End, a cave biome) keeps its own.
     */
    static int astral(int place, List<Hazard> hz, NodeType t, SplittableRandom r) {
        if (place != Route.SURFACE) return place;
        if (hz.contains(Hazard.DARKNESS)) return dev.frosthaven.ranchercompanion.look.Astral.DEEP;
        if (hz.contains(Hazard.FALLS)) return dev.frosthaven.ranchercompanion.look.Astral.AERO;
        if (t == NodeType.TRAVEL || t == NodeType.DESTINATION) return place;
        int x = r.nextInt(10);
        return x == 0 ? dev.frosthaven.ranchercompanion.look.Astral.DEEP : x == 1 ? dev.frosthaven.ranchercompanion.look.Astral.AERO : place;
    }

    private static Set<Hazard> keep(Set<Hazard> from, Destination d) {
        Set<Hazard> out = EnumSet.noneOf(Hazard.class);
        out.addAll(from);
        out.removeAll(d.remove());
        return out;
    }
}
