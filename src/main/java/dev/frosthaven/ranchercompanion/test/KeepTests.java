package dev.frosthaven.ranchercompanion.test;

import static dev.frosthaven.ranchercompanion.ranch.Access.Group.BREED;
import static dev.frosthaven.ranchercompanion.ranch.Access.Group.CARE;
import static dev.frosthaven.ranchercompanion.ranch.Access.Group.HANDLE;
import static dev.frosthaven.ranchercompanion.ranch.Access.Group.MANAGE;
import static dev.frosthaven.ranchercompanion.ranch.Access.Group.OWNER;
import static dev.frosthaven.ranchercompanion.ranch.Access.Group.TAKE_OUT;

import dev.frosthaven.ranchercompanion.RancherCompanion;
import dev.frosthaven.ranchercompanion.block.HatcheryMenu;
import dev.frosthaven.ranchercompanion.entity.DrekkiEntity;
import dev.frosthaven.ranchercompanion.item.DrekkiItems;
import dev.frosthaven.ranchercompanion.net.HatcheryEdit;
import dev.frosthaven.ranchercompanion.ranch.Access;
import dev.frosthaven.ranchercompanion.ranch.Carriers;
import dev.frosthaven.ranchercompanion.ranch.Checkout;
import dev.frosthaven.ranchercompanion.ranch.Grant;
import dev.frosthaven.ranchercompanion.ranch.Grants;
import dev.frosthaven.ranchercompanion.ranch.Keep;
import dev.frosthaven.ranchercompanion.ranch.Ranch;
import dev.frosthaven.ranchercompanion.ranch.Roster;
import dev.frosthaven.ranchercompanion.ranch.Roster.Where;
import dev.frosthaven.ranchercompanion.ranch.Sites;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * Take out and Owner rights (spec, Owner decides how far access goes): each group on and off through the real actions,
 * and the invariant: nobody keeps, releases, moves away or takes ownership of a drekki without Owner rights or being its
 * owner, through every exit (check in elsewhere, Transfer here, a carrier, release, take ownership, riding away and
 * logging off, the grant removed while out). Owner rights then open each of those.
 */
@GameTestHolder(RancherCompanion.ID)
@PrefixGameTestTemplate(false)
public final class KeepTests {
    private KeepTests() {}

    static final BlockPos A = new BlockPos(6, 1, 6), B = new BlockPos(22, 1, 6);

    @SuppressWarnings("removal")
    static ServerPlayer player(GameTestHelper t) {
        ServerPlayer p = t.makeMockServerPlayerInLevel();
        p.moveTo(t.absoluteVec(A.offset(2, 0, 2).getCenter()));
        return p;
    }

    static GlobalPos at(GameTestHelper t, BlockPos abs) { return GlobalPos.of(t.getLevel().dimension(), abs); }

    static void grant(GameTestHelper t, ServerPlayer owner, ServerPlayer guest, int scope, GlobalPos here, int bits) {
        Grants g = Grants.get(t.getLevel().getServer());
        g.add(owner.getUUID(), guest.getUUID(), "guest", here);
        g.scope(owner.getUUID(), guest.getUUID(), scope, here);
        g.groups(owner.getUUID(), guest.getUUID(), bits);
    }

    static void logout(ServerPlayer p) { Ranch.onLogout(new PlayerEvent.PlayerLoggedOutEvent(p)); }

    static final int FOUR = CARE.bit | HANDLE.bit | MANAGE.bit | BREED.bit;

