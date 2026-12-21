package dev.frosthaven.ranchercompanion.adventure;

import dev.frosthaven.ranchercompanion.adventure.Route.Node;
import dev.frosthaven.ranchercompanion.adventure.Route.NodeType;
import dev.frosthaven.ranchercompanion.adventure.Route.Quest;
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

    /** a destination: a structure (or null for a plain biome quest), the biomes it may stand in, its tier range, the
     *  structure's own hazards, and the hazards a datapack rule adds or removes */
    public record Destination(String structure, List<String> biomes, int minTier, int maxTier, Set<Hazard> own, Set<Hazard> add, Set<Hazard> remove) {
        public boolean fits(int tier) { return tier >= minTier && tier <= maxTier; }
    }

    /** the tiers of a day's five quests */
    public static final int[] DAY_TIERS = {1, 1, 2, 2, 3};

    private static <T> T pick(List<T> l, SplittableRandom r) { return l.get(r.nextInt(l.size())); }

    private static List<Hazard> some(Set<Hazard> from, int max, SplittableRandom r) {
        List<Hazard> pool = new ArrayList<>(from), out = new ArrayList<>();
        for (int i = 0; i < max && !pool.isEmpty(); i++) out.add(pool.remove(r.nextInt(pool.size())));
        return out;
    }

    private static NodeType middle(SplittableRandom r) {
        int x = r.nextInt(10);
        return x < 3 ? NodeType.HAZARD : x < 6 ? NodeType.FIGHT : x < 8 ? NodeType.GATHER : NodeType.TRAVEL;
    }

    /**
     * One quest: tier, destination, its biome, the places by biome id, biomes on the way (near ones for tier 1; may be
     * empty: the destination's biome then), the dimension, its base ticks.
     */
    public static Quest make(int slot, int tier, Destination d, String biome, Function<String, Place> places, List<String> path,
                             String dimension, long ticks, SplittableRandom r) {
        int i = Tuning.tierIndex(tier);
        int count = Tuning.NODES_MIN[i] + r.nextInt(Tuning.NODES_MAX[i] - Tuning.NODES_MIN[i] + 1);
        Place there = places.apply(biome);
        List<NodeType> types = new ArrayList<>();
        types.add(NodeType.TRAVEL);
        for (int k = 1; k < count - 1; k++) types.add(middle(r));
        if (tier >= 2 && !types.contains(NodeType.FIGHT)) types.set(types.size() - 1 > 0 ? types.size() - 1 : 0, NodeType.FIGHT);
        types.add(NodeType.DESTINATION);
        Set<Hazard> landThere = keep(there.land(), d), mobsThere = keep(there.mobs(), d);
        List<Node> nodes = new ArrayList<>();
        for (NodeType t : types) {
            List<Hazard> hz = new ArrayList<>();
            Place at = there;
            switch (t) {
                case TRAVEL -> {
                    if (!path.isEmpty()) at = places.apply(pick(path, r));
                    hz.addAll(some(t == NodeType.TRAVEL && at != there ? at.land() : landThere, 1, r));
                    if (tier >= 2) hz.add(Hazard.LONG_ROAD);
                }
                case HAZARD -> {
                    Set<Hazard> both = EnumSet.noneOf(Hazard.class);
                    both.addAll(landThere);
                    both.addAll(keep(d.own(), d));
                    hz.addAll(some(both, tier == 1 ? 1 : 2, r));
                }
                case FIGHT -> { hz.add(Hazard.WOUNDS); hz.addAll(some(mobsThere, tier == 1 ? 1 : 2, r)); }
                case GATHER -> { if (r.nextInt(10) < 3) hz.addAll(some(landThere, 1, r)); }
                case DESTINATION -> {
                    Set<Hazard> own = keep(d.own(), d);
                    own.addAll(keep(d.add(), d));
                    hz.addAll(some(own, 2, r));
                    for (Hazard h : some(mobsThere, 1, r)) if (!hz.contains(h)) hz.add(h);
                    if (d.structure() != null && !hz.contains(Hazard.WOUNDS) && !d.remove().contains(Hazard.WOUNDS)) hz.add(Hazard.WOUNDS);
                }
            }
            hz.removeIf(d.remove()::contains);
            NodeType kind = t == NodeType.HAZARD && hz.isEmpty() ? NodeType.GATHER : t;
            nodes.add(new Node(kind, at.biome(), astral(at.astral(), hz, kind, r), List.copyOf(hz)));
        }
        return new Quest(slot, dimension, d.structure(), biome, tier, List.copyOf(nodes), ticks);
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
