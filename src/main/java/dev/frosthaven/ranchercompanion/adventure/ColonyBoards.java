package dev.frosthaven.ranchercompanion.adventure;

import dev.frosthaven.ranchercompanion.adventure.loot.Balance;
import dev.frosthaven.ranchercompanion.adventure.loot.LootValue;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.GameMasterBlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.SpawnEggItem;

/**
 * Colony boards (spec, "Drekki Adventure Board": colony boards): a board that stands in a colony's Drekki Stable. It has
 * no fixed owner: it serves each colony member the colony lets use its huts, each with their own book (their drekki,
 * their quests), linked to the stable's hatchery unless they pick another of theirs. It adds two supply quests a day
 * whose reward is what the colony needs now (fixed items, frozen at the send), fetched by the normal machinery. The
 * colony side lives in the MineColonies compat (compat/minecolonies/stable/StableBoards), which sets {@link #hook}; with
 * no MineColonies there are no colony boards.
 */
public final class ColonyBoards {
    private ColonyBoards() {}

    /** a colony board's colony: its id and dimension, its name, the stable's hatchery */
    public record Colony(int id, GlobalPos stable, String name, GlobalPos hatchery) {}

    /** what a need is for; a quest fetches one group (or two merged when there are fewer) */
    public enum Group { BUILDER, REQUESTS, FOOD, STAPLES }

    public record Need(Group group, ItemStack stack) {}

    /** the MineColonies side */
    public interface Hook {
        /** the colony board facts for a board at this position, or null when it stands in no stable */
        Colony at(ServerLevel level, BlockPos board);
        /** may this player use the colony's board (the colony's hut access) */
        boolean member(ServerPlayer p, Colony c);
        /** the colony's needs now, largest first; never loads a chunk */
        List<Need> needs(MinecraftServer s, Colony c);
    }

    public static Hook hook = new Hook() {
        @Override public Colony at(ServerLevel level, BlockPos board) { return null; }
        @Override public boolean member(ServerPlayer p, Colony c) { return false; }
        @Override public List<Need> needs(MinecraftServer s, Colony c) { return List.of(); }
    };

    /** the two supply quests' slots */
    public static final int SLOT = 50, COUNT = 2;
    /** stacks a supply reward holds by tier, and the value (LootValue, summed) that makes tier 2 and tier 3 */
    public static final int[] STACKS = {2, 4, 6};
    public static final double TIER2 = 6, TIER3 = 14;

    /** a supply quest's reward: the colony, what it is for (a Group name), the items */
    public record Supply(int colony, String colonyName, String group, List<ItemStack> items) {
        public int tier() { return tierOf(items); }

        public CompoundTag save(HolderLookup.Provider reg) {
            CompoundTag t = new CompoundTag();
            t.putInt("colony", colony); t.putString("name", colonyName); t.putString("group", group);
            t.put("items", AdventureNbt.items(items, reg));
            return t;
        }

        public static Supply load(CompoundTag t, HolderLookup.Provider reg) {
            return new Supply(t.getInt("colony"), t.getString("name"), t.getString("group"), AdventureNbt.items(t.getList("items", Tag.TAG_COMPOUND), reg));
        }
    }

    /** the colony board at this position, or null */
    public static Colony at(ServerLevel level, BlockPos pos) {
        try { return hook.at(level, pos); }
        catch (RuntimeException x) { dev.frosthaven.ranchercompanion.RancherCompanion.LOG.warn("[adventure] colony board check failed at {}: {}", pos, x.toString()); return null; }
    }

    /** a creative-only or unobtainable item: never a reward */
    static final Set<Item> NEVER = Set.of(Items.BEDROCK, Items.BARRIER, Items.LIGHT, Items.STRUCTURE_VOID, Items.DEBUG_STICK, Items.KNOWLEDGE_BOOK,
        Items.SPAWNER, Items.TRIAL_SPAWNER, Items.VAULT, Items.END_PORTAL_FRAME, Items.REINFORCED_DEEPSLATE, Items.BUDDING_AMETHYST,
        Items.COMMAND_BLOCK_MINECART, Items.PETRIFIED_OAK_SLAB, Items.FARMLAND, Items.DIRT_PATH, Items.FROGSPAWN, Items.PLAYER_HEAD);

    public static boolean allowed(ItemStack s) {
        if (s.isEmpty() || NEVER.contains(s.getItem()) || s.getItem() instanceof SpawnEggItem || s.getItem() instanceof GameMasterBlockItem) return false;
        return !Balance.denied(s, List.of());
    }

    /** a reward's tier by its worth */
    public static int tierOf(List<ItemStack> items) {
        double v = 0;
        for (ItemStack s : items) v += LootValue.value(s, s.isEnchanted()) * Math.sqrt(s.getCount());
        return v >= TIER3 ? 3 : v >= TIER2 ? 2 : 1;
    }

