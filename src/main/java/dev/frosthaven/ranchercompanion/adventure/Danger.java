package dev.frosthaven.ranchercompanion.adventure;

import dev.frosthaven.ranchercompanion.RancherCompanion;
import dev.frosthaven.ranchercompanion.adventure.loot.LootValue;
import dev.frosthaven.ranchercompanion.adventure.loot.StructureLoot;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.core.registries.Registries;
import net.minecraft.tags.BiomeTags;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.attributes.DefaultAttributes;
import net.minecraft.world.level.biome.Biome;

/**
 * Each destination's danger and tier (spec, "Drekki Adventure Board": danger), from the live game data at server start
 * and after a reload. Four parts: its monsters (the biome's spawn list with the structure's own spawn overrides,
 * spawners and placed monsters; the mean of the strongest three, so many weak mobs do not make a place hard), its loot
 * (the richest chest's expected worth, {@link LootValue}), its dimension, and its size (templates it can place). Monsters,
 * loot and size become ranks among the server's structures (0 to 1), so the tiers are brackets of this mod set:
 * {@code score = 0.55 mobs + 0.40 loot + 0.05 size + dimension + known}, tier 3 from the 75th percentile, tier 2 from the 45th.
 * A plain biome scores by monsters and dimension only and stays at tier 2 or below. Datapack rules win (tier, tier range,
 * tier offset). {@code /drekki adventure danger} prints it.
 */
public final class Danger {
    private Danger() {}

    public static final double W_MOBS = 0.55, W_LOOT = 0.40, W_SIZE = 0.05, NETHER = 0.15, END = 0.30, Q2 = 0.45, Q3 = 0.75;
    public static final int TOP = 3, BIOME_CAP = 2;

    /** monsters vanilla's code places in a structure (no template or override names them) */
    static final Map<String, List<String>> CODE_MOBS = Map.of(
        "minecraft:monument", List.of("minecraft:elder_guardian", "minecraft:guardian"),
        "minecraft:mansion", List.of("minecraft:vindicator", "minecraft:evoker", "minecraft:vex"),
        "minecraft:ancient_city", List.of("minecraft:warden"),
        "minecraft:stronghold", List.of("minecraft:silverfish"),
        "minecraft:end_city", List.of("minecraft:shulker"));

    /** vanilla structures built in code: their piece counts (no template shows them), a typical start's */
    static final Map<String, Integer> CODE_PIECES = Map.ofEntries(
        Map.entry("minecraft:stronghold", 60), Map.entry("minecraft:fortress", 80), Map.entry("minecraft:mansion", 100),
        Map.entry("minecraft:end_city", 40), Map.entry("minecraft:monument", 100), Map.entry("minecraft:mineshaft", 60),
        Map.entry("minecraft:mineshaft_mesa", 60), Map.entry("minecraft:desert_pyramid", 1), Map.entry("minecraft:jungle_pyramid", 1),
        Map.entry("minecraft:buried_treasure", 1), Map.entry("minecraft:ocean_ruin_cold", 3), Map.entry("minecraft:ocean_ruin_warm", 3),
        Map.entry("minecraft:shipwreck", 1), Map.entry("minecraft:shipwreck_beached", 1), Map.entry("minecraft:ruined_portal", 1),
        Map.entry("minecraft:ruined_portal_desert", 1), Map.entry("minecraft:ruined_portal_jungle", 1), Map.entry("minecraft:ruined_portal_swamp", 1),
        Map.entry("minecraft:ruined_portal_mountain", 1), Map.entry("minecraft:ruined_portal_ocean", 1), Map.entry("minecraft:ruined_portal_nether", 1));

    /** vanilla dangers no data shows: the stronghold's maze and End portal room */
    static final Map<String, Double> KNOWN = Map.of("minecraft:stronghold", 0.25);

    /** one destination's parts: raw values, their ranks, the score and the tier (after the rules) */
    public record Parts(String id, boolean structure, String dimension, double mobRaw, double lootRaw, int pieces,
                        double mobs, double loot, double size, double dim, double score, int scored, int tier) {}

    /** the server's scores: structures and plain biomes by id, and the two thresholds */
    public record Table(Map<String, Parts> structures, Map<String, Parts> biomes, double t2, double t3) {}

    private static volatile Table table;
    private static final Map<EntityType<?>, Double> STRENGTH = new ConcurrentHashMap<>();

    public static void invalidate() { table = null; }

    public static Table get(MinecraftServer s) {
        Table t = table;
        if (t == null) synchronized (Danger.class) { if ((t = table) == null) table = t = build(s); }
        return t;
    }

    public static int structureTier(MinecraftServer s, String id) { Parts p = get(s).structures().get(id); return p == null ? 1 : p.tier(); }

    public static int biomeTier(MinecraftServer s, String id) { Parts p = get(s).biomes().get(id); return p == null ? 1 : p.tier(); }

