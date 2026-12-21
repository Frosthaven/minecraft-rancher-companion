package dev.frosthaven.ranchercompanion.test;

import static dev.frosthaven.ranchercompanion.test.MailKit.H;

import dev.frosthaven.ranchercompanion.RancherCompanion;
import dev.frosthaven.ranchercompanion.block.MailMenu;
import dev.frosthaven.ranchercompanion.block.MailboxBlockEntity;
import dev.frosthaven.ranchercompanion.mail.Letter;
import dev.frosthaven.ranchercompanion.mail.LetterSends;
import dev.frosthaven.ranchercompanion.mail.Mail;
import dev.frosthaven.ranchercompanion.mail.MailData;
import dev.frosthaven.ranchercompanion.mail.MailRules;
import dev.frosthaven.ranchercompanion.mail.MailSyncs;
import dev.frosthaven.ranchercompanion.mail.MailWire;
import dev.frosthaven.ranchercompanion.net.MailAct;
import dev.frosthaven.ranchercompanion.net.MailLetter;
import dev.frosthaven.ranchercompanion.net.MailList;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.item.alchemy.Potions;
import net.minecraft.world.item.component.ItemContainerContents;
import net.minecraft.world.item.enchantment.Enchantments;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * What one READ costs the server thread (0.13.3, LetterSends): the packet handler timed with System.nanoTime for a letter
 * of six 100-page books, a 27-stack quest letter of ordinary loot, a 27-stack system letter of shulker boxes of 27 such
 * books, and 8 READs in one tick; each stays under its bound whatever the letter holds, and its parts still come whole.
 * The same letters' 0.13.2 work (every stack encoded on the server thread, a big one deflated) is replayed for the
 * before figure. A window that has its letter gets no resend; after a take it gets the letter again without the stack,
 * also when its byte budget made it wait. Send refuses six shulker boxes of 27 books (over MailWire.PLAYER_LETTER_MAX)
 * and takes six full boxes of ordinary items; both checks are timed. Each figure is a "[mail read]" line.
 */
@GameTestHolder(RancherCompanion.ID)
@PrefixGameTestTemplate(false)
public final class MailReadCostTests {
    private MailReadCostTests() {}

    /** the server thread's bound for one READ of an ordinary letter, and for any letter or tick of 8 READs, ms */
    static final double ORDINARY_MS = 5, WORST_MS = 20;

    static double ms(long nanos) { return nanos / 1e6; }

    static String f(double v) { return String.format(Locale.ROOT, "%.3f", v); }

    /** 0.13.2's server-thread work for one READ, replayed: every stack encoded as a part writes it, a stack over a part
     *  (and within ALONE_RAW_MAX) deflated */
    static long old132(Letter l, RegistryAccess reg) {
        long t0 = System.nanoTime();
        for (int i = 0; i < l.items.size(); i++) {
            ItemStack s = l.items.get(i);
            if (s.isEmpty()) continue;
            byte[] raw = MailWire.bytes(MailList.Icon.CODEC::encode, new MailList.Icon(i, s), reg);
            if (raw.length > MailWire.PART_BUDGET && raw.length <= MailWire.ALONE_RAW_MAX) MailWire.deflated(raw);
        }
        return System.nanoTime() - t0;
    }

    /** READ through the server's packet handler, timed */
    static long read(ServerPlayer p, BlockPos pos, Letter l) {
        long t0 = System.nanoTime();
        MailKit.act(p, pos, MailAct.READ, l.id, 0);
        return System.nanoTime() - t0;
    }

