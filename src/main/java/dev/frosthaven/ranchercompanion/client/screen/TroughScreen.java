package dev.frosthaven.ranchercompanion.client.screen;

import dev.frosthaven.ranchercompanion.RancherCompanion;
import dev.frosthaven.ranchercompanion.block.TroughMenu;
import dev.frosthaven.ranchercompanion.look.Diet;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Inventory;

/** The trough's screen: its line's food slots in the trough's well, the diet it holds beside the title, the hatchery it
 *  links to over the player's inventory, and the inventory below. */
public final class TroughScreen extends AbstractContainerScreen<TroughMenu> {
    private static final ResourceLocation TEX = ResourceLocation.fromNamespaceAndPath(RancherCompanion.ID, "textures/gui/trough.png");

    public TroughScreen(TroughMenu menu, Inventory inv, Component title) {
        super(menu, inv, title);
        imageWidth = 176;
        imageHeight = 178;
        inventoryLabelY = TroughMenu.INV_Y - 11 + 1000;  /* the steel panel needs no label */
    }

    @Override
    protected void renderBg(GuiGraphics g, float pt, int mx, int my) {
        g.blit(TEX, leftPos, topPos, 0, 0, imageWidth, imageHeight);
        int n = menu.foodSlots();  /* a slot frame per trough of the line: the inventory's own frame, copied */
        for (int i = 0; i < n; i++) g.blit(TEX, leftPos + TroughMenu.slotX(i, n) - 1, topPos + TroughMenu.slotY(i, n) - 1, 7, TroughMenu.INV_Y - 1, 18, 18);
    }

    @Override
    protected void renderLabels(GuiGraphics g, int mx, int my) {
        g.drawString(font, title, 8, 6, Art.THREAD, false);
        Diet d = menu.lineDiet();
        Component holds = d == null ? Component.translatable("screen.rancher_companion.trough.any")
            : Component.translatable("screen.rancher_companion.trough.holds", d.label);
        g.drawString(font, holds, imageWidth - 8 - font.width(holds), 6, d == null ? Art.DIM : Art.THREAD, false);
        /* the hatchery it links to, a label centered on the wood of its own strip (trough links; Shane, 2026-12-07: no box,
           it is not a field): cut with an ellipsis, still centered, the full name on hover */
        if (menu.link != null) {
            int w = imageWidth - 20;
            boolean cut = font.width(menu.link) > w;
            var line = cut ? net.minecraft.network.chat.FormattedText.composite(font.substrByWidth(menu.link, w - font.width("...")), net.minecraft.network.chat.FormattedText.of("...")) : menu.link;
            var seq = net.minecraft.locale.Language.getInstance().getVisualOrder(line);
            g.drawString(font, seq, (imageWidth - font.width(seq)) / 2, TroughMenu.LINK_Y + 2, Art.THREAD, false);
            linkTip = cut && Art.in(mx - leftPos, my - topPos, 6, TroughMenu.LINK_Y, imageWidth - 12, 12) ? menu.link : null;
        }
    }

    /** the self test's cursor (screen coordinates), as HatcheryScreen's */
    public static int[] testMouse;

    /** the full link line while the mouse is over a cut one */
    private Component linkTip;

    /** the self test: the link strip's middle, in screen coordinates */
    public int[] linkSpot() { return new int[]{leftPos + imageWidth / 2, topPos + TroughMenu.LINK_Y + 6}; }

    @Override
    public void render(GuiGraphics g, int mx, int my, float pt) {
        if (testMouse != null) { mx = testMouse[0]; my = testMouse[1]; }
        super.render(g, mx, my, pt);
        if (linkTip != null) g.renderTooltip(font, linkTip, mx, my);
        else renderTooltip(g, mx, my);
    }
}
