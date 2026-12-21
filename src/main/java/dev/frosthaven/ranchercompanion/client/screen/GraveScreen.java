package dev.frosthaven.ranchercompanion.client.screen;

import dev.frosthaven.ranchercompanion.compat.minecolonies.graves.NamedGraveBlockEntity;
import dev.frosthaven.ranchercompanion.net.GraveText;
import java.util.List;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import org.lwjgl.glfw.GLFW;

/**
 * A decorative named grave's text window (0.13.3), in the name popup's look (NameDialog): two lines of up to 20
 * characters, as the plaque shows them. Enter or Done keeps the text, Escape or Cancel drops it; Tab and Up/Down move
 * between the lines. Plain text only: the server strips formatting codes.
 */
public final class GraveScreen extends Screen {
    static final int W = 164, H = 92, BW = 60;
    private final BlockPos pos;
    private final List<String> start;
    private final EditBox[] box = new EditBox[NamedGraveBlockEntity.LINES];
    private int x, y;

    public GraveScreen(GraveText m) {
        super(Component.translatable("screen.rancher_companion.grave.title"));
        this.pos = m.pos();
        this.start = m.lines();
    }

    public static void open(GraveText m) { net.minecraft.client.Minecraft.getInstance().setScreen(new GraveScreen(m)); }

    @Override
    protected void init() {
        x = (width - W) / 2; y = (height - H) / 2;
        for (int i = 0; i < box.length; i++) {
            String was = box[i] != null ? box[i].getValue() : i < start.size() ? start.get(i) : "";
            EditBox b = new EditBox(font, x + 9, y + 23 + i * 16, W - 18, 9, Component.translatable("screen.rancher_companion.grave.line", i + 1));
            b.setBordered(false);
            b.setMaxLength(NamedGraveBlockEntity.LINE_MAX);
            b.setTextColor(Art.THREAD);
            b.setValue(was);
            b.setFilter(s -> s.indexOf('§') < 0);
            box[i] = b;
            addRenderableWidget(b);
        }
        setInitialFocus(box[0]);
    }

    @Override public boolean isPauseScreen() { return false; }

    @Override
    public void render(GuiGraphics g, int mx, int my, float pt) {
        renderTransparentBackground(g);
        g.fill(x, y, x + W, y + H, Art.PANEL);
        g.renderOutline(x, y, W, H, Art.EDGE);
        g.drawString(font, title, x + 8, y + 7, Art.THREAD, false);
        for (int i = 0; i < box.length; i++) {
            g.fill(x + 6, y + 20 + i * 16, x + W - 6, y + 34 + i * 16, Art.SUNK);
            g.renderOutline(x + 6, y + 20 + i * 16, W - 12, 14, getFocused() == box[i] ? Art.GLOW : Art.EDGE);
        }
        super.render(g, mx, my, pt);
        int dx = x + W / 2 - BW - 3, cx = x + W / 2 + 3, by = y + H - 24;
        Art.button(g, HatcheryScreen.SPR, font, dx, by, BW, Art.in(mx, my, dx, by, BW, Art.BTN_H) ? Art.Btn.HOVER : Art.Btn.NORMAL, Component.translatable("screen.rancher_companion.name.done"));
        Art.button(g, HatcheryScreen.SPR, font, cx, by, BW, Art.in(mx, my, cx, by, BW, Art.BTN_H) ? Art.Btn.HOVER : Art.Btn.NORMAL, Component.translatable("screen.rancher_companion.name.cancel"));
    }

    @Override
    public void renderBackground(GuiGraphics g, int mx, int my, float pt) {}

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        int by = y + H - 24;
        if (Art.in(mx, my, x + W / 2 - BW - 3, by, BW, Art.BTN_H)) { HatcheryScreen.click(); keep(); return true; }
        if (Art.in(mx, my, x + W / 2 + 3, by, BW, Art.BTN_H)) { HatcheryScreen.click(); onClose(); return true; }
        for (EditBox b : box) if (Art.in(mx, my, b.getX() - 3, b.getY() - 3, W - 12, 14)) { setFocused(b); b.mouseClicked(mx, my, button); return true; }
        return super.mouseClicked(mx, my, button);
    }

    @Override
    public boolean keyPressed(int key, int scan, int mods) {
        if (key == GLFW.GLFW_KEY_ENTER || key == GLFW.GLFW_KEY_KP_ENTER) { keep(); return true; }
        if (key == GLFW.GLFW_KEY_UP || key == GLFW.GLFW_KEY_DOWN) { move(key == GLFW.GLFW_KEY_DOWN ? 1 : -1); return true; }
        return super.keyPressed(key, scan, mods);
    }

    private void move(int by) {
        for (int i = 0; i < box.length; i++) if (getFocused() == box[i]) { setFocused(box[Math.floorMod(i + by, box.length)]); return; }
    }

    /** Enter or Done: the text to the server, the window closed */
    public void keep() {
        net.neoforged.neoforge.network.PacketDistributor.sendToServer(new GraveText(pos, lines()));
        onClose();
    }

    /** the lines as typed (the self test reads and sets them) */
    public List<String> lines() { return java.util.Arrays.stream(box).map(EditBox::getValue).toList(); }
    public void set(int line, String text) { box[line].setValue(text); }
}
