package dev.frosthaven.ranchercompanion.client;

import static dev.frosthaven.ranchercompanion.client.SelfTest.close;
import static dev.frosthaven.ranchercompanion.client.SelfTest.mc;
import static dev.frosthaven.ranchercompanion.client.SelfTest.quiet;
import static dev.frosthaven.ranchercompanion.client.SelfTest.step;
import static dev.frosthaven.ranchercompanion.client.SelfTestMail.ALEX;
import static dev.frosthaven.ranchercompanion.client.SelfTestMail.gui;
import static dev.frosthaven.ranchercompanion.client.SelfTestMail.hover;
import static dev.frosthaven.ranchercompanion.client.SelfTestMail.ms;
import static dev.frosthaven.ranchercompanion.client.SelfTestMail.park;
import static dev.frosthaven.ranchercompanion.client.SelfTestMail.server;

import dev.frosthaven.ranchercompanion.block.MailMenu;
import dev.frosthaven.ranchercompanion.client.screen.MailScreen;
import dev.frosthaven.ranchercompanion.mail.Mail;
import dev.frosthaven.ranchercompanion.mail.MailRules;
import dev.frosthaven.ranchercompanion.net.MailSync;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/**
 * Letters with more attachments (0.13.1; part of `-Prancher_mailview`): a letter of 3, 6, 9, 18 and 27 stacks (a player's
 * six, quest reports beyond), the cells' own scroll bar and wheel, the Inbox rows' "+N", a shift-click that takes them all,
 * the compose view's six slots, and the biggest letter at the smallest and the biggest GUI scale.
 */
final class SelfTestMailAttach {
    private SelfTestMailAttach() {}

    private static final int[] SIZES = {3, 6, 9, 18, MailRules.SYSTEM_ATTACH};
    private static final UUID[] LETTERS = new UUID[SIZES.length];

    private static final Item[] LOOT = {Items.OAK_LOG, Items.COBBLESTONE, Items.IRON_INGOT, Items.GOLD_NUGGET, Items.WHEAT, Items.CARROT,
        Items.BONE, Items.STRING, Items.FEATHER, Items.LEATHER, Items.COPPER_INGOT, Items.FLINT, Items.REDSTONE, Items.COAL, Items.APPLE,
        Items.SPIDER_EYE, Items.GUNPOWDER, Items.SLIME_BALL, Items.AMETHYST_SHARD, Items.QUARTZ, Items.LAPIS_LAZULI, Items.EMERALD,
        Items.DIAMOND, Items.PRISMARINE_SHARD, Items.GLOWSTONE_DUST, Items.MAGMA_CREAM, Items.ENDER_PEARL};

    private static List<ItemStack> loot(int n) {
        List<ItemStack> out = new ArrayList<>();
        for (int i = 0; i < n; i++) out.add(new ItemStack(LOOT[i % LOOT.length], 1 + (i * 7) % 64));
        return out;
    }

    private static MailSync.Mail mail(UUID id) {
        return ms() == null ? null : ms().sync().letters().stream().filter(m -> m.id().equals(id)).findFirst().orElse(null);
    }

    private static boolean open(UUID id) { return ms() != null && ms().viewName().equals("LETTER") && mail(id) != null; }

    private static void scale(int n) { mc().options.guiScale().set(n); mc().resizeDisplay(); }

    static void steps() {
        quiet("attach_send", 30, () -> server(p -> {
            var e = dev.frosthaven.ranchercompanion.ranch.Ranch.roster(p.server).out(p.getUUID());
            CompoundTag look = e == null ? new CompoundTag() : e.save.copy();
            look.putInt("Stage", 3);
            for (int i = 0; i < SIZES.length; i++) {
                int n = SIZES[i];
                LETTERS[i] = n <= MailRules.PLAYER_ATTACH
                    ? Mail.testLetter(p.server, ALEX, "Alex", p.getUUID(), p.getGameProfile().getName(), n + " things from the mill.", loot(n), look, 0).id
                    : Mail.report(p.server, p.getUUID(), p.getGameProfile().getName(), Mail.PARTY, "Saffron",
                        "{\"text\":\"Home from the hills with " + n + " stacks of loot. A long walk, a good haul, and nobody hurt.\"}", loot(n), look).id;
            }
        }));
        quiet("attach_stand", 20, SelfTestMail::stand);
        quiet("attach_open_box", 30, SelfTestMail::openBox);
        step("mail_attach_inbox", 20, () -> { ms().showView("INBOX"); park(); }, () -> ms() != null && mail(LETTERS[SIZES.length - 1]) != null);
        for (int i = 0; i < SIZES.length; i++) {  /* the ids are set on the server thread when the steps run: read them then */
            int k = i, n = SIZES[i];
            step("mail_attach_" + n, 20, () -> { ms().openLetter(LETTERS[k]); park(); }, () -> open(LETTERS[k]) && mail(LETTERS[k]).items().size() == n);
            quiet("attach_back_" + n, 5, () -> ms().press("back"));
        }
        int big = SIZES.length - 1;
        step("mail_attach_27_hover", 15, () -> { ms().openLetter(LETTERS[big]); hover("cell24"); }, () -> open(LETTERS[big]) && ms().spot("cell24") == null);  /* row five: scrolled out */
        step("mail_attach_27_wheel", 15, () -> { wheelCells(-1); wheelCells(-1); wheelCells(-1); park(); }, () -> ms().cells() != null && ms().cells()[2] == 3);
        step("mail_attach_27_last_row_hover", 10, () -> hover("cell24"), () -> ms().shownTip() != null && ms().shownTip().size() >= 3);  /* the item, Click to take it, Shift-click: all */
        step("mail_attach_27_knob", 10, SelfTestMail::park, () -> ms().cellKnob() != null && ms().cellKnob()[2] == 3 && ms().cellKnob()[3] == 3);
        step("mail_attach_small_gui", 20, () -> scale(1), () -> open(LETTERS[big]));
        step("mail_attach_big_gui", 20, () -> scale(0), () -> open(LETTERS[big]));
        quiet("attach_gui_back", 10, () -> scale(2));
        step("mail_attach_take_all", 30, () -> { MailScreen.testShift = true; ms().press("cell24"); MailScreen.testShift = false; park(); },
            () -> open(LETTERS[big]) && !mail(LETTERS[big]).hasItems() && mc().player.getInventory().countItem(Items.ENDER_PEARL) > 0);
        step("mail_attach_taken_inbox", 15, () -> { ms().press("back"); park(); }, () -> ms() != null && ms().viewName().equals("INBOX"));
        /* the compose view's six slots, filled from the server's side of the window */
        step("mail_compose_six", 25, () -> {
            ms().press("write");
            ms().writeTo("Alex", "Six things for the mill.");
            park();
            server(p -> { if (p.containerMenu instanceof MailMenu m) for (int i = 0; i < m.composeSlots(); i++) m.getSlot(i).set(new ItemStack(LOOT[i], 8 + i)); });
        }, () -> ms() != null && ms().viewName().equals("COMPOSE") && ms().getMenu().composeSlots() == MailRules.PLAYER_ATTACH && ms().getMenu().getSlot(5).hasItem());
        quiet("attach_end", 10, () -> { close(); gui(true); });
    }

    /** the wheel over the letter's cells */
    private static void wheelCells(int dy) {
        var m = ms();
        if (m == null) return;
        for (int i = 0; i < MailRules.SYSTEM_ATTACH; i++) {  /* any cell shown now */
            int[] c = m.spot("cell" + i);
            if (c != null) { m.mouseScrolled(c[0], c[1], 0, dy); return; }
        }
    }
}
