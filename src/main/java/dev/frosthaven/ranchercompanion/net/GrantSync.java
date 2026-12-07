package dev.frosthaven.ranchercompanion.net;

import dev.frosthaven.ranchercompanion.RancherCompanion;
import dev.frosthaven.ranchercompanion.ranch.Grant;
import java.util.List;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/**
 * A player's grants (server to client; spec, Permissions: Part 1): given, the players on their own list (the
 * permissions window); held, what other owners granted them (Access asks these to gray controls). Sent at login and
 * after every change to either side. Optional: only to a game that has it.
 */
public record GrantSync(List<Grant> given, List<Grant> held) implements CustomPacketPayload {
    public static final Type<GrantSync> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(RancherCompanion.ID, "grant_sync"));
    public static final StreamCodec<RegistryFriendlyByteBuf, GrantSync> CODEC = StreamCodec.composite(
        Grant.CODEC.apply(ByteBufCodecs.list()), GrantSync::given, Grant.CODEC.apply(ByteBufCodecs.list()), GrantSync::held, GrantSync::new);

    @Override
    public Type<? extends CustomPacketPayload> type() { return TYPE; }
}
