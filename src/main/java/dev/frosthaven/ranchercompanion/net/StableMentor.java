package dev.frosthaven.ranchercompanion.net;

import dev.frosthaven.ranchercompanion.RancherCompanion;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentSerialization;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/**
 * The mentor panel at a Drekki Stable (0.11.2): the place the hatchery screen at pos shows is a stable, whose mentor is its
 * rancher colonist; name is that rancher's (empty: no rancher at work, no mentor). Sent with every hatchery view (stable
 * false elsewhere). Server to client, optional: an older game shows the plain panel.
 */
public record StableMentor(BlockPos pos, boolean stable, Component name) implements CustomPacketPayload {
    public static final Type<StableMentor> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(RancherCompanion.ID, "stable_mentor"));
    public static final StreamCodec<RegistryFriendlyByteBuf, StableMentor> CODEC = StreamCodec.of((b, m) -> {
        b.writeBlockPos(m.pos); b.writeBoolean(m.stable); ComponentSerialization.STREAM_CODEC.encode(b, m.name);
    }, b -> new StableMentor(b.readBlockPos(), b.readBoolean(), ComponentSerialization.STREAM_CODEC.decode(b)));

    @Override
    public Type<? extends CustomPacketPayload> type() { return TYPE; }
}
