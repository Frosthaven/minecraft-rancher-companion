package dev.frosthaven.ranchercompanion.test;

import static dev.frosthaven.ranchercompanion.ranch.Access.Group.CARE;
import static dev.frosthaven.ranchercompanion.ranch.Access.Group.HANDLE;

import dev.frosthaven.ranchercompanion.RancherCompanion;
import dev.frosthaven.ranchercompanion.block.DrekkiBlocks;
import dev.frosthaven.ranchercompanion.block.HatcheryBlockEntity;
import dev.frosthaven.ranchercompanion.block.TroughBlock;
import dev.frosthaven.ranchercompanion.block.TroughBlockEntity;
import dev.frosthaven.ranchercompanion.block.TroughLinks;
import dev.frosthaven.ranchercompanion.block.TroughMenu;
import dev.frosthaven.ranchercompanion.entity.DrekkiEntity;
import dev.frosthaven.ranchercompanion.entity.DrekkiMenu;
import dev.frosthaven.ranchercompanion.entity.OwnClicks;
import dev.frosthaven.ranchercompanion.item.DrekkiData;
import dev.frosthaven.ranchercompanion.item.DrekkiItems;
import dev.frosthaven.ranchercompanion.ranch.Access;
import dev.frosthaven.ranchercompanion.ranch.Grant;
import dev.frosthaven.ranchercompanion.ranch.Grants;
import dev.frosthaven.ranchercompanion.ranch.Hatcheries;
import dev.frosthaven.ranchercompanion.ranch.Pairing;
import dev.frosthaven.ranchercompanion.ranch.Ranch;
import dev.frosthaven.ranchercompanion.ranch.Roster;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * The Part 1 review's holes, each through the real path: a trough's food comes out with Care only (0.11.2), trough lines
 * of two owners or two links stay apart, a bag's contents are not Handle's, a cancelled breeding's tonic goes to the
 * hatchery's owner, Add player refuses a name that never joined, a tune to another dimension does not hold, a link to
 * a hatchery that is gone is redone, a lead and a click on claimed land follow our own answer, and a drekki away with
 * no base is owner only.
 */
@GameTestHolder(RancherCompanion.ID)
@PrefixGameTestTemplate(false)
public final class AccessReviewTests {
    private AccessReviewTests() {}

    private static final BlockPos A = new BlockPos(6, 1, 6), B = new BlockPos(22, 1, 6);

    @SuppressWarnings("removal")
    private static ServerPlayer player(GameTestHelper t) {
        ServerPlayer p = t.makeMockServerPlayerInLevel();
        p.moveTo(t.absoluteVec(A.offset(2, 0, 2).getCenter()));
        return p;
    }

    private static GlobalPos at(GameTestHelper t, BlockPos abs) { return GlobalPos.of(t.getLevel().dimension(), abs); }

    private static void grant(GameTestHelper t, ServerPlayer owner, ServerPlayer guest, int scope, GlobalPos here, int bits) {
        Grants g = Grants.get(t.getLevel().getServer());
        g.add(owner.getUUID(), guest.getUUID(), "guest", here);
        g.scope(owner.getUUID(), guest.getUUID(), scope, here);
        g.groups(owner.getUUID(), guest.getUUID(), bits);
    }

    /** a trough placed by a player with this item, as the game places it (facing north, so lines run along x) */
    private static TroughBlockEntity place(GameTestHelper t, ServerPlayer p, BlockPos rel, ItemStack item) {
        BlockPos abs = t.absolutePos(rel);
        Level l = t.getLevel();
        BlockState st = DrekkiBlocks.TROUGH.get().defaultBlockState().setValue(TroughBlock.FACING, net.minecraft.core.Direction.NORTH);
        /* joined toward any trough beside it, as getStateForPlacement joins */
        st = st.setValue(TroughBlock.LEFT, l.getBlockState(abs.relative(TroughBlock.left(st))).is(DrekkiBlocks.TROUGH.get()))
            .setValue(TroughBlock.RIGHT, l.getBlockState(abs.relative(TroughBlock.right(st))).is(DrekkiBlocks.TROUGH.get()));
        l.setBlock(abs, st, 3);
        st.getBlock().setPlacedBy(l, abs, l.getBlockState(abs), p, item);
        return (TroughBlockEntity) l.getBlockEntity(abs);
    }

