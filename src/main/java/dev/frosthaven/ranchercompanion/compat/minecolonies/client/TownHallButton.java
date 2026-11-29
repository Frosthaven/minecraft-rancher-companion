package dev.frosthaven.ranchercompanion.compat.minecolonies.client;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** Client: finding MineColonies' town hall pages and their colony (by class and field name; a rename logs once) */
public final class TownHallButton {
    private TownHallButton() {}

    static final Logger LOG = LoggerFactory.getLogger("rancher_companion/colonies");
    private static boolean warned;

    static boolean townHall(Class<?> c) {
        for (; c != null; c = c.getSuperclass()) if (c.getName().equals("com.minecolonies.core.client.gui.townhall.AbstractWindowTownHall")) return true;
        return false;
    }

    /** the colony of a town hall page: its building view (AbstractBuildingWindow.buildingView) */
    static int colonyOf(Object window) {
        try {
            for (Class<?> c = window.getClass(); c != null; c = c.getSuperclass()) {
                if (!c.getName().equals("com.minecolonies.core.client.gui.AbstractBuildingWindow")) continue;
                var f = c.getDeclaredField("buildingView");
                f.setAccessible(true);
                return ((com.minecolonies.api.colony.buildings.views.IBuildingView) f.get(window)).getColony().getID();
            }
        } catch (ReflectiveOperationException | RuntimeException ex) {
            if (!warned) { warned = true; LOG.warn("[colony jobs] the town hall's window changed: no Drekki view ({})", ex.toString()); }
        }
        return -1;
    }
}
