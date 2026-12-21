package dev.frosthaven.ranchercompanion.compat.minecolonies.graves;

import com.mojang.serialization.MapCodec;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.phys.BlockHitResult;

/**
 * The decorative named grave with its plaque (0.13.3; {@link NamedGraveBlockEntity}): a click by its placer, or by
 * anyone the spot's claims let build there, opens the text window (GraveEdit); anyone else's click does nothing. Mined, its
 * item keeps the text. A block with a block entity: pistons leave it in place, as every other such block.
 */
public class NamedGraveBlock extends DecorGraveBlock implements EntityBlock {
    public static final MapCodec<NamedGraveBlock> CODEC = simpleCodec(NamedGraveBlock::new);

    public NamedGraveBlock(Properties p) { super(p); }

    @Override protected MapCodec<? extends HorizontalDirectionalBlock> codec() { return CODEC; }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) { return new NamedGraveBlockEntity(pos, state); }

    @Override
    public void setPlacedBy(Level level, BlockPos pos, BlockState state, LivingEntity by, ItemStack stack) {
        super.setPlacedBy(level, pos, state, by, stack);
        if (!level.isClientSide && by instanceof Player p && level.getBlockEntity(pos) instanceof NamedGraveBlockEntity be) be.setPlacer(p.getUUID());
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (level.isClientSide) return InteractionResult.SUCCESS;
        if (player instanceof ServerPlayer p && level.getBlockEntity(pos) instanceof NamedGraveBlockEntity be && GraveEdit.open(p, be)) return InteractionResult.SUCCESS;
        return InteractionResult.PASS;
    }

    /** mined: itself with its plaque's text */
    @Override
    protected List<ItemStack> getDrops(BlockState state, LootParams.Builder params) {
        ItemStack s = item(state);
        if (params.getOptionalParameter(LootContextParams.BLOCK_ENTITY) instanceof NamedGraveBlockEntity be) s.applyComponents(be.collectComponents());
        return List.of(s);
    }
}
