package dev.frosthaven.ranchercompanion.adventure.loot;

import com.google.gson.JsonElement;
import com.mojang.serialization.Codec;
import com.mojang.serialization.JsonOps;
import dev.frosthaven.ranchercompanion.RancherCompanion;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Deque;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.pools.StructureTemplatePool;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureProcessorType;

/**
 * Each structure's chest loot tables (spec, "Drekki Adventure Board": structure loot), built from the live registries at
 * server start and after each reload (lazily on first use after one). The main path reads the templates a structure can
 * place: its definition's template pools, each pool's templates (raw NBT from the resource manager) and the pools their
 * jigsaw blocks name, collecting every block or entity {@code LootTable} and a vault's {@code loot_table}, plus tables
 * named by processor lists. Vanilla structures that fill their chests in code come from {@link #CODE}. A custom
 * structure type with no pools: templates named after it (HEURISTIC), else loot tables named after it (TABLE_NAME, weak).
 * Missing tables are dropped with a reason. {@code /drekki adventure lootmap} prints the result.
 */
public final class StructureLoot {
    private StructureLoot() {}

    public enum Source { TEMPLATE, CODE, HEURISTIC, TABLE_NAME, NONE }

    /** one structure's finding: where its tables came from, the usable tables, the excluded ones with their reason, the
     *  monsters its templates place or spawn (spawners, trial spawners, placed entities) and the templates it can place */
    public record Found(ResourceLocation structure, Source source, List<ResourceLocation> tables, List<String> excluded, List<String> mobs, int pieces) {}

    /** vanilla structures whose chests are filled in code (the loot probe, 2026-12-20). Monument, nether fossil and swamp
     *  hut hold no chest */
    static final Map<String, List<String>> CODE = Map.ofEntries(
        Map.entry("minecraft:mineshaft", List.of("chests/abandoned_mineshaft")),
        Map.entry("minecraft:mineshaft_mesa", List.of("chests/abandoned_mineshaft")),
        Map.entry("minecraft:desert_pyramid", List.of("chests/desert_pyramid", "archaeology/desert_pyramid")),
        Map.entry("minecraft:jungle_pyramid", List.of("chests/jungle_temple")),
        Map.entry("minecraft:stronghold", List.of("chests/stronghold_corridor", "chests/stronghold_crossing", "chests/stronghold_library")),
        Map.entry("minecraft:buried_treasure", List.of("chests/buried_treasure")),
        Map.entry("minecraft:fortress", List.of("chests/nether_bridge")),
        Map.entry("minecraft:igloo", List.of("chests/igloo_chest")),
        Map.entry("minecraft:shipwreck", List.of("chests/shipwreck_supply", "chests/shipwreck_treasure", "chests/shipwreck_map")),
        Map.entry("minecraft:shipwreck_beached", List.of("chests/shipwreck_supply", "chests/shipwreck_treasure", "chests/shipwreck_map")),
        Map.entry("minecraft:ocean_ruin_cold", List.of("chests/underwater_ruin_big", "chests/underwater_ruin_small", "archaeology/ocean_ruin_cold")),
        Map.entry("minecraft:ocean_ruin_warm", List.of("chests/underwater_ruin_big", "chests/underwater_ruin_small", "archaeology/ocean_ruin_warm")),
        Map.entry("minecraft:end_city", List.of("chests/end_city_treasure")),
        Map.entry("minecraft:mansion", List.of("chests/woodland_mansion")),
        Map.entry("minecraft:ruined_portal", List.of("chests/ruined_portal")),
        Map.entry("minecraft:ruined_portal_desert", List.of("chests/ruined_portal")),
        Map.entry("minecraft:ruined_portal_jungle", List.of("chests/ruined_portal")),
        Map.entry("minecraft:ruined_portal_swamp", List.of("chests/ruined_portal")),
        Map.entry("minecraft:ruined_portal_mountain", List.of("chests/ruined_portal")),
        Map.entry("minecraft:ruined_portal_ocean", List.of("chests/ruined_portal")),
        Map.entry("minecraft:ruined_portal_nether", List.of("chests/ruined_portal")));

    private static volatile Map<ResourceLocation, Found> map;

    public static void invalidate() { map = null; LootSafety.clear(); }

    /** the map, built now when it is not yet */
    public static Map<ResourceLocation, Found> get(MinecraftServer s) {
        Map<ResourceLocation, Found> m = map;
        if (m == null) synchronized (StructureLoot.class) { if ((m = map) == null) map = m = build(s); }
        return m;
    }

    public static Found of(MinecraftServer s, ResourceLocation structure) {
        Found f = get(s).get(structure);
        return f != null ? f : new Found(structure, Source.NONE, List.of(), List.of(), List.of(), 0);
    }

    /** one template's facts: its tables, the pools its jigsaw blocks name and the monsters it places or spawns */
    private record Template(Set<String> tables, Set<String> pools, Set<String> mobs) {}

