package dev.frosthaven.ranchercompanion.adventure;

import dev.frosthaven.ranchercompanion.DrekkiConfig;
import dev.frosthaven.ranchercompanion.adventure.Route.Node;
import dev.frosthaven.ranchercompanion.adventure.Route.Quest;
import java.util.ArrayList;
import java.util.List;
import java.util.SplittableRandom;
import java.util.UUID;
import net.minecraft.core.GlobalPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;

/**
 * A board's quests of the day (spec, "Drekki Adventure Board": quest list): {@code quests_per_day} quests (5 by default,
 * one per slot of tiers 1, 1, 2, 2, 3) from a seed of the world seed, the owner, the hatchery and the Minecraft day, so
 * every board of that owner and hatchery shows the same list and a restart changes nothing. A slot takes a destination
 * of its tier (Danger), near the hatchery three times in four when one is; else the closest tier that has one. The
 * slots prefer different destinations (a repeat only when nothing else fits). A taken
 * quest leaves the list until the next day. Forced quests (the debug command) come after, slots 100 and up.
 */
public final class QuestGen {
    private QuestGen() {}

    public static final int FORCED = 100;
    /** of four picks, this many go to a near destination when the tier has one */
    static final int NEAR_PICKS = 3;

    public static long day(MinecraftServer s) { return Math.floorDiv(s.overworld().getDayTime(), 24000L); }

    static long minutes(double m) { return Math.round(m * 60 * 20); }

    /** the journey's ticks (there and back) */
    public static long travel(int tier, boolean near) {
        return minutes(near ? DrekkiConfig.TRAVEL_NEAR_MINUTES.get() : DrekkiConfig.TRAVEL_FAR_MINUTES[Tuning.tierIndex(tier)].get());
    }

    /** the site's ticks */
    public static long site(int tier) { return minutes(DrekkiConfig.SITE_MINUTES[Tuning.tierIndex(tier)].get()); }

    /** a quest's whole base time */
    public static long ticks(int tier, boolean near) { return travel(tier, near) + site(tier); }

    static long seed(MinecraftServer s, UUID owner, GlobalPos h, long day, int slot) {
        long x = s.overworld().getSeed();
        x = x * 31 + owner.getMostSignificantBits(); x = x * 31 + owner.getLeastSignificantBits();
        x = x * 31 + h.dimension().location().hashCode(); x = x * 31 + h.pos().asLong();
        x = x * 31 + day; x = x * 31 + slot;
        return new SplittableRandom(x).nextLong();
    }

    /** the routes of one slot of the day (Route.ROUTES, the same destination), or null when the dimension has nowhere to go.
     *  The day's slots prefer different destinations: each slot leaves out those of the slots before it, and takes a
     *  repeat only when its tier and the tiers next to it have nothing else */
    public static List<Quest> make(MinecraftServer s, UUID owner, GlobalPos h, long day, int slot) {
        ServerLevel level = s.getLevel(h.dimension());
        if (level == null) return null;
        Destinations.World w = Destinations.of(level);
        List<String> near = Destinations.near(level, h.pos());
        java.util.Set<String> used = new java.util.HashSet<>();
        Choice c = null;
        for (int k = 0; k <= slot; k++) {
            c = choose(s, owner, h, day, k, w, near, used);
            if (c != null) used.add(key(c.d()));
        }
        if (c == null) return null;
        SplittableRandom r = c.r();
        RouteGen.Destination d = c.d();
        List<String> in = new ArrayList<>(d.biomes());
        in.retainAll(near);
        boolean close = !in.isEmpty();
        if (!close) in = d.biomes();
        return build(level, slot, d.tier(), d, in.get(r.nextInt(in.size())), near, close, r);
    }

    /** a destination's identity: its structure, else its biome */
    public static String key(RouteGen.Destination d) { return d.structure() != null ? d.structure() : "biome:" + d.biomes().get(0); }

    /** a quest's destination identity (key of its destination) */
    public static String key(Quest q) { return q.structure() != null ? q.structure() : "biome:" + q.biome(); }

    private record Choice(RouteGen.Destination d, SplittableRandom r) {}

