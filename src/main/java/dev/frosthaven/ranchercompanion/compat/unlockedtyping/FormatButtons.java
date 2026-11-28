package dev.frosthaven.ranchercompanion.compat.unlockedtyping;

import dev.frosthaven.ranchercompanion.RancherCompanion;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.screens.Screen;

/**
 * Unlocked Typing's two formatting buttons on the name popup (Shane, 2026-11-28: the same buttons as on signs and the
 * anvil): "§" copies the section sign, "?" opens the list of formatting codes (the button draws the list itself). Unlocked
 * Typing also lets the field take a typed or pasted "§". Reached by class name, only while Unlocked Typing is loaded
 * (3.0.1: FormattingWidgets.addTo, as its own anvil screen calls it); anything else, or a newer Unlocked Typing without
 * that call, leaves the popup without the buttons and logs "[unlocked typing]" once.
 */
public final class FormatButtons {
    private FormatButtons() {}

    private static final String ACCESSOR = "neoforge.io.github.jason13official.unlocked_typing.api.client.accessor.ScreenAccessor",
        WIDGETS = "neoforge.io.github.jason13official.unlocked_typing.impl.client.FormattingWidgets";
    private static boolean warned;

    /** adds the "§" button at copyX and the "?" button at helpX (both size x size, at y) to the screen; returns them, so the
     *  popup can draw and click them itself, above the screen's items */
    public static List<AbstractWidget> add(Screen screen, int copyX, int helpX, int y, int size) {
        if (!net.neoforged.fml.ModList.get().isLoaded("unlocked_typing")) return List.of();
        List<GuiEventListener> before = new ArrayList<>(screen.children());
        try {
            Class<?> acc = Class.forName(ACCESSOR);
            Class.forName(WIDGETS).getMethod("addTo", acc, int.class, int.class, int.class, int.class).invoke(null, screen, copyX, helpX, y, size);
        } catch (ReflectiveOperationException | LinkageError | ClassCastException e) {
            if (!warned) { warned = true; RancherCompanion.LOG.warn("[unlocked typing] its formatting buttons could not be added to the name popup: {}", e.toString()); }
        }
        List<AbstractWidget> added = new ArrayList<>();
        for (GuiEventListener l : screen.children()) if (!before.contains(l) && l instanceof AbstractWidget w) added.add(w);
        return added;
    }
}
