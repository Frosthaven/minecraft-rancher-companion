package dev.frosthaven.ranchercompanion.client;

import static dev.frosthaven.ranchercompanion.client.SelfTest.close;
import static dev.frosthaven.ranchercompanion.client.SelfTest.cmd;
import static dev.frosthaven.ranchercompanion.client.SelfTest.hotbar;
import static dev.frosthaven.ranchercompanion.client.SelfTest.mc;
import static dev.frosthaven.ranchercompanion.client.SelfTest.quiet;
import static dev.frosthaven.ranchercompanion.client.SelfTest.select;
import static dev.frosthaven.ranchercompanion.client.SelfTest.step;
import static dev.frosthaven.ranchercompanion.client.SelfTest.useOn;

import com.mojang.authlib.GameProfile;
import dev.frosthaven.ranchercompanion.block.DrekkiBlocks;
import dev.frosthaven.ranchercompanion.block.MailboxBlock;
import dev.frosthaven.ranchercompanion.client.screen.MailScreen;
import dev.frosthaven.ranchercompanion.mail.Mail;
import dev.frosthaven.ranchercompanion.net.MailSync;
import dev.frosthaven.ranchercompanion.ranch.Ranch;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/**
 * The mail in the real game (`./gradlew runSelfTestMail`; spec, Mail): the mailbox placed by the real use (the welcome
 * letter, the flag up and the marker), its pictures in both states by day and night and beside the hatchery, the window's
 * views (the Benefactor's letter, archived into Quest; a letter from Alex with three items and "Delivered by"), the hire,
 * the courier in its News Cap, the compose view with the name popup, Send through the real slots, the Sent view with
 * Recall, the view drop-down. Each step logs PASS or FAIL and takes a screenshot. {@link SelfTestMailMore} takes the rest.
 */
final class SelfTestMail {
    private SelfTestMail() {}

    static final UUID ALEX = UUID.nameUUIDFromBytes("OfflinePlayer:Alex".getBytes(StandardCharsets.UTF_8));
    static BlockPos mb;

    static MailScreen ms() { return mc().screen instanceof MailScreen s ? s : null; }

    /** the flag this player sees (their own unread state, MailFlag; MailMarker.up) */
    static boolean flag() { return mc().level.getBlockEntity(mb) instanceof dev.frosthaven.ranchercompanion.block.MailboxBlockEntity be && MailMarker.up(be); }

    /** the camera: the player put at a spot looking a way (creative flight keeps it there) */
    static void cam(double x, double y, double z, float yaw, float pitch) { cmd("tp @s " + x + " " + y + " " + z + " " + yaw + " " + pitch); }

    static void gui(boolean shown) { mc().options.hideGui = !shown; }

    static void server(java.util.function.Consumer<net.minecraft.server.level.ServerPlayer> f) {
        var s = mc().getSingleplayerServer();
        UUID me = mc().player.getUUID();
        if (s != null) s.execute(() -> { var p = s.getPlayerList().getPlayer(me); if (p != null) f.accept(p); });
    }

    static MailSync.Mail first(int view) {
        var m = ms();
        if (m == null || m.sync() == null) return null;
        for (var x : m.sync().letters()) if (x.in(view)) return x;
        return null;
    }

    static void hover(String spot) { var m = ms(); if (m != null && m.spot(spot) != null) MailScreen.testMouse = m.spot(spot); }

    static void park() { MailScreen.testMouse = new int[]{2, 2}; }

    /** one wheel notch over the window's text (negative: down) */
    static void wheel(int dy) { var m = ms(); if (m != null) m.mouseScrolled(m.getGuiLeft() + 100, m.getGuiTop() + 60, 0, dy); }

