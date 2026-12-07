package dev.frosthaven.ranchercompanion.net;

import dev.frosthaven.ranchercompanion.RancherCompanion;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/**
 * A hatchery's permission mode for its screen (server to client; spec, Permission modes per hatchery): the mode now
 * (ranch/AccessModes), whether it is fixed (a Drekki Stable), the modes offered there (bits, 1 << mode; only the owner
 * gets more than Manual) and the viewer's groups there (Access.Group bits), which the screen grays by in a follow mode
 * (the client's held grants cannot answer for a colony or a claim), what each tier gets in the current follow mode
 * (AccessModes.tiers; the tier editor), and whether the viewer keeps drekki of their own here (a member: the window
 * shows their own list). Sent with every hatchery view. Optional.
 */
public record HatcheryModes(BlockPos pos, int mode, boolean fixed, int offered, int groups, int[] tiers, boolean member) implements CustomPacketPayload {
    public static final Type<HatcheryModes> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(RancherCompanion.ID, "hatchery_modes"));
    public static final StreamCodec<RegistryFriendlyByteBuf, HatcheryModes> CODEC = StreamCodec.of((b, v) -> {
        b.writeBlockPos(v.pos); b.writeVarInt(v.mode); b.writeBoolean(v.fixed); b.writeVarInt(v.offered); b.writeVarInt(v.groups);
        b.writeVarIntArray(v.tiers); b.writeBoolean(v.member);
    }, b -> new HatcheryModes(b.readBlockPos(), b.readVarInt(), b.readBoolean(), b.readVarInt(), b.readVarInt(), b.readVarIntArray(8), b.readBoolean()));

    @Override
    public Type<? extends CustomPacketPayload> type() { return TYPE; }
}
