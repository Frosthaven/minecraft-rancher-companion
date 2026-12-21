package dev.frosthaven.ranchercompanion.test;

import static dev.frosthaven.ranchercompanion.test.MailKit.H;

import dev.frosthaven.ranchercompanion.RancherCompanion;
import dev.frosthaven.ranchercompanion.block.MailMenu;
import dev.frosthaven.ranchercompanion.block.MailboxBlockEntity;
import dev.frosthaven.ranchercompanion.mail.Letter;
import dev.frosthaven.ranchercompanion.mail.Mail;
import dev.frosthaven.ranchercompanion.mail.MailCourier;
import dev.frosthaven.ranchercompanion.mail.MailData;
import dev.frosthaven.ranchercompanion.mail.MailRules;
import dev.frosthaven.ranchercompanion.mail.MailSyncs;
import dev.frosthaven.ranchercompanion.net.MailAct;
import dev.frosthaven.ranchercompanion.net.MailRun;
import dev.frosthaven.ranchercompanion.net.MailSync;
import dev.frosthaven.ranchercompanion.entity.DrekkiEntity;
import dev.frosthaven.ranchercompanion.ranch.Ranch;
import dev.frosthaven.ranchercompanion.ranch.Roster;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * The mail review's cases (spec, Mail as built): a list past the packet's size still opens; the Sent cap; the name
 * requests' rate and the local name map (no web lookup, synchronous); one sender's unopened letters; recall, the 7 days,
 * take and open in one tick, every order; a take into a full inventory; compose items back when the window goes; Delete
 * and Archive refusals; what a bystander's run carries; a courier dismissed and hired again mid-trip; the SEND packet
 * itself (no Mail group; text cleaned); a mailbox whose block entity went first; a copied mailbox's owner data.
 */
@GameTestHolder(RancherCompanion.ID)
@PrefixGameTestTemplate(false)
public final class MailReviewTests {
    private MailReviewTests() {}

    private static MinecraftServer s(GameTestHelper t) { return t.getLevel().getServer(); }

    /** a known player by name with no game (the name map), for the SEND packet */
    private static UUID known(GameTestHelper t, String name) {
        UUID id = UUID.nameUUIDFromBytes(("mail-review:" + name + System.nanoTime()).getBytes());
        MailData.get(s(t)).known(id, name);
        return id;
    }

    @GameTest(template = "field", timeoutTicks = 200, batch = "mail")
    public static void aListPastThePacketsSizeStillOpensAndSentIsCapped(GameTestHelper t) {
        BlockPos h = SiteTests.stable(t, H);
        ServerPlayer p = MailKit.player(t, H.offset(2, 0, 2)), q = MailKit.player(t, H.offset(3, 0, 2));
        SiteTests.hatch(t, p, h);
        MailboxBlockEntity be = MailKit.mailbox(t, p, H.offset(2, 0, -3));
        for (int i = 0; i < 600; i++) Mail.testLetter(s(t), UUID.randomUUID(), "x" + i, p.getUUID(), "p", "a", List.of(new ItemStack(Items.PAPER)), null, 0);
        MailKit.open(p, be);
        MailSync v = MailSyncs.build(p);
        var buf = new net.minecraft.network.RegistryFriendlyByteBuf(io.netty.buffer.Unpooled.buffer(), s(t).registryAccess(), net.neoforged.neoforge.network.connection.ConnectionType.NEOFORGE);
        MailSync.CODEC.encode(buf, v);
        MailSync back = MailSync.CODEC.decode(buf);
        t.assertTrue(back.letters().size() <= 3 * MailRules.SYNC_PER_VIEW && back.letters().size() >= MailRules.SYNC_PER_VIEW, "600 letters: the window opens with the newest " + back.letters().size());
        /* the Sent cap: 54 read, empty copies; one more send forgets the oldest */
        MailKit.courier(t, p, h, be, 4);
        UUID r = q.getUUID();
        List<Letter> old = new ArrayList<>();
        for (int i = 0; i < MailRules.SENT_CAP; i++) { Letter l = Mail.testLetter(s(t), p.getUUID(), "p", UUID.randomUUID(), "r" + i, "s", List.of(), null, 0); l.opened = true; old.add(l); }
        Letter first = old.get(0);
        Letter n = MailKit.send(p, be, q, new ItemStack(Items.STICK));
        t.assertTrue(n != null && MailData.get(s(t)).sent(p.getUUID()).size() == MailRules.SENT_CAP && !MailData.get(s(t)).sent(p.getUUID()).contains(first),
            "full Sent: the oldest read, empty copy made room");
        for (Letter l : MailData.get(s(t)).sent(p.getUUID())) { l.opened = false; l.items.set(0, new ItemStack(Items.DIRT)); }
        MailMenu m = MailKit.open(p, be);
        m.clickMenuButton(p, 1);
        m.getSlot(0).set(new ItemStack(Items.COAL, 4));
        int before = MailData.get(s(t)).sent(p.getUUID()).size();
        Mail.sendResolved(p, m, q.getGameProfile(), "no room");
        t.assertTrue(MailData.get(s(t)).sent(p.getUUID()).size() == before && m.getSlot(0).getItem().getCount() == 4, "nothing can be forgotten: refused, nothing taken (" + r + ")");
        MailKit.cleanUp(t, p, q);
        t.succeed();
    }

