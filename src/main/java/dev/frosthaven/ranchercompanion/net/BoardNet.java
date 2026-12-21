package dev.frosthaven.ranchercompanion.net;

import dev.frosthaven.ranchercompanion.RancherCompanion;
import java.util.List;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.UUIDUtil;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/** The Drekki Adventure Board's packets (spec, "Drekki Adventure Board": networking). Both optional. */
public final class BoardNet {
    private BoardNet() {}

    /**
     * Server to client: a board's window, opened or refreshed. data is BoardData.save; read it with
     * BoardData.load(data, registries). open: true when the window should open (a click), false for a refresh of an open one.
     */
    public record BoardView(BlockPos pos, boolean open, CompoundTag data) implements CustomPacketPayload {
        public static final Type<BoardView> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(RancherCompanion.ID, "board_view"));
        public static final StreamCodec<RegistryFriendlyByteBuf, BoardView> CODEC = StreamCodec.of((b, v) -> {
            b.writeBlockPos(v.pos); b.writeBoolean(v.open); ByteBufCodecs.COMPOUND_TAG.encode(b, v.data);
        }, b -> new BoardView(b.readBlockPos(), b.readBoolean(), ByteBufCodecs.COMPOUND_TAG.decode(b)));
        @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }
    }

    /**
     * Client to server: an action at a board (any part's position). REFRESH: send the view again. SEND: quest slot, the
     * chosen route's index (checked on the server: one the quest does not have is refused) and the party's drekki ids (1 to 4). LINK: the board's hatchery to link (its owner only). RECALL: a party (by id) comes home
     * now and its quest ends. CLOSE: the window closed (no more refreshes).
     */
    public record BoardAct(BlockPos pos, int action, int slot, int route, List<UUID> ids, GlobalPos link) implements CustomPacketPayload {
        public static final int REFRESH = 0, SEND = 1, LINK = 2, RECALL = 3, CLOSE = 4;
        public static final Type<BoardAct> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(RancherCompanion.ID, "board_act"));
        public static final StreamCodec<RegistryFriendlyByteBuf, BoardAct> CODEC = StreamCodec.of((b, a) -> {
            b.writeBlockPos(a.pos); b.writeVarInt(a.action); b.writeVarInt(a.slot); b.writeVarInt(a.route); UUIDUtil.STREAM_CODEC.apply(ByteBufCodecs.list(8)).encode(b, a.ids);
            b.writeBoolean(a.link != null); if (a.link != null) GlobalPos.STREAM_CODEC.encode(b, a.link);
        }, b -> new BoardAct(b.readBlockPos(), b.readVarInt(), b.readVarInt(), b.readVarInt(), UUIDUtil.STREAM_CODEC.apply(ByteBufCodecs.list(8)).decode(b),
            b.readBoolean() ? GlobalPos.STREAM_CODEC.decode(b) : null));
        @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }

        public static BoardAct of(BlockPos pos, int action) { return new BoardAct(pos, action, 0, 0, List.of(), null); }
    }
}
