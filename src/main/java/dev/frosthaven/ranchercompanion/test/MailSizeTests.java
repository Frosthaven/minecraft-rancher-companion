package dev.frosthaven.ranchercompanion.test;

import static dev.frosthaven.ranchercompanion.test.MailKit.H;

import dev.frosthaven.ranchercompanion.RancherCompanion;
import dev.frosthaven.ranchercompanion.block.BagBlockEntity;
import dev.frosthaven.ranchercompanion.block.DrekkiBlocks;
import dev.frosthaven.ranchercompanion.block.MailMenu;
import dev.frosthaven.ranchercompanion.block.MailboxBlockEntity;
import dev.frosthaven.ranchercompanion.block.TombstoneBlockEntity;
import dev.frosthaven.ranchercompanion.item.DrekkiItems;
import dev.frosthaven.ranchercompanion.mail.Letter;
import dev.frosthaven.ranchercompanion.mail.Mail;
import dev.frosthaven.ranchercompanion.mail.MailData;
import dev.frosthaven.ranchercompanion.mail.MailRules;
import dev.frosthaven.ranchercompanion.mail.MailSyncs;
import dev.frosthaven.ranchercompanion.mail.MailWire;
import dev.frosthaven.ranchercompanion.net.MailAct;
import dev.frosthaven.ranchercompanion.net.MailLetter;
import dev.frosthaven.ranchercompanion.net.MailList;
import dev.frosthaven.ranchercompanion.net.MailSync;
import io.netty.buffer.Unpooled;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.Filterable;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.item.alchemy.Potions;
import net.minecraft.world.item.armortrim.ArmorTrim;
import net.minecraft.world.item.component.CustomModelData;
import net.minecraft.world.item.component.DyedItemColor;
import net.minecraft.world.item.component.ItemContainerContents;
import net.minecraft.world.item.component.WrittenBookContent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * The mail packets' hard maximums (0.13.2, MailWire): with every view at its full SYNC_PER_VIEW and every attachment the
 * heaviest a player can make (a written book of 100 pages, 1,024 random characters a page, characters of 3 UTF-8 bytes),
 * plus shulker boxes of such books, every packet the mail sends stays under its computed maximum, and that maximum and the
 * compressed size (the game's Deflater) stay far under the frame's 2 MiB. Also: a placed bag and a tombstone send no bag
 * contents to the clients near. Each measure is logged as a "[mail size]" line.
 */
@GameTestHolder(RancherCompanion.ID)
@PrefixGameTestTemplate(false)
public final class MailSizeTests {
    private MailSizeTests() {}

    /** the frame's limit after compression (Varint21LengthFieldPrepender) */
    static final int FRAME = 2_097_151;
    /** every bounded packet: at most this, so a half of the frame stays free even without compression */
    static final int HALF = 1_048_576;

    static String heavy(RandomSource r, int n) {
        StringBuilder b = new StringBuilder(n);
        for (int i = 0; i < n; i++) b.append((char) (0x0800 + r.nextInt(0xD7FF - 0x0800)));  /* 3 bytes each in UTF-8, no surrogates */
        return b.toString();
    }

    /** the heaviest book a player writes and signs: 100 pages of 1,024 random characters, a 32-character title */
    static ItemStack book(RandomSource r) {
        List<Filterable<Component>> pages = new ArrayList<>();
        for (int i = 0; i < 100; i++) pages.add(Filterable.passThrough(Component.literal(heavy(r, 1024))));
        ItemStack b = new ItemStack(Items.WRITTEN_BOOK);
        b.set(DataComponents.WRITTEN_BOOK_CONTENT, new WrittenBookContent(Filterable.passThrough(heavy(r, 32)), heavy(r, 16), 0, pages, true));
        return b;
    }

    static ItemStack shulker(List<ItemStack> books, int n) {
        ItemStack s = new ItemStack(Items.SHULKER_BOX);
        List<ItemStack> in = new ArrayList<>();
        for (int i = 0; i < n; i++) in.add(books.get(i % books.size()).copy());
        s.set(DataComponents.CONTAINER, ItemContainerContents.fromItems(in));
        return s;
    }

    /** a courier look far over COURIER_MAX: a name of 4,000 characters, 300 traits */
    static CompoundTag hugeCourier(RandomSource r, RegistryAccess reg) {
        CompoundTag t = new CompoundTag();
        t.putInt("Stage", 3); t.putInt("Line", 2);
        t.putString("Name", Component.Serializer.toJson(Component.literal(heavy(r, 4000)), reg));
        ListTag traits = new ListTag();
        for (int i = 0; i < 300; i++) traits.add(StringTag.valueOf(heavy(r, 20)));
        t.put("Traits", traits);
        return t;
    }

    static Letter letter(UUID from, String fromName, UUID to, String toName, int slots, List<ItemStack> items) {
        Letter l = new Letter(UUID.randomUUID(), slots);
        l.from = from; l.fromName = fromName; l.to = to; l.toName = toName;
        for (int i = 0; i < items.size() && i < l.items.size(); i++) l.items.set(i, items.get(i).copy());
        l.delivered = true;
        return l;
    }

    static <T> byte[] enc(net.minecraft.network.codec.StreamCodec<RegistryFriendlyByteBuf, T> c, T v, RegistryAccess reg) { return MailWire.bytes(c::encode, v, reg); }

    static <T> T dec(net.minecraft.network.codec.StreamCodec<RegistryFriendlyByteBuf, T> c, byte[] raw, RegistryAccess reg) {
        RegistryFriendlyByteBuf b = new RegistryFriendlyByteBuf(Unpooled.wrappedBuffer(raw), reg, net.neoforged.neoforge.network.connection.ConnectionType.NEOFORGE);
        try { return c.decode(b); } finally { b.release(); }
    }

    @GameTest(template = "field", timeoutTicks = 1200, batch = "mail_size")
    public static void everyMailPacketStaysUnderItsMaximumAtFullCapacity(GameTestHelper t) {
        RegistryAccess reg = t.getLevel().registryAccess();
        RandomSource r = RandomSource.create(13_2L);
        t.assertTrue(MailWire.LIST_MAX < HALF && MailWire.LEGACY_MAX < HALF && MailWire.LETTER_HEAD_MAX + MailWire.PART_BUDGET < HALF,
            "the maximums leave half the frame free: list " + MailWire.LIST_MAX + ", old list " + MailWire.LEGACY_MAX + ", letter part " + (MailWire.LETTER_HEAD_MAX + MailWire.PART_BUDGET));

        RancherCompanion.LOG.info("[mail size] maximums: list {} B, old list {} B, letter part {} B", MailWire.LIST_MAX, MailWire.LEGACY_MAX, MailWire.LETTER_HEAD_MAX + MailWire.PART_BUDGET);
        /* the heaviest icon: every kept component at its widest */
        ItemStack worst = new ItemStack(Items.LEATHER_CHESTPLATE, Integer.MAX_VALUE);
        worst.set(DataComponents.DAMAGE, Integer.MAX_VALUE);
        worst.set(DataComponents.MAX_DAMAGE, Integer.MAX_VALUE);
        worst.set(DataComponents.DYED_COLOR, new DyedItemColor(-1, true));
        worst.set(DataComponents.CUSTOM_MODEL_DATA, new CustomModelData(Integer.MIN_VALUE));
        worst.set(DataComponents.POTION_CONTENTS, new PotionContents(java.util.Optional.of(Potions.STRONG_TURTLE_MASTER), java.util.Optional.of(-1), List.of()));
        var mat = reg.lookupOrThrow(Registries.TRIM_MATERIAL).listElements().reduce((a, b) -> b).orElseThrow();
        var pat = reg.lookupOrThrow(Registries.TRIM_PATTERN).listElements().reduce((a, b) -> b).orElseThrow();
        worst.set(DataComponents.TRIM, new ArmorTrim(mat, pat, true));
        worst.set(DataComponents.ENCHANTMENT_GLINT_OVERRIDE, true);
        worst.set(DataComponents.WRITTEN_BOOK_CONTENT, book(r).get(DataComponents.WRITTEN_BOOK_CONTENT));  /* dropped by icon */
        int icon = enc(MailList.Icon.CODEC, new MailList.Icon(MailRules.SYSTEM_ATTACH - 1, MailWire.icon(worst)), reg).length;
        t.assertTrue(icon <= MailWire.SLOT_ICON_MAX, "the widest icon: " + icon + " <= " + MailWire.SLOT_ICON_MAX);
        CompoundTag bigLook = MailWire.courier(hugeCourier(r, reg), reg);
        int look = MailWire.size((b, x) -> ByteBufCodecs.COMPOUND_TAG.encode(b, x), bigLook, reg);
        int comp = MailWire.size((b, x) -> net.minecraft.network.chat.ComponentSerialization.STREAM_CODEC.encode(b, x), MailWire.component(Component.literal(heavy(r, 5000)), reg), reg);
        t.assertTrue(look <= MailWire.COURIER_MAX && bigLook.getInt("Stage") == 3 && comp <= MailWire.COMPONENT_MAX, "a huge courier and name are cut: " + look + ", " + comp);
        RancherCompanion.LOG.info("[mail size] icon {} B (max {}), courier {} B (max {}), component {} B (max {})", icon, MailWire.SLOT_ICON_MAX, look, MailWire.COURIER_MAX, comp, MailWire.COMPONENT_MAX);

        /* the world: one viewer with 200 letters in each view, every one full of the heaviest stacks */
        ServerPlayer p = MailKit.player(t, H.offset(2, 0, 2));
        MailboxBlockEntity be = MailKit.mailbox(t, p, H.offset(2, 0, -3));
        MailMenu m = MailKit.open(p, be);
        List<ItemStack> books = new ArrayList<>();
        for (int i = 0; i < 8; i++) books.add(book(r));
        List<ItemStack> six = new ArrayList<>(), system = new ArrayList<>();
        for (int i = 0; i < MailRules.PLAYER_ATTACH; i++) six.add(books.get(i % books.size()));
        for (int i = 0; i < MailRules.SYSTEM_ATTACH - 3; i++) system.add(books.get(i % books.size()));
        system.add(shulker(books, 27)); system.add(shulker(books, 4)); system.add(shulker(books, 27));
        MailData d = MailData.get(t.getLevel().getServer());
        String longName = heavy(r, 100), reportJson = Component.Serializer.toJson(Component.literal(heavy(r, 20_000)), reg);
        String playerText = MailRules.clean(new String(Character.toChars(0x1F409)).repeat(400));  /* 256 code points of 4 bytes */
        CompoundTag courier = hugeCourier(r, reg);
        Letter player = null, report = null, quest = null;
        for (int i = 0; i < MailRules.SYNC_PER_VIEW; i++) {
            Letter in = i % 2 == 0 ? letter(UUID.randomUUID(), longName, p.getUUID(), longName, MailRules.PLAYER_ATTACH, six)
                : letter(null, longName, p.getUUID(), longName, MailRules.SYSTEM_ATTACH, system);
            if (in.from == null) { in.lore = Mail.PARTY + heavy(r, 40); in.ordinary = true; in.text = reportJson; report = in; }
            else { in.text = playerText; player = in; }
            in.courier = courier;
            d.addForTest(in);
            Letter out = letter(p.getUUID(), longName, UUID.randomUUID(), longName, MailRules.PLAYER_ATTACH, six);
            out.text = playerText; out.courier = courier;
            d.addForTest(out);
            Letter q = letter(null, longName, p.getUUID(), longName, MailRules.SYSTEM_ATTACH, system);
            q.lore = "dag" + heavy(r, 40); q.loreLetter = heavy(r, 80); q.archived = true; q.opened = true; q.text = reportJson; q.courier = courier;
            d.addForTest(q);
            quest = q;
        }

        MailList list = MailSyncs.list(p);
        byte[] lr = enc(MailList.CODEC, list, reg);
        int ld = MailWire.deflated(lr);
        MailList back = dec(MailList.CODEC, lr, reg);
        t.assertTrue(list.rows().size() == 3 * MailRules.SYNC_PER_VIEW && back.rows().size() == list.rows().size(), "600 rows: " + list.rows().size());
        t.assertTrue(lr.length <= MailWire.LIST_MAX && ld < FRAME, "the list: " + lr.length + " <= " + MailWire.LIST_MAX + ", deflated " + ld);
        t.assertTrue(back.rows().stream().allMatch(x -> x.icons().size() <= MailWire.ICONS && (x.stacks() == MailRules.PLAYER_ATTACH || x.stacks() == MailRules.SYSTEM_ATTACH)),
            "each row: at most four icons, the true stack count");
        RancherCompanion.LOG.info("[mail size] list of {} rows: {} B (max {}), deflated {} B", list.rows().size(), lr.length, MailWire.LIST_MAX, ld);

        MailSync old = MailSyncs.legacy(p);
        byte[] or = enc(MailSync.CODEC, old, reg);
        int od = MailWire.deflated(or);
        t.assertTrue(old.letters().size() == 3 * MailWire.LEGACY_PER_VIEW && or.length <= MailWire.LEGACY_MAX && od < FRAME,
            "an older game's list: " + old.letters().size() + " letters, " + or.length + " <= " + MailWire.LEGACY_MAX + ", deflated " + od);
        MailSync oldBack = dec(MailSync.CODEC, or, reg);
        t.assertTrue(oldBack.letters().stream().allMatch(x -> x.items().stream().allMatch(s -> s.isEmpty() || s.getComponentsPatch().isEmpty())),
            "its stacks are plain: item and count");
        RancherCompanion.LOG.info("[mail size] old list of {} letters: {} B (max {}), deflated {} B", old.letters().size(), or.length, MailWire.LEGACY_MAX, od);

        /* one opened letter of each kind, whole, in parts */
        for (Letter l : new Letter[]{player, report, quest}) {
            List<MailLetter> parts = MailSyncs.letter(t.getLevel().getServer(), be.getBlockPos(), l);
            MailLetter.Detail det = null;
            StringBuilder line = new StringBuilder();
            for (MailLetter part : parts) {
                byte[] raw = enc(MailLetter.CODEC, part, reg);
                int dz = MailWire.deflated(raw);
                boolean alone = part.stacks().size() == 1 && raw.length > MailWire.LETTER_HEAD_MAX + MailWire.PART_BUDGET;
                t.assertTrue(alone ? raw.length <= MailWire.ALONE_RAW_MAX + MailWire.LETTER_HEAD_MAX && dz <= MailWire.ALONE_DEFLATED_MAX + MailWire.LETTER_HEAD_MAX
                    : raw.length <= MailWire.LETTER_HEAD_MAX + MailWire.PART_BUDGET, "a part: " + raw.length + " B, deflated " + dz);
                t.assertTrue(dz < FRAME, "a part's frame: " + dz);
                det = MailLetter.Detail.add(det, dec(MailLetter.CODEC, raw, reg));
                line.append(' ').append(raw.length).append('/').append(dz);
            }
            t.assertTrue(det != null && det.whole() && det.items().size() == l.items.size(), "the letter came whole: " + parts.size() + " parts");
            for (int i = 0; i < l.items.size(); i++) {
                ItemStack want = l.items.get(i), got = det.items().get(i);
                boolean bigBox = want.is(Items.SHULKER_BOX) && want.get(DataComponents.CONTAINER).stream().count() == 27;
                t.assertTrue(bigBox ? got.is(Items.SHULKER_BOX) && !got.has(DataComponents.CONTAINER) || got.is(Items.SHULKER_BOX) && got.get(DataComponents.CONTAINER).stream().findAny().isEmpty()
                    : ItemStack.isSameItemSameComponents(want, got) && want.getCount() == got.getCount(), "slot " + i + " as it is in the letter (a 27-book box: its icon)");
            }
            t.assertTrue(det.text().length() <= MailWire.LETTER_TEXT && det.courier().isEmpty() == l.courier.isEmpty(), "its text and courier within their limits");
            RancherCompanion.LOG.info("[mail size] letter of {} stacks in {} parts (bytes/deflated):{}", MailSync.Mail.count(l.items), parts.size(), line);
        }

        /* READ: the window reads its own letter (marked read), never someone else's */
        Letter unread = letter(UUID.randomUUID(), "x", p.getUUID(), "p", MailRules.PLAYER_ATTACH, List.of(new ItemStack(Items.PAPER)));
        d.addForTest(unread);
        MailKit.act(p, be.getBlockPos(), MailAct.READ, unread.id, 0);
        t.assertTrue(m.reading != null && m.reading.equals(unread.id) && unread.opened, "READ reads and marks its own letter read");
        Letter theirs = letter(UUID.randomUUID(), "x", UUID.randomUUID(), "y", MailRules.PLAYER_ATTACH, List.of(new ItemStack(Items.PAPER)));
        d.addForTest(theirs);
        MailKit.act(p, be.getBlockPos(), MailAct.READ, theirs.id, 0);
        t.assertTrue(m.reading == null && !theirs.opened, "READ of another player's letter: nothing");

        for (Letter l : new ArrayList<>(d.all())) if (p.getUUID().equals(l.to) || p.getUUID().equals(l.from) || l == theirs) d.forgetForTest(l);
        MailKit.cleanUp(t, p);
        t.succeed();
    }

    /** a placed bag and a tombstone holding a bag of 63 heavy books: their update tags (every client near, in the chunk's
     *  data) carry the bag without its contents; the server keeps them */
    @GameTest(template = "field", timeoutTicks = 200, batch = "mail_size")
    public static void aBagOfBooksStaysOnTheServer(GameTestHelper t) {
        RegistryAccess reg = t.getLevel().registryAccess();
        RandomSource r = RandomSource.create(63L);
        List<ItemStack> in = new ArrayList<>();
        ItemStack b = book(r);
        for (int i = 0; i < 63; i++) in.add(b.copy());
        ItemStack bag = new ItemStack(DrekkiItems.BAGS.get(DrekkiItems.BAGS.size() - 1).get());
        bag.set(DataComponents.CONTAINER, ItemContainerContents.fromItems(in));
        BlockPos at = H.offset(1, 0, 1);
        t.setBlock(at, DrekkiBlocks.BAG.get());
        BagBlockEntity bb = (BagBlockEntity) t.getLevel().getBlockEntity(t.absolutePos(at));
        bb.setBag(bag.copy());
        int bagTag = MailWire.size((x, v) -> ByteBufCodecs.COMPOUND_TAG.encode(x, v), bb.getUpdateTag(reg), reg);
        t.assertTrue(bagTag < 4096 && bb.bag().get(DataComponents.CONTAINER).stream().count() == 63, "a placed bag: " + bagTag + " B to clients, 63 books kept");
        BlockPos ts = H.offset(3, 0, 1);
        t.setBlock(ts, DrekkiBlocks.TOMBSTONE.get());
        TombstoneBlockEntity tb = (TombstoneBlockEntity) t.getLevel().getBlockEntity(t.absolutePos(ts));
        tb.items().setItem(2, bag.copy());
        int tombTag = MailWire.size((x, v) -> ByteBufCodecs.COMPOUND_TAG.encode(x, v), tb.getUpdateTag(reg), reg);
        t.assertTrue(tombTag < 4096 && tb.items().getItem(2).get(DataComponents.CONTAINER).stream().count() == 63, "a tombstone's bag: " + tombTag + " B to clients, kept");
        RancherCompanion.LOG.info("[mail size] placed bag of 63 books: {} B update tag; tombstone with it: {} B", bagTag, tombTag);
        t.setBlock(at, net.minecraft.world.level.block.Blocks.AIR);
        t.setBlock(ts, net.minecraft.world.level.block.Blocks.AIR);
        t.succeed();
    }
}
