package dev.frosthaven.ranchercompanion.net;

import dev.frosthaven.ranchercompanion.RancherCompanion;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/**
 * Display facts for the adventure board's key hints (spec, "Drekki Adventure Board": client facts): the player's guild
 * membership, and the boards near them that refuse them (each board's main part). Server to client, optional, sent at
 * login and when either changes (BoardFacts). The server stays the authority.
 */
public record AdventureFacts(boolean member, List<BlockPos> refused) implements CustomPacketPayload {
    /** the refused boards a packet carries at most (the codec's cap; BoardFacts keeps the nearest) */
    public static final int MAX_REFUSED = 256;
    public static final Type<AdventureFacts> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(RancherCompanion.ID, "adventure_facts"));
    public static final StreamCodec<RegistryFriendlyByteBuf, AdventureFacts> CODEC = StreamCodec.composite(
        ByteBufCodecs.BOOL, AdventureFacts::member, BlockPos.STREAM_CODEC.apply(ByteBufCodecs.list(MAX_REFUSED)), AdventureFacts::refused, AdventureFacts::new);

    @Override
    public Type<? extends CustomPacketPayload> type() { return TYPE; }
}
