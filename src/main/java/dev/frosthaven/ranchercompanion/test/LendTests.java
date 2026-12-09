package dev.frosthaven.ranchercompanion.test;

import static dev.frosthaven.ranchercompanion.ranch.Access.Group.CARE;
import static dev.frosthaven.ranchercompanion.ranch.Access.Group.HANDLE;
import static dev.frosthaven.ranchercompanion.ranch.Access.Group.MANAGE;

import dev.frosthaven.ranchercompanion.RancherCompanion;
import dev.frosthaven.ranchercompanion.entity.BagMenu;
import dev.frosthaven.ranchercompanion.entity.DrekkiEntity;
import dev.frosthaven.ranchercompanion.entity.DrekkiMenu;
import dev.frosthaven.ranchercompanion.item.Barding;
import dev.frosthaven.ranchercompanion.item.DrekkiItems;
import dev.frosthaven.ranchercompanion.ranch.Access;
import dev.frosthaven.ranchercompanion.ranch.Checkout;
import dev.frosthaven.ranchercompanion.ranch.Grant;
import dev.frosthaven.ranchercompanion.ranch.Grants;
import dev.frosthaven.ranchercompanion.ranch.Keep;
import dev.frosthaven.ranchercompanion.ranch.Lends;
import dev.frosthaven.ranchercompanion.ranch.Ranch;
import dev.frosthaven.ranchercompanion.ranch.Roster;
import dev.frosthaven.ranchercompanion.ranch.Roster.Where;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * 0.11.2 (Shane, 2026-12-08): Manage lends a drekki and opens its bag; the Manage lender may end the loan; the borrower
 * stands within 5 blocks of the drekki, in the same world; the borrower opens the bag and takes the barding off and puts
 * it back, never the hat, until the loan ends.
 */
@GameTestHolder(RancherCompanion.ID)
@PrefixGameTestTemplate(false)
public final class LendTests {
    private LendTests() {}

    private static final BlockPos A = KeepTests.A;

    /** the player beside this drekki in the world (a loan's borrower stands within 5 blocks of it) */
    static void near(ServerPlayer p, Roster.Entry e) { DrekkiEntity d = Ranch.liveOf(e.id); if (d != null) beside(p, d, 1); }

    /** the player beside the drekki, dx blocks east of it, in its world */
    private static void beside(ServerPlayer p, DrekkiEntity d, double dx) {
        if (p.level() != d.level()) p.setServerLevel((ServerLevel) d.level());
        p.moveTo(d.getX() + dx, d.getY(), d.getZ());
    }