    /** one slot's destination, leaving out the used ones while any other fits; its seed's random goes on to the routes */
    private static Choice choose(MinecraftServer s, UUID owner, GlobalPos h, long day, int slot, Destinations.World w, List<String> near, java.util.Set<String> used) {
        int want = RouteGen.DAY_TIERS[slot % RouteGen.DAY_TIERS.length];
        for (java.util.Set<String> skip : List.of(used, java.util.Set.<String>of())) {
            SplittableRandom r = new SplittableRandom(seed(s, owner, h, day, slot));
            boolean structure = r.nextInt(10) < 7;
            RouteGen.Destination d = null;
            for (int step = 0; d == null && step < 3; step++)
                for (int tier : step == 0 ? new int[]{want} : new int[]{want - step, want + step}) {
                    if (d == null) d = pick(structure ? w.structures() : w.biomes(), tier, near, skip, r);
                    if (d == null) d = pick(structure ? w.biomes() : w.structures(), tier, near, skip, r);
                }
            if (d != null) return new Choice(d, r);
        }
        return null;
    }

    private static RouteGen.Destination pick(List<RouteGen.Destination> from, int tier, List<String> near, java.util.Set<String> skip, SplittableRandom r) {
        List<RouteGen.Destination> all = new ArrayList<>(), close = new ArrayList<>();
        for (RouteGen.Destination d : from) if (d.tier() == tier && !skip.contains(key(d))) {
            all.add(d);
            if (d.biomes().stream().anyMatch(near::contains)) close.add(d);
        }
        if (all.isEmpty()) return null;
        List<RouteGen.Destination> l = !close.isEmpty() && r.nextInt(4) < NEAR_PICKS ? close : all;
        return l.get(r.nextInt(l.size()));
    }

    /** a quest's routes to this destination (RouteGen.routes, from one seed of r), the destination's astral set by its place */
    static List<Quest> build(ServerLevel level, int slot, int tier, RouteGen.Destination d, String biome, List<String> near, boolean close, SplittableRandom r) {
        List<Quest> routes = RouteGen.routes(slot, tier, d, biome, b -> Destinations.place(level, b), near, level.dimension().location().toString(),
            travel(tier, close), site(tier), close, r.nextLong());
        List<Quest> out = new ArrayList<>();
        for (Quest q : routes) {
            Node last = q.last();
            int astral = Destinations.destinationAstral(d.structure(), last.astral());
            if (astral == last.astral()) { out.add(q); continue; }
            List<Node> nodes = new ArrayList<>(q.nodes());
            nodes.set(nodes.size() - 1, new Node(last.type(), last.biome(), astral, last.hazards()));
            out.add(new Quest(q.slot(), q.dimension(), q.structure(), q.biome(), q.tier(), List.copyOf(nodes), q.ticks(), q.legs(), q.travel(), q.near(), q.route()));
        }
        return List.copyOf(out);
    }

    /** a forced quest's routes to this structure (or biome); tier 0 takes the destination's own. Null when the dimension has no such place */
    public static List<Quest> forced(MinecraftServer s, GlobalPos h, String target, int tier, int slot, long seed) {
        ServerLevel level = s.getLevel(h.dimension());
        if (level == null) return null;
        Destinations.World w = Destinations.of(level);
        SplittableRandom r = new SplittableRandom(seed);
        List<String> near = Destinations.near(level, h.pos());
        List<RouteGen.Destination> all = new ArrayList<>(w.structures());
        all.addAll(w.biomes());
        for (RouteGen.Destination d : all) {
            if (d.structure() != null ? !d.structure().equals(target) : !d.biomes().get(0).equals(target)) continue;
            List<String> in = new ArrayList<>(d.biomes());
            in.retainAll(near);
            boolean close = !in.isEmpty();
            if (!close) in = d.biomes();
            return build(level, slot, tier > 0 ? tier : d.tier(), d, in.get(r.nextInt(in.size())), near, close, r);
        }
        return null;
    }

    /** the day's quests not yet taken, then the forced ones, each as its routes (by route index); a new day clears the
     *  taken list */
    public static List<List<Quest>> available(MinecraftServer s, AdventureData.Book b) {
        long day = day(s);
        AdventureData data = AdventureData.get(s);
        if (b.day != day) { b.day = day; b.taken.clear(); data.setDirty(); }
        List<List<Quest>> out = new ArrayList<>();
        for (int i = 0; i < DrekkiConfig.QUESTS_PER_DAY.get(); i++) {
            if (b.taken.contains(i)) continue;
            List<Quest> q = make(s, b.owner, b.hatchery, day, i);
            if (q != null) out.add(q);
        }
        out.addAll(grouped(b.forced));
        return out;
    }

