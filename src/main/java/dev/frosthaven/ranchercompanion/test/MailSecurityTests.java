package dev.frosthaven.ranchercompanion.test;

import static dev.frosthaven.ranchercompanion.test.MailKit.H;

import dev.frosthaven.ranchercompanion.RancherCompanion;
import dev.frosthaven.ranchercompanion.block.MailMenu;
import dev.frosthaven.ranchercompanion.block.MailboxBlockEntity;
import dev.frosthaven.ranchercompanion.mail.Letter;
import dev.frosthaven.ranchercompanion.mail.Mail;
import dev.frosthaven.ranchercompanion.mail.MailCourier;
import dev.frosthaven.ranchercompanion.mail.MailData;
import dev.frosthaven.ranchercompanion.net.MailAct;
import dev.frosthaven.ranchercompanion.ranch.Access;
import dev.frosthaven.ranchercompanion.ranch.AccessModes;
import dev.frosthaven.ranchercompanion.ranch.Grant;
import dev.frosthaven.ranchercompanion.ranch.Roster;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * The mail's item safety and access, through the server's packet handler (spec, Mail): two windows taking the same
 * attachment in one tick give one copy; a player without Mail reads, takes and sends nothing, a window forced on them
 * included; a hostile packet cannot reach another player's letters, recall their mail or use another mailbox; the
 * compose slots follow the menu's rules (shift-click only while composing, number keys, closing gives them back); no
 * item handler on the mailbox; the Mail group in Manual and in both follow modes (stand-ins where the mod is absent).
 */
@GameTestHolder(RancherCompanion.ID)
@PrefixGameTestTemplate(false)
public final class MailSecurityTests {
    private MailSecurityTests() {}

    private static MinecraftServer s(GameTestHelper t) { return t.getLevel().getServer(); }

    /** the owner's hatchery (so a mailbox links), their two mailboxes, and a letter to them holding 5 diamonds */
    private record Setup(ServerPlayer p, MailboxBlockEntity a, MailboxBlockEntity b, Letter letter, BlockPos h) {}

    private static Setup setup(GameTestHelper t) {
        BlockPos h = SiteTests.stable(t, H);
        ServerPlayer p = MailKit.player(t, H.offset(2, 0, 2));
        SiteTests.hatch(t, p, h);
        MailboxBlockEntity a = MailKit.mailbox(t, p, H.offset(2, 0, -3)), b = MailKit.mailbox(t, p, H.offset(4, 0, -3));
        Letter l = Mail.testLetter(s(t), java.util.UUID.randomUUID(), "x", p.getUUID(), "p", "gems", List.of(new ItemStack(Items.DIAMOND, 5)), null, 0);
        return new Setup(p, a, b, l, h);
    }

    @GameTest(template = "field", timeoutTicks = 200, batch = "mail")
    public static void twoWindowsTakingOneAttachmentInOneTickGiveOneCopy(GameTestHelper t) {
        Setup k = setup(t);
        ServerPlayer g = MailKit.player(t, H.offset(4, 0, -1));
        KeepTests.grant(t, k.p(), g, Grant.ALL, k.a().link(), Access.Group.MAIL.bit);
        t.assertTrue(MailKit.open(k.p(), k.a()) != null && MailKit.open(g, k.b()) != null, "the owner at one mailbox, a partner with Mail at the other");
        MailKit.act(k.p(), k.a().getBlockPos(), MailAct.TAKE, k.letter().id, 0);
        MailKit.act(g, k.b().getBlockPos(), MailAct.TAKE, k.letter().id, 0);
        int total = MailKit.count(k.p(), Items.DIAMOND) + MailKit.count(g, Items.DIAMOND);
        t.assertTrue(total == 5 && !k.letter().hasItems(), "exactly one copy of the 5 diamonds between them: " + total);
        MailKit.cleanUp(t, k.p(), g);
        t.succeed();
    }