    private static Map<ResourceLocation, Found> build(MinecraftServer s) {
        long t0 = System.nanoTime();
        var ops = s.registryAccess().createSerializationContext(JsonOps.INSTANCE);
        Registry<StructureTemplatePool> pools = s.registryAccess().registryOrThrow(Registries.TEMPLATE_POOL);
        Map<String, Set<String>> processorTables = new HashMap<>();
        s.registryAccess().registryOrThrow(Registries.PROCESSOR_LIST).entrySet().forEach(e -> {
            Set<String> t = new LinkedHashSet<>();
            json(StructureProcessorType.DIRECT_CODEC, ops, e.getValue()).ifPresent(j -> strings(j, "loot_table", t));
            if (!t.isEmpty()) processorTables.put(e.getKey().location().toString(), t);
        });
        Map<String, Set<String>> poolTemplates = new HashMap<>(), poolTables = new HashMap<>(), poolNext = new HashMap<>();
        pools.entrySet().forEach(e -> {
            String id = e.getKey().location().toString();
            Set<String> loc = new LinkedHashSet<>(), tables = new LinkedHashSet<>(), all = new LinkedHashSet<>();
            json(StructureTemplatePool.DIRECT_CODEC, ops, e.getValue()).ifPresent(j -> { strings(j, "location", loc); strings(j, "loot_table", tables); strings(j, null, all); });
            for (String x : all) { Set<String> pt = processorTables.get(x); if (pt != null) tables.addAll(pt); }
            poolTemplates.put(id, loc); poolTables.put(id, tables);
            Set<String> next = new LinkedHashSet<>();
            for (String x : all) if (!x.equals(id) && pools.containsKey(ResourceLocation.tryParse(x))) next.add(x);
            poolNext.put(id, next);
        });
        Map<String, Template> templates = new HashMap<>();
        Set<ResourceLocation> tableIds = new LinkedHashSet<>(s.reloadableRegistries().getKeys(Registries.LOOT_TABLE));
        Collection<ResourceLocation> templateFiles = null;
        Map<ResourceLocation, Found> out = new LinkedHashMap<>();
        Map<Source, Integer> counts = new java.util.EnumMap<>(Source.class);
        for (var e : s.registryAccess().registryOrThrow(Registries.STRUCTURE).entrySet()) {
            ResourceLocation sid = e.getKey().location();
            Set<String> found = new LinkedHashSet<>(), seen = new LinkedHashSet<>(), all = new LinkedHashSet<>(), mobs = new LinkedHashSet<>(), placed = new LinkedHashSet<>();
            json(Structure.DIRECT_CODEC, ops, e.getValue()).ifPresent(j -> strings(j, null, all));
            Deque<String> queue = new ArrayDeque<>();
            for (String x : all) {
                ResourceLocation rl = ResourceLocation.tryParse(x);
                if (rl == null) continue;
                if (pools.containsKey(rl)) queue.add(x);
                else if (tableIds.contains(rl)) found.add(x);
            }
            while (!queue.isEmpty()) {
                String p = queue.poll();
                if (!seen.add(p)) continue;
                found.addAll(poolTables.getOrDefault(p, Set.of()));
                for (String n : poolNext.getOrDefault(p, Set.of())) queue.add(n);
                for (String tid : poolTemplates.getOrDefault(p, Set.of())) {
                    Template t = templates.computeIfAbsent(tid, k -> read(s, k));
                    placed.add(tid);
                    found.addAll(t.tables());
                    mobs.addAll(t.mobs());
                    queue.addAll(t.pools());
                }
            }
            Source src = found.isEmpty() ? Source.NONE : Source.TEMPLATE;
            if (found.isEmpty() && CODE.containsKey(sid.toString())) {
                for (String t : CODE.get(sid.toString())) found.add("minecraft:" + t);
                src = Source.CODE;
            }
            if (found.isEmpty() && seen.isEmpty()) {
                if (templateFiles == null) templateFiles = s.getResourceManager().listResources("structure", r -> r.getPath().endsWith(".nbt")).keySet();
                String name = sid.getPath();
                for (ResourceLocation f : templateFiles) {
                    String path = f.getPath().substring("structure/".length(), f.getPath().length() - 4);
                    if (f.getNamespace().equals(sid.getNamespace()) && path.contains(name)) {
                        Template t = templates.computeIfAbsent(f.getNamespace() + ":" + path, k -> read(s, k));
                        found.addAll(t.tables()); mobs.addAll(t.mobs()); placed.add(path);
                    }
                }
                if (!found.isEmpty()) src = Source.HEURISTIC;
                else {
                    for (ResourceLocation t : tableIds) if (t.getNamespace().equals(sid.getNamespace()) && t.getPath().contains(name) && t.getPath().startsWith("chests/")) found.add(t.toString());
                    if (!found.isEmpty()) src = Source.TABLE_NAME;
                }
            }
            List<ResourceLocation> ok = new ArrayList<>();
            List<String> excluded = new ArrayList<>();
            for (String t : found) {
                ResourceLocation rl = ResourceLocation.tryParse(t);
                if (rl == null || !tableIds.contains(rl)) { excluded.add(t + " (missing)"); continue; }
                if (LootSafety.json(s, rl).isEmpty()) { excluded.add(t + " (needs the world)"); continue; }
                ok.add(rl);
            }
            if (ok.isEmpty()) src = Source.NONE;
            counts.merge(src, 1, Integer::sum);
            out.put(sid, new Found(sid, src, List.copyOf(ok), List.copyOf(excluded), List.copyOf(mobs), placed.size()));
        }
        RancherCompanion.LOG.info("[adventure] structure loot map: {} structures ({}), {} templates read, {} ms", out.size(), counts,
            templates.size(), (System.nanoTime() - t0) / 1_000_000);
        return out;
    }

