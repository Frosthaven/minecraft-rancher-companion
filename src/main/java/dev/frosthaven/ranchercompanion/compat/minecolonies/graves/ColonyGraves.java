package dev.frosthaven.ranchercompanion.compat.minecolonies.graves;

import dev.frosthaven.ranchercompanion.RancherCompanion;
import dev.frosthaven.ranchercompanion.item.DrekkiItems;
import dev.frosthaven.ranchercompanion.item.LookSwapRecipe;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.event.BuildCreativeModeTabContentsEvent;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

/**
 * Decorative MineColonies graves (Shane, 2026-12-21: "craftable and in JEI"): a grave (fresh or decayed) and a named grave,
 * drawn with MineColonies' own models (assets referenced, none copied). Registered only with MineColonies loaded. A real
 * grave (a dead citizen's) stays MineColonies' own block: these are other blocks, which no MineColonies code knows.
 */
public final class ColonyGraves {
    private ColonyGraves() {}

    static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks(RancherCompanion.ID);
    static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(RancherCompanion.ID);

    private static BlockBehaviour.Properties stone() {
        return BlockBehaviour.Properties.of().mapColor(MapColor.STONE).sound(SoundType.STONE).strength(1.5f, 6f).noOcclusion();
    }

    public static final DeferredBlock<DecayGraveBlock> GRAVE = BLOCKS.register("colony_grave", () -> new DecayGraveBlock(stone()));
    public static final DeferredBlock<NamedGraveBlock> NAMED_GRAVE = BLOCKS.register("colony_named_grave", () -> new NamedGraveBlock(stone()));
    static final DeferredRegister<net.minecraft.world.level.block.entity.BlockEntityType<?>> BLOCK_ENTITIES = DeferredRegister.create(net.minecraft.core.registries.Registries.BLOCK_ENTITY_TYPE, RancherCompanion.ID);
    public static final java.util.function.Supplier<net.minecraft.world.level.block.entity.BlockEntityType<NamedGraveBlockEntity>> NAMED_GRAVE_ENTITY = BLOCK_ENTITIES.register("colony_named_grave",
        () -> net.minecraft.world.level.block.entity.BlockEntityType.Builder.of(NamedGraveBlockEntity::new, NAMED_GRAVE.get()).build(null));
    public static final DeferredItem<BlockItem> GRAVE_ITEM = ITEMS.registerSimpleBlockItem(GRAVE);
    public static final DeferredItem<BlockItem> NAMED_GRAVE_ITEM = ITEMS.registerSimpleBlockItem(NAMED_GRAVE);

    /** every decorative grave may swap its look: none holds anything */
    public static final LookSwapRecipe.Look LOOK = new LookSwapRecipe.Look(GRAVE_ITEM, DecayGraveBlock.DECAYED, s -> true);

    public static void init(IEventBus modBus) {
        BLOCKS.register(modBus);
        ITEMS.register(modBus);
        BLOCK_ENTITIES.register(modBus);
        LookSwapRecipe.add(LOOK);
        modBus.addListener(BuildCreativeModeTabContentsEvent.class, e -> {
            if (!e.getTabKey().equals(DrekkiItems.TAB.getKey())) return;
            ItemStack fresh = new ItemStack(GRAVE_ITEM.get());
            e.accept(fresh);
            e.accept(LookSwapRecipe.other(fresh, DecayGraveBlock.DECAYED));
            e.accept(NAMED_GRAVE_ITEM.get());
        });
    }
}
