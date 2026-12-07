package dev.frosthaven.ranchercompanion.compat.minecolonies.stable;

import com.minecolonies.api.colony.IColony;
import com.minecolonies.api.colony.buildings.IBuilding;
import com.minecolonies.api.util.InventoryUtils;
import dev.frosthaven.ranchercompanion.FoodDiets;
import dev.frosthaven.ranchercompanion.block.TroughBlock;
import dev.frosthaven.ranchercompanion.look.Diet;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Predicate;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

/**
 * What the rancher asks the colony for (spec, Part 2: Food). Each trough serves one diet (its line's, or one the stable
 * needs that no trough serves yet). The trough is the filter: first the foods it holds now (or held last, when empty);
 * when the colony has none of those, any food of that diet; a trough that never held food has no filter, so any food of
 * its diet. The request stays open for the player only when the colony has no food of that diet at all (MineColonies
 * hands a request nobody can fill to the player). A trough is topped up below half a stack. A diet the colony lacks
 * leaves its trough empty with its one request open; the other troughs fill as ever.
 */
public final class StableFood {
    private StableFood() {}

    public static final int LOW = 32, ASK = 32;

    /** the foods to ask for: the filter's, while the colony has any of them; else every food of the diet */
    public static List<Item> pick(List<Item> filter, List<Item> diet, Predicate<Item> inColony) {
        List<Item> f = filter.stream().filter(diet::contains).toList();
        if (!f.isEmpty() && f.stream().anyMatch(inColony)) return f;
        return diet;
    }

    private static final Map<Diet, List<Item>> FOODS = new EnumMap<>(Diet.class);
    private static long foodsAt;

    /** every food of a diet by the server's lists (FoodDiets); read again each minute (the lists reload with the
     *  config and the tags) */
    public static synchronized List<Item> foods(Diet d) {
        long now = System.currentTimeMillis();
        if (now - foodsAt > 60_000) { FOODS.clear(); foodsAt = now; }
        return FOODS.computeIfAbsent(d, k -> BuiltInRegistries.ITEM.stream().filter(i -> FoodDiets.of(new ItemStack(i)) == k).toList());
    }

    /** the colony holds this item in a warehouse */
    static boolean inColony(IColony c, Item item) {
        for (IBuilding w : c.getServerBuildingManager().getBuildings().values()) if (w instanceof com.minecolonies.api.colony.buildings.workerbuildings.IWareHouse)
            if (InventoryUtils.hasItemInProvider(w, s -> s.is(item)) || InventoryUtils.hasBuildingEnoughElseCount(w, s -> s.is(item), 1) >= 1) return true;  /* the hut, its racks */
        return false;
    }

    /** the diets the stable's drekki eat: a grown one its diet, a pup with a diet pick that diet; a Random pup every diet
     *  (Pup diet pick, Shane 2026-12-07: "If random we shouldn't just grab seeds"), so all four troughs are kept, one diet
     *  each, and what it eats most is left to chance among the diets on offer */
    static Set<Diet> needed(ServerLevel l, StableBuilding b) {
        Set<Diet> out = EnumSet.noneOf(Diet.class);
        for (var e : dev.frosthaven.ranchercompanion.ranch.Ranch.roster(l.getServer()).at(b.hatcheryAt())) {
            if (e.save.getInt("Stage") > 1) { out.add(Diet.of(e.save.getInt("Diet"))); continue; }
            int pick = dev.frosthaven.ranchercompanion.life.DietPick.ofSave(e.save);
            if (pick == dev.frosthaven.ranchercompanion.life.DietPick.RANDOM) return EnumSet.allOf(Diet.class);
            out.add(Diet.of(pick - 1));
        }
        return out;
    }

    /** the diet each trough serves: its line's; an empty trough takes a needed diet no trough serves yet */
    static Map<BlockPos, Diet> serving(ServerLevel l, StableBuilding b) {
        Map<BlockPos, Diet> out = new java.util.LinkedHashMap<>();
        Set<Diet> left = needed(l, b);
        List<BlockPos> empty = new ArrayList<>();
        for (BlockPos p : b.troughs) {
            if (!l.isLoaded(p) || !(l.getBlockState(p).getBlock() instanceof TroughBlock)) continue;
            int d = l.getBlockState(p).getValue(TroughBlock.DIET);
            Diet last = lastDiet(b, p);
            if (d != 0) { out.put(p, Diet.of(d - 1)); left.remove(Diet.of(d - 1)); }
            else if (last != null && left.remove(last)) out.put(p, last);
            else empty.add(p);
        }
        for (BlockPos p : empty) { if (left.isEmpty()) break; Diet d = left.iterator().next(); left.remove(d); out.put(p, d); }
        return out;
    }

    static Diet lastDiet(StableBuilding b, BlockPos trough) {
        for (Item i : b.lastFoods.getOrDefault(trough, List.of())) { Diet d = FoodDiets.of(new ItemStack(i)); if (d != null) return d; }
        return null;
    }

    /** how much food a trough holds */
    static int held(ServerLevel l, BlockPos p) {
        return l.getBlockEntity(p) instanceof dev.frosthaven.ranchercompanion.block.TroughBlockEntity t ? t.items().get(0).getCount() : 0;
    }

    /** the request's description key for a diet (one open request per diet) */
    static String key(Diet d) { return "com.rancher_companion.request.food." + d.name().toLowerCase(java.util.Locale.ROOT); }
}
