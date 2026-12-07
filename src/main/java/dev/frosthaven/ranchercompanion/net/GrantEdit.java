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
 * The permissions window's edits (client to server; spec, Permissions: Part 1), from the hatchery screen open at pos:
 * ADD a player by name (text), SCOPE a player (value: Grant.ALL, THIS, NONE; This is the hatchery at pos), GROUPS a
 * player's ticks (value: Access.Group bits), MODE the hatchery's permission mode (value: AccessModes id), TIER what one
 * tier gets in the current follow mode (value: tier * 256 + Access.Group bits). The hatchery owner edits all; a member
 * of a shared hatchery (drekki of their own there) edits their own list (ADD, SCOPE, GROUPS; This hatchery = this one).
 * Optional: sent only to a server that has it.
 */
public record GrantEdit(BlockPos pos, int op, UUID player, String text, int value) implements CustomPacketPayload {
    public static final int ADD = 0, SCOPE = 1, GROUPS = 2, MODE = 3, TIER = 4;
    public static final UUID NONE = new UUID(0, 0);

    public static final Type<GrantEdit> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(RancherCompanion.ID, "grant_edit"));
    public static final StreamCodec<RegistryFriendlyByteBuf, GrantEdit> CODEC = StreamCodec.of((b, e) -> {
        b.writeBlockPos(e.pos); b.writeVarInt(e.op); UUIDUtil.STREAM_CODEC.encode(b, e.player == null ? NONE : e.player);
        b.writeUtf(e.text == null ? "" : e.text, 64); b.writeVarInt(e.value);
    }, b -> new GrantEdit(b.readBlockPos(), b.readVarInt(), UUIDUtil.STREAM_CODEC.decode(b), b.readUtf(64), b.readVarInt()));

    @Override
    public Type<? extends CustomPacketPayload> type() { return TYPE; }
}