    /** ordinary loot as a quest brings it: 27 stacks, a few enchanted, named or potions */
    static List<ItemStack> loot(RegistryAccess reg) {
        var ench = reg.lookupOrThrow(Registries.ENCHANTMENT);
        List<ItemStack> out = new ArrayList<>();
        net.minecraft.world.item.Item[] plain = {Items.IRON_INGOT, Items.GOLD_INGOT, Items.DIAMOND, Items.EMERALD, Items.BREAD, Items.ARROW, Items.BONE,
            Items.STRING, Items.GUNPOWDER, Items.REDSTONE, Items.LAPIS_LAZULI, Items.COAL, Items.TORCH, Items.ENDER_PEARL, Items.IRON_HORSE_ARMOR,
            Items.SADDLE, Items.NAME_TAG, Items.GOLDEN_APPLE, Items.COBBLESTONE, Items.OAK_LOG, Items.WHEAT, Items.CARROT};
        for (var it : plain) out.add(new ItemStack(it, Math.min(it.getDefaultMaxStackSize(), 16)));
        ItemStack sword = new ItemStack(Items.DIAMOND_SWORD);
        sword.enchant(ench.getOrThrow(Enchantments.SHARPNESS), 4);
        sword.enchant(ench.getOrThrow(Enchantments.UNBREAKING), 3);
        sword.set(DataComponents.CUSTOM_NAME, Component.literal("Old Fang"));
        out.add(sword);
        ItemStack bow = new ItemStack(Items.BOW);
        bow.enchant(ench.getOrThrow(Enchantments.POWER), 3);
        out.add(bow);
        out.add(net.minecraft.world.item.EnchantedBookItem.createForEnchantment(new net.minecraft.world.item.enchantment.EnchantmentInstance(ench.getOrThrow(Enchantments.MENDING), 1)));
        ItemStack potion = new ItemStack(Items.POTION);
        potion.set(DataComponents.POTION_CONTENTS, new PotionContents(Potions.HEALING));
        out.add(potion);
        out.add(new ItemStack(Items.SPLASH_POTION));
        return out;
    }

    static ItemStack box(List<ItemStack> in) {
        ItemStack s = new ItemStack(Items.SHULKER_BOX);
        s.set(DataComponents.CONTAINER, ItemContainerContents.fromItems(in));
        return s;
    }

