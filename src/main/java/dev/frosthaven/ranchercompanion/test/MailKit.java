package dev.frosthaven.ranchercompanion.test;

import dev.frosthaven.ranchercompanion.block.DrekkiBlocks;
import dev.frosthaven.ranchercompanion.block.MailMenu;
import dev.frosthaven.ranchercompanion.block.MailboxBlock;
import dev.frosthaven.ranchercompanion.block.MailboxBlockEntity;
import dev.frosthaven.ranchercompanion.entity.DrekkiEntity;
import dev.frosthaven.ranchercompanion.mail.Letter;
import dev.frosthaven.ranchercompanion.mail.Mail;
import dev.frosthaven.ranchercompanion.mail.MailCourier;
import dev.frosthaven.ranchercompanion.mail.MailData;
import dev.frosthaven.ranchercompanion.net.DrekkiNet;
import dev.frosthaven.ranchercompanion.net.MailAct;
import dev.frosthaven.ranchercompanion.ranch.Ranch;
import dev.frosthaven.ranchercompanion.ranch.Roster;
import java.util.List;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;

/** The mail GameTests' setup (spec, Mail): players with test screens, mailboxes placed as the game places them, a
 *  courier hired through the real hire (on Straw Bedding in front of its mailbox), the window's actions through the server's packet handler. */
final class MailKit {
    private MailKit() {}

    static final BlockPos H = new BlockPos(6, 1, 6);

    /** a mock player at a spot whose screens open as the server keeps them (Ranch.TEST_SCREENS) */
    @SuppressWarnings("removal")
    static ServerPlayer player(GameTestHelper t, BlockPos rel) {
        ServerPlayer p = t.makeMockServerPlayerInLevel();
        p.moveTo(t.absoluteVec(rel.getCenter()));
        Ranch.TEST_SCREENS.add(p.getUUID());
        return p;
    }

    /** a mock player as above whose chat lines are kept in {@code said} (GameTestHelper.makeMockServerPlayerInLevel with
     *  sendSystemMessage caught) */
    static ServerPlayer listener(GameTestHelper t, BlockPos rel, List<net.minecraft.network.chat.Component> said) {
        var cookie = net.minecraft.server.network.CommonListenerCookie.createInitial(new com.mojang.authlib.GameProfile(UUID.randomUUID(), "test-mock-player"), false);
        ServerPlayer p = new ServerPlayer(t.getLevel().getServer(), t.getLevel(), cookie.gameProfile(), cookie.clientInformation()) {
            @Override public boolean isSpectator() { return false; }
            @Override public boolean isCreative() { return true; }
            @Override public void sendSystemMessage(net.minecraft.network.chat.Component c, boolean bar) { said.add(c); }
        };
        var conn = new net.minecraft.network.Connection(net.minecraft.network.protocol.PacketFlow.SERVERBOUND);
        new io.netty.channel.embedded.EmbeddedChannel(conn);
        t.getLevel().getServer().getPlayerList().placeNewPlayer(conn, p, cookie);
        p.moveTo(t.absoluteVec(rel.getCenter()));
        Ranch.TEST_SCREENS.add(p.getUUID());
        return p;
    }

    /** a real (not fake) player who never logged in: no connection, not in the player list. The colony and FTB suites'
     *  strangers: a fake player never opens a mailbox (Mail.mayOpen), and a logged-in mock one fails those mods' login packets */
    static ServerPlayer plain(GameTestHelper t, String name, BlockPos rel) {
        ServerPlayer p = new ServerPlayer(t.getLevel().getServer(), t.getLevel(), new com.mojang.authlib.GameProfile(UUID.randomUUID(), name),
            net.minecraft.server.level.ClientInformation.createDefault()) {
            @Override public void sendSystemMessage(net.minecraft.network.chat.Component c, boolean bar) {}  /* no connection: a claim's refusal line goes nowhere */
            @Override public void moveTo(double x, double y, double z) { setPos(x, y, z); }  /* ServerPlayer's resets its connection's position */
        };
        p.moveTo(t.absoluteVec(rel.getCenter()));
        p.setGameMode(net.minecraft.world.level.GameType.SURVIVAL);
        Ranch.TEST_SCREENS.add(p.getUUID());
        return p;
    }

    /** a mailbox placed by a player, facing south, as the game places it (list, the welcome) */
    static MailboxBlockEntity mailbox(GameTestHelper t, ServerPlayer p, BlockPos rel) {
        t.setBlock(rel, DrekkiBlocks.MAILBOX.get().defaultBlockState().setValue(MailboxBlock.FACING, Direction.SOUTH));
        BlockPos abs = t.absolutePos(rel);
        BlockState st = t.getLevel().getBlockState(abs);
        st.getBlock().setPlacedBy(t.getLevel(), abs, st, p, new ItemStack(DrekkiBlocks.MAILBOX.get()));
        return (MailboxBlockEntity) t.getLevel().getBlockEntity(abs);
    }

