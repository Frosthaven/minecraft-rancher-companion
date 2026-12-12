package dev.frosthaven.ranchercompanion.compat.journeymap;

import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.VertexSorting;
import dev.frosthaven.ranchercompanion.RancherCompanion;
import dev.frosthaven.ranchercompanion.client.DrekkiRenderer;
import dev.frosthaven.ranchercompanion.entity.DrekkiEntity;
import java.util.ArrayDeque;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.ResourceLocation;
import org.joml.Matrix4f;
import org.joml.Matrix4fStack;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * Client: a drekki's map marker on JourneyMap (Shane, 2026-11-28 and 2026-11-29): a front shot of its own model, head
 * and shoulders, 32 x 32 with a dark edge so it reads on any ground (DrekkiMap shows it). One per look (stage, bloodline, diet, horns, hat, eyes,
 * ghost), made once and kept as a texture. The shot is drawn offscreen on the client tick, never inside a frame (the
 * map can ask while it draws): until it is made the drekki has no marker.
 */
public final class DrekkiIcons {
    private DrekkiIcons() {}

    /** the texture's size (DrekkiMap sets the size it shows at) */
    static final int SIZE = 32;
    /** the offscreen shot's size before the crop and scale down */
    private static final int SHOT = 128;

    record Look(int stage, int line, int diet, int horn, int hat, int astral, int astral2, boolean ghost) {
        static Look of(DrekkiEntity d) { return new Look(d.stage(), d.line(), d.diet(), d.horn(), d.hat(), d.astral(), d.astral2(), d.ghost()); }
        String key() { return stage + "_" + line + "_" + diet + "_" + horn + "_" + hat + "_" + astral + "_" + astral2 + (ghost ? "_g" : ""); }
    }

    private static final Map<Look, ResourceLocation> MADE = new HashMap<>();
    private static final Map<Look, NativeImage> IMAGES = new HashMap<>();
    private static final ArrayDeque<Look> WAITING = new ArrayDeque<>();
    private static DrekkiEntity model;

    /** its icon, or null while the shot waits for the next client tick */
    public static ResourceLocation of(DrekkiEntity d) {
        Look k = Look.of(d);
        ResourceLocation id = MADE.get(k);
        if (id == null && !WAITING.contains(k)) WAITING.add(k);
        return id;
    }

