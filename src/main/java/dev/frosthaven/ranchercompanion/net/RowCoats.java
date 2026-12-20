package dev.frosthaven.ranchercompanion.net;

import dev.frosthaven.ranchercompanion.RancherCompanion;
import dev.frosthaven.ranchercompanion.ranch.Ranch;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import net.minecraft.core.UUIDUtil;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * Each listed drekki's coat (its Lineage index), for the Coat sort icon on the MineColonies windows' drekki lists (a hut's
 * Drekki tab, the town hall's Drekki view, the Stable tab; Shane, 2026-12-20). Server to client, sent beside those lists'
 * own data, which stay as 0.11.17 reads them. Optional: a game without it neither gets nor misses it (its Coat key then
 * sorts by name alone).
 */
public record RowCoats(List<Row> rows) implements CustomPacketPayload {
    public record Row(UUID id, int line) {
        static final StreamCodec<RegistryFriendlyByteBuf, Row> CODEC = StreamCodec.of((b, r) -> { UUIDUtil.STREAM_CODEC.encode(b, r.id); b.writeVarInt(r.line); },
            b -> new Row(UUIDUtil.STREAM_CODEC.decode(b), b.readVarInt()));
    }

    public static final Type<RowCoats> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(RancherCompanion.ID, "row_coats"));
    public static final StreamCodec<RegistryFriendlyByteBuf, RowCoats> CODEC = Row.CODEC.apply(ByteBufCodecs.list(256)).map(RowCoats::new, RowCoats::rows);

    /** these drekki's coats to a game that takes it; false when it does not (nothing sent) */
    public static boolean send(ServerPlayer p, List<UUID> ids) {
        if (!Ranch.takes(p, TYPE)) return false;
        List<Row> out = new ArrayList<>();
        var roster = Ranch.roster(p.server);
        for (UUID id : ids) {
            if (out.size() >= 256) break;
            var e = roster.get(id);
            if (e != null) out.add(new Row(id, e.save.getInt("Line")));
        }
        PacketDistributor.sendToPlayer(p, new RowCoats(out));
        return true;
    }

    @Override
    public Type<? extends CustomPacketPayload> type() { return TYPE; }
}
