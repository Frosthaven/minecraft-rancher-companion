package dev.frosthaven.ranchercompanion.net;

import dev.frosthaven.ranchercompanion.RancherCompanion;
import dev.frosthaven.ranchercompanion.mail.MailRules;
import dev.frosthaven.ranchercompanion.mail.MailWire;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import net.minecraft.core.NonNullList;
import net.minecraft.core.UUIDUtil;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;

/**
 * The mail window's list (server to client, 0.13.2; spec, Mail): MailSync's header (its letters list empty) and one light
 * row per letter: who, its state, its slot count, how many slots hold a stack, and the first MailWire.ICONS of them as
 * icons (MailWire.icon: never a book's pages or a box's contents). Its text, courier and whole stacks come only when the
 * letter is opened (MailLetter). At most MailWire.LIST_MAX bytes with every view full. Optional: a game without this
 * channel gets MailSync (MailSyncs.legacy).
 */
public record MailList(MailSync head, List<Row> rows) implements CustomPacketPayload {

    /** a slot and its stack: an icon in a row, a whole stack in an opened letter */
    public record Icon(int slot, ItemStack stack) {
        public static final StreamCodec<RegistryFriendlyByteBuf, Icon> CODEC = StreamCodec.of((b, i) -> { b.writeVarInt(i.slot); ItemStack.OPTIONAL_STREAM_CODEC.encode(b, i.stack); },
            b -> new Icon(b.readVarInt(), ItemStack.OPTIONAL_STREAM_CODEC.decode(b)));
    }

    /** one letter of the list (MailSync.Mail's views and flags) */
    public record Row(UUID id, int views, String from, String to, String lore, int flags, int secondsLeft, int slots, int stacks, List<Icon> icons) {
        static final StreamCodec<RegistryFriendlyByteBuf, Row> CODEC = StreamCodec.of((b, r) -> {
            UUIDUtil.STREAM_CODEC.encode(b, r.id); b.writeVarInt(r.views);
            b.writeUtf(MailRules.clip(r.from, MailWire.NAME_CHARS), MailWire.NAME_CHARS); b.writeUtf(MailRules.clip(r.to, MailWire.NAME_CHARS), MailWire.NAME_CHARS);
            b.writeUtf(MailRules.clip(r.lore, MailWire.LORE_CHARS), MailWire.LORE_CHARS);
            b.writeVarInt(r.flags); b.writeVarInt(r.secondsLeft); b.writeVarInt(r.slots); b.writeVarInt(r.stacks);
            Icon.CODEC.apply(ByteBufCodecs.list(MailWire.ICONS)).encode(b, r.icons.size() <= MailWire.ICONS ? r.icons : r.icons.subList(0, MailWire.ICONS));
        }, b -> new Row(UUIDUtil.STREAM_CODEC.decode(b), b.readVarInt(), b.readUtf(MailWire.NAME_CHARS), b.readUtf(MailWire.NAME_CHARS), b.readUtf(MailWire.LORE_CHARS),
            b.readVarInt(), b.readVarInt(), b.readVarInt(), b.readVarInt(), Icon.CODEC.apply(ByteBufCodecs.list(MailWire.ICONS)).decode(b)));
    }

    public static final Type<MailList> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(RancherCompanion.ID, "mail_list"));
    public static final StreamCodec<RegistryFriendlyByteBuf, MailList> CODEC = StreamCodec.of((b, v) -> {
        MailSync.CODEC.encode(b, v.head);
        Row.CODEC.apply(ByteBufCodecs.list(3 * MailRules.SYNC_PER_VIEW)).encode(b, v.rows);
    }, b -> new MailList(MailSync.CODEC.decode(b), Row.CODEC.apply(ByteBufCodecs.list(3 * MailRules.SYNC_PER_VIEW)).decode(b)));

    /** the window's model: the rows as letters, the opened one (detail, may be null) whole or as far as its parts came */
    public MailSync model(MailLetter.Detail detail) {
        List<MailSync.Mail> out = new ArrayList<>();
        for (Row r : rows) out.add(mail(r, detail != null && detail.id().equals(r.id) ? detail : null));
        MailSync h = head;
        return new MailSync(h.pos(), h.owner(), h.courierState(), h.courierName(), h.courierLook(), h.courierSpeed(), h.hireWhy(), h.dismissWhy(), h.sendWhy(),
            h.held(), out, h.lookName(), h.lookState());
    }

    /** a row as a letter: its icons in their slots until its detail came */
    static MailSync.Mail mail(Row r, MailLetter.Detail d) {
        List<ItemStack> items;
        if (d != null) items = d.items();
        else {
            NonNullList<ItemStack> it = NonNullList.withSize(MailRules.slots(r.slots), ItemStack.EMPTY);
            for (Icon i : r.icons) if (i.slot() >= 0 && i.slot() < it.size()) it.set(i.slot(), i.stack());
            items = it;
        }
        return new MailSync.Mail(r.id, r.views, r.from, r.to, d == null ? "" : d.text(), r.lore, d == null ? "" : d.loreLetter(), items, r.flags, r.secondsLeft,
            d == null ? new CompoundTag() : d.courier(), r.stacks, d != null && d.whole());
    }

    @Override
    public Type<? extends CustomPacketPayload> type() { return TYPE; }
}
