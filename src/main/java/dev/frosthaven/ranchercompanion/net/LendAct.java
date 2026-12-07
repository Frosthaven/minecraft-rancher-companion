package dev.frosthaven.ranchercompanion.net;

import dev.frosthaven.ranchercompanion.RancherCompanion;
import java.util.UUID;
import net.minecraft.core.UUIDUtil;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/**
 * The drekki screen's deals (client to server; spec, Owner decides how far access goes): LEND it to a player by name
 * (text; its owner only), or TAKE ownership of it (Owner rights). Sent from the open drekki screen of that drekki
 * (its entity UUID: the roster id is the server's alone). Optional: sent only to a server that has it.
 */
public record LendAct(UUID drekki, int op, String text) implements CustomPacketPayload {
    public static final int LEND = 0, TAKE = 1;

    public static final Type<LendAct> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(RancherCompanion.ID, "lend_act"));
    public static final StreamCodec<RegistryFriendlyByteBuf, LendAct> CODEC = StreamCodec.of((b, a) -> {
        UUIDUtil.STREAM_CODEC.encode(b, a.drekki); b.writeVarInt(a.op); b.writeUtf(a.text == null ? "" : a.text, 64);
    }, b -> new LendAct(UUIDUtil.STREAM_CODEC.decode(b), b.readVarInt(), b.readUtf(64)));

    @Override
    public Type<? extends CustomPacketPayload> type() { return TYPE; }
}
