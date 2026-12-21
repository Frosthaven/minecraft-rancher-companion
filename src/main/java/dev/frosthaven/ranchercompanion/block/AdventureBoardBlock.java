package dev.frosthaven.ranchercompanion.block;

import com.mojang.serialization.MapCodec;
import dev.frosthaven.ranchercompanion.adventure.BoardViews;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.ItemInteractionResult;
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
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * The Drekki Adventure Board (spec, "Drekki Adventure Board"): 3 wide and 2 high, six parts of one block. PART is
 * (dx + 1) + 3 * dy, dx -1..1 to the board's left and right as one faces it, dy 0..1; the master is PART 1 (bottom middle,
 * where it was placed) and holds the block entity. Breaking any part removes all six and drops one board. Its trim is
 * dyed as the hatchery's (COLOR); STATUS shows a party away. Only its owner dyes and breaks it; a click opens the board for
 * a player with the Adventure right on its hatchery.
 */
public final class AdventureBoardBlock extends BaseEntityBlock {
    public static final MapCodec<AdventureBoardBlock> CODEC = simpleCodec(AdventureBoardBlock::new);
    public static final DirectionProperty FACING = HorizontalDirectionalBlock.FACING;
    public static final IntegerProperty PART = IntegerProperty.create("part", 0, 5), COLOR = TroughBlock.COLOR;
    public static final int MASTER = 1;

    public enum Status implements StringRepresentable {
        IDLE, ACTIVE;
        @Override public String getSerializedName() { return name().toLowerCase(java.util.Locale.ROOT); }
    }

    public static final EnumProperty<Status> STATUS = EnumProperty.create("status", Status.class);

    /** the part that holds the lantern (top, at the board's right as one faces it: tools/board_model.py) and its light
     *  while a party is away: the lit lantern is the board's sign from afar */
    public static final int LANTERN = 3, LANTERN_LIGHT = 10;

    static int light(BlockState s) { return s.getValue(STATUS) == Status.ACTIVE && s.getValue(PART) == LANTERN ? LANTERN_LIGHT : 0; }

    /** a thin panel against the back of its block, by facing (the front faces FACING) */
    private static final VoxelShape NORTH = box(0, 0, 13, 16, 16, 16), SOUTH = box(0, 0, 0, 16, 16, 3),
        WEST = box(13, 0, 0, 16, 16, 16), EAST = box(0, 0, 0, 3, 16, 16);