    @GameTest(template = "field", timeoutTicks = 200, batch = "mail")
    public static void nameRequestsAreRateLimitedLocalAndSynchronous(GameTestHelper t) {
        ServerPlayer p = MailKit.player(t, H.offset(2, 0, 2));
        MailboxBlockEntity be = MailKit.mailbox(t, p, H.offset(2, 0, -3));
        MailKit.open(p, be);
        int[] built = {0};
        MailSyncs.SENT = (x, v) -> { if (x == p) built[0]++; };
        try {
            for (int i = 0; i < 10; i++) MailKit.act(p, be.getBlockPos(), MailAct.LOOKUP, null, 0);
            t.assertTrue(built[0] == Mail.RATE_PER_SECOND, "ten lookups in one second: " + Mail.RATE_PER_SECOND + " answered, the rest dropped (" + built[0] + ")");
        } finally { MailSyncs.SENT = (x, v) -> {}; }
        t.assertTrue(Mail.profile(s(t), "no_such_player_9") == null, "an unknown name: nobody, at once, from the local map (no web request)");
        UUID z = known(t, "Zedmailtest");
        t.assertTrue(Mail.profile(s(t), "zedMAILtest") != null && Mail.profile(s(t), "zedMAILtest").getId().equals(z), "a player who joined: found by name, any case");
        MailKit.cleanUp(t, p);
        t.succeed();
    }

    @GameTest(template = "field", timeoutTicks = 200, batch = "mail")
    public static void oneSendersUnopenedLettersStopAtFive(GameTestHelper t) {
        BlockPos h = SiteTests.stable(t, H);
        ServerPlayer p = MailKit.player(t, H.offset(2, 0, 2)), q = MailKit.player(t, H.offset(3, 0, 2));
        MailboxBlockEntity be = MailKit.mailbox(t, p, H.offset(2, 0, -3));
        MailKit.courier(t, p, h, be, 4);
        for (int i = 0; i < MailRules.UNOPENED_PER_SENDER; i++) t.assertTrue(MailKit.send(p, be, q) != null, "letter " + (i + 1) + " goes");
        MailMenu m = MailKit.open(p, be);
        m.clickMenuButton(p, 1);
        m.getSlot(0).set(new ItemStack(Items.EMERALD, 2));
        Mail.sendResolved(p, m, q.getGameProfile(), "sixth");
        t.assertTrue(MailData.get(s(t)).unopenedFrom(p.getUUID(), q.getUUID()) == MailRules.UNOPENED_PER_SENDER && m.getSlot(0).getItem().getCount() == 2,
            "the sixth unopened letter is refused, nothing taken");
        MailKit.cleanUp(t, p, q);
        t.succeed();
    }