    @GameTest(template = "field", timeoutTicks = 200, batch = "mail")
    public static void theWelcomeWhistleIsTakenOnce(GameTestHelper t) {
        Setup k = setup(t);
        Mail.maybeWelcome(k.p());
        Letter w = MailData.get(s(t)).quest(k.p().getUUID()).get(0);
        ServerPlayer g = MailKit.player(t, H.offset(4, 0, -1));
        KeepTests.grant(t, k.p(), g, Grant.ALL, k.a().link(), Access.Group.MAIL.bit);
        MailKit.open(k.p(), k.a());
        MailKit.open(g, k.b());
        MailKit.act(k.p(), k.a().getBlockPos(), MailAct.TAKE, w.id, 0);
        MailKit.act(g, k.b().getBlockPos(), MailAct.TAKE, w.id, 0);
        var whistle = dev.frosthaven.ranchercompanion.item.DrekkiItems.WHISTLE.get();
        t.assertTrue(MailKit.count(k.p(), whistle) + MailKit.count(g, whistle) == 1, "one whistle between two windows taking it in the same tick");
        MailKit.cleanUp(t, k.p(), g);
        t.succeed();
    }

    /** the mailbox is dyed and washed by every path a trough is: the same dye recipe family (one per dye, shapeless, the
     *  color in the block state: Create Connected's fan dyeing finds these too), the same cauldron wash (Haven Compat's
     *  bleaching recognizes LeatherWash by name), the untune recipe */
    @GameTest(template = "field", timeoutTicks = 40, batch = "mail")
    public static void theMailboxDyesAndWashesAsATroughDoes(GameTestHelper t) {
        var rm = s(t).getRecipeManager();
        var trough = dev.frosthaven.ranchercompanion.block.DrekkiBlocks.TROUGH.get().asItem();
        var box = dev.frosthaven.ranchercompanion.block.DrekkiBlocks.MAILBOX.get().asItem();
        java.util.function.Function<net.minecraft.world.item.Item, java.util.List<String>> kinds = item -> rm.getAllRecipesFor(net.minecraft.world.item.crafting.RecipeType.CRAFTING).stream()
            .filter(r -> r.value().getIngredients().stream().anyMatch(i -> i.test(new ItemStack(item))))
            .map(r -> r.value().getSerializer().toString() + ":" + r.value().getIngredients().size() + ":" + r.value().getResultItem(t.getLevel().registryAccess()).has(net.minecraft.core.component.DataComponents.BLOCK_STATE))
            .sorted().toList();
        var tk = kinds.apply(trough); var bk = kinds.apply(box);
        t.assertTrue(tk.equals(bk) && tk.size() >= 16, "the same recipes with each as an ingredient: trough " + tk.size() + ", mailbox " + bk.size());
        t.assertTrue(net.minecraft.core.cauldron.CauldronInteraction.WATER.map().get(box) == dev.frosthaven.ranchercompanion.item.LeatherWash.INSTANCE
            && net.minecraft.core.cauldron.CauldronInteraction.WATER.map().get(trough) == dev.frosthaven.ranchercompanion.item.LeatherWash.INSTANCE, "the same cauldron wash");
        ItemStack dyed = new ItemStack(box);
        dyed.set(net.minecraft.core.component.DataComponents.BLOCK_STATE, net.minecraft.world.item.component.BlockItemStateProperties.EMPTY.with(dev.frosthaven.ranchercompanion.block.MailboxBlock.COLOR, 15));
        t.assertTrue(dyed.get(net.minecraft.core.component.DataComponents.BLOCK_STATE).properties().get("color").equals("15"), "a dyed mailbox item keeps its color");
        t.succeed();
    }