    @GameTest(template = "field", timeoutTicks = 200)
    public static void takeOutAndOwnerRightsOnAndOff(GameTestHelper t) {
        BlockPos a = SiteTests.stable(t, A);
        ServerPlayer p = player(t), q = player(t);
        Roster r = Ranch.roster(t.getLevel().getServer());
        Roster.Entry e = SiteTests.hatch(t, p, a);
        grant(t, p, q, Grant.THIS, at(t, a), FOUR);
        Ranch.act(q, a, Ranch.Action.CHECK_OUT, e.id);
        t.assertTrue(e.livesAt(at(t, a)), "the four groups: no check out");
        Ranch.act(q, a, Ranch.Action.RELEASE, e.id);
        t.assertTrue(r.get(e.id) != null, "the four groups: no release");
        grant(t, p, q, Grant.THIS, at(t, a), FOUR | TAKE_OUT.bit);
        Ranch.act(q, a, Ranch.Action.CHECK_OUT, e.id);
        t.assertTrue(e.where == Where.OUT && q.getUUID().equals(e.holder) && !e.lent && r.out(q.getUUID()) == e && r.out(p.getUUID()) == null && e.owner.equals(p.getUUID()),
            "Take out: out with the grantee, still the owner's: " + e.where);
        DrekkiEntity d = Ranch.liveOf(e.id);
        t.assertTrue(d != null && q.getUUID().equals(d.keeper()) && d.leader() == q, "it follows the grantee");
        t.assertTrue(Keep.mayCarry(q, d), "Take out covers a carrier");
        Ranch.act(q, a, Ranch.Action.RELEASE, e.id);
        t.assertTrue(r.get(e.id) != null, "Take out without Owner rights: no release");
        Ranch.act(q, a, Ranch.Action.CHECK_IN, null);
        t.assertTrue(e.livesAt(at(t, a)) && e.holder == null && r.out(q.getUUID()) == null, "checked in at its owner's hatchery");
        grant(t, p, q, Grant.THIS, at(t, a), Access.Group.ALL_BITS);
        Ranch.act(q, a, Ranch.Action.RELEASE, e.id);
        t.assertTrue(r.get(e.id) == null, "Owner rights: release");
        SiteTests.cleanUp(t, p);
        t.succeed();
    }

    @GameTest(template = "field", timeoutTicks = 300)
    public static void takeOutWithoutOwnerRightsNeverKeepsIt(GameTestHelper t) {
        BlockPos a = SiteTests.stable(t, A), b = SiteTests.stable(t, B);
        ServerPlayer p = player(t), q = player(t);
        Roster r = Ranch.roster(t.getLevel().getServer());
        Roster.Entry e = SiteTests.hatch(t, p, a);
        Roster.Entry own = SiteTests.hatch(t, q, b);  /* q's own hatchery is b */
        GlobalPos home = at(t, a);
        grant(t, p, q, Grant.ALL, home, Access.Group.ALL_BITS & ~OWNER.bit);
        Ranch.act(q, a, Ranch.Action.CHECK_OUT, e.id);
        t.assertTrue(q.getUUID().equals(e.holder), "setup: out with the grantee");
        /* check in at the grantee's own hatchery */
        Ranch.act(q, b, Ranch.Action.CHECK_IN, null);
        t.assertTrue(e.where == Where.OUT && q.getUUID().equals(e.holder), "never checked in at the grantee's own hatchery");
        /* Transfer here at the grantee's hatchery */
        q.containerMenu = new HatcheryMenu(1, q.getInventory(), b, null);
        Sites.edit(q, new HatcheryEdit(b, HatcheryEdit.TRANSFER, null, e.id, ""));
        t.assertTrue(e.where == Where.OUT && !e.livesAt(at(t, b)), "never transferred to the grantee's hatchery");
        /* a carrier, then a check in at the grantee's hatchery */
        q.getInventory().setItem(0, new ItemStack(DrekkiItems.SMALL_CARRIER.get()));
        Carriers.carry(q, Ranch.liveOf(e.id), q.getInventory().getItem(0));
        t.assertTrue(e.where == Where.CARRIED && q.getUUID().equals(e.keeper()), "setup: carried by the grantee");
        Ranch.act(q, b, Ranch.Action.CHECK_IN, null);
        t.assertTrue(e.where == Where.CARRIED, "a carried one is not checked in at the grantee's hatchery either");
        /* release and take ownership */
        Ranch.act(q, b, Ranch.Action.RELEASE, e.id);
        t.assertFalse(Keep.takeOwnership(q, e), "no take ownership");
        t.assertTrue(r.get(e.id) != null && e.owner.equals(p.getUUID()), "no release, still the owner's");
        /* logging off with it in the carrier: home to its hatchery, the carrier empty */
        logout(q);
        t.assertTrue(e.livesAt(home) && e.holder == null && r.out(q.getUUID()) == null, "logout: home to its own hatchery: " + e.where);
        ItemStack held = q.getInventory().items.stream().filter(s -> s.is(DrekkiItems.SMALL_CARRIER.get())).findFirst().orElse(ItemStack.EMPTY);
        t.assertFalse(dev.frosthaven.ranchercompanion.item.CarrierItem.full(held), "the carrier is empty again");
        /* riding it away, then logging off */
        Ranch.act(q, a, Ranch.Action.CHECK_OUT, e.id);
        DrekkiEntity d = Ranch.liveOf(e.id);
        t.assertTrue(d != null && q.startRiding(d, true), "setup: riding it");
        q.teleportTo(q.getX() + 40, q.getY(), q.getZ());
        logout(q);
        t.assertTrue(e.livesAt(home) && !q.isPassenger(), "ridden away and logged off: home, the rider off it");
        /* the grant removed while out */
        Ranch.act(q, a, Ranch.Action.CHECK_OUT, e.id);
        t.assertTrue(q.getUUID().equals(e.holder), "setup: out again");
        Grants.get(t.getLevel().getServer()).groups(p.getUUID(), q.getUUID(), FOUR);
        Keep.recheck(t.getLevel().getServer());
        t.assertTrue(e.livesAt(home) && e.holder == null, "the grant removed while out: home");
        /* control: the grantee's own drekki goes into their own hatchery */
        t.assertTrue(own.livesAt(at(t, b)), "control: the grantee's own lives at their hatchery");
        SiteTests.cleanUp(t, p);
        SiteTests.cleanUp(t, q);
        t.succeed();
    }