    /** a mob's strength: max health, three times its attack damage, twice its armor (default attributes) */
    @SuppressWarnings("unchecked")
    public static double strength(EntityType<?> type) {
        return STRENGTH.computeIfAbsent(type, k -> {
            if (!DefaultAttributes.hasSupplier(k)) return 0.0;
            AttributeSupplier a = DefaultAttributes.getSupplier((EntityType<? extends LivingEntity>) k);
            double hp = a.hasAttribute(Attributes.MAX_HEALTH) ? a.getBaseValue(Attributes.MAX_HEALTH) : 0;
            double atk = a.hasAttribute(Attributes.ATTACK_DAMAGE) ? a.getBaseValue(Attributes.ATTACK_DAMAGE) : 0;
            double armor = a.hasAttribute(Attributes.ARMOR) ? a.getBaseValue(Attributes.ARMOR) : 0;
            return hp + 3 * atk + 2 * armor;
        });
    }

    static double strength(String id) {
        ResourceLocation rl = ResourceLocation.tryParse(id);
        return rl == null ? 0 : BuiltInRegistries.ENTITY_TYPE.getOptional(rl).map(Danger::strength).orElse(0.0);
    }

    /** the mean of the strongest few */
    static double top(List<Double> values) {
        if (values.isEmpty()) return 0;
        double[] v = values.stream().mapToDouble(Double::doubleValue).sorted().toArray();
        int n = Math.min(TOP, v.length);
        double sum = 0;
        for (int i = 0; i < n; i++) sum += v[v.length - 1 - i];
        return sum / n;
    }

    static List<Double> monsters(Holder<Biome> b) {
        List<Double> out = new ArrayList<>();
        for (var sp : b.value().getMobSettings().getMobs(MobCategory.MONSTER).unwrap()) out.add(strength(sp.type));
        return out;
    }

    /** a value's rank among others: the share below it, ties counted half */
    static double rank(double x, double[] sorted) {
        if (sorted.length == 0) return 0;
        int below = 0, same = 0;
        for (double v : sorted) { if (v < x) below++; else if (v == x) same++; }
        return (below + same / 2.0) / sorted.length;
    }

    static double quantile(double[] sorted, double q) {
        if (sorted.length == 0) return 0;
        return sorted[Math.min(sorted.length - 1, (int) Math.floor(q * sorted.length))];
    }

    /** a dimension's share from the places it stands in: the Nether's or the End's biomes */
    static double dimension(Iterable<Holder<Biome>> biomes) {
        double d = 0;
        for (Holder<Biome> b : biomes) {
            if (b.is(BiomeTags.IS_END)) d = Math.max(d, END);
            else if (b.is(BiomeTags.IS_NETHER)) d = Math.max(d, NETHER);
        }
        return d;
    }

    static String dimName(double d) { return d == END ? "end" : d == NETHER ? "nether" : "overworld"; }

    private record Raw(String id, String dim, double dimBonus, double mobs, double loot, int pieces) {}