    /** a mailbox of this player, set directly (fake players never own one by placement: the colony, FTB and Sophisticated
     *  suites' players are fake) */
    static MailboxBlockEntity mailboxOf(GameTestHelper t, ServerPlayer p, BlockPos rel) {
        t.setBlock(rel, DrekkiBlocks.MAILBOX.get().defaultBlockState().setValue(MailboxBlock.FACING, Direction.SOUTH));
        MailboxBlockEntity be = (MailboxBlockEntity) t.getLevel().getBlockEntity(t.absolutePos(rel));
        be.claim(p.getUUID());
        Mail.loaded(be);
        return be;
    }

    /** the player's drekki hatched at the hatchery (absolute), checked out, made a Fledgling with a satchel and this Speed
     *  rank, and hired at the mailbox by the real hire */
    static Roster.Entry courier(GameTestHelper t, ServerPlayer p, BlockPos hatchery, MailboxBlockEntity be, int speed) {
        bedding(t, be.getBlockPos().relative(be.getBlockState().getValue(MailboxBlock.FACING)));  /* its Straw Bedding, in front of the mailbox */
        Roster.Entry e = outBy(t, p, hatchery, be, speed);
        var why = MailCourier.whyNotHire(p, be);
        MailCourier.hire(p, be);
        t.assertTrue(MailCourier.hired(be) == e && e.role == MailCourier.ROLE, "hired as the mailbox's courier" + (why == null ? "" : " (refused: " + why.getString() + ")"));
        return e;
    }

    /** the player's drekki hatched, checked out, a Fledgling with a satchel and this Speed rank, by the mailbox: ready for
     *  Hire */
    static Roster.Entry outBy(GameTestHelper t, ServerPlayer p, BlockPos hatchery, MailboxBlockEntity be, int speed) {
        Roster.Entry e = SiteTests.hatch(t, p, hatchery);
        Ranch.act(p, hatchery, Ranch.Action.CHECK_OUT, e.id);
        DrekkiEntity d = Ranch.liveOf(e.id);
        t.assertTrue(d != null && e.where == Roster.Where.OUT, "the drekki is out with its owner");
        d.setLook(2, d.line(), d.diet(), d.astral(), d.horn());
        d.setAccessory(new ItemStack(dev.frosthaven.ranchercompanion.item.DrekkiItems.BAGS.get(0).get()));
        d.life.ranks = new int[]{2, speed, 2, 2};
        d.ranksChanged();
        d.teleportTo(be.getBlockPos().getX() + 0.5, be.getBlockPos().getY(), be.getBlockPos().getZ() + 2.5);
        Ranch.touch(d);
        return e;
    }

    /** Straw Bedding at an absolute spot (a courier's post, spec Mail: the courier's bedding) */
    static void bedding(GameTestHelper t, BlockPos abs) {
        if (t.getLevel().getBlockState(abs.below()).isAir()) t.getLevel().setBlockAndUpdate(abs.below(), net.minecraft.world.level.block.Blocks.STONE.defaultBlockState());  /* the field template has no floor */
        t.getLevel().setBlockAndUpdate(abs, DrekkiBlocks.STRAW_BEDDING.get().defaultBlockState());
    }

    static MailMenu open(ServerPlayer p, MailboxBlockEntity be) {
        Mail.open(p, be);
        return p.containerMenu instanceof MailMenu m ? m : null;
    }

    /** a window action through the server's packet handler */
    static void act(ServerPlayer p, BlockPos pos, int op, UUID letter, int value) { DrekkiNet.onMail(p, MailAct.of(pos, op, letter, value)); }

    /** the items into the compose slots (the compose view's slots) and Send to a player */
    static Letter send(ServerPlayer p, MailboxBlockEntity be, ServerPlayer to, ItemStack... items) {
        MailMenu m = open(p, be);
        m.clickMenuButton(p, 1);
        for (int i = 0; i < items.length; i++) m.getSlot(i).set(items[i].copy());
        List<Letter> before = MailData.get(p.server).sent(be.owner());
        Mail.sendResolved(p, m, to.getGameProfile(), "hello");
        for (Letter l : MailData.get(p.server).sent(be.owner())) if (!before.contains(l)) return l;  /* the new one (several in one tick sort alike) */
        return null;
    }

    /** the letter arrives now (its timer run out), on the server's own tick */
    static void arrive(GameTestHelper t, Letter l) {
        l.arriveTick = Mail.now(t.getLevel().getServer());
        Mail.tick(t.getLevel().getServer());
    }

    static int count(ServerPlayer p, net.minecraft.world.item.Item item) {
        int n = 0;
        for (ItemStack s : p.getInventory().items) if (s.is(item)) n += s.getCount();
        return n;
    }

    static void cleanUp(GameTestHelper t, ServerPlayer... ps) {
        for (ServerPlayer p : ps) { SiteTests.cleanUp(t, p); Ranch.TEST_SCREENS.remove(p.getUUID()); p.containerMenu = p.inventoryMenu; }
    }
}
