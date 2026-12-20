package dev.frosthaven.ranchercompanion.client.screen;

import dev.frosthaven.ranchercompanion.RancherCompanion;
import dev.frosthaven.ranchercompanion.client.DrekkiParticles;
import dev.frosthaven.ranchercompanion.client.DrekkiRenderer;
import dev.frosthaven.ranchercompanion.entity.DrekkiEntity;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;

/**
 * A drekki model drawn in a screen (the drekki screen's portrait, the hatchery's rows, breeding panels and popups, the
 * tombstone's info): one display entity per key, set to the look asked for, its body by its diet (spec, Stages), in a
 * w x h box. Every one follows the pointer as the inventory's player does (Shane, 2026-12-08): head and body turn toward
 * it from the box's own center, vanilla's turn limits ({@link #follow}). A line with an effect shows it around the model
 * (ScreenSparks), in every screen that draws one here.
 */
final class ModelView {
    private ModelView() {}

    private static final Map<String, DrekkiEntity> MODELS = new HashMap<>();

    /** the pointer the screen being drawn uses (its self-test pointer when one is set); each screen sets it in render */
    private static int pointerX, pointerY;

    static void pointer(int mx, int my) { pointerX = mx; pointerY = my; }

    /** a model in a box, following the pointer: the one way every screen draws one */
    static void follow(GuiGraphics g, int x1, int y1, int x2, int y2, float k, DrekkiEntity d) {
        DrekkiRenderer.inScreen = true;
        try {
            InventoryScreen.renderEntityInInventoryFollowsMouse(g, x1, y1, x2, y2, (int) k, 0.0625f, pointerX, pointerY, d);
        } finally { DrekkiRenderer.inScreen = false; }
    }

    static void draw(GuiGraphics g, String key, int stage, int line, int diet, int horn, int hat, boolean ghost, int astral, int astral2,
                     int x, int y, int w, int h, float k) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;
        DrekkiEntity d = MODELS.get(key);
        if (d == null || d.level() != mc.level) { d = RancherCompanion.DREKKI.get().create(mc.level); if (d == null) return; MODELS.put(key, d); }
        if (d.stage() != stage || d.line() != line || d.diet() != diet || d.horn() != horn || d.astral() != astral) d.setLook(stage, line, diet, astral, horn);
        if (d.astral2() != astral2) d.setAstral2(astral2);
        if (d.hat() != hat) d.setGear(hat, 0, -1);
        if (d.ghost() != ghost) d.setGhostView(ghost);
        d.tickCount = (int) (mc.level.getGameTime() % 100000);
        drawWithEffect(g, key, d, x, y, w, h, k);
    }

    /** the model and its line's effect (ScreenSparks): the cubes behind it, the model, the cubes before it */
    static void drawWithEffect(GuiGraphics g, String key, DrekkiEntity d, int x, int y, int w, int h, float k) {
        long t0 = System.nanoTime();
        ScreenSparks.draw(g, key, d, x, y, w, h, k, false);
        long t1 = System.nanoTime();
        follow(g, x, y, x + w, y + h, k, d);
        long t2 = System.nanoTime();
        ScreenSparks.draw(g, key, d, x, y, w, h, k, true);
        DrekkiParticles.screenNanos += t1 - t0 + System.nanoTime() - t2;  /* the cost SelfTestFx reports */
        DrekkiParticles.modelNanos += t2 - t1;
    }

    private static final Map<String, net.minecraft.nbt.CompoundTag> LOOKS = new HashMap<>();

    /** a drekki as a saved look holds it (a courier on a letter, MailLook's keys): its gear too (barding, bag and their
     *  dyes, the hat), loaded as a mail run's display copy is */
    static void drawLook(GuiGraphics g, String key, net.minecraft.nbt.CompoundTag look, int x, int y, int w, int h, float k) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || look == null || look.isEmpty()) return;
        DrekkiEntity d = MODELS.get(key);
        if (d == null || d.level() != mc.level || !look.equals(LOOKS.get(key))) {
            d = RancherCompanion.DREKKI.get().create(mc.level);
            if (d == null) return;
            net.minecraft.nbt.CompoundTag t = look.copy();
            t.putBoolean("NoAI", true);
            d.load(t);
            MODELS.put(key, d);
            LOOKS.put(key, look.copy());
        }
        d.tickCount = (int) (mc.level.getGameTime() % 100000);
        drawWithEffect(g, key, d, x, y, w, h, k);
    }
}
