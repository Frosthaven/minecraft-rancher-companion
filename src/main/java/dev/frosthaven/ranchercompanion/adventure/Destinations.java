package dev.frosthaven.ranchercompanion.adventure;

import dev.frosthaven.ranchercompanion.adventure.loot.StructureLoot;
import dev.frosthaven.ranchercompanion.life.Places;
import dev.frosthaven.ranchercompanion.look.Astral;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructureSet;

/**
 * The places a dimension's quests can go (spec, "Drekki Adventure Board": quest list), from the live world generator:
 * every structure its structure sets really place (in a biome the dimension can make) that has loot, and every biome.
 * Each destination takes its tier from {@link Danger}; biomes near the hatchery (sampled from the biome source's climate,
 * no chunk loaded) make a quest near: a short journey.
 * Rebuilt after a datapack reload.
 */
public final class Destinations {
    private Destinations() {}

    /** vanilla structures built in code with real danger but no chest: destinations all the same (biome and bonus loot) */
    static final Set<String> KEEP = Set.of("minecraft:monument");

    /** structure words for a destination underground: its node is Deep */
    static final List<String> UNDERGROUND = List.of("mineshaft", "stronghold", "ancient_city", "trial_chambers", "dungeon", "catacomb");

    /** a dimension's places: its destinations and its biomes by id */
    public record World(List<RouteGen.Destination> structures, List<RouteGen.Destination> biomes, Map<String, Holder<Biome>> biomeHolders) {}

    private static final Map<ResourceKey<Level>, World> WORLDS = new ConcurrentHashMap<>();
    private static final Map<String, List<String>> NEAR = new ConcurrentHashMap<>();
    private static final Map<String, RouteGen.Place> PLACES = new ConcurrentHashMap<>();

    public static void invalidate() { WORLDS.clear(); PLACES.clear(); Danger.invalidate(); }

    public static World of(ServerLevel level) { return WORLDS.computeIfAbsent(level.dimension(), k -> build(level)); }

    /** a structure a quest may go to: placed by the dimension's structure sets in a biome it can make, not disabled by a
     *  rule, with loot (its own, a rule's) or kept by {@link #KEEP} or a rule's include */
    public record Candidate(String id, Structure structure, List<Holder<Biome>> biomes) {}

    /** a structure may be a destination: not MineColonies', not disabled by a rule, with loot (its own, a rule's) or kept
     *  by {@link #KEEP} or a rule's include */
    public static boolean eligible(net.minecraft.server.MinecraftServer s, ResourceLocation id) {
        if (id.getNamespace().equals("minecolonies")) return false;
        boolean disabled = false, include = KEEP.contains(id.toString()), extra = false;
        for (AdventureRules.Rule r : AdventureRules.all()) {
            if (!r.namesStructure(id)) continue;
            disabled |= r.disabled; include |= r.include; extra |= !r.tables.isEmpty() || !r.items.isEmpty();
        }
        return !disabled && (include || extra || !StructureLoot.of(s, id).tables().isEmpty());
    }

    public static List<Candidate> candidates(ServerLevel level) {
        Set<Holder<Biome>> possible = level.getChunkSource().getGenerator().getBiomeSource().possibleBiomes();
        List<Candidate> out = new ArrayList<>();
        Set<ResourceLocation> seen = new LinkedHashSet<>();
        var reg = level.registryAccess().registryOrThrow(Registries.STRUCTURE);
        for (Holder<StructureSet> set : level.getChunkSource().getGeneratorState().possibleStructureSets())
            for (StructureSet.StructureSelectionEntry en : set.value().structures()) {
                ResourceLocation id = reg.getKey(en.structure().value());
                if (id == null || !seen.add(id) || id.getNamespace().equals("minecolonies")) continue;
                Structure st = en.structure().value();
                List<Holder<Biome>> in = new ArrayList<>();
                for (Holder<Biome> b : st.biomes()) if (possible.contains(b)) in.add(b);
                if (in.isEmpty()) continue;
                if (!eligible(level.getServer(), id)) continue;
                out.add(new Candidate(id.toString(), st, List.copyOf(in)));
            }
        return out;
    }