    @GameTest(template = "field", timeoutTicks = 300)
    public static void ownerRightsOpenEveryExit(GameTestHelper t) {
        BlockPos a = SiteTests.stable(t, A), b = SiteTests.stable(t, B);
        ServerPlayer p = player(t), q = player(t);
        Roster r = Ranch.roster(t.getLevel().getServer());
        Roster.Entry e = SiteTests.hatch(t, p, a), f = SiteTests.hatch(t, p, a);
        SiteTests.hatch(t, q, b);
        grant(t, p, q, Grant.ALL, at(t, a), Access.Group.ALL_BITS);
        Ranch.act(q, a, Ranch.Action.CHECK_OUT, e.id);
        Ranch.act(q, b, Ranch.Action.CHECK_IN, null);
        t.assertTrue(e.livesAt(at(t, b)) && e.owner.equals(p.getUUID()), "Owner rights: checked in at the grantee's own hatchery, still the owner's");
        q.containerMenu = new HatcheryMenu(1, q.getInventory(), b, null);
        Sites.edit(q, new HatcheryEdit(b, HatcheryEdit.TRANSFER, null, f.id, ""));
        t.assertTrue(f.livesAt(at(t, b)), "Owner rights: Transfer here to the grantee's hatchery");
        /* Take ownership as the drekki screen sends it: the entity's UUID (the client has no roster id), its screen open */
        DrekkiEntity fd = Ranch.liveOf(f.id);
        q.containerMenu = new dev.frosthaven.ranchercompanion.entity.DrekkiMenu(2, q.getInventory(), fd);
        dev.frosthaven.ranchercompanion.ranch.Lends.apply(q, new dev.frosthaven.ranchercompanion.net.LendAct(java.util.UUID.randomUUID(), dev.frosthaven.ranchercompanion.net.LendAct.TAKE, ""));
        t.assertTrue(f.owner.equals(p.getUUID()), "a deal for another entity than the open screen's is ignored");
        q.containerMenu = new dev.frosthaven.ranchercompanion.entity.DrekkiMenu(3, q.getInventory(), fd);
        dev.frosthaven.ranchercompanion.ranch.Lends.apply(q, new dev.frosthaven.ranchercompanion.net.LendAct(fd.getUUID(), dev.frosthaven.ranchercompanion.net.LendAct.TAKE, ""));
        t.assertTrue(f.owner.equals(q.getUUID()) && Ranch.liveOf(f.id).owner().equals(q.getUUID()), "Owner rights: take ownership from the drekki screen");
        Ranch.act(q, a, Ranch.Action.CHECK_OUT, e.id);  /* not at a: e lives at b now */
        Ranch.act(q, b, Ranch.Action.CHECK_OUT, e.id);
        t.assertTrue(q.getUUID().equals(e.holder), "setup: out with the full partner");
        logout(q);
        t.assertTrue(e.where == Where.OUT && q.getUUID().equals(e.holder), "a full partner keeps it over a logout, as an owner does");
        Ranch.act(q, b, Ranch.Action.RELEASE, e.id);
        t.assertTrue(r.get(e.id) == null, "Owner rights: release");
        SiteTests.cleanUp(t, p);
        SiteTests.cleanUp(t, q);
        t.succeed();
    }

