package dev.frosthaven.ranchercompanion.adventure.loot;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.mojang.serialization.JsonOps;
import dev.frosthaven.ranchercompanion.RancherCompanion;
import dev.frosthaven.ranchercompanion.adventure.AdventureRules;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.storage.loot.LootTable;

/**
 * Loot tables an adventure may roll (spec, "Drekki Adventure Board": loot). A table is read in its codec's JSON form;
 * an entry or pool that uses a loot function or condition needing the world (a structure search for a map, a location
 * check that can load a chunk) is dropped, and a table whose own functions do so is not used at all. The deny set of
 * those types is kept here, and datapack rules extend it ({@code deny_loot_types}). The cleaned table is decoded back and
 * cached until the next reload. Every table id is checked against the server's loot tables; a missing one is skipped
 * and logged once.
 */
public final class LootSafety {
    private LootSafety() {}

    /** function and condition types never rolled (they search or load the world) */
    public static final Set<String> DENIED_TYPES = Set.of("minecraft:exploration_map", "minecraft:location_check",
        "haven_backports:exploration_map", "haven_backports:filtered", "haven_backports:discard",
        "irons_spellbooks:set_furled_map", "ars_additions:exploration_scroll");

    private static final Map<ResourceLocation, Optional<LootTable>> SAFE = new HashMap<>();
    private static final Map<ResourceLocation, Optional<JsonObject>> JSON = new HashMap<>();
    private static final Set<String> LOGGED = new HashSet<>();

    public static synchronized void clear() { SAFE.clear(); JSON.clear(); }

    static Set<String> denied() {
        Set<String> d = new HashSet<>(DENIED_TYPES);
        for (AdventureRules.Rule r : AdventureRules.all()) d.addAll(r.denyTypes);
        return d;
    }

    /** a table the server has */
    public static boolean exists(MinecraftServer s, ResourceLocation id) { return s.reloadableRegistries().getKeys(Registries.LOOT_TABLE).contains(id); }

    /** once per id and reason */
    public static void logOnce(String what, Object id, String why) {
        if (LOGGED.add(what + id)) RancherCompanion.LOG.warn("[adventure] {} {}: {}", what, id, why);
    }

    /** the table, cleaned of what needs the world, or empty (missing, or unusable as a whole) */
    public static synchronized Optional<LootTable> table(MinecraftServer s, ResourceLocation id) {
        return SAFE.computeIfAbsent(id, k -> {
            Optional<JsonObject> j = json(s, k);
            if (j.isEmpty()) return Optional.empty();
            var ops = s.reloadableRegistries().get().createSerializationContext(JsonOps.INSTANCE);
            var r = LootTable.DIRECT_CODEC.parse(ops, j.get());
            if (r.error().isPresent()) { logOnce("table", k, "the cleaned table does not decode: " + r.error().get().message()); return Optional.empty(); }
            return r.result();
        });
    }

    /** the cleaned JSON form (the preview walks it), or empty */
    public static synchronized Optional<JsonObject> json(MinecraftServer s, ResourceLocation id) {
        Optional<JsonObject> hit = JSON.get(id);
        if (hit != null) return hit;
        JSON.put(id, Optional.empty());  /* a table that names itself stops here */
        Optional<JsonObject> out = Optional.empty();
        if (!exists(s, id)) logOnce("table", id, "not in this game's loot tables, skipped");
        else {
            LootTable t = s.reloadableRegistries().getLootTable(ResourceKey.create(Registries.LOOT_TABLE, id));
            var ops = s.reloadableRegistries().get().createSerializationContext(JsonOps.INSTANCE);
            var enc = LootTable.DIRECT_CODEC.encodeStart(ops, t);
            if (enc.result().isPresent() && enc.result().get().isJsonObject()) {
                JsonObject o = enc.result().get().getAsJsonObject().deepCopy();
                Set<String> deny = denied();
                if (uses(o.get("functions"), deny)) logOnce("table", id, "its own functions need the world, not rolled");
                else { clean(s, o, deny); out = Optional.of(o); }
            } else logOnce("table", id, "cannot be read in its JSON form");
        }
        JSON.put(id, out);
        return out;
    }

    /** the type ids anywhere under this element, as values of "function" or "condition" */
    static boolean uses(JsonElement e, Set<String> deny) {
        if (e == null || e.isJsonNull()) return false;
        if (e.isJsonArray()) { for (JsonElement x : e.getAsJsonArray()) if (uses(x, deny)) return true; return false; }
        if (!e.isJsonObject()) return false;
        for (var en : e.getAsJsonObject().entrySet()) {
            if ((en.getKey().equals("function") || en.getKey().equals("condition")) && en.getValue().isJsonPrimitive()
                && deny.contains(norm(en.getValue().getAsString()))) return true;
            if (uses(en.getValue(), deny)) return true;
        }
        return false;
    }

    private static String norm(String id) { return id.contains(":") ? id : "minecraft:" + id; }

    private static void clean(MinecraftServer s, JsonObject table, Set<String> deny) {
        if (!table.has("pools")) return;
        JsonArray kept = new JsonArray();
        for (JsonElement p : table.getAsJsonArray("pools")) {
            JsonObject pool = p.getAsJsonObject();
            if (uses(pool.get("conditions"), deny) || uses(pool.get("functions"), deny)) continue;
            JsonArray entries = cleanEntries(s, pool.getAsJsonArray("entries"), deny);
            if (entries.isEmpty()) continue;
            pool.add("entries", entries);
            kept.add(pool);
        }
        table.add("pools", kept);
    }

    private static JsonArray cleanEntries(MinecraftServer s, JsonArray entries, Set<String> deny) {
        JsonArray out = new JsonArray();
        if (entries == null) return out;
        for (JsonElement el : entries) {
            JsonObject e = el.getAsJsonObject();
            if (e.has("children")) {
                if (uses(e.get("conditions"), deny) || uses(e.get("functions"), deny)) continue;
                JsonArray ch = cleanEntries(s, e.getAsJsonArray("children"), deny);
                if (ch.isEmpty()) continue;
                e.add("children", ch);
                out.add(e);
                continue;
            }
            if (uses(e, deny)) continue;
            String type = e.has("type") ? norm(e.get("type").getAsString()) : "";
            if (type.equals("minecraft:loot_table") && e.has("value")) {
                JsonElement v = e.get("value");
                if (v.isJsonPrimitive() && json(s, ResourceLocation.parse(v.getAsString())).isEmpty()) continue;  /* a nested table that cannot be rolled */
                if (v.isJsonObject()) { clean(s, v.getAsJsonObject(), deny); }
            }
            out.add(e);
        }
        return out;
    }

    /** every loot table id among these, kept in order without the missing ones */
    public static List<ResourceLocation> present(MinecraftServer s, List<ResourceLocation> ids) {
        return ids.stream().filter(id -> { if (exists(s, id)) return true; logOnce("table", id, "not in this game's loot tables, skipped"); return false; }).toList();
    }
}