    @GameTest(template = "field", timeoutTicks = 300)
    public static void manageLendsAndItsLenderEndsTheLoan(GameTestHelper t) {
        BlockPos a = SiteTests.stable(t, A);
        ServerPlayer p = KeepTests.player(t), q = KeepTests.player(t), b = KeepTests.player(t), g = KeepTests.player(t);
        Roster.Entry e = SiteTests.hatch(t, p, a);
        GlobalPos home = KeepTests.at(t, a);
        beside(b, Ranch.liveOf(e.id), 2);
        KeepTests.grant(t, p, q, Grant.THIS, home, CARE.bit | HANDLE.bit);
        t.assertFalse(Lends.lend(q, e, b), "without Manage: no lend");
        Grants.get(t.getLevel().getServer()).groups(p.getUUID(), q.getUUID(), MANAGE.bit);
        t.assertFalse(Lends.lend(q, e, q), "a Manage player does not lend to themselves");
        t.assertFalse(Lends.lend(q, e, p), "nor to its owner");
        t.assertTrue(Lends.lend(q, e, b), "with Manage: lent");
        t.assertTrue(e.lent && b.getUUID().equals(e.holder) && q.getUUID().equals(e.lender) && e.owner.equals(p.getUUID()), "the loan is the owner's, its lender named");
        KeepTests.grant(t, p, g, Grant.THIS, home, MANAGE.bit);
        Keep.callBack(g, e);
        t.assertTrue(e.lent, "another Manage player does not end it");
        t.assertTrue(Keep.callBack(q, e) && e.livesAt(home) && !e.lent && e.lender == null, "its lender ends it: home");
        t.startSequence()
            .thenWaitUntil(() -> t.assertTrue(Ranch.liveOf(e.id) != null, "back at its hatchery in the world"))
            .thenExecute(() -> {
                beside(b, Ranch.liveOf(e.id), 2);
                t.assertTrue(Lends.lend(q, e, b), "lent again");
                t.assertTrue(Checkout.returnHome(p, Ranch.liveOf(e.id)) && e.livesAt(home), "its owner always ends it");
            })
            .thenWaitUntil(() -> t.assertTrue(Ranch.liveOf(e.id) != null, "back again"))
            .thenExecute(() -> {
                beside(b, Ranch.liveOf(e.id), 2);
                t.assertTrue(Lends.lend(q, e, b), "lent a third time");
                Grants.get(t.getLevel().getServer()).groups(p.getUUID(), q.getUUID(), CARE.bit);
                t.assertFalse(Keep.mayEndLoan(q, e), "a lender who lost Manage no longer ends it");
                t.assertTrue(Checkout.returnHome(b, Ranch.liveOf(e.id)) && e.livesAt(home), "the borrower sends it back");
                SiteTests.cleanUp(t, p);
                t.succeed();
            });
    }

    @GameTest(template = "field", timeoutTicks = 200)
    public static void theBorrowerStandsWithinFiveBlocks(GameTestHelper t) {
        BlockPos a = SiteTests.stable(t, A);
        ServerPlayer p = KeepTests.player(t), b = KeepTests.player(t);
        Roster.Entry e = SiteTests.hatch(t, p, a);
        DrekkiEntity d = Ranch.liveOf(e.id);
        d.setNoAi(true);  /* it stays where it is between the moves */
        ServerLevel nether = t.getLevel().getServer().getLevel(Level.NETHER);
        t.assertTrue(nether != null, "setup: the nether");
        b.setServerLevel(nether);
        b.moveTo(d.getX() + 1, d.getY(), d.getZ());
        t.assertFalse(Lends.lend(p, e, b), "another world: refused");
        beside(b, d, 6);
        t.assertFalse(Lends.lend(p, e, b), "6 blocks away: refused");
        t.assertTrue(e.where == Where.HOME && !e.lent, "still at home");
        beside(b, d, 4);
        t.assertTrue(Lends.lend(p, e, b), "4 blocks away: lent");
        SiteTests.cleanUp(t, p);
        t.succeed();
    }

    @GameTest(template = "field", timeoutTicks = 200)
    public static void manageOpensTheBag(GameTestHelper t) {
        BlockPos a = SiteTests.stable(t, A);
        ServerPlayer p = KeepTests.player(t), q = KeepTests.player(t);
        Roster.Entry e = SiteTests.hatch(t, p, a);
        DrekkiEntity d = Ranch.liveOf(e.id);
        d.setLook(2, d.line(), d.diet(), d.astral(), d.horn());
        d.setAccessory(new ItemStack(DrekkiItems.BAGS.get(0).get()));
        net.neoforged.neoforge.items.ItemHandlerHelper.insertItemStacked(d.bagStorage(), new ItemStack(Items.DIAMOND, 3), false);
        KeepTests.grant(t, p, q, Grant.THIS, KeepTests.at(t, a), CARE.bit);
        t.assertFalse(Access.mayBag(q, d), "Care alone: no bag");
        Grants.get(t.getLevel().getServer()).groups(p.getUUID(), q.getUUID(), MANAGE.bit);
        DrekkiMenu screen = new DrekkiMenu(3, q.getInventory(), d);
        t.assertTrue(screen.stillValid(q), "Manage alone opens its screen");
        t.assertTrue(Access.mayBag(q, d), "Manage opens the bag");
        BagMenu bag = new BagMenu(4, q.getInventory(), d, d.bagStorage());
        t.assertTrue(bag.stillValid(q), "the bag stays open for Manage");
        bag.quickMoveStack(q, 0);
        t.assertTrue(q.getInventory().countItem(Items.DIAMOND) == 3, "Manage takes an item out");
        Grants.get(t.getLevel().getServer()).groups(p.getUUID(), q.getUUID(), MANAGE.bit | HANDLE.bit);
        net.neoforged.neoforge.items.ItemHandlerHelper.insertItemStacked(d.bagStorage(), new ItemStack(Items.DIAMOND, 1), false);
        t.assertTrue(screen.getSlot(2).mayPickup(q), "Handle and Manage: a full bag comes off too");
        Grants.get(t.getLevel().getServer()).groups(p.getUUID(), q.getUUID(), HANDLE.bit);
        t.assertFalse(bag.stillValid(q) || screen.getSlot(2).mayPickup(q), "Handle alone: the bag shuts, a full bag stays on");
        SiteTests.cleanUp(t, p);
        t.succeed();
    }

