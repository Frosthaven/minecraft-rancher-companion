package dev.frosthaven.ranchercompanion.compat.minecolonies.stable;

import net.minecraft.world.level.block.Block;
import net.neoforged.neoforge.event.BlockEntityTypeAddBlocksEvent;

/** Our hut joins MineColonies' hut block entity type (its valid blocks are a fixed list; a placed hut threw without) */
final class StableHut {
    private StableHut() {}

    @SuppressWarnings({"unchecked", "rawtypes"})
    static void addToBlockEntityType(BlockEntityTypeAddBlocksEvent e, Block hut) {
        net.minecraft.world.level.block.entity.BlockEntityType type = (net.minecraft.world.level.block.entity.BlockEntityType)
            ((net.neoforged.neoforge.registries.DeferredHolder) com.minecolonies.api.tileentities.MinecoloniesTileEntities.BUILDING).get();
        e.modify(type, hut);
    }
}
