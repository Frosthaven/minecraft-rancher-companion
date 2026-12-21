package dev.frosthaven.ranchercompanion.client;

import static dev.frosthaven.ranchercompanion.client.SelfTest.close;
import static dev.frosthaven.ranchercompanion.client.SelfTest.cmd;
import static dev.frosthaven.ranchercompanion.client.SelfTest.quiet;
import static dev.frosthaven.ranchercompanion.client.SelfTest.step;
import static dev.frosthaven.ranchercompanion.client.SelfTestMail.ALEX;
import static dev.frosthaven.ranchercompanion.client.SelfTestMail.cam;
import static dev.frosthaven.ranchercompanion.client.SelfTestMail.first;
import static dev.frosthaven.ranchercompanion.client.SelfTestMail.gui;
import static dev.frosthaven.ranchercompanion.client.SelfTestMail.hover;
import static dev.frosthaven.ranchercompanion.client.SelfTestMail.mb;
import static dev.frosthaven.ranchercompanion.client.SelfTestMail.ms;
import static dev.frosthaven.ranchercompanion.client.SelfTestMail.park;
import static dev.frosthaven.ranchercompanion.client.SelfTestMail.server;

import dev.frosthaven.ranchercompanion.look.Lineage;
import dev.frosthaven.ranchercompanion.mail.Mail;
import dev.frosthaven.ranchercompanion.net.MailSync;
import java.util.List;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/**
 * The letter's courier link and the Benefactor's courier in the real game (`./gradlew runSelfTestMail -Prancher_mailview`;
 * Shane, 2026-12-20): Lucy's visit at the mailbox (frames, then each side of her head: the left eye Deep, the right Aero),
 * her letters with and without items and her details (frames for the Glitch effect, each eye, Stats, Traits: six traits
 * and the Horizons slot), a letter from Alex delivered by Clover (a Basalt: an effect a player can get) with the courier's mini model,
 * its hover (a name with formatting codes) and the details, the window's own courier (Here, its hover and details) and, after a send, Away and
 * the Sent letter "Carried by" it. Then bigger letters (SelfTestMailAttach).
 */
final class SelfTestMailView {
    private SelfTestMailView() {}

    /** letters kept between steps (set on the server thread, read later on the client's) */
    private static volatile UUID lucyLetter, alexLetter;

    private static int basalt() {
        for (int i = Lineage.BLOODLINES; i < Lineage.COUNT; i++) if (Lineage.of(i).name().equals("Basalt")) return i;
        return Lineage.BLOODLINES;
    }

    private static boolean letterOpen() { return ms() != null && ms().viewName().equals("LETTER"); }

    private static void esc() { if (ms() != null) ms().keyPressed(org.lwjgl.glfw.GLFW.GLFW_KEY_ESCAPE, 0, 0); }