    @GameTest(template = "field", timeoutTicks = 200, batch = "mail")
    public static void withoutMailNothingGoesThroughAnyPacket(GameTestHelper t) {
        Setup k = setup(t);
        Roster.Entry c = MailKit.courier(t, k.p(), k.h(), k.a(), 2);
        ServerPlayer r = MailKit.player(t, H.offset(3, 0, -1)), care = MailKit.player(t, H.offset(3, 0, -2));
        KeepTests.grant(t, k.p(), care, Grant.ALL, k.a().link(), Access.Group.CARE.bit | Access.Group.HANDLE.bit | Access.Group.MANAGE.bit);
        for (ServerPlayer x : new ServerPlayer[]{r, care}) {
            t.assertTrue(MailKit.open(x, k.a()) == null, "no Mail: the window does not open");
            MailMenu forced = new MailMenu(1, x.getInventory(), k.a().getBlockPos());  /* a hostile client acting as if it were open */
            forced.listOwner = k.p().getUUID();
            x.containerMenu = forced;
            for (int op : new int[]{MailAct.OPEN, MailAct.TAKE, MailAct.RECALL, MailAct.DELETE, MailAct.ARCHIVE, MailAct.DISMISS, MailAct.HIRE})
                MailKit.act(x, k.a().getBlockPos(), op, k.letter().id, 0);
            forced.clickMenuButton(x, 1);
            forced.getSlot(0).set(new ItemStack(Items.DIRT));
            Mail.sendResolved(x, forced, k.p().getGameProfile(), "spam");
            t.assertTrue(MailSyncs_none(x), "no list is built for them");
        }
        t.assertTrue(k.letter().items.get(0).getCount() == 5 && !k.letter().opened && MailKit.count(r, Items.DIAMOND) == 0 && MailKit.count(care, Items.DIAMOND) == 0,
            "the letter unread and whole");
        t.assertTrue(MailCourier.hired(k.a()) == c && MailData.get(s(t)).sent(k.p().getUUID()).isEmpty(), "the courier still hired, nothing sent with it");
        MailKit.cleanUp(t, k.p(), r, care);
        t.succeed();
    }

    private static boolean MailSyncs_none(ServerPlayer x) { return dev.frosthaven.ranchercompanion.mail.MailSyncs.build(x) == null || !x.containerMenu.stillValid(x); }

    @GameTest(template = "field", timeoutTicks = 200, batch = "mail")
    public static void aHostilePacketCannotReachAnotherPlayersMail(GameTestHelper t) {
        Setup k = setup(t);
        Roster.Entry c = MailKit.courier(t, k.p(), k.h(), k.a(), 2);
        ServerPlayer r = MailKit.player(t, H.offset(8, 0, -1));
        MailboxBlockEntity own = MailKit.mailbox(t, r, H.offset(8, 0, -3));
        Letter out = MailKit.send(k.p(), k.a(), r, new ItemStack(Items.GOLD_NUGGET, 8));
        t.assertTrue(MailKit.open(r, own) != null, "their own window is open");
        MailKit.act(r, own.getBlockPos(), MailAct.TAKE, k.letter().id, 0);
        MailKit.act(r, own.getBlockPos(), MailAct.OPEN, k.letter().id, 0);
        MailKit.act(r, own.getBlockPos(), MailAct.DELETE, k.letter().id, 0);
        t.assertTrue(k.letter().items.get(0).getCount() == 5 && !k.letter().opened && !k.letter().inboxGone, "another player's letter: not taken, read or deleted");
        MailKit.act(r, own.getBlockPos(), MailAct.RECALL, out.id, 0);
        t.assertFalse(out.returned, "another player's sent mail: not recalled");
        MailKit.act(r, k.a().getBlockPos(), MailAct.DISMISS, null, 0);
        MailKit.act(r, k.a().getBlockPos(), MailAct.TAKE, k.letter().id, 0);
        t.assertTrue(MailCourier.hired(k.a()) == c && k.letter().hasItems(), "a packet naming another mailbox than the open window does nothing");
        MailMenu m = (MailMenu) r.containerMenu;
        m.clickMenuButton(r, 1);
        Mail.sendResolved(r, m, k.p().getGameProfile(), "no courier of mine");
        t.assertTrue(MailData.get(s(t)).sent(r.getUUID()).isEmpty(), "no send with a courier they do not have (another's is not theirs)");
        MailKit.cleanUp(t, k.p(), r);
        t.succeed();
    }

