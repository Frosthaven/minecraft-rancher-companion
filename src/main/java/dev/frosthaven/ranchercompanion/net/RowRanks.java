package dev.frosthaven.ranchercompanion.net;

import dev.frosthaven.ranchercompanion.RancherCompanion;
import dev.frosthaven.ranchercompanion.life.Ranks;
import dev.frosthaven.ranchercompanion.ranch.Ranch;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.UUIDUtil;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * The stat ranks of each drekki on a hatchery screen's roster (server to client; spec, Drekki stats, 0.11.0), packed as
 * Ranks.pack. Sent with every hatchery view; optional, so a game without it neither gets nor misses it (its roster and
 * pairing tab show no letters), and HatcheryView's rows stay as 0.10.1 reads them.
 */
public record RowRanks(BlockPos pos, List<Row> rows) implements CustomPacketPayload {
    public record Row(UUID id, int ranks) {
        static final StreamCodec<RegistryFriendlyByteBuf, Row> CODEC = StreamCodec.of((b, p) -> { UUIDUtil.STREAM_CODEC.encode(b, p.id); b.writeVarInt(p.ranks); },
            b -> new Row(UUIDUtil.STREAM_CODEC.decode(b), b.readVarInt()));
    }

    public static final Type<RowRanks> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(RancherCompanion.ID, "row_ranks"));
    public static final StreamCodec<RegistryFriendlyByteBuf, RowRanks> CODEC = StreamCodec.of((b, v) -> { b.writeBlockPos(v.pos); Row.CODEC.apply(ByteBufCodecs.list(256)).encode(b, v.rows); },
        b -> new RowRanks(b.readBlockPos(), Row.CODEC.apply(ByteBufCodecs.list(256)).decode(b)));

    /** a row's ranks, or null when none were sent for it */
    public int[] of(UUID id) { for (Row r : rows) if (r.id.equals(id)) return Ranks.unpack(r.ranks & 0x7FFF); return null; }

    /** a row's drekki carries rare blood (bit 15 of its packed ranks) */
    public boolean blood(UUID id) { for (Row r : rows) if (r.id.equals(id)) return (r.ranks & 1 << 15) != 0; return false; }

    /** the shown rows' ranks to a game that takes it */
    public static void send(ServerPlayer p, BlockPos pos, List<HatcheryView.Row> shown) {
        if (!Ranch.takes(p, TYPE)) return;
        List<Row> out = new ArrayList<>();
        var roster = Ranch.roster(p.server);
        for (var row : shown) {
            if (out.size() >= 256) break;
            var e = roster.get(row.id());
            int[] r = e == null ? null : Ranks.valid(e.save.getCompound("Life").getIntArray("ranks"));
            if (r != null) out.add(new Row(row.id(), Ranks.pack(r) | (e.save.getCompound("Life").getBoolean("rareBlood") ? 1 << 15 : 0)));
        }
        PacketDistributor.sendToPlayer(p, new RowRanks(pos, out));
    }

    @Override
    public Type<? extends CustomPacketPayload> type() { return TYPE; }
}
