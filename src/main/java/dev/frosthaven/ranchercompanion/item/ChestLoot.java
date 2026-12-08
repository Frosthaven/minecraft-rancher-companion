package dev.frosthaven.ranchercompanion.item;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.frosthaven.ranchercompanion.RancherCompanion;
import it.unimi.dsi.fastutil.objects.ObjectArrayList;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.alchemy.Potion;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeManager;
import net.minecraft.world.level.storage.loot.LootContext;
import net.minecraft.world.level.storage.loot.predicates.LootItemCondition;
import net.minecraft.world.level.storage.loot.predicates.LootItemConditionType;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.brewing.BrewingRecipe;
import net.neoforged.neoforge.common.brewing.IBrewingRecipe;
import net.neoforged.neoforge.common.loot.IGlobalLootModifier;
import net.neoforged.neoforge.common.loot.LootModifier;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries;

/**
 * Drekki tonics and potions in structure chests (spec, Pairing and tonics: in chests; Shane, 2026-11-28): a chest roll
 * gains one of them at {@code chance}, the rate Iron's Spells gives its uncommon ink in an ordinary structure chest
 * (3.16.3: 10% for two rolls of its poor ink table, uncommon 10 of 50: 3.6% of chests). The pool is worked out from the
 * recipes on each start and reload: every Drekki tonic and every Drekki potion that some recipe makes (the brewing stand,
 * a crafting or Create recipe), so a new one joins once it has a recipe; one without (an unbuilt tonic) stays out.
 * A Lootr chest rolls its structure's table for each player, so each player gets their own roll. The chests:
 * {@link ChestTable}, any chest loot table; the pack can change all of it (chance, extra or excluded tables, the two
 * in-between potions) in data/rancher_companion/loot_modifiers/chest_tonics.json.
 */
public final class ChestLoot extends LootModifier {
    public static final MapCodec<ChestLoot> CODEC = RecordCodecBuilder.mapCodec(i -> codecStart(i)
        .and(Codec.floatRange(0, 1).fieldOf("chance").forGetter(m -> m.chance))
        .and(Codec.BOOL.optionalFieldOf("in_between_potions", true).forGetter(m -> m.inBetween))
        .apply(i, ChestLoot::new));

    private final float chance;
    /** the Potions of Distance and Twilight, the steps to Horizons (they do nothing themselves) */
    private final boolean inBetween;

    public ChestLoot(LootItemCondition[] conditions, float chance, boolean inBetween) {
        super(conditions);
        this.chance = chance;
        this.inBetween = inBetween;
    }

    @Override
    protected ObjectArrayList<ItemStack> doApply(ObjectArrayList<ItemStack> loot, LootContext ctx) {
        if (ctx.getRandom().nextFloat() >= chance) return loot;
        List<ItemStack> pool = pool(ctx.getLevel().getServer(), inBetween);
        if (!pool.isEmpty()) loot.add(pick(pool, ctx.getRandom().nextInt(weights(pool))).copy());
        return loot;
    }

    @Override
    public MapCodec<? extends IGlobalLootModifier> codec() { return CODEC; }

    // ---- the pool ----

    private static RecipeManager cachedFor;
    private static List<ItemStack> cached = List.of();

    /** every Drekki tonic and potion some recipe makes; worked out again when the recipes change (a reload) */
    public static List<ItemStack> pool(MinecraftServer s, boolean inBetween) {
        RecipeManager rm = s.getRecipeManager();
        if (rm != cachedFor) {
            List<ItemStack> out = new ArrayList<>();
            for (var t : DrekkiItems.TONICS) { ItemStack st = new ItemStack(t.get()); if (made(s, st)) out.add(st); }
            for (var t : DrekkiItems.STAT_TONICS) { ItemStack st = new ItemStack(t.get()); if (made(s, st)) out.add(st); }
            for (var p : DrekkiPotions.POTIONS.getEntries()) { ItemStack st = DrekkiPotions.stack(p); if (made(s, st)) out.add(st); }
            cached = List.copyOf(out);
            cachedFor = rm;
            RancherCompanion.LOG.info("[chest loot] Drekki tonics and potions in structure chests: {}", cached.stream().map(st -> st.getHoverName().getString()).toList());
        }
        if (inBetween) return cached;
        return cached.stream().filter(st -> DrekkiPotions.step(st) == 0 || DrekkiPotions.step(st) == 3).toList();
    }

