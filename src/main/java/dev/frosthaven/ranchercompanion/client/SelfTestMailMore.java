package dev.frosthaven.ranchercompanion.client;

import static dev.frosthaven.ranchercompanion.client.SelfTest.cmd;
import static dev.frosthaven.ranchercompanion.client.SelfTest.mc;
import static dev.frosthaven.ranchercompanion.client.SelfTest.quiet;
import static dev.frosthaven.ranchercompanion.client.SelfTest.step;
import static dev.frosthaven.ranchercompanion.client.SelfTestMail.ALEX;
import static dev.frosthaven.ranchercompanion.client.SelfTestMail.cam;
import static dev.frosthaven.ranchercompanion.client.SelfTestMail.first;
import static dev.frosthaven.ranchercompanion.client.SelfTestMail.hover;
import static dev.frosthaven.ranchercompanion.client.SelfTestMail.mb;
import static dev.frosthaven.ranchercompanion.client.SelfTestMail.ms;
import static dev.frosthaven.ranchercompanion.client.SelfTestMail.park;
import static dev.frosthaven.ranchercompanion.client.SelfTestMail.server;

import dev.frosthaven.ranchercompanion.client.screen.HatcheryScreen;
import dev.frosthaven.ranchercompanion.client.screen.MailScreen;
import dev.frosthaven.ranchercompanion.mail.Letter;
import dev.frosthaven.ranchercompanion.mail.Mail;
import dev.frosthaven.ranchercompanion.mail.MailData;
import dev.frosthaven.ranchercompanion.mail.MailRules;
import dev.frosthaven.ranchercompanion.net.MailSync;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/**
 * The rest of the mail's pictures (SelfTestMail first): the recalled letter and the courier's run back in (frames), a send
 * and the run off (frames), a letter arriving at the player's own mailbox (the visit's frames and the chat line), the
 * "Delivered by" details with the model following the pointer, the roster row of the courier, the Permissions grid's
 * Mail column, a full Inbox, a returned letter, the trader with no hats, the hire's reason after Dismiss, the Ponder
 * scenes (with -PwithPonder), and the login line after a relog.
 */
final class SelfTestMailMore {
    private SelfTestMailMore() {}

    /** a letter kept between steps (the server's object; read on the server thread only) */
    private static Letter held;