    @GameTest(template = "field", timeoutTicks = 200)
    public static void careFillsATroughAndTakesFoodOut(GameTestHelper t) {
        BlockPos a = SiteTests.stable(t, A);
        ServerPlayer p = player(t), q = player(t);
        SiteTests.hatch(t, p, a);
        TroughBlockEntity tr = place(t, p, A.offset(3, 0, 0), new ItemStack(DrekkiBlocks.TROUGH.get()));
        tr.put(new ItemStack(Items.CARROT, 8), false);
        TroughMenu theirs = new TroughMenu(1, q.getInventory(), tr.getBlockPos()), mine = new TroughMenu(2, p.getInventory(), tr.getBlockPos());
        t.assertFalse(theirs.getSlot(0).mayPickup(q), "without Care: no food out");
        grant(t, p, q, Grant.THIS, at(t, a), CARE.bit);
        t.assertTrue(TroughLinks.mayCare(q, tr), "setup: Care opens it");
        t.assertTrue(theirs.getSlot(0).mayPickup(q), "a Care guest takes food out (0.11.2)");
        theirs.quickMoveStack(q, 0);
        t.assertTrue(q.getInventory().countItem(Items.CARROT) == 8, "the food is in the guest's inventory");
        t.assertTrue(mine.getSlot(0).mayPickup(p), "its owner can");
        t.assertTrue(theirs.stillValid(q), "the guest's window stays while Care is held");
        Grants.get(t.getLevel().getServer()).groups(p.getUUID(), q.getUUID(), 0);
        t.assertFalse(theirs.stillValid(q), "Care taken away: the guest's window closes");
        SiteTests.cleanUp(t, p);
        t.succeed();
    }

    @GameTest(template = "field", timeoutTicks = 200)
    public static void troughLinesOfTwoOwnersOrTwoLinksStayApart(GameTestHelper t) {
        BlockPos a = SiteTests.stable(t, A), b = SiteTests.stable(t, B);
        ServerPlayer p = player(t), q = player(t);
        SiteTests.hatch(t, p, a);
        SiteTests.hatch(t, p, b);
        BlockPos r0 = A.offset(0, 0, 4);
        TroughBlockEntity first = place(t, p, r0, new ItemStack(DrekkiBlocks.TROUGH.get()));
        TroughBlockEntity same = place(t, p, r0.offset(1, 0, 0), new ItemStack(DrekkiBlocks.TROUGH.get()));
        t.assertTrue(TroughBlock.line(t.getLevel(), first.getBlockPos()).size() == 2, "control: two of the owner's troughs, same link, make one line: "
            + t.getLevel().getBlockState(first.getBlockPos()) + " / " + t.getLevel().getBlockState(same.getBlockPos()) + " links " + first.link() + " " + same.link());
        TroughBlockEntity stranger = place(t, q, r0.offset(-1, 0, 0), new ItemStack(DrekkiBlocks.TROUGH.get()));
        t.assertTrue(TroughBlock.line(t.getLevel(), first.getBlockPos()).size() == 2 && TroughBlock.line(t.getLevel(), stranger.getBlockPos()).size() == 1,
            "another player's trough beside the line stays out of it");
        ItemStack tuned = new ItemStack(DrekkiBlocks.TROUGH.get());
        TroughLinks.tune(p, (HatcheryBlockEntity) t.getLevel().getBlockEntity(b), tuned);
        TroughBlockEntity other = place(t, p, r0.offset(2, 0, 0), tuned);
        /* a tuned trough that joins the owner's line takes the line's link (Shane, 2026-12-07; was: stays out) */
        t.assertTrue(at(t, a).equals(other.link()) && TroughBlock.line(t.getLevel(), other.getBlockPos()).size() == 3,
            "a tuned trough joining the owner's line takes the line's link");
        SiteTests.cleanUp(t, p);
        t.succeed();
    }

