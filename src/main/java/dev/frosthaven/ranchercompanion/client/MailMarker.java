package dev.frosthaven.ranchercompanion.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import dev.frosthaven.ranchercompanion.RancherCompanion;
import dev.frosthaven.ranchercompanion.block.MailboxBlock;
import dev.frosthaven.ranchercompanion.block.MailboxBlockEntity;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.Sheets;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.resources.model.ModelResourceLocation;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.client.event.ModelEvent;
import net.neoforged.neoforge.client.model.data.ModelData;

/**
 * The mailbox's flag and the new-mail marker, per viewer (spec, "Every mailbox is everyone's"): every mailbox shows the
 * flag up and the envelope over it while THIS player has unread mail (MailFlag from the server, {@link #unread}), down and
 * none while they have none, whoever owns the box. The block's own model has no flag; the flag is drawn here from the
 * standalone models block/mailbox_flag_up and block/mailbox_flag_down (tools/mailbox_model.py), turned with FACING.
 * Without a MailFlag (an older server) and in Ponder's scenes the block state's FLAG decides, as before.
 */
public final class MailMarker implements BlockEntityRenderer<MailboxBlockEntity> {
    private static final ResourceLocation TEX = ResourceLocation.fromNamespaceAndPath(RancherCompanion.ID, "textures/entity/mail/marker.png");
    public static final ModelResourceLocation FLAG_UP = ModelResourceLocation.standalone(ResourceLocation.fromNamespaceAndPath(RancherCompanion.ID, "block/mailbox_flag_up"));
    public static final ModelResourceLocation FLAG_DOWN = ModelResourceLocation.standalone(ResourceLocation.fromNamespaceAndPath(RancherCompanion.ID, "block/mailbox_flag_down"));

    public MailMarker(BlockEntityRendererProvider.Context ctx) {}

    /** the self test: show the envelope whatever the viewer's mail (a forced picture of the marker) */
    public static boolean always;

    /** this player's own unread state from the server (MailFlag); null until one comes (an older server) */
    public static volatile Boolean unread;

    public static void additional(ModelEvent.RegisterAdditional e) { e.register(FLAG_UP); e.register(FLAG_DOWN); }

    /** the flag up for this viewer: their own unread mail in the world they play; in Ponder (another level) or without a
     *  MailFlag, the block state */
    public static boolean up(MailboxBlockEntity be) {
        Boolean u = unread;
        if (u == null || be.getLevel() != Minecraft.getInstance().level) return be.getBlockState().getValue(MailboxBlock.FLAG);
        return u;
    }

    @Override
    public void render(MailboxBlockEntity be, float partial, PoseStack ps, MultiBufferSource buf, int light, int overlay) {
        boolean up = up(be);
        flag(be, up, ps, buf, light, overlay);
        if (up || always) marker(be, partial, ps, buf);
    }

    private static void flag(MailboxBlockEntity be, boolean up, PoseStack ps, MultiBufferSource buf, int light, int overlay) {
        var state = be.getBlockState();
        var model = Minecraft.getInstance().getModelManager().getModel(up ? FLAG_UP : FLAG_DOWN);
        float y = (state.getValue(MailboxBlock.FACING).toYRot() + 180) % 360;  /* the blockstate's y turn: north 0, east 90 */
        ps.pushPose();
        ps.translate(0.5, 0, 0.5);
        ps.mulPose(Axis.YP.rotationDegrees(-y));
        ps.translate(-0.5, 0, -0.5);
        Minecraft.getInstance().getBlockRenderer().getModelRenderer().renderModel(ps.last(), buf.getBuffer(Sheets.cutoutBlockSheet()), state, model,
            1f, 1f, 1f, light, overlay, ModelData.EMPTY, RenderType.cutout());
        ps.popPose();
    }

    /** the envelope in the mood icons' bubble, bobbing as a drekki's mood icon does (DrekkiRenderer.moodIcon), full bright */
    private static void marker(MailboxBlockEntity be, float partial, PoseStack ps, MultiBufferSource buf) {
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
