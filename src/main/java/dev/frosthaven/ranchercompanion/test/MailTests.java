package dev.frosthaven.ranchercompanion.test;

import static dev.frosthaven.ranchercompanion.test.MailKit.H;

import dev.frosthaven.ranchercompanion.RancherCompanion;
import dev.frosthaven.ranchercompanion.block.MailMenu;
import dev.frosthaven.ranchercompanion.block.MailboxBlockEntity;
import dev.frosthaven.ranchercompanion.entity.DrekkiEntity;
import dev.frosthaven.ranchercompanion.look.Gear;
import dev.frosthaven.ranchercompanion.mail.Letter;
import dev.frosthaven.ranchercompanion.mail.Mail;
import dev.frosthaven.ranchercompanion.mail.MailCourier;
import dev.frosthaven.ranchercompanion.mail.MailData;
import dev.frosthaven.ranchercompanion.mail.MailRules;
import dev.frosthaven.ranchercompanion.net.MailAct;
import dev.frosthaven.ranchercompanion.net.MailRun;
import dev.frosthaven.ranchercompanion.ranch.Ranch;
import dev.frosthaven.ranchercompanion.ranch.Roster;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * The mail's flow on the server (spec, Mail): a send is in flight for its courier's Speed rank's minutes and then
 * arrives; a save and load mid-flight keeps it and its items; recall before it is opened, not after; 7 days unopened and
 * it goes back (a faked wall clock, its own batch); delete only once its items are taken; the Benefactor's letter once,
 * archived not deleted; a full Inbox; no courier, no send; a dismissed courier's letter still arrives; a broken
 * mailbox; one list at two mailboxes (and any player's, MailOpenTests); the News Cap; the receiver's run leaves no entity.
 */
@GameTestHolder(RancherCompanion.ID)
@PrefixGameTestTemplate(false)
public final class MailTests {
    private MailTests() {}

    private static MinecraftServer s(GameTestHelper t) { return t.getLevel().getServer(); }

    @GameTest(template = "field", timeoutTicks = 200, batch = "mail")
    public static void aLetterIsInFlightForItsRanksMinutesThenArrives(GameTestHelper t) {
        BlockPos h = SiteTests.stable(t, H);
        ServerPlayer p = MailKit.player(t, H.offset(2, 0, 2)), q = MailKit.player(t, H.offset(3, 0, 2));
        MailboxBlockEntity be = MailKit.mailbox(t, p, H.offset(2, 0, -3));
        MailboxBlockEntity theirs = MailKit.mailbox(t, q, H.offset(4, 0, -3));
        Roster.Entry c = MailKit.courier(t, p, h, be, 3);
        List<MailRun> runs = new ArrayList<>();
        MailRun.SENT = runs::add;
        try {
            Letter l = MailKit.send(p, be, q, new ItemStack(Items.BREAD, 5));
            t.assertTrue(l != null && l.inFlight() && l.arriveTick - l.sentTick == 2 * MailRules.MINUTE, "Speed A: 2 minutes on the road");
            t.assertTrue(l.items.get(0).is(Items.BREAD) && l.items.get(0).getCount() == 5 && ((MailMenu) p.containerMenu).composeEmpty(), "the items left the slots for the letter");
            t.assertTrue(MailCourier.away(s(t), c) && Ranch.liveOf(c.id) == null, "the courier took the trip: out of the world, its record kept");
            t.assertTrue(runs.stream().anyMatch(r -> r.kind() == MailRun.OFF), "nearby players see it run off");
            Mail.tick(s(t));
            t.assertTrue(l.inFlight() && MailData.get(s(t)).inbox(q.getUUID()).stream().noneMatch(x -> x == l), "before its time: still on the road");
            int before = t.getLevel().getEntitiesOfClass(DrekkiEntity.class, new net.minecraft.world.phys.AABB(theirs.getBlockPos()).inflate(16)).size();
            MailKit.arrive(t, l);
            t.assertTrue(l.delivered && MailData.get(s(t)).inbox(q.getUUID()).contains(l), "arrived in the recipient's Inbox");
            t.assertTrue(runs.stream().anyMatch(r -> r.kind() == MailRun.VISIT), "the receiver's mailbox gets the courier's visit");
            int after = t.getLevel().getEntitiesOfClass(DrekkiEntity.class, new net.minecraft.world.phys.AABB(theirs.getBlockPos()).inflate(16)).size();
            t.assertTrue(after == before, "the visit is only a client's display: no entity at the receiver's mailbox (" + before + " -> " + after + ")");
            t.assertTrue(MailData.get(s(t)).unread(q.getUUID()) > 0, "the recipient has unread mail: their own flag is up (Mail.flagTo)");
            t.assertFalse(MailCourier.away(s(t), c), "its trip is over: it comes back");
        } finally { MailRun.SENT = r -> {}; }
        MailKit.cleanUp(t, p, q);
        t.succeed();
    }

    @GameTest(template = "field", timeoutTicks = 200, batch = "mail")
    public static void eachSpeedRankHasItsMinutes(GameTestHelper t) {
        BlockPos h = SiteTests.stable(t, H);
        ServerPlayer p = MailKit.player(t, H.offset(2, 0, 2)), q = MailKit.player(t, H.offset(3, 0, 2));
        MailboxBlockEntity be = MailKit.mailbox(t, p, H.offset(2, 0, -3));
        Roster.Entry c = MailKit.courier(t, p, h, be, 0);
        for (int rank = 0; rank <= 4; rank++) {
            DrekkiEntity d = Ranch.liveOf(c.id);
            if (d != null) { d.life.ranks = new int[]{2, rank, 2, 2}; d.ranksChanged(); Ranch.touch(d); }
            else { var life = c.save.getCompound("Life"); life.putIntArray("ranks", new int[]{2, rank, 2, 2}); c.save.put("Life", life); }
            Letter l = MailKit.send(p, be, q);
            t.assertTrue(l != null && l.arriveTick - l.sentTick == (5 - rank) * MailRules.MINUTE,
                "Speed " + "DCBAS".charAt(rank) + ": " + (5 - rank) + " minutes, whatever the distance (" + (l == null ? "none" : (l.arriveTick - l.sentTick)) + ", record "
                + java.util.Arrays.toString(c.save.getCompound("Life").getIntArray("ranks")) + ", live " + (Ranch.liveOf(c.id) != null) + ", hired " + (MailCourier.hired(be) == c) + ")");
        }
        MailKit.cleanUp(t, p, q);
        t.succeed();
    }

    @GameTest(template = "field", timeoutTicks = 200, batch = "mail")
    public static void persistenceKeepsMailInFlightWithItsItems(GameTestHelper t) {
        BlockPos h = SiteTests.stable(t, H);
        ServerPlayer p = MailKit.player(t, H.offset(2, 0, 2)), q = MailKit.player(t, H.offset(3, 0, 2));
        MailboxBlockEntity be = MailKit.mailbox(t, p, H.offset(2, 0, -3));
        Roster.Entry c = MailKit.courier(t, p, h, be, 4);
        Letter l = MailKit.send(p, be, q, new ItemStack(Items.DIAMOND, 3), new ItemStack(Items.NAME_TAG));
        var reg = t.getLevel().registryAccess();
        CompoundTag saved = MailData.get(s(t)).save(new CompoundTag(), reg);
        MailData back = MailData.load(saved, reg);
        Letter b = back.get(l.id);
        t.assertTrue(b != null && b.inFlight() && b.arriveTick == l.arriveTick && b.arriveTick - b.sentTick == MailRules.MINUTE, "in flight, its timer kept (S: 1 minute)");
        t.assertTrue(b.items.get(0).is(Items.DIAMOND) && b.items.get(0).getCount() == 3 && b.items.get(1).is(Items.NAME_TAG) && b.items.get(2).isEmpty(), "its items kept, slot by slot");
        t.assertTrue(c.id.equals(b.trip) && b.courier.getString("Name").length() > 0 && b.courier.getInt("Hat") == Gear.NEWS_CAP, "its courier's trip and look kept (the cap on a bare head)");
        Mail.maybeWelcome(p);
        back = MailData.load(MailData.get(s(t)).save(new CompoundTag(), reg), reg);
        t.assertTrue(back.mailboxes(p.getUUID()).contains(be.at()) && back.welcomed(p.getUUID()), "the mailboxes and the welcome kept");
        MailKit.cleanUp(t, p, q);
        t.succeed();
    }

    @GameTest(template = "field", timeoutTicks = 200, batch = "mail")
    public static void recallWorksUntilItIsOpened(GameTestHelper t) {
        BlockPos h = SiteTests.stable(t, H);
        ServerPlayer p = MailKit.player(t, H.offset(2, 0, 2)), q = MailKit.player(t, H.offset(5, 0, 2));
        MailboxBlockEntity be = MailKit.mailbox(t, p, H.offset(2, 0, -3)), theirs = MailKit.mailbox(t, q, H.offset(5, 0, -3));
        MailKit.courier(t, p, h, be, 2);
        Letter l = MailKit.send(p, be, q, new ItemStack(Items.EMERALD, 7));
        MailKit.arrive(t, l);
        MailKit.act(p, be.getBlockPos(), MailAct.RECALL, l.id, 0);
        t.assertTrue(l.returned && MailData.get(s(t)).inbox(p.getUUID()).contains(l) && !MailData.get(s(t)).inbox(q.getUUID()).contains(l), "recalled: back in the sender's Inbox, gone from theirs");
        t.assertTrue(l.items.get(0).is(Items.EMERALD) && l.items.get(0).getCount() == 7, "with its items");
        Letter m = MailKit.send(p, be, q, new ItemStack(Items.APPLE, 2));
        MailKit.arrive(t, m);
        MailKit.open(q, theirs);
        MailKit.act(q, theirs.getBlockPos(), MailAct.OPEN, m.id, 0);
        MailKit.open(p, be);
        MailKit.act(p, be.getBlockPos(), MailAct.RECALL, m.id, 0);
        t.assertTrue(m.opened && !m.returned && MailData.get(s(t)).inbox(q.getUUID()).contains(m), "opened: it cannot be recalled");
        MailKit.cleanUp(t, p, q);
        t.succeed();
    }

    @GameTest(template = "field", timeoutTicks = 200, batch = "mail_clock")
    public static void unopenedMailGoesBackAfterSevenDays(GameTestHelper t) {
        BlockPos h = SiteTests.stable(t, H);
        ServerPlayer p = MailKit.player(t, H.offset(2, 0, 2)), q = MailKit.player(t, H.offset(5, 0, 2));
        MailboxBlockEntity be = MailKit.mailbox(t, p, H.offset(2, 0, -3));
        MailKit.courier(t, p, h, be, 2);
        long real = System.currentTimeMillis();
        try {
            Mail.wall = () -> real;
            Letter l = MailKit.send(p, be, q, new ItemStack(Items.GOLD_INGOT, 4));
            MailKit.arrive(t, l);
            Mail.wall = () -> real + MailRules.EXPIRE_MS - 1000;
            Mail.tick(s(t));
            t.assertFalse(l.returned, "a second short of 7 days: still theirs");
            Mail.wall = () -> real + MailRules.EXPIRE_MS + 1000;
            Mail.tick(s(t));
            t.assertTrue(l.returned && !l.opened && MailData.get(s(t)).inbox(p.getUUID()).contains(l) && l.items.get(0).getCount() == 4,
                "7 days unopened: back in the sender's Inbox, unread, with its items");
            t.assertTrue(MailData.get(s(t)).unread(p.getUUID()) >= 1, "the sender has unread mail: their own flag is up (Mail.flagTo)");
        } finally { Mail.wall = System::currentTimeMillis; }
        MailKit.cleanUp(t, p, q);
        t.succeed();
    }

    @GameTest(template = "field", timeoutTicks = 200, batch = "mail")
    public static void deleteOnlyOnceItsItemsAreTaken(GameTestHelper t) {
        BlockPos h = SiteTests.stable(t, H);
        ServerPlayer p = MailKit.player(t, H.offset(2, 0, 2)), q = MailKit.player(t, H.offset(5, 0, 2));
        MailboxBlockEntity be = MailKit.mailbox(t, p, H.offset(2, 0, -3)), theirs = MailKit.mailbox(t, q, H.offset(5, 0, -3));
        MailKit.courier(t, p, h, be, 2);
        Letter l = MailKit.send(p, be, q, new ItemStack(Items.IRON_INGOT, 9), new ItemStack(Items.STICK, 2));
        MailKit.arrive(t, l);
        MailKit.open(q, theirs);
        MailKit.act(q, theirs.getBlockPos(), MailAct.DELETE, l.id, 0);
        t.assertTrue(MailData.get(s(t)).inbox(q.getUUID()).contains(l), "with items in it: not deleted");
        MailKit.act(q, theirs.getBlockPos(), MailAct.TAKE, l.id, 0);
        MailKit.act(q, theirs.getBlockPos(), MailAct.TAKE, l.id, 1);
        t.assertTrue(MailKit.count(q, Items.IRON_INGOT) == 9 && MailKit.count(q, Items.STICK) == 2 && !l.hasItems(), "taken into the recipient's inventory");
        MailKit.open(p, be);
        MailKit.act(p, be.getBlockPos(), MailAct.DELETE, l.id, 1);
        t.assertTrue(l.sentGone && MailData.get(s(t)).get(l.id) != null, "the sender deletes their Sent copy; the recipient's stays");
        MailKit.act(q, theirs.getBlockPos(), MailAct.DELETE, l.id, 0);
        t.assertTrue(MailData.get(s(t)).get(l.id) == null, "both copies deleted: the letter is gone");
        MailKit.cleanUp(t, p, q);
        t.succeed();
    }

    @GameTest(template = "field", timeoutTicks = 200, batch = "mail")
    public static void theBenefactorWritesOnceAndIsArchivedNeverDeleted(GameTestHelper t) {
        BlockPos h = SiteTests.stable(t, H);
        ServerPlayer p = MailKit.player(t, H.offset(2, 0, 2));
        SiteTests.hatch(t, p, h);
        MailboxBlockEntity be = MailKit.mailbox(t, p, H.offset(2, 0, -3));
        MailKit.mailbox(t, p, H.offset(4, 0, -3));
        Mail.maybeWelcome(p);
        MailData d = MailData.get(s(t));
        List<Letter> lore = d.quest(p.getUUID());
        t.assertTrue(lore.size() == 1 && lore.get(0).isLore() && Mail.BENEFACTOR.equals(lore.get(0).lore)
            && lore.get(0).items.get(0).is(dev.frosthaven.ranchercompanion.item.DrekkiItems.WHISTLE.get()) && lore.get(0).items.get(1).isEmpty(), "one welcome letter, from The Benefactor, with a whistle");
        Letter l = lore.get(0);
        t.assertTrue(d.inbox(p.getUUID()).contains(l) && d.unread(p.getUUID()) == 1, "it lands in the Inbox, unread");
        MailKit.open(p, be);
        MailKit.act(p, be.getBlockPos(), MailAct.DELETE, l.id, 0);
        t.assertTrue(d.get(l.id) != null && d.inbox(p.getUUID()).contains(l), "lore mail cannot be deleted");
        MailKit.act(p, be.getBlockPos(), MailAct.ARCHIVE, l.id, 0);
        t.assertFalse(l.archived, "the whistle still inside: it cannot be archived");
        MailKit.act(p, be.getBlockPos(), MailAct.TAKE, l.id, 0);
        t.assertTrue(MailKit.count(p, dev.frosthaven.ranchercompanion.item.DrekkiItems.WHISTLE.get()) == 1, "the whistle taken");
        MailKit.act(p, be.getBlockPos(), MailAct.DELETE, l.id, 0);
        t.assertTrue(d.get(l.id) != null, "empty, lore mail still cannot be deleted");
        MailKit.act(p, be.getBlockPos(), MailAct.ARCHIVE, l.id, 0);
        t.assertTrue(l.archived && !d.inbox(p.getUUID()).contains(l) && d.quest(p.getUUID()).contains(l), "archived: out of the Inbox, still in Quest");
        MailKit.cleanUp(t, p);
        t.succeed();
    }

    /** the welcome needs a mailbox AND a drekki of one's own, in either order, once; never without a drekki, never for a
     *  borrowed one */
    @GameTest(template = "field", timeoutTicks = 200, batch = "mail")
    public static void theWelcomeNeedsAMailboxAndADrekkiOfTheirOwn(GameTestHelper t) {
        BlockPos h = SiteTests.stable(t, H);
        ServerPlayer first = MailKit.player(t, H.offset(2, 0, 2)), later = MailKit.player(t, H.offset(3, 0, 2)), none = MailKit.player(t, H.offset(4, 0, 2)),
            borrower = MailKit.player(t, H.offset(5, 0, 2));
        MailData d = MailData.get(s(t));
        /* mailbox first, then a drekki */
        MailKit.mailbox(t, first, H.offset(1, 0, -3));
        Mail.tick(s(t));
        t.assertTrue(d.quest(first.getUUID()).isEmpty(), "a mailbox and no drekki: no letter");
        SiteTests.hatch(t, first, h);
        Mail.tick(s(t));
        t.assertTrue(d.quest(first.getUUID()).size() == 1, "the drekki hatched: the letter comes");
        /* a drekki first, then the mailbox */
        BlockPos h2 = SiteTests.stable(t, new BlockPos(22, 1, 6));  /* their own hatchery: a hatchery hatches its owner's eggs */
        Roster.Entry lent = SiteTests.hatch(t, later, h2);
        t.assertTrue(d.quest(later.getUUID()).isEmpty(), "a drekki and no mailbox: no letter");
        MailKit.mailbox(t, later, H.offset(3, 0, -3));
        t.assertTrue(d.quest(later.getUUID()).size() == 1, "the mailbox placed: the letter comes at once");
        MailKit.mailbox(t, later, H.offset(5, 0, -3));
        Mail.tick(s(t));
        Mail.login(later);
        t.assertTrue(d.quest(later.getUUID()).size() == 1, "only once: a second mailbox, a tick and a login bring no second");
        /* never without a drekki of one's own: a borrowed one does not count */
        MailKit.mailbox(t, none, H.offset(7, 0, -3));
        MailKit.mailbox(t, borrower, H.offset(9, 0, -3));
        LendTests.near(borrower, lent);  /* a loan needs the borrower within 5 blocks of the drekki (0.11.2) */
        dev.frosthaven.ranchercompanion.ranch.Lends.lend(later, lent, borrower);
        Mail.tick(s(t));
        Mail.login(none);
        t.assertTrue(lent.lent && borrower.getUUID().equals(lent.holder), "the drekki is lent to the borrower");
        t.assertTrue(d.quest(none.getUUID()).isEmpty() && d.quest(borrower.getUUID()).isEmpty() && !d.welcomed(borrower.getUUID()),
            "no drekki, or only a borrowed one: never a letter");
        MailKit.cleanUp(t, first, later, none, borrower);
        t.succeed();
    }

    @GameTest(template = "field", timeoutTicks = 200, batch = "mail")
    public static void aFullInboxRefusesAndNothingIsTaken(GameTestHelper t) {
        BlockPos h = SiteTests.stable(t, H);
        ServerPlayer p = MailKit.player(t, H.offset(2, 0, 2)), q = MailKit.player(t, H.offset(5, 0, 2));
        MailboxBlockEntity be = MailKit.mailbox(t, p, H.offset(2, 0, -3));
        MailKit.courier(t, p, h, be, 2);
        for (int i = MailData.get(s(t)).held(q.getUUID()); i < MailRules.INBOX_CAP; i++)
            Mail.testLetter(s(t), java.util.UUID.randomUUID(), "x", q.getUUID(), "q", "", List.of(), null, 0);
        MailMenu m = MailKit.open(p, be);
        m.clickMenuButton(p, 1);
        m.getSlot(0).set(new ItemStack(Items.COAL, 10));
        int sentBefore = MailData.get(s(t)).sent(p.getUUID()).size();
        Mail.sendResolved(p, m, q.getGameProfile(), "full?");
        t.assertTrue(MailData.get(s(t)).sent(p.getUUID()).size() == sentBefore && m.getSlot(0).getItem().getCount() == 10, "a full Inbox: refused, the coal still in the slot");
        MailKit.cleanUp(t, p, q);
        t.succeed();
    }

    @GameTest(template = "field", timeoutTicks = 200, batch = "mail")
    public static void noCourierNoSendAndADismissedCouriersLetterStillArrives(GameTestHelper t) {
        BlockPos h = SiteTests.stable(t, H);
        ServerPlayer p = MailKit.player(t, H.offset(2, 0, 2)), q = MailKit.player(t, H.offset(5, 0, 2));
        MailboxBlockEntity be = MailKit.mailbox(t, p, H.offset(2, 0, -3));
        MailMenu m = MailKit.open(p, be);
        m.clickMenuButton(p, 1);
        m.getSlot(0).set(new ItemStack(Items.COAL, 3));
        Mail.sendResolved(p, m, q.getGameProfile(), "no courier");
        t.assertTrue(MailData.get(s(t)).sent(p.getUUID()).isEmpty() && m.getSlot(0).getItem().getCount() == 3, "no courier: nothing sent, nothing taken");
        p.containerMenu.removed(p);  /* the window closes: the coal back to the player */
        p.containerMenu = p.inventoryMenu;
        Roster.Entry c = MailKit.courier(t, p, h, be, 2);
        Letter l = MailKit.send(p, be, q, new ItemStack(Items.CHARCOAL, 2));
        MailKit.act(p, be.getBlockPos(), MailAct.DISMISS, null, 0);
        t.assertTrue(c.where != Roster.Where.WORK && MailCourier.hired(be) == null, "dismissed: off the job (" + c.where + ")");
        MailKit.arrive(t, l);
        t.assertTrue(l.delivered && l.items.get(0).is(Items.CHARCOAL), "its letter still arrives, with its items");
        MailKit.cleanUp(t, p, q);
        t.succeed();
    }

    @GameTest(template = "field", timeoutTicks = 200, batch = "mail")
    public static void aBrokenMailboxKeepsTheListAndSendsTheCourierHome(GameTestHelper t) {
        BlockPos h = SiteTests.stable(t, H);
        ServerPlayer p = MailKit.player(t, H.offset(2, 0, 2)), q = MailKit.player(t, H.offset(5, 0, 2));
        MailboxBlockEntity be = MailKit.mailbox(t, p, H.offset(2, 0, -3));
        Roster.Entry c = MailKit.courier(t, p, h, be, 2);
        Letter l = MailKit.send(p, be, q, new ItemStack(Items.FEATHER, 4));
        var at = be.at();
        t.getLevel().destroyBlock(be.getBlockPos(), true);
        MailData d = MailData.get(s(t));
        t.assertTrue(c.where != Roster.Where.WORK, "the courier goes home (" + c.where + ")");
        t.assertTrue(d.get(l.id) == l && l.items.get(0).getCount() == 4 && !d.mailboxes(p.getUUID()).contains(at), "the list is the player's: the letter and its items stay");
        long drops = t.getLevel().getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class, new net.minecraft.world.phys.AABB(at.pos()).inflate(2)).stream()
            .filter(e -> !e.getItem().is(dev.frosthaven.ranchercompanion.block.DrekkiBlocks.MAILBOX.get().asItem())).count();
        t.assertTrue(drops == 0, "it drops nothing but itself");
        MailKit.cleanUp(t, p, q);
        t.succeed();
    }

    @GameTest(template = "field", timeoutTicks = 200, batch = "mail")
    public static void twoMailboxesShowTheOneList(GameTestHelper t) {
        ServerPlayer p = MailKit.player(t, H.offset(2, 0, 2));
        MailboxBlockEntity a = MailKit.mailbox(t, p, H.offset(2, 0, -3)), b = MailKit.mailbox(t, p, H.offset(4, 0, -3));
        Mail.testLetter(s(t), java.util.UUID.randomUUID(), "x", p.getUUID(), "p", "one", List.of(new ItemStack(Items.CLAY_BALL)), null, 0);
        MailKit.open(p, a);
        var la = dev.frosthaven.ranchercompanion.mail.MailSyncs.build(p).letters();
        MailKit.open(p, b);
        var lb = dev.frosthaven.ranchercompanion.mail.MailSyncs.build(p).letters();
        t.assertTrue(la.size() == lb.size() && la.size() >= 1 && la.get(0).id().equals(lb.get(0).id()), "both mailboxes list the same letters");
        t.assertTrue(!a.getBlockState().getValue(dev.frosthaven.ranchercompanion.block.MailboxBlock.FLAG) && !b.getBlockState().getValue(dev.frosthaven.ranchercompanion.block.MailboxBlock.FLAG),
            "both block states' flags stay down: each player's flag is their own (MailFlag)");
        MailKit.cleanUp(t, p);
        t.succeed();
    }

    @GameTest(template = "field", timeoutTicks = 200, batch = "mail")
    public static void theNewsCapIsDrawnOnABareHeadOnly(GameTestHelper t) {
        BlockPos h = SiteTests.stable(t, H);
        ServerPlayer p = MailKit.player(t, H.offset(2, 0, 2));
        MailboxBlockEntity be = MailKit.mailbox(t, p, H.offset(2, 0, -3));
        Roster.Entry c = MailKit.courier(t, p, h, be, 2);
        DrekkiEntity d = Ranch.liveOf(c.id);
        t.assertTrue(d.hat() == 0 && d.shownHat() == Gear.NEWS_CAP, "a bare-headed courier shows the cap; its hat slot stays empty (no item given)");
        d.setGear(1, d.barding(), d.dye());
        t.assertTrue(d.shownHat() == 1, "a hat of its own: its own shows");
        d.setGear(0, d.barding(), d.dye());
        MailKit.open(p, be);
        MailKit.act(p, be.getBlockPos(), MailAct.DISMISS, null, 0);
        DrekkiEntity home = Ranch.liveOf(c.id);
        t.assertTrue(home == null || home.shownHat() == 0 && home.hat() == 0, "dismissed: no cap, nothing taken");
        MailKit.cleanUp(t, p);
        t.succeed();
    }

    @GameTest(template = "field", timeoutTicks = 40, batch = "mail")
    public static void theTraderStocksAtMostTwoOfEachHat(GameTestHelper t) {
        var trader = net.minecraft.world.entity.EntityType.WANDERING_TRADER.create(t.getLevel());
        trader.getOffers().add(new net.minecraft.world.item.trading.MerchantOffer(new net.minecraft.world.item.trading.ItemCost(Items.EMERALD, 12),
            new ItemStack(dev.frosthaven.ranchercompanion.item.DrekkiItems.hatStack(Gear.NEWS_CAP).getItem()), 3, 1, 0.05f));
        dev.frosthaven.ranchercompanion.item.ItemHooks.ensureHats(trader);
        for (var o : trader.getOffers()) if (dev.frosthaven.ranchercompanion.item.DrekkiItems.hatIndex(o.getResult()) > 0)
            t.assertTrue(o.getMaxUses() <= 2, "a hat offer stocks at most 2: " + o.getMaxUses());
        var fresh = net.minecraft.world.entity.EntityType.WANDERING_TRADER.create(t.getLevel());
        dev.frosthaven.ranchercompanion.item.ItemHooks.ensureHats(fresh);
        long hats = fresh.getOffers().stream().filter(o -> dev.frosthaven.ranchercompanion.item.DrekkiItems.hatIndex(o.getResult()) > 0).peek(o ->
            t.assertTrue(o.getMaxUses() == 2, "a new hat offer stocks 2")).count();
        t.assertTrue(hats == 2, "two hats a trader");
        t.assertTrue(dev.frosthaven.ranchercompanion.item.DrekkiItems.allHats().stream().anyMatch(i -> i.getId().getPath().equals("news_cap")), "the News Cap is in the trader's pool");
        t.succeed();
    }
}
