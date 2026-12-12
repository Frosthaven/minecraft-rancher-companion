package dev.frosthaven.ranchercompanion.client;

import dev.frosthaven.ranchercompanion.RancherCompanion;
import dev.frosthaven.ranchercompanion.item.DrekkiItems;
import net.minecraft.ChatFormatting;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.event.entity.player.ItemTooltipEvent;

/** The gray kind line under a drekki item's name: "Drekki Hat", "Drekki Barding", "Drekki Carrier", "Drekki Tonic", "Drekki Egg". */
public final class ItemSubtext {
    private ItemSubtext() {}

    public static void onTooltip(ItemTooltipEvent e) {
        if (wornBag(e)) e.getToolTip().add(1, Component.translatable("screen.rancher_companion.drekki.bag").withStyle(ChatFormatting.YELLOW));
        /* the Potion of Horizons says what it is for, and the two on the way to it that they are not done, in place of
           the game's "No Effects" */
        int brewed = dev.frosthaven.ranchercompanion.item.DrekkiPotions.step(e.getItemStack());
        if (brewed > 0 && !e.getToolTip().isEmpty()) {
            String none = Component.translatable("effect.none").getString();
            e.getToolTip().removeIf(line -> line.getString().equals(none));
            e.getToolTip().add(1, Component.translatable(brewed == 3 ? "tooltip.rancher_companion.horizons" : "tooltip.rancher_companion.horizons_step")
                .withStyle(brewed == 3 ? ChatFormatting.GREEN : ChatFormatting.GRAY));
        }
        /* a tuned trough names the hatchery it links to where it is placed (trough links) */
        var tune = e.getItemStack().get(dev.frosthaven.ranchercompanion.item.DrekkiData.TROUGH_TUNE.get());
        if (tune != null && !e.getToolTip().isEmpty() && e.getItemStack().is(dev.frosthaven.ranchercompanion.block.DrekkiBlocks.TROUGH.get().asItem()))  /* a mailbox tuned before 0.11.2: no link any more */
            e.getToolTip().add(1, Component.translatable("tooltip.rancher_companion.trough_tuned", tune.name()).withStyle(ChatFormatting.AQUA));
        bardingStats(e);
        String kind = kind(e.getItemStack());
        if (kind == null || e.getToolTip().isEmpty()) return;
        e.getToolTip().add(1, Component.translatable("tooltip.rancher_companion.kind." + kind).withStyle(ChatFormatting.GRAY));
        if (dev.frosthaven.ranchercompanion.item.CarrierItem.notYours(e.getItemStack(), e.getEntity()))
            e.getToolTip().add(Component.translatable("item.rancher_companion.small_drekki_carrier.not_yours",
                e.getItemStack().getOrDefault(dev.frosthaven.ranchercompanion.item.DrekkiData.CARRIED_OWNER_NAME.get(), "?")).withStyle(ChatFormatting.RED));
    }

    /** a barding's share of each hit (Barding.absorbs), then its damage bonuses (Barding.bite: bite and Pounce; Barding.ball:
     *  ball and Breath) as blue stat lines at the bottom, as the knockback line and the game's attribute lines; above the
     *  advanced lines (durability, id) when those show. Wood has neither. In a drekki's own barding slot only its family's line. */
    private static void bardingStats(ItemTooltipEvent e) {
        if (!(e.getItemStack().getItem() instanceof dev.frosthaven.ranchercompanion.item.BardingItem bi) || e.getToolTip().isEmpty()) return;
        var lines = e.getToolTip();
        int at = lines.size();
        if (e.getFlags().isAdvanced()) {
            String id = BuiltInRegistries.ITEM.getKey(e.getItemStack().getItem()).toString();
            for (int i = 1; i < lines.size(); i++) {
                var c = lines.get(i).getContents();
                if (c instanceof net.minecraft.network.chat.contents.TranslatableContents tc && tc.getKey().equals("item.durability") || lines.get(i).getString().equals(id)) { at = i; break; }
            }
        }
        /* worn by a grown drekki: only its own family's line (bite and Pounce, or ball and Breath); anywhere else both */
        var wearer = wornBarding(e);
        boolean ranged = wearer != null && dev.frosthaven.ranchercompanion.combat.RangedMoves.ranged(wearer);
        if (bi.tier.ball > 0 && (wearer == null || ranged)) lines.add(at, Component.translatable("tooltip.rancher_companion.barding.ball", number(bi.tier.ball)).withStyle(ChatFormatting.BLUE));
        if (bi.tier.bite > 0 && (wearer == null || !ranged)) lines.add(at, Component.translatable("tooltip.rancher_companion.barding.bite", number(bi.tier.bite)).withStyle(ChatFormatting.BLUE));
        /* the share of each hit it takes (barding as armor, 0.11.0): the one percentage a player reads */
        lines.add(at, Component.translatable("tooltip.rancher_companion.barding.absorbs", Math.round(bi.tier.absorbs * 100)).withStyle(ChatFormatting.BLUE));
    }

    /** 1.5 as "1.5", 2 as "2" */
    static String number(float v) { return v == Math.rint(v) ? Integer.toString((int) v) : Float.toString(v); }

    /** the drekki wearing this barding, in its screen's barding slot (only a grown drekki has the gear slots, so its diet
     *  is fixed); null anywhere else */
    private static dev.frosthaven.ranchercompanion.entity.DrekkiEntity wornBarding(ItemTooltipEvent e) {
        var mc = net.minecraft.client.Minecraft.getInstance();
        if (!(mc.screen instanceof dev.frosthaven.ranchercompanion.client.screen.DrekkiScreen ds) || ds.getSlotUnderMouse() == null) return null;
        var m = ds.getMenu();
        return m.gear && m.drekki != null && m.drekki.stage() >= 2 && ds.getSlotUnderMouse().index == 1 && ds.getSlotUnderMouse().getItem() == e.getItemStack() ? m.drekki : null;
    }

    /** on the bag a drekki wears, in its screen's accessory slot: how to open it */
    private static boolean wornBag(net.neoforged.neoforge.event.entity.player.ItemTooltipEvent e) {
        var mc = net.minecraft.client.Minecraft.getInstance();
        return mc.screen instanceof dev.frosthaven.ranchercompanion.client.screen.DrekkiScreen ds && ds.getSlotUnderMouse() != null
            && ds.getSlotUnderMouse().index == 2 && ds.getMenu().gear && ds.getSlotUnderMouse().getItem() == e.getItemStack();
    }

    private static String kind(ItemStack s) {
        var key = BuiltInRegistries.ITEM.getKey(s.getItem());
        if (!key.getNamespace().equals(RancherCompanion.ID)) return null;
        String p = key.getPath();
        if (DrekkiItems.hatIndex(s) > 0) return "hat";
        if (p.endsWith("_barding")) return "barding";
        if (p.endsWith("_carrier")) return "carrier";
        if (s.getItem() instanceof dev.frosthaven.ranchercompanion.item.DrekkiBag) return "accessory";
        if (p.endsWith("_tonic")) return "tonic";
        if (p.equals("intriguing_egg") || p.startsWith("creative_egg")) return "egg";
        return null;
    }
}
