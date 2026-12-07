package dev.frosthaven.ranchercompanion.client;

import net.minecraft.client.Minecraft;
import org.lwjgl.glfw.GLFW;

/** The self tests' mouse: the cursor at a GUI spot, for a hover's tooltip in the step's screenshot */
final class SelfTestMouse {
    private SelfTestMouse() {}

    static void hover(int[] gui) {
        var mc = Minecraft.getInstance();
        var w = mc.getWindow();
        GLFW.glfwSetCursorPos(w.getWindow(), gui[0] * w.getGuiScale(), gui[1] * w.getGuiScale());
        /* a hidden display with no pointer device sends no cursor event: the game's own position is set too (BlockUI
           windows read it for their hovers) */
        for (int i = 0; i < 2; i++) try {
            var f = net.minecraft.client.MouseHandler.class.getDeclaredField(i == 0 ? "xpos" : "ypos");
            f.setAccessible(true);
            f.setDouble(mc.mouseHandler, gui[i] * w.getGuiScale());
        } catch (ReflectiveOperationException ignored) {}
    }
}