    static void steps(BlockPos o) {
        SelfTestMail.setup(o);
        double mx = mb.getX() + 0.5, my = mb.getY(), mz = mb.getZ() + 0.5;
        /* Lucy's visit: a second Benefactor letter while the player watches the mailbox from its east */
        SelfTest.stepUntil("mail_welcome_visit_over", 20, 30, () -> {}, () -> MailPuppets.shown() == 0);  /* the welcome's own visit (at the placing) ends first */
        quiet("lucy_cam", 40, () -> { close(); gui(false); cmd("gamemode spectator"); cam(mx + 6.0, my + 2.2, mz + 1.5, 104, 16); });
        quiet("lucy_send", 2, () -> server(p -> lucyLetter = Mail.testBenefactor(p.server, p, new ItemStack(dev.frosthaven.ranchercompanion.item.DrekkiItems.WHISTLE.get())).id));
        for (int i = 1; i <= 8; i++) step("mail_lucy_visit_" + i, 9, () -> {}, () -> true);
        quiet("lucy_visit_close", 60, () -> {});
        /* a close look at her face at the mailbox: the left eye Deep, the right Aero (a visit alone, no letter) */
        quiet("lucy_face_send", 2, () -> server(p -> Mail.testVisit(p.server, p)));
        SelfTest.stepUntil("lucy_face_waits", 1, 120, () -> {}, () -> MailPuppets.firstWaiting() != null);
        step("mail_lucy_visit_left_eye", 6, () -> face(55), () -> MailPuppets.firstWaiting() != null);  /* her left side: the Deep eye */
        step("mail_lucy_visit_right_eye", 6, () -> face(-55), () -> MailPuppets.firstWaiting() != null);  /* her right side: the Aero eye */
        quiet("lucy_face_close", 60, () -> {});
        /* her letter: with its whistle, then (taken) without items, then her details */
        quiet("view_stand", 20, SelfTestMail::stand);
        quiet("view_open_box", 30, SelfTestMail::openBox);
        step("mail_lucy_letter_items", 20, () -> { ms().openLetter(lucyLetter); park(); }, SelfTestMailView::letterOpen);
        step("mail_lucy_letter_name_hover", 10, () -> hover("view"), () -> ms() != null && ms().shownTip() != null);
        step("mail_lucy_letter_no_items", 25, () -> { park(); ms().press("cell0"); }, () -> letterOpen() && !ms().sync().letters().stream().filter(m -> m.id().equals(lucyLetter)).findFirst().orElseThrow().hasItems());
        step("mail_lucy_inspect_1", 15, () -> { ms().press("view"); pointAway(); }, () -> ms() != null && ms().infoOpen());
        step("mail_lucy_inspect_2", 3, () -> {}, () -> ms().infoOpen());
        step("mail_lucy_inspect_3", 3, () -> {}, () -> ms().infoOpen());
        step("mail_lucy_inspect_left_eye", 10, () -> ms().pointAtInfoModel(30, -24), () -> ms().infoOpen());  /* turned to show her left eye (Deep), then her right (Aero) */
        step("mail_lucy_inspect_right_eye", 10, () -> ms().pointAtInfoModel(-30, -24), () -> ms().infoOpen());
        step("mail_lucy_inspect_stats", 10, () -> ms().infoView("STATS"), () -> ms().infoOpen());
        step("mail_lucy_inspect_traits", 10, () -> ms().infoView("TRAITS"), () -> ms().infoOpen() && lucyAsSent());
        quiet("lucy_inspect_details", 5, () -> { ms().infoView("DETAILS"); esc(); });
        /* the welcome (old format: a Benefactor letter keeps no courier), its whistle taken: bare, still Delivered by Lucy */
        step("mail_lucy_welcome_letter", 20, () -> { ms().press("back"); ms().showView("QUEST"); var l = ms().sync().letters().stream().filter(m -> !m.id().equals(lucyLetter) && m.has(MailSync.Mail.LORE)).findFirst(); l.ifPresent(m -> ms().openLetter(m.id())); park(); }, SelfTestMailView::letterOpen);
        step("mail_lucy_welcome_no_items", 25, () -> { park(); ms().press("cell0"); }, SelfTestMailView::letterOpen);
        quiet("view_close1", 10, () -> { close(); gui(false); });
        /* a letter from Alex delivered by Clover, a Basalt Mature in a top hat with iron barding */
        quiet("view_from_alex", 30, () -> server(p -> {
            var e = dev.frosthaven.ranchercompanion.ranch.Ranch.roster(p.server).out(p.getUUID());
            net.minecraft.nbt.CompoundTag save = e == null ? new net.minecraft.nbt.CompoundTag() : e.save.copy();
            save.putInt("Hat", 1); save.putInt("Stage", 3); save.putInt("Line", basalt());
            save.putInt("Barding", dev.frosthaven.ranchercompanion.item.Barding.IRON.gearIndex()); save.putInt("Dye", -1); save.putInt("Dye2", -1);
            save.putString("CustomName", Component.Serializer.toJson(dev.frosthaven.ranchercompanion.ranch.Names.parse("\u00a76\u00a7lClo\u00a7bver"), p.registryAccess()));  /* a name with formatting codes */
            alexLetter = Mail.testLetter(p.server, ALEX, "Alex", p.getUUID(), p.getGameProfile().getName(),
                "Found these by the river, thought of your ranch. Come by the mill when you can, the new foal wants to meet your drekki!",
                List.of(new ItemStack(Items.MELON_SEEDS, 16), new ItemStack(Items.GOLDEN_CARROT, 5)), save, 0).id;
        }));
        quiet("view_stand2", 20, SelfTestMail::stand);
        quiet("view_open_box2", 30, SelfTestMail::openBox);
        step("mail_player_letter", 20, () -> { ms().showView("INBOX"); ms().openLetter(alexLetter); park(); }, SelfTestMailView::letterOpen);
        step("mail_player_letter_name_hover", 10, () -> hover("view"), () -> ms() != null && ms().shownTip() != null);
        step("mail_player_letter_inspect_1", 15, () -> { ms().press("view"); pointAway(); }, () -> ms() != null && ms().infoOpen());
        step("mail_player_letter_inspect_2", 3, () -> {}, () -> ms().infoOpen());
        quiet("view_alex_close", 5, SelfTestMailView::esc);
        step("mail_player_letter_delete_hover", 10, () -> hover("action"), () -> ms() != null && ms().shownTip() != null);
        quiet("view_close2", 10, () -> { close(); gui(false); });
        /* the hire: Biscuit comes along onto its bedding, Hire; the bar's own courier */
        quiet("view_call", 40, () -> server(p -> dev.frosthaven.ranchercompanion.ranch.Follow.setStay(p, false)));
        quiet("view_walk", 80, () -> { cmd("gamemode creative"); cmd("setblock " + SelfTest.at(mb.west(2)) + " rancher_companion:straw_bedding"); cam(mx + 1.5, my, mz + 2.5, 160, 30); });
        quiet("view_mature", 20, () -> SelfTest.life(d -> {  /* a Mature in a saddlebag: the bag slot's own tooltip */
            d.setLook(3, d.line(), d.diet(), d.astral(), d.horn());
            d.setAccessory(new ItemStack(dev.frosthaven.ranchercompanion.item.DrekkiItems.BAGS.get(1).get()));
            d.applyStageHealth(true);
            dev.frosthaven.ranchercompanion.ranch.Ranch.touch(d);
        }));
        quiet("view_open_hire", 30, SelfTestMail::openBox);
        step("mail_hire", 30, () -> { park(); ms().press("hire"); }, () -> ms() != null && ms().sync().courierState() == MailSync.HOME);
        step("mail_own_courier_here", 10, SelfTestMail::park, () -> ms() != null && ms().sync().courierState() == MailSync.HOME);
        step("mail_own_courier_here_hover", 10, () -> hover("courier"), () -> ms() != null && ms().shownTip() != null);
        step("mail_own_courier_here_inspect", 15, () -> { ms().press("courier"); pointAway(); }, () -> ms() != null && ms().infoOpen());
        quiet("view_here_close", 5, SelfTestMailView::esc);
        /* the hired courier's own screen: its bag slot shows the saddlebag's tooltip, and the bag stays on */
        quiet("view_bag_close", 60, () -> { close(); gui(true); });
        step("mail_courier_screen", 30, () -> {
            var d = SelfTest.pup();
            if (d == null) return;
            SelfTest.select(8);
            cam(d.getX() + 1.8, d.getY(), d.getZ() + 1.8, 135, 25);
            SelfTest.mc().player.lookAt(net.minecraft.commands.arguments.EntityAnchorArgument.Anchor.EYES, d.position().add(0, d.getBbHeight() / 2, 0));
            SelfTestFixes.click(d, false);
        }, () -> SelfTest.ds() != null && SelfTest.ds().getMenu().courierBag());
        step("mail_courier_bag_tooltip", 15, () -> SelfTest.hoverSpot("gear_slot2"),
            () -> SelfTest.ds() != null && SelfTest.ds().shownTip() == null && SelfTest.ds().getMenu().slots.get(2).getItem().is(dev.frosthaven.ranchercompanion.item.DrekkiItems.BAGS.get(1).get()));
        step("mail_courier_bag_stays", 20, () -> {
            var sc = SelfTest.ds();
            SelfTest.mc().gameMode.handleInventoryMouseClick(sc.getMenu().containerId, 2, 0, net.minecraft.world.inventory.ClickType.PICKUP, SelfTest.mc().player);
            SelfTest.mc().gameMode.handleInventoryMouseClick(sc.getMenu().containerId, 2, 0, net.minecraft.world.inventory.ClickType.QUICK_MOVE, SelfTest.mc().player);
        }, () -> SelfTest.ds() != null && SelfTest.ds().getMenu().getCarried().isEmpty() && SelfTest.ds().getMenu().slots.get(2).hasItem());
        quiet("view_bag_done", 10, () -> { close(); gui(false); });
        quiet("view_stand3", 20, SelfTestMail::stand);
        quiet("view_open_box3", 30, SelfTestMail::openBox);
        /* a send: the courier away; the Sent letter carried by it */
        quiet("view_write", 20, () -> { park(); ms().press("write"); ms().writeTo("Alex", "Thank you for the seeds! Biscuit says hello."); });
        step("mail_sent_letter", 40, () -> { park(); ms().press("send"); }, () -> ms() != null && ms().viewName().equals("SENT") && first(MailSync.Mail.SENT) != null);
        step("mail_sent_letter_open", 15, () -> { ms().openFirst(); park(); }, SelfTestMailView::letterOpen);
        step("mail_own_courier_away", 15, () -> { ms().press("back"); ms().showView("INBOX"); park(); }, () -> ms() != null && ms().sync().courierState() == MailSync.AWAY);
        step("mail_own_courier_away_hover", 10, () -> hover("courier"), () -> ms() != null && ms().shownTip() != null);
        step("mail_own_courier_away_inspect", 15, () -> { ms().press("courier"); pointAway(); }, () -> ms() != null && ms().infoOpen());
        quiet("view_end", 10, () -> { esc(); close(); gui(true); });
        SelfTestMailAttach.steps();
    }

