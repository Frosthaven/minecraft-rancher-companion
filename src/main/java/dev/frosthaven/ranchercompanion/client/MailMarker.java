package dev.frosthaven.ranchercompanion.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.frosthaven.ranchercompanion.RancherCompanion;
import dev.frosthaven.ranchercompanion.block.MailboxBlock;
import dev.frosthaven.ranchercompanion.block.MailboxBlockEntity;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.AABB;

/**
 * The new-mail marker (spec, Mail): an envelope in the mood icons' bubble, floating over a mailbox whose flag is up and
 * bobbing as a drekki's mood icon does (DrekkiRenderer.moodIcon), full bright. Drawn only for a player who may open that
 * mailbox (its owner, or Mail at its link by the held grants); the flag itself is the block's model, seen by everyone.
 */
public final class MailMarker implements BlockEntityRenderer<MailboxBlockEntity> {
    private static final ResourceLocation TEX = ResourceLocation.fromNamespaceAndPath(RancherCompanion.ID, "textures/entity/mail/marker.png");

    public MailMarker(BlockEntityRendererProvider.Context ctx) {}

    /** the self test: show it whatever the viewer's rights (a forced picture of the marker) */
    public static boolean always;

    @Override
    public void render(MailboxBlockEntity be, float partial, PoseStack ps, MultiBufferSource buf, int light, int overlay) {
        if (!be.getBlockState().getValue(MailboxBlock.FLAG)) return;
        var p = Minecraft.getInstance().player;
        if (p == null || !always && !dev.frosthaven.ranchercompanion.mail.Mail.mayUse(p, be)) return;
        long t = be.getLevel() == null ? 0 : be.getLevel().getGameTime();
        ps.pushPose();
        ps.translate(0.5, 1.4 + Math.sin((t + partial) / 20.0 * 2) * 0.04, 0.5);
        ps.mulPose(Minecraft.getInstance().getEntityRenderDispatcher().cameraOrientation());
        ps.scale(0.4f, 0.4f, 0.4f);
        VertexConsumer vc = buf.getBuffer(RenderType.entityCutoutNoCull(TEX));
        var pose = ps.last();
        float[][] q = {{-0.5f, -0.5f, 0, 1}, {0.5f, -0.5f, 1, 1}, {0.5f, 0.5f, 1, 0}, {-0.5f, 0.5f, 0, 0}};
        for (float[] v : q) vc.addVertex(pose, v[0], v[1], 0).setColor(255, 255, 255, 255).setUv(v[2], v[3])
            .setOverlay(OverlayTexture.NO_OVERLAY).setLight(LightTexture.FULL_BRIGHT).setNormal(pose, 0, 1, 0);
        ps.popPose();
    }

    /** the marker stands over the block: drawn while that space is in view */
    @Override
    public AABB getRenderBoundingBox(MailboxBlockEntity be) { return new AABB(be.getBlockPos()).expandTowards(0, 1.5, 0); }
}
