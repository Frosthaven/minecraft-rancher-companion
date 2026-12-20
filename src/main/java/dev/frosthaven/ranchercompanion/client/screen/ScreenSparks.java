package dev.frosthaven.ranchercompanion.client.screen;

import dev.frosthaven.ranchercompanion.client.DrekkiCube;
import dev.frosthaven.ranchercompanion.client.DrekkiParticles;
import dev.frosthaven.ranchercompanion.entity.DrekkiEntity;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;

/**
 * A line's effect (the rare lines' sparkle) around a drekki model drawn in a screen (ModelView): the world's cubes from the
 * same spawn math ({@link DrekkiParticles#sparks}) and size envelopes ({@link DrekkiCube#envelope}), flat on the screen.
 * The model faces the viewer, so a cube's side is across and its forward is toward the viewer: cubes behind the body's
 * middle are drawn before the model (it covers them), the others after it. Inside the model's box only; nothing is kept
 * or drawn for a line without an effect.
 */
final class ScreenSparks {
    private ScreenSparks() {}

    private record Live(DrekkiParticles.Spark s, double born, double seed) {}

    private static final class State { final List<Live> live = new ArrayList<>(); long tick = Long.MIN_VALUE; }

    private static final Map<String, State> BY_KEY = new HashMap<>();

    /** the page's time now, seconds */
    private static double now() {
        Minecraft mc = Minecraft.getInstance();
        return (mc.level.getGameTime() + mc.getTimer().getGameTimeDeltaPartialTick(false)) / 20.0;
    }

    /**
     * One layer of a model's effect in its box: `front` false before the model is drawn (new cubes are born then), true
     * after it. k is the model's scale (screen pixels a block).
     */
    static void draw(GuiGraphics g, String key, DrekkiEntity d, int x, int y, int w, int h, float k, boolean front) {
        if (d.lineage().sparkle() == null || !DrekkiParticles.screens) { BY_KEY.remove(key); return; }
        Minecraft mc = Minecraft.getInstance();
        State st = BY_KEY.computeIfAbsent(key, q -> new State());
        double t = now();
        if (!front) {
            long tick = mc.level.getGameTime();
            int ticks = st.tick == Long.MIN_VALUE ? 1 : (int) Math.max(0, Math.min(20, tick - st.tick));  /* a second at most after the box was hidden */
            if (ticks > 0) {
                st.tick = tick;
                for (DrekkiParticles.Spark s : DrekkiParticles.sparks(d, d.lineage(), d.stage(), d.time(0), ticks))
                    if (DrekkiParticles.shown()) st.live.add(new Live(s, t - Math.random() * 0.05, Math.random() * 6.28));
            }
        }
        st.live.removeIf(l -> t - l.born > l.s.life());
        if (st.live.isEmpty()) return;
        /* where ModelView puts the drekki's feet: InventoryScreen centers its box on half its height plus the 0.0625 offset */
        double cx = x + w / 2.0, feet = y + h / 2.0 + (d.getBbHeight() / 2.0 + 0.0625) * (int) k;
        g.enableScissor(x, y, x + w, y + h);
        g.pose().pushPose();
        if (front) g.pose().translate(0, 0, 200);  /* over the model, whose depth reaches about its own size times k */
        for (Live l : st.live) {
            double age = t - l.born;
            DrekkiParticles.Spark s = l.s;
            double fw = s.fw() + s.vf() * age;
            if (fw >= 0 != front) continue;
            double e = DrekkiCube.envelope(s.mode(), Math.min(1, age / s.life()), t, l.seed);
            if (e <= 0.001) continue;
            double half = s.size() * e / 2 * k, px = cx + (s.sd() + s.vs() * age) * k, py = feet - (s.up() + s.vu() * age) * k;
            double hw = Math.max(0.5, half * s.w()), hh = Math.max(0.5, half * s.h());
            int a = (int) Math.round(s.opacity() * 255) << 24;
            g.fill((int) Math.round(px - hw), (int) Math.round(py - hh), (int) Math.round(px + hw), (int) Math.round(py + hh), a | s.rgb() & 0xFFFFFF);
        }
        g.pose().popPose();
        g.disableScissor();
    }
}
