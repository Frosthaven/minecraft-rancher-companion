package dev.frosthaven.ranchercompanion.compat.minecolonies.graves;

import com.mojang.serialization.MapCodec;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * A decorative MineColonies named grave (Shane, 2026-12-21): MineColonies' own model, nothing else of it. No block entity
 * and not a MineColonies block, so no colony registers it, it never decays, no gravedigger works on it, it holds nothing
 * and stands anywhere. Mined, it drops itself. {@link DecayGraveBlock} is the plain grave, with MineColonies' two looks;
 * {@link NamedGraveBlock} the named one, with its plaque (0.13.3).
 */
public class DecorGraveBlock extends HorizontalDirectionalBlock {
    public static final MapCodec<DecorGraveBlock> CODEC = simpleCodec(DecorGraveBlock::new);
    /** MineColonies' named grave shape, a little over a block tall */
    private static final VoxelShape NAMED = box(0, 0, 0, 16, 17.6, 16);

    public DecorGraveBlock(Properties p) {
        super(p);
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH));
    }

    @Override protected MapCodec<? extends HorizontalDirectionalBlock> codec() { return CODEC; }
    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> b) { b.add(FACING); }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext ctx) {
        return defaultBlockState().setValue(FACING, ctx.getHorizontalDirection().getOpposite());
    }

    @Override protected BlockState rotate(BlockState s, Rotation r) { return s.setValue(FACING, r.rotate(s.getValue(FACING))); }
    @Override protected BlockState mirror(BlockState s, Mirror m) { return s.rotate(m.getRotation(s.getValue(FACING))); }
    @Override protected VoxelShape getShape(BlockState s, BlockGetter l, BlockPos p, CollisionContext c) { return NAMED; }

    /** mined: itself, with its look */
    @Override
    protected List<ItemStack> getDrops(BlockState state, LootParams.Builder params) { return List.of(item(state)); }

    @Override
    public ItemStack getCloneItemStack(LevelReader level, BlockPos pos, BlockState state) { return item(state); }

    /** its item; the decaying grave adds its look */
    protected ItemStack item(BlockState state) { return new ItemStack(this); }
}
