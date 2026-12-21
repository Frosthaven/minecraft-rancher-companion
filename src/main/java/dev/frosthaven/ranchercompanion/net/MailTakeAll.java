package dev.frosthaven.ranchercompanion.net;

import dev.frosthaven.ranchercompanion.RancherCompanion;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.UUIDUtil;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/**
 * Take every attachment of a letter (client to server, 0.13.1; a shift-click on one of its cells), from the mail window
 * open at pos; the server checks it as MailAct's TAKE. Optional: a game that has it also gets the six compose slots of
 * 0.13.1 (MailMenu.open asks for this channel), so a game a release apart keeps the three of 0.13.0 both ways.
 */
public record MailTakeAll(BlockPos pos, UUID letter) implements CustomPacketPayload {
    public static final Type<MailTakeAll> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(RancherCompanion.ID, "mail_take_all"));
    public static final StreamCodec<RegistryFriendlyByteBuf, MailTakeAll> CODEC = StreamCodec.of((b, a) -> { b.writeBlockPos(a.pos); UUIDUtil.STREAM_CODEC.encode(b, a.letter); },
        b -> new MailTakeAll(b.readBlockPos(), UUIDUtil.STREAM_CODEC.decode(b)));

    @Override
    public Type<? extends CustomPacketPayload> type() { return TYPE; }
}
