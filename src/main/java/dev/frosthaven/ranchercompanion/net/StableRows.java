package dev.frosthaven.ranchercompanion.net;

import dev.frosthaven.ranchercompanion.RancherCompanion;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentSerialization;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/**
 * A Drekki Stable's Stable tab: the asking player's own drekki there and where each is (server to client, to that
 * player only), asked for by the hut's position (client to server). The building view every colony member gets carries
 * only the count (Phase 3 review, finding 6). Optional both ways.
 */
public record StableRows(BlockPos hut, List<Row> rows) implements CustomPacketPayload {
    public record Row(Component name, Component where) {}

    public static final Type<StableRows> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(RancherCompanion.ID, "stable_rows"));
    public static final StreamCodec<RegistryFriendlyByteBuf, StableRows> CODEC = StreamCodec.of((b, r) -> {
        b.writeBlockPos(r.hut);
        b.writeVarInt(r.rows.size());
        for (Row w : r.rows) { ComponentSerialization.TRUSTED_STREAM_CODEC.encode(b, w.name); ComponentSerialization.TRUSTED_STREAM_CODEC.encode(b, w.where); }
    }, b -> {
        BlockPos hut = b.readBlockPos();
        List<Row> rows = new ArrayList<>();
        for (int i = b.readVarInt(); i > 0; i--) rows.add(new Row(ComponentSerialization.TRUSTED_STREAM_CODEC.decode(b), ComponentSerialization.TRUSTED_STREAM_CODEC.decode(b)));
        return new StableRows(hut, rows);
    });

    @Override
    public Type<? extends CustomPacketPayload> type() { return TYPE; }

    /** the tab's ask: the viewer's rows at the stable whose hut stands here */
    public record Ask(BlockPos hut) implements CustomPacketPayload {
        public static final Type<Ask> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(RancherCompanion.ID, "stable_rows_ask"));
        public static final StreamCodec<RegistryFriendlyByteBuf, Ask> CODEC = StreamCodec.of((b, a) -> b.writeBlockPos(a.hut), b -> new Ask(b.readBlockPos()));
        @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }
    }
}
