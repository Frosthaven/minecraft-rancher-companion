package dev.frosthaven.ranchercompanion.net;

import dev.frosthaven.ranchercompanion.RancherCompanion;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/** A decorative named grave's text (0.13.3): the server opens the text window with it, the window sends it back on Enter
 *  or Done. At most 2 lines of 64 characters each way (the server keeps 20 plain ones a line; graves/GraveEdit). */
public record GraveText(BlockPos pos, List<String> lines) implements CustomPacketPayload {
    public static final Type<GraveText> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(RancherCompanion.ID, "grave_text"));
    public static final int LINES = 2, CHARS = 64;
    public static final StreamCodec<FriendlyByteBuf, GraveText> CODEC = StreamCodec.composite(
        BlockPos.STREAM_CODEC, GraveText::pos,
        ByteBufCodecs.stringUtf8(CHARS).apply(ByteBufCodecs.list(LINES)), GraveText::lines,
        GraveText::new);

    @Override
    public Type<? extends CustomPacketPayload> type() { return TYPE; }
}
