package dev.frosthaven.ranchercompanion.item;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.frosthaven.ranchercompanion.RancherCompanion;
import dev.frosthaven.ranchercompanion.ranch.Wild;
import it.unimi.dsi.fastutil.objects.ObjectArrayList;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.monster.PatrollingMonster;
import net.minecraft.world.entity.raid.Raider;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.storage.loot.LootContext;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.level.storage.loot.predicates.LootItemCondition;
import net.minecraft.world.level.storage.loot.predicates.LootItemConditionType;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.loot.IGlobalLootModifier;
import net.neoforged.neoforge.common.loot.LootModifier;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries;

/**
 * A wild drekki's tombstone from a pillager leader (spec, Tombstone: wild tombstones; Shane, 2026-11-28): a patrol's or a
 * raid's leader (the one with the banner) killed by a player drops a tombstone holding a wild drekki's record at
 * {@code chance} (20%): a name and its dates, no gear. Placed on soul soil it is claimed as a graveyard's is. The data:
 * data/rancher_companion/loot_modifiers/leader_tombstone.json.
 */
public final class WildLoot extends LootModifier {
    public static final MapCodec<WildLoot> CODEC = RecordCodecBuilder.mapCodec(i -> codecStart(i)
        .and(Codec.floatRange(0, 1).fieldOf("chance").forGetter(m -> m.chance)).apply(i, WildLoot::new));

    private final float chance;

    public WildLoot(LootItemCondition[] conditions, float chance) { super(conditions); this.chance = chance; }

    @Override
    protected ObjectArrayList<ItemStack> doApply(ObjectArrayList<ItemStack> loot, LootContext ctx) {
        if (ctx.getRandom().nextFloat() < chance) loot.add(tombstone(ctx.getLevel(), ctx.getRandom()));
        return loot;
    }

    @Override
    public MapCodec<? extends IGlobalLootModifier> codec() { return CODEC; }

    /** a tombstone item holding a wild drekki: its name, born and died dates and its record (as a mined one carries them) */
    public static ItemStack tombstone(ServerLevel level, RandomSource r) {
        String name = Wild.name(r);
        String[] dates = Wild.dates(r);
        CompoundTag rec = Wild.record(level, r, name);
        rec.putString("TombBorn", dates[0]);
        ItemStack s = new ItemStack(DrekkiItems.TOMBSTONE.get());
        s.set(DrekkiData.TOMB_NAME.get(), name);
        s.set(DrekkiData.TOMB_DATE.get(), dates[1]);
        s.set(DrekkiData.TOMB_DREKKI.get(), rec);
        return s;
    }

    /** the killed mob leads a patrol or a raid (it carries the banner) */
    public record Leader() implements LootItemCondition {
        public static final MapCodec<Leader> CODEC = MapCodec.unit(new Leader());

        @Override
        public boolean test(LootContext ctx) {
            var e = ctx.getParamOrNull(LootContextParams.THIS_ENTITY);
            return e instanceof PatrollingMonster pm && pm.isPatrolLeader() || e instanceof Raider r && r.isCaptain();
        }

        @Override
        public LootItemConditionType getType() { return LEADER.get(); }
    }

    private static final DeferredRegister<MapCodec<? extends IGlobalLootModifier>> MODIFIERS = DeferredRegister.create(NeoForgeRegistries.Keys.GLOBAL_LOOT_MODIFIER_SERIALIZERS, RancherCompanion.ID);
    private static final DeferredRegister<LootItemConditionType> CONDITIONS = DeferredRegister.create(Registries.LOOT_CONDITION_TYPE, RancherCompanion.ID);
    public static final DeferredHolder<MapCodec<? extends IGlobalLootModifier>, MapCodec<WildLoot>> LEADER_TOMBSTONE = MODIFIERS.register("leader_tombstone", () -> CODEC);
    public static final DeferredHolder<LootItemConditionType, LootItemConditionType> LEADER = CONDITIONS.register("raid_leader", () -> new LootItemConditionType(Leader.CODEC));

    public static void register(IEventBus modBus) { MODIFIERS.register(modBus); CONDITIONS.register(modBus); }
}
