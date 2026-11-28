package dev.frosthaven.ranchercompanion.net;

import dev.frosthaven.ranchercompanion.RancherCompanion;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentSerialization;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/**
 * The hatchery screen's picker (server to client, after each {@link HatcheryView}; spec, Checkout: the hatchery picker):
 * the places it lists (this hatchery first, the viewer's other hatcheries, No hatchery last when any drekki are there),
 * which one the screen shows, how many live at this hatchery (Transfer here stops at the cap) and whether the viewer
 * has a drekki out (Check in). A separate, optional packet, so a game a release ahead still joins an older server; an
 * older game never gets it and shows the screen as before.
 */
public record HatcherySites(BlockPos pos, List<Place> places, int shown, int hereCount, boolean anyOut) implements CustomPacketPayload {
    /** at: the hatchery, or null for No hatchery; here: the hatchery the screen is open at; mine: its name can be changed
     *  here (the viewer's own or unowned) */
    public record Place(GlobalPos at, Component name, boolean named, int count, boolean here, boolean mine) {
        public boolean none() { return at == null; }

        static final StreamCodec<RegistryFriendlyByteBuf, Place> CODEC = StreamCodec.of((b, p) -> {
            b.writeBoolean(p.at != null);
            if (p.at != null) GlobalPos.STREAM_CODEC.encode(b, p.at);
            ComponentSerialization.STREAM_CODEC.encode(b, p.name);
            b.writeBoolean(p.named); b.writeVarInt(p.count); b.writeBoolean(p.here); b.writeBoolean(p.mine);
        }, b -> new Place(b.readBoolean() ? GlobalPos.STREAM_CODEC.decode(b) : null, ComponentSerialization.STREAM_CODEC.decode(b),
            b.readBoolean(), b.readVarInt(), b.readBoolean(), b.readBoolean()));
    }

    public static final Type<HatcherySites> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(RancherCompanion.ID, "hatchery_sites"));
    public static final StreamCodec<RegistryFriendlyByteBuf, HatcherySites> CODEC = StreamCodec.of((b, v) -> {
        b.writeBlockPos(v.pos); Place.CODEC.apply(ByteBufCodecs.list()).encode(b, v.places);
        b.writeVarInt(v.shown); b.writeVarInt(v.hereCount); b.writeBoolean(v.anyOut);
    }, b -> new HatcherySites(b.readBlockPos(), Place.CODEC.apply(ByteBufCodecs.list()).decode(b), b.readVarInt(), b.readVarInt(), b.readBoolean()));

    public Place shownPlace() { return shown >= 0 && shown < places.size() ? places.get(shown) : null; }

    /** the screen shows another hatchery or No hatchery, not the one it is open at */
    public boolean remote() { Place p = shownPlace(); return p != null && !p.here(); }

    @Override
    public Type<? extends CustomPacketPayload> type() { return TYPE; }
}