    @GameTest(template = "field", timeoutTicks = 200)
    public static void aBagsContentsAreItsOwnersOnly(GameTestHelper t) {
        BlockPos a = SiteTests.stable(t, A);
        ServerPlayer p = player(t), q = player(t);
        Roster.Entry e = SiteTests.hatch(t, p, a);
        DrekkiEntity d = Ranch.liveOf(e.id);
        d.setLook(2, d.line(), d.diet(), d.astral(), d.horn());
        d.setAccessory(new ItemStack(DrekkiItems.BAGS.get(0).get()));
        net.neoforged.neoforge.items.ItemHandlerHelper.insertItemStacked(d.bagStorage(), new ItemStack(Items.DIAMOND, 3), false);
        grant(t, p, q, Grant.THIS, at(t, a), HANDLE.bit);
        DrekkiMenu theirs = new DrekkiMenu(3, q.getInventory(), d);
        t.assertTrue(theirs.stillValid(q), "setup: Handle opens its screen");
        t.assertFalse(theirs.clickMenuButton(q, DrekkiMenu.BAG), "Handle does not open the bag");
        t.assertFalse(theirs.getSlot(2).mayPickup(q), "a full bag does not come off for a guest");
        t.assertTrue(new DrekkiMenu(4, p.getInventory(), d).getSlot(2).mayPickup(p), "its owner takes it off");
        var b = d.bagStorage();
        for (int i = 0; i < b.getSlots(); i++) b.extractItem(i, 64, false);
        t.assertTrue(theirs.getSlot(2).mayPickup(q), "an empty bag comes off for a guest with Handle");
        SiteTests.cleanUp(t, p);
        t.succeed();
    }

    @GameTest(template = "field", timeoutTicks = 200)
    public static void aCancelledTonicGoesToTheHatcherysOwner(GameTestHelper t) {
        BlockPos a = SiteTests.stable(t, A);
        ServerPlayer p = player(t), q = player(t);
        p.setGameMode(net.minecraft.world.level.GameType.SURVIVAL);
        q.setGameMode(net.minecraft.world.level.GameType.SURVIVAL);
        Roster.Entry x = SiteTests.hatch(t, p, a), y = SiteTests.hatch(t, p, a);
        HatcheryBlockEntity be = (HatcheryBlockEntity) t.getLevel().getBlockEntity(a);
        long now = Roster.now(t.getLevel().getServer());
        ItemStack tonic = new ItemStack(DrekkiItems.TONICS.get(0).get());
        be.startBreeding(x.id, y.id, now, tonic);
        grant(t, p, q, Grant.THIS, at(t, a), Access.Group.BREED.bit);
        Ranch.act(q, a, Ranch.Action.CANCEL_PAIR, null);
        t.assertFalse(be.breeding(), "setup: the guest with Breed cancels");
        t.assertFalse(q.getInventory().contains(tonic), "the guest does not get the tonic");
        t.assertTrue(p.getInventory().contains(tonic), "the hatchery's owner gets it back");
        SiteTests.cleanUp(t, p);
        t.succeed();
    }

    @GameTest(template = "field", timeoutTicks = 400)
    public static void addPlayerRefusesANameThatNeverJoined(GameTestHelper t) {
        BlockPos a = SiteTests.stable(t, A);
        ServerPlayer p = player(t);
        p.containerMenu = new dev.frosthaven.ranchercompanion.block.HatcheryMenu(1, p.getInventory(), a, null);
        ((HatcheryBlockEntity) t.getLevel().getBlockEntity(a)).claim(p.getUUID());
        dev.frosthaven.ranchercompanion.ranch.GrantEdits.apply(p, new dev.frosthaven.ranchercompanion.net.GrantEdit(a,
            dev.frosthaven.ranchercompanion.net.GrantEdit.ADD, null, "Nobody_Here_77", 0));
        t.runAfterDelay(200, () -> {
            t.assertTrue(Grants.get(t.getLevel().getServer()).given(p.getUUID()).isEmpty(), "an unknown name adds nobody");
            t.succeed();
        });
    }

