package dev.frosthaven.ranchercompanion.test;

import static dev.frosthaven.ranchercompanion.test.MailKit.H;

import dev.frosthaven.ranchercompanion.RancherCompanion;
import dev.frosthaven.ranchercompanion.block.DrekkiBlocks;
import dev.frosthaven.ranchercompanion.block.TombstoneBlockEntity;
import dev.frosthaven.ranchercompanion.block.TombstoneMenu;
import dev.frosthaven.ranchercompanion.entity.BagMenu;
import dev.frosthaven.ranchercompanion.entity.DrekkiEntity;
import dev.frosthaven.ranchercompanion.entity.DrekkiMenu;
import dev.frosthaven.ranchercompanion.item.DrekkiItems;
import dev.frosthaven.ranchercompanion.mail.MailLook;
import dev.frosthaven.ranchercompanion.mail.MailWire;
import dev.frosthaven.ranchercompanion.net.HatcheryView;
import dev.frosthaven.ranchercompanion.ranch.Ranch;
import dev.frosthaven.ranchercompanion.ranch.Roster;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.NonNullList;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.protocol.game.ClientboundContainerSetContentPacket;
import net.minecraft.network.protocol.game.ClientboundContainerSetSlotPacket;
import net.minecraft.network.protocol.game.ClientboundSetEntityDataPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerSynchronizer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.BundleContents;
import net.minecraft.world.item.component.ItemContainerContents;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * A drekki's gear never travels whole (0.13.3, item/LightSync): a drekki wearing the biggest bag full of the heaviest
 * books a player signs (63, one slot a bundle of 16 more) is measured on every way its gear reaches a client: its synced
 * entity data and equipment, the drekki screen's packets, a tombstone's window holding that bag, the bag's own window
 * (one slot a packet), the roster row and the look the board and mail send, and a carrier holding it. Every packet stays
 * under half the 2 MiB frame; the whole bag (the 0.13.2 drekki screen's bag slot) is logged for the before figure. Each
 * measure is a "[gear size]" line.
 */
@GameTestHolder(RancherCompanion.ID)
@PrefixGameTestTemplate(false)
public final class GearSizeTests {
    private GearSizeTests() {}

    static final int HALF = MailSizeTests.HALF;

    /** what a menu sends its player, each packet's encoded bytes */
    static final class Recorder implements ContainerSynchronizer {
        final RegistryAccess reg;
        final List<Integer> sizes = new ArrayList<>();
        final List<ItemStack> slotStacks = new ArrayList<>();
        NonNullList<ItemStack> first;
        Recorder(RegistryAccess reg) { this.reg = reg; }
        @Override public void sendInitialData(AbstractContainerMenu m, NonNullList<ItemStack> items, ItemStack carried, int[] data) {
            first = items;
            sizes.add(MailWire.size((b, x) -> ClientboundContainerSetContentPacket.STREAM_CODEC.encode(b, x), new ClientboundContainerSetContentPacket(m.containerId, 1, items, carried), reg));
        }
        @Override public void sendSlotChange(AbstractContainerMenu m, int slot, ItemStack s) {
            slotStacks.add(s);
            sizes.add(MailWire.size((b, x) -> ClientboundContainerSetSlotPacket.STREAM_CODEC.encode(b, x), new ClientboundContainerSetSlotPacket(m.containerId, 1, slot, s), reg));
        }
        @Override public void sendCarriedChange(AbstractContainerMenu m, ItemStack s) {}
        @Override public void sendDataChange(AbstractContainerMenu m, int id, int value) {}
        int max() { return sizes.stream().mapToInt(Integer::intValue).max().orElse(0); }
    }

    static int stack(ItemStack s, RegistryAccess reg) { return MailWire.size((b, x) -> ItemStack.OPTIONAL_STREAM_CODEC.encode(b, x), s, reg); }

    @GameTest(template = "field", timeoutTicks = 400, batch = "gear_size")
    public static void aBagOfBooksNeverTravelsWhole(GameTestHelper t) {
        var s = t.getLevel().getServer();
        RegistryAccess reg = s.registryAccess();
        RandomSource r = RandomSource.create(63L);
        BlockPos h = SiteTests.stable(t, H);
        ServerPlayer p = MailKit.player(t, H.offset(2, 0, 2));
        Roster.Entry e = SiteTests.hatch(t, p, h);
        Ranch.act(p, h, Ranch.Action.CHECK_OUT, e.id);
        DrekkiEntity d = Ranch.liveOf(e.id);
        t.assertTrue(d != null, "the drekki is out");
        d.setLook(2, d.line(), d.diet(), d.astral(), d.horn());
        List<ItemStack> books = new ArrayList<>();
        for (int i = 0; i < 8; i++) books.add(MailSizeTests.book(r));
        List<ItemStack> in = new ArrayList<>(), bundled = new ArrayList<>();
        for (int i = 0; i < 16; i++) bundled.add(books.get(i % 8).copy());
        ItemStack bundle = new ItemStack(Items.BUNDLE);
        bundle.set(DataComponents.BUNDLE_CONTENTS, new BundleContents(bundled));
        for (int i = 0; i < 62; i++) in.add(books.get(i % 8).copy());
        in.add(bundle);
        ItemStack bag = new ItemStack(DrekkiItems.BAGS.get(DrekkiItems.BAGS.size() - 1).get());
        bag.set(DataComponents.CONTAINER, ItemContainerContents.fromItems(in));
        d.setAccessory(bag);
        Ranch.touch(d);
        int whole = stack(bag, reg);
        RancherCompanion.LOG.info("[gear size] the bag whole (0.13.2's drekki screen bag slot): {} B", whole);
        t.assertTrue(whole > 8 * HALF, "the test bag is heavy: " + whole);

        /* the drekki in the world: its synced data and equipment */
        var vals = d.getEntityData().getNonDefaultValues();
        int data = vals == null ? 0 : MailWire.size((b, x) -> ClientboundSetEntityDataPacket.STREAM_CODEC.encode(b, x), new ClientboundSetEntityDataPacket(d.getId(), vals), reg);
        int equip = 0;
        for (EquipmentSlot slot : EquipmentSlot.values()) equip = Math.max(equip, stack(d.getItemBySlot(slot), reg));
        check(t, "entity data", data);
        check(t, "an equipment stack", equip);

        /* the drekki screen */
        Recorder dm = new Recorder(reg);
        new DrekkiMenu(1, p.getInventory(), d).setSynchronizer(dm);
        check(t, "the drekki screen", dm.max());
        ItemStack shown = dm.first.stream().filter(x -> x.has(DataComponents.CONTAINER) && x.getItem() == bag.getItem()).findFirst().orElse(ItemStack.EMPTY);
        t.assertTrue(shown.get(DataComponents.CONTAINER).nonEmptyStream().count() == 63
            && shown.get(DataComponents.CONTAINER).nonEmptyStream().allMatch(x -> x.getComponentsPatch().isEmpty()), "its bag slot: 63 items as item and count");
        t.assertTrue(d.accessory().get(DataComponents.CONTAINER).nonEmptyStream().allMatch(x -> !x.is(Items.WRITTEN_BOOK) || x.has(DataComponents.WRITTEN_BOOK_CONTENT)), "the server keeps the books whole");

        /* the bag's own window: one slot a packet, the bundle light */
        Recorder bm = new Recorder(reg);
        new BagMenu(2, p.getInventory(), d, d.bagStorage()).setSynchronizer(bm);
        check(t, "the bag's window, its largest packet", bm.max());
        t.assertTrue(bm.first.subList(0, 63).stream().allMatch(ItemStack::isEmpty) && bm.slotStacks.size() == 63, "the window's first packet has no bag slot; 63 slot packets: " + bm.slotStacks.size());
        t.assertTrue(bm.slotStacks.stream().filter(x -> x.is(Items.WRITTEN_BOOK)).allMatch(x -> x.has(DataComponents.WRITTEN_BOOK_CONTENT)), "the books come whole: the player reads them");
        RancherCompanion.LOG.info("[gear size] the bag's window: first packet {} B, {} slot packets of at most {} B", bm.sizes.get(0), bm.slotStacks.size(), bm.max());

        /* a tombstone holding the bag */
        BlockPos ts = H.offset(4, 0, 1);
        t.setBlock(ts, DrekkiBlocks.TOMBSTONE.get());
        TombstoneBlockEntity tb = (TombstoneBlockEntity) t.getLevel().getBlockEntity(t.absolutePos(ts));
        tb.items().setItem(2, bag.copy());
        Recorder tm = new Recorder(reg);
        new TombstoneMenu(3, p.getInventory(), t.absolutePos(ts), true).setSynchronizer(tm);
        check(t, "the tombstone's window", tm.max());

        /* the roster row and the look the board, mail runs and letters send */
        int row = MailWire.size((b, x) -> HatcheryView.Row.CODEC.encode(b, x), HatcheryView.row(e, HatcheryView.WITH_YOU, Component.empty(), false, 0, false), reg);
        int look = MailWire.size((b, x) -> ByteBufCodecs.COMPOUND_TAG.encode(b, x), MailLook.of(s, e.save), reg);
        check(t, "a roster row", row);
        check(t, "a drekki's look (board, mail)", look);

        /* a carrier holding it: the item carries the drekki's id, the record stays on the server */
        ItemStack carrier = new ItemStack(DrekkiItems.LARGE_CARRIER.get());
        p.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, carrier);
        dev.frosthaven.ranchercompanion.ranch.Carriers.carry(p, d, carrier);
        int carried = stack(p.getMainHandItem(), reg);
        t.assertTrue(p.getMainHandItem().has(dev.frosthaven.ranchercompanion.item.DrekkiData.CARRIED.get()), "carried");
        check(t, "a full carrier", carried);

        t.setBlock(ts, net.minecraft.world.level.block.Blocks.AIR);
        MailKit.cleanUp(t, p);
        t.succeed();
    }

    static void check(GameTestHelper t, String what, int bytes) {
        RancherCompanion.LOG.info("[gear size] {}: {} B", what, bytes);
        t.assertTrue(bytes < HALF, what + ": " + bytes + " B");
    }

    /** encodes a payload as the network does (a codec's refusal throws) */
    static <T> void encodeForTest(net.minecraft.network.codec.StreamCodec<? super net.minecraft.network.RegistryFriendlyByteBuf, T> codec, T v, RegistryAccess reg) {
        var buf = new net.minecraft.network.RegistryFriendlyByteBuf(io.netty.buffer.Unpooled.buffer(), reg);
        try { codec.encode(buf, v); } finally { buf.release(); }
    }
}