    @GameTest(template = "field", timeoutTicks = 200, batch = "mail")
    public static void theComposeSlotsFollowTheMenusRules(GameTestHelper t) {
        Setup k = setup(t);
        MailMenu m = MailKit.open(k.p(), k.a());
        k.p().getInventory().setItem(9, new ItemStack(Items.COPPER_INGOT, 20));
        k.p().getInventory().setItem(2, new ItemStack(Items.FLINT, 6));
        int inv = MailMenu.COMPOSE + 0;  /* the menu's slot of inventory index 9 (the first row after the compose slots) */
        m.quickMoveStack(k.p(), inv);
        t.assertTrue(m.composeEmpty() && MailKit.count(k.p(), Items.COPPER_INGOT) == 20, "shift-click while the list shows: nothing goes in");
        m.clickMenuButton(k.p(), 1);
        m.quickMoveStack(k.p(), inv);
        t.assertTrue(m.getSlot(0).getItem().is(Items.COPPER_INGOT) && MailKit.count(k.p(), Items.COPPER_INGOT) == 0, "while composing: into the compose slots");
        m.clicked(1, 2, ClickType.SWAP, k.p());
        t.assertTrue(m.getSlot(1).getItem().is(Items.FLINT) && MailKit.count(k.p(), Items.FLINT) == 0, "a number key moves the hotbar stack in");
        m.removed(k.p());
        k.p().containerMenu = k.p().inventoryMenu;
        t.assertTrue(MailKit.count(k.p(), Items.COPPER_INGOT) == 20 && MailKit.count(k.p(), Items.FLINT) == 6, "closed unsent: everything back, nothing more");
        MailKit.cleanUp(t, k.p());
        t.succeed();
    }

    @GameTest(template = "field", timeoutTicks = 40, batch = "mail")
    public static void theMailboxOffersNoItemHandler(GameTestHelper t) {
        ServerPlayer p = MailKit.player(t, H.offset(2, 0, 2));
        MailboxBlockEntity be = MailKit.mailbox(t, p, H.offset(2, 0, -3));
        t.assertTrue(t.getLevel().getCapability(Capabilities.ItemHandler.BLOCK, be.getBlockPos(), null) == null, "no handler on no side");
        for (Direction d : Direction.values())
            t.assertTrue(t.getLevel().getCapability(Capabilities.ItemHandler.BLOCK, be.getBlockPos(), d) == null, "no handler from " + d);
        MailKit.cleanUp(t, p);
        t.succeed();
    }

    @GameTest(template = "field", timeoutTicks = 200, batch = "mail")
    public static void theMailGroupInManualAndBothFollowModes(GameTestHelper t) {
        Setup k = setup(t);
        ServerPlayer friend = MailKit.player(t, H.offset(3, 0, -1)), stranger = MailKit.player(t, H.offset(3, 0, -2));
        var here = k.a().link();
        t.assertFalse(Mail.mayUse(friend, k.a()), "Manual, nothing ticked: no Mail (off by default)");
        KeepTests.grant(t, k.p(), friend, Grant.ALL, here, Access.Group.MAIL.bit);
        t.assertTrue(Mail.mayUse(friend, k.a()) && !Mail.mayUse(stranger, k.a()), "Manual: the Mail tick lets the friend in, nobody else");
        for (int mode : new int[]{AccessModes.COLONY, AccessModes.CHUNK}) {
            boolean standIn = !AccessModes.available(mode);
            ModeTests.StandIn in = new ModeTests.StandIn();
            in.members.add(friend.getUUID());
            if (standIn) AccessModes.register(mode, in);
            try {
                if (!standIn) continue;  /* the real mod is loaded: its own suite */
                t.assertTrue(AccessModes.set(t.getLevel(), here.pos(), k.p().getUUID(), mode), "the follow mode is set");
                dev.frosthaven.ranchercompanion.ranch.Grants.get(s(t)).groups(k.p().getUUID(), friend.getUUID(), 0);
                t.assertFalse(Mail.mayUse(friend, k.a()), "mode " + mode + ": the default tiers give no Mail");
                AccessModes.setTier(s(t), here, 0, Access.Group.CARE.bit | Access.Group.MAIL.bit);
                t.assertTrue(Mail.mayUse(friend, k.a()), "mode " + mode + ": the first tier ticked for Mail");
                AccessModes.setTier(s(t), here, AccessModes.OPEN_TIER, Access.Group.MAIL.bit);
                t.assertFalse(Mail.mayUse(stranger, k.a()), "mode " + mode + ": everyone else never gets Mail");
                AccessModes.set(t.getLevel(), here.pos(), k.p().getUUID(), AccessModes.MANUAL);
            } finally { if (standIn) AccessModes.register(mode, null); }
        }
        MailKit.cleanUp(t, k.p(), friend, stranger);
        t.succeed();
    }
}
