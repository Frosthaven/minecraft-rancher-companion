package dev.frosthaven.ranchercompanion.adventure;

import java.util.Collection;
import java.util.EnumSet;
import java.util.Set;

/**
 * Which hazards a place holds (spec, "Drekki Adventure Board": hazards), from plain facts: the biome's tags and the
 * mod's biome category (life/Places), the dimension, the structure's id and the mobs that spawn there. Ids are matched
 * by their path, so modded biomes, structures and mobs that follow the usual names count too. Datapack rules can add or
 * remove hazards per destination on top (AdventureRules). Pure.
 */
public final class HazardRules {
    private HazardRules() {}

    /** the facts of one place */
    public record Facts(Set<String> tags, String category, String dimension, String structure, Collection<String> mobs) {}

    private static String path(String id) { int c = id.indexOf(':'); return c < 0 ? id : id.substring(c + 1); }

    private static boolean tag(Set<String> tags, String... paths) {
        for (String t : tags) { String p = path(t); for (String want : paths) if (p.equals(want) || p.endsWith("/" + want)) return true; }
        return false;
    }

    /** the land's own hazards: the biome and the dimension */
    public static Set<Hazard> land(Facts f) {
        Set<Hazard> out = EnumSet.noneOf(Hazard.class);
        String c = f.category() == null ? "" : f.category(), dim = f.dimension() == null ? "" : path(f.dimension());
        if (c.equals("snow_ice") || tag(f.tags(), "is_snowy", "is_icy", "is_cold/overworld", "is_cold")) out.add(Hazard.COLD);
        if (c.equals("ocean") || c.equals("water_coast") || tag(f.tags(), "is_ocean", "is_deep_ocean", "is_river")) out.add(Hazard.DEEP_WATER);
        if (c.equals("cave") || tag(f.tags(), "is_cave", "is_underground")) out.add(Hazard.DARKNESS);
        if (c.equals("hills_mountains") || tag(f.tags(), "is_mountain", "is_peak", "is_mountain/peak", "is_slope")) out.add(Hazard.FALLS);
        if (c.equals("forest") || c.equals("jungle") || c.equals("taiga") || tag(f.tags(), "is_forest", "is_jungle")) out.add(Hazard.AMBUSH);
        if (dim.equals("the_nether") || c.startsWith("nether") || tag(f.tags(), "is_nether")) { out.add(Hazard.LAVA); out.add(Hazard.FIRE); }
        if (dim.equals("the_end") || c.startsWith("end") || tag(f.tags(), "is_end")) { out.add(Hazard.VOID); out.add(Hazard.FALLS); }
        return out;
    }

    /** the structure's own hazards, by the words in its id */
    public static Set<Hazard> structure(String id) {
        Set<Hazard> out = EnumSet.noneOf(Hazard.class);
        if (id == null) return out;
        String p = path(id);
        if (p.contains("mineshaft")) { out.add(Hazard.WEBS); out.add(Hazard.DARKNESS); }
        if (p.contains("stronghold") || p.contains("ancient_city") || p.contains("trial_chamber") || p.contains("dungeon") || p.contains("catacomb")) out.add(Hazard.DARKNESS);
        if (p.contains("bastion")) { out.add(Hazard.PIGLINS); out.add(Hazard.LAVA); }
        if (p.contains("fortress")) { out.add(Hazard.FIRE); out.add(Hazard.LAVA); }
        if (p.contains("end_city")) { out.add(Hazard.FALLS); out.add(Hazard.VOID); }
        if (p.contains("monument") || p.contains("shipwreck") || p.contains("ocean_ruin") || p.contains("buried_treasure")) out.add(Hazard.DEEP_WATER);
        if (p.contains("ruined_portal")) out.add(Hazard.FIRE);
        if (p.contains("igloo")) out.add(Hazard.COLD);
        if (p.contains("jungle") || p.contains("mansion") || p.contains("outpost")) out.add(Hazard.AMBUSH);
        if (p.contains("mansion")) out.add(Hazard.DARKNESS);
        return out;
    }

    /** the hazards the mobs there bring to a fight */
    public static Set<Hazard> mobs(Collection<String> mobs) {
        Set<Hazard> out = EnumSet.noneOf(Hazard.class);
        for (String m : mobs) {
            String p = path(m);
            if (p.endsWith("spider")) out.add(Hazard.WEBS);
            if (p.equals("creeper")) out.add(Hazard.CREEPERS);
            if (p.equals("hoglin") || p.equals("zoglin")) out.add(Hazard.HOGLINS);
            if (p.startsWith("piglin")) out.add(Hazard.PIGLINS);
            if (p.equals("ghast")) out.add(Hazard.GHASTS);
            if (p.equals("enderman")) out.add(Hazard.ENDERMEN);
            if (p.equals("blaze") || p.equals("magma_cube")) out.add(Hazard.FIRE);
            if (p.equals("drowned") || p.endsWith("guardian")) out.add(Hazard.DEEP_WATER);
            if (p.equals("skeleton") || p.equals("stray") || p.equals("pillager") || p.equals("bogged")) out.add(Hazard.AMBUSH);
            if (p.equals("phantom")) out.add(Hazard.DARKNESS);
        }
        return out;
    }
}
