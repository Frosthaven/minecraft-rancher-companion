package dev.frosthaven.ranchercompanion.net;

import dev.frosthaven.ranchercompanion.RancherCompanion;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/**
 * The names of every player who has joined this world (the mail's name map, Mail.profile), sent when a mailbox window
 * opens: the To field's suggestions (0.11.2). Server to client, optional: an older game joins without it.
 */
public record PlayerNames(List<String> names) implements CustomPacketPayload {
    /** at most this many names in one packet */
    public static final int MAX = 4096;

    public static final Type<PlayerNames> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(RancherCompanion.ID, "player_names"));
    public static final StreamCodec<RegistryFriendlyByteBuf, PlayerNames> CODEC = StreamCodec.of((b, p) -> {
        int n = Math.min(p.names.size(), MAX);
        b.writeVarInt(n);
        for (int i = 0; i < n; i++) b.writeUtf(p.names.get(i), 16);
    }, b -> {
        int n = Math.min(b.readVarInt(), MAX);
        List<String> l = new ArrayList<>(n);
        for (int i = 0; i < n; i++) l.add(b.readUtf(16));
        return new PlayerNames(l);
    });

    @Override
    public Type<? extends CustomPacketPayload> type() { return TYPE; }
}