    @GameTest(template = "field", timeoutTicks = 200)
    public static void aTuneToAnotherDimensionDoesNotHoldAndAGoneHatcheryIsRelinked(GameTestHelper t) {
        BlockPos a = SiteTests.stable(t, A), b = SiteTests.stable(t, B);
        ServerPlayer p = player(t);
        SiteTests.hatch(t, p, a);
        ItemStack tuned = new ItemStack(DrekkiBlocks.TROUGH.get());
        GlobalPos nether = GlobalPos.of(Level.NETHER, b);
        Hatcheries.get(t.getLevel().getServer()).site(nether).owner = p.getUUID();  /* a hatchery of theirs over there */
        tuned.set(DrekkiData.TROUGH_TUNE.get(), new DrekkiData.TroughTune(nether, "There"));
        TroughBlockEntity tr = place(t, p, A.offset(3, 0, 0), tuned);
        Hatcheries.get(t.getLevel().getServer()).remove(nether);
        t.assertTrue(at(t, a).equals(tr.link()), "a tune to another dimension falls back to the nearest here: " + tr.link());
        SiteTests.hatch(t, p, b);
        t.getLevel().setBlock(a, Blocks.AIR.defaultBlockState(), 3);
        Hatcheries.get(t.getLevel().getServer()).site(at(t, a)).owner = p.getUUID();  /* the record Carry On leaves behind */
        TroughLinks.refresh(tr);
        t.assertTrue(at(t, b).equals(tr.link()), "its hatchery gone from a loaded spot: relinked to the next nearest: " + tr.link());
        SiteTests.cleanUp(t, p);
        t.succeed();
    }

    @GameTest(template = "field", timeoutTicks = 200)
    public static void leadsAndClaimedLandFollowOurOwnAnswer(GameTestHelper t) {
        BlockPos a = SiteTests.stable(t, A);
        ServerPlayer p = player(t), q = player(t);
        Roster.Entry e = SiteTests.hatch(t, p, a);
        DrekkiEntity d = Ranch.liveOf(e.id);
        TroughBlockEntity tr = place(t, p, A.offset(3, 0, 0), new ItemStack(DrekkiBlocks.TROUGH.get()));
        q.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.LEAD));
        var refused = net.neoforged.neoforge.common.CommonHooks.onInteractEntity(q, d, InteractionHand.MAIN_HAND);
        t.assertTrue(refused != null && !d.isLeashed(), "a stranger's lead does not go on a home drekki");
        t.assertFalse(OwnClicks.through(q, d) || OwnClicks.through(q, t.getLevel(), a) || OwnClicks.through(q, t.getLevel(), tr.getBlockPos()),
            "no grant: a claim's cancel stands on the drekki, the hatchery and the trough");
        grant(t, p, q, Grant.THIS, at(t, a), CARE.bit);
        t.assertTrue(OwnClicks.through(q, d) && OwnClicks.through(q, t.getLevel(), a) && OwnClicks.through(q, t.getLevel(), tr.getBlockPos()),
            "Care here: the click goes through a claim's cancel on all three");
        t.assertTrue(OwnClicks.through(p, d), "its owner, always");
        SiteTests.cleanUp(t, p);
        t.succeed();
    }

    @GameTest(template = "field", timeoutTicks = 200)
    public static void aDrekkiAwayWithNoBaseIsItsOwnersOnly(GameTestHelper t) {
        BlockPos a = SiteTests.stable(t, A);
        ServerPlayer p = player(t), q = player(t);
        Roster.Entry e = SiteTests.hatch(t, p, a);
        Ranch.act(p, a, Ranch.Action.CHECK_OUT, e.id);
        Roster r = Ranch.roster(t.getLevel().getServer());
        r.setBase(e, null);
        grant(t, p, q, Grant.NONE, at(t, a), Access.Group.ALL_BITS);
        t.assertTrue(e.where == Roster.Where.OUT && !Access.may(q, e, CARE), "No hatchery's grant does not reach a checked-out drekki with no base");
        grant(t, p, q, Grant.ALL, at(t, a), Access.Group.ALL_BITS);
        t.assertFalse(Access.may(q, e, CARE), "nor does All my hatcheries");
        SiteTests.cleanUp(t, p);
        t.succeed();
    }
}
