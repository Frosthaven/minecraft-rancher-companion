package dev.frosthaven.ranchercompanion.adventure.loot;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.parameters.LootContextParamSets;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.phys.Vec3;

/**
 * Rolling an adventure's loot on the server (spec, "Drekki Adventure Board": loot), with proper loot parameters in the
 * hatchery's level at its position: chest tables as a chest opened there, a mob's table as that mob killed there by no
 * player (no player-only drops). A table that fails gives nothing and is logged once. Also the reward preview: the
 * items a table can give, walked statically (entries, tags, nested tables), no odds.
 */
public final class LootRolls {
    private LootRolls() {}

    /** one roll of a chest table (cleaned by LootSafety) */
    public static List<ItemStack> chest(ServerLevel level, Vec3 at, ResourceLocation id, long seed) {
        var t = LootSafety.table(level.getServer(), id);
        if (t.isEmpty()) return List.of();
        try {
            LootParams p = new LootParams.Builder(level).withParameter(LootContextParams.ORIGIN, at).create(LootContextParamSets.CHEST);
            return new ArrayList<>(t.get().getRandomItems(p, seed));
        } catch (Throwable x) { LootSafety.logOnce("roll", id, x.toString()); return List.of(); }
    }

    /** the mobs made for their loot, one per type and level, never added to it */
    private static final Map<String, Entity> MOBS = new java.util.HashMap<>();

    public static void clear() { MOBS.clear(); }

    /** one roll of a mob's own loot table, killed by nothing in particular */
    public static List<ItemStack> mob(ServerLevel level, Vec3 at, EntityType<?> type, long seed) {
        var key = type.getDefaultLootTable();
        if (!LootSafety.exists(level.getServer(), key.location())) return List.of();
        try {
            Entity e = MOBS.computeIfAbsent(level.dimension().location() + "|" + EntityType.getKey(type), k -> type.create(level));
            if (e == null) return List.of();
            e.setPos(at);
            LootParams p = new LootParams.Builder(level).withParameter(LootContextParams.THIS_ENTITY, e).withParameter(LootContextParams.ORIGIN, at)
                .withParameter(LootContextParams.DAMAGE_SOURCE, level.damageSources().generic()).create(LootContextParamSets.ENTITY);
            var t = LootSafety.table(level.getServer(), key.location());
            return t.isEmpty() ? List.of() : new ArrayList<>(t.get().getRandomItems(p, seed));
        } catch (Throwable x) { LootSafety.logOnce("mob loot", EntityType.getKey(type), x.toString()); return List.of(); }
    }

    /** the different items these tables can give, at most cap, in the order found */
    public static List<ItemStack> preview(MinecraftServer s, List<ResourceLocation> tables, int cap) {
        Map<Item, ItemStack> out = new LinkedHashMap<>();
        for (ResourceLocation id : tables) { if (out.size() >= cap) break; LootSafety.json(s, id).ifPresent(j -> walkTable(s, j, out, cap, 0)); }
        return new ArrayList<>(out.values());
    }

    private static void walkTable(MinecraftServer s, JsonObject t, Map<Item, ItemStack> out, int cap, int depth) {
        if (depth > 4 || !t.has("pools")) return;
        for (JsonElement p : t.getAsJsonArray("pools"))
            if (p.getAsJsonObject().has("entries")) for (JsonElement e : p.getAsJsonObject().getAsJsonArray("entries")) walkEntry(s, e.getAsJsonObject(), out, cap, depth);
    }

    private static void walkEntry(MinecraftServer s, JsonObject e, Map<Item, ItemStack> out, int cap, int depth) {
        if (out.size() >= cap) return;
        if (e.has("children")) { for (JsonElement c : e.getAsJsonArray("children")) walkEntry(s, c.getAsJsonObject(), out, cap, depth); return; }
        String type = e.has("type") ? e.get("type").getAsString() : "";
        if (!type.contains(":")) type = "minecraft:" + type;
        switch (type) {
            case "minecraft:item" -> add(out, BuiltInRegistries.ITEM.get(ResourceLocation.parse(e.get("name").getAsString())), cap);
            case "minecraft:tag" -> BuiltInRegistries.ITEM.getTag(TagKey.create(Registries.ITEM, ResourceLocation.parse(e.get("name").getAsString())))
                .ifPresent(set -> set.forEach(h -> add(out, h.value(), cap)));
            case "minecraft:loot_table" -> {
                JsonElement v = e.get("value");
                if (v != null && v.isJsonPrimitive()) LootSafety.json(s, ResourceLocation.parse(v.getAsString())).ifPresent(j -> walkTable(s, j, out, cap, depth + 1));
                else if (v != null && v.isJsonObject()) walkTable(s, v.getAsJsonObject(), out, cap, depth + 1);
            }
            default -> {}
        }
    }

    private static void add(Map<Item, ItemStack> out, Item i, int cap) {
        if (out.size() < cap && i != null && i != net.minecraft.world.item.Items.AIR) out.putIfAbsent(i, new ItemStack(i));
    }
}
