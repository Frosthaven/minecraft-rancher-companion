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
 * A roster row's info (its "i" button; Shane, 2026-11-28), over the hatchery screen or a tombstone: a close view of its
 * model, its name and the drekki screen's view drop-down (Details / Traits / Stats, read only; 2026-12-08): Details the
 * shared coat line (rare blood's star) and "Astral:" with its eye icon, Traits the traits it holds in their rarity's colors
 * with the drekki screen's tooltips, Stats the drekki screen's Stats view (StatsView). Close, Escape or a click outside
 * closes it.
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
        /** its ranks (null: dashes) and rare blood, as this host knows them */
        default int[] infoRanks(Row r) { return null; }
        default boolean infoBlood(Row r) { return false; }
    }

    /** its own view drop-down (the popup's pick is kept apart from the drekki screen's) */
    private final ViewPicker views = new ViewPicker(HatcheryScreen.SPR, W, ViewPicker.infoLast, false);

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

    /** a read-only row from a drekki's look as mail and the board keep it (MailLook: name, coat, traits, astral); its ranks and
     *  rare blood come through the host's infoRanks and infoBlood (ranks, blood) */
    static Row row(java.util.UUID key, net.minecraft.nbt.CompoundTag look) {
        Component name = dev.frosthaven.ranchercompanion.mail.MailLook.name(look, Minecraft.getInstance().level.registryAccess());
        return new Row(key, name, look.getInt("Line"), look.getInt("Horn"), look.getInt("Hat"), look.getInt("Stage"), 0, Component.empty(),
            0, false, false, dev.frosthaven.ranchercompanion.mail.MailLook.traits(look), look.contains("Astral") ? look.getInt("Astral") : 1, look.getInt("Astral2"),
            0, false, dev.frosthaven.ranchercompanion.mail.MailLook.horizons(look), look.getInt("Diet"), false, Component.empty(), false);
    }

    /** a look's ranks, or null (dashes) */
    static int[] ranks(net.minecraft.nbt.CompoundTag look) {
        return look == null || !look.contains("Ranks") ? null : dev.frosthaven.ranchercompanion.life.Ranks.valid(look.getIntArray("Ranks"));
    }

    static boolean blood(net.minecraft.nbt.CompoundTag look) { return look != null && look.getBoolean("RareBlood"); }

    /** the hint under a drekki's name in a hover whose click opens this popup */
    static Component clickToView() {
        return Component.translatable("screen.rancher_companion.mail.click_to_view").withStyle(net.minecraft.ChatFormatting.GRAY);
    }

    private int closeX() { return x + W - BW - 8; }
    private int closeY() { return y + h - 22; }

    /** the middle of trait row i (the self test hovers it) */
    int[] traitSpot(int i) { return new int[]{x + MODEL + 14 + 20, y + 33 + i * 10 + 4}; }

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
        Art.nameCut(g, font, row.name(), tx, y + 8, x + views.x() - 4 - tx, Art.THREAD);
        List<Component> tip = null;
        switch (views.view) {
            case DETAILS -> tip = details(g, font, tx, tw, mx, my);
            case TRAITS -> traits(g, font, tx, tw, mx, my);
            case STATS -> tip = StatsView.draw(g, font, coatKnown ? Lineage.of(row.line()) : null, s.infoBlood(row), s.infoRanks(row), tx, y + 22, tw, mx, my, (k, b) -> spots.put(k, b));
        }
        if (tip != null) s.infoTip(tip);
        Art.button(g, HatcheryScreen.SPR, font, closeX(), closeY(), BW, Art.in(mx, my, closeX(), closeY(), BW, Art.BTN_H) ? Art.Btn.HOVER : Art.Btn.NORMAL,
            Component.translatable("screen.rancher_companion.info.close"));
        var vt = views.button(g, font, x, y, mx, my);
        if (vt != null && !views.open()) s.infoTip(vt);
        /* the model, closer than the row's portrait, above the panel */
        g.pose().translate(0, 0, 100);
        float k = row.stage() == 1 ? 60 : row.stage() == 2 ? 40 : 26;  /* stage 2 and 3 models are at 75% (Dims.scale) */
        if (coatKnown) s.infoModel(g, row, x + 6, y + 6, MODEL, MODEL + 14, k);
        else g.blit(HatcheryScreen.SPR, x + 6 + (MODEL - 28) / 2, y + 6 + (MODEL + 14 - 28) / 2, BreedTab.UNKNOWN_U, BreedTab.UNKNOWN_V, 28, 28);  /* the "?" badge */
        if (views.open()) { g.pose().translate(0, 0, 100); views.list(g, font, x, y, mx, my); s.infoTip(null); }
        g.pose().popPose();
    }

    /** the spots its views drew (the self test hovers them), screen coordinates x, y, w, h */
    final java.util.Map<String, int[]> spots = new java.util.HashMap<>();

    /** Details: the shared coat line (an undiscovered coat "Unknown", no swatch) and "Astral:" with its eye */
    private List<Component> details(GuiGraphics g, Font font, int tx, int tw, int mx, int my) {
        Lineage line = Lineage.of(row.line());
        int blood = coatKnown ? BloodStar.of(s.infoBlood(row), row.line()) : BloodStar.NONE;  /* an unknown coat: no star (none is sent) */
        List<Component> tip = coatKnown ? CoatLine.draw(g, font, line, null, CoatLine.name(line), Art.THREAD, blood, tw, true, tx, y + 22, mx, my, (k, b) -> spots.put(k, b))
            : CoatLine.draw(g, font, null, null, Component.translatable("screen.rancher_companion.breed.unknown_coat"), Art.DIM, blood, tw, true, tx, y + 22, mx, my, (k, b) -> spots.put(k, b));
        /* "Astral:" and its eye, the names and effects on hover (the drekki screen's line) */
        Component label = Component.translatable("screen.rancher_companion.drekki.astral", "");
        g.drawString(font, label, tx, y + 35, Art.THREAD, false);
        int ix = tx + font.width(label);
        Art.eye(g, ix, y + 35, row.astral(), row.astral2());
        if (Art.in(mx, my, tx, y + 34, ix + Art.EYE_W - tx, 10)) tip = dev.frosthaven.ranchercompanion.trait.Tips.astral(row.astral(), row.astral2());
        return tip;
    }

    /** Traits: those it holds (a tombstone: how many, not which) */
    private void traits(GuiGraphics g, Font font, int tx, int tw, int mx, int my) {
        g.drawString(font, Component.translatable("screen.rancher_companion.drekki.traits"), tx, y + 22, Art.THREAD, false);
        if (hiddenTraits >= 0) g.drawString(font, Component.translatable("screen.rancher_companion.info.trait_count", hiddenTraits), tx, y + 33, Art.DIM, false);
        List<String> traits = hiddenTraits >= 0 ? List.of() : row.traits();
        if (traits.isEmpty() && hiddenTraits < 0) g.drawString(font, Component.translatable("screen.rancher_companion.info.no_traits"), tx, y + 33, Art.DIM, false);
        for (int i = 0; i < traits.size(); i++) {
            String id = traits.get(i);
            int ty = y + 33 + i * 10, tier = 0xFF000000 | Trait.color(id);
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
    }

    /** a click: Close or outside closes it (true), anything else on the panel is its own */
    boolean click(double mx, double my) {
        if (views.click(mx, my, x, y)) return false;  /* its view drop-down (read only: it changes nothing but the view) */
        return Art.in(mx, my, closeX(), closeY(), BW, Art.BTN_H) || !inside(mx, my);
    }

    /** Escape: an open view list closes first (true), else the popup closes */
    boolean closeList() { if (!views.open()) return false; views.close(); return true; }

    /** the self test: its view drop-down's button and a row, and the view shown */
    int[] viewButton() { return views.buttonSpot(x, y); }
    int[] viewRow(String v) { return views.rowSpot(ViewPicker.View.valueOf(v.toUpperCase()), x, y); }
    String view() { return views.view.name(); }
    void showView(String v) { views.view = ViewPicker.View.valueOf(v.toUpperCase()); }
}
