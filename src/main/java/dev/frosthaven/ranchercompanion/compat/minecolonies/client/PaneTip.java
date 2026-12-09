package dev.frosthaven.ranchercompanion.compat.minecolonies.client;

import com.ldtteam.blockui.Pane;
import com.ldtteam.blockui.PaneBuilders;
import com.ldtteam.blockui.controls.Tooltip;
import java.util.List;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;

/**
 * A pane's hover text that changes with the spot under the cursor (a grid head, a tick, a rank letter), drawn by
 * BlockUI's own tooltip as every MineColonies hover is. The game's renderComponentTooltip inside a BlockUI window drew in
 * the window's scaled frame through the game's tooltip path: in the Haven pack (Legendary Tooltips) an empty black box
 * that ran past the window to the screen edge. BlockUI's tooltip wraps its lines and keeps itself on the screen.
 */
public final class PaneTip {
    private Tooltip tip;
    private List<Component> shown = List.of();
    private boolean asked;

    /** the lines to show while the cursor is on the pane (null or empty: none); call it from the pane's drawSelf */
    public void set(Pane pane, List<Component> lines) {
        List<Component> now = lines == null ? List.of() : lines;
        if (tip == null) {
            /* the tooltip is a new child of the window: made on the next task run, not while the window draws its children */
            if (!asked && pane.getWindow() != null) {
                asked = true;
                net.minecraft.client.Minecraft.getInstance().tell(() -> { tip = PaneBuilders.tooltipBuilder().hoverPane(pane).build(); shown = List.of(); });
            }
            return;
        }
        if (now.equals(shown)) return;
        shown = now;
        if (now.isEmpty()) tip.clearText();
        else tip.setText(now.stream().map(c -> (MutableComponent) c.copy()).toList());
    }

    /** the self test reads what the tooltip holds now, one string per line */
    public List<String> text() { return shown.stream().map(Component::getString).toList(); }
}