    /** quests by slot, in first-seen order, each slot's routes by route index (the forced list keeps one entry per route) */
    public static List<List<Quest>> grouped(List<Quest> quests) {
        java.util.Map<Integer, List<Quest>> by = new java.util.LinkedHashMap<>();
        for (Quest q : quests) by.computeIfAbsent(q.slot(), k -> new ArrayList<>()).add(q);
        List<List<Quest>> out = new ArrayList<>();
        for (List<Quest> l : by.values()) { l.sort(java.util.Comparator.comparingInt(Quest::route)); out.add(List.copyOf(l)); }
        return out;
    }

    /** the routes of one slot among these quests, or null */
    public static List<Quest> slot(List<List<Quest>> quests, int slot) {
        for (List<Quest> l : quests) if (l.get(0).slot() == slot) return l;
        return null;
    }

    /** a colony board's supply quest: its routes and its reward */
    public record Offer(List<Quest> routes, ColonyBoards.Supply supply) {
        public Quest quest() { return routes.get(0); }
    }

    /**
     * A colony board's two supply quests of the day not yet taken: the rewards from the colony's needs now, each sent to a
     * village near the hatchery (else another near destination, else any village or biome) with the normal route, tier
     * by the reward's worth.
     */
    public static List<Offer> supplies(MinecraftServer s, AdventureData.Book b, ColonyBoards.Colony c) {
        available(s, b);  /* a new day clears the taken list */
        ServerLevel level = s.getLevel(b.hatchery.dimension());
        if (level == null) return List.of();
        List<ColonyBoards.Supply> offers = ColonyBoards.offers(c, ColonyBoards.hook.needs(s, c));
        Destinations.World w = Destinations.of(level);
        List<String> near = Destinations.near(level, b.hatchery.pos());
        List<Offer> out = new ArrayList<>();
        for (int k = 0; k < offers.size() && k < ColonyBoards.COUNT; k++) {
            int slot = ColonyBoards.SLOT + k;
            if (b.taken.contains(slot)) continue;
            SplittableRandom r = new SplittableRandom(seed(s, b.owner, b.hatchery, b.day, slot));
            RouteGen.Destination d = supplyStop(w, near, r);
            if (d == null) continue;
            List<String> in = new ArrayList<>(d.biomes());
            in.retainAll(near);
            boolean close = !in.isEmpty();
            if (!close) in = d.biomes();
            ColonyBoards.Supply sup = offers.get(k);
            out.add(new Offer(build(level, slot, sup.tier(), d, in.get(r.nextInt(in.size())), near, close, r), sup));
        }
        return out;
    }

    /** a supply run's stop: a near village, a near biome, any village, any biome */
    static RouteGen.Destination supplyStop(Destinations.World w, List<String> near, SplittableRandom r) {
        List<RouteGen.Destination> villages = w.structures().stream().filter(d -> d.structure().contains("village")).toList();
        List<List<RouteGen.Destination>> tries = List.of(
            villages.stream().filter(d -> d.biomes().stream().anyMatch(near::contains)).toList(),
            w.biomes().stream().filter(d -> near.contains(d.biomes().get(0))).toList(), villages, w.biomes());
        for (List<RouteGen.Destination> l : tries) if (!l.isEmpty()) return l.get(r.nextInt(l.size()));
        return null;
    }

    /** a structure's or biome's shown name: its translation when a mod has one, else words from its id */
    public static Component name(String id, boolean structure) {
        ResourceLocation rl = ResourceLocation.tryParse(id);
        if (rl == null) return Component.literal(id);
        String key = (structure ? "structure." : "biome.") + rl.getNamespace() + "." + rl.getPath().replace('/', '.');
        return Component.translatableWithFallback(key, words(rl.getPath()));
    }

    static String words(String path) {
        String last = path.substring(path.lastIndexOf('/') + 1);
        StringBuilder b = new StringBuilder();
        for (String w : last.split("_")) if (!w.isEmpty()) b.append(b.isEmpty() ? "" : " ").append(Character.toUpperCase(w.charAt(0))).append(w.substring(1));
        return b.toString();
    }
}
