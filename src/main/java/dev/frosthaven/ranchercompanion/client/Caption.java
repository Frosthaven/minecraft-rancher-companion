package dev.frosthaven.ranchercompanion.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;

/**
 * The self test's caption for a watched run (Shane, 2026-11-28): what the scene on screen shows, in a dark box over
 * everything, the center of the screen in the world and its top edge while a screen is open (the screen takes the
 * center). It stays until the next caption or {@link #hide}. Self tests only: registered when the self test runs.
 */
public final class Caption {
    private Caption() {}

    private static volatile String title, sub;
    /** -Prancher_nocaptions: pictures without the caption box (logged only) and without the HUD */
    private static final boolean NONE = Boolean.getBoolean("rancher_companion.selftest.nocaptions");

    public static void show(String t, String s) {
        title = t; sub = s;
        dev.frosthaven.ranchercompanion.RancherCompanion.LOG.info("[selftest] caption: {} | {}", t, s);
    }

    public static void hide() { title = null; sub = null; }

    /** from the HUD's draw (no screen) and from a screen's draw (on top of it) */
    static void draw(GuiGraphics g, boolean overScreen) {
        String t = title, s = sub;
        Minecraft mc = Minecraft.getInstance();
        if (NONE) { mc.options.hideGui = true; return; }  /* pictures of the game alone: no caption, no chat or hotbar (F1) */
        if (t == null || overScreen != (mc.screen != null)) return;
        var font = mc.font;
        int w = g.guiWidth(), h = g.guiHeight();
        float k = 1.5f;
        int tw = Math.round(font.width(t) * k);
        var lines = s == null || s.isEmpty() ? java.util.List.<net.minecraft.util.FormattedCharSequence>of() : font.split(Component.literal(s), Math.min(w - 40, 340));
        int sw = 0;
        for (var l : lines) sw = Math.max(sw, font.width(l));
        int bw = Math.max(tw, sw) + 16, bh = 8 + Math.round(9 * k) + 4 + lines.size() * 10 + 4;
        int x = (w - bw) / 2, y = overScreen ? 4 : h / 2 - bh - 24;
        g.pose().pushPose();
        g.pose().translate(0, 0, 900);
        g.fill(x, y, x + bw, y + bh, 0xD0100A14);
        g.renderOutline(x, y, bw, bh, 0xFFE0B050);
        g.pose().pushPose();
        g.pose().translate((w - tw) / 2f, y + 6, 0);
        g.pose().scale(k, k, 1);
        g.drawString(font, t, 0, 0, 0xFFFFE6A0, true);
        g.pose().popPose();
        int ly = y + 6 + Math.round(9 * k) + 4;
        for (var l : lines) { g.drawString(font, l, (w - font.width(l)) / 2, ly, 0xFFE8E0F0, false); ly += 10; }
        g.pose().popPose();
    }

    static void register() {
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener((net.neoforged.neoforge.client.event.RenderGuiEvent.Post e) -> draw(e.getGuiGraphics(), false));
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener((net.neoforged.neoforge.client.event.ScreenEvent.Render.Post e) -> draw(e.getGuiGraphics(), true));
    }
}