    /** a pick's weight: a stat tonic (item/StatTonics) a quarter of any other tonic or potion (Shane, 2026-12-08: the eight
     *  together are 2 units on top of the others' one each, so the older ones stay nearly as common) */
    public static final int WEIGHT = 4, STAT_WEIGHT = 1;

    public static int weight(ItemStack st) { return StatTonics.favor(st) != null ? STAT_WEIGHT : WEIGHT; }

    public static int weights(List<ItemStack> pool) { int w = 0; for (ItemStack st : pool) w += weight(st); return w; }

    /** the item at this point of the pool's weights */
    public static ItemStack pick(List<ItemStack> pool, int at) {
        for (ItemStack st : pool) { at -= weight(st); if (at < 0) return st; }
        return pool.get(pool.size() - 1);
    }

    /** some recipe makes it: a brewing-stand mix or brewing recipe, or any recipe of the recipe manager (crafting, Create) */
    static boolean made(MinecraftServer s, ItemStack st) {
        var brewing = s.potionBrewing();
        Holder<Potion> potion = st.getOrDefault(DataComponents.POTION_CONTENTS, PotionContents.EMPTY).potion().orElse(null);
        if (potion != null && brewing.isBrewablePotion(potion)) return true;
        for (IBrewingRecipe r : brewing.getRecipes()) if (r instanceof BrewingRecipe b && same(b.getOutput(), st)) return true;
        for (RecipeHolder<?> h : s.getRecipeManager().getRecipes()) {
            ItemStack out;
            try { out = h.value().getResultItem(s.registryAccess()); } catch (RuntimeException e) { continue; }
            if (same(out, st)) return true;
        }
        return false;
    }

    private static boolean same(ItemStack a, ItemStack b) {
        return !a.isEmpty() && a.is(b.getItem()) && (!b.has(DataComponents.POTION_CONTENTS)
            || java.util.Objects.equals(a.get(DataComponents.POTION_CONTENTS), b.get(DataComponents.POTION_CONTENTS)));
    }

    // ---- which tables are chests ----

    /** a structure chest's table: one that says it is chest loot ("type": "minecraft:chest", as every structure mod's
     *  chests in the pack do, whatever the name), or has "chest" in its name, or is one of {@code tables}; never one of
     *  {@code except} */
    public record ChestTable(List<ResourceLocation> tables, List<ResourceLocation> except) implements LootItemCondition {
        public static final MapCodec<ChestTable> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
            ResourceLocation.CODEC.listOf().optionalFieldOf("tables", List.of()).forGetter(ChestTable::tables),
            ResourceLocation.CODEC.listOf().optionalFieldOf("except", List.of()).forGetter(ChestTable::except)
        ).apply(i, ChestTable::new));

        @Override
        public boolean test(LootContext ctx) {
            ResourceLocation id = ctx.getQueriedLootTableId();
            if (id == null || except.contains(id)) return false;
            if (id.getPath().contains("chest") || tables.contains(id)) return true;
            var table = ctx.getLevel().getServer().reloadableRegistries().getLootTable(net.minecraft.resources.ResourceKey.create(Registries.LOOT_TABLE, id));
            return table.getParamSet() == net.minecraft.world.level.storage.loot.parameters.LootContextParamSets.CHEST;
        }

        @Override
        public LootItemConditionType getType() { return CHEST_TABLE.get(); }
    }

    // ---- registration ----

    private static final DeferredRegister<MapCodec<? extends IGlobalLootModifier>> MODIFIERS = DeferredRegister.create(NeoForgeRegistries.Keys.GLOBAL_LOOT_MODIFIER_SERIALIZERS, RancherCompanion.ID);
    private static final DeferredRegister<LootItemConditionType> CONDITIONS = DeferredRegister.create(Registries.LOOT_CONDITION_TYPE, RancherCompanion.ID);
    public static final DeferredHolder<MapCodec<? extends IGlobalLootModifier>, MapCodec<ChestLoot>> CHEST_TONICS = MODIFIERS.register("chest_tonics", () -> CODEC);
    /** a drekki site's chest: one more whole roll of a chest table (SiteLoot) */
    public static final DeferredHolder<MapCodec<? extends IGlobalLootModifier>, MapCodec<SiteLoot>> SITE_EXTRAS = MODIFIERS.register("site_extras", () -> SiteLoot.CODEC);
    public static final DeferredHolder<LootItemConditionType, LootItemConditionType> CHEST_TABLE = CONDITIONS.register("chest_table", () -> new LootItemConditionType(ChestTable.CODEC));

    public static void register(IEventBus modBus) {
        MODIFIERS.register(modBus);
        CONDITIONS.register(modBus);
    }
}
