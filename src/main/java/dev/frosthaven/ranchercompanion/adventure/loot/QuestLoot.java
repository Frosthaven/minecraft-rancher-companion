package dev.frosthaven.ranchercompanion.adventure.loot;

import dev.frosthaven.ranchercompanion.adventure.AdventureRules;
import dev.frosthaven.ranchercompanion.adventure.Destinations;
import dev.frosthaven.ranchercompanion.adventure.Route.NodeType;
import dev.frosthaven.ranchercompanion.adventure.Route.Quest;
import dev.frosthaven.ranchercompanion.adventure.Route.Step;
import dev.frosthaven.ranchercompanion.adventure.Route.Timeline;
import java.util.ArrayList;
import java.util.List;
import java.util.SplittableRandom;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.phys.Vec3;

/**
 * A quest's loot, rolled once at send time for every step of the timeline (spec, "Drekki Adventure Board": loot) and
 * revealed with it. Only cleared steps yield. FIGHT: a monster of the node's biome, killed (its own table; another
 * monster when one drops nothing, a bone at last). GATHER: one stack of the biome's plants a roll (GatherPool), now and
 * then an animal's drop on top. So each fight and each gathering roll gives at least one stack (Tuning.finds counts
 * them). DESTINATION: the structure's chest tables, as many rolls as the tier (a plain biome: its mobs,
 * tier + 1 rolls), the rules' tables and items, and the bonus pool. Each step's extra rolls (astral home ground) repeat
 * its main roll. The balance rules (deny list, tier gate, stack cap) apply to everything.
 */
public final class QuestLoot {
    private QuestLoot() {}

    /** an extra animal drop on a gathering roll this share of the time */
    public static final double GATHER_ANIMAL = 0.25;
    /** the base minutes (before the route's share) a tier's destination rolls pay for: a destination rolls its tier's
     *  count times the quest's base time over this, never fewer, so a far quest pays more and the worth an hour holds near
     *  and far and rises with tier (2026-12-21; the chests' worth a roll, measured: 4.5, 11.5, 10 by tier) */
    public static final double[] PAY_MINUTES = {20, 35, 45};

    /** the quest's pay scale: its base time over its tier's pay time, at least 1; the route's share does not count */
    public static double pay(Quest q) {
        double base = q.ticks() / dev.frosthaven.ranchercompanion.adventure.Tuning.ROUTE_TIME[q.style().ordinal()];
        return Math.max(1, base / (PAY_MINUTES[Math.max(1, Math.min(3, q.tier())) - 1] * 1200));
    }

    /** a fractional count: its whole part, and one more at its fraction's chance */
    static int count(double x, SplittableRandom r) { int n = (int) Math.floor(x); return n + (r.nextDouble() < x - n ? 1 : 0); }

    /** tries for a monster that drops something */
    private static final int FIGHT_TRIES = 4;

    public static List<List<ItemStack>> roll(ServerLevel level, Vec3 at, Quest q, Timeline t, long seed) { return roll(level, at, q, t, seed, null); }