    static void steps(BlockPos o, BlockPos hatch) {
        double mx = mb.getX() + 0.5, my = mb.getY(), mz = mb.getZ() + 0.5;
        /* the camera for the runs: beside the line the courier runs along (out of the mailbox's front, south) */
        Runnable side = () -> { cmd("gamemode spectator"); SelfTestMail.gui(false); cam(mx + 6.5, my + 0.2, mz + 4.5, 90, 8); };
        /* the recall: the letter back in the Inbox, the courier running back in */
        quiet("mail_recall_stand", 20, SelfTestMail::stand);
        quiet("mail_recall_open", 30, SelfTestMail::openBox);
        quiet("mail_recall_view", 15, () -> { ms().showView("SENT"); park(); });
        step("mail_window_sent_recall_hover", 10, () -> hover("recall0"), () -> ms() != null && ms().shownTip() != null);
        quiet("mail_recall_press", 2, () -> { park(); ms().press("recall0"); });
        quiet("mail_recall_close", 3, () -> { SelfTest.close(); side.run(); });
        step("courier_return_1_poof_in", 4, () -> {}, () -> MailPuppets.shown() > 0);
        step("courier_return_2_fading_in", 30, () -> {}, () -> MailPuppets.shown() > 0);
        step("courier_return_3_nearly_there", 30, () -> {}, () -> true);
        step("courier_return_4_back", 40, () -> {}, () -> SelfTest.pup() != null);
        quiet("mail_recalled_stand", 20, SelfTestMail::stand);
        quiet("mail_recalled_open", 30, SelfTestMail::openBox);
        step("mail_window_recalled", 15, SelfTestMail::park, () -> ms() != null && first(MailSync.Mail.INBOX) != null && first(MailSync.Mail.INBOX).has(MailSync.Mail.RETURNED));
        step("mail_window_recalled_letter", 15, () -> { ms().openFirst(); park(); }, () -> ms() != null && ms().viewName().equals("LETTER"));
        /* a send with the courier home: the run off */
        quiet("mail_send2_write", 20, () -> { ms().press("back"); ms().press("write"); ms().writeTo("Alex", "The mill wheel is fixed! Biscuit carried the pins."); });
        quiet("mail_send2_press", 2, () -> { park(); ms().press("send"); });
        quiet("mail_send2_close", 2, () -> { SelfTest.close(); side.run(); });
        step("courier_runoff_1_start", 2, () -> {}, () -> MailPuppets.shown() > 0);
        step("courier_runoff_2_mid_fade", 28, () -> {}, () -> MailPuppets.shown() > 0);
        step("courier_runoff_3_nearly_gone", 30, () -> {}, () -> true);
        step("courier_runoff_4_poof", 28, () -> {}, () -> true);
        /* a letter to the player arrives: the sender's courier visits (a mature in a top hat), the chat line */
        quiet("mail_incoming", 20, () -> server(p -> {
            var e = dev.frosthaven.ranchercompanion.ranch.Ranch.roster(p.server).of(p.getUUID()).get(0);
            net.minecraft.nbt.CompoundTag save = e.save.copy();
            save.putInt("Hat", 9); save.putInt("Stage", 3); save.putInt("Line", 8 + 3);
            save.putString("CustomName", Component.Serializer.toJson(Component.literal("Clover"), p.registryAccess()));
            held = Mail.testLetter(p.server, ALEX, "Alex", p.getUUID(), p.getGameProfile().getName(), "The foal loved the hat. Here is a little something for Biscuit.",
                List.of(new ItemStack(Items.SWEET_BERRIES, 12)), save, 100000);
        }));
        quiet("mail_incoming_cam", 10, () -> { SelfTest.close(); side.run(); mc().gui.getChat().clearMessages(false); });
        quiet("mail_incoming_now", 1, () -> server(p -> { held.arriveTick = Mail.now(p.server); Mail.tick(p.server); }));
        step("courier_arrival_1_poof_in", 4, () -> {}, () -> MailPuppets.shown() > 0);
        step("courier_arrival_2_fading_in", 40, () -> {}, () -> MailPuppets.shown() > 0);
        step("courier_arrival_3_at_mailbox", 70, () -> {}, () -> MailPuppets.shown() > 0);
        step("courier_arrival_4_running_off", 90, () -> {}, () -> true);
        step("mail_chat_arrival", 20, () -> { SelfTestMail.gui(true); cam(mx, my, mz + 3, 180, 25); }, () -> true);
        /* the letter and its courier's details, the model following the pointer */
        quiet("mail_incoming_stand", 20, SelfTestMail::stand);
        quiet("mail_incoming_open", 30, SelfTestMail::openBox);
        quiet("mail_incoming_letter", 15, () -> { ms().openFirst(); park(); });
        step("mail_view_popup_details_left", 20, () -> { ms().press("view"); MailScreen.testMouse = new int[]{ms().getGuiLeft() - 80, ms().getGuiTop() + 40}; }, () -> ms() != null && ms().infoOpen());
        step("mail_view_popup_details_right", 10, () -> MailScreen.testMouse = new int[]{ms().getGuiLeft() + 320, ms().getGuiTop() + 120}, () -> ms() != null && ms().infoOpen());
        step("mail_view_popup_stats", 10, () -> { ms().infoView("STATS"); park(); }, () -> ms() != null && ms().infoOpen());
        quiet("mail_view_close", 10, () -> { ms().infoView("DETAILS"); SelfTest.close(); });
        /* the courier's roster row at its hatchery, and the Permissions grid (no Mail column since 0.11.2) */
        quiet("mail_grant", 20, () -> server(p -> {
            var here = dev.frosthaven.ranchercompanion.ranch.Roster.at(p.level(), hatch);
            var g = dev.frosthaven.ranchercompanion.ranch.Grants.get(p.server);
            g.add(p.getUUID(), ALEX, "Alex", here);
            g.groups(p.getUUID(), ALEX, dev.frosthaven.ranchercompanion.ranch.Access.Group.CARE.bit);
            dev.frosthaven.ranchercompanion.ranch.GrantEdits.sync(p.server, p.getUUID());  /* the window's list, as an edit sends it */
        }));
        quiet("mail_hatchery_stand", 20, () -> { cmd("gamemode creative"); SelfTestMail.calm(); cam(hatch.getX() - 2.5, hatch.getY(), hatch.getZ() + 0.5, -90, 70); });
        step("roster_mail_courier", 30, () -> { SelfTest.select(8); SelfTest.useOn(hatch, Direction.WEST); HatcheryScreen.testMouse = new int[]{2, 2}; },
            () -> mc().screen instanceof HatcheryScreen);
        step("permissions_no_mail_column", 20, () -> { if (mc().screen instanceof HatcheryScreen h) h.press("perms"); },
            () -> mc().screen instanceof HatcheryScreen h && h.permissionsOpen());
        quiet("mail_perms_close", 10, () -> { HatcheryScreen.testMouse = null; SelfTest.close(); });
        /* a returned letter (7 days unopened) with its chat line, then a full Inbox */
        quiet("mail_expire", 30, () -> { SelfTestMail.gui(true); mc().gui.getChat().clearMessages(false); server(p -> {
            for (Letter l : MailData.get(p.server).sent(p.getUUID())) {
                l.arriveTick = Mail.now(p.server);
                Mail.tick(p.server);
                l.sentWall = System.currentTimeMillis() - MailRules.EXPIRE_MS - 1000;
            }
            Mail.tick(p.server);
        }); });
        step("mail_chat_returned", 10, () -> cam(mx, my, mz + 3, 180, 25), () -> true);
        quiet("mail_returned_stand", 20, SelfTestMail::stand);
        quiet("mail_returned_open", 30, SelfTestMail::openBox);
        step("mail_window_returned", 15, SelfTestMail::park, () -> ms() != null && first(MailSync.Mail.INBOX) != null && first(MailSync.Mail.INBOX).has(MailSync.Mail.RETURNED));
        quiet("mail_fill", 30, () -> { SelfTest.close(); server(p -> {
            for (int i = MailData.get(p.server).held(p.getUUID()); i < MailRules.INBOX_CAP; i++)
                Mail.testLetter(p.server, ALEX, "Alex", p.getUUID(), p.getGameProfile().getName(), "Letter " + i, List.of(new ItemStack(Items.PAPER)), null, 0);
        }); });
        quiet("mail_full_open", 30, SelfTestMail::openBox);
        step("mail_window_inbox_full", 15, SelfTestMail::park, () -> ms() != null && ms().sync().held() >= MailRules.INBOX_CAP);
        /* Dismiss, and the Hire's reason while the drekki is home */
        step("mail_window_dismissed_hire_reason", 30, () -> { ms().press("dismiss"); hover("hire"); },
            () -> ms() != null && ms().sync().courierState() == MailSync.NONE && ms().shownTip() != null);
        quiet("mail_dismiss_close", 10, SelfTest::close);
        /* an old wandering trader's hat offer is gone once opened (hats come from adventures now) */
        quiet("mail_trader", 30, () -> {
            cmd("summon wandering_trader " + (mx + 3) + " " + my + " " + (mz + 3) + " {NoAI:1b,Tags:[\"mail_trader\"]}");
            server(p -> { for (var e : p.serverLevel().getAllEntities()) if (e instanceof net.minecraft.world.entity.npc.WanderingTrader w && w.getTags().contains("mail_trader"))
                w.getOffers().add(new net.minecraft.world.item.trading.MerchantOffer(new net.minecraft.world.item.trading.ItemCost(Items.EMERALD, 12),
                    dev.frosthaven.ranchercompanion.item.DrekkiItems.hatStack(dev.frosthaven.ranchercompanion.look.Gear.NEWS_CAP), 3, 1, 0.05f)); });
            cam(mx + 1.5, my, mz + 1.5, 135, 20);
        });
        step("trader_offers_cap", 30, () -> {
            for (var e : mc().level.entitiesForRendering()) if (e instanceof net.minecraft.world.entity.npc.WanderingTrader w) { mc().gameMode.interact(mc().player, w, net.minecraft.world.InteractionHand.MAIN_HAND); break; }
            SelfTestMail.calm();
        }, () -> mc().screen instanceof net.minecraft.client.gui.screens.inventory.MerchantScreen m && m.getMenu().getOffers().stream()
            .noneMatch(of -> dev.frosthaven.ranchercompanion.item.DrekkiItems.hatIndex(of.getResult()) > 0));
        step("trader_offers_cap_scrolled", 10, () -> {  /* the list's end, where hats once sat */
            if (mc().screen instanceof net.minecraft.client.gui.screens.inventory.MerchantScreen m) m.mouseScrolled(m.getGuiLeft() + 50, m.getGuiTop() + 60, 0, -20);
        }, () -> mc().screen instanceof net.minecraft.client.gui.screens.inventory.MerchantScreen);
        quiet("mail_trader_gone", 10, () -> { SelfTest.close(); cmd("kill @e[tag=mail_trader]"); });
        /* dyed mailboxes (Shane: the trim in the drekki blocks' purple, dyed as they are): blue and lime, flag up and down, a
           red one with its flag up, a blue mailbox beside a blue hatchery and trough; the player's own dyed by the real use */
        BlockPos dye = o.offset(-8, 0, 3);
        quiet("mail_dye_row", 30, () -> {
            String[] row = {"color=12,flag=false", "color=12,flag=true", "color=6,flag=false", "color=6,flag=true", "color=15,flag=true"};
            for (int i = 0; i < row.length; i++) cmd("setblock " + SelfTest.at(dye.offset(i * 2, 0, 0)) + " rancher_companion:mailbox[facing=south," + row[i] + "]");
            cmd("setblock " + SelfTest.at(dye.offset(2, 0, -4)) + " rancher_companion:hatchery[facing=south,color=12]");
            cmd("setblock " + SelfTest.at(dye.offset(0, 0, -4)) + " rancher_companion:mailbox[facing=south,color=12,flag=true]");
            cmd("setblock " + SelfTest.at(dye.offset(4, 0, -4)) + " rancher_companion:trough[facing=south,color=12]");
        });
        SelfTestMail.world("mailbox_dyed_row", () -> cam(dye.getX() + 4.5, dye.getY() + 0.4, dye.getZ() + 5.5, 180, 12), true);
        SelfTestMail.world("mailbox_dyed_red_flag_up", () -> cam(dye.getX() + 8.5 + 1.2, dye.getY() - 0.2, dye.getZ() + 2.4, 155, 6), true);
        SelfTestMail.world("mailbox_dyed_red_flag_up_side", () -> cam(dye.getX() + 8.5 + 2.6, dye.getY() - 0.2, dye.getZ() + 0.5, 90, 6), true);
        SelfTestMail.world("mailbox_beside_hatchery_same_dye", () -> cam(dye.getX() + 2.5, dye.getY() + 0.6, dye.getZ() - 0.5, 180, 15), true);
        quiet("mail_dye_own_stand", 20, () -> { cmd("gamemode creative"); SelfTest.hotbar(4, "minecraft:magenta_dye"); cam(mx, my, mz + 2.5, 180, 30); });
        step("mailbox_dyed_by_use", 30, () -> { SelfTest.select(4); SelfTest.useOn(mb, Direction.SOUTH); SelfTestMail.gui(false); },
            () -> mc().level.getBlockState(mb).getValue(dev.frosthaven.ranchercompanion.block.MailboxBlock.COLOR) == 3);
        quiet("mail_dyed_items", 20, () -> { cmd("gamemode survival"); cmd("clear @s"); SelfTest.hotbar(0, "rancher_companion:mailbox");
            SelfTest.hotbar(1, "rancher_companion:mailbox[minecraft:block_state={color:\"12\"}]"); SelfTest.hotbar(2, "rancher_companion:mailbox[minecraft:block_state={color:\"15\"}]"); });
        step("mailbox_item_inventory_dyed", 20, () -> {
            var inv = new net.minecraft.client.gui.screens.inventory.InventoryScreen(mc().player);
            mc().setScreen(inv);
            SelfTestMail.calm();
            SelfTest.hover(new int[]{inv.getGuiLeft() + 8 + 18 + 8, inv.getGuiTop() + 142 + 8});
        }, () -> mc().screen instanceof net.minecraft.client.gui.screens.inventory.InventoryScreen);
        quiet("mail_dyed_items_close", 10, () -> { SelfTest.close(); cmd("gamemode creative"); });
        /* the Ponder scenes, every text step (-PwithPonder), the item's "Hold W to Ponder" line and the Ponder index */
        if (net.neoforged.fml.ModList.get().isLoaded("ponder")) {
            quiet("ponder_tooltip_setup", 20, () -> { cmd("gamemode survival"); cmd("clear @s"); SelfTest.hotbar(0, "rancher_companion:mailbox"); });
            step("ponder_mailbox_tooltip", 20, () -> {
                var inv = new net.minecraft.client.gui.screens.inventory.InventoryScreen(mc().player);
                mc().setScreen(inv);
                SelfTestMail.calm();
                SelfTest.hover(new int[]{inv.getGuiLeft() + 8 + 8, inv.getGuiTop() + 142 + 8});
            }, () -> mc().screen instanceof net.minecraft.client.gui.screens.inventory.InventoryScreen);
            quiet("ponder_tooltip_close", 10, () -> { SelfTest.close(); cmd("gamemode creative"); });
            step("ponder_index", 40, dev.frosthaven.ranchercompanion.compat.ponder.DrekkiPonder::openIndex, () -> mc().screen != null);
            quiet("ponder_mail_open", 40, () -> dev.frosthaven.ranchercompanion.compat.ponder.DrekkiPonder.open(net.minecraft.resources.ResourceLocation.parse("rancher_companion:mailbox")));
            int[][] at = {{60, 100, 100, 110, 100, 110}, {70, 130, 110, 90, 100, 60, 100, 100}, {40, 50, 40, 50, 100, 100, 100, 100}};
            String[] names = {"link", "courier", "receive"};
            for (int sc = 0; sc < at.length; sc++) {
                int k = sc;
                if (sc > 0) quiet("ponder_mail_next_" + sc, 5, dev.frosthaven.ranchercompanion.compat.ponder.DrekkiPonder::next);
                for (int i = 0; i < at[sc].length; i++)
                    step("ponder_mail_" + names[k] + "_" + (i + 1), at[sc][i], () -> {}, () -> mc().screen != null && mc().screen.getClass().getSimpleName().equals("PonderUI"));
            }
            quiet("ponder_mail_close", 10, () -> mc().setScreen(null));
        }
        /* the login line: leave and come back with unread mail */
        quiet("mail_relog", 80, () -> {
            SelfTest.reopen = mc().getSingleplayerServer().getWorldPath(net.minecraft.world.level.storage.LevelResource.ROOT).toAbsolutePath().normalize().getFileName().toString();
            mc().level.disconnect();
            mc().disconnect(new net.minecraft.client.gui.screens.TitleScreen());
        });
        SelfTest.stepUntil("mail_chat_login", 60, 20, () -> SelfTestMail.gui(true), () -> mc().player != null && mc().gui.getChat() != null);
        SelfTestMail.listBar();
    }
}