    /** the client tick: makes the shots asked for, a few a tick */
    static void tick() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || WAITING.isEmpty()) {
            model = null;   // an idle model kept its client level in memory after a dimension change (heap dump 2026-12-12)
            return;
        }
        for (int i = 0; i < 4 && !WAITING.isEmpty(); i++) {
            Look k = WAITING.poll();
            if (MADE.containsKey(k)) continue;
            NativeImage img = icon(shot(k));
            ResourceLocation id = ResourceLocation.fromNamespaceAndPath(RancherCompanion.ID, "map_icon/" + k.key());
            mc.getTextureManager().register(id, new DynamicTexture(img));
            MADE.put(k, id);
            IMAGES.put(k, img);
        }
    }

    /** the model seen from the front, head and shoulders, on a clear ground */
    private static NativeImage shot(Look k) {
        Minecraft mc = Minecraft.getInstance();
        if (model == null || model.level() != mc.level) model = RancherCompanion.DREKKI.get().create(mc.level);
        DrekkiEntity d = model;
        d.setLook(k.stage(), k.line(), k.diet(), k.astral(), k.horn());
        d.setAstral2(k.astral2());
        d.setGear(k.hat(), 0, -1);
        d.setGhostView(k.ghost());
        d.tickCount = 0;
        d.setYRot(180); d.yRotO = 180; d.yBodyRot = 180; d.yBodyRotO = 180; d.yHeadRot = 180; d.yHeadRotO = 180; d.setXRot(0); d.xRotO = 0;

        TextureTarget t = new TextureTarget(SHOT, SHOT, true, Minecraft.ON_OSX);
        t.setClearColor(0, 0, 0, 0);
        t.clear(Minecraft.ON_OSX);
        t.bindWrite(true);
        Matrix4f proj = new Matrix4f(RenderSystem.getProjectionMatrix());
        VertexSorting sorting = RenderSystem.getVertexSorting();
        RenderSystem.setProjectionMatrix(new Matrix4f().setOrtho(0, SHOT, SHOT, 0, 1000f, 21000f), VertexSorting.ORTHOGRAPHIC_Z);
        Matrix4fStack mv = RenderSystem.getModelViewStack();
        mv.pushMatrix();
        mv.identity();
        mv.translate(0, 0, -11000f);
        RenderSystem.applyModelViewMatrix();
        try {
            GuiGraphics g = new GuiGraphics(mc, mc.renderBuffers().bufferSource());
            /* the whole drekki fits the shot's height; the crop then keeps its head and shoulders */
            float scale = SHOT * 0.8f / Math.max(0.5f, d.getBbHeight() + 0.6f);
            DrekkiRenderer.inScreen = true;
            InventoryScreen.renderEntityInInventory(g, SHOT / 2f, SHOT * 0.92f, scale, new Vector3f(), new Quaternionf().rotateZ((float) Math.PI), null, d);
            g.flush();
        } finally {
            DrekkiRenderer.inScreen = false;
            mv.popMatrix();
            RenderSystem.applyModelViewMatrix();
            RenderSystem.setProjectionMatrix(proj, sorting);
        }
        NativeImage img = new NativeImage(SHOT, SHOT, false);
        RenderSystem.bindTexture(t.getColorTextureId());
        img.downloadTexture(0, false);
        img.flipY();
        t.destroyBuffers();
        mc.getMainRenderTarget().bindWrite(true);
        return img;
    }

    /** the shot cut to its head and shoulders (the top of what it drew, as wide as it is tall), scaled down to SIZE with
     *  each pixel the mean of its square, and a dark edge around it */
    static NativeImage icon(NativeImage shot) {
        int minX = SHOT, minY = SHOT, maxX = -1, maxY = -1;
        for (int y = 0; y < SHOT; y++) for (int x = 0; x < SHOT; x++)
            if ((shot.getPixelRGBA(x, y) >>> 24) > 16) { minX = Math.min(minX, x); maxX = Math.max(maxX, x); minY = Math.min(minY, y); maxY = Math.max(maxY, y); }
        NativeImage out = new NativeImage(SIZE, SIZE, true);
        if (maxX < 0) { shot.close(); return out; }
        int h = maxY - minY + 1, w = maxX - minX + 1;
        int side = Math.max(8, Math.min(w, (int) (h * 0.62f)));  /* the head and the tops of the wings, square */
        int cx = (minX + maxX) / 2, x0 = cx - side / 2, y0 = minY;
        int inner = SIZE - 2;  /* a pixel each side for the edge */
        for (int y = 0; y < inner; y++) for (int x = 0; x < inner; x++) {
            int sx0 = x0 + x * side / inner, sx1 = Math.max(sx0 + 1, x0 + (x + 1) * side / inner);
            int sy0 = y0 + y * side / inner, sy1 = Math.max(sy0 + 1, y0 + (y + 1) * side / inner);
            long a = 0, r = 0, gg = 0, b = 0;
            int n = 0;
            for (int sy = sy0; sy < sy1; sy++) for (int sx = sx0; sx < sx1; sx++) {
                n++;
                if (sx < 0 || sy < 0 || sx >= SHOT || sy >= SHOT) continue;
                int p = shot.getPixelRGBA(sx, sy), pa = p >>> 24;  /* ABGR */
                a += pa; r += (long) (p & 0xFF) * pa; gg += (long) (p >> 8 & 0xFF) * pa; b += (long) (p >> 16 & 0xFF) * pa;
            }
            int na = (int) (a / Math.max(1, n));
            if (na < 40 || a == 0) continue;
            int rr = (int) (r / a), g2 = (int) (gg / a), bb = (int) (b / a);
            out.setPixelRGBA(x + 1, y + 1, 0xFF000000 | bb << 16 | g2 << 8 | rr);
        }
        shot.close();
        /* the edge: clear pixels beside the drekki go dark */
        int[] edge = new int[SIZE * SIZE];
        for (int y = 0; y < SIZE; y++) for (int x = 0; x < SIZE; x++) {
            if ((out.getPixelRGBA(x, y) >>> 24) != 0) continue;
            boolean near = false;
            for (int dy = -1; dy <= 1 && !near; dy++) for (int dx = -1; dx <= 1 && !near; dx++) {
                int nx = x + dx, ny = y + dy;
                near = nx >= 0 && ny >= 0 && nx < SIZE && ny < SIZE && (out.getPixelRGBA(nx, ny) >>> 24) == 0xFF;
            }
            if (near) edge[y * SIZE + x] = 1;
        }
        for (int i = 0; i < edge.length; i++) if (edge[i] == 1) out.setPixelRGBA(i % SIZE, i / SIZE, 0xE0141018);
        return out;
    }

    /** the self test: every icon made so far, saved as PNGs to look at */
    public static int saveForTest(java.nio.file.Path dir) {
        int n = 0;
        try {
            java.nio.file.Files.createDirectories(dir);
            for (var e : IMAGES.entrySet()) { e.getValue().writeToFile(dir.resolve(e.getKey().key() + ".png")); n++; }
        } catch (java.io.IOException ex) { RancherCompanion.LOG.warn("[map icons] could not save: {}", ex.toString()); }
        return n;
    }

    /** the self test: asks for a look's icon without a drekki in the world */
    public static void askForTest(int stage, int line, int diet, int horn, int astral) { WAITING.add(new Look(stage, line, diet, horn, 0, astral, 0, false)); }

    public static int madeForTest() { return MADE.size(); }
}
