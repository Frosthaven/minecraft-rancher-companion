package dev.frosthaven.ranchercompanion.ranch;

import java.util.UUID;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.UUIDUtil;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentSerialization;
import net.minecraft.network.codec.StreamCodec;

/**
 * One player's grant from one owner (spec, Permissions: Part 1): a scope and the action groups it allows. The scope is
 * All my hatcheries (every hatchery of the owner), This hatchery (the one it was set at) or No hatchery (the owner's
 * drekki with no home). On the network it is a row of the permissions window or of the viewer's held grants: who is the
 * other player (the guest for the owner, the owner for the guest) with their name, and the This hatchery's name.
 */
public final class Grant {
    public static final int ALL = 0, THIS = 1, NONE = 2;

    public final UUID who;
    public String name;
    public int scope;
    /** THIS: the hatchery it covers; null otherwise */
    public GlobalPos hatchery;
    /** Access.Group bits */
    public int groups;
    /** THIS: the hatchery's name as players read it (sent only, never saved) */
    public Component hatcheryName = Component.empty();

    public Grant(UUID who, String name, int scope, GlobalPos hatchery, int groups) {
        this.who = who; this.name = name == null ? "?" : name; this.scope = scope; this.hatchery = scope == THIS ? hatchery : null; this.groups = groups;
    }

    /** the place it covers: a hatchery (All, or This at that hatchery) or No hatchery (null) */
    public boolean covers(GlobalPos place) {
        return switch (scope) {
            case ALL -> place != null;
            case THIS -> place != null && place.equals(hatchery);
            default -> place == null;
        };
    }

    public boolean allows(GlobalPos place, Access.Group g) { return covers(place) && (groups & g.bit) != 0; }

    /** the next scope of the window's scope button: All, This (here), No hatchery, then All again */
    public static int next(int scope) { return (scope + 1) % 3; }

    public static final StreamCodec<RegistryFriendlyByteBuf, Grant> CODEC = StreamCodec.of((b, g) -> {
        UUIDUtil.STREAM_CODEC.encode(b, g.who); b.writeUtf(g.name, 64); b.writeVarInt(g.scope); b.writeVarInt(g.groups);
        b.writeBoolean(g.hatchery != null);
        if (g.hatchery != null) GlobalPos.STREAM_CODEC.encode(b, g.hatchery);
        ComponentSerialization.STREAM_CODEC.encode(b, g.hatcheryName);
    }, b -> {
        UUID who = UUIDUtil.STREAM_CODEC.decode(b);
        String name = b.readUtf(64);
        int scope = b.readVarInt(), groups = b.readVarInt();
        GlobalPos at = b.readBoolean() ? GlobalPos.STREAM_CODEC.decode(b) : null;
        Grant g = new Grant(who, name, scope, at, groups);
        g.hatchery = at;
        g.hatcheryName = ComponentSerialization.STREAM_CODEC.decode(b);
        return g;
    });
}
