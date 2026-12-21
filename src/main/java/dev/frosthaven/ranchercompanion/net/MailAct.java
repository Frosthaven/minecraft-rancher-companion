package dev.frosthaven.ranchercompanion.net;

import dev.frosthaven.ranchercompanion.RancherCompanion;
import dev.frosthaven.ranchercompanion.mail.MailRules;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.UUIDUtil;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/**
 * A mailbox window's action (client to server; spec, Mail), from the mail window open at pos: OPEN a letter, TAKE one of
 * its attachments (value: the slot), SEND (name: the recipient, text: the letter; the items are the window's compose
 * slots), RECALL, DELETE (value 0 the Inbox's copy, 1 the Sent view's), ARCHIVE lore mail, HIRE the drekki out with the
 * owner, DISMISS the courier, LOOKUP a recipient's name (the To field's hover), READ a letter's whole contents (0.13.2,
 * MailLetter; sent only to a server with that channel, NONE for no letter; an older server ignores the op). The server checks everything again: the open window at that mailbox, its reach, the Mail
 * group, and that the letter is in the window's list. Optional.
 */
public record MailAct(BlockPos pos, int op, UUID letter, int value, String name, String text) implements CustomPacketPayload {
    public static final int OPEN = 0, TAKE = 1, SEND = 2, RECALL = 3, DELETE = 4, ARCHIVE = 5, HIRE = 6, DISMISS = 7, LOOKUP = 8, READ = 9;
    public static final UUID NONE = new UUID(0, 0);

    public static final Type<MailAct> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(RancherCompanion.ID, "mail_act"));
    public static final StreamCodec<RegistryFriendlyByteBuf, MailAct> CODEC = StreamCodec.of((b, a) -> {
        b.writeBlockPos(a.pos); b.writeVarInt(a.op); UUIDUtil.STREAM_CODEC.encode(b, a.letter == null ? NONE : a.letter); b.writeVarInt(a.value);
        b.writeUtf(a.name == null ? "" : a.name, 16); b.writeUtf(a.text == null ? "" : a.text, MailRules.TEXT_MAX * 4);
    }, b -> new MailAct(b.readBlockPos(), b.readVarInt(), UUIDUtil.STREAM_CODEC.decode(b), b.readVarInt(), b.readUtf(16), b.readUtf(MailRules.TEXT_MAX * 4)));

    public static MailAct of(BlockPos pos, int op, UUID letter, int value) { return new MailAct(pos, op, letter, value, "", ""); }

    @Override
    public Type<? extends CustomPacketPayload> type() { return TYPE; }
}
