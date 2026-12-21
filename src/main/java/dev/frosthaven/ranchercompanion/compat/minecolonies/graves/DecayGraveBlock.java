package dev.frosthaven.ranchercompanion.compat.minecolonies.graves;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.BlockItemStateProperties;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * A decorative MineColonies grave with its two looks, fresh and decayed ({@link #DECAYED}, swapped by crafting it alone;
 * LookSwapRecipe). Here the look is only a block state: it never changes by itself.
 */
public final class DecayGraveBlock extends DecorGraveBlock {
    public static final MapCodec<DecayGraveBlock> CODEC = simpleCodec(DecayGraveBlock::new);
    /** the decayed look of MineColonies' grave; on the item as its BLOCK_STATE component */
    public static final BooleanProperty DECAYED = BooleanProperty.create("decayed");
    /** MineColonies' grave outline; underfoot only its low floor (MineColonies' own grave has no collision at all) */
    private static final VoxelShape SHAPE = box(1.6, 0, 1.6, 14.4, 14.4, 14.4), FLOOR = box(1, 0, 1, 15, 2, 15);

    public DecayGraveBlock(Properties p) {
        super(p);
        registerDefaultState(defaultBlockState().setValue(DECAYED, false));
    }

    @Override protected MapCodec<? extends HorizontalDirectionalBlock> codec() { return CODEC; }
    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> b) { super.createBlockStateDefinition(b); b.add(DECAYED); }
    @Override protected VoxelShape getShape(BlockState s, BlockGetter l, BlockPos p, CollisionContext c) { return SHAPE; }
    @Override protected VoxelShape getCollisionShape(BlockState s, BlockGetter l, BlockPos p, CollisionContext c) { return FLOOR; }

    @Override
    protected ItemStack item(BlockState state) {
        ItemStack s = super.item(state);
        if (state.getValue(DECAYED)) s.set(DataComponents.BLOCK_STATE, BlockItemStateProperties.EMPTY.with(DECAYED, true));
        return s;
    }
}