    /** the rolls; with a supply (a colony quest) node rolls at a reduced rate, no destination tables, and the supply's
     *  fixed items on the destination's step when it is cleared */
    public static List<List<ItemStack>> roll(ServerLevel level, Vec3 at, Quest q, Timeline t, long seed, List<ItemStack> supply) {
        MinecraftServer s = level.getServer();
        SplittableRandom r = new SplittableRandom(seed ^ 0x5DEECE66DL);
        List<AdventureRules.Rule> rules = rules(level, q);
        List<List<ItemStack>> out = new ArrayList<>();
        int stacks = 0, yielding = 0;
        for (Step st : t.steps()) {
            List<ItemStack> got = new ArrayList<>();
            if (st.cleared()) {
                var node = q.nodes().get(st.node());
                Holder<Biome> b = Destinations.of(level).biomeHolders().get(node.biome());
                int rolls = 1 + st.bonusRolls();
                /* a supply run: every other fight or gathering stop yields (Tuning.supplyYields); its destination rolls nothing */
                if (supply != null && node.type() != NodeType.DESTINATION && !dev.frosthaven.ranchercompanion.adventure.Tuning.supplyYields(yielding)) rolls = 0;
                if (supply != null && node.type() == NodeType.DESTINATION) rolls = 0;
                switch (node.type()) {
                    case FIGHT -> { for (int i = 0; i < rolls; i++) got.addAll(fight(level, at, b, q, rules, r)); }
                    case GATHER -> { for (int i = 0; i < rolls; i++) got.addAll(gather(level, at, b, node.biome(), r)); }
                    case DESTINATION -> { if (rolls > 0) got.addAll(destination(s, level, at, q, b, rules, rolls - 1, r)); }
                    default -> {}
                }
            }
            if (st.cleared() && (q.nodes().get(st.node()).type() == NodeType.FIGHT || q.nodes().get(st.node()).type() == NodeType.GATHER)) yielding++;
            List<ItemStack> kept = new ArrayList<>(Balance.filter(got, q.tier(), rules, stacks, pay(q)));
            /* a fight or gathering roll always shows: past the stack cap its first find still comes */
            if (kept.isEmpty() && st.cleared() && q.nodes().get(st.node()).type() != NodeType.DESTINATION)
                for (ItemStack it : got) if (Balance.allowed(it, q.tier(), rules)) { kept.add(it.copy()); break; }
            stacks += kept.size();
            if (supply != null && st.cleared() && q.nodes().get(st.node()).type() == dev.frosthaven.ranchercompanion.adventure.Route.NodeType.DESTINATION)
                for (ItemStack it : supply) kept.add(it.copy());
            out.add(kept);
        }
        return out;
    }

    /** the datapack rules that cover this quest's destination */
    public static List<AdventureRules.Rule> rules(ServerLevel level, Quest q) {
        return AdventureRules.of(q.structure() == null ? null : ResourceLocation.tryParse(q.structure()), Destinations.of(level).biomeHolders().get(q.biome()));
    }

    /** one gathering roll: a stack from the biome's pool (never nothing), now and then an animal's drop too */
    static List<ItemStack> gather(ServerLevel level, Vec3 at, Holder<Biome> b, String biome, SplittableRandom r) {
        List<ItemStack> got = new ArrayList<>();
        GatherPool.Pick pick = GatherPool.pick(biome, r);
        var item = BuiltInRegistries.ITEM.getOptional(ResourceLocation.tryParse(pick.item()));
        got.add(new ItemStack(item.isPresent() ? item.get() : net.minecraft.world.item.Items.WHEAT_SEEDS, pick.count()));
        if (r.nextDouble() < GATHER_ANIMAL) got.addAll(mob(level, at, b, MobCategory.CREATURE, r));
        return got;
    }

    /** one fight roll: a monster of the biome that drops something allowed at the tier, a bone when none does */
    static List<ItemStack> fight(ServerLevel level, Vec3 at, Holder<Biome> b, Quest q, List<AdventureRules.Rule> rules, SplittableRandom r) {
        for (int i = 0; i < FIGHT_TRIES; i++) {
            List<ItemStack> got = mob(level, at, b, MobCategory.MONSTER, r);
            if (got.stream().anyMatch(it -> Balance.allowed(it, q.tier(), rules))) return got;
        }
        return List.of(new ItemStack(net.minecraft.world.item.Items.BONE));
    }

    private static List<ItemStack> mob(ServerLevel level, Vec3 at, Holder<Biome> b, MobCategory c, SplittableRandom r) {
        if (b == null) return List.of();
        var list = b.value().getMobSettings().getMobs(c).unwrap();
        if (list.isEmpty()) return List.of();
        EntityType<?> type = list.get(r.nextInt(list.size())).type;
        return LootRolls.mob(level, at, type, r.nextLong());
    }

