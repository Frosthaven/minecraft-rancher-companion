package dev.frosthaven.ranchercompanion.client.screen;

import dev.frosthaven.ranchercompanion.look.Lineage;
import dev.frosthaven.ranchercompanion.net.HatcheryView.Row;
import dev.frosthaven.ranchercompanion.trait.Trait;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;

/**
 * A roster row's info (its "i" button; Shane, 2026-11-28), over the hatchery screen: the drekki's name and bloodline, a close
 * view of its model, "Astral:" with its eye icon (the names and what they do on hover, as the drekki screen shows them)
 * and the traits it holds, each in its rarity's color with the trait tooltip the drekki screen gives. Close, Escape or a
 * click outside closes it.
 */
final class DrekkiInfo {
    static final int W = 204, H = 128, MODEL = 70;
    private static final int BW = 60;

    final Row row;
    final int x, y;
    /** the screen it opens over: the hatchery's roster or a tombstone (Shane, 2026-11-28) */
    interface Host {
        int infoLeft();
        int infoTop();
        int infoWidth();
        void infoTip(List<Component> tip);
        void infoModel(GuiGraphics g, Row r, int x, int y, int w, int h, float k);
    }

    private final Host s;
    /** a tombstone's (Shane, 2026-11-28): only how many traits it holds (shown, unnamed, by hiddenTraits), and an undiscovered
     *  coat as the breeding preview's "?" */
    private final int hiddenTraits;
    /** this popup's height: H, or more for a sixth trait */
    private final int h;
    private final boolean coatKnown;

    DrekkiInfo(Host s, Row row) { this(s, row, -1, true); }

    DrekkiInfo(Host s, Row row, int hiddenTraits, boolean coatKnown) {
        this.s = s; this.row = row; this.hiddenTraits = hiddenTraits; this.coatKnown = coatKnown;
        /* tall enough for every trait row above Close: 5 fit the usual height, a sixth (the Horizons slot) takes one more row */
        int rows = hiddenTraits >= 0 ? 1 : Math.max(1, row.traits().size());
        h = Math.max(H, 56 + rows * 10 + 26);
        x = s.infoLeft() + (s.infoWidth() - W) / 2;
        y = s.infoTop() + 8;
    }

    private int closeX() { return x + W - BW - 8; }
    private int closeY() { return y + h - 22; }

    /** the middle of trait row i (the self test hovers it) */
    int[] traitSpot(int i) { return new int[]{x + MODEL + 14 + 20, y + 56 + i * 10 + 4}; }

    boolean inside(double mx, double my) { return Art.in(mx, my, x, y, W, h); }

    void render(GuiGraphics g, int mx, int my) {
        Font font = Minecraft.getInstance().font;
        g.pose().pushPose();
        g.pose().translate(0, 0, 500);  /* over the picker list and the slots' items */
        g.fill(0, 0, g.guiWidth(), g.guiHeight(), 0x90100a12);
        g.fill(x, y, x + W, y + h, Art.PANEL);
        g.renderOutline(x, y, W, h, Art.EDGE);
        g.fill(x + 6, y + 6, x + 6 + MODEL, y + 6 + MODEL + 14, Art.SUNK);
        g.renderOutline(x + 6, y + 6, MODEL, MODEL + 14, Art.EDGE);
        int tx = x + MODEL + 14, tw = W - MODEL - 20;
        Art.name(g, font, row.name(), tx, y + 8, tw, Art.THREAD);
        g.drawString(font, font.plainSubstrByWidth(coatKnown ? Lineage.of(row.line()).name() : Component.translatable("screen.rancher_companion.breed.unknown_coat").getString(), tw), tx, y + 18, Art.DIM, false);
        /* "Astral:" and its eye, the names and effects on hover (the drekki screen's line) */
        Component label = Component.translatable("screen.rancher_companion.drekki.astral", "");
        g.drawString(font, label, tx, y + 31, Art.THREAD, false);
        int ix = tx + font.width(label);
        Art.eye(g, ix, y + 31, row.astral(), row.astral2());
        if (Art.in(mx, my, tx, y + 30, ix + Art.EYE_W - tx, 10)) s.infoTip(dev.frosthaven.ranchercompanion.trait.Tips.astral(row.astral(), row.astral2()));
        g.drawString(font, Component.translatable("screen.rancher_companion.drekki.traits"), tx, y + 45, Art.THREAD, false);
        if (hiddenTraits >= 0) {  /* a tombstone: how many, not which */
            g.drawString(font, Component.translatable("screen.rancher_companion.info.trait_count", hiddenTraits), tx, y + 56, Art.DIM, false);
        }
        List<String> traits = hiddenTraits >= 0 ? List.of() : row.traits();
        if (traits.isEmpty() && hiddenTraits < 0) g.drawString(font, Component.translatable("screen.rancher_companion.info.no_traits"), tx, y + 56, Art.DIM, false);
        for (int i = 0; i < traits.size(); i++) {
            String id = traits.get(i);
            int ty = y + 56 + i * 10, tier = 0xFF000000 | Trait.color(id);
            /* the slot Horizons opened: the last of the slots, as the drekki screen marks it, with an emerald */
            boolean extra = row.horizons() && i == Math.max(Trait.cap(row.stage(), true), traits.size()) - 1;
            if (extra) {
                g.pose().pushPose();
                g.pose().translate(tx - 3, ty - 1, 0);
                g.pose().scale(0.625f, 0.625f, 1);
                g.renderItem(new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.EMERALD), 0, 0);
                g.pose().popPose();
                if (Art.in(mx, my, tx - 3, ty - 1, 6, 10)) s.infoTip(List.of(Component.translatable("screen.rancher_companion.drekki.horizons").withStyle(net.minecraft.ChatFormatting.GREEN)));
            } else g.fill(tx, ty + 2, tx + 4, ty + 6, tier);
            g.drawString(font, font.plainSubstrByWidth(Component.translatable("trait.rancher_companion." + id).getString(), tw - 8), tx + 7, ty, tier, false);
            if (Art.in(mx, my, tx + 3, ty - 1, tw - 3, 10)) s.infoTip(dev.frosthaven.ranchercompanion.trait.Tips.trait(id, 0, row.ghost()));
        }
        Art.button(g, HatcheryScreen.SPR, font, closeX(), closeY(), BW, Art.in(mx, my, closeX(), closeY(), BW, Art.BTN_H) ? Art.Btn.HOVER : Art.Btn.NORMAL,
            Component.translatable("screen.rancher_companion.info.close"));
        /* the model, closer than the row's portrait, above the panel */
        g.pose().translate(0, 0, 100);
        float k = row.stage() == 1 ? 60 : row.stage() == 2 ? 40 : 26;  /* stage 2 and 3 models are at 75% (Dims.scale) */
        if (coatKnown) s.infoModel(g, row, x + 6, y + 6, MODEL, MODEL + 14, k);
        else g.blit(HatcheryScreen.SPR, x + 6 + (MODEL - 28) / 2, y + 6 + (MODEL + 14 - 28) / 2, BreedTab.UNKNOWN_U, BreedTab.UNKNOWN_V, 28, 28);  /* the "?" badge */
        g.pose().popPose();
    }

    /** a click: Close or outside closes it (true), anything else on the panel is its own */
    boolean click(double mx, double my) {
        return Art.in(mx, my, closeX(), closeY(), BW, Art.BTN_H) || !inside(mx, my);
    }
}