    private static World build(ServerLevel level) {
        Set<Holder<Biome>> possible = level.getChunkSource().getGenerator().getBiomeSource().possibleBiomes();
        Map<String, Holder<Biome>> biomes = new HashMap<>();
        for (Holder<Biome> b : possible) b.unwrapKey().ifPresent(k -> biomes.put(k.location().toString(), b));
        var s = level.getServer();
        List<RouteGen.Destination> structures = new ArrayList<>();
        for (Candidate c : candidates(level)) {
            ResourceLocation id = ResourceLocation.parse(c.id());
            Set<Hazard> add = EnumSet.noneOf(Hazard.class), remove = EnumSet.noneOf(Hazard.class);
            for (AdventureRules.Rule r : AdventureRules.all()) if (r.namesStructure(id)) { add.addAll(r.add); remove.addAll(r.remove); }
            List<String> in = new ArrayList<>();
            for (Holder<Biome> b : c.biomes()) b.unwrapKey().ifPresent(k -> in.add(k.location().toString()));
            structures.add(new RouteGen.Destination(c.id(), in, Danger.structureTier(s, c.id()), HazardRules.structure(c.id()), add, remove));
        }
        List<RouteGen.Destination> plain = new ArrayList<>();
        for (var e : biomes.entrySet()) {
            boolean disabled = false;
            Set<Hazard> add = EnumSet.noneOf(Hazard.class), remove = EnumSet.noneOf(Hazard.class);
            for (AdventureRules.Rule r : AdventureRules.all()) {
                if (!r.covers(null, e.getValue())) continue;
                disabled |= r.disabled; add.addAll(r.add); remove.addAll(r.remove);
            }
            if (!disabled) plain.add(new RouteGen.Destination(null, List.of(e.getKey()), Danger.biomeTier(s, e.getKey()), Set.of(), add, remove));
        }
        structures.sort(java.util.Comparator.comparing(RouteGen.Destination::structure));
        plain.sort(java.util.Comparator.comparing(d -> d.biomes().get(0)));
        return new World(List.copyOf(structures), List.copyOf(plain), Map.copyOf(biomes));
    }

    /** the biomes around a hatchery (up to 1536 blocks, sampled at the surface's climate), by id; cached per position */
    public static List<String> near(ServerLevel level, BlockPos at) {
        String key = level.dimension().location() + "|" + at.asLong();
        return NEAR.computeIfAbsent(key, k -> {
            var source = level.getChunkSource().getGenerator().getBiomeSource();
            var sampler = level.getChunkSource().randomState().sampler();
            Set<String> out = new LinkedHashSet<>();
            int y = level.dimension() == Level.OVERWORLD ? 64 : at.getY();
            for (int ring = 0; ring <= 12; ring++) {
                int r = ring * 128, n = ring == 0 ? 1 : 8 + ring * 2;
                for (int i = 0; i < n; i++) {
                    double a = 2 * Math.PI * i / n;
                    int x = at.getX() + (int) (Math.cos(a) * r), z = at.getZ() + (int) (Math.sin(a) * r);
                    source.getNoiseBiome(x >> 2, y >> 2, z >> 2, sampler).unwrapKey().ifPresent(b -> out.add(b.location().toString()));
                }
            }
            return List.copyOf(out);
        });
    }

    /** a biome as a route sees it: astral place, land hazards and its mobs' hazards */
    public static RouteGen.Place place(ServerLevel level, String biome) {
        return PLACES.computeIfAbsent(level.dimension().location() + "|" + biome, k -> {
            Holder<Biome> b = of(level).biomeHolders().get(biome);
            if (b == null) return new RouteGen.Place(biome, Route.SURFACE, Set.of(), Set.of());
            Set<String> tags = new java.util.HashSet<>();
            b.tags().forEach(t -> tags.add(t.location().toString()));
            String dim = level.dimension().location().toString();
            var facts = new HazardRules.Facts(tags, Places.category(b), dim, null, mobs(b, MobCategory.MONSTER));
            String cat = Places.category(b);
            int fixed = Places.fixedAstral(level);
            int astral = fixed != Astral.DORMANT ? fixed : cat.equals("cave") ? Astral.DEEP : Route.SURFACE;
            return new RouteGen.Place(biome, astral, HazardRules.land(facts), HazardRules.mobs(facts.mobs()));
        });
    }

    /** the mob ids a biome spawns in a category */
    public static List<String> mobs(Holder<Biome> b, MobCategory c) {
        List<String> out = new ArrayList<>();
        for (var s : b.value().getMobSettings().getMobs(c).unwrap()) out.add(EntityType.getKey(s.type).toString());
        return out;
    }

    /** the destination node's astral place: Deep for a structure underground */
    static int destinationAstral(String structure, int fallback) {
        if (structure == null) return fallback;
        for (String w : UNDERGROUND) if (structure.contains(w)) return Astral.DEEP;
        return fallback;
    }
}