    private static List<ItemStack> destination(MinecraftServer s, ServerLevel level, Vec3 at, Quest q, Holder<Biome> b,
                                               List<AdventureRules.Rule> rules, int extra, SplittableRandom r) {
        /* the extras first: the stack cap never cuts them */
        List<ItemStack> got = new ArrayList<>(BonusPool.roll(q.tier(), pay(q), r));
        List<AdventureRules.Weighted> tables = tables(s, q, rules);
        int rolls = count((q.structure() != null ? q.tier() : q.tier() + 1) * pay(q), r) + extra;
        for (int i = 0; i < rolls; i++) {
            if (!tables.isEmpty()) got.addAll(LootRolls.chest(level, at, weighted(tables, r).id(), r.nextLong()));
            else got.addAll(mob(level, at, b, MobCategory.MONSTER, r));
        }
        List<AdventureRules.Weighted> items = new ArrayList<>();
        for (AdventureRules.Rule rule : rules) items.addAll(rule.items);
        if (!items.isEmpty() && r.nextInt(2) == 0) {
            AdventureRules.Weighted w = weighted(items, r);
            BuiltInRegistries.ITEM.getOptional(w.id()).ifPresent(it -> got.add(new ItemStack(it, w.count())));
        }
        return got;
    }

    /** the destination's chest tables: the structure's (weight 1 each) and the rules' */
    public static List<AdventureRules.Weighted> tables(MinecraftServer s, Quest q, List<AdventureRules.Rule> rules) {
        List<AdventureRules.Weighted> out = new ArrayList<>();
        if (q.structure() != null) for (ResourceLocation id : StructureLoot.of(s, ResourceLocation.parse(q.structure())).tables()) out.add(new AdventureRules.Weighted(id, 1, 1));
        for (AdventureRules.Rule rule : rules) for (AdventureRules.Weighted w : rule.tables) if (LootSafety.json(s, w.id()).isPresent()) out.add(w);
        return out;
    }

    private static AdventureRules.Weighted weighted(List<AdventureRules.Weighted> l, SplittableRandom r) {
        int sum = 0;
        for (AdventureRules.Weighted w : l) sum += Math.max(1, w.weight());
        int x = r.nextInt(sum);
        for (AdventureRules.Weighted w : l) { x -= Math.max(1, w.weight()); if (x < 0) return w; }
        return l.get(l.size() - 1);
    }

    /** the reward preview: what the destination can give (its tables, its mobs, the rules' items, the bonus pool), allowed
     *  at the tier, at most cap different items. Global loot modifiers are not seen (they run only in real rolls) */
    public static List<ItemStack> preview(ServerLevel level, Quest q, int cap) {
        MinecraftServer s = level.getServer();
        List<AdventureRules.Rule> rules = rules(level, q);
        List<ResourceLocation> ids = new ArrayList<>();
        for (AdventureRules.Weighted w : tables(s, q, rules)) ids.add(w.id());
        if (ids.isEmpty()) {
            Holder<Biome> b = Destinations.of(level).biomeHolders().get(q.biome());
            if (b != null) for (var sp : b.value().getMobSettings().getMobs(MobCategory.MONSTER).unwrap()) ids.add(sp.type.getDefaultLootTable().location());
        }
        List<ItemStack> all = new ArrayList<>(LootRolls.preview(s, ids, cap * 2));
        for (AdventureRules.Rule rule : rules) for (AdventureRules.Weighted w : rule.items) BuiltInRegistries.ITEM.getOptional(w.id()).ifPresent(it -> all.add(new ItemStack(it)));
        all.addAll(BonusPool.possible(q.tier()));
        List<ItemStack> out = new ArrayList<>();
        for (ItemStack st : all) {
            if (out.size() >= cap) break;
            if (Balance.allowed(st, q.tier(), rules) && out.stream().noneMatch(o -> o.is(st.getItem()))) out.add(st);
        }
        return out;
    }

    static boolean yields(NodeType t) { return t == NodeType.FIGHT || t == NodeType.GATHER || t == NodeType.DESTINATION; }
}
