package dev.frosthaven.ranchercompanion.test;

import dev.frosthaven.ranchercompanion.RancherCompanion;
import dev.frosthaven.ranchercompanion.block.MailboxBlockEntity;
import dev.frosthaven.ranchercompanion.entity.DrekkiEntity;
import dev.frosthaven.ranchercompanion.entity.DrekkiInteract;
import dev.frosthaven.ranchercompanion.entity.DrekkiMenu;
import dev.frosthaven.ranchercompanion.mail.MailCourier;
import dev.frosthaven.ranchercompanion.ranch.Ranch;
import dev.frosthaven.ranchercompanion.ranch.Roster;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * A mail courier hired by the real hire (Shane, 2026-12-11): its owner's plain click opens its screen and the empty-hand
 * sneak click pets it, through the server's packet handler; its bag (the storage the hire needs) stays on through every
 * way the screen takes an item off, while what is in the bag stays the owner's to use; dismissed, the bag comes off.
 */
@GameTestHolder(RancherCompanion.ID)
@PrefixGameTestTemplate(false)
public final class MailCourierBagTests {
    private MailCourierBagTests() {}

    @GameTest(template = "field", timeoutTicks = 200, batch = "courier_bed")
    public static void aHiredCourierOpensOnClickPetsOnSneakAndKeepsItsBag(GameTestHelper t) {
        BlockPos h = SiteTests.stable(t, MailKit.H);
        ServerPlayer p = PartnerReviewTests.named(t, "CourierBagOwner", h);
        MailboxBlockEntity be = MailKit.mailbox(t, p, MailKit.H.offset(2, 0, -3));
        Roster.Entry e = MailKit.courier(t, p, h, be, 2);
        DrekkiEntity d = Ranch.liveOf(e.id);
        t.assertTrue(d != null && d.job() == MailCourier.ROLE, "setup: the live courier is at its job");

        boolean[] r = PetTests.packetClick(p, d, false, ItemStack.EMPTY);
        t.assertTrue(r[0] && !r[1], "the owner's plain click opens the courier's screen: screen " + r[0] + ", pet " + r[1]);
        r = PetTests.packetClick(p, d, true, ItemStack.EMPTY);
        t.assertTrue(!r[0] && r[1], "the owner's empty-hand sneak click pets it: screen " + r[0] + ", pet " + r[1]);
        t.assertTrue(MailCourier.hired(be) == e, "still the mailbox's courier after the clicks");

        t.assertFalse(d.accessory().isEmpty(), "setup: it wears its bag");
        d.bagStorage().insertItem(0, new ItemStack(Items.PAPER, 5), false);
        ItemStack bag = d.accessory().copy();  /* with its contents (they live on the item) */
        DrekkiInteract.openScreen(p, d, false);
        DrekkiMenu m = (DrekkiMenu) p.containerMenu;
        Object[][] tries = {
            {ClickType.PICKUP, 0, "a left click"}, {ClickType.PICKUP, 1, "a right click"}, {ClickType.QUICK_MOVE, 0, "a shift-click"},
            {ClickType.SWAP, 0, "number key 1"}, {ClickType.SWAP, 40, "the offhand key"}, {ClickType.THROW, 0, "the drop key"},
            {ClickType.THROW, 1, "the drop-all key"}, {ClickType.PICKUP_ALL, 0, "a double-click"}};
        for (Object[] k : tries) {
            m.setCarried(k[0] == ClickType.PICKUP_ALL ? new ItemStack(bag.getItem()) : ItemStack.EMPTY);
            m.clicked(2, (int) k[1], (ClickType) k[0], p);
            t.assertTrue(ItemStack.matches(d.accessory(), bag) && ItemStack.matches(m.slots.get(2).getItem(), bag),
                k[2] + " left the bag on (worn " + d.accessory() + ")");
            t.assertFalse(!m.getCarried().isEmpty() && k[0] != ClickType.PICKUP_ALL, k[2] + " put nothing on the cursor");
        }
        m.setCarried(new ItemStack(bag.getItem()));  /* a drag of another bag across the slot: start, the slot, end */
        m.clicked(-999, net.minecraft.world.inventory.AbstractContainerMenu.getQuickcraftMask(0, 0), ClickType.QUICK_CRAFT, p);
        m.clicked(2, net.minecraft.world.inventory.AbstractContainerMenu.getQuickcraftMask(1, 0), ClickType.QUICK_CRAFT, p);
        m.clicked(-999, net.minecraft.world.inventory.AbstractContainerMenu.getQuickcraftMask(2, 0), ClickType.QUICK_CRAFT, p);
        t.assertTrue(ItemStack.matches(d.accessory(), bag) && m.getCarried().is(bag.getItem()), "a drag across the slot changes nothing");
        m.setCarried(new ItemStack(bag.getItem()));
        m.clicked(2, 0, ClickType.PICKUP, p);
        t.assertTrue(ItemStack.matches(d.accessory(), bag) && m.getCarried().is(bag.getItem()), "a click with another bag swaps nothing");
        m.setCarried(ItemStack.EMPTY);
        t.assertTrue(m.quickMoveStack(p, 2).isEmpty() && !d.accessory().isEmpty(), "the menu's own move takes nothing");
        t.assertTrue(d.bagStorage().getStackInSlot(0).is(Items.PAPER) && m.mayOpenBag(p) && dev.frosthaven.ranchercompanion.ranch.Access.mayBag(p, d), "what is in the bag still opens for its owner");
        t.assertTrue(d.bagStorage().extractItem(0, 5, false).getCount() == 5, "and comes out");

        MailCourier.dismiss(p, be);
        t.assertTrue(MailCourier.hired(be) == null && e.role == 0 && e.where != Roster.Where.WORK, "dismissed: off the job (" + e.where + ")");
        Ranch.syncHatchery(t.getLevel(), h);  /* home: back in the world at its hatchery */
        DrekkiEntity after = Ranch.liveOf(e.id);
        t.assertTrue(after != null && after.job() == 0, "dismissed: in the world, no job");
        DrekkiInteract.openScreen(p, after, false);
        DrekkiMenu m2 = (DrekkiMenu) p.containerMenu;
        m2.clicked(2, 0, ClickType.PICKUP, p);
        t.assertTrue(after.accessory().isEmpty() && m2.getCarried().is(bag.getItem()), "no longer hired, its bag comes off");
        m2.setCarried(ItemStack.EMPTY);
        PartnerReviewTests.done(t, p);
    }
}
