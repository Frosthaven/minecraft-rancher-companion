package dev.frosthaven.ranchercompanion.test;

import static dev.frosthaven.ranchercompanion.test.MailKit.H;

import dev.frosthaven.ranchercompanion.RancherCompanion;
import dev.frosthaven.ranchercompanion.block.MailMenu;
import dev.frosthaven.ranchercompanion.block.MailboxBlockEntity;
import dev.frosthaven.ranchercompanion.mail.Letter;
import dev.frosthaven.ranchercompanion.mail.Mail;
import dev.frosthaven.ranchercompanion.mail.MailData;
import dev.frosthaven.ranchercompanion.mail.MailRules;
import dev.frosthaven.ranchercompanion.net.MailTakeAll;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * A letter's attachments (spec, Mail; 0.13.1): a player's letter holds the window's six compose slots and no more; a letter
 * saved before 0.13.1 (no "Slots") loads with its three slots and items as they were; take all gives every stack of a
 * letter in its owner's Inbox once, and nothing of someone else's.
 */
@GameTestHolder(RancherCompanion.ID)
@PrefixGameTestTemplate(false)
public final class MailAttachTests {
    private MailAttachTests() {}

    private static MinecraftServer s(GameTestHelper t) { return t.getLevel().getServer(); }

    @GameTest(template = "field", timeoutTicks = 200, batch = "mail")
    public static void aPlayersLetterHoldsSixStacks(GameTestHelper t) {
        BlockPos h = SiteTests.stable(t, H);
        ServerPlayer p = MailKit.player(t, H.offset(2, 0, 2)), q = MailKit.player(t, H.offset(5, 0, 2));
        MailboxBlockEntity be = MailKit.mailbox(t, p, H.offset(2, 0, -3));
        MailKit.courier(t, p, h, be, 4);
        MailMenu m = MailKit.open(p, be);
        t.assertTrue(m != null && m.composeSlots() == MailRules.PLAYER_ATTACH, "six compose slots: " + (m == null ? -1 : m.composeSlots()));
        ItemStack[] six = new ItemStack[MailRules.PLAYER_ATTACH];
        for (int i = 0; i < six.length; i++) six[i] = new ItemStack(Items.STICK, i + 1);
        p.closeContainer();
        Letter l = MailKit.send(p, be, q, six);
        int n = 0;
        for (ItemStack it : l.items) if (!it.isEmpty()) n += it.getCount();
        t.assertTrue(l.items.size() == MailRules.PLAYER_ATTACH && n == 21, "all six stacks in the letter: " + l.items.size() + " slots, " + n + " sticks");
        t.assertTrue(m.getSlot(MailRules.PLAYER_ATTACH).container == p.getInventory(), "the seventh slot is the inventory's: no seventh compose slot");
        MailKit.cleanUp(t, p, q);
        t.succeed();
    }

    @GameTest(template = "field", timeoutTicks = 200, batch = "mail")
    public static void aLetterSavedBefore0131LoadsAsItWas(GameTestHelper t) {
        BlockPos h = SiteTests.stable(t, H);
        ServerPlayer p = MailKit.player(t, H.offset(2, 0, 2)), q = MailKit.player(t, H.offset(5, 0, 2));
        MailboxBlockEntity be = MailKit.mailbox(t, p, H.offset(2, 0, -3));
        MailKit.courier(t, p, h, be, 4);
        Letter l = MailKit.send(p, be, q, new ItemStack(Items.DIAMOND, 3), ItemStack.EMPTY, new ItemStack(Items.NAME_TAG));
        var reg = t.getLevel().registryAccess();
        CompoundTag saved = MailData.get(s(t)).save(new CompoundTag(), reg);
        for (Tag it : saved.getList("Letters", Tag.TAG_COMPOUND)) ((CompoundTag) it).remove("Slots");  /* as 0.13.0 wrote it */
        Letter b = MailData.load(saved, reg).get(l.id);
        t.assertTrue(b != null && b.items.size() == MailRules.ATTACH, "three slots, as before");
        t.assertTrue(b.items.get(0).is(Items.DIAMOND) && b.items.get(0).getCount() == 3 && b.items.get(1).isEmpty() && b.items.get(2).is(Items.NAME_TAG), "its items kept, slot by slot");
        MailKit.cleanUp(t, p, q);
        t.succeed();
    }

    @GameTest(template = "field", timeoutTicks = 200, batch = "mail")
    public static void takeAllGivesEveryStackOnce(GameTestHelper t) {
        ServerPlayer p = MailKit.player(t, H.offset(2, 0, 2)), q = MailKit.player(t, H.offset(5, 0, 2));
        MailboxBlockEntity be = MailKit.mailbox(t, p, H.offset(2, 0, -3)), theirs = MailKit.mailbox(t, q, H.offset(5, 0, -3));
        List<ItemStack> loot = new ArrayList<>();
        for (int i = 0; i < 9; i++) loot.add(new ItemStack(Items.IRON_INGOT, 10));
        Letter l = Mail.report(s(t), p.getUUID(), p.getGameProfile().getName(), Mail.PARTY, "Party", "{\"text\":\"home\"}", loot, new CompoundTag());
        t.assertTrue(l != null && l.items.size() == 9, "a report of nine stacks has nine slots");
        MailKit.open(q, theirs);
        Mail.takeAll(q, new MailTakeAll(theirs.getBlockPos(), l.id));
        t.assertTrue(MailKit.count(q, Items.IRON_INGOT) == 0 && l.hasItems(), "another player's letter: nothing taken");
        MailKit.open(p, be);
        Mail.takeAll(p, new MailTakeAll(be.getBlockPos(), l.id));
        Mail.takeAll(p, new MailTakeAll(be.getBlockPos(), l.id));
        t.assertTrue(MailKit.count(p, Items.IRON_INGOT) == 90 && !l.hasItems() && l.opened, "every stack once: " + MailKit.count(p, Items.IRON_INGOT));
        MailKit.cleanUp(t, p, q);
        t.succeed();
    }
}