    /** staples when the colony needs nothing: food, and wood and stone */
    static List<Need> staples() {
        return List.of(new Need(Group.FOOD, new ItemStack(Items.BREAD, 32)), new Need(Group.FOOD, new ItemStack(Items.BAKED_POTATO, 32)),
            new Need(Group.STAPLES, new ItemStack(Items.OAK_LOG, 64)), new Need(Group.STAPLES, new ItemStack(Items.COBBLESTONE, 64)),
            new Need(Group.STAPLES, new ItemStack(Items.TORCH, 32)), new Need(Group.STAPLES, new ItemStack(Items.GLASS, 32)));
    }

    /**
     * The two supply rewards from the needs: needs grouped (builder, requests and food, else staples); two groups give
     * one quest each, one group is split in two; nothing needed gives staples. Each reward is one stack per need (at most
     * a stack of the item), allowed items only, up to its tier's stack count; a need one quest has no room for goes to
     * the other while it has room, the most needed first.
     */
    public static List<Supply> offers(Colony c, List<Need> needs) {
        List<Need> ok = new ArrayList<>();
        for (Need n : needs) if (allowed(n.stack())) ok.add(new Need(n.group(), n.stack().copyWithCount(Math.min(n.stack().getCount(), n.stack().getMaxStackSize()))));
        if (ok.isEmpty()) ok = staples();
        /* two kinds: the builders' (or staples: building basics), and the rest (requests and food) */
        Map<String, List<ItemStack>> kinds = new LinkedHashMap<>();
        for (Need n : ok) kinds.computeIfAbsent(key(n.group(), ok), k -> new ArrayList<>()).add(n.stack());
        Map<String, List<ItemStack>> two = new LinkedHashMap<>();
        if (kinds.size() >= 2) {
            var it = kinds.entrySet().iterator();
            var a = it.next(); two.put(a.getKey(), a.getValue());
            var b = it.next(); two.put(b.getKey(), b.getValue());
        } else {
            var e = kinds.entrySet().iterator().next();
            List<ItemStack> first = new ArrayList<>(), second = new ArrayList<>();
            for (int i = 0; i < e.getValue().size(); i++) (i % 2 == 0 ? first : second).add(e.getValue().get(i));
            two.put(e.getKey(), first);
            two.put(e.getKey() + "_more", second.isEmpty() ? first : second);
        }
        /* each quest's cut, and what its cut left out; a need left out goes to the other quest while that one has room
           (a builder's third stack was dropped while the requests quest carried one stack of two; 2026-12-20) */
        List<List<ItemStack>> kept = new ArrayList<>();
        List<ItemStack> spill = new ArrayList<>();
        List<ItemStack> seen = null;
        for (List<ItemStack> l : two.values()) {
            List<ItemStack> k = new ArrayList<>(trim(l));
            kept.add(k);
            if (l != seen) spill.addAll(l.subList(k.size(), l.size()));  /* one need fills both quests: one spill */
            seen = l;
        }
        spill.sort(java.util.Comparator.comparingInt((ItemStack s) -> -s.getCount()));  /* the most needed first */
        for (ItemStack s : spill) {
            List<ItemStack> a = kept.get(0), b = kept.get(1);
            for (List<ItemStack> q : a.size() <= b.size() ? List.of(a, b) : List.of(b, a)) {
                q.add(s.copy());
                if (fits(q)) break;
                q.remove(q.size() - 1);
            }
        }
        List<Supply> out = new ArrayList<>();
        int i = 0;
        for (String k : two.keySet()) out.add(new Supply(c.id(), c.name(), k, List.copyOf(kept.get(i++))));
        return out;
    }

    /** within its tier's stack count */
    static boolean fits(List<ItemStack> items) { return items.size() <= STACKS[tierOf(items) - 1]; }

    /** a need's kind key (and its quest's name key): builder, staples, food (when all the rest is food) or requests */
    static String key(Group g, List<Need> ok) {
        if (g == Group.BUILDER || g == Group.STAPLES) return g.name().toLowerCase(java.util.Locale.ROOT);
        return ok.stream().anyMatch(n -> n.group() == Group.REQUESTS) ? "requests" : "food";
    }

    /** at most the tier's stacks: the tier from the first six, then cut to that tier's count */
    static List<ItemStack> trim(List<ItemStack> items) {
        List<ItemStack> six = new ArrayList<>();
        for (ItemStack s : items) if (six.size() < STACKS[2]) six.add(s.copy());
        int tier = tierOf(six);
        return List.copyOf(six.subList(0, Math.min(six.size(), STACKS[tier - 1])));
    }
}
