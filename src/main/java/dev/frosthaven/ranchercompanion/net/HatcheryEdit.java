package dev.frosthaven.ranchercompanion.net;

import dev.frosthaven.ranchercompanion.RancherCompanion;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.UUIDUtil;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/**
 * The hatchery picker's actions (client to server; spec, Checkout: the hatchery picker): show a place (site: a hatchery,
 * or null for No hatchery), transfer a drekki to the hatchery the screen is open at, name a drekki, name a hatchery
 * ("" clears a name), set or cancel the mentor, whom it raises (RAISE: the Mentors bits as text), call home a drekki out
 * with someone else, take ownership. A separate, optional packet: sent only to a server that has it.
 */
public record HatcheryEdit(BlockPos pos, int op, GlobalPos site, UUID id, String text) implements CustomPacketPayload {
    public static final int VIEW = 0, TRANSFER = 1, NAME_DREKKI = 2, NAME_HATCHERY = 3, MENTOR = 4, UNMENTOR = 5, RAISE = 6;
    /** a roster row's Return home (a drekki out with someone else: Keep.callBack) and Take ownership (Keep.takeOwnership) */
    public static final int CALL_BACK = 7, TAKE_OWNERSHIP = 8;
    /** a roster row's eye (Hidden): text "hide" or "show"; an older server ignores the op */
    public static final int VISIBILITY = 9;
    /** the longest name either takes with its formatting codes (ranch/Names) */
    public static final int MAX_NAME = dev.frosthaven.ranchercompanion.ranch.Names.MAX_RAW;
    public static final UUID NONE = new UUID(0, 0);

    public static final Type<HatcheryEdit> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(RancherCompanion.ID, "hatchery_edit"));
    public static final StreamCodec<RegistryFriendlyByteBuf, HatcheryEdit> CODEC = StreamCodec.of((b, e) -> {
        b.writeBlockPos(e.pos); b.writeVarInt(e.op);
        b.writeBoolean(e.site != null);
        if (e.site != null) GlobalPos.STREAM_CODEC.encode(b, e.site);
        UUIDUtil.STREAM_CODEC.encode(b, e.id == null ? NONE : e.id);
        ByteBufCodecs.stringUtf8(MAX_NAME * 2).encode(b, e.text == null ? "" : e.text);
    }, b -> new HatcheryEdit(b.readBlockPos(), b.readVarInt(), b.readBoolean() ? GlobalPos.STREAM_CODEC.decode(b) : null,
        UUIDUtil.STREAM_CODEC.decode(b), ByteBufCodecs.stringUtf8(MAX_NAME * 2).decode(b)));

    @Override
    public Type<? extends CustomPacketPayload> type() { return TYPE; }
}
