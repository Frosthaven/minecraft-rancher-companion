package dev.frosthaven.ranchercompanion.net;

import dev.frosthaven.ranchercompanion.RancherCompanion;
import java.util.List;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.UUIDUtil;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentSerialization;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;

/**
 * What the mail window shows (server to client; spec, Mail), sent when it opens and after every change to its list owner's
 * mail, to every window open on that list: whose list it is, the courier (its name and look, here or away, its Speed rank),
 * why the viewer may not hire, dismiss or send (empty: they may), how full the Inbox is, the letters of the three views, and
 * the last recipient name the viewer looked up with its state (MailSyncs.LOOK_*).
 * Optional.
 */
public record MailSync(BlockPos pos, String owner, int courierState, Component courierName, CompoundTag courierLook, int courierSpeed,
                       Component hireWhy, Component dismissWhy, Component sendWhy, int held, List<Mail> letters, String lookName, int lookState) implements CustomPacketPayload {
    /** the courier: none hired, at the mailbox, away on a trip */
    public static final int NONE = 0, HOME = 1, AWAY = 2;

    /** one letter: which views show it (INBOX, SENT, QUEST bits), its names and text (lore: its sender and letter ids,
     *  text from lang), its three stacks, its state, the seconds until it arrives (in flight), and the courier that carried it */
    public record Mail(UUID id, int views, String from, String to, String text, String lore, String loreLetter, List<ItemStack> items,
                       int flags, int secondsLeft, CompoundTag courier) {
        public static final int INBOX = 1, SENT = 2, QUEST = 4;
        public static final int OPENED = 1, RETURNED = 2, ARCHIVED = 4, IN_FLIGHT = 8, LORE = 16;
        public boolean has(int f) { return (flags & f) != 0; }
        public boolean in(int view) { return (views & view) != 0; }
        public boolean hasItems() { for (ItemStack s : items) if (!s.isEmpty()) return true; return false; }

        static final StreamCodec<RegistryFriendlyByteBuf, Mail> CODEC = StreamCodec.of((b, m) -> {
            UUIDUtil.STREAM_CODEC.encode(b, m.id); b.writeVarInt(m.views); b.writeUtf(m.from, 64); b.writeUtf(m.to, 64); b.writeUtf(m.text, 2048);
            b.writeUtf(m.lore, 64); b.writeUtf(m.loreLetter, 64);
            ItemStack.OPTIONAL_LIST_STREAM_CODEC.encode(b, m.items);
            b.writeVarInt(m.flags); b.writeVarInt(m.secondsLeft); ByteBufCodecs.COMPOUND_TAG.encode(b, m.courier);
        }, b -> new Mail(UUIDUtil.STREAM_CODEC.decode(b), b.readVarInt(), b.readUtf(64), b.readUtf(64), b.readUtf(2048), b.readUtf(64), b.readUtf(64),
            ItemStack.OPTIONAL_LIST_STREAM_CODEC.decode(b), b.readVarInt(), b.readVarInt(), ByteBufCodecs.COMPOUND_TAG.decode(b)));
    }

    public static final Type<MailSync> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(RancherCompanion.ID, "mail_sync"));
    public static final StreamCodec<RegistryFriendlyByteBuf, MailSync> CODEC = StreamCodec.of((b, v) -> {
        b.writeBlockPos(v.pos); b.writeUtf(v.owner, 64); b.writeVarInt(v.courierState); ComponentSerialization.STREAM_CODEC.encode(b, v.courierName);
        ByteBufCodecs.COMPOUND_TAG.encode(b, v.courierLook); b.writeVarInt(v.courierSpeed);
        ComponentSerialization.STREAM_CODEC.encode(b, v.hireWhy); ComponentSerialization.STREAM_CODEC.encode(b, v.dismissWhy); ComponentSerialization.STREAM_CODEC.encode(b, v.sendWhy);
        b.writeVarInt(v.held); Mail.CODEC.apply(ByteBufCodecs.list(1024)).encode(b, v.letters); b.writeUtf(v.lookName, 16); b.writeVarInt(v.lookState);
    }, b -> new MailSync(b.readBlockPos(), b.readUtf(64), b.readVarInt(), ComponentSerialization.STREAM_CODEC.decode(b), ByteBufCodecs.COMPOUND_TAG.decode(b), b.readVarInt(),
        ComponentSerialization.STREAM_CODEC.decode(b), ComponentSerialization.STREAM_CODEC.decode(b), ComponentSerialization.STREAM_CODEC.decode(b),
        b.readVarInt(), Mail.CODEC.apply(ByteBufCodecs.list(1024)).decode(b), b.readUtf(16), b.readVarInt()));

    @Override
    public Type<? extends CustomPacketPayload> type() { return TYPE; }
}