    /** every structure and biome of the registries (not only the ones this world's generator places), so the brackets are
     *  the mod set's and do not change with a world type */
    private static Table build(MinecraftServer s) {
        long t0 = System.nanoTime();
        Map<String, Raw> structures = new LinkedHashMap<>(), biomes = new LinkedHashMap<>();
        Map<Holder<Biome>, List<Double>> biomeMobs = new HashMap<>();
        for (Holder.Reference<Biome> b : s.registryAccess().registryOrThrow(Registries.BIOME).holders().toList()) {
            List<Double> m = monsters(b);
            biomeMobs.put(b, m);
            double d = dimension(List.of(b));
            String id = b.key().location().toString();
            biomes.put(id, new Raw(id, dimName(d), d, top(m), 0, 0));
        }
        for (Holder.Reference<Structure> h : s.registryAccess().registryOrThrow(Registries.STRUCTURE).holders().toList()) {
            ResourceLocation rid = h.key().location();
            if (!Destinations.eligible(s, rid)) continue;
            Structure st = h.value();
            StructureLoot.Found f = StructureLoot.of(s, rid);
            /* the biome with the median monsters stands for the structure's ground */
            List<Holder<Biome>> in = new ArrayList<>();
            st.biomes().forEach(in::add);
            if (in.isEmpty()) continue;
            in.sort((a, b) -> Double.compare(top(biomeMobs.getOrDefault(a, List.of())), top(biomeMobs.getOrDefault(b, List.of()))));
            List<Double> pool = new ArrayList<>(biomeMobs.getOrDefault(in.get(in.size() / 2), List.of()));
            for (var en : st.spawnOverrides().entrySet())
                if (en.getKey() == MobCategory.MONSTER) for (var sp : en.getValue().spawns().unwrap()) pool.add(strength(sp.type));
            for (String m : f.mobs()) pool.add(strength(m));
            for (String m : CODE_MOBS.getOrDefault(rid.toString(), List.of())) pool.add(strength(m));
            double d = dimension(in);
            int pieces = f.pieces() > 0 ? f.pieces() : CODE_PIECES.getOrDefault(rid.toString(), 0);
            structures.put(rid.toString(), new Raw(rid.toString(), dimName(d), d + KNOWN.getOrDefault(rid.toString(), 0.0), top(pool), LootValue.best(s, f.tables()), pieces));
        }
        double[] mobs = structures.values().stream().mapToDouble(Raw::mobs).sorted().toArray();
        double[] loot = structures.values().stream().mapToDouble(Raw::loot).filter(v -> v > 0).sorted().toArray();
        double[] size = structures.values().stream().filter(r -> r.pieces() > 0).mapToDouble(r -> Math.log1p(r.pieces())).sorted().toArray();
        Map<String, Double> scores = new HashMap<>();
        for (Raw r : structures.values())
            scores.put(r.id(), W_MOBS * rank(r.mobs(), mobs) + W_LOOT * lootRank(r, loot, mobs) + W_SIZE * sizeRank(r, size) + r.dimBonus());
        double[] sorted = scores.values().stream().mapToDouble(Double::doubleValue).sorted().toArray();
        double t2 = quantile(sorted, Q2), t3 = quantile(sorted, Q3);
        Map<String, Parts> outS = new LinkedHashMap<>(), outB = new LinkedHashMap<>();
        for (Raw r : structures.values()) {
            double sc = scores.get(r.id());
            int scored = sc >= t3 ? 3 : sc >= t2 ? 2 : 1;
            outS.put(r.id(), new Parts(r.id(), true, r.dim(), r.mobs(), r.loot(), r.pieces(), rank(r.mobs(), mobs), lootRank(r, loot, mobs),
                sizeRank(r, size), r.dimBonus(), sc, scored, ruled(scored, ResourceLocation.parse(r.id()), null)));
        }
        var biomeReg = s.registryAccess().registryOrThrow(Registries.BIOME);
        for (Raw r : biomes.values()) {
            double sc = W_MOBS * rank(r.mobs(), mobs) + r.dimBonus();
            int scored = Math.min(BIOME_CAP, sc >= t3 ? 3 : sc >= t2 ? 2 : 1);
            Holder<Biome> b = biomeReg.getHolder(ResourceLocation.parse(r.id())).map(x -> (Holder<Biome>) x).orElse(null);
            outB.put(r.id(), new Parts(r.id(), false, r.dim(), r.mobs(), 0, 0, rank(r.mobs(), mobs), 0, 0, r.dimBonus(), sc, scored, ruled(scored, null, b)));
        }
        int[] counts = new int[4];
        outS.values().forEach(p -> counts[p.tier()]++);
        RancherCompanion.LOG.info("[adventure] danger: {} structures (tiers 1/2/3: {}), {} biomes, thresholds {} / {}, {} ms", outS.size(),
            Arrays.toString(Arrays.copyOfRange(counts, 1, 4)), outB.size(), String.format("%.3f", t2), String.format("%.3f", t3), (System.nanoTime() - t0) / 1_000_000);
        return new Table(Map.copyOf(outS), Map.copyOf(outB), t2, t3);
    }

    /** the loot rank; a structure with no chest (the monument) takes its monsters' rank: its danger is its guards */
    static double lootRank(Raw r, double[] loot, double[] mobs) { return r.loot() > 0 ? rank(r.loot(), loot) : rank(r.mobs(), mobs); }

    /** the size rank; a structure built in code (no templates seen) stands in the middle */
    static double sizeRank(Raw r, double[] size) { return r.pieces() > 0 ? rank(Math.log1p(r.pieces()), size) : 0.5; }

    /** the datapack rules' word on a tier: a set tier, a range, then an offset */
    static int ruled(int tier, ResourceLocation structure, Holder<Biome> biome) {
        int t = tier;
        for (AdventureRules.Rule r : AdventureRules.all()) {
            if (structure != null ? !r.namesStructure(structure) : !r.covers(null, biome)) continue;
            if (r.minTier > 0) t = Math.max(t, r.minTier);
            if (r.maxTier > 0) t = Math.min(t, r.maxTier);
            t += r.tierOffset;
        }
        return Math.max(1, Math.min(3, t));
    }

    /** the debug print: one line per destination, structures by score, then the plain biomes */
    public static List<String> lines(Table t) {
        List<String> out = new ArrayList<>();
        List<Parts> all = new ArrayList<>(t.structures().values());
        all.sort((a, b) -> Double.compare(b.score(), a.score()));
        List<Parts> plain = new ArrayList<>(t.biomes().values());
        plain.sort((a, b) -> Double.compare(b.score(), a.score()));
        all.addAll(plain);
        for (Parts p : all) out.add(String.format("%s %s tier %d%s: score %.3f = mobs %.2f (%.0f) + loot %.2f (%.1f) + size %.2f (%d) + dimension/known %.2f",
            p.structure() ? "structure" : "biome", p.id(), p.tier(), p.tier() != p.scored() ? " (scored " + p.scored() + ")" : "", p.score(),
            p.mobs(), p.mobRaw(), p.loot(), p.lootRaw(), p.size(), p.pieces(), p.dim()));
        return out;
    }
}
