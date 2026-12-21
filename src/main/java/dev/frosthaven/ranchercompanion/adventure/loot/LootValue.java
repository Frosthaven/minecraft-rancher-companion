package dev.frosthaven.ranchercompanion.adventure.loot;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Rarity;

/**
 * A loot table's worth, walked from its JSON without a roll (spec, "Drekki Adventure Board": danger): the root mean
 * square of one roll's item value, so a rare rich item counts for more than many plain ones and the number of rolls does
 * not count. Each pool weighs its entries' mean squared value by its mean rolls; a nested table counts as its own worth. An item's value: its rarity, gear (a single-stack item; damageable gear by its durability), an enchant, gems and
 * storage blocks, and the adventure deny and tier-3 tags (a rich place even though those items are never given).
 */
public final class LootValue {
    private LootValue() {}

    static final TagKey<Item> GEMS = TagKey.create(Registries.ITEM, ResourceLocation.fromNamespaceAndPath("c", "gems"));
    static final TagKey<Item> BLOCKS = TagKey.create(Registries.ITEM, ResourceLocation.fromNamespaceAndPath("c", "storage_blocks"));

    /** item value by rarity, and the extras */
    static final double COMMON = 0.3, UNCOMMON = 1.5, RARE = 4, EPIC = 8, GEAR = 1, ENCHANT = 2, GEM = 1.5, BLOCK = 2, DENIED = 6, TIER3 = 4;
    static final int DEPTH = 4;

    /** the best of these tables' worth (one opening of the richest chest) */
    public static double best(MinecraftServer s, List<ResourceLocation> tables) {
        Map<ResourceLocation, Double> seen = new HashMap<>();
        double best = 0;
        for (ResourceLocation t : tables) best = Math.max(best, table(s, t, 0, seen));
        return best;
    }

    static double table(MinecraftServer s, ResourceLocation id, int depth, Map<ResourceLocation, Double> seen) {
        if (depth > DEPTH) return 0;
        Double known = seen.get(id);
        if (known != null) return known;
        seen.put(id, 0.0);  /* a table that names itself adds nothing */
        double v = LootSafety.json(s, id).map(j -> pools(s, j, depth, seen)).orElse(0.0);
        seen.put(id, v);
        return v;
    }

    static double pools(MinecraftServer s, JsonObject table, int depth, Map<ResourceLocation, Double> seen) {
        double sum = 0, rollsAll = 0;
        if (!table.has("pools")) return 0;
        for (JsonElement p : table.getAsJsonArray("pools")) {
            JsonObject pool = p.getAsJsonObject();
            double rolls = number(pool.get("rolls"));
            double w = 0, vw = 0;
            if (pool.has("entries")) for (JsonElement e : pool.getAsJsonArray("entries")) {
                double[] wv = entry(s, e.getAsJsonObject(), depth, seen);
                w += wv[0]; vw += wv[0] * wv[1] * wv[1];
            }
            if (w > 0) { sum += rolls * vw / w; rollsAll += rolls; }
        }
        return rollsAll <= 0 ? 0 : Math.sqrt(sum / rollsAll);
    }

    /** an entry's weight and value; a composite entry is the mean of its children */
    static double[] entry(MinecraftServer s, JsonObject e, int depth, Map<ResourceLocation, Double> seen) {
        double weight = e.has("weight") ? e.get("weight").getAsDouble() : 1;
        String type = e.has("type") ? e.get("type").getAsString() : "";
        double value = switch (type) {
            case "minecraft:item" -> item(e.get("name").getAsString(), e);
            case "minecraft:loot_table" -> e.get("value").isJsonPrimitive()
                ? table(s, ResourceLocation.parse(e.get("value").getAsString()), depth + 1, seen)
                : pools(s, e.getAsJsonObject("value"), depth + 1, seen);
            case "minecraft:alternatives", "minecraft:group", "minecraft:sequence" -> {
                double v = 0; int n = 0;
                if (e.has("children")) for (JsonElement c : e.getAsJsonArray("children")) { v += entry(s, c.getAsJsonObject(), depth, seen)[1]; n++; }
                yield n == 0 ? 0 : v / n;
            }
            default -> 0;
        };
        return new double[]{weight, value};
    }

    /** one entry's item value with its count and enchant functions */
    static double item(String name, JsonObject e) {
        ResourceLocation rl = ResourceLocation.tryParse(name);
        if (rl == null) return 0;
        Item it = BuiltInRegistries.ITEM.getOptional(rl).orElse(null);
        if (it == null) return 0;
        boolean enchanted = false;
        double count = 1;
        if (e.has("functions")) for (JsonElement f : e.getAsJsonArray("functions")) {
            String fn = f.getAsJsonObject().has("function") ? f.getAsJsonObject().get("function").getAsString() : "";
            if (fn.contains("enchant")) enchanted = true;
            if (fn.equals("minecraft:set_count")) count = Math.max(1, number(f.getAsJsonObject().get("count")));
        }
        return value(new ItemStack(it), enchanted) * Math.sqrt(count);
    }

    /** an item's value (count 1) */
    public static double value(ItemStack s, boolean enchanted) {
        Rarity r = s.getRarity();
        double v = r == Rarity.EPIC ? EPIC : r == Rarity.RARE ? RARE : r == Rarity.UNCOMMON ? UNCOMMON : COMMON;
        if (s.getMaxStackSize() == 1) v += s.isDamageableItem() ? GEAR + Math.max(0, Math.log(s.getMaxDamage() / 32.0) / Math.log(2)) / 2 : GEAR;
        if (enchanted) v += ENCHANT * (s.isDamageableItem() ? Math.min(1, s.getMaxDamage() / 250.0) : 1);  /* an enchanted gold sword is no prize */
        if (s.is(GEMS)) v += GEM;
        if (s.is(BLOCKS)) v += BLOCK;
        if (s.is(Balance.DENIED)) v += DENIED;
        else if (s.is(Balance.TIER3)) v += TIER3;
        return v;
    }

    /** a number provider's mean: a constant, uniform or binomial; 1 when unknown */
    static double number(JsonElement n) {
        if (n == null || n.isJsonNull()) return 0;
        if (n.isJsonPrimitive()) return n.getAsDouble();
        JsonObject o = n.getAsJsonObject();
        String type = o.has("type") ? o.get("type").getAsString() : "minecraft:uniform";
        return switch (type) {
            case "minecraft:constant" -> number(o.get("value"));
            case "minecraft:uniform" -> (number(o.get("min")) + number(o.get("max"))) / 2;
            case "minecraft:binomial" -> number(o.get("n")) * number(o.get("p"));
            default -> 1;
        };
    }
}
