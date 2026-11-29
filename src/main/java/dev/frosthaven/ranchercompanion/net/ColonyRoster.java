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
 * A MineColonies colony's hired drekki for its town hall's Drekki list (spec, MineColonies jobs: Town hall): Ask (client
 * to server, the colony's id) and the answer (server to client, A to Z by name). Optional both ways.
 */
public record ColonyRoster(String colony, List<Row> rows) implements CustomPacketPayload {
    public record Row(Component name, String owner, int role, String hut, BlockPos at, String status) {}

    public static final Type<ColonyRoster> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(RancherCompanion.ID, "colony_roster"));
    public static final StreamCodec<RegistryFriendlyByteBuf, ColonyRoster> CODEC = StreamCodec.of((b, r) -> {
        b.writeUtf(r.colony, 128);
        b.writeVarInt(r.rows.size());
        for (Row w : r.rows) {
            ComponentSerialization.TRUSTED_STREAM_CODEC.encode(b, w.name);
            b.writeUtf(w.owner, 64); b.writeVarInt(w.role); b.writeUtf(w.hut, 64); b.writeBlockPos(w.at); b.writeUtf(w.status, 128);
        }
    }, b -> {
        String colony = b.readUtf(128);
        List<Row> rows = new ArrayList<>();
        for (int i = b.readVarInt(); i > 0; i--)
            rows.add(new Row(ComponentSerialization.TRUSTED_STREAM_CODEC.decode(b), b.readUtf(64), b.readVarInt(), b.readUtf(64), b.readBlockPos(), b.readUtf(128)));
        return new ColonyRoster(colony, rows);
    });

    @Override
    public Type<? extends CustomPacketPayload> type() { return TYPE; }

    /** the town hall's ask: this colony's list */
    public record Ask(int colony) implements CustomPacketPayload {
        public static final Type<Ask> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(RancherCompanion.ID, "colony_roster_ask"));
        public static final StreamCodec<RegistryFriendlyByteBuf, Ask> CODEC = StreamCodec.of((b, a) -> b.writeVarInt(a.colony), b -> new Ask(b.readVarInt()));
        @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }
    }
}
