package dev.frosthaven.ranchercompanion.compat.minecolonies.client;

import com.ldtteam.blockui.Pane;
import com.ldtteam.blockui.views.View;
import dev.frosthaven.ranchercompanion.client.screen.ListSorts;
import dev.frosthaven.ranchercompanion.client.screen.SortBar;
import dev.frosthaven.ranchercompanion.look.ListSort;
import java.util.function.Supplier;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;

/**
 * The drekki lists' sort icons (SortBar, the same control as the hatchery's) in a MineColonies window: drawn by SortBar in
 * its paper colors, its hover by BlockUI (PaneTip), each list's sort remembered by ListSorts under its block's position
 * and list kind. A click changes the sort and calls back, so the window fills its list again.
 */
public final class SortPane extends Pane {
    private final Supplier<String> key;
    private final Runnable changed;
    final PaneTip tip = new PaneTip();

    private SortPane(Supplier<String> key, Runnable changed) {
        this.key = key;
        this.changed = changed;
        setSize(SortBar.W, SortBar.H);
    }

    /** the pane put once into its holder view (id "sort" in the window's layout) */
    public static SortPane put(View holder, Supplier<String> key, Runnable changed) {
        for (Pane p : holder.getChildren()) if (p instanceof SortPane s) return s;
        SortPane s = new SortPane(key, changed);
        holder.addChild(s);
        return s;
    }

    /** the key of a list at a block in the player's world (kind: "hut", "hall", "stable") */
    public static String key(BlockPos at, String kind) {
        var level = Minecraft.getInstance().level;
        return ListSorts.key(level == null || at == null ? null : GlobalPos.of(level.dimension(), at), kind);
    }

    public ListSort.State state() { return ListSorts.get(key.get()); }

    @Override
    public void drawSelf(com.ldtteam.blockui.BOGuiGraphics g, double mx, double my) {
        var over = SortBar.draw(g, x, y, state(), (int) mx, (int) my, SortBar.PAPER_ON, SortBar.PAPER_DIM, SortBar.PAPER_GLOW);
        tip.set(this, isPointInPane(mx, my) ? over : null);
    }

    @Override
    public boolean handleClick(double mx, double my) {
        ListSort.Key k = SortBar.hit(mx + x, my + y, x, y);  /* BlockUI gives the click in the pane's own space */
        if (k == null) return false;
        press(k);
        Minecraft.getInstance().getSoundManager().play(net.minecraft.client.resources.sounds.SimpleSoundInstance.forUI(net.minecraft.sounds.SoundEvents.UI_BUTTON_CLICK, 1f));
        return true;
    }

    /** a click on an icon (the self tests call it too) */
    public void press(ListSort.Key k) {
        ListSorts.set(key.get(), state().click(k));
        changed.run();
    }

    /** the self test reads the hover text now */
    public java.util.List<String> tipText() { return tip.text(); }
}
