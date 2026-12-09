package dev.frosthaven.ranchercompanion.net;

import dev.frosthaven.ranchercompanion.RancherCompanion;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/**
 * The receiving player's own unread state (spec, "Every mailbox is everyone's"): the client raises the flag and shows the
 * envelope over every mailbox while it is true. Sent to each player alone, at login and on every change of their mail.
 * Server to client, optional (0.11.2): an older game joins without it and draws the block state's flag.
 */
public record MailFlag(boolean unread) implements CustomPacketPayload {
    public static final Type<MailFlag> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(RancherCompanion.ID, "mail_flag"));
    public static final StreamCodec<RegistryFriendlyByteBuf, MailFlag> CODEC = StreamCodec.of((b, m) -> b.writeBoolean(m.unread), b -> new MailFlag(b.readBoolean()));

    @Override
    public Type<? extends CustomPacketPayload> type() { return TYPE; }
}