    /** the open letter is longer than its page, scrolled to line at (-1: the end), and its widest line ends at least 4 px
     *  before the scroll bar; logs the numbers */
    static boolean bar(int at) {
        var m = ms();
        int[] t = m == null ? null : m.letterText();
        if (t == null) return false;
        int end = t[1] - t[2];
        dev.frosthaven.ranchercompanion.RancherCompanion.LOG.info("[selftest] letter text: scroll {} of {}, {} lines, {} shown, widest line ends at {}, knob at {}", t[0], end, t[1], t[2], t[3], t[4]);
        return t[1] > t[2] && t[0] == (at < 0 ? end : at) && t[3] <= t[4] - 4;
    }

    static void openBox() { select(8); calm(); useOn(mb, Direction.SOUTH); }

    /** no chat, toasts or HUD in a window's picture (a screen still draws with the HUD hidden) */
    static void calm() { mc().gui.getChat().clearMessages(false); mc().getToasts().clear(); gui(false); }

    /** stand by the mailbox looking at the ground: the window over a calm background */
    static void stand() { cmd("gamemode creative"); calm(); cam(mb.getX() + 0.5, mb.getY(), mb.getZ() + 2.5, 180, 80); }

    /** the window's shown scroll bar: the list's or the open letter's */
    static final SelfTestScrollBars.Bar BAR = new SelfTestScrollBars.Bar(SelfTestMail::ms, () -> ms().knob(), a -> MailScreen.testMouse = a);

    /** a long Inbox (ten more letters from Alex): its bar dragged; a press on a row's last pixel beside the bar (4 px left of
     *  the knob) opens that letter */
    static void listBar() {
        quiet("mail_list_letters", 30, () -> { stand(); server(p -> {
            for (int i = 0; i < 10; i++)
                Mail.testLetter(p.server, ALEX, "Alex", p.getUUID(), p.getGameProfile().getName(), "Letter " + (i + 1) + " of a long list.", List.of(), new net.minecraft.nbt.CompoundTag(), 0);
        }); });
        step("mail_list_long", 30, () -> { openBox(); park(); }, () -> ms() != null && ms().viewName().equals("INBOX") && ms().knob() != null);
        SelfTestScrollBars.steps("mail_list", BAR);
        SelfTestScrollBars.besides("mail_list_row_beside_bar", BAR, 4, () -> ms() != null && ms().viewName().equals("LETTER"));
        quiet("mail_list_end", 10, () -> { close(); gui(true); });
    }

