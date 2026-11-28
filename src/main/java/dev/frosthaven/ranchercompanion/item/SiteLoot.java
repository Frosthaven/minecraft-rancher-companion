package dev.frosthaven.ranchercompanion.item;

import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import it.unimi.dsi.fastutil.objects.ObjectArrayList;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.storage.loot.LootContext;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.LootTable;
import net.minecraft.world.level.storage.loot.parameters.LootContextParamSets;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.level.storage.loot.predicates.LootItemCondition;
import net.neoforged.neoforge.common.loot.IGlobalLootModifier;
import net.neoforged.neoforge.common.loot.LootModifier;

/**
 * A drekki site's chest (rancher_companion:chests/drekki_site; Shane, 2026-11-28: "more than drekki loot", as an airship's
 * chests): besides its drekki supplies, one whole roll of another chest table, the dungeon's by default. That roll is the
 * table's own full roll, so what other mods add to dungeon chests (their loot modifiers, our tonics too) comes with it,
 * which a table nested inside ours would not get.
 */
public final class SiteLoot extends LootModifier {
    public static final MapCodec<SiteLoot> CODEC = RecordCodecBuilder.mapCodec(i -> codecStart(i)
        .and(ResourceLocation.CODEC.fieldOf("table").forGetter(m -> m.table))
        .apply(i, SiteLoot::new));

    private final ResourceLocation table;

    public SiteLoot(LootItemCondition[] conditions, ResourceLocation table) {
        super(conditions);
        this.table = table;
    }

    @Override
    protected ObjectArrayList<ItemStack> doApply(ObjectArrayList<ItemStack> loot, LootContext ctx) {
        var level = ctx.getLevel();
        LootTable extra = level.getServer().reloadableRegistries().getLootTable(ResourceKey.create(Registries.LOOT_TABLE, table));
        if (extra == LootTable.EMPTY || !ctx.hasParam(LootContextParams.ORIGIN)) return loot;
        LootParams.Builder p = new LootParams.Builder(level).withParameter(LootContextParams.ORIGIN, ctx.getParam(LootContextParams.ORIGIN)).withLuck(ctx.getLuck());
        if (ctx.hasParam(LootContextParams.THIS_ENTITY)) p.withParameter(LootContextParams.THIS_ENTITY, ctx.getParam(LootContextParams.THIS_ENTITY));
        loot.addAll(extra.getRandomItems(p.create(LootContextParamSets.CHEST), ctx.getRandom().nextLong()));
        return loot;
    }

    @Override
    public MapCodec<? extends IGlobalLootModifier> codec() { return CODEC; }
}