    @GameTest(template = "field", timeoutTicks = 300)
    public static void aLendRunsAndEnds(GameTestHelper t) {
        BlockPos a = SiteTests.stable(t, A), b = SiteTests.stable(t, B);
        ServerPlayer p = player(t), q = player(t);
        Roster r = Ranch.roster(t.getLevel().getServer());
        Roster.Entry e = SiteTests.hatch(t, p, a), g = SiteTests.hatch(t, p, a);
        SiteTests.hatch(t, q, b);
        GlobalPos home = at(t, a);
        LendTests.near(q, e);
        t.assertTrue(dev.frosthaven.ranchercompanion.ranch.Lends.lend(p, e, q), "the owner lends it, no grant needed");
        t.assertTrue(e.where == Where.OUT && e.lent && q.getUUID().equals(e.holder) && r.out(q.getUUID()) == e && e.owner.equals(p.getUUID()), "lent: out with the borrower");
        DrekkiEntity d = Ranch.liveOf(e.id);
        t.assertTrue(d != null && d.lent() && q.getUUID().equals(d.keeper()), "the drekki knows (both screens read it)");
        for (Access.Group gr : Access.Group.values()) t.assertTrue(Access.may(q, e, gr) == (gr == CARE || gr == HANDLE), "a borrower: Care and Handle only, " + gr);
        var row = Sites.view(p, (dev.frosthaven.ranchercompanion.block.HatcheryBlockEntity) t.getLevel().getBlockEntity(a)).rows().stream().filter(x -> x.id().equals(e.id)).findFirst().orElseThrow();
        t.assertTrue(row.note().getString().startsWith("@"), "the owner's roster says @borrower: " + row.note().getString());
        t.assertFalse(dev.frosthaven.ranchercompanion.ranch.Lends.lend(q, e, p), "the borrower cannot lend it on");
        Ranch.act(q, b, Ranch.Action.RELEASE, e.id);
        Ranch.act(q, b, Ranch.Action.CHECK_IN, null);
        t.assertTrue(r.get(e.id) != null && e.where == Where.OUT, "the borrower neither releases it nor checks it in at their hatchery");
        t.assertFalse(Keep.takeOwnership(q, e), "nor takes it over");
        t.assertFalse(dev.frosthaven.ranchercompanion.ranch.Lends.lend(p, g, q), "one drekki out with a player at a time: a second loan to them is refused");
        t.assertTrue(Checkout.returnHome(q, d) && e.livesAt(home) && !e.lent, "the borrower sends it back: home");
        /* the hatchery puts it back in the world on its own tick; a loan starts from the drekki there (0.11.2) */
        t.startSequence()
            .thenWaitUntil(() -> t.assertTrue(Ranch.liveOf(e.id) != null, "back at its hatchery in the world"))
            .thenExecute(() -> {
                LendTests.near(q, e);
                t.assertTrue(dev.frosthaven.ranchercompanion.ranch.Lends.lend(p, e, q), "lent again");
                t.assertTrue(Checkout.returnHome(p, Ranch.liveOf(e.id)) && e.livesAt(home), "its owner calls it back: home");
            })
            .thenWaitUntil(() -> t.assertTrue(Ranch.liveOf(e.id) != null, "back again"))
            .thenExecute(() -> {
                LendTests.near(q, e);
                t.assertTrue(dev.frosthaven.ranchercompanion.ranch.Lends.lend(p, e, q), "lent a third time");
                logout(p);
                t.assertTrue(e.lent && q.getUUID().equals(e.holder), "its owner offline: the loan runs on");
                logout(q);
                t.assertTrue(e.livesAt(home) && e.holder == null, "the borrower logs off: home");
                SiteTests.cleanUp(t, p);
                SiteTests.cleanUp(t, q);
                t.succeed();
            });
    }
}
