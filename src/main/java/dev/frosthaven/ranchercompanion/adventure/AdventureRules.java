package dev.frosthaven.ranchercompanion.adventure;

import com.google.gson.Gson;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import dev.frosthaven.ranchercompanion.RancherCompanion;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.core.Holder;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimpleJsonResourceReloadListener;
import net.minecraft.util.profiling.ProfilerFiller;
import net.minecraft.world.level.biome.Biome;

/**
 * The admins' datapack rules for adventures (spec, "Drekki Adventure Board": admin config), from
 * {@code data/<namespace>/rancher_companion/adventure/*.json}, read again on {@code /reload}. A rule names its targets
 * (structure ids, biome ids, {@code #biome_tag}s, or {@code *} for every destination) and may disable them, set or cap
 * the tier, add loot tables or items with weights, deny items (ids or {@code #item_tag}s), allow items only on tier 3,
 * add or remove hazards, and extend the loot functions and conditions that are never rolled. Every rule whose target
 * matches applies; a later file wins a tier setting.
 */
public final class AdventureRules extends SimpleJsonResourceReloadListener {
    public static final String DIR = "rancher_companion/adventure";

    public record Weighted(ResourceLocation id, int count, int weight) {}

    public static final class Rule {
        public final List<String> targets = new ArrayList<>();
        public boolean disabled, include;
        public int minTier, maxTier, tierOffset;
        public final List<Weighted> tables = new ArrayList<>(), items = new ArrayList<>();
        public final List<String> deny = new ArrayList<>(), tier3 = new ArrayList<>(), denyTypes = new ArrayList<>();
        public final Set<Hazard> add = EnumSet.noneOf(Hazard.class), remove = EnumSet.noneOf(Hazard.class);

        /** this rule covers a destination: its structure (or null), its biome (as a holder, for tags) */
        public boolean covers(ResourceLocation structure, Holder<Biome> biome) {
            for (String t : targets) {
                if (t.equals("*")) return true;
                if (t.startsWith("#")) { if (biome != null && biome.tags().anyMatch(k -> k.location().toString().equals(t.substring(1)))) return true; continue; }
                if (structure != null && t.equals(structure.toString())) return true;
                if (biome != null && biome.unwrapKey().map(k -> k.location().toString().equals(t)).orElse(false)) return true;
            }
            return false;
        }

        /** a structure-only match (for the structure's own settings, wherever it stands) */
        public boolean namesStructure(ResourceLocation structure) {
            for (String t : targets) if (t.equals("*") || structure != null && t.equals(structure.toString())) return true;
            return false;
        }
    }

    private static volatile List<Rule> rules = List.of();

    public static List<Rule> all() { return rules; }

    public AdventureRules() { super(new Gson(), DIR); }

    @Override
    protected void apply(Map<ResourceLocation, JsonElement> files, ResourceManager rm, ProfilerFiller prof) {
        List<Rule> out = new ArrayList<>();
        for (var e : files.entrySet()) {
            try { out.add(parse(e.getValue().getAsJsonObject())); }
            catch (RuntimeException x) { RancherCompanion.LOG.warn("[adventure] rule {} skipped: {}", e.getKey(), x.getMessage()); }
        }
        rules = List.copyOf(out);
        dev.frosthaven.ranchercompanion.adventure.loot.StructureLoot.invalidate();
        Destinations.invalidate();
        RancherCompanion.LOG.info("[adventure] {} datapack rules loaded", out.size());
    }

    /** one rule from its JSON (tests call it too) */
    public static Rule parse(JsonObject o) {
        Rule r = new Rule();
        for (JsonElement t : arr(o, "targets")) r.targets.add(t.getAsString());
        r.disabled = o.has("disabled") && o.get("disabled").getAsBoolean();
        r.include = o.has("include") && o.get("include").getAsBoolean();
        if (o.has("tier")) r.minTier = r.maxTier = o.get("tier").getAsInt();
        if (o.has("min_tier")) r.minTier = o.get("min_tier").getAsInt();
        if (o.has("max_tier")) r.maxTier = o.get("max_tier").getAsInt();
        if (o.has("tier_offset")) r.tierOffset = o.get("tier_offset").getAsInt();
        for (JsonElement t : arr(o, "loot_tables")) {
            JsonObject j = t.isJsonObject() ? t.getAsJsonObject() : null;
            r.tables.add(new Weighted(ResourceLocation.parse(j != null ? j.get("table").getAsString() : t.getAsString()), 1, j != null && j.has("weight") ? j.get("weight").getAsInt() : 1));
        }
        for (JsonElement t : arr(o, "items")) {
            JsonObject j = t.getAsJsonObject();
            r.items.add(new Weighted(ResourceLocation.parse(j.get("item").getAsString()), j.has("count") ? j.get("count").getAsInt() : 1, j.has("weight") ? j.get("weight").getAsInt() : 1));
        }
        for (JsonElement t : arr(o, "deny")) r.deny.add(t.getAsString());
        for (JsonElement t : arr(o, "tier3_only")) r.tier3.add(t.getAsString());
        for (JsonElement t : arr(o, "deny_loot_types")) r.denyTypes.add(t.getAsString());
        for (JsonElement t : arr(o, "hazards_add")) { Hazard h = Hazard.byId(t.getAsString()); if (h != null) r.add.add(h); }
        for (JsonElement t : arr(o, "hazards_remove")) { Hazard h = Hazard.byId(t.getAsString()); if (h != null) r.remove.add(h); }
        return r;
    }

    private static JsonArray arr(JsonObject o, String k) { return o.has(k) && o.get(k).isJsonArray() ? o.getAsJsonArray(k) : new JsonArray(); }

    /** tests: rules set in place of the datapack's */
    public static void setForTest(List<Rule> r) { rules = List.copyOf(r); dev.frosthaven.ranchercompanion.adventure.loot.StructureLoot.invalidate(); Destinations.invalidate(); }

    /** every rule covering a destination */
    public static List<Rule> of(ResourceLocation structure, Holder<Biome> biome) {
        List<Rule> out = new ArrayList<>();
        for (Rule r : rules) if (r.covers(structure, biome)) out.add(r);
        return out;
    }
}
