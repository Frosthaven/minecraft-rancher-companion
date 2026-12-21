package dev.frosthaven.ranchercompanion.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import dev.frosthaven.ranchercompanion.compat.minecolonies.graves.NamedGraveBlockEntity;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.network.chat.Style;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;

/**
 * A decorative named grave's plaque text (0.13.3), drawn as MineColonies 1.1.1368 draws its own named grave
 * (TileEntityNamedGraveRenderer, read from its jar): per facing the same offset and turn, scale 0.006, lines 10 font
 * units apart, centered, its color (0xDCDCDC00: the font reads the high byte as alpha), no shadow, the block's light.
 * An empty plaque stays blank (MineColonies writes "Unknown Citizen" on a real grave with no name).
 */
public final class GraveRenderer implements BlockEntityRenderer<NamedGraveBlockEntity> {
    private static final int COLOR = 0xDCDCDC00;

    public GraveRenderer(BlockEntityRendererProvider.Context ctx) {}

    @Override
    public void render(NamedGraveBlockEntity be, float pt, PoseStack ps, MultiBufferSource buf, int light, int overlay) {
        List<String> lines = be.lines();
        if (lines.isEmpty()) return;
        ps.pushPose();
        switch (be.getBlockState().getValue(HorizontalDirectionalBlock.FACING)) {
            case NORTH -> { ps.translate(0.5f, 1.18f, 0.48f); ps.scale(0.006f, -0.006f, 0.006f); ps.mulPose(Axis.YP.rotationDegrees(180)); }
            case SOUTH -> { ps.translate(0.5f, 1.18f, 0.54f); ps.scale(0.006f, -0.006f, 0.006f); }
            case EAST -> { ps.translate(0.54f, 1.18f, 0.5f); ps.scale(0.006f, -0.006f, 0.006f); ps.mulPose(Axis.YP.rotationDegrees(90)); }
            default -> { ps.translate(0.48f, 1.18f, 0.5f); ps.scale(0.006f, -0.006f, 0.006f); ps.mulPose(Axis.YP.rotationDegrees(270)); }
        }
        Font font = Minecraft.getInstance().font;
        for (int i = 0; i < lines.size(); i++) {
            FormattedCharSequence text = FormattedCharSequence.forward(lines.get(i), Style.EMPTY);
            font.drawInBatch(text, -font.width(text) / 2, i * 10f, COLOR, false, ps.last().pose(), buf, Font.DisplayMode.NORMAL, 0, light);
        }
        ps.popPose();
    }
}
