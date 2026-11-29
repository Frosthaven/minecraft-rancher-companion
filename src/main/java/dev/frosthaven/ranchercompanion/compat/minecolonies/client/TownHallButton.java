package dev.frosthaven.ranchercompanion.compat.minecolonies.client;

import com.ldtteam.blockui.BOScreen;
import dev.frosthaven.ranchercompanion.net.ColonyRoster;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.Button;
import net.minecraft.network.chat.Component;
import net.neoforged.neoforge.client.event.ScreenEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.network.PacketDistributor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Client: a "Drekki" button on every page of a MineColonies town hall (its pages take no module tabs: each is its own
 * BlockUI window). It asks the server for the colony's Drekki list (DrekkiColonyScreen). The pages are found by their
 * base class name; a MineColonies that renames it or its building view field gets no button and one log line.
 */
public final class TownHallButton {
    private TownHallButton() {}

    static final Logger LOG = LoggerFactory.getLogger("rancher_companion/colonies");
    private static boolean warned;
    private static Button button;
    private static int colony = -1;

    public static void register() {
        NeoForge.EVENT_BUS.addListener(ScreenEvent.Init.Post.class, TownHallButton::onInit);
        NeoForge.EVENT_BUS.addListener(ScreenEvent.Render.Post.class, e -> { if (button != null && e.getScreen() instanceof BOScreen) button.render(e.getGuiGraphics(), e.getMouseX(), e.getMouseY(), e.getPartialTick()); });
        NeoForge.EVENT_BUS.addListener(ScreenEvent.MouseButtonPressed.Pre.class, e -> {
            if (button != null && e.getScreen() instanceof BOScreen && button.isMouseOver(e.getMouseX(), e.getMouseY())) { button.onPress(); e.setCanceled(true); }
        });
        NeoForge.EVENT_BUS.addListener(ScreenEvent.Closing.class, e -> { if (e.getScreen() instanceof BOScreen) button = null; });
        dev.frosthaven.ranchercompanion.net.DrekkiNet.onColonyRoster = r -> Minecraft.getInstance().setScreen(new DrekkiColonyScreen(r));
    }

    private static void onInit(ScreenEvent.Init.Post e) {
        button = null;
        if (!(e.getScreen() instanceof BOScreen s) || !townHall(s.getWindow().getClass())) return;
        int id = colonyOf(s.getWindow());
        if (id < 0) return;
        colony = id;
        button = Button.builder(Component.translatable("screen.rancher_companion.colony.town_hall_button"),
            b -> PacketDistributor.sendToServer(new ColonyRoster.Ask(colony))).bounds(6, 6, 56, 18).build();
    }

    public static boolean shown() { return button != null; }

    public static void press() { if (button != null) button.onPress(); }

    static boolean townHall(Class<?> c) {
        for (; c != null; c = c.getSuperclass()) if (c.getName().equals("com.minecolonies.core.client.gui.townhall.AbstractWindowTownHall")) return true;
        return false;
    }

    /** the colony of the town hall page: its building view (AbstractBuildingWindow.buildingView) */
    static int colonyOf(Object window) {
        try {
            for (Class<?> c = window.getClass(); c != null; c = c.getSuperclass()) {
                if (!c.getName().equals("com.minecolonies.core.client.gui.AbstractBuildingWindow")) continue;
                var f = c.getDeclaredField("buildingView");
                f.setAccessible(true);
                return ((com.minecolonies.api.colony.buildings.views.IBuildingView) f.get(window)).getColony().getID();
            }
        } catch (ReflectiveOperationException | RuntimeException ex) {
            if (!warned) { warned = true; LOG.warn("[colony jobs] no Drekki button on the town hall: its window changed ({})", ex.toString()); }
        }
        return -1;
    }
}
