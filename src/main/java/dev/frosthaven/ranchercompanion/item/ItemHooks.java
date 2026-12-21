package dev.frosthaven.ranchercompanion.item;

import net.minecraft.core.cauldron.CauldronInteraction;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.trading.ItemCost;
import net.minecraft.world.item.trading.MerchantOffer;

/** Vanilla hooks for the items: a water cauldron washes dye off barding, bags, hatcheries and troughs, and the wandering trader sells the egg and lotus seeds (added when a player opens it; old hat offers removed). */
public final class ItemHooks {
    private ItemHooks() {}

    static final int EGG_PRICE = 6;

    static void registerCauldronWash() {
        /* one named action for every dyeable item, so the Haven pack's bleach recognizes them all (LeatherWash) */
        DrekkiItems.allBarding().forEach(item -> CauldronInteraction.WATER.map().put(item.get(), LeatherWash.INSTANCE));
        DrekkiItems.BAGS.forEach(item -> CauldronInteraction.WATER.map().put(item.get(), LeatherWash.INSTANCE));
        CauldronInteraction.WATER.map().put(dev.frosthaven.ranchercompanion.block.DrekkiBlocks.HATCHERY.get().asItem(), LeatherWash.INSTANCE);
        CauldronInteraction.WATER.map().put(dev.frosthaven.ranchercompanion.block.DrekkiBlocks.TROUGH.get().asItem(), LeatherWash.INSTANCE);
        CauldronInteraction.WATER.map().put(dev.frosthaven.ranchercompanion.block.DrekkiBlocks.MAILBOX.get().asItem(), LeatherWash.INSTANCE);
    }

    /**
     * The wandering trader no longer sells hats (spec, "Drekki Adventure Board": the board is their only new source). A
     * trader stocked before keeps nothing of them: its hat offers are taken off when a player opens it. Hats players own
     * are not touched.
     */
    public static void dropHats(net.minecraft.world.entity.npc.WanderingTrader trader) {
        trader.getOffers().removeIf(o -> DrekkiItems.hatIndex(o.getResult()) > 0);
    }

    /**
     * Every wandering trader carries exactly one Intriguing Egg for 6 chicken eggs (spec, Egg). WandererTradesEvent only adds
     * to the random pools, so the offer is appended when a player opens the trader, on the server, if its list does not hold
     * one yet; one use, so each trader sells one egg. Works with the trade_rebalance feature flag too.
     */
    static void addTraderEgg(net.neoforged.neoforge.event.entity.player.PlayerInteractEvent.EntityInteract event) {
        if (!event.getLevel().isClientSide && event.getTarget() instanceof net.minecraft.world.entity.npc.WanderingTrader trader) { ensureEgg(trader); dropHats(trader); ensureLotus(trader); }
    }

    /**
     * One egg per trader per visit: the offer has one use, and it is added only when the trader holds no egg offer at all,
     * a sold-out one included (wandering traders never restock), so a trader never sells a second. It goes first in the list.
     */
    /** Drekki Lotus Seeds: every trader carries 5 (Shane, 2026-11-26), one emerald each (spec, Tombstone: the way back) */
    public static void ensureLotus(net.minecraft.world.entity.npc.WanderingTrader trader) {
        var offers = trader.getOffers();
        for (MerchantOffer o : offers) if (o.getResult().is(DrekkiItems.LOTUS_SEEDS.get())) return;
        offers.add(new MerchantOffer(new ItemCost(Items.EMERALD, 1), new ItemStack(DrekkiItems.LOTUS_SEEDS.get()), 5, 1, 0.05f));
    }

    public static void ensureEgg(net.minecraft.world.entity.npc.WanderingTrader trader) {
        var offers = trader.getOffers();
        for (MerchantOffer o : offers) if (o.getResult().is(DrekkiItems.INTRIGUING_EGG.get())) return;
        offers.add(0, new MerchantOffer(new ItemCost(Items.EGG, EGG_PRICE), new ItemStack(DrekkiItems.INTRIGUING_EGG.get()), 1, 1, 0.05f));
    }
}