    /** her letter's courier as the client got it: the left eye Deep, the right Aero, her six traits in order, the Horizons slot */
    private static boolean lucyAsSent() {
        var look = ms().sync().letters().stream().filter(m -> m.id().equals(lucyLetter)).findFirst().orElseThrow().courier();
        return look.getInt("Astral") == dev.frosthaven.ranchercompanion.look.Astral.DEEP && look.getInt("Astral2") == dev.frosthaven.ranchercompanion.look.Astral.AERO && dev.frosthaven.ranchercompanion.mail.MailLook.horizons(look)
            && dev.frosthaven.ranchercompanion.mail.MailLook.traits(look).equals(dev.frosthaven.ranchercompanion.mail.Lucy.TRAITS);
    }

    /** the camera in front of the waiting run's face, turned by this many degrees about her (0 = straight on) */
    private static void face(float turn) {
        double[] w = MailPuppets.firstWaiting();
        if (w == null) return;
        float yaw = (float) w[3] + turn;  /* the way she faces, turned */
        double r = Math.toRadians(yaw), dist = 3.2;
        double cx = w[0] - Math.sin(r) * dist, cz = w[2] + Math.cos(r) * dist;  /* Minecraft's forward is (-sin, cos) */
        cam(cx, w[1] - 0.3, cz, yaw + 180, 0);  /* eyes at her head's height (the player's eyes are 1.62 above its feet) */
    }

    /** the pointer left of the window: nothing hovered, the details' model turned toward it a little */
    private static void pointAway() { var m = ms(); if (m != null) dev.frosthaven.ranchercompanion.client.screen.MailScreen.testMouse = new int[]{m.getGuiLeft() - 80, m.getGuiTop() + 40}; }
}