    @GameTest(template = "field", timeoutTicks = 200, batch = "mail")
    public static void recallTakeAndTheSevenDaysInOneTick(GameTestHelper t) {
        BlockPos h = SiteTests.stable(t, H);
        ServerPlayer p = MailKit.player(t, H.offset(2, 0, 2)), q = MailKit.player(t, H.offset(5, 0, 2));
        MailboxBlockEntity be = MailKit.mailbox(t, p, H.offset(2, 0, -3)), theirs = MailKit.mailbox(t, q, H.offset(5, 0, -3));
        MailKit.courier(t, p, h, be, 4);
        /* take, then recall */
        Letter a = MailKit.send(p, be, q, new ItemStack(Items.GOLD_INGOT, 3));
        MailKit.arrive(t, a);
        MailKit.open(q, theirs);
        MailKit.act(q, theirs.getBlockPos(), MailAct.TAKE, a.id, 0);
        MailKit.open(p, be);
        MailKit.act(p, be.getBlockPos(), MailAct.RECALL, a.id, 0);
        t.assertTrue(!a.returned && MailKit.count(q, Items.GOLD_INGOT) == 3, "taken first: the recall is refused, the gold is theirs once");
        /* recall, then take */
        Letter b = MailKit.send(p, be, q, new ItemStack(Items.IRON_NUGGET, 5));
        MailKit.arrive(t, b);
        MailKit.act(p, be.getBlockPos(), MailAct.RECALL, b.id, 0);
        MailKit.open(q, theirs);
        MailKit.act(q, theirs.getBlockPos(), MailAct.TAKE, b.id, 0);
        t.assertTrue(b.returned && b.items.get(0).getCount() == 5 && MailKit.count(q, Items.IRON_NUGGET) == 0, "recalled first: the take finds nothing, the nuggets stay in the letter");
        /* the 7 days and a take in one tick, both orders */
        long real = System.currentTimeMillis();
        try {
            Letter c = MailKit.send(p, be, q, new ItemStack(Items.COPPER_INGOT, 2));
            MailKit.arrive(t, c);
            c.sentWall = real - MailRules.EXPIRE_MS - 1000;
            MailKit.open(q, theirs);
            MailKit.act(q, theirs.getBlockPos(), MailAct.TAKE, c.id, 0);
            Mail.tick(s(t));
            t.assertTrue(!c.returned && MailKit.count(q, Items.COPPER_INGOT) == 2, "taken (opened) first: it does not go back");
            Letter d = MailKit.send(p, be, q, new ItemStack(Items.FLINT, 7));
            MailKit.arrive(t, d);
            d.sentWall = real - MailRules.EXPIRE_MS - 1000;
            Mail.tick(s(t));
            MailKit.act(q, theirs.getBlockPos(), MailAct.TAKE, d.id, 0);
            t.assertTrue(d.returned && d.items.get(0).getCount() == 7 && MailKit.count(q, Items.FLINT) == 0, "gone back first: the take finds nothing");
        } finally { Mail.wall = System::currentTimeMillis; }
        MailKit.cleanUp(t, p, q);
        t.succeed();
    }

