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
 * The Drekki tab of a MineColonies hut (client to server; spec, MineColonies jobs): HIRE the drekki travelling with the
 * player (its entity id), DISMISS a hired one (its roster id), RECALL one to the hut. Optional: sent only to a server that has it.
 */
public record ColonyAct(BlockPos hut, int op, int entity, UUID id) implements CustomPacketPayload {
    public static final int HIRE = 0, DISMISS = 1, REFRESH = 2;
    /** RECALL (0.9.8): a hired drekki (its roster id) back to the hut at once, its job started over. The packet's fields
     *  are unchanged; a 0.9.7 server reads op 4, matches none of its ops and does nothing */
    public static final int RECALL = 4;
    public static final UUID NONE = new UUID(0, 0);

    public static final Type<ColonyAct> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(RancherCompanion.ID, "colony_act"));
    public static final StreamCodec<RegistryFriendlyByteBuf, ColonyAct> CODEC = StreamCodec.of((b, a) -> {
        b.writeBlockPos(a.hut); b.writeVarInt(a.op); b.writeVarInt(a.entity);
        UUIDUtil.STREAM_CODEC.encode(b, a.id == null ? NONE : a.id);
    }, b -> new ColonyAct(b.readBlockPos(), b.readVarInt(), b.readVarInt(), UUIDUtil.STREAM_CODEC.decode(b)));

    @Override
    public Type<? extends CustomPacketPayload> type() { return TYPE; }
}
