package dev.frosthaven.ranchercompanion.adventure.loot;

import java.util.List;
import java.util.Locale;
import java.util.SplittableRandom;

/**
 * What a gathering stop picks up (spec, "Drekki Adventure Board": loot): plants, seeds, berries, mushrooms and flowers
 * that fit the stop's biome, one stack a roll, never nothing. Pure: biome ids in, item ids out. The pool is found by
 * the biome id's words (so modded biomes named like vanilla ones fit too); a biome no pool names takes the meadow's.
 */
public final class GatherPool {
    private GatherPool() {}

    /** one entry: an item id, its count range and its weight */
    public record Entry(String item, int min, int max, int weight) {}

    /** a pool: the words a biome id must hold (any of them) and its entries */
    public record Pool(String name, List<String> words, List<Entry> entries) {}

    private static Entry e(String item, int min, int max, int weight) { return new Entry("minecraft:" + item, min, max, weight); }

    /** in match order: the first pool with a word in the biome id's path wins */
    public static final List<Pool> POOLS = List.of(
        new Pool("crimson", List.of("crimson"), List.of(e("crimson_fungus", 1, 2, 4), e("crimson_roots", 1, 3, 3), e("weeping_vines", 1, 3, 2), e("nether_wart", 1, 2, 1))),
        new Pool("warped", List.of("warped"), List.of(e("warped_fungus", 1, 2, 4), e("warped_roots", 1, 3, 3), e("twisting_vines", 1, 3, 2), e("nether_sprouts", 1, 4, 2))),
        new Pool("nether", List.of("nether", "basalt", "soul_sand", "hell"), List.of(e("nether_wart", 1, 3, 3), e("brown_mushroom", 1, 2, 2), e("red_mushroom", 1, 2, 2), e("glowstone_dust", 1, 3, 1))),
        new Pool("end", List.of("end_", "the_end", "chorus"), List.of(e("chorus_fruit", 1, 4, 5), e("chorus_flower", 1, 1, 1))),
        new Pool("mushroom", List.of("mushroom"), List.of(e("red_mushroom", 1, 3, 3), e("brown_mushroom", 1, 3, 3))),
        new Pool("lush", List.of("lush"), List.of(e("glow_berries", 1, 4, 4), e("moss_block", 1, 2, 2), e("azalea", 1, 1, 1), e("small_dripleaf", 1, 2, 1), e("spore_blossom", 1, 1, 1))),
        new Pool("cave", List.of("cave", "deep_dark", "dripstone", "underground"), List.of(e("glow_lichen", 1, 3, 3), e("brown_mushroom", 1, 2, 2), e("red_mushroom", 1, 2, 1), e("pointed_dripstone", 1, 2, 1))),
        new Pool("mangrove", List.of("mangrove"), List.of(e("mangrove_propagule", 1, 2, 3), e("lily_pad", 1, 2, 2), e("vine", 1, 3, 2), e("brown_mushroom", 1, 2, 1))),
        new Pool("swamp", List.of("swamp", "marsh", "bog", "bayou", "fen"), List.of(e("lily_pad", 1, 3, 3), e("blue_orchid", 1, 2, 2), e("vine", 1, 3, 2), e("brown_mushroom", 1, 2, 2), e("sugar_cane", 1, 3, 1))),
        new Pool("jungle", List.of("jungle", "bamboo", "rainforest", "tropic"), List.of(e("cocoa_beans", 1, 3, 3), e("melon_slice", 1, 4, 3), e("bamboo", 1, 4, 2), e("jungle_sapling", 1, 1, 1))),
        new Pool("cherry", List.of("cherry", "blossom"), List.of(e("pink_petals", 1, 4, 4), e("cherry_sapling", 1, 1, 1), e("wheat_seeds", 1, 3, 1))),
        new Pool("badlands", List.of("badlands", "mesa", "canyon"), List.of(e("dead_bush", 1, 2, 3), e("cactus", 1, 2, 2), e("red_sand", 2, 4, 1))),
        new Pool("desert", List.of("desert", "dune", "sand", "arid", "wasteland"), List.of(e("cactus", 1, 3, 3), e("dead_bush", 1, 2, 3), e("sugar_cane", 1, 2, 1))),
        new Pool("frozen", List.of("frozen", "ice", "snowy", "glacier", "tundra", "jagged", "frost"), List.of(e("snowball", 2, 4, 3), e("sweet_berries", 1, 3, 2), e("spruce_sapling", 1, 1, 1), e("fern", 1, 2, 1))),
        new Pool("taiga", List.of("taiga", "grove", "pine", "spruce", "boreal", "conifer"), List.of(e("sweet_berries", 1, 4, 4), e("fern", 1, 2, 2), e("spruce_sapling", 1, 1, 1), e("brown_mushroom", 1, 2, 1))),
        new Pool("ocean", List.of("ocean", "sea", "reef", "coral"), List.of(e("kelp", 1, 4, 4), e("seagrass", 1, 3, 3), e("sea_pickle", 1, 2, 1))),
        new Pool("shore", List.of("river", "beach", "shore", "lake", "stream", "coast"), List.of(e("sugar_cane", 1, 3, 3), e("kelp", 1, 3, 2), e("clay_ball", 1, 4, 2), e("seagrass", 1, 2, 1))),
        new Pool("savanna", List.of("savanna", "steppe", "shrub", "prairie"), List.of(e("wheat_seeds", 1, 4, 3), e("acacia_sapling", 1, 1, 1), e("short_grass", 1, 2, 2), e("melon_seeds", 1, 2, 1))),
        new Pool("dark_forest", List.of("dark_forest", "roofed", "pale"), List.of(e("red_mushroom", 1, 2, 2), e("brown_mushroom", 1, 2, 2), e("apple", 1, 2, 2), e("dark_oak_sapling", 1, 1, 1))),
        new Pool("flower", List.of("flower", "meadow", "sunflower", "field", "garden"), List.of(e("dandelion", 1, 3, 2), e("poppy", 1, 3, 2), e("cornflower", 1, 2, 2), e("oxeye_daisy", 1, 2, 2), e("allium", 1, 2, 1), e("wheat_seeds", 1, 3, 1))),
        new Pool("forest", List.of("forest", "birch", "wood", "grove"), List.of(e("apple", 1, 3, 3), e("oak_sapling", 1, 1, 1), e("brown_mushroom", 1, 2, 1), e("lily_of_the_valley", 1, 2, 1), e("sweet_berries", 1, 2, 1))),
        new Pool("hills", List.of("hill", "mountain", "peak", "slope", "highland", "windswept", "plateau"), List.of(e("fern", 1, 2, 2), e("sweet_berries", 1, 3, 2), e("spruce_sapling", 1, 1, 1), e("snowball", 1, 3, 1))),
        new Pool("plains", List.of("plains", "grass"), List.of(e("wheat_seeds", 1, 4, 3), e("dandelion", 1, 2, 2), e("poppy", 1, 2, 2), e("pumpkin_seeds", 1, 2, 1))));

    /** a biome no pool names */
    public static final Pool ANY = new Pool("any", List.of(), List.of(e("wheat_seeds", 1, 3, 3), e("dandelion", 1, 2, 2), e("poppy", 1, 2, 2), e("apple", 1, 2, 1)));

    /** the pool of a biome id ("minecraft:dark_forest", "mymod:misty_bog") */
    public static Pool of(String biome) {
        String path = biome == null ? "" : biome.toLowerCase(Locale.ROOT);
        int colon = path.indexOf(':');
        if (colon >= 0) path = path.substring(colon + 1);
        for (Pool p : POOLS) for (String w : p.words()) if (path.contains(w)) return p;
        return ANY;
    }

    /** one roll: an entry of the biome's pool by weight and its count */
    public record Pick(String item, int count) {}

    public static Pick pick(String biome, SplittableRandom r) {
        List<Entry> l = of(biome).entries();
        int sum = 0;
        for (Entry x : l) sum += x.weight();
        int k = r.nextInt(sum);
        for (Entry x : l) {
            k -= x.weight();
            if (k < 0) return new Pick(x.item(), x.min() + r.nextInt(x.max() - x.min() + 1));
        }
        Entry x = l.get(0);
        return new Pick(x.item(), x.min());
    }
}