    public AdventureBoardBlock(Properties p) {
        super(p);
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH).setValue(PART, MASTER).setValue(COLOR, 0).setValue(STATUS, Status.IDLE));
    }

    @Override protected MapCodec<? extends BaseEntityBlock> codec() { return CODEC; }
    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> b) { b.add(FACING, PART, COLOR, STATUS); }
    @Override protected RenderShape getRenderShape(BlockState state) { return RenderShape.MODEL; }

    @Override
    protected VoxelShape getShape(BlockState s, BlockGetter l, BlockPos p, CollisionContext c) {
        return switch (s.getValue(FACING)) { case SOUTH -> SOUTH; case WEST -> WEST; case EAST -> EAST; default -> NORTH; };
    }

    /** the board's left as one faces its front */
    static Direction side(Direction facing) { return facing.getClockWise(); }

    /** a part's position from the master's */
    public static BlockPos part(BlockPos master, Direction facing, int part) {
        return master.relative(side(facing), part % 3 - 1).above(part / 3);
    }

    /** the master's position from any part's */
    public static BlockPos master(BlockPos at, BlockState s) {
        int part = s.getValue(PART);
        return at.relative(side(s.getValue(FACING)), 1 - part % 3).below(part / 3);
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext ctx) {
        Direction facing = ctx.getHorizontalDirection().getOpposite();
        Level level = ctx.getLevel();
        for (int i = 0; i < 6; i++) {
            BlockPos p = part(ctx.getClickedPos(), facing, i);
            if (!level.isInWorldBounds(p) || !level.getBlockState(p).canBeReplaced(ctx)) return null;
        }
        return defaultBlockState().setValue(FACING, facing).setValue(PART, MASTER);
    }

    @Override
    public void setPlacedBy(Level level, BlockPos pos, BlockState state, LivingEntity placer, ItemStack stack) {
        super.setPlacedBy(level, pos, state, placer, stack);
        for (int i = 0; i < 6; i++) if (i != MASTER) level.setBlock(part(pos, state.getValue(FACING), i), state.setValue(PART, i), Block.UPDATE_ALL);
        if (level.isClientSide || !(placer instanceof ServerPlayer p) || placer instanceof net.neoforged.neoforge.common.util.FakePlayer
            || !(level.getBlockEntity(pos) instanceof AdventureBoardBlockEntity be)) return;
        be.claim(p.getUUID());
        TroughLinks.placed(p, be, stack, "message.rancher_companion.adventure.linked");
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) { return state.getValue(PART) == MASTER ? new AdventureBoardBlockEntity(pos, state) : null; }

    /** the master's block entity from any part, or null */
    public static AdventureBoardBlockEntity entity(BlockGetter level, BlockPos at, BlockState s) {
        return s.getBlock() instanceof AdventureBoardBlock && level.getBlockEntity(master(at, s)) instanceof AdventureBoardBlockEntity be ? be : null;
    }

    /** every part's STATUS */
    static void setStatus(Level level, BlockPos master, BlockState s, Status st) {
        for (int i = 0; i < 6; i++) {
            BlockPos p = part(master, s.getValue(FACING), i);
            BlockState here = level.getBlockState(p);
            if (here.getBlock() instanceof AdventureBoardBlock && here.getValue(STATUS) != st) level.setBlock(p, here.setValue(STATUS, st), Block.UPDATE_CLIENTS);
        }
    }

    /** a dye recolors the trim of all six parts; its owner only */
    @Override
    protected ItemInteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos, Player player, net.minecraft.world.InteractionHand hand, BlockHitResult hit) {
        if (!(stack.getItem() instanceof net.minecraft.world.item.DyeItem dye)) return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        int color = dye.getDyeColor().getId() + 1;
        if (state.getValue(COLOR) == color) return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        AdventureBoardBlockEntity be = entity(level, pos, state);
        if (be != null && be.owner() != null && !be.owner().equals(player.getUUID())) return ItemInteractionResult.FAIL;
        if (!level.isClientSide) {
            BlockPos m = master(pos, state);
            for (int i = 0; i < 6; i++) {
                BlockPos p = part(m, state.getValue(FACING), i);
                BlockState here = level.getBlockState(p);
                if (here.getBlock() instanceof AdventureBoardBlock) level.setBlock(p, here.setValue(COLOR, color), Block.UPDATE_ALL);
            }
            stack.consume(1, player);
            level.playSound(null, pos, net.minecraft.sounds.SoundEvents.DYE_USE, net.minecraft.sounds.SoundSource.BLOCKS, 1f, 1f);
        }
        return ItemInteractionResult.sidedSuccess(level.isClientSide);
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (!level.isClientSide && player instanceof ServerPlayer p) {
            AdventureBoardBlockEntity be = entity(level, pos, state);
            if (be != null) BoardViews.open(p, be);
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    /** only its owner breaks it; an unowned one anyone may (the mailbox's rule) */
    public static boolean mayBreak(Player p, BlockGetter level, BlockPos pos, BlockState s) {
        AdventureBoardBlockEntity be = entity(level, pos, s);
        return be == null || be.owner() == null || be.owner().equals(p.getUUID());
    }

    @Override
    protected float getDestroyProgress(BlockState state, Player player, BlockGetter level, BlockPos pos) {
        return mayBreak(player, level, pos, state) ? super.getDestroyProgress(state, player, level, pos) : 0f;
    }

    /** one part gone: the other parts go too, without drops (the broken part's own loot is the one board) */
    @Override
    protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState now, boolean moved) {
        if (!now.is(this)) {
            BlockPos m = master(pos, state);
            for (int i = 0; i < 6; i++) {
                BlockPos p = part(m, state.getValue(FACING), i);
                if (p.equals(pos)) continue;
                BlockState here = level.getBlockState(p);
                if (here.is(this) && here.getValue(FACING) == state.getValue(FACING) && here.getValue(PART) == i)
                    level.setBlock(p, net.minecraft.world.level.block.Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL | Block.UPDATE_SUPPRESS_DROPS);
            }
        }
        super.onRemove(state, level, pos, now, moved);
    }

    @Override protected BlockState rotate(BlockState s, net.minecraft.world.level.block.Rotation r) { return s.setValue(FACING, r.rotate(s.getValue(FACING))); }
    /** a mirror turns left and right round: parts 0 and 2 (and 3 and 5) trade places, or the parts no longer find their
     *  master (a mirrored stable blueprint) */
    @Override protected BlockState mirror(BlockState s, net.minecraft.world.level.block.Mirror m) {
        if (m == net.minecraft.world.level.block.Mirror.NONE) return s;
        int part = s.getValue(PART);
        return s.rotate(m.getRotation(s.getValue(FACING))).setValue(PART, 2 - part % 3 + 3 * (part / 3));
    }
}
