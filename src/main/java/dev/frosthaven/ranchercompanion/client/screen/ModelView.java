package dev.frosthaven.ranchercompanion.client.screen;

import dev.frosthaven.ranchercompanion.RancherCompanion;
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
 * it from the box's own center, vanilla's turn limits ({@link #follow}).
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
        follow(g, x, y, x + w, y + h, k, d);
    }
}
