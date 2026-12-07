package dev.frosthaven.ranchercompanion.net;

import dev.frosthaven.ranchercompanion.RancherCompanion;
import dev.frosthaven.ranchercompanion.life.DietPick;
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
 * The diet pick of each pup on a hatchery screen's roster (server to client; spec, Pup diet pick): 0 Random, else Diet
 * index + 1. Sent with every hatchery view; optional, so a game without it neither gets nor misses it (its roster shows
 * no mark).
 */
public record PupDiets(BlockPos pos, List<Pick> picks) implements CustomPacketPayload {
    public record Pick(UUID id, int pick) {
        static final StreamCodec<RegistryFriendlyByteBuf, Pick> CODEC = StreamCodec.of((b, p) -> { UUIDUtil.STREAM_CODEC.encode(b, p.id); b.writeVarInt(p.pick); },
            b -> new Pick(UUIDUtil.STREAM_CODEC.decode(b), DietPick.valid(b.readVarInt())));
    }

    public static final Type<PupDiets> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(RancherCompanion.ID, "pup_diets"));
    public static final StreamCodec<RegistryFriendlyByteBuf, PupDiets> CODEC = StreamCodec.of((b, v) -> { b.writeBlockPos(v.pos); Pick.CODEC.apply(ByteBufCodecs.list(256)).encode(b, v.picks); },
        b -> new PupDiets(b.readBlockPos(), Pick.CODEC.apply(ByteBufCodecs.list(256)).decode(b)));

    /** the pick of a pup's row (-1: not a pup, or not sent) */
    public int of(UUID id) { for (Pick p : picks) if (p.id.equals(id)) return p.pick; return -1; }

    /** the shown rows' pups to a game that takes it */
    public static void send(ServerPlayer p, BlockPos pos, List<HatcheryView.Row> shown) {
        if (!Ranch.takes(p, TYPE)) return;
        List<Pick> out = new ArrayList<>();
        var roster = Ranch.roster(p.server);
        for (var row : shown) {
            if (row.stage() != 1 || out.size() >= 256) continue;
            var e = roster.get(row.id());
            if (e != null) out.add(new Pick(row.id(), DietPick.ofSave(e.save)));
        }
        PacketDistributor.sendToPlayer(p, new PupDiets(pos, out));
    }

    @Override
    public Type<? extends CustomPacketPayload> type() { return TYPE; }
}