    @GameTest(template = "field", timeoutTicks = 200, batch = "mail")
    public static void aTakeIntoAFullInventoryDropsTheRestOnce(GameTestHelper t) {
        ServerPlayer p = MailKit.player(t, H.offset(2, 0, 2));
        MailboxBlockEntity be = MailKit.mailbox(t, p, H.offset(2, 0, -3));
        Letter l = Mail.testLetter(s(t), UUID.randomUUID(), "x", p.getUUID(), "p", "full", List.of(new ItemStack(Items.DIAMOND, 7)), null, 0);
        p.setGameMode(net.minecraft.world.level.GameType.SURVIVAL);  /* a creative inventory swallows what does not fit */
        for (int i = 0; i < p.getInventory().items.size(); i++) p.getInventory().items.set(i, new ItemStack(Items.STONE, 64));
        MailKit.open(p, be);
        MailKit.act(p, be.getBlockPos(), MailAct.TAKE, l.id, 0);
        MailKit.act(p, be.getBlockPos(), MailAct.TAKE, l.id, 0);
        long dropped = t.getLevel().getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class, p.getBoundingBox().inflate(4)).stream()
            .filter(e -> e.getItem().is(Items.DIAMOND)).mapToInt(e -> e.getItem().getCount()).sum();
        t.assertTrue(dropped == 7 && !l.hasItems(), "a full inventory: the 7 diamonds at the player's feet, once (" + dropped + ")");
        MailKit.cleanUp(t, p);
        t.succeed();
    }

    @GameTest(template = "field", timeoutTicks = 200, batch = "mail")
    public static void composeItemsComeBackWhenTheWindowGoes(GameTestHelper t) {
        ServerPlayer p = MailKit.player(t, H.offset(2, 0, 2));
        MailboxBlockEntity be = MailKit.mailbox(t, p, H.offset(2, 0, -3));
        MailMenu m = MailKit.open(p, be);
        m.clickMenuButton(p, 1);
        m.getSlot(0).set(new ItemStack(Items.REDSTONE, 9));
        p.closeContainer();  /* what a disconnect, a death and a server stop do to an open window */
        t.assertTrue(MailKit.count(p, Items.REDSTONE) == 9 && m.composeEmpty(), "closed by the server: the redstone is back in the inventory");
        Letter late = null;
        Mail.sendResolved(p, m, p.getGameProfile(), "after closing");
        t.assertTrue(MailData.get(s(t)).sent(p.getUUID()).isEmpty() && late == null, "a send for a closed window does nothing (the send is synchronous: no step runs later)");
        MailKit.cleanUp(t, p);
        t.succeed();
    }

    @GameTest(template = "field", timeoutTicks = 200, batch = "mail")
    public static void deleteAndArchiveRefusals(GameTestHelper t) {
        BlockPos h = SiteTests.stable(t, H);
        ServerPlayer p = MailKit.player(t, H.offset(2, 0, 2)), q = MailKit.player(t, H.offset(5, 0, 2));
        MailboxBlockEntity be = MailKit.mailbox(t, p, H.offset(2, 0, -3)), theirs = MailKit.mailbox(t, q, H.offset(5, 0, -3));
        MailKit.courier(t, p, h, be, 4);
        Letter l = MailKit.send(p, be, q, new ItemStack(Items.SLIME_BALL));
        MailKit.arrive(t, l);
        MailKit.open(p, be);
        MailKit.act(p, be.getBlockPos(), MailAct.DELETE, l.id, 1);
        t.assertFalse(l.sentGone, "the Sent copy holds items the recipient has not taken: not deleted");
        MailKit.open(q, theirs);
        MailKit.act(q, theirs.getBlockPos(), MailAct.TAKE, l.id, 0);
        MailKit.act(q, theirs.getBlockPos(), MailAct.ARCHIVE, l.id, 0);
        t.assertFalse(l.archived, "player mail is never archived");
        MailKit.cleanUp(t, p, q);
        t.succeed();
    }

    @GameTest(template = "field", timeoutTicks = 200, batch = "mail")
    public static void aBystandersRunCarriesOnlyTheLook(GameTestHelper t) {
        BlockPos h = SiteTests.stable(t, H);
        ServerPlayer p = MailKit.player(t, H.offset(2, 0, 2)), q = MailKit.player(t, H.offset(3, 0, 2));
        MailboxBlockEntity be = MailKit.mailbox(t, p, H.offset(2, 0, -3));
        MailKit.courier(t, p, h, be, 4);
        List<MailRun> runs = new ArrayList<>();
        MailRun.SENT = runs::add;
        try {
            Letter l = MailKit.send(p, be, q);
            t.assertTrue(!runs.isEmpty() && runs.stream().allMatch(r -> !r.look().contains("Ranks") && !r.look().contains("RareBlood") && !r.look().contains("Traits")),
                "the run off carries no ranks, rare blood or traits");
            t.assertTrue(l.courier.contains("Ranks"), "the letter keeps them for its recipient's details");
        } finally { MailRun.SENT = r -> {}; }
        MailKit.cleanUp(t, p, q);
        t.succeed();
    }

    @GameTest(template = "field", timeoutTicks = 200, batch = "mail")
    public static void aCourierDismissedAndHiredAgainMidTrip(GameTestHelper t) {
        BlockPos h = SiteTests.stable(t, H);
        ServerPlayer p = MailKit.player(t, H.offset(2, 0, 2)), q = MailKit.player(t, H.offset(3, 0, 2));
        MailboxBlockEntity be = MailKit.mailbox(t, p, H.offset(2, 0, -3));
        Roster.Entry c = MailKit.courier(t, p, h, be, 0);
        Letter l = MailKit.send(p, be, q);
        t.assertTrue(MailCourier.away(s(t), c), "on its trip");
        MailKit.act(p, be.getBlockPos(), MailAct.DISMISS, null, 0);
        t.assertTrue(!MailCourier.away(s(t), c) && c.where == Roster.Where.HOME && l.inFlight(), "dismissed mid-trip: home at once, no longer away; its letter still on its way");
        Ranch.act(p, h, Ranch.Action.CHECK_OUT, c.id);
        var d = Ranch.liveOf(c.id);
        d.teleportTo(be.getBlockPos().getX() + 0.5, be.getBlockPos().getY(), be.getBlockPos().getZ() + 2.5);
        MailCourier.hire(p, be);
        t.assertTrue(MailCourier.hired(be) == c && !MailCourier.away(s(t), c) && Ranch.liveOf(c.id) != null, "hired again within the old trip's time: at its mailbox, not away");
        MailKit.arrive(t, l);
        t.assertTrue(l.delivered && Ranch.liveOf(c.id) != null, "the old letter arrives; the courier stays");
        MailKit.cleanUp(t, p, q);
        t.succeed();
    }

    @GameTest(template = "field", timeoutTicks = 200, batch = "mail")
    public static void theSendPacketItself(GameTestHelper t) {
        BlockPos h = SiteTests.stable(t, H);
        ServerPlayer p = MailKit.player(t, H.offset(2, 0, 2)), r = MailKit.player(t, H.offset(3, 0, -1));
        SiteTests.hatch(t, p, h);
        MailboxBlockEntity be = MailKit.mailbox(t, p, H.offset(2, 0, -3));
        MailKit.courier(t, p, h, be, 4);
        String name = "Mailee" + (System.nanoTime() % 100000);
        UUID to = known(t, name);
        MailMenu forced = new MailMenu(1, r.getInventory(), be.getBlockPos(), dev.frosthaven.ranchercompanion.mail.MailRules.PLAYER_ATTACH);
        forced.listOwner = p.getUUID();
        r.containerMenu = forced;
        forced.clickMenuButton(r, 1);
        forced.getSlot(0).set(new ItemStack(Items.DIRT));
        dev.frosthaven.ranchercompanion.net.DrekkiNet.onMail(r, new MailAct(be.getBlockPos(), MailAct.SEND, null, 0, name, "spam"));
        t.assertTrue(MailData.get(s(t)).sent(p.getUUID()).isEmpty(), "a forced window on another's list: the SEND packet sends nothing with the owner's courier");
        MailMenu m = MailKit.open(p, be);
        m.clickMenuButton(p, 1);
        dev.frosthaven.ranchercompanion.net.DrekkiNet.onMail(p, new MailAct(be.getBlockPos(), MailAct.SEND, null, 0, name, "§cHello\nthere\u0007"));
        List<Letter> sent = MailData.get(s(t)).sent(p.getUUID());
        t.assertTrue(sent.size() == 1 && sent.get(0).to.equals(to) && sent.get(0).text.equals("Hello there"), "the owner's packet: sent to the named player, its text cleaned (" + (sent.isEmpty() ? "" : sent.get(0).text) + ")");
        MailKit.cleanUp(t, p, r);
        t.succeed();
    }

    @GameTest(template = "field", timeoutTicks = 200, batch = "mail")
    public static void aMailboxWhoseBlockEntityWentFirstReleasesItsCourier(GameTestHelper t) {
        BlockPos h = SiteTests.stable(t, H);
        ServerPlayer p = MailKit.player(t, H.offset(2, 0, 2));
        MailboxBlockEntity be = MailKit.mailbox(t, p, H.offset(2, 0, -3));
        Roster.Entry c = MailKit.courier(t, p, h, be, 2);
        BlockPos at = be.getBlockPos();
        var spot = be.at();
        t.getLevel().removeBlockEntity(at);  /* as Carry On lifts it: the block entity first */
        t.getLevel().setBlock(at, net.minecraft.world.level.block.Blocks.AIR.defaultBlockState(), 3);
        t.assertTrue(c.where == Roster.Where.WORK, "no removal hook ran");
        dev.frosthaven.ranchercompanion.mail.Mail.sweepForTest(s(t));
        t.assertTrue(c.where != Roster.Where.WORK && !MailData.get(s(t)).mailboxes(p.getUUID()).contains(spot), "the sweep sends the courier home and drops the spot");
        MailKit.cleanUp(t, p);
        t.succeed();
    }

    @GameTest(template = "field", timeoutTicks = 200, batch = "mail")
    public static void aCopiedMailboxStartsUnowned(GameTestHelper t) {
        ServerPlayer p = MailKit.player(t, H.offset(2, 0, 2));
        BlockPos rel = H.offset(4, 0, -3);
        t.setBlock(rel, dev.frosthaven.ranchercompanion.block.DrekkiBlocks.MAILBOX.get());
        MailboxBlockEntity be = (MailboxBlockEntity) t.getLevel().getBlockEntity(t.absolutePos(rel));
        var tag = new net.minecraft.nbt.CompoundTag();
        tag.putUUID("Owner", p.getUUID());
        be.loadWithComponents(tag, t.getLevel().registryAccess());  /* a structure or schematic copy naming an owner */
        Mail.trusted(be);
        t.assertTrue(be.owner() == null && be.courier() == null, "owner data the server never recorded: unowned");
        var fake = net.neoforged.neoforge.common.util.FakePlayerFactory.getMinecraft(t.getLevel());
        Mail.open(fake, be);
        t.assertTrue(be.owner() == null, "a fake player never claims it");
        Mail.open(p, be);
        t.assertTrue(p.getUUID().equals(be.owner()), "the first real player who opens it claims it");
        MailKit.cleanUp(t, p);
        t.succeed();
    }

    /** a courier cannot change owner while it works: Take ownership is refused (Keep.takeOwnership, own.busy), so it is
     *  never at a former owner's mailbox; it is dismissed first like any working drekki */
    @GameTest(template = "field", timeoutTicks = 200, batch = "mail")
    public static void aCourierCannotBeTakenWhileItWorks(GameTestHelper t) {
        BlockPos h = SiteTests.stable(t, H);
        ServerPlayer p = MailKit.player(t, H.offset(2, 0, 2)), q = MailKit.player(t, H.offset(3, 0, 2));
        MailboxBlockEntity be = MailKit.mailbox(t, p, H.offset(2, 0, -3));
        Roster.Entry c = MailKit.courier(t, p, h, be, 2);
        KeepTests.grant(t, p, q, dev.frosthaven.ranchercompanion.ranch.Grant.ALL, Roster.at(t.getLevel(), h), dev.frosthaven.ranchercompanion.ranch.Access.Group.ALL_BITS);
        t.assertFalse(dev.frosthaven.ranchercompanion.ranch.Keep.takeOwnership(q, c), "Take ownership of a working courier is refused");
        t.assertTrue(p.getUUID().equals(c.owner) && MailCourier.hired(be) == c, "it stays its owner's courier");
        MailKit.cleanUp(t, p, q);
        t.succeed();
    }

    /** a courier takes food from its owner's hand as any working drekki does: a plain click with its food (spec, Hunger) */
    @GameTest(template = "field", timeoutTicks = 200, batch = "mail")
    public static void aCourierTakesFoodFromTheHand(GameTestHelper t) {
        BlockPos h = SiteTests.stable(t, H);
        ServerPlayer p = MailKit.player(t, H.offset(2, 0, 2));
        MailboxBlockEntity be = MailKit.mailbox(t, p, H.offset(2, 0, -3));
        Roster.Entry c = MailKit.courier(t, p, h, be, 2);
        DrekkiEntity d = Ranch.liveOf(c.id);
        d.setLook(2, d.line(), dev.frosthaven.ranchercompanion.FoodDiets.of(new ItemStack(Items.CARROT)).ordinal(), d.astral(), d.horn());
        d.life.food = 0;
        d.syncLife();  /* hungry, as its bar shows */
        p.setGameMode(net.minecraft.world.level.GameType.SURVIVAL);  /* a mock player is creative: its hand would keep the carrot */
        p.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, new ItemStack(Items.CARROT, 2));
        /* at work a plain click comes first to the work-click handler, as in the game (EntityInteractSpecific) */
        var ev = new net.neoforged.neoforge.event.entity.player.PlayerInteractEvent.EntityInteractSpecific(p, net.minecraft.world.InteractionHand.MAIN_HAND, d, net.minecraft.world.phys.Vec3.ZERO);
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.post(ev);
        t.assertTrue(ev.isCanceled() && d.life.food > 0 && p.getMainHandItem().getCount() == 1, "fed from the hand: food " + d.life.food + ", carrots " + p.getMainHandItem().getCount());
        t.assertTrue(MailCourier.hired(be) == c, "still the mailbox's courier");
        MailKit.cleanUp(t, p);
        t.succeed();
    }
}
