package dev.frosthaven.ranchercompanion.client.screen;

import java.util.Arrays;
import java.util.List;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;

/**
 * The drekki screen's view drop-down at its top right (spec, Drekki stats; 0.11.0; a {@link Dropdown}): Details, Traits,
 * Stats. The pick is kept for the game session (a static), as the drekki screen's tab choice never was saved.
 */
final class ViewPicker {
    enum View { DETAILS, TRAITS, STATS }

    static final int W = 56;
    /** the last pick, for the next drekki screen this session */
    static View last = View.DETAILS;
    private static final List<Dropdown.Entry> ENTRIES = Arrays.stream(View.values()).map(v -> new Dropdown.Entry(label(v), null)).toList();

    private final Dropdown drop;
    View view;

    /** at the screen's top right: its width less the 6 px margin and the drop-down */
    ViewPicker(ResourceLocation tex, int screenW, View start) { this(tex, screenW, start, true); }

    /** remember: a pick is the next drekki screen's view too; an info popup keeps its own (INFO_LAST), so neither moves the
     *  other's */
    ViewPicker(ResourceLocation tex, int screenW, View start, boolean remember) { this.drop = new Dropdown(tex, screenW - 6 - W, W); this.view = start; this.remember = remember; }

    private final boolean remember;
    /** the info popups' last pick this session */
    static View infoLast = View.DETAILS;

    int x() { return drop.x; }
    boolean open() { return drop.open; }
    void close() { drop.open = false; }

    static Component label(View v) { return Component.translatable("screen.rancher_companion.drekki." + v.name().toLowerCase(java.util.Locale.ROOT)); }

    List<Component> button(GuiGraphics g, Font font, int left, int top, int mx, int my) {
        return drop.button(g, font, label(view), Component.translatable("screen.rancher_companion.drekki.view.tip"), left, top, mx, my);
    }

    void list(GuiGraphics g, Font font, int left, int top, int mx, int my) { drop.list(g, font, ENTRIES, view.ordinal(), left, top, mx, my); }

    /** true when the click was the picker's; a pick changes {@link #view} */
    boolean click(double mx, double my, int left, int top) {
        int i = drop.click(mx, my, ENTRIES, left, top);
        if (i >= 0) { view = View.values()[i]; if (remember) last = view; else infoLast = view; }
        return i != -2;
    }

    boolean covers(int left, int top, int x, int y, int w, int h) { return drop.covers(left, top, ENTRIES.size(), x, y, w, h); }

    int[] buttonSpot(int left, int top) { return drop.buttonSpot(left, top); }

    int[] rowSpot(View v, int left, int top) { return drop.rowSpot(v.ordinal(), ENTRIES.size(), left, top); }
}
