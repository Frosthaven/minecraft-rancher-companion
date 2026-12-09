package dev.frosthaven.ranchercompanion.block;

import com.mojang.serialization.MapCodec;
import dev.frosthaven.ranchercompanion.mail.Mail;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * The mailbox (spec, Mail; "Every mailbox is everyone's"): a ranch mailbox on a post (tools/mailbox_model.py), its door
 * toward FACING. A click by any player opens that player's own mail; only its owner sends from it, hires its courier, dyes
 * it and breaks it. The flag is drawn per viewer from their own unread state (client/MailMarker); the FLAG property stays
 * down on the server, kept so block state ids match 0.11.2 and for Ponder's pictures. It holds no items and offers no item
 * handler: nothing can be piped in or out.
 */
public final class MailboxBlock extends BaseEntityBlock {
    public static final MapCodec<MailboxBlock> CODEC = simpleCodec(MailboxBlock::new);
    public static final DirectionProperty FACING = HorizontalDirectionalBlock.FACING;
    public static final BooleanProperty FLAG = BooleanProperty.create("flag");
    /** the leather's dye, 0 undyed (the drekki blocks' purple): the hatchery's and trough's own property and tint */
    public static final net.minecraft.world.level.block.state.properties.IntegerProperty COLOR = TroughBlock.COLOR;

    /** the post and the box, the same turned any way (the box is nearly square) */
    private static final VoxelShape SHAPE = Shapes.or(box(5, 0, 5, 11, 1, 11), box(6.5, 1, 6.5, 9.5, 8, 9.5), box(3.5, 8, 2.5, 12.5, 16, 13.5));

    public MailboxBlock(Properties p) {
        super(p);
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH).setValue(FLAG, false).setValue(COLOR, 0));
    }

    @Override protected MapCodec<? extends BaseEntityBlock> codec() { return CODEC; }
    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> b) { b.add(FACING, FLAG, COLOR); }
    @Override protected RenderShape getRenderShape(BlockState state) { return RenderShape.MODEL; }
    @Override protected VoxelShape getShape(BlockState s, BlockGetter l, BlockPos p, CollisionContext c) { return SHAPE; }
    @Override protected BlockState rotate(BlockState s, net.minecraft.world.level.block.Rotation r) { return s.setValue(FACING, r.rotate(s.getValue(FACING))); }
    @Override protected BlockState mirror(BlockState s, net.minecraft.world.level.block.Mirror m) { return s.rotate(m.getRotation(s.getValue(FACING))); }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext ctx) { return defaultBlockState().setValue(FACING, ctx.getHorizontalDirection().getOpposite()); }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) { return new MailboxBlockEntity(pos, state); }

    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
        return level.isClientSide ? null : createTickerHelper(type, DrekkiBlocks.MAILBOX_ENTITY.get(), MailboxBlockEntity::serverTick);
    }

    /** placed by a player: theirs, and the Benefactor's letter the first time (no hatchery link since 0.11.2) */
    @Override
    public void setPlacedBy(Level level, BlockPos pos, BlockState state, LivingEntity placer, ItemStack stack) {
        super.setPlacedBy(level, pos, state, placer, stack);
        if (level.isClientSide || !(placer instanceof ServerPlayer p) || placer instanceof net.neoforged.neoforge.common.util.FakePlayer || !(level.getBlockEntity(pos) instanceof MailboxBlockEntity be)) return;  /* a fake player (a Deployer) never owns one */
        be.claim(p.getUUID());
        Mail.placed(p, be);
    }

    /** a dye recolors its leather (the roof and bands), as a hatchery's or trough's; its owner only */
    @Override
    protected net.minecraft.world.ItemInteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos, Player player, net.minecraft.world.InteractionHand hand, BlockHitResult hit) {
        if (!(stack.getItem() instanceof net.minecraft.world.item.DyeItem dye)) return net.minecraft.world.ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        int color = dye.getDyeColor().getId() + 1;
        if (state.getValue(COLOR) == color) return net.minecraft.world.ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        java.util.UUID owner = level.getBlockEntity(pos) instanceof MailboxBlockEntity be ? be.owner() : null;
        if (owner != null && !owner.equals(player.getUUID())) return net.minecraft.world.ItemInteractionResult.FAIL;
        if (!level.isClientSide) {
            level.setBlock(pos, state.setValue(COLOR, color), Block.UPDATE_ALL);
            stack.consume(1, player);
            level.playSound(null, pos, net.minecraft.sounds.SoundEvents.DYE_USE, net.minecraft.sounds.SoundSource.BLOCKS, 1f, 1f);
        }
        return net.minecraft.world.ItemInteractionResult.sidedSuccess(level.isClientSide);
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (!level.isClientSide && player instanceof ServerPlayer p && level.getBlockEntity(pos) instanceof MailboxBlockEntity be) Mail.open(p, be);
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    /** only its owner breaks it (Shane: "Non owners can't destroy it"); an unowned one anyone may. Both sides know the
     *  owner, so a stranger's mining makes no progress at all; the server's BreakEvent (Mail.onBreak) also stops a creative
     *  player's instant break */
    @Override
    protected float getDestroyProgress(BlockState state, Player player, BlockGetter level, BlockPos pos) {
        return Mail.mayBreak(player, level.getBlockEntity(pos)) ? super.getDestroyProgress(state, player, level, pos) : 0f;
    }

    /** broken or replaced: the courier goes home, the list stays the player's (Mail.broken) */
    @Override
    protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState now, boolean moved) {
        if (!level.isClientSide && !now.is(this) && level.getBlockEntity(pos) instanceof MailboxBlockEntity be) Mail.broken(be);
        super.onRemove(state, level, pos, now, moved);
    }
}
