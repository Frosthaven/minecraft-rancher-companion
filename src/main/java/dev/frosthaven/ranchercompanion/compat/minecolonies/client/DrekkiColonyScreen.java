package dev.frosthaven.ranchercompanion.compat.minecolonies.client;

import dev.frosthaven.ranchercompanion.net.ColonyRoster;
import dev.frosthaven.ranchercompanion.ranch.ColonyRules;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/** Client: the town hall's Drekki list: every drekki at work in the colony, its job, hut, owner and what it is doing */
public class DrekkiColonyScreen extends Screen {
    static final int ROW = 22, TOP = 40;
    private final ColonyRoster roster;
    private int scroll;

    public DrekkiColonyScreen(ColonyRoster roster) {
        super(Component.translatable("screen.rancher_companion.colony.list_title", roster.colony()));
        this.roster = roster;
    }

    @Override
    protected void init() {
        /* the list draws as one of the screen's renderables, after its blurred background (drawn after super.render it
           came out under the blur, 2026-11-28) */
        addRenderableOnly(this::list);
        addRenderableWidget(Button.builder(Component.translatable("gui.done"), b -> onClose()).bounds(width / 2 - 50, height - 28, 100, 20).build());
    }

    public int rows() { return roster.rows().size(); }

    private int shown() { return Math.max(1, (height - TOP - 40) / ROW); }

    @Override
    public boolean mouseScrolled(double x, double y, double dx, double dy) {
        scroll = Math.max(0, Math.min(Math.max(0, roster.rows().size() - shown()), scroll - (int) Math.signum(dy)));
        return true;
    }

    /** the dimmed world behind, no blur: as the game's in-world screens (containers, our hatchery); the menu blur came
     *  out over the list's text (2026-11-28) */
    @Override
    public void renderBackground(GuiGraphics g, int mx, int my, float pt) {
        renderTransparentBackground(g);
        g.flush();  /* drawn now: batched, the dimming came out over the list's text */
    }

    private void list(GuiGraphics g, int mx, int my, float pt) {
        g.drawCenteredString(font, title, width / 2, 14, 0xFFFFFF);
        if (roster.rows().isEmpty()) { g.drawCenteredString(font, Component.translatable("screen.rancher_companion.colony.list_empty"), width / 2, TOP + 10, 0xA0A0A0); return; }
        int left = Math.max(10, width / 2 - 160);
        for (int i = 0; i < shown() && scroll + i < roster.rows().size(); i++) {
            var r = roster.rows().get(scroll + i);
            int y = TOP + i * ROW;
            Component job = Component.translatable(r.role() == ColonyRules.GUARD ? "screen.rancher_companion.colony.job_guard" : "screen.rancher_companion.colony.job_courier");
            g.drawString(font, r.name(), left, y, 0xFFFFFF);
            g.drawString(font, job, left + 120, y, 0xF2D27A);
            g.drawString(font, Component.translatable("message.rancher_companion." + r.status()), left + 200, y, 0xA0A0A0);
            Component where = Component.translatable("screen.rancher_companion.colony.hut_" + r.hut(), r.at().getX(), r.at().getY(), r.at().getZ());
            g.drawString(font, Component.translatable("screen.rancher_companion.colony.list_detail", r.owner(), where), left, y + 10, 0x909090);
        }
    }
}