    private static <T> java.util.Optional<JsonElement> json(Codec<T> codec, com.mojang.serialization.DynamicOps<JsonElement> ops, T value) {
        try { return codec.encodeStart(ops, value).result(); }
        catch (RuntimeException x) { return java.util.Optional.empty(); }
    }

    /** every string under a key (or every string at all, key null) in a JSON tree */
    static void strings(JsonElement e, String key, Set<String> out) {
        if (e == null || e.isJsonNull()) return;
        if (e.isJsonArray()) { for (JsonElement x : e.getAsJsonArray()) strings(x, key, out); return; }
        if (e.isJsonPrimitive()) { if (key == null && e.getAsJsonPrimitive().isString()) out.add(e.getAsString()); return; }
        for (var en : e.getAsJsonObject().entrySet()) {
            if (key != null && en.getKey().equals(key) && en.getValue().isJsonPrimitive()) out.add(en.getValue().getAsString());
            else strings(en.getValue(), key, out);
        }
    }

    /** a template's loot tables and jigsaw pools from its NBT file; empty when it cannot be read */
    private static Template read(MinecraftServer s, String id) {
        Set<String> tables = new LinkedHashSet<>(), next = new LinkedHashSet<>(), mobs = new LinkedHashSet<>();
        ResourceLocation rl = ResourceLocation.tryParse(id);
        if (rl == null) return new Template(tables, next, mobs);
        var res = s.getResourceManager().getResource(ResourceLocation.fromNamespaceAndPath(rl.getNamespace(), "structure/" + rl.getPath() + ".nbt"));
        if (res.isEmpty()) return new Template(tables, next, mobs);
        try (var in = res.get().open()) {
            CompoundTag t = NbtIo.readCompressed(in, NbtAccounter.unlimitedHeap());
            for (Tag b : t.getList("blocks", Tag.TAG_COMPOUND)) {
                CompoundTag nbt = ((CompoundTag) b).getCompound("nbt");
                if (nbt.contains("LootTable", Tag.TAG_STRING)) tables.add(nbt.getString("LootTable"));
                if (nbt.contains("pool", Tag.TAG_STRING)) next.add(nbt.getString("pool"));
                CompoundTag vault = nbt.getCompound("config");
                if (vault.contains("loot_table", Tag.TAG_STRING)) tables.add(vault.getString("loot_table"));
                for (String k : SPAWNS) if (nbt.contains(k)) monsters(nbt.get(k), mobs);
            }
            for (Tag en : t.getList("entities", Tag.TAG_COMPOUND)) {
                CompoundTag nbt = ((CompoundTag) en).getCompound("nbt");
                if (nbt.contains("LootTable", Tag.TAG_STRING)) tables.add(nbt.getString("LootTable"));
                monster(nbt.getString("id"), mobs);
            }
        } catch (Exception x) { LootSafety.logOnce("template", id, "cannot be read: " + x.getMessage()); }
        next.remove("minecraft:empty");
        return new Template(tables, next, mobs);
    }

    /** a spawner's, trial spawner's or placed entity's keys that name the mobs it makes */
    private static final List<String> SPAWNS = List.of("SpawnData", "SpawnPotentials", "normal_config", "ominous_config", "spawn_data");

    /** every monster named by an "id" in an NBT tree */
    private static void monsters(Tag t, Set<String> out) {
        if (t instanceof CompoundTag c) for (String k : c.getAllKeys()) {
            if (k.equals("id") && c.contains(k, Tag.TAG_STRING)) monster(c.getString(k), out);
            else monsters(c.get(k), out);
        }
        else if (t instanceof net.minecraft.nbt.ListTag l) for (Tag x : l) monsters(x, out);
    }

    private static void monster(String id, Set<String> out) {
        ResourceLocation rl = ResourceLocation.tryParse(id);
        if (rl == null) return;
        net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.getOptional(rl)
            .filter(type -> type.getCategory() == net.minecraft.world.entity.MobCategory.MONSTER).ifPresent(type -> out.add(rl.toString()));
    }
}