    static void steps(BlockPos o, BlockPos hatch) {
        setup(o);
        double mx = mb.getX() + 0.5, my = mb.getY(), mz = mb.getZ() + 0.5;
        stepFlag("mail_welcome_flag_up", true);
        /* the mailbox with new mail: flag up, the marker, from three sides and at night */
        world("mailbox_flag_up_front", () -> cam(mx, my, mz + 2.6, 180, 22), true);
        world("mailbox_flag_up_side", () -> cam(mx - 2.6, my, mz, -90, 22), true);
        world("mailbox_flag_up_far", () -> cam(mx + 3, my + 3, mz + 10, 163, 16), true);
        world("mailbox_marker_close", () -> cam(mx + 1.1, my - 0.2, mz + 1.9, 150, -8), true);
        world("mailbox_marker_far", () -> cam(mx, my + 1, mz + 16, 180, 5), true);
        quiet("mail_night", 30, () -> cmd("time set 18000"));
        world("mailbox_night_flag_up", () -> cam(mx + 1.5, my + 0.4, mz + 3.2, 155, 16), true);
        quiet("mail_day", 30, () -> cmd("time set 1000"));
        /* the window: the Benefactor's letter in the Inbox, opened, archived into Quest */
        quiet("mail_stand", 20, SelfTestMail::stand);
        step("mail_window_inbox_lore", 30, () -> { openBox(); park(); }, () -> ms() != null && first(MailSync.Mail.INBOX) != null && first(MailSync.Mail.INBOX).has(MailSync.Mail.LORE));
        step("mail_window_benefactor_letter", 20, () -> { ms().openFirst(); park(); }, () -> ms() != null && ms().viewName().equals("LETTER"));
        step("mail_window_archive_hover", 15, () -> hover("action"), () -> ms() != null && ms().shownTip() != null);
        SelfTestScrollBars.steps("mail_letter", BAR);  /* the letter's knob dragged (Shane, 2026-12-20: "i cant actually drag it") */
        /* the long letter's scroll bar (Shane, 2026-12-20): at the top, one notch down, then the end; the text ends 4 px before it */
        step("mail_window_letter_bar_top", 10, SelfTestMail::park, () -> bar(0));
        step("mail_window_letter_bar_middle", 10, () -> wheel(-1), () -> bar(3));
        step("mail_window_benefactor_letter_scrolled", 10, () -> { park(); wheel(-1); wheel(-1); }, () -> bar(-1));
        step("mail_window_whistle_taken", 20, () -> { park(); ms().press("cell0"); },
            () -> ms() != null && first(MailSync.Mail.INBOX) != null && !first(MailSync.Mail.INBOX).hasItems()
                && mc().player.getInventory().contains(new ItemStack(dev.frosthaven.ranchercompanion.item.DrekkiItems.WHISTLE.get())) && bar(-1));
        step("mail_window_bare_letter_bar_top", 10, () -> { wheel(1); wheel(1); wheel(1); }, () -> bar(0));
        step("mail_window_inbox_empty", 25, () -> { park(); ms().press("action"); }, () -> ms() != null && first(MailSync.Mail.INBOX) == null && !flag());
        step("mail_window_quest", 15, () -> { ms().showView("QUEST"); park(); }, () -> ms() != null && first(MailSync.Mail.QUEST) != null && first(MailSync.Mail.QUEST).has(MailSync.Mail.ARCHIVED));
        step("mail_window_quest_letter", 15, () -> { ms().openFirst(); park(); }, () -> ms() != null && ms().viewName().equals("LETTER"));
        quiet("mail_close1", 15, () -> { close(); gui(false); });
        /* no new mail: the flag down, no marker */
        world("mailbox_flag_down_front", () -> cam(mx, my, mz + 2.6, 180, 22), false);
        world("mailbox_flag_down_side", () -> cam(mx - 2.6, my, mz, -90, 22), false);
        world("mailbox_flag_down_far", () -> cam(mx + 3, my + 3, mz + 10, 163, 16), false);
        world("mailbox_beside_hatchery", () -> cam(o.getX() + 4.5, o.getY() + 0.6, o.getZ() + 5.5, 147, 14), false);
        /* a letter from Alex with three items, carried by Alex's courier (a copy of Biscuit's look in a top hat) */
        quiet("mail_from_alex", 30, () -> server(p -> {
            var e = Ranch.roster(p.server).out(p.getUUID());
            net.minecraft.nbt.CompoundTag save = e == null ? new net.minecraft.nbt.CompoundTag() : e.save.copy();
            save.putInt("Hat", 1);
            save.putString("CustomName", net.minecraft.network.chat.Component.Serializer.toJson(Component.literal("Clover"), p.registryAccess()));
            save.putInt("Stage", 3); save.putInt("Line", 8 + 3);
            Mail.testLetter(p.server, ALEX, "Alex", p.getUUID(), p.getGameProfile().getName(),
                "Found these by the river, thought of your ranch. The melon seeds came up fine last spring. Come by the mill when you can, the new foal wants to meet your drekki!",
                List.of(new ItemStack(Items.MELON_SEEDS, 16), new ItemStack(Items.GOLDEN_CARROT, 5), new ItemStack(Items.NAME_TAG)), save, 0);
        }));
        stepFlag("mail_alex_flag_up", true);
        quiet("mail_stand2", 20, SelfTestMail::stand);
        step("mail_window_inbox_with_mail", 30, () -> { openBox(); park(); }, () -> ms() != null && first(MailSync.Mail.INBOX) != null && first(MailSync.Mail.INBOX).hasItems());
        step("mail_window_letter_open", 20, () -> { ms().openFirst(); park(); },
            () -> ms() != null && ms().viewName().equals("LETTER") && first(MailSync.Mail.INBOX).has(MailSync.Mail.OPENED) && !flag());
        step("mail_window_take_hover", 10, () -> hover("cell1"), () -> ms() != null && ms().shownTip() != null);
        step("mail_window_view_dropdown_open", 15, () -> { park(); ms().press("views"); }, () -> ms() != null);
        quiet("mail_dropdown_close", 10, () -> ms().press("views"));
        /* the hire: Biscuit comes along, the window's Hire */
        quiet("mail_call", 40, () -> { close(); server(p -> dev.frosthaven.ranchercompanion.ranch.Follow.setStay(p, false)); });
        quiet("mail_walk", 80, () -> { cmd("setblock " + SelfTest.at(mb.west(2)) + " rancher_companion:straw_bedding"); cam(mx + 1.5, my, mz + 2.5, 160, 30); });  /* the courier's bedding (hire needs it within 2 blocks) */
        quiet("mail_open_hire", 30, SelfTestMail::openBox);
        step("mail_window_hire_empty", 15, () -> hover("hire"), () -> ms() != null && ms().sync().courierState() == MailSync.NONE);
        step("mail_window_hired", 30, () -> { park(); ms().press("hire"); }, () -> ms() != null && ms().sync().courierState() == MailSync.HOME);
        step("mail_window_courier_hover", 10, () -> hover("courier"), () -> ms() != null && ms().shownTip() != null);
        quiet("mail_close2", 20, () -> { close(); gui(false); });
        world("courier_news_cap", () -> {  /* in front of its face, looking back at it */
            var c = SelfTest.pup();
            if (c == null) return;
            double a = Math.toRadians(c.getYHeadRot());
            cam(c.getX() - Math.sin(a) * 1.5, c.getY() - 0.85, c.getZ() + Math.cos(a) * 1.5, c.getYHeadRot() + 180, 8);
        }, false);
        /* the cap against other hats, on a Fledgling and a Mature (display drekki, no owner): front, side, three-quarter */
        BlockPos row = o.offset(4, 0, -7);
        quiet("mail_hat_row", 30, () -> server(p -> {
            int[][] looks = {{2, 20}, {2, 9}, {3, 1}, {3, 20}};  /* stage, hat: the caps at both ends (their side views), a cowboy hat, a top hat */
            for (int i = 0; i < looks.length; i++) {
                var d = dev.frosthaven.ranchercompanion.RancherCompanion.DREKKI.get().create(p.serverLevel());
                d.setLook(looks[i][0], 4 + 2, 1, dev.frosthaven.ranchercompanion.look.Astral.SOLAR, 1);
                d.setGear(looks[i][1], 0, -1);
                d.setNoAi(true);
                d.setAnim(dev.frosthaven.ranchercompanion.look.Anim.IDLE, 0);
                d.addTag("mail_hat_row");
                d.moveTo(row.getX() + 0.5 + i * 1.6, row.getY(), row.getZ() + 0.5, 0, 0);
                d.setYBodyRot(0); d.setYHeadRot(0);
                p.serverLevel().addFreshEntity(d);
            }
        }));
        double rx = row.getX() + 0.5 + 2.4, rz = row.getZ() + 0.5;
        world("news_cap_front", () -> cam(rx, row.getY() - 0.6, rz + 4.2, 180, 6), false);
        world("news_cap_side_fledgling", () -> cam(row.getX() + 0.5 - 2.2, row.getY() - 1.0, rz, -90, 6), false);
        world("news_cap_side_mature", () -> cam(row.getX() + 0.5 + 3 * 1.6 + 3.2, row.getY() - 0.5, rz, 90, 6), false);
        world("news_cap_three_quarter", () -> cam(rx + 3.2, row.getY() - 0.4, rz + 3.6, 138, 8), false);
        quiet("mail_hat_row_gone", 10, () -> server(p -> {  /* listed first: a discard inside the entity iteration skips the next entity */
            java.util.List<net.minecraft.world.entity.Entity> hats = new java.util.ArrayList<>();
            for (var e : p.serverLevel().getAllEntities()) if (e.getTags().contains("mail_hat_row")) hats.add(e);
            hats.forEach(net.minecraft.world.entity.Entity::discard); }));
        /* compose: To through the name popup, the text, three items through the real slots (number keys), Send */
        quiet("mail_items", 20, () -> { hotbar(1, "minecraft:bread 6"); hotbar(2, "minecraft:emerald 3"); hotbar(3, "rancher_companion:straw_hat"); stand(); });
        quiet("mail_open_compose", 30, SelfTestMail::openBox);
        step("mail_window_compose", 20, () -> { park(); ms().press("write"); }, () -> ms() != null && ms().viewName().equals("COMPOSE"));
        step("mail_window_compose_picker", 15, () -> { ms().press("to"); ms().type("Alex"); }, () -> ms() != null && ms().naming());
        step("mail_window_compose_filled", 30, () -> {
            ms().enter();
            ms().type("Thank you for the seeds! Biscuit says hello. Here is some bread for the mill crew and a hat for the foal.");
            var sc = ms();
            for (int i = 0; i < 3; i++) mc().gameMode.handleInventoryMouseClick(sc.getMenu().containerId, i, i + 1, ClickType.SWAP, mc().player);
            park();
        }, () -> ms() != null && !ms().getMenu().composeEmpty() && ms().sync().lookState() == dev.frosthaven.ranchercompanion.mail.MailSyncs.LOOK_NO_MAILBOX);
        step("mail_window_compose_to_hover", 10, () -> hover("to"), () -> ms() != null && ms().shownTip() != null);
        step("mail_window_compose_minutes_hover", 10, () -> hover("minutes"), () -> ms() != null && ms().shownTip() != null && ms().shownTip().size() == 2);
        step("mail_window_sent", 40, () -> { park(); ms().press("send"); },
            () -> ms() != null && ms().viewName().equals("SENT") && first(MailSync.Mail.SENT) != null && first(MailSync.Mail.SENT).has(MailSync.Mail.IN_FLIGHT));
        step("mail_window_sent_letter", 15, () -> { ms().openFirst(); park(); }, () -> ms() != null && ms().viewName().equals("LETTER"));
        quiet("mail_m2_end", 20, () -> { close(); gui(true); });
        /* the recipe in a crafting table (no recipe viewer in the dev run) and the item in the inventory */
        BlockPos table = o.offset(2, 0, -6);
        quiet("mail_recipe_setup", 30, () -> {
            cmd("gamemode survival");
            cmd("clear @s");
            cmd("setblock " + SelfTest.at(table) + " crafting_table");
            String[] items = {"rancher_companion:rancher_planks", "rancher_companion:rancher_planks", "rancher_companion:rancher_planks", "rancher_companion:rancher_planks",
                "minecraft:iron_ingot", "minecraft:chest", "minecraft:stick"};
            for (int i = 0; i < items.length; i++) hotbar(i, items[i]);
            cam(table.getX() + 0.5, table.getY(), table.getZ() + 2.5, 180, 40);
        });
        quiet("mail_recipe_open", 30, () -> { select(8); useOn(table, Direction.UP); calm(); });
        step("mailbox_recipe", 30, () -> {
            if (!(mc().screen instanceof net.minecraft.client.gui.screens.inventory.CraftingScreen c)) return;
            int[][] put = {{1, 0}, {3, 1}, {4, 2}, {6, 3}, {2, 4}, {5, 5}, {8, 6}};  /* grid slot, hotbar: PIP / PCP / .S. */
            for (int[] x : put) mc().gameMode.handleInventoryMouseClick(c.getMenu().containerId, x[0], x[1], ClickType.SWAP, mc().player);
            SelfTest.hover(new int[]{c.getGuiLeft() + 124 + 8, c.getGuiTop() + 35 + 8});
        }, () -> mc().screen instanceof net.minecraft.client.gui.screens.inventory.CraftingScreen c && c.getMenu().getSlot(0).getItem().is(DrekkiBlocks.MAILBOX.get().asItem()));
        quiet("mail_inventory_setup", 20, () -> { close(); cmd("clear @s"); hotbar(0, "rancher_companion:mailbox"); });
        step("mailbox_item_inventory", 20, () -> {
            var inv = new net.minecraft.client.gui.screens.inventory.InventoryScreen(mc().player);
            mc().setScreen(inv);
            calm();
            SelfTest.hover(new int[]{inv.getGuiLeft() + 8 + 8, inv.getGuiTop() + 142 + 8});
        }, () -> mc().screen instanceof net.minecraft.client.gui.screens.inventory.InventoryScreen);
        quiet("mail_inventory_close", 10, () -> { SelfTest.close(); cmd("gamemode creative"); });
        SelfTestMailMore.steps(o, hatch);
    }

