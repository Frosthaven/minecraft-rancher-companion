package dev.frosthaven.ranchercompanion.test;

import static dev.frosthaven.ranchercompanion.test.AdventureKit.s;

import com.google.gson.JsonParser;
import dev.frosthaven.ranchercompanion.RancherCompanion;
import dev.frosthaven.ranchercompanion.adventure.AdventureRules;
import dev.frosthaven.ranchercompanion.adventure.Hazard;
import dev.frosthaven.ranchercompanion.adventure.loot.Balance;
import dev.frosthaven.ranchercompanion.adventure.loot.LootRolls;
import dev.frosthaven.ranchercompanion.adventure.loot.LootSafety;
import dev.frosthaven.ranchercompanion.adventure.loot.StructureLoot;
import java.util.List;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.storage.loot.LootTable;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** Adventure loot (spec, "Drekki Adventure Board": loot): the structure map, real rolls, the deny list and tier gate,
 *  tables that need the world, a broken table, and an admin's datapack rule. */
@GameTestHolder(RancherCompanion.ID)
@PrefixGameTestTemplate(false)
public final class AdventureLootTests {
    private AdventureLootTests() {}

    static ResourceLocation mc(String path) { return ResourceLocation.withDefaultNamespace(path); }

    @GameTest(template = "field", batch = "adventure")
    public static void vanillaStructuresMapToTheirChestsAndRollItems(GameTestHelper t) {
        var map = StructureLoot.get(s(t));
        var pyramid = StructureLoot.of(s(t), mc("desert_pyramid"));
        t.assertTrue(pyramid.source() == StructureLoot.Source.CODE && pyramid.tables().contains(mc("chests/desert_pyramid")), "the pyramid from the code list");
        var village = StructureLoot.of(s(t), mc("village_plains"));
        t.assertTrue(village.source() == StructureLoot.Source.TEMPLATE && !village.tables().isEmpty(), "a village from its templates: " + village.tables());
        t.assertTrue(StructureLoot.of(s(t), mc("swamp_hut")).tables().isEmpty(), "a swamp hut holds no chest");
        List<ItemStack> got = LootRolls.chest(t.getLevel(), Vec3.atCenterOf(t.absolutePos(new net.minecraft.core.BlockPos(2, 1, 2))), mc("chests/desert_pyramid"), 42);
        t.assertTrue(!got.isEmpty(), "a real roll gives items");
        t.assertTrue(map.size() > 30, "every structure is mapped: " + map.size());
        t.succeed();
    }

    @GameTest(template = "field", batch = "adventure")
    public static void theDenyListAndTheTierGateHold(GameTestHelper t) {
        List<ItemStack> rolled = List.of(new ItemStack(Items.ENCHANTED_GOLDEN_APPLE), new ItemStack(Items.NETHERITE_SWORD), new ItemStack(Items.ZOMBIE_SPAWN_EGG),
            new ItemStack(Items.WARD_ARMOR_TRIM_SMITHING_TEMPLATE), new ItemStack(Items.BREAD, 3), new ItemStack(Items.BREAD, 2));
        List<ItemStack> two = Balance.filter(rolled, 2, List.of(), 0), three = Balance.filter(rolled, 3, List.of(), 0);
        t.assertTrue(two.size() == 1 && two.get(0).is(Items.BREAD) && two.get(0).getCount() == 5, "tier 2: only bread, merged: " + two);
        t.assertTrue(three.size() == 2 && three.stream().anyMatch(i -> i.is(Items.WARD_ARMOR_TRIM_SMITHING_TEMPLATE)), "tier 3: the rare template too");
        List<ItemStack> many = new java.util.ArrayList<>();
        for (int i = 0; i < 40; i++) many.add(new ItemStack(Items.DIAMOND_SWORD));
        t.assertTrue(Balance.filter(many, 1, List.of(), 0).size() == Balance.STACKS[0], "the stack cap per quest");
        t.succeed();
    }

    @GameTest(template = "field", batch = "adventure")
    public static void tablesThatNeedTheWorldAreCleanedAndABrokenTableFailsSoft(GameTestHelper t) {
        var raw = s(t).reloadableRegistries().getLootTable(ResourceKey.create(Registries.LOOT_TABLE, mc("chests/shipwreck_map")));
        var json = LootTable.DIRECT_CODEC.encodeStart(s(t).reloadableRegistries().get().createSerializationContext(com.mojang.serialization.JsonOps.INSTANCE), raw).result().orElseThrow();
        t.assertTrue(json.toString().contains("exploration_map"), "setup: the shipwreck map table makes an explorer map");
        var clean = LootSafety.json(s(t), mc("chests/shipwreck_map"));
        t.assertTrue(clean.isPresent() && !clean.get().toString().contains("exploration_map"), "the map entry is dropped, the rest kept");
        t.assertTrue(LootRolls.chest(t.getLevel(), Vec3.ZERO, ResourceLocation.fromNamespaceAndPath("rancher_companion", "no/such_table"), 1).isEmpty(), "a missing table gives nothing");
        t.succeed();
    }