    @GameTest(template = "field", timeoutTicks = 6000, batch = "mail_read")
    public static void aReadCostsTheServerThreadLittleWhateverTheLetterHolds(GameTestHelper t) {
        var s = t.getLevel().getServer();
        RegistryAccess reg = s.registryAccess();
        RandomSource r = RandomSource.create(13_3L);
        BlockPos h = SiteTests.stable(t, H);
        ServerPlayer p = MailKit.player(t, H.offset(2, 0, 2)), q = MailKit.player(t, H.offset(3, 0, 2));
        MailboxBlockEntity be = MailKit.mailbox(t, p, H.offset(2, 0, -3));
        BlockPos pos = be.getBlockPos();
        MailMenu m = MailKit.open(p, be);
        MailData d = MailData.get(s);
        Map<UUID, MailLetter.Detail> got = new HashMap<>();
        int[] parts = {0};
        LetterSends.TEST_SINKS.put(p.getUUID(), part -> { parts[0]++; got.put(part.id(), MailLetter.Detail.add(got.get(part.id()), part)); });

        List<ItemStack> books = new ArrayList<>();
        for (int i = 0; i < 6; i++) books.add(MailSizeTests.book(r));
        List<ItemStack> bigBox = new ArrayList<>(), smallBox = new ArrayList<>();
        for (int i = 0; i < 27; i++) bigBox.add(books.get(i % 6));
        for (int i = 0; i < 4; i++) smallBox.add(books.get(i));
        List<ItemStack> worstItems = new ArrayList<>(), bytesItems = new ArrayList<>();
        for (int i = 0; i < MailRules.SYSTEM_ATTACH; i++) { worstItems.add(box(bigBox)); bytesItems.add(box(smallBox)); }
        Letter tiny = MailSizeTests.letter(UUID.randomUUID(), "x", p.getUUID(), "p", MailRules.PLAYER_ATTACH, List.of(new ItemStack(Items.PAPER)));
        Letter six = MailSizeTests.letter(UUID.randomUUID(), "x", p.getUUID(), "p", MailRules.PLAYER_ATTACH, books);
        Letter quest = MailSizeTests.letter(null, "x", p.getUUID(), "p", MailRules.SYSTEM_ATTACH, loot(reg));
        Letter worst = MailSizeTests.letter(null, "x", p.getUUID(), "p", MailRules.SYSTEM_ATTACH, worstItems);
        Letter heavy = MailSizeTests.letter(null, "x", p.getUUID(), "p", MailRules.SYSTEM_ATTACH, bytesItems);
        List<Letter> eight = new ArrayList<>();
        for (int i = 0; i < 4; i++) eight.add(MailSizeTests.letter(null, "x", p.getUUID(), "p", MailRules.SYSTEM_ATTACH, worstItems));
        List<Letter> all = new ArrayList<>(List.of(tiny, six, quest, worst, heavy));
        all.addAll(eight);
        for (Letter l : all) {
            if (l.from == null) { l.lore = Mail.PARTY; l.ordinary = true; l.text = Component.Serializer.toJson(Component.literal("Report"), reg); }
            l.opened = true;
            d.addForTest(l);
        }
        Map<String, long[]> took = new java.util.LinkedHashMap<>();  /* name: 0.13.2 replay, READ now */

        t.startSequence()
            .thenExecute(() -> {
                for (var e : Map.of("six books", six, "27 ordinary loot", quest, "27 boxes of 27 books", worst).entrySet()) took.put(e.getKey(), new long[]{old132(e.getValue(), reg), 0});
                read(p, pos, tiny);  /* warms the path */
                took.get("six books")[1] = read(p, pos, six);
            })
            .thenWaitUntil(() -> whole(t, p, got, six))
            .thenExecute(() -> took.get("27 ordinary loot")[1] = read(p, pos, quest))
            .thenWaitUntil(() -> whole(t, p, got, quest))
            .thenExecute(() -> took.get("27 boxes of 27 books")[1] = read(p, pos, worst))
            .thenWaitUntil(() -> whole(t, p, got, worst))
            .thenExecute(() -> {
                for (Letter l : List.of(six, quest, worst)) same(t, got.get(l.id), MailSyncs.letter(s, pos, l), l);
                for (var e : took.entrySet()) {
                    double now = ms(e.getValue()[1]);
                    RancherCompanion.LOG.info("[mail read] {}: READ {} ms on the server thread (0.13.2's work, replayed: {} ms)", e.getKey(), f(now), f(ms(e.getValue()[0])));
                    t.assertTrue(now < (e.getKey().startsWith("27 boxes") ? WORST_MS : ORDINARY_MS), e.getKey() + ": READ " + f(now) + " ms");
                }
                /* the window has it: neither a change to the list nor a READ within RESEND_TICKS sends it again */
                int before = parts[0];
                long again = read(p, pos, worst);
                long list = System.nanoTime();
                MailSyncs.sendLetter(p);
                list = System.nanoTime() - list;
                t.assertTrue(parts[0] == before && LetterSends.idle(p), "no resend of a letter the window has");
                RancherCompanion.LOG.info("[mail read] READ of the letter the window has: {} ms; a list change: {} ms; nothing sent", f(ms(again)), f(ms(list)));
                t.assertTrue(ms(again) < ORDINARY_MS && ms(list) < ORDINARY_MS, "the window's own letter again: " + f(ms(again)) + ", " + f(ms(list)) + " ms");
                /* a take: the letter again without that stack */
                got.remove(worst.id);
                MailKit.act(p, pos, MailAct.TAKE, worst.id, 3);
                MailSyncs.sendLetter(p);  /* the list change a real window gets (a mock player takes no MailList) */
            })
            .thenWaitUntil(() -> whole(t, p, got, worst))
            .thenExecute(() -> {
                t.assertTrue(got.get(worst.id).items().get(3).isEmpty() && worst.items.get(3).isEmpty() && !got.get(worst.id).items().get(4).isEmpty(), "after a take: the letter again, slot 3 empty");
                /* 27 boxes of 4 books (about 34 MB): sent at once, then past the window's budget a take's resend waits for it */
                read(p, pos, heavy);
            })
            .thenWaitUntil(() -> whole(t, p, got, heavy))
            .thenExecute(() -> {
                got.remove(heavy.id);
                MailKit.act(p, pos, MailAct.TAKE, heavy.id, 0);
                MailSyncs.sendLetter(p);
            })
            .thenWaitUntil(() -> whole(t, p, got, heavy))
            .thenIdle(21)  /* a new second for Mail.READ_PER_SECOND */
            .thenExecute(() -> {
                t.assertTrue(got.get(heavy.id).items().get(0).isEmpty() && got.get(heavy.id).items().get(1).has(DataComponents.CONTAINER), "after the wait: the letter again, slot 0 empty, the boxes whole");
                /* 8 READs in one tick, over letters the worker has not measured */
                long sum = 0, max = 0;
                List<Letter> order = new ArrayList<>(eight);
                order.addAll(List.of(six, worst, heavy, quest));
                got.remove(quest.id);
                for (Letter l : order) { long n = read(p, pos, l); sum += n; max = Math.max(max, n); }
                RancherCompanion.LOG.info("[mail read] 8 READs in one tick: {} ms in all, {} ms the slowest", f(ms(sum)), f(ms(max)));
                t.assertTrue(ms(sum) < WORST_MS, "8 READs in one tick: " + f(ms(sum)) + " ms");
            })
            .thenWaitUntil(() -> whole(t, p, got, quest))  /* the window reads the eighth's letter: it comes whole */
            .thenExecute(() -> {
                t.assertTrue(quest.id.equals(m.reading), "the window reads the last letter asked");
                /* Send: six boxes of 27 books refused, six full boxes of ordinary items sent */
                MailKit.courier(t, p, h, be, 4);
                MailMenu c = MailKit.open(p, be);
                c.clickMenuButton(p, 1);
                for (int i = 0; i < MailRules.PLAYER_ATTACH; i++) c.getSlot(i).set(box(bigBox));
                int sent = d.sent(p.getUUID()).size();
                long t0 = System.nanoTime();
                Mail.sendResolved(p, c, q.getGameProfile(), "books");
                long refused = System.nanoTime() - t0;
                t.assertTrue(d.sent(p.getUUID()).size() == sent && !c.getSlot(5).getItem().isEmpty(), "six boxes of 27 books: refused, the items stay");
                List<ItemStack> ordinary = new ArrayList<>(loot(reg));
                ordinary.addAll(loot(reg).subList(0, 2));
                for (int i = 0; i < MailRules.PLAYER_ATTACH; i++) c.getSlot(i).set(box(ordinary));
                int size = MailWire.size((b, x) -> { for (int i = 0; i < x.size(); i++) MailList.Icon.CODEC.encode(b, new MailList.Icon(i, x.get(i))); }, c.composeItems(), reg);
                t0 = System.nanoTime();
                Mail.sendResolved(p, c, q.getGameProfile(), "loot");
                long ok = System.nanoTime() - t0;
                t.assertTrue(d.sent(p.getUUID()).size() == sent + 1 && c.composeEmpty(), "six full boxes of ordinary items: sent");
                RancherCompanion.LOG.info("[mail read] Send of six boxes of 27 books: refused in {} ms; six full boxes of ordinary items ({} B): sent in {} ms",
                    f(ms(refused)), size, f(ms(ok)));
                t.assertTrue(ms(refused) < WORST_MS, "the refusal's check: " + f(ms(refused)) + " ms");
                LetterSends.TEST_SINKS.remove(p.getUUID());
                for (Letter l : new ArrayList<>(d.all())) if (p.getUUID().equals(l.to) || p.getUUID().equals(l.from)) d.forgetForTest(l);
                MailKit.cleanUp(t, p, q);
            })
            .thenSucceed();
    }

