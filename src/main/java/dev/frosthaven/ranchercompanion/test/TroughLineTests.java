package dev.frosthaven.ranchercompanion.test;

import dev.frosthaven.ranchercompanion.RancherCompanion;
import dev.frosthaven.ranchercompanion.block.DrekkiBlocks;
import dev.frosthaven.ranchercompanion.block.HatcheryBlockEntity;
import dev.frosthaven.ranchercompanion.block.TroughBlock;
import dev.frosthaven.ranchercompanion.block.TroughBlockEntity;
import dev.frosthaven.ranchercompanion.block.TroughLinks;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.GlobalPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * Trough lines pass their link on (Shane, 2026-12-07): a trough that joins a line of its owner's takes the line's link,
 * over the nearest hatchery and over a tuned item; another owner's trough never joins; a trough between two of the
 * owner's lines with different links joins the longer one (a tie: the one it was placed against) and leaves the other
 * apart; an unlinked line leaves the joined trough unlinked. The line stays at most TroughBlock.MAX_LINE long.
 */
@GameTestHolder(RancherCompanion.ID)
@PrefixGameTestTemplate(false)
public final class TroughLineTests {
    private TroughLineTests() {}

    private static final BlockPos A = new BlockPos(6, 1, 6), B = new BlockPos(22, 1, 6), ROW = new BlockPos(4, 1, 14);

    private static GlobalPos at(GameTestHelper t, BlockPos abs) { return GlobalPos.of(t.getLevel().dimension(), abs); }

    /** a trough facing north placed by p at row + dx, joined toward its neighbours as getStateForPlacement joins, placed
     *  against the block at against (null: none) */
    private static TroughBlockEntity place(GameTestHelper t, ServerPlayer p, int dx, ItemStack item, Integer against) {
        BlockPos abs = t.absolutePos(ROW.offset(dx, 0, 0));
        Level l = t.getLevel();
        BlockState st = DrekkiBlocks.TROUGH.get().defaultBlockState().setValue(TroughBlock.FACING, Direction.NORTH);
        st = st.setValue(TroughBlock.LEFT, l.getBlockState(abs.relative(TroughBlock.left(st))).is(DrekkiBlocks.TROUGH.get()))
            .setValue(TroughBlock.RIGHT, l.getBlockState(abs.relative(TroughBlock.right(st))).is(DrekkiBlocks.TROUGH.get()));
        l.setBlock(abs, st, 3);
        TroughBlock.placedAgainst(against == null ? null : t.absolutePos(ROW.offset(against, 0, 0)));
        st.getBlock().setPlacedBy(l, abs, l.getBlockState(abs), p, item);
        return (TroughBlockEntity) l.getBlockEntity(abs);
    }

    private static ItemStack tuned(ServerPlayer p, GameTestHelper t, BlockPos hatchery) {
        ItemStack s = new ItemStack(DrekkiBlocks.TROUGH.get());
        TroughLinks.tune(p, (HatcheryBlockEntity) t.getLevel().getBlockEntity(hatchery), s);
        return s;
    }

    private static int line(GameTestHelper t, TroughBlockEntity be) { return TroughBlock.line(t.getLevel(), be.getBlockPos()).size(); }

    @GameTest(template = "field", timeoutTicks = 200)
    public static void aJoinedTroughTakesTheLinesLink(GameTestHelper t) {
        BlockPos a = SiteTests.stable(t, A), b = SiteTests.stable(t, B);
        ServerPlayer p = KeepTests.player(t), q = KeepTests.player(t);
        SiteTests.hatch(t, p, a);
        SiteTests.hatch(t, p, b);
        TroughBlockEntity first = place(t, p, 0, tuned(p, t, b), null), second = place(t, p, 1, tuned(p, t, b), 0);
        t.assertTrue(at(t, b).equals(first.link()) && line(t, second) == 2, "setup: a line linked to the far hatchery b");
        TroughBlockEntity plain = place(t, p, 2, new ItemStack(DrekkiBlocks.TROUGH.get()), 1);
        t.assertTrue(at(t, b).equals(plain.link()) && line(t, plain) == 3, "a plain trough takes the line's link over the nearest (a): " + plain.link());
        TroughBlockEntity toA = place(t, p, 3, tuned(p, t, a), 2);
        t.assertTrue(at(t, b).equals(toA.link()) && line(t, toA) == 4, "a trough tuned to a takes the line's link too");
        TroughBlockEntity theirs = place(t, q, 4, new ItemStack(DrekkiBlocks.TROUGH.get()), 3);
        t.assertTrue(line(t, theirs) == 1 && line(t, toA) == 4, "another owner's trough never joins");
        SiteTests.cleanUp(t, p);
        t.succeed();
    }

    @GameTest(template = "field", timeoutTicks = 200)
    public static void aBridgeJoinsTheLongerLineAndAnUnlinkedLineStaysUnlinked(GameTestHelper t) {
        BlockPos a = SiteTests.stable(t, A), b = SiteTests.stable(t, B);
        ServerPlayer p = KeepTests.player(t), lone = KeepTests.player(t);
        SiteTests.hatch(t, p, a);
        SiteTests.hatch(t, p, b);
        TroughBlockEntity l1 = place(t, p, 0, tuned(p, t, a), null);
        place(t, p, 1, tuned(p, t, a), 0);
        TroughBlockEntity l2 = place(t, p, 3, tuned(p, t, b), null);
        place(t, p, 4, tuned(p, t, b), 3);
        place(t, p, 5, tuned(p, t, b), 4);
        TroughBlockEntity bridge = place(t, p, 2, new ItemStack(DrekkiBlocks.TROUGH.get()), 1);
        t.assertTrue(at(t, b).equals(bridge.link()) && line(t, bridge) == 4 && line(t, l1) == 2, "between two lines it joins the longer one (b, 3) and not the other");
        /* a tie: lines of 2 and 2, placed against the left one */
        TroughBlockEntity r1 = place(t, p, 10, tuned(p, t, a), null);
        place(t, p, 11, tuned(p, t, a), 10);
        place(t, p, 13, tuned(p, t, b), null);
        place(t, p, 14, tuned(p, t, b), 13);
        TroughBlockEntity tie = place(t, p, 12, new ItemStack(DrekkiBlocks.TROUGH.get()), 11);
        t.assertTrue(at(t, a).equals(tie.link()) && line(t, tie) == 3 && line(t, r1) == 3, "a tie: the line it was placed against (a)");
        /* an owner with no hatchery: an unlinked line, and the joined trough unlinked too */
        TroughBlockEntity u1 = place(t, lone, 20, new ItemStack(DrekkiBlocks.TROUGH.get()), null);
        TroughBlockEntity u2 = place(t, lone, 21, new ItemStack(DrekkiBlocks.TROUGH.get()), 20);
        t.assertTrue(u1.link() == null && u2.link() == null && line(t, u2) == 2, "an unlinked line stays unlinked, the joined trough too");
        t.assertTrue(TroughBlock.MAX_LINE == 10, "the line's real maximum is 10");
        SiteTests.cleanUp(t, p);
        t.succeed();
    }
}