    @GameTest(template = "field", batch = "adventure")
    public static void aDatapackRuleDeniesAddsAndDisables(GameTestHelper t) {
        var rule = AdventureRules.parse(JsonParser.parseString("""
            {"targets": ["minecraft:desert_pyramid"], "deny": ["minecraft:bone"], "hazards_add": ["webs"], "max_tier": 2,
             "items": [{"item": "minecraft:emerald", "count": 3, "weight": 5}]}""").getAsJsonObject());
        AdventureRules.setForTest(List.of(rule));
        var rules = AdventureRules.of(mc("desert_pyramid"), null);
        t.assertTrue(rules.size() == 1 && rules.get(0).add.contains(Hazard.WEBS) && rules.get(0).maxTier == 2 && rules.get(0).items.get(0).count() == 3, "the rule reads and covers it");
        t.assertTrue(Balance.denied(new ItemStack(Items.BONE), rules) && !Balance.denied(new ItemStack(Items.BONE), List.of()), "its deny list holds");
        t.assertTrue(AdventureRules.of(mc("igloo"), null).isEmpty(), "other places untouched");
        AdventureRules.setForTest(List.of());
        t.succeed();
    }

    /** every biome's gathering stop gives something on every seed, its pool's items all exist, and a fight always yields
     *  (Tuning.finds counts one stack a fight and a gathering roll): QuestLoot.roll on a two-stop route, 40 seeds a biome, every registered biome */
    @GameTest(template = "field", batch = "adventure", timeoutTicks = 400)
    public static void gatheringAndFightsNeverComeBackEmpty(GameTestHelper t) {
        for (var p : dev.frosthaven.ranchercompanion.adventure.loot.GatherPool.POOLS)
            for (var e : p.entries()) t.assertTrue(net.minecraft.core.registries.BuiltInRegistries.ITEM.containsKey(ResourceLocation.parse(e.item())), "a pool item exists: " + e.item());
        Vec3 at = Vec3.atCenterOf(t.absolutePos(new net.minecraft.core.BlockPos(2, 1, 2)));
        List<String> biomes = s(t).registryAccess().registryOrThrow(Registries.BIOME).keySet().stream().map(ResourceLocation::toString).sorted().toList();
        int rolls = 0;
        for (String biome : biomes)
            for (int tier = 1; tier <= 3; tier++) {
                var gather = new dev.frosthaven.ranchercompanion.adventure.Route.Node(dev.frosthaven.ranchercompanion.adventure.Route.NodeType.GATHER, biome, 0, List.of());
                var fight = new dev.frosthaven.ranchercompanion.adventure.Route.Node(dev.frosthaven.ranchercompanion.adventure.Route.NodeType.FIGHT, biome, 0, List.of());
                var q = new dev.frosthaven.ranchercompanion.adventure.Route.Quest(0, "minecraft:overworld", null, biome, tier, List.of(gather, fight), 1000);
                var steps = List.of(step(0), step(1));
                var tl = new dev.frosthaven.ranchercompanion.adventure.Route.Timeline(steps, true, 1000, new float[]{20}, new int[]{0}, new boolean[1], new boolean[1]);
                for (long seed = 0; seed < 40; seed++) {
                    var loot = dev.frosthaven.ranchercompanion.adventure.loot.QuestLoot.roll(t.getLevel(), at, q, tl, seed * 7919 + tier);
                    t.assertTrue(!loot.get(0).isEmpty(), "a gathering stop in " + biome + " gave nothing, seed " + seed);
                    t.assertTrue(!loot.get(1).isEmpty(), "a fight in " + biome + " gave nothing, seed " + seed);
                    rolls++;
                }
            }
        RancherCompanion.LOG.info("[adventure gather] {} biomes, {} two-stop rolls, none empty", biomes.size(), rolls);
        t.succeed();
    }

    static dev.frosthaven.ranchercompanion.adventure.Route.Step step(int node) {
        return new dev.frosthaven.ranchercompanion.adventure.Route.Step(node, 10L * (node + 1), true, 0, new boolean[1], new float[1], new int[1], 0, List.of());
    }
}
