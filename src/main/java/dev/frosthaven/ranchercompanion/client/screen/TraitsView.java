package dev.frosthaven.ranchercompanion.client.screen;

import dev.frosthaven.ranchercompanion.entity.DrekkiEntity;
import dev.frosthaven.ranchercompanion.trait.Trait;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;

/** The drekki screen's Traits view (spec, Drekki screen): its trait slots by stage, the Horizons emerald, the offer with
 *  yes and no. Split from DrekkiScreen (0.11.0, the file grew past 500 lines with the view picker) */
final class TraitsView {
    static final int INFO_X = DrekkiScreen.INFO_X, INFO_W = DrekkiScreen.INFO_W;
    private final DrekkiScreen s;

    TraitsView(DrekkiScreen s) { this.s = s; }

    /** the offer's yes and no buttons: 9 x 9, at the right of its row */
    static final int ANSWER = 9, YES_X = INFO_X + INFO_W - 2 * ANSWER - 3, NO_X = INFO_X + INFO_W - ANSWER - 1;

    /** the row the offer sits in (the first free slot), or -1 with none */
    static int offerRow(DrekkiEntity d) {
        if (d.ghost() || !d.traitView().contains("offer")) return -1;
        int n = d.traitView().getList("traits", Tag.TAG_STRING).size();
        return n < Trait.cap(d.stage(), d.traitView().getBoolean("horizons")) ? 26 + n * 10 : -1;
    }

    /** its trait slots by stage: learned ones in green with their tooltip, the offer in gold with yes and no, free ones dim */
    void traits(GuiGraphics g, DrekkiEntity d, int rx, int ry) {
        List<String> held = new ArrayList<>();
        for (Tag s : d.traitView().getList("traits", Tag.TAG_STRING)) held.add(s.getAsString());
        boolean horizons = d.traitView().getBoolean("horizons");
        int y = 26, slots = Math.max(Trait.cap(d.stage(), horizons), held.size()), offerY = DrekkiScreen.owns(d) ? offerRow(d) : -1;  /* the offer is its owner's */
        for (int i = 0; i < slots; i++) {
            boolean unlocked = horizons && i == slots - 1;  /* the slot a Potion of Horizons unlocked: the last one */
            if (y == offerY) { offer(g, d, d.traitView().getString("offer"), y, rx, ry); if (unlocked) emerald(g, y, rx, ry); y += 10; continue; }
            if (i < held.size()) {
                Component name = Component.translatable("trait.rancher_companion." + held.get(i));
                long readyIn = Math.max(0, d.traitView().getCompound("ready").getLong(held.get(i)) - d.level().getGameTime());
                int tier = 0xFF000000 | Trait.color(held.get(i));  /* its rarity's color: the bullet and the name, dimmer while it recharges */
                if (!unlocked) g.fill(INFO_X, y + 2, INFO_X + 4, y + 6, tier);
                g.drawString(s.font(), name, INFO_X + 7, y, readyIn > 0 ? Art.dim(tier) : tier, false);
                if (readyIn > 0) Art.hourglass(g, INFO_X + 7 + s.font().width(name) + 3, y);  /* recharging: dimmer name and an hourglass after it */
                int h = 10;
                s.spot("trait" + i, INFO_X, y - 1, INFO_W, h);
                if (Art.in(rx, ry, INFO_X, y - 1, INFO_W, h)) s.tip = dev.frosthaven.ranchercompanion.trait.Tips.trait(held.get(i), readyIn, d.ghost());
            } else {
                if (!unlocked) g.fill(INFO_X, y + 2, INFO_X + 4, y + 6, 0xFF3B2A44);
                g.drawString(s.font(), Component.translatable("screen.rancher_companion.drekki.free_slot"), INFO_X + 7, y, Art.DIM, false);
            }
            if (unlocked) emerald(g, y, rx, ry);
            y += 10;
        }
    }

    /** the slot a Potion of Horizons unlocked: an emerald where the other rows have their bullet, with its own tooltip */
    void emerald(GuiGraphics g, int y, int rx, int ry) {
        g.pose().pushPose();
        g.pose().translate(INFO_X - 3, y - 1, 0);
        g.pose().scale(0.625f, 0.625f, 1);  /* 10 px: the gem itself is about the bullet's size */
        g.renderItem(new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.EMERALD), 0, 0);
        g.pose().popPose();
        s.spot("horizons", INFO_X - 2, y, 8, 8);
        if (Art.in(rx, ry, INFO_X - 3, y - 1, 10, 10)) s.tip = List.of(Component.translatable("screen.rancher_companion.drekki.horizons").withStyle(ChatFormatting.GREEN));
    }

    /** the trait it wants to learn: a gold name with its tooltip, then yes (learn it) and no (pass) */
    void offer(GuiGraphics g, DrekkiEntity d, String id, int y, int rx, int ry) {
        Component name = Component.translatable("trait.rancher_companion." + id);
        /* an offer keeps its rarity's color; a gold "!" stands where the bullet would */
        g.drawString(s.font(), "!", INFO_X + 1, y, 0xFFF0C860, false);
        g.drawString(s.font(), s.font().plainSubstrByWidth(name.getString(), YES_X - INFO_X - 9), INFO_X + 7, y, 0xFF000000 | Trait.color(id), false);
        s.spot("offer", INFO_X, y - 1, YES_X - INFO_X - 2, 10);
        if (Art.in(rx, ry, INFO_X, y - 1, YES_X - INFO_X - 2, 10)) {
            List<Component> t = new ArrayList<>(dev.frosthaven.ranchercompanion.trait.Tips.trait(id, 0, false));
            t.add(Component.translatable("screen.rancher_companion.drekki.offer").withStyle(ChatFormatting.GOLD));
            s.tip = t;
        }
        answer(g, YES_X, y - 1, true, rx, ry);
        answer(g, NO_X, y - 1, false, rx, ry);
    }

    /** the offer's yes or no button (DrekkiTips.answer), its label on hover */
    void answer(GuiGraphics g, int x, int y, boolean yes, int rx, int ry) {
        boolean hover = Art.in(rx, ry, x, y, ANSWER, ANSWER);
        s.spot(yes ? "offer_yes" : "offer_no", x, y, ANSWER, ANSWER);
        DrekkiTips.answer(g, x, y, ANSWER, yes, hover);
        if (hover) s.tip = DrekkiTips.answerTip(yes);
    }

}