    /** Alex known to this world, the pup Biscuit (a Fledgling with a satchel, Speed A) told to stay, the mailbox placed by
     *  the real use (the welcome comes): every mail self test starts here */
    static void setup(BlockPos o) {
        mb = o.offset(-2, 0, -4);
        quiet("mail_setup", 40, () -> {
            close();
            cmd("time set 1000");
            cmd("tp @s " + (o.getX() + 6.5) + " " + o.getY() + " " + (o.getZ() + 6.5) + " 0 20");
            server(p -> {
                if (p.server.getProfileCache() != null) p.server.getProfileCache().add(new GameProfile(ALEX, "Alex"));
                dev.frosthaven.ranchercompanion.mail.MailData.get(p.server).known(ALEX, "Alex");  /* as Alex's login would: mail names come from the mod's own map */
                try {  /* Alex has joined this world (a playerdata file): mail may go to Alex */
                    var dir = p.server.getWorldPath(net.minecraft.world.level.storage.LevelResource.PLAYER_DATA_DIR);
                    java.nio.file.Files.createDirectories(dir);
                    net.minecraft.nbt.NbtIo.writeCompressed(new net.minecraft.nbt.CompoundTag(), dir.resolve(ALEX + ".dat"));
                } catch (java.io.IOException e) { dev.frosthaven.ranchercompanion.RancherCompanion.LOG.warn("[selftest] no Alex", e); }
            });
            /* the pup a Fledgling with a satchel: a courier to hire later */
            SelfTest.life(d -> {
                d.setCustomName(Component.literal("Biscuit"));
                d.setLook(2, 4 + 2, 1, dev.frosthaven.ranchercompanion.look.Astral.SOLAR, 1);
                d.setAccessory(new ItemStack(dev.frosthaven.ranchercompanion.item.DrekkiItems.BAGS.get(0).get()));
                d.life.ranks = new int[]{2, 3, 2, 2};
                d.ranksChanged();
                d.applyStageHealth(true);
                Ranch.touch(d);
            });
        });
        quiet("mail_pup_stays", 30, () -> server(p -> dev.frosthaven.ranchercompanion.ranch.Follow.setStay(p, true)));
        quiet("mail_face_north", 20, () -> cam(o.getX() + 0.5 - 2, o.getY(), o.getZ() + 0.5 - 2, 180, 50));
        step("mail_place", 30, () -> { hotbar(0, "rancher_companion:mailbox"); select(0); useOn(mb.below(), Direction.UP); },
            () -> mc().level.getBlockState(mb).is(DrekkiBlocks.MAILBOX.get()));
    }

    /** a picture of the world with the HUD hidden; checks the flag */
    static void world(String name, Runnable camera, boolean up) {
        quiet(name + "_cam", 30, () -> { close(); gui(false); cmd("gamemode spectator"); camera.run(); });
        step(name, 10, () -> {}, () -> flag() == up);
    }

    static void stepFlag(String name, boolean up) {
        SelfTest.stepUntil(name, 30, 10, () -> {}, () -> flag() == up);
    }
}
