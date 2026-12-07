package dev.frosthaven.ranchercompanion.block;

import com.mojang.serialization.MapCodec;
import dev.frosthaven.ranchercompanion.FoodDiets;
import dev.frosthaven.ranchercompanion.look.Diet;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.Containers;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.DyeItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * The Drekki Trough. Its silhouette is the feeder the feeding loops are built around: a 2 px floor, 14 px walls under a
 * padded leather roll, open low on one side. FACING is the open side (toward the player on placement, away when sneaking).
 * Troughs facing the same way side by side join into a straight line of up to 10 (LEFT and RIGHT: joined toward the
 * neighbor on that side); a line holds one diet (DIET: 0 none, then Raw, Cooked, Seed, Root), set by the first food put in
 * and cleared when the line is empty. Each trough holds one stack, and a line shares its slots (TroughLine). COLOR is the leather's dye (0 undyed), set per trough with a dye.
 */
public class TroughBlock extends BaseEntityBlock {
    public static final MapCodec<TroughBlock> CODEC = simpleCodec(TroughBlock::new);
    public static final DirectionProperty FACING = BlockStateProperties.HORIZONTAL_FACING;
    public static final BooleanProperty LEFT = BooleanProperty.create("left"), RIGHT = BooleanProperty.create("right");
    public static final IntegerProperty DIET = IntegerProperty.create("diet", 0, 4), COLOR = IntegerProperty.create("color", 0, 16);
    public static final int MAX_LINE = 10;