    /** the window's letter came whole and no job is left (throws while waiting). The GameTest server runs its ticks
     *  without a pause, so a wait sleeps 10 ms a tick: the test's ticks are then real time for the worker (at least 60 s) */
    static void whole(GameTestHelper t, ServerPlayer p, Map<UUID, MailLetter.Detail> got, Letter l) {
        MailLetter.Detail det = got.get(l.id);
        if (LetterSends.idle(p) && det != null && det.whole()) return;
        try { Thread.sleep(10); } catch (InterruptedException e) { Thread.currentThread().interrupt(); }
        t.fail("waiting for the letter " + l.id);
    }

    /** what the window got is what the letter's parts hold, stack by stack */
    static void same(GameTestHelper t, MailLetter.Detail det, List<MailLetter> want, Letter l) {
        MailLetter.Detail w = null;
        for (MailLetter part : want) w = MailLetter.Detail.add(w, part);
        for (int i = 0; i < l.items.size(); i++)
            t.assertTrue(ItemStack.isSameItemSameComponents(det.items().get(i), w.items().get(i)) && det.items().get(i).getCount() == w.items().get(i).getCount(), "slot " + i + " as built on the server thread");
        t.assertTrue(det.parts() == want.size(), "the same parts: " + det.parts() + " / " + want.size());
    }
}
