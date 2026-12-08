package dev.frosthaven.ranchercompanion.test;

import dev.frosthaven.ranchercompanion.RancherCompanion;
import dev.frosthaven.ranchercompanion.item.ChestLoot;
import dev.frosthaven.ranchercompanion.item.DrekkiItems;
import dev.frosthaven.ranchercompanion.item.DrekkiPotions;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.LootTable;
import net.minecraft.world.level.storage.loot.parameters.LootContextParamSets;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * Drekki tonics and potions in structure chests (item/ChestLoot): the pool is the tonics and potions some recipe makes,
 * a chest roll (the game's chest fill, as Lootr calls it per player) gains one at about 3.6%, every one of them turns up,
 * and a table that is no chest never gets one.
 */
@GameTestHolder(RancherCompanion.ID)
@PrefixGameTestTemplate(false)
public final class ChestLootTests {
    private ChestLootTests() {}

    private static LootTable table(GameTestHelper t, String id) {
        return t.getLevel().getServer().reloadableRegistries().getLootTable(ResourceKey.create(Registries.LOOT_TABLE, ResourceLocation.parse(id)));
    }

    /** a drekki tonic or potion's name, or null */
    private static String drekki(ItemStack st) {
        boolean tonic = DrekkiItems.TONICS.stream().anyMatch(x -> st.is(x.get())) || DrekkiItems.STAT_TONICS.stream().anyMatch(x -> st.is(x.get()));
        return tonic || DrekkiPotions.step(st) > 0 ? st.getHoverName().getString() : null;
    }

    @GameTest(template = "floor")
    public static void thePoolIsWhatRecipesMake(GameTestHelper t) {
        List<String> pool = ChestLoot.pool(t.getLevel().getServer(), true).stream().map(ItemStack::getHoverName).map(c -> c.getString()).sorted().toList();
        /* the brewed tonics (Heirloom, Starlight, Potential, Visions, Mind's Eye, Unstable Knowledge) and the three potions; never an unbuilt tonic
           (Bloodline, Clean Slate, Purity, Rarity: no recipe) */
        List<String> want = new java.util.ArrayList<>();
        for (int i : new int[]{1, 3, 6, 7, 8, 9}) want.add(new ItemStack(DrekkiItems.TONICS.get(i).get()).getHoverName().getString());
        for (var p : List.of(DrekkiPotions.DISTANCE, DrekkiPotions.TWILIGHT, DrekkiPotions.HORIZONS)) want.add(DrekkiPotions.stack(p).getHoverName().getString());
        for (var st : DrekkiItems.STAT_TONICS) want.add(new ItemStack(st.get()).getHoverName().getString());  /* the eight stat tonics, a quarter weight each */
        want = want.stream().sorted().toList();
        t.assertTrue(pool.equals(want), "the brewed tonics, the three potions and the stat tonics, no unbuilt tonic: " + pool);
        t.assertTrue(ChestLoot.weights(ChestLoot.pool(t.getLevel().getServer(), true)) == 9 * ChestLoot.WEIGHT + 8 * ChestLoot.STAT_WEIGHT, "9 at full weight, 8 at a quarter");
        t.assertTrue(ChestLoot.pool(t.getLevel().getServer(), false).size() == want.size() - 2, "without the two in-between potions");
        t.succeed();
    }

    @GameTest(template = "floor", timeoutTicks = 400)
    public static void aChestRollGainsOneAtTheInkRate(GameTestHelper t) {
        LootTable dungeon = table(t, "minecraft:chests/simple_dungeon");
        int rolls = 12000, with = 0;  /* a stat tonic is 1 in 44 of the picks: every one shows within 12,000 chests */
        Map<String, Integer> seen = new HashMap<>();
        for (int i = 0; i < rolls; i++) {
            SimpleContainer box = new SimpleContainer(27);
            LootParams p = new LootParams.Builder(t.getLevel()).withParameter(LootContextParams.ORIGIN, t.absoluteVec(net.minecraft.world.phys.Vec3.ZERO)).create(LootContextParamSets.CHEST);
            dungeon.fill(box, p, t.getLevel().random.nextLong());
            boolean any = false;
            for (int s = 0; s < box.getContainerSize(); s++) { String n = drekki(box.getItem(s)); if (n != null) { any = true; seen.merge(n, 1, Integer::sum); } }
            if (any) with++;
        }
        double rate = with / (double) rolls;
        t.assertTrue(rate > 0.024 && rate < 0.048, "about 3.6% of chests (sd 0.3%): " + rate);
        int all = ChestLoot.pool(t.getLevel().getServer(), true).size();
        t.assertTrue(seen.size() == all, "every one of the " + all + " turns up: " + seen);

        LootTable stone = table(t, "minecraft:blocks/stone");
        for (int i = 0; i < 1000; i++) {
            LootParams p = new LootParams.Builder(t.getLevel()).withParameter(LootContextParams.ORIGIN, t.absoluteVec(net.minecraft.world.phys.Vec3.ZERO))
                .withParameter(LootContextParams.BLOCK_STATE, Blocks.STONE.defaultBlockState()).withParameter(LootContextParams.TOOL, new ItemStack(net.minecraft.world.item.Items.IRON_PICKAXE))
                .create(LootContextParamSets.BLOCK);
            for (ItemStack st : stone.getRandomItems(p)) if (drekki(st) != null) { t.fail("a block's drops gained " + drekki(st)); return; }
        }
        t.succeed();
    }

    /** the drekki sites' chest (one at every graveyard and stable; Shane, 2026-11-28): it rolls 3 to 6 drekki stacks (spread
     *  over more slots by the fill) and one whole dungeon chest roll (item/SiteLoot), and the
     *  tonic pool reaches it too (its id names a chest) */
    @GameTest(template = "floor", timeoutTicks = 200)
    public static void theDrekkiSiteChestRolls(GameTestHelper t) {
        LootTable site = table(t, RancherCompanion.ID + ":chests/drekki_site");
        t.assertTrue(site != LootTable.EMPTY, "the table loads");
        int drekki = 0, dungeon = 0;
        var dungeonOnly = java.util.Set.of(net.minecraft.world.item.Items.GUNPOWDER, net.minecraft.world.item.Items.ROTTEN_FLESH, net.minecraft.world.item.Items.SADDLE,
            net.minecraft.world.item.Items.IRON_INGOT, net.minecraft.world.item.Items.REDSTONE, net.minecraft.world.item.Items.GOLDEN_APPLE);
        for (int i = 0; i < 2000; i++) {
            SimpleContainer box = new SimpleContainer(27);
            LootParams p = new LootParams.Builder(t.getLevel()).withParameter(LootContextParams.ORIGIN, t.absoluteVec(net.minecraft.world.phys.Vec3.ZERO)).create(LootContextParamSets.CHEST);
            site.fill(box, p, t.getLevel().random.nextLong());
            int stacks = 0;
            boolean fromDungeon = false;
            for (int s = 0; s < box.getContainerSize(); s++) if (!box.getItem(s).isEmpty()) {
                stacks++;
                if (drekki(box.getItem(s)) != null) drekki++;
                if (dungeonOnly.contains(box.getItem(s).getItem())) fromDungeon = true;
            }
            if (fromDungeon) dungeon++;
            if (stacks < 3) { t.fail("at least 3 stacks (the fill splits them across slots): " + stacks); return; }
        }
        t.assertTrue(drekki > 20 && drekki < 160, "a tonic or potion in about 3.6% of them (the dungeon roll's chance, not twice): " + drekki);
        t.assertTrue(dungeon > 1500, "a whole dungeon chest's roll too, so other mods' dungeon loot comes along: " + dungeon + " of 2000");
        t.succeed();
    }
}