    public TroughBlock(Properties props) {
        super(props);
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.WEST).setValue(LEFT, false).setValue(RIGHT, false)
            .setValue(DIET, 0).setValue(COLOR, 0));
    }

    @Override
    protected MapCodec<? extends BaseEntityBlock> codec() { return CODEC; }

    /** a turned or mirrored structure or schematic turns it too; mirrored, its left and right ends swap */
    @Override protected BlockState rotate(BlockState s, net.minecraft.world.level.block.Rotation r) { return s.setValue(FACING, r.rotate(s.getValue(FACING))); }
    @Override protected BlockState mirror(BlockState s, net.minecraft.world.level.block.Mirror m) {
        if (m == net.minecraft.world.level.block.Mirror.NONE) return s;
        BlockState t = s.rotate(m.getRotation(s.getValue(FACING)));
        return t.setValue(LEFT, s.getValue(RIGHT)).setValue(RIGHT, s.getValue(LEFT));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> b) { b.add(FACING, LEFT, RIGHT, DIET, COLOR); }

    @Override
    protected RenderShape getRenderShape(BlockState state) { return RenderShape.MODEL; }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) { return new TroughBlockEntity(pos, state); }

    /** the line runs along the open side: left is clockwise of FACING, as the model's local -z */
    public static Direction left(BlockState s) { return s.getValue(FACING).getClockWise(); }
    public static Direction right(BlockState s) { return s.getValue(FACING).getCounterClockWise(); }

    // ---- placement and joining ----

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext ctx) {
        Direction look = ctx.getHorizontalDirection();
        boolean flip = ctx.getPlayer() != null && ctx.getPlayer().isShiftKeyDown();
        BlockState s = defaultBlockState().setValue(FACING, flip ? look : look.getOpposite());
        if (!ctx.getLevel().isClientSide) against = ctx.getClickedPos().relative(ctx.getClickedFace().getOpposite());  /* the block it was placed against */
        return withJoins(ctx.getLevel(), ctx.getClickedPos(), s);
    }

    /** joins toward each side while the line stays at 10 or fewer and the two lines' diets agree */
    private BlockState withJoins(BlockGetter level, BlockPos pos, BlockState s) {
        Direction l = left(s), r = right(s);
        int ln = run(level, pos.relative(l), s, l), rn = run(level, pos.relative(r), s, r);
        int ld = ln > 0 ? level.getBlockState(pos.relative(l)).getValue(DIET) : 0, rd = rn > 0 ? level.getBlockState(pos.relative(r)).getValue(DIET) : 0;
        boolean jl = ln > 0 && 1 + ln <= MAX_LINE;
        int diet = jl ? ld : 0;
        boolean jr = rn > 0 && 1 + (jl ? ln : 0) + rn <= MAX_LINE && (diet == 0 || rd == 0 || rd == diet);
        if (jr && diet == 0) diet = rd;
        return s.setValue(LEFT, jl).setValue(RIGHT, jr).setValue(DIET, diet);
    }

    /** how many troughs facing the same way run from p in direction dir, following their own joins */
    private int run(BlockGetter level, BlockPos p, BlockState self, Direction dir) {
        int n = 0;
        while (n < MAX_LINE) {
            BlockState s = level.getBlockState(p);
            if (!s.is(this) || s.getValue(FACING) != self.getValue(FACING)) break;
            n++;
            if (!s.getValue(dir == left(s) ? LEFT : RIGHT)) break;
            p = p.relative(dir);
        }
        return n;
    }

    /** the server's last placement: the block the trough was placed against (a bridge between two lines joins that one on
     *  a tie); server thread only */
    private static BlockPos against;

    /** tests: the block a placement was made against */
    public static void placedAgainst(BlockPos at) { against = at; }

    @Override
    public void setPlacedBy(Level level, BlockPos pos, BlockState state, net.minecraft.world.entity.LivingEntity placer, ItemStack stack) {
        if (!level.isClientSide && placer instanceof Player p && level.getBlockEntity(pos) instanceof TroughBlockEntity be) {
            be.claim(p.getUUID());
            /* its hatchery (spec, trough links): a line of the owner's it joins gives its link, else the tune or the nearest */
            if (p instanceof net.minecraft.server.level.ServerPlayer sp) state = TroughLinks.placedInLine(sp, be, state, stack, against);
            state = unjoinStrangers(level, pos, level.getBlockState(pos));
        }
        if (level.isClientSide) return;
        /* the diet comes from the line it is in now: a bridge that let go of one side (another link, another owner) must not
           hand that side's diet to the kept one (review 3b, finding 9) */
        int diet = 0;
        for (BlockPos q : line(level, pos)) if (!q.equals(pos) && level.getBlockState(q).getBlock() instanceof TroughBlock && (diet = level.getBlockState(q).getValue(DIET)) != 0) break;
        if (diet != 0) setLineDiet(level, pos, diet);  /* a line joined to a fed one shares its diet */
        else if (level.getBlockState(pos).getValue(DIET) != 0) level.setBlock(pos, level.getBlockState(pos).setValue(DIET, 0), Block.UPDATE_CLIENTS);
    }

    @Override
    protected BlockState updateShape(BlockState state, Direction dir, BlockState n, LevelAccessor level, BlockPos pos, BlockPos npos) {
        boolean isLeft = dir == left(state), isRight = dir == right(state);
        if (!isLeft && !isRight) return state;
        boolean joined = n.is(this) && n.getValue(FACING) == state.getValue(FACING) && n.getValue(isLeft ? RIGHT : LEFT);
        BooleanProperty side = isLeft ? LEFT : RIGHT;
        if (state.getValue(side) && !joined) level.scheduleTick(pos, this, 1);  /* split off: check whether this part is empty */
        return state.setValue(side, joined);
    }

    @Override
    protected void tick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
        if (state.getValue(DIET) != 0 && lineEmpty(level, line(level, pos))) setLineDiet(level, pos, 0);
    }

    // ---- the line ----

    /** two troughs may share a line: the same owner and the same hatchery link (Part 1 review: a stranger's trough
     *  joined to a line opened the whole line to them, and a trough tuned elsewhere mixed two hatcheries' food). A
     *  trough without a block entity yet (placement) is judged when it has one */
    public static boolean sameLine(BlockGetter level, BlockPos a, BlockPos b) {
        if (!(level.getBlockEntity(a) instanceof TroughBlockEntity x) || !(level.getBlockEntity(b) instanceof TroughBlockEntity y)) return true;
        /* an unowned trough (from before 0.4.0) or an unlinked one (no hatchery yet, or not loaded yet) joins as before */
        return (x.owner() == null || y.owner() == null || x.owner().equals(y.owner())) && (x.link() == null || y.link() == null || x.link().equals(y.link()));
    }

    /** a trough just placed and claimed lets go of a neighbor of another owner or link, on both sides */
    static BlockState unjoinStrangers(Level level, BlockPos pos, BlockState s) {
        if (!(s.getBlock() instanceof TroughBlock)) return s;
        for (boolean toLeft : new boolean[]{true, false}) {
            BooleanProperty side = toLeft ? LEFT : RIGHT;
            BlockPos n = pos.relative(toLeft ? left(s) : right(s));
            BlockState ns = level.getBlockState(n);
            if (!s.getValue(side) || !(ns.getBlock() instanceof TroughBlock) || sameLine(level, pos, n)) continue;
            s = s.setValue(side, false);
            level.setBlock(pos, s, Block.UPDATE_CLIENTS);
            level.setBlock(n, ns.setValue(toLeft ? RIGHT : LEFT, false), Block.UPDATE_CLIENTS);
            if (s.getValue(DIET) != 0 && lineEmpty(level, line(level, pos))) { s = s.setValue(DIET, 0); level.setBlock(pos, s, Block.UPDATE_CLIENTS); }
        }
        return s;
    }

    /** every trough joined to this one, this one included, from the line's left end to its right */
    public static List<BlockPos> line(BlockGetter level, BlockPos pos) {
        java.util.ArrayDeque<BlockPos> out = new java.util.ArrayDeque<>();
        out.add(pos);
        BlockState s = level.getBlockState(pos);
        for (boolean toLeft : new boolean[]{true, false}) {
            BlockPos p = pos;
            BlockState cur = s;
            while (cur.getBlock() instanceof TroughBlock && cur.getValue(toLeft ? LEFT : RIGHT) && out.size() < MAX_LINE) {
                p = p.relative(toLeft ? left(cur) : right(cur));
                cur = level.getBlockState(p);
                if (!(cur.getBlock() instanceof TroughBlock) || !sameLine(level, pos, p)) break;
                if (toLeft) out.addFirst(p); else out.addLast(p);
            }
        }
        return new ArrayList<>(out);
    }

    /** a food a drekki eats, of the line's diet (any diet while the line holds none) */
    public static boolean accepts(Level level, BlockPos pos, ItemStack stack) {
        Diet d = FoodDiets.of(stack);
        BlockState st = level.getBlockState(pos);
        if (d == null || !(st.getBlock() instanceof TroughBlock)) return false;
        return st.getValue(DIET) == 0 || st.getValue(DIET) == d.ordinal() + 1;
    }

    /** how much of the stack the line's slots take: the same food with room first, then empty slots. The stack is
     *  left as it is */
    public static int lineInsert(Level level, BlockPos pos, ItemStack stack, boolean simulate) {
        ItemStack left = stack.copy();
        List<BlockPos> line = line(level, pos);
        java.util.Set<BlockPos> used = new java.util.HashSet<>();  /* a simulated fill must not count one empty slot twice */
        for (int pass = 0; pass < 2 && !left.isEmpty(); pass++)
            for (BlockPos p : line) {
                if (left.isEmpty() || used.contains(p) || !(level.getBlockEntity(p) instanceof TroughBlockEntity be)) continue;
                if ((pass == 0) == be.isEmpty()) continue;
                int in = be.put(left, simulate);
                if (in > 0) { left.shrink(in); used.add(p); }
            }
        return stack.getCount() - left.getCount();
    }

    /** food put in by a hand that is not a player's (a Drekki Stable's rancher): as a click with food, the line takes the
     *  food's diet when it held none; returns how many went in */
    public static int fill(Level level, BlockPos pos, ItemStack stack) {
        if (!accepts(level, pos, stack)) return 0;
        int put = lineInsert(level, pos, stack, false);
        Diet d = FoodDiets.of(stack);
        if (put > 0 && d != null && level.getBlockState(pos).getValue(DIET) == 0) setLineDiet(level, pos, d.ordinal() + 1);
        return put;
    }

    @Override
    public <T extends BlockEntity> net.minecraft.world.level.block.entity.BlockEntityTicker<T> getTicker(Level level, BlockState state,
            net.minecraft.world.level.block.entity.BlockEntityType<T> type) {
        return level.isClientSide ? null : createTickerHelper(type, DrekkiBlocks.TROUGH_ENTITY.get(), TroughBlockEntity::settle);
    }

    static boolean lineEmpty(BlockGetter level, List<BlockPos> line) {
        for (BlockPos p : line) if (level.getBlockEntity(p) instanceof TroughBlockEntity be && !be.isEmpty()) return false;
        return true;
    }

    static void setLineDiet(Level level, BlockPos pos, int diet) {
        for (BlockPos p : line(level, pos)) {
            BlockState s = level.getBlockState(p);
            if (s.getBlock() instanceof TroughBlock && s.getValue(DIET) != diet) level.setBlock(p, s.setValue(DIET, diet), Block.UPDATE_ALL);
        }
    }

    // ---- interaction ----

    @Override
    protected ItemInteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) {
        if (stack.getItem() instanceof DyeItem dye) {  /* a dye recolors this trough's leather, only this one */
            int color = dye.getDyeColor().getId() + 1;
            if (state.getValue(COLOR) == color) return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
            java.util.UUID dyeOwner = level.getBlockEntity(pos) instanceof TroughBlockEntity tb0 ? tb0.owner() : null;  /* its owner only (Part 2 review, finding 8) */
            if (dyeOwner != null && !dyeOwner.equals(player.getUUID())) return ItemInteractionResult.FAIL;
            if (!level.isClientSide) {
                level.setBlock(pos, state.setValue(COLOR, color), Block.UPDATE_ALL);
                stack.consume(1, player);
                level.playSound(null, pos, SoundEvents.DYE_USE, SoundSource.BLOCKS, 1f, 1f);
            }
            return ItemInteractionResult.sidedSuccess(level.isClientSide);
        }
        if (level.isClientSide) return FoodDiets.byDefault(stack) != null ? ItemInteractionResult.SUCCESS : ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        Diet diet = FoodDiets.of(stack);
        if (diet == null) return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        int want = diet.ordinal() + 1, cur = state.getValue(DIET);
        if (cur != 0 && cur != want) {
            player.displayClientMessage(Component.translatable("block.rancher_companion.trough.holds", Diet.of(cur - 1).label), true);
            return ItemInteractionResult.CONSUME;
        }
        if (!(level.getBlockEntity(pos) instanceof TroughBlockEntity be)) return ItemInteractionResult.FAIL;
        be.claim(player.getUUID());  /* a trough from before 0.4.0: the first player to use it owns it, like a hatchery */
        if (!TroughLinks.mayCare(player, be)) return ItemInteractionResult.CONSUME;  /* adding food: Care at its hatchery */
        int put = lineInsert(level, pos, stack, false);
        if (put > 0 && !player.hasInfiniteMaterials()) stack.shrink(put);
        if (put == 0) {
            player.displayClientMessage(Component.translatable("block.rancher_companion.trough.full"), true);
            return ItemInteractionResult.CONSUME;
        }
        if (cur == 0) setLineDiet(level, pos, want);
        level.playSound(null, pos, SoundEvents.BUNDLE_INSERT, SoundSource.BLOCKS, 0.8f, 0.9f + level.random.nextFloat() * 0.2f);
        return ItemInteractionResult.CONSUME;
    }

    /** an empty hand opens the trough's screen: its line's slots, the hatchery it links to and the player's inventory
     *  (spec, Pup release; trough links) */
    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (!(level.getBlockEntity(pos) instanceof TroughBlockEntity be)) return InteractionResult.PASS;
        if (!level.isClientSide) be.claim(player.getUUID());
        /* opening it: Care at its hatchery. The window names that hatchery (written last: an older game reads up to the size) */
        if (player instanceof net.minecraft.server.level.ServerPlayer sp && TroughLinks.mayCare(sp, be))
            sp.openMenu(new net.minecraft.world.SimpleMenuProvider((id, inv, pl) -> new TroughMenu(id, inv, pos),
                Component.translatable("block.rancher_companion.trough")), buf -> { buf.writeBlockPos(pos); buf.writeVarInt(line(level, pos).size());
                    net.minecraft.network.chat.ComponentSerialization.TRUSTED_STREAM_CODEC.encode(buf, TroughLinks.label(sp.server, be.link())); });
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    /** a drekki took food: the line forgets its diet once it is empty */
    public static void contentsChangedAt(Level level, BlockPos pos) { contentsChanged(level, pos, ItemStack.EMPTY); }

    /** after the screen changed a trough's food: the line takes the food's diet, or none once the line is empty */
    static void contentsChanged(Level level, BlockPos pos, ItemStack added) {
        if (level.isClientSide) return;
        if (lineEmpty(level, line(level, pos))) { setLineDiet(level, pos, 0); return; }
        if (added.isEmpty() || level.getBlockState(pos).getValue(DIET) != 0) return;
        Diet d = FoodDiets.of(added);
        if (d != null) setLineDiet(level, pos, d.ordinal() + 1);
    }

    @Override
    protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean moved) {
        if (!state.is(newState.getBlock()) && level.getBlockEntity(pos) instanceof TroughBlockEntity be) for (ItemStack drop : be.drops()) Containers.dropItemStack(level, pos.getX(), pos.getY(), pos.getZ(), drop);
        super.onRemove(state, level, pos, newState, moved);
    }

    // ---- shape: the model's boxes, local (open toward -x, the line along z), turned to FACING ----

    private static final VoxelShape[] SHAPES = new VoxelShape[16];

    @Override
    protected VoxelShape getShape(BlockState s, BlockGetter level, BlockPos pos, CollisionContext ctx) {
        int key = s.getValue(FACING).get2DDataValue() * 4 + (s.getValue(LEFT) ? 2 : 0) + (s.getValue(RIGHT) ? 1 : 0);
        VoxelShape v = SHAPES[key];
        if (v == null) SHAPES[key] = v = shape(s.getValue(FACING), s.getValue(LEFT), s.getValue(RIGHT));
        return v;
    }

    private static VoxelShape shape(Direction facing, boolean l, boolean r) {
        List<double[]> b = new ArrayList<>(List.of(
            new double[]{2, 0, 2, 14, 2, 14}, new double[]{14, 0, 2, 16, 14, 14}, new double[]{0, 12, 2, 2, 14, 14}, new double[]{0, 2, 2, 2, 5, 14},
            new double[]{0, 0, 0, 2, 14, 2}, new double[]{14, 0, 0, 16, 14, 2}, new double[]{0, 0, 14, 2, 14, 16}, new double[]{14, 0, 14, 16, 14, 16},
            new double[]{0, 14, 0, 2.5, 16, 16}, new double[]{13.5, 14, 0, 16, 16, 16}));
        b.add(l ? new double[]{2, 0, 0, 14, 2, 2} : new double[]{2, 0, 0, 14, 14, 2});
        b.add(r ? new double[]{2, 0, 14, 14, 2, 16} : new double[]{2, 0, 14, 14, 14, 16});
        if (!l) b.add(new double[]{2.5, 14, 0, 13.5, 16, 2.5});
        if (!r) b.add(new double[]{2.5, 14, 13.5, 13.5, 16, 16});
        int turns = switch (facing) { case NORTH -> 1; case EAST -> 2; case SOUTH -> 3; default -> 0; };  /* local opens west */
        VoxelShape out = Shapes.empty();
        for (double[] box : b) {
            double x0 = box[0], z0 = box[2], x1 = box[3], z1 = box[5];
            for (int t = 0; t < turns; t++) {  /* a quarter turn clockwise seen from above: (x, z) to (16 - z, x) */
                double nx0 = 16 - z1, nx1 = 16 - z0, nz0 = x0, nz1 = x1;
                x0 = nx0; x1 = nx1; z0 = nz0; z1 = nz1;
            }
            out = Shapes.or(out, Block.box(x0, box[1], z0, x1, box[4], z1));
        }
        return out.optimize();
    }
}