    @GameTest(template = "field", timeoutTicks = 300)
    public static void theBorrowerOpensTheBagAndTakesTheBarding(GameTestHelper t) {
        BlockPos a = SiteTests.stable(t, A);
        ServerPlayer p = KeepTests.player(t), b = KeepTests.player(t);
        Roster.Entry e = SiteTests.hatch(t, p, a);
        DrekkiEntity d = Ranch.liveOf(e.id);
        d.setLook(2, d.line(), d.diet(), d.astral(), d.horn());
        d.setGear(1, d.barding(), d.dye());  /* a hat */
        d.setBardingItem(GearTests.barding(Barding.IRON));
        d.setAccessory(new ItemStack(DrekkiItems.BAGS.get(0).get()));
        net.neoforged.neoforge.items.ItemHandlerHelper.insertItemStacked(d.bagStorage(), new ItemStack(Items.EMERALD, 2), false);
        Ranch.touch(d);
        beside(b, d, 2);
        t.assertTrue(Lends.lend(p, e, b), "setup: lent");
        DrekkiEntity lent = Ranch.liveOf(e.id);
        beside(b, lent, 1);
        t.assertTrue(Access.mayBag(b, lent), "the borrower opens the bag");
        BagMenu bag = new BagMenu(4, b.getInventory(), lent, lent.bagStorage());
        bag.quickMoveStack(b, 0);
        t.assertTrue(b.getInventory().countItem(Items.EMERALD) == 2, "and takes an item");
        DrekkiMenu m = new DrekkiMenu(5, b.getInventory(), lent);
        t.assertFalse(m.getSlot(0).mayPickup(b), "the hat stays on");
        t.assertFalse(m.getSlot(2).mayPickup(b), "the bag itself stays on");
        t.assertTrue(m.getSlot(1).mayPickup(b), "the barding comes off");
        m.quickMoveStack(b, 1);
        t.assertTrue(lent.bardingItem().isEmpty() && b.getInventory().countItem(DrekkiItems.BARDING.get(Barding.IRON).get()) == 1, "barding off, in the borrower's inventory");
        int at = -1;
        for (int i = m.gearSlots(); i < m.slots.size(); i++) if (m.getSlot(i).getItem().getItem() instanceof dev.frosthaven.ranchercompanion.item.BardingItem) at = i;
        t.assertTrue(at >= 0, "setup: the barding in the screen's inventory");
        m.quickMoveStack(b, at);
        t.assertTrue(!lent.bardingItem().isEmpty(), "the borrower puts it back on");
        t.assertTrue(Checkout.returnHome(p, lent) && !e.lent, "its owner ends the loan");
        t.assertFalse(Access.mayBag(b, lent) || bag.stillValid(b), "the loan ended: the bag is refused");
        SiteTests.cleanUp(t, p);
        t.succeed();
    }
}
