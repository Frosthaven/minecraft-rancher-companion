package dev.frosthaven.ranchercompanion.client;

import static dev.frosthaven.ranchercompanion.client.SelfTest.cmd;
import static dev.frosthaven.ranchercompanion.client.SelfTest.mc;
import static dev.frosthaven.ranchercompanion.client.SelfTest.quiet;
import static dev.frosthaven.ranchercompanion.client.SelfTest.step;

import net.minecraft.core.BlockPos;
import net.minecraft.world.item.Items;

/**
 * The mail pictures that show the cap's name, alone (`./gradlew runSelfTestMail -Prancher_mailnames`): the cap in the
 * inventory with its tooltip, the trader's offers with the cap hovered, and the courier Ponder scene's cap step.
 */
final class SelfTestMailNames {
    private SelfTestMailNames() {}

    static void steps(BlockPos o) {
        quiet("names_setup", 30, () -> { SelfTest.close(); cmd("gamemode survival"); cmd("clear @s"); SelfTest.hotbar(0, "rancher_companion:news_cap"); });
        step("news_cap_item_tooltip", 20, () -> {
            var inv = new net.minecraft.client.gui.screens.inventory.InventoryScreen(mc().player);
            mc().setScreen(inv);
            SelfTestMail.calm();
            SelfTest.hover(new int[]{inv.getGuiLeft() + 8 + 8, inv.getGuiTop() + 142 + 8});
        }, () -> mc().screen instanceof net.minecraft.client.gui.screens.inventory.InventoryScreen);
        quiet("names_trader", 30, () -> {
            SelfTest.close();
            cmd("gamemode creative");
            cmd("summon wandering_trader " + (o.getX() + 2.5) + " " + o.getY() + " " + (o.getZ() + 2.5) + " {NoAI:1b,Tags:[\"mail_trader\"]}");
            SelfTestMail.server(p -> { for (var e : p.serverLevel().getAllEntities()) if (e instanceof net.minecraft.world.entity.npc.WanderingTrader w && w.getTags().contains("mail_trader"))
                w.getOffers().add(new net.minecraft.world.item.trading.MerchantOffer(new net.minecraft.world.item.trading.ItemCost(Items.EMERALD, 12),
                    dev.frosthaven.ranchercompanion.item.DrekkiItems.hatStack(dev.frosthaven.ranchercompanion.look.Gear.NEWS_CAP), 3, 1, 0.05f)); });
            SelfTestMail.cam(o.getX() + 0.5, o.getY(), o.getZ() + 0.5, -45, 20);
        });
        quiet("names_trader_open", 30, () -> {
            for (var e : mc().level.entitiesForRendering()) if (e instanceof net.minecraft.world.entity.npc.WanderingTrader w) { mc().gameMode.interact(mc().player, w, net.minecraft.world.InteractionHand.MAIN_HAND); break; }
            SelfTestMail.calm();
        });
        step("trader_offers_cap", 15, () -> {
            if (mc().screen instanceof net.minecraft.client.gui.screens.inventory.MerchantScreen m) {
                m.mouseScrolled(m.getGuiLeft() + 50, m.getGuiTop() + 60, 0, -20);
                var offers = m.getMenu().getOffers();
                int cap = 0;  /* the cap's offer row, counted from the list's end (scrolled to the bottom: the last 7 show) */
                for (int i = 0; i < offers.size(); i++) if (dev.frosthaven.ranchercompanion.item.DrekkiItems.hatIndex(offers.get(i).getResult()) == dev.frosthaven.ranchercompanion.look.Gear.NEWS_CAP) cap = i;
                int row = 6 - (offers.size() - 1 - cap);
                SelfTest.hover(new int[]{m.getGuiLeft() + 5 + 68, m.getGuiTop() + 18 + row * 20 + 10});
            }
        }, () -> mc().screen instanceof net.minecraft.client.gui.screens.inventory.MerchantScreen);
        quiet("names_trader_gone", 10, () -> { SelfTest.close(); cmd("kill @e[tag=mail_trader]"); });
        if (net.neoforged.fml.ModList.get().isLoaded("ponder")) {
            quiet("names_ponder_open", 40, () -> dev.frosthaven.ranchercompanion.compat.ponder.DrekkiPonder.open(net.minecraft.resources.ResourceLocation.parse("rancher_companion:mailbox")));
            quiet("names_ponder_next", 5, dev.frosthaven.ranchercompanion.compat.ponder.DrekkiPonder::next);
            step("ponder_mail_courier_3", 310, () -> {}, () -> mc().screen != null && mc().screen.getClass().getSimpleName().equals("PonderUI"));
            step("ponder_mail_courier_4", 90, () -> {}, () -> mc().screen != null);
            quiet("names_ponder_close", 10, () -> mc().setScreen(null));
        }
    }
}
