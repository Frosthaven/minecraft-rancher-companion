package dev.frosthaven.ranchercompanion.compat.minecolonies.stable;

import com.ldtteam.structurize.placement.IPlacementContext;
import com.ldtteam.structurize.placement.handlers.placement.IPlacementHandler;
import com.ldtteam.structurize.placement.handlers.placement.PlacementHandlers;
import com.ldtteam.structurize.placement.structure.IStructureHandler;
import dev.frosthaven.ranchercompanion.block.HatcheryBlock;
import dev.frosthaven.ranchercompanion.block.TroughBlock;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.util.Tuple;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;

/**
 * How a builder places our hatchery, troughs and tufted leather (spec, Part 2; Structurize compares full block states,
 * and a different state broke the block and loaded the blueprint's block entity data onto the new one: a hatchery's
 * drekki and egg would be lost on every upgrade, and the colour undone). A hatchery or trough already there is never
 * replaced, whatever its facing, colour, diet or line; tufted leather matches by its family and shape, whatever its
 * colour. Only inside a Drekki Stable's bounds. A new one is placed from the blueprint's state with none of the blueprint's block entity data. Removing one
 * (a deconstruction) first ends the colony jobs of the hatchery's drekki (StableRemoval).
 */
public final class StablePlacement implements IPlacementHandler {
    static void register() { PlacementHandlers.add(new StablePlacement()); }

    static boolean ours(Block b) { return b instanceof HatcheryBlock || b instanceof TroughBlock || StableColour.tufted(b) >= 0; }

    /** a state as the stable compares it: undyed, and a trough without its diet and line */
    static BlockState plain(BlockState s) {
        BlockState p = StableColour.recoloured(s, 0);
        if (p.getBlock() instanceof TroughBlock) p = p.setValue(TroughBlock.DIET, 0).setValue(TroughBlock.LEFT, false).setValue(TroughBlock.RIGHT, false);
        return p;
    }

    /** the world already holds what the blueprint asks for there */
    static boolean matches(BlockState world, BlockState blueprint) {
        if (world.getBlock() instanceof HatcheryBlock && blueprint.getBlock() instanceof HatcheryBlock) return true;
        if (world.getBlock() instanceof TroughBlock && blueprint.getBlock() instanceof TroughBlock) return true;
        return plain(world).equals(plain(blueprint));
    }

    /** Structurize keeps one handler per block, whatever the position: ours takes our blocks everywhere and hands a
     *  spot outside a Drekki Stable to the handler that would have had it */
    @Override
    public boolean canHandle(Level world, BlockPos pos, BlockState state) { return ours(state.getBlock()); }

    /** only inside a Drekki Stable: anywhere else Structurize places our blocks its own way */
    static boolean inStable(Level world, BlockPos pos) {
        if (world.isClientSide || !world.isLoaded(pos)) return false;
        var c = com.minecolonies.api.colony.IColonyManager.getInstance().getColonyByPosFromWorld(world, pos);
        if (c == null) return false;
        for (var b : c.getServerBuildingManager().getBuildings().values()) if (b instanceof StableBuilding && b.isInBuilding(pos)) return true;
        return false;
    }

    /** the handler after ours that takes this block (Structurize's own) */
    private IPlacementHandler other(Level world, BlockPos pos, BlockState state) {
        synchronized (PlacementHandlers.handlers) {
            for (IPlacementHandler h : PlacementHandlers.handlers) if (h != this && !(h instanceof StablePlacement) && h.canHandle(world, pos, state)) return h;
        }
        return new PlacementHandlers.GeneralBlockPlacementHandler();
    }

    @Override
    public ActionProcessingResult handle(Level world, BlockPos pos, BlockState state, @Nullable CompoundTag data, IPlacementContext ctx) {
        if (!inStable(world, pos)) return other(world, pos, state).handle(world, pos, state, data, ctx);
        if (matches(world.getBlockState(pos), state)) return ActionProcessingResult.SUCCESS;
        if (!world.setBlock(pos, state, Block.UPDATE_ALL)) return ActionProcessingResult.DENY;  /* the blueprint's block entity data is not used */
        return ActionProcessingResult.SUCCESS;
    }

    @Override
    public List<ItemStack> getRequiredItems(Level world, BlockPos pos, BlockState state, @Nullable CompoundTag data, IPlacementContext ctx) {
        if (!inStable(world, pos)) return other(world, pos, state).getRequiredItems(world, pos, state, data, ctx);
        return matches(world.getBlockState(pos), state) ? List.of() : List.of(new ItemStack(state.getBlock()));
    }

    /** no position is given here: the structure's anchor is (the hut, for a Drekki Stable's build), so a stable's
     *  blocks match by family and elsewhere the exact state is compared, as Structurize does */
    @Override
    public boolean doesWorldStateMatchBlueprintState(BlockState world, BlockState blueprint, @Nullable Tuple<BlockEntity, CompoundTag> data, IPlacementContext ctx) {
        if (world.equals(blueprint)) return true;
        return ctx instanceof IStructureHandler h && h.getWorld() != null && inStable(h.getWorld(), h.getCenterPos()) && matches(world, blueprint);
    }

    @Override
    public void handleRemoval(IStructureHandler handler, Level world, BlockPos pos) {
        if (world.getBlockState(pos).getBlock() instanceof HatcheryBlock && inStable(world, pos)) StableRemoval.hatcheryLeaving(world, pos);
        IPlacementHandler.super.handleRemoval(handler, world, pos);
    }
}
