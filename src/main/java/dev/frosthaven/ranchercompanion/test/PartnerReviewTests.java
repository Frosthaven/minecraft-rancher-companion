package dev.frosthaven.ranchercompanion.test;

import static dev.frosthaven.ranchercompanion.ranch.Access.Group.CARE;
import static dev.frosthaven.ranchercompanion.ranch.Access.Group.HANDLE;
import static dev.frosthaven.ranchercompanion.ranch.Access.Group.OWNER;
import static dev.frosthaven.ranchercompanion.ranch.Access.Group.TAKE_OUT;

import com.mojang.authlib.GameProfile;
import dev.frosthaven.ranchercompanion.RancherCompanion;
import dev.frosthaven.ranchercompanion.block.DrekkiBlocks;
import dev.frosthaven.ranchercompanion.block.HatcheryBlockEntity;
import dev.frosthaven.ranchercompanion.block.HatcheryMenu;
import dev.frosthaven.ranchercompanion.block.TroughBlock;
import dev.frosthaven.ranchercompanion.block.TroughBlockEntity;
import dev.frosthaven.ranchercompanion.entity.DrekkiEntity;
import dev.frosthaven.ranchercompanion.entity.DrekkiMenu;
import dev.frosthaven.ranchercompanion.net.DrekkiNet;
import dev.frosthaven.ranchercompanion.net.HatcheryAction;
import dev.frosthaven.ranchercompanion.net.HatcheryEdit;
import dev.frosthaven.ranchercompanion.net.LendAct;
import dev.frosthaven.ranchercompanion.ranch.Access;
import dev.frosthaven.ranchercompanion.ranch.Grant;
import dev.frosthaven.ranchercompanion.ranch.GrantEdits;
import dev.frosthaven.ranchercompanion.ranch.Keep;
import dev.frosthaven.ranchercompanion.ranch.Ranch;
import dev.frosthaven.ranchercompanion.ranch.Roster;
import dev.frosthaven.ranchercompanion.ranch.Roster.Where;
import dev.frosthaven.ranchercompanion.ranch.Sites;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.GlobalPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * The partner pass review (review 3b) through the real paths: actions and edits through the server's packet handlers
 * (DrekkiNet.onAction, onEdit, onLend: the 8-block reach included), screens opened by the real click (Ranch.openHatchery,
 * the drekki's interaction) with the opening's checks and stillValid. Findings 1, 2, 3, 5, 6, 7, 9, 10, 11.
 */
@GameTestHolder(RancherCompanion.ID)
@PrefixGameTestTemplate(false)
public final class PartnerReviewTests {
    private PartnerReviewTests() {}

    static final BlockPos A = new BlockPos(6, 1, 6), B = new BlockPos(22, 1, 6), ROW = new BlockPos(4, 1, 14);

    /** a mock player with a name of its own (Lend finds a borrower by name), its screens opened as the server keeps them */
    static ServerPlayer named(GameTestHelper t, String name, BlockPos near) {
        var server = t.getLevel().getServer();
        GameProfile profile = new GameProfile(UUID.randomUUID(), name);
        var cookie = net.minecraft.server.network.CommonListenerCookie.createInitial(profile, false);
        ServerPlayer p = new ServerPlayer(server, t.getLevel(), profile, cookie.clientInformation()) {
            @Override public boolean isSpectator() { return false; }
            @Override public boolean isCreative() { return true; }
        };
        var connection = new net.minecraft.network.Connection(net.minecraft.network.protocol.PacketFlow.SERVERBOUND);
        new io.netty.channel.embedded.EmbeddedChannel(connection);
        server.getPlayerList().placeNewPlayer(connection, p, cookie);
        Ranch.TEST_SCREENS.add(p.getUUID());
        stand(t, p, near);
        return p;
    }

    static void stand(GameTestHelper t, ServerPlayer p, BlockPos abs) { p.teleportTo(abs.getX() + 2.5, abs.getY(), abs.getZ() + 2.5); }

    static GlobalPos at(GameTestHelper t, BlockPos abs) { return GlobalPos.of(t.getLevel().dimension(), abs); }

    static void act(ServerPlayer p, BlockPos h, Ranch.Action a, UUID id) { DrekkiNet.onAction(p, new HatcheryAction(h, a.ordinal(), id == null ? HatcheryAction.NONE : id)); }

    static void edit(ServerPlayer p, BlockPos h, int op, UUID id) { DrekkiNet.onEdit(p, new HatcheryEdit(h, op, null, id, "")); }

    /** the game's own tick check of an open screen (ServerPlayer.tick) */
    static boolean keepsScreen(ServerPlayer p) {
        if (!p.containerMenu.stillValid(p)) { p.closeContainer(); return false; }
        return true;
    }

    /** a click on the drekki with an empty hand: its screen, by the interaction's own rules */
    static DrekkiMenu clickDrekki(ServerPlayer p, DrekkiEntity d) {
        p.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
        p.closeContainer();
        d.interact(p, InteractionHand.MAIN_HAND);
        return p.containerMenu instanceof DrekkiMenu m && m.drekki == d ? m : null;
    }

    static void done(GameTestHelper t, ServerPlayer... ps) {
        for (ServerPlayer p : ps) { SiteTests.cleanUp(t, p); Ranch.TEST_SCREENS.remove(p.getUUID()); }
        t.succeed();
    }

    /** finding 1: filed at the grantee's own hatchery with Owner rights once, then Owner rights taken away: the grantee's
     *  hatchery is not its home (no check in there, the logout sends it to its owner) */
    @GameTest(template = "field", timeoutTicks = 300)
    public static void aBaseAtTheGranteesHatcheryIsNotItsHome(GameTestHelper t) {
        BlockPos a = SiteTests.stable(t, A), b = SiteTests.stable(t, B);
        ServerPlayer p = named(t, "Owner1", a), q = named(t, "Grantee1", a);
        Roster r = Ranch.roster(t.getLevel().getServer());
        Roster.Entry e = SiteTests.hatch(t, p, a);
        stand(t, q, b);
        SiteTests.hatch(t, q, b);
        KeepTests.grant(t, p, q, Grant.ALL, at(t, a), Access.Group.ALL_BITS);
        stand(t, q, a);
        act(q, a, Ranch.Action.CHECK_OUT, e.id);
        stand(t, q, b);
        act(q, b, Ranch.Action.CHECK_IN, null);
        t.assertTrue(e.livesAt(at(t, b)) && at(t, b).equals(e.base), "setup: Owner rights filed it at the grantee's hatchery: " + e.where);
        KeepTests.grant(t, p, q, Grant.ALL, at(t, a), Access.Group.ALL_BITS & ~OWNER.bit);
        act(q, b, Ranch.Action.CHECK_OUT, e.id);
        t.assertTrue(e.where == Where.OUT && q.getUUID().equals(e.holder), "Take out: out with the grantee");
        act(q, b, Ranch.Action.CHECK_IN, null);
        t.assertTrue(e.where == Where.OUT && q.getUUID().equals(e.holder), "no check in at the grantee's hatchery, though it is its base");
        KeepTests.logout(q);
        t.assertFalse(e.livesAt(at(t, b)), "the logout did not send it to the grantee's hatchery");
        t.assertTrue(e.where == Where.OUT && e.holder == null && r.out(p.getUUID()) == e, "it went to its owner (online, nothing out): " + e.where);
        done(t, p, q);
    }

    /** findings 2, 5 and 11: a loan through the drekki screen's packet; the borrower keeps the gear on; the owner calls it
     *  home from the roster (Return home and Transfer here); a grantee with Take out cannot call a lent one; the
     *  borrower's own Return home through the real screen's button */
    @GameTest(template = "field", timeoutTicks = 300)
    public static void theOwnerCallsALentDrekkiHomeFromTheRoster(GameTestHelper t) {
        BlockPos a = SiteTests.stable(t, A);
        ServerPlayer p = named(t, "Owner2", a), q = named(t, "Borrower2", a), g = named(t, "Grantee2", a);
        Roster.Entry e = SiteTests.hatch(t, p, a);
        GlobalPos home = at(t, a);
        DrekkiEntity d = Ranch.liveOf(e.id);
        d.setGear(1, d.barding(), d.dye());  /* a hat on it */
        t.assertTrue(clickDrekki(p, d) != null, "the owner's click opens its screen");
        DrekkiNet.onLend(p, new LendAct(d.getUUID(), LendAct.LEND, "Borrower2"));
        t.assertTrue(e.lent && q.getUUID().equals(e.holder), "lent through the screen's packet: " + e.where + " " + e.holder);
        DrekkiMenu bm = clickDrekki(q, Ranch.liveOf(e.id));
        t.assertTrue(bm != null && keepsScreen(q), "the borrower's click opens its screen (Handle by the loan)");
        t.assertFalse(bm.getSlot(0).mayPickup(q), "a borrower cannot take the hat off (finding 5)");
        bm.clicked(0, 0, net.minecraft.world.inventory.ClickType.QUICK_MOVE, q);
        t.assertTrue(Ranch.liveOf(e.id).hat() == 1, "nor shift-click it off");
        KeepTests.grant(t, p, g, Grant.ALL, home, TAKE_OUT.bit | CARE.bit);
        Ranch.openHatchery(g, a);
        edit(g, a, HatcheryEdit.CALL_BACK, e.id);
        t.assertTrue(e.lent && q.getUUID().equals(e.holder), "Take out does not call a lent one home");
        Ranch.openHatchery(p, a);
        t.assertTrue(p.containerMenu instanceof HatcheryMenu && keepsScreen(p), "the owner's hatchery screen opens");
        edit(p, a, HatcheryEdit.CALL_BACK, e.id);
        t.assertTrue(e.livesAt(home) && !e.lent && e.holder == null, "Return home on the roster row: home (" + e.where + ")");
        /* the hatchery puts the called one back in the world on its own tick */
        t.startSequence()
            .thenWaitUntil(() -> t.assertTrue(Ranch.liveOf(e.id) != null, "back at its hatchery in the world"))
            .thenExecute(() -> {
                t.assertTrue(clickDrekki(p, Ranch.liveOf(e.id)) != null, "setup: its screen again");
                DrekkiNet.onLend(p, new LendAct(Ranch.liveOf(e.id).getUUID(), LendAct.LEND, "Borrower2"));
                Ranch.openHatchery(p, a);
                edit(p, a, HatcheryEdit.TRANSFER, e.id);
                t.assertTrue(e.livesAt(home) && e.holder == null, "Transfer here on a lent one calls it home too");
            })
            .thenWaitUntil(() -> t.assertTrue(Ranch.liveOf(e.id) != null, "back at its hatchery in the world"))
            .thenExecute(() -> {
                t.assertTrue(clickDrekki(p, Ranch.liveOf(e.id)) != null, "setup: its screen again");
                DrekkiNet.onLend(p, new LendAct(Ranch.liveOf(e.id).getUUID(), LendAct.LEND, "Borrower2"));
                DrekkiMenu again = clickDrekki(q, Ranch.liveOf(e.id));
                t.assertTrue(again != null && again.clickMenuButton(q, DrekkiMenu.RECALL), "the borrower's Return home button");
                t.assertTrue(e.livesAt(home) && e.holder == null, "the borrower sent it home");
                SiteTests.cleanUp(t, p);
                for (ServerPlayer x : new ServerPlayer[]{p, q, g}) Ranch.TEST_SCREENS.remove(x.getUUID());
            })
            .thenSucceed();
    }

    /** findings 3 and 10: Owner rights alone (no Handle): the drekki screen opens (its gear locked) and the roster's Take
     *  ownership works; it is refused while the taker has a drekki out, then brings the drekki out to the taker */
    @GameTest(template = "field", timeoutTicks = 300)
    public static void ownerRightsAloneTakeOwnershipFromTheRoster(GameTestHelper t) {
        BlockPos a = SiteTests.stable(t, A), b = SiteTests.stable(t, B);
        ServerPlayer p = named(t, "Owner3", a), q = named(t, "Taker3", a);
        Roster r = Ranch.roster(t.getLevel().getServer());
        Roster.Entry e = SiteTests.hatch(t, p, a);
        stand(t, q, b);
        Roster.Entry own = SiteTests.hatch(t, q, b);
        stand(t, q, a);
        KeepTests.grant(t, p, q, Grant.THIS, at(t, a), OWNER.bit);
        t.assertTrue((GrantEdits.groupsOn(q, e) & OWNER.bit) != 0 && (GrantEdits.groupsOn(q, e) & HANDLE.bit) == 0, "the row's groups: Owner rights, no Handle");
        DrekkiMenu m = clickDrekki(q, Ranch.liveOf(e.id));
        t.assertTrue(m != null && keepsScreen(q), "Owner rights alone open the drekki screen");
        t.assertTrue(m.gearLocked(q) && !m.getSlot(0).mayPickup(q), "its gear stays locked without Handle");
        Ranch.openHatchery(q, a);
        t.assertTrue(q.containerMenu instanceof HatcheryMenu && keepsScreen(q), "the hatchery screen opens for Owner rights");
        stand(t, q, b);
        act(q, b, Ranch.Action.CHECK_OUT, own.id);
        t.assertTrue(r.out(q.getUUID()) == own, "setup: the taker's own drekki is out");
        stand(t, q, a);
        Ranch.openHatchery(q, a);
        edit(q, a, HatcheryEdit.TAKE_OWNERSHIP, e.id);
        t.assertTrue(e.owner.equals(p.getUUID()), "refused while the taker has another drekki out (finding 10)");
        stand(t, q, b);
        act(q, b, Ranch.Action.CHECK_IN, null);
        stand(t, q, a);
        Ranch.openHatchery(q, a);
        edit(q, a, HatcheryEdit.TAKE_OWNERSHIP, e.id);
        t.assertTrue(e.owner.equals(q.getUUID()), "the roster's Take ownership");
        t.assertTrue(e.where == Where.OUT && e.holder == null && r.out(q.getUUID()) == e && !r.at(at(t, a)).contains(e), "it came out with the taker and left the old hatchery");
        done(t, p, q);
    }

    /** finding 6: a hold saved with its holder gone and no logout (a crash): the server's start sends it home */
    @GameTest(template = "field", timeoutTicks = 200)
    public static void aHoldWithItsHolderGoneEndsWithoutALogout(GameTestHelper t) {
        BlockPos a = SiteTests.stable(t, A);
        ServerPlayer p = named(t, "Owner4", a);
        Roster r = Ranch.roster(t.getLevel().getServer());
        Roster.Entry e = SiteTests.hatch(t, p, a);
        DrekkiEntity d = Ranch.liveOf(e.id);
        if (d != null) d.discard();
        r.move(e, Where.OUT, null);
        r.hold(e, UUID.randomUUID(), true);  /* as saved before a crash: lent to a player who is not online */
        Keep.endOrphanHolds(t.getLevel().getServer());  /* what the server's start runs */
        t.assertTrue(e.livesAt(at(t, a)) && e.holder == null && !e.lent, "home with no logout event: " + e.where);
        done(t, p);
    }

    /** finding 7: another owner's drekki at a hatchery is listed to a player on that owner's own list beyond Care, and to
     *  its holder; Care alone sees none of it */
    @GameTest(template = "field", timeoutTicks = 200)
    public static void anotherOwnersDrekkiIsListedOnlyFromTheirList(GameTestHelper t) {
        BlockPos a = SiteTests.stable(t, A), b = SiteTests.stable(t, B);
        ServerPlayer p = named(t, "Host5", a), o = named(t, "Other5", a), v = named(t, "Viewer5", a);
        Roster r = Ranch.roster(t.getLevel().getServer());
        SiteTests.hatch(t, p, a);
        stand(t, o, b);
        Roster.Entry x = SiteTests.hatch(t, o, b);
        DrekkiEntity xd = Ranch.liveOf(x.id);
        if (xd != null) xd.discard();
        r.move(x, Where.HOME, at(t, a));  /* moved to the host's hatchery (Owner rights) */
        KeepTests.grant(t, p, v, Grant.THIS, at(t, a), CARE.bit);  /* the host lets the viewer see the hatchery */
        KeepTests.grant(t, o, v, Grant.ALL, at(t, b), CARE.bit);
        HatcheryBlockEntity be = (HatcheryBlockEntity) t.getLevel().getBlockEntity(a);
        Ranch.openHatchery(v, a);
        t.assertTrue(v.containerMenu instanceof HatcheryMenu, "setup: the viewer's screen opens");
        t.assertFalse(Sites.view(v, be).rows().stream().anyMatch(row -> row.id().equals(x.id)), "Care alone: the other owner's drekki is not listed");
        KeepTests.grant(t, o, v, Grant.ALL, at(t, b), CARE.bit | HANDLE.bit);
        t.assertTrue(Sites.view(v, be).rows().stream().anyMatch(row -> row.id().equals(x.id)), "on that owner's list beyond Care: listed");
        done(t, p, o, v);
    }

    /** finding 9: a bridge between two lines keeps the longer line's diet, not the dropped line's */
    @GameTest(template = "field", timeoutTicks = 200)
    public static void aBridgeKeepsTheKeptLinesDiet(GameTestHelper t) {
        BlockPos a = SiteTests.stable(t, A), b = SiteTests.stable(t, B);
        ServerPlayer p = named(t, "Troughs6", a);
        SiteTests.hatch(t, p, a);
        SiteTests.hatch(t, p, b);
        TroughBlockEntity l1 = trough(t, p, 0, tuned(p, t, a), null, 0);
        trough(t, p, 1, tuned(p, t, a), 0, 0);
        for (int dx = 0; dx <= 1; dx++) diet(t, dx, 2);  /* the short line fed: diet 2 */
        trough(t, p, 3, tuned(p, t, b), null, 0);
        trough(t, p, 4, tuned(p, t, b), 3, 0);
        TroughBlockEntity l2 = trough(t, p, 5, tuned(p, t, b), 4, 0);
        /* the bridge's placement state carries the left neighbor's diet, as getStateForPlacement gives it */
        TroughBlockEntity bridge = trough(t, p, 2, new ItemStack(DrekkiBlocks.TROUGH.get()), 1, 2);
        t.assertTrue(TroughBlock.line(t.getLevel(), bridge.getBlockPos()).size() == 4, "setup: the bridge joined the longer line");
        for (BlockPos q : TroughBlock.line(t.getLevel(), l2.getBlockPos()))
            t.assertTrue(t.getLevel().getBlockState(q).getValue(TroughBlock.DIET) == 0, "the kept line keeps its own diet (none), not the dropped line's");
        t.assertTrue(t.getLevel().getBlockState(l1.getBlockPos()).getValue(TroughBlock.DIET) == 2, "the dropped line keeps its diet");
        done(t, p);
    }

    private static ItemStack tuned(ServerPlayer p, GameTestHelper t, BlockPos hatchery) {
        ItemStack s = new ItemStack(DrekkiBlocks.TROUGH.get());
        dev.frosthaven.ranchercompanion.block.TroughLinks.tune(p, (HatcheryBlockEntity) t.getLevel().getBlockEntity(hatchery), s);
        return s;
    }

    private static void diet(GameTestHelper t, int dx, int diet) {
        BlockPos abs = t.absolutePos(ROW.offset(dx, 0, 0));
        t.getLevel().setBlock(abs, t.getLevel().getBlockState(abs).setValue(TroughBlock.DIET, diet), 3);
    }

    /** a trough facing north at row + dx, joined as getStateForPlacement joins, with that placement's diet */
    private static TroughBlockEntity trough(GameTestHelper t, ServerPlayer p, int dx, ItemStack item, Integer against, int diet) {
        BlockPos abs = t.absolutePos(ROW.offset(dx, 0, 0));
        Level l = t.getLevel();
        BlockState st = DrekkiBlocks.TROUGH.get().defaultBlockState().setValue(TroughBlock.FACING, Direction.NORTH);
        st = st.setValue(TroughBlock.LEFT, l.getBlockState(abs.relative(TroughBlock.left(st))).is(DrekkiBlocks.TROUGH.get()))
            .setValue(TroughBlock.RIGHT, l.getBlockState(abs.relative(TroughBlock.right(st))).is(DrekkiBlocks.TROUGH.get())).setValue(TroughBlock.DIET, diet);
        l.setBlock(abs, st, 3);
        TroughBlock.placedAgainst(against == null ? null : t.absolutePos(ROW.offset(against, 0, 0)));
        st.getBlock().setPlacedBy(l, abs, l.getBlockState(abs), p, item);
        return (TroughBlockEntity) l.getBlockEntity(abs);
    }
}
