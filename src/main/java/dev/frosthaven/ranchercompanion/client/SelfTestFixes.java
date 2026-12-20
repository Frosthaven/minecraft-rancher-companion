package dev.frosthaven.ranchercompanion.client;

import static dev.frosthaven.ranchercompanion.client.SelfTest.close;
import static dev.frosthaven.ranchercompanion.client.SelfTest.cmd;
import static dev.frosthaven.ranchercompanion.client.SelfTest.hotbar;
import static dev.frosthaven.ranchercompanion.client.SelfTest.mc;
import static dev.frosthaven.ranchercompanion.client.SelfTest.quiet;
import static dev.frosthaven.ranchercompanion.client.SelfTest.select;
import static dev.frosthaven.ranchercompanion.client.SelfTest.step;
import static dev.frosthaven.ranchercompanion.client.SelfTest.useOn;
import static dev.frosthaven.ranchercompanion.client.SelfTestMail.ms;
import static dev.frosthaven.ranchercompanion.client.SelfTestMail.park;
import static dev.frosthaven.ranchercompanion.client.SelfTestMail.server;

import com.mojang.authlib.GameProfile;
import dev.frosthaven.ranchercompanion.block.DrekkiBlocks;
import dev.frosthaven.ranchercompanion.client.screen.HatcheryScreen;
import dev.frosthaven.ranchercompanion.client.screen.TroughScreen;
import dev.frosthaven.ranchercompanion.entity.DrekkiEntity;
import dev.frosthaven.ranchercompanion.mail.Mail;
import dev.frosthaven.ranchercompanion.net.MailSync;
import dev.frosthaven.ranchercompanion.ranch.Ranch;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/**
 * The 0.11.8 fixes in the real game (`./gradlew runSelfTestFixes`): the mail list and an open letter at every GUI scale the
 * window allows, with a 16-character sender, three items and the Sent view's Recall (the items never under the state word);
 * Reply on a player's letter (filled To) and none on the Benefactor's; the trough's one-word diet label for all four
 * diets; the hatchery's Add player popup with name suggestions; the roster eye toggled on a drekki that is out; the mail
 * courier's plain click (its screen), sneak click (a pet) and its bag slot's hover. Each step logs PASS or FAIL and takes a
 * screenshot. -Drancher_companion.selftest.fixes.sections=a+b runs only those sections (mail, trough, perms, eye, courier,
 * tomb: 0.11.12, a decorative tombstone's message styled for a viewer, its codes only while it is edited).
 */
final class SelfTestFixes {
    private SelfTestFixes() {}

    static final String LONG = "Shadow_Hunter_99";
    static final UUID LONG_ID = UUID.nameUUIDFromBytes(("OfflinePlayer:" + LONG).getBytes(StandardCharsets.UTF_8));
    private static volatile UUID fromLong;
    private static final String SECTIONS = System.getProperty("rancher_companion.selftest.fixes.sections", "");

    private static boolean on(String s) { return SECTIONS.isEmpty() || java.util.Arrays.asList(SECTIONS.split("\\+")).contains(s); }

    /** the window's scale: 1 up to the largest this window allows (auto) */
    private static int maxScale() { return mc().getWindow().calculateScale(0, mc().isEnforceUnicode()); }

    private static void scale(int n) { mc().options.guiScale().set(n); mc().resizeDisplay(); }

    private static HatcheryScreen hs() { return mc().screen instanceof HatcheryScreen s ? s : null; }

    /** a click on the drekki as the game makes it: INTERACT_AT, then INTERACT when the first did nothing */
    static void click(DrekkiEntity d, boolean sneak) {
        var p = mc().player;
        boolean was = p.input.shiftKeyDown;
        p.input.shiftKeyDown = sneak;  /* a LocalPlayer's sneak is its input's (the packet's secondary action reads it) */
        var hit = new net.minecraft.world.phys.EntityHitResult(d, d.position().add(0, d.getBbHeight() / 2, 0));
        var r = mc().gameMode.interactAt(p, d, hit, InteractionHand.MAIN_HAND);
        if (!r.consumesAction()) mc().gameMode.interact(p, d, InteractionHand.MAIN_HAND);
        p.input.shiftKeyDown = was;
    }

    static void steps(BlockPos o, BlockPos hatch) {
        BlockPos mb = o.offset(-2, 0, -4);
        SelfTestMail.mb = mb;
        quiet("fix_setup", 40, () -> {
            close();
            cmd("time set 1000");
            server(p -> {
                for (var who : new Object[][]{{SelfTestMail.ALEX, "Alex"}, {LONG_ID, LONG}}) {
                    UUID id = (UUID) who[0]; String name = (String) who[1];
                    if (p.server.getProfileCache() != null) p.server.getProfileCache().add(new GameProfile(id, name));
                    dev.frosthaven.ranchercompanion.mail.MailData.get(p.server).known(id, name);
                    try {
                        var dir = p.server.getWorldPath(net.minecraft.world.level.storage.LevelResource.PLAYER_DATA_DIR);
                        java.nio.file.Files.createDirectories(dir);
                        net.minecraft.nbt.NbtIo.writeCompressed(new net.minecraft.nbt.CompoundTag(), dir.resolve(id + ".dat"));
                    } catch (java.io.IOException e) { dev.frosthaven.ranchercompanion.RancherCompanion.LOG.warn("[selftest] no player file", e); }
                }
            });
            SelfTest.life(d -> {  /* a Fledgling with a satchel: the courier to hire */
                d.setCustomName(net.minecraft.network.chat.Component.literal("Biscuit"));
                d.setLook(2, 4 + 2, 1, dev.frosthaven.ranchercompanion.look.Astral.SOLAR, 1);
                d.setAccessory(new ItemStack(dev.frosthaven.ranchercompanion.item.DrekkiItems.BAGS.get(0).get()));
                d.applyStageHealth(true);
                Ranch.touch(d);
            });
        });
        quiet("fix_pup_stays", 30, () -> server(p -> dev.frosthaven.ranchercompanion.ranch.Follow.setStay(p, true)));
        quiet("fix_face", 20, () -> SelfTestMail.cam(o.getX() + 0.5 - 2, o.getY(), o.getZ() + 0.5 - 2, 180, 50));
        step("fix_mailbox_placed", 30, () -> { hotbar(0, "rancher_companion:mailbox"); select(0); useOn(mb.below(), Direction.UP); },
            () -> mc().level.getBlockState(mb).is(DrekkiBlocks.MAILBOX.get()));
        if (on("mail")) mail();
        if (on("trough")) trough(o);
        if (on("perms")) perms(hatch);
        if (on("eye")) eye(hatch);
        if (on("courier")) courier(mb);
        if (on("tomb")) tomb(o);
        quiet("fix_end", 10, () -> { close(); scale(0); SelfTestMail.gui(true); });
    }

    /** item 2 and 7: letters with a 16-character sender and three items, in the Inbox and the Sent view (Recall beside the
     *  state word), opened, Reply, and the Benefactor's letter without it; each at every scale */
    private static void mail() {
        quiet("fix_letters", 30, () -> server(p -> {
            var e = Ranch.roster(p.server).out(p.getUUID());
            var save = e == null ? new net.minecraft.nbt.CompoundTag() : e.save.copy();
            String me = p.getGameProfile().getName();
            List<ItemStack> three = List.of(new ItemStack(Items.MELON_SEEDS, 16), new ItemStack(Items.GOLDEN_CARROT, 5), new ItemStack(Items.NAME_TAG));
            String text = "A long letter to fill the page: ".repeat(8).trim();
            Mail.testLetter(p.server, SelfTestMail.ALEX, "Alex", p.getUUID(), me, "One thing for you.", List.of(new ItemStack(Items.APPLE)), save, 0);
            fromLong = Mail.testLetter(p.server, LONG_ID, LONG, p.getUUID(), me, text, three, save, 0).id;
            Mail.testLetter(p.server, p.getUUID(), me, LONG_ID, LONG, "Three things back.", three, save, 0);  /* Sent: Delivered with Recall */
            Mail.testLetter(p.server, p.getUUID(), me, SelfTestMail.ALEX, "Alex", "Still flying.", three, save, 6000);  /* Sent: in flight with Recall */
            Mail.testLetter(p.server, p.getUUID(), me, SelfTestMail.ALEX, "Alex", "Read already.", List.of(), save, 0);
        }));
        quiet("fix_mail_stand", 20, SelfTestMail::stand);
        step("fix_mail_open", 30, () -> { SelfTestMail.openBox(); park(); }, () -> ms() != null && ms().sync() != null && fromLong != null && ms().sync().letters().stream().anyMatch(m -> m.id().equals(fromLong)));
        for (int s = 1; s <= 4; s++) {
            int n = s;
            quiet("fix_scale" + n, 15, () -> { if (n <= maxScale()) scale(n); });
            step("fix_mail_inbox_scale" + n, 15, () -> { ms().showView("INBOX"); park(); }, () -> n > maxScale() || ms() != null && ms().viewName().equals("INBOX"));
            step("fix_mail_sent_scale" + n, 15, () -> { ms().showView("SENT"); park(); }, () -> n > maxScale() || ms() != null && ms().viewName().equals("SENT"));
            step("fix_mail_letter_reply_scale" + n, 15, () -> { ms().showView("INBOX"); ms().openLetter(fromLong); park(); },
                () -> n > maxScale() || ms() != null && ms().viewName().equals("LETTER") && ms().spot("reply") != null);
        }
        quiet("fix_scale_auto", 15, () -> scale(0));
        step("fix_mail_reply_hover", 15, () -> SelfTestMail.hover("reply"), () -> ms() != null && ms().shownTip() != null && ms().shownTip().get(0).getString().contains(LONG));
        step("fix_mail_reply_compose", 20, () -> { park(); ms().press("reply"); },
            () -> ms() != null && ms().viewName().equals("COMPOSE") && LONG.equals(ms().composeTo()));
        quiet("fix_mail_back", 10, () -> { ms().press("back"); ms().press("back"); park(); });
        step("fix_mail_benefactor_no_reply", 20, () -> {
            var b = ms().sync().letters().stream().filter(m -> m.has(MailSync.Mail.LORE) || !m.lore().isEmpty()).findFirst().orElse(null);
            if (b != null) ms().openLetter(b.id());
            SelfTestMail.hover("reply");
        }, () -> ms() != null && ms().viewName().equals("LETTER") && (ms().shownTip() == null || ms().shownTip().stream().noneMatch(c -> c.getString().startsWith("Write back"))));
        quiet("fix_mail_close", 10, () -> { close(); park(); });
    }

    /** item 6: the trough's top right label for each diet */
    private static void trough(BlockPos o) {
        BlockPos t = o.offset(-3, 0, 3);
        String[][] foods = {{"minecraft:beef", "Raw"}, {"minecraft:cooked_beef", "Cooked"}, {"minecraft:wheat", "Seed"}, {"minecraft:potato", "Root"}};
        for (String[] f : foods) {
            quiet("fix_trough_" + f[1], 25, () -> { close(); cmd("setblock " + SelfTest.at(t) + " air"); cmd("setblock " + SelfTest.at(t) + " rancher_companion:trough"); hotbar(4, f[0] + " 16");
                cmd("tp @s " + (o.getX() + 0.5) + " " + o.getY() + " " + (o.getZ() + 0.5) + " 135 45"); SelfTestMail.calm(); });
            quiet("fix_trough_open_" + f[1], 20, () -> { select(8); useOn(t, Direction.UP); });
            for (int s = 1; s <= 4; s++) {
                int n = s;
                step("fix_trough_" + f[1].toLowerCase(java.util.Locale.ROOT) + "_scale" + n, 20, () -> {
                    if (n <= maxScale()) scale(n);
                    if (mc().screen instanceof TroughScreen ts && !ts.getMenu().slots.get(0).hasItem())
                        mc().gameMode.handleInventoryMouseClick(ts.getMenu().containerId, ts.getMenu().slots.size() - 9 + 4, 0, ClickType.QUICK_MOVE, mc().player);
                }, () -> n > maxScale() || mc().screen instanceof TroughScreen ts && ts.getMenu().lineDiet() != null && ts.getMenu().lineDiet().label.equals(f[1]));
            }
            quiet("fix_trough_scale_auto_" + f[1], 5, () -> scale(0));
        }
        quiet("fix_trough_done", 10, () -> { close(); cmd("setblock " + SelfTest.at(t) + " air"); });
    }

    /** item 5: Add player opens the plain name popup with suggestions (the mail's To popup) */
    private static void perms(BlockPos hatch) {
        quiet("fix_perms_near", 20, () -> { close(); cmd("tp @s " + (hatch.getX() - 2.5) + " " + hatch.getY() + " " + (hatch.getZ() + 0.5) + " -90 30"); SelfTestMail.calm(); });
        step("fix_perms_hatchery", 30, () -> { select(8); useOn(hatch, Direction.NORTH); }, () -> hs() != null && hs().sites() != null);
        step("fix_perms_window", 20, () -> { HatcheryScreen.testMouse = new int[]{2, 2}; hs().press("perms"); }, () -> hs() != null && hs().permissionsOpen());
        for (int s = 1; s <= 4; s++) {
            int n = s;
            step("fix_perms_add_suggest_scale" + n, 20, () -> {
                if (n <= maxScale()) scale(n);
                if (!hs().naming()) hs().press("perms_add");
                hs().type("");
                hs().type("S");
            }, () -> n > maxScale() || hs() != null && hs().naming());
        }
        quiet("fix_perms_scale_auto", 5, () -> scale(0));
        quiet("fix_perms_close", 10, () -> { HatcheryScreen.testMouse = null; close(); });
    }

    /** item 4: the eye on a drekki that is out (with the player, told to stay) toggles, both ways */
    private static void eye(BlockPos hatch) {
        quiet("fix_eye_near", 20, () -> { close(); cmd("tp @s " + (hatch.getX() - 2.5) + " " + hatch.getY() + " " + (hatch.getZ() + 0.5) + " -90 30"); SelfTestMail.calm(); });
        step("fix_eye_hatchery", 30, () -> { select(8); useOn(hatch, Direction.NORTH); }, () -> hs() != null && hs().spot("roweye0") != null);
        step("fix_eye_away_hover", 15, () -> HatcheryScreen.testMouse = hs().spot("roweye0"), () -> hs() != null && hs().shownTip() != null);
        step("fix_eye_away_hidden", 30, () -> hs().press("roweye0"), () -> onServer(s -> {
            var e = Ranch.roster(s).out(mc().player.getUUID());
            return e != null && e.hidden;
        }));
        step("fix_eye_away_hidden_hover", 15, () -> HatcheryScreen.testMouse = hs().spot("roweye0"), () -> hs() != null && hs().shownTip() != null && hs().shownTip().get(0).getString().startsWith("Hidden"));
        step("fix_eye_away_shown", 30, () -> hs().press("roweye0"), () -> onServer(s -> {
            var e = Ranch.roster(s).out(mc().player.getUUID());
            return e != null && !e.hidden;
        }) && SelfTest.pup() != null);
        quiet("fix_eye_close", 10, () -> { HatcheryScreen.testMouse = null; close(); });
    }

    /** items 1 and 3: the courier hired by the window's Hire; a plain click opens its screen, a sneak click pets it, its bag
     *  slot says why it stays */
    private static void courier(BlockPos mb) {
        double mx = mb.getX() + 0.5, my = mb.getY(), mz = mb.getZ() + 0.5;
        quiet("fix_courier_call", 40, () -> { close(); server(p -> dev.frosthaven.ranchercompanion.ranch.Follow.setStay(p, false)); });
        quiet("fix_courier_bed", 80, () -> { cmd("setblock " + SelfTest.at(mb.west(2)) + " rancher_companion:straw_bedding"); SelfTestMail.cam(mx + 1.5, my, mz + 2.5, 160, 30); });
        quiet("fix_courier_open", 30, SelfTestMail::openBox);
        step("fix_courier_hired", 40, () -> { park(); ms().press("hire"); }, () -> ms() != null && ms().sync().courierState() == MailSync.HOME);
        quiet("fix_courier_settle", 80, () -> { close(); SelfTestMail.gui(true); });
        step("fix_courier_plain_click_screen", 30, () -> {
            DrekkiEntity d = SelfTest.pup();
            if (d == null) return;
            select(8);
            mc().player.lookAt(net.minecraft.commands.arguments.EntityAnchorArgument.Anchor.EYES, d.position().add(0, d.getBbHeight() / 2, 0));
            click(d, false);
        }, () -> SelfTest.ds() != null && SelfTest.ds().getMenu().drekki != null && SelfTest.ds().getMenu().courierBag());
        step("fix_courier_bag_hover", 15, () -> SelfTest.hoverSpot("gear_slot2"), () -> SelfTest.ds() != null && SelfTest.ds().shownTip() == null);  /* the bag's own tooltip (0.11.18) */
        step("fix_courier_bag_stays", 20, () -> {
            var sc = SelfTest.ds();
            mc().gameMode.handleInventoryMouseClick(sc.getMenu().containerId, 2, 0, ClickType.PICKUP, mc().player);
            mc().gameMode.handleInventoryMouseClick(sc.getMenu().containerId, 2, 0, ClickType.QUICK_MOVE, mc().player);
        }, () -> SelfTest.ds() != null && SelfTest.ds().getMenu().getCarried().isEmpty() && SelfTest.ds().getMenu().slots.get(2).hasItem()
            && onServer(s -> courierWearsBag(s)));
        quiet("fix_courier_close", 10, () -> { dev.frosthaven.ranchercompanion.client.screen.DrekkiScreen.testMouse = null; close(); });
        if (net.neoforged.fml.ModList.get().isLoaded("haven_create_ui_ux")) hints();
        step("fix_courier_sneak_pet", 15, () -> {
            DrekkiEntity d = SelfTest.pup();
            if (d == null) return;
            dev.frosthaven.ranchercompanion.RancherCompanion.LOG.info("[selftest] courier before the sneak click: client job {}", d.job());
            click(d, true);
        }, () -> SelfTest.ds() == null && SelfTest.pup() != null && SelfTest.pup().petTicks() > 0 && onServer(s -> courierWearsBag(s)));
    }

    /** the hotbar mod's key hints on the hired courier (haven-create-ui-ux 1.7.9): the screen is named once. An empty
     *  hand shows it on use and Pet on sneak + use; an item shows it on use only; food it takes now (the courier hurt for
     *  the check) shows Feed on use and no screen row. At a Create job (the courier's job switched for the check) the
     *  plain use is Create's: an empty hand shows only Pet, an item the screen on sneak + use */
    private static void hints() {
        String inv = "Drekki inventory[key.use]", invSneak = "Drekki inventory[key.sneak+key.use]", pet = "Pet[key.sneak+key.use]", feed = "Feed[key.use]";
        quiet("fix_hint_aim", 10, () -> { close(); SelfTestMail.gui(true); select(8); aim(); });
        SelfTest.stepUntil("fix_hint_courier_empty_hand", 10, 6, SelfTestFixes::aim, () -> { var r = hintRows(); return r.contains(inv) && r.contains(pet) && screenRows(r) == 1; });
        quiet("fix_hint_stick", 10, () -> { hotbar(7, "minecraft:stick"); select(7); });
        SelfTest.stepUntil("fix_hint_courier_item", 10, 6, SelfTestFixes::aim, () -> { var r = hintRows(); return r.contains(inv) && screenRows(r) == 1 && !r.contains(pet); });
        quiet("fix_hint_hurt", 20, () -> { courierHealth(-4); hotbar(6, courierFood()); select(6); });
        SelfTest.stepUntil("fix_hint_courier_food", 10, 6, SelfTestFixes::aim, () -> { var r = hintRows(); return r.contains(feed) && screenRows(r) == 0; });
        quiet("fix_hint_create_job", 10, () -> { courierHealth(0); select(8); setJob(dev.frosthaven.ranchercompanion.ranch.Seats.EMPLOYED); });
        SelfTest.stepUntil("fix_hint_create_job_empty_hand", 10, 6, SelfTestFixes::aim, () -> { var r = hintRows(); return r.contains(pet) && screenRows(r) == 0; });
        quiet("fix_hint_create_stick", 10, () -> select(7));
        SelfTest.stepUntil("fix_hint_create_job_item", 10, 6, SelfTestFixes::aim, () -> { var r = hintRows(); return r.contains(invSneak) && screenRows(r) == 1; });
        quiet("fix_hint_mail_job_back", 10, () -> { select(8); setJob(dev.frosthaven.ranchercompanion.mail.MailCourier.ROLE); });
    }

    /** how many hint rows name the drekki screen, whatever the keys */
    private static long screenRows(List<String> rows) { return rows.stream().filter(r -> r.startsWith("Drekki inventory[")).count(); }

    /** a food of the courier's own diet (the client's default lists, as the hint asks them) */
    private static String courierFood() {
        DrekkiEntity d = SelfTest.pup();
        int want = d == null ? -1 : dev.frosthaven.ranchercompanion.life.DietPick.wants(d);
        String[] foods = {"minecraft:beef", "minecraft:cooked_beef", "minecraft:wheat", "minecraft:potato"};
        for (String f : foods) {
            var diet = dev.frosthaven.ranchercompanion.FoodDiets.byDefault(new ItemStack(net.minecraft.core.registries.BuiltInRegistries.ITEM.get(net.minecraft.resources.ResourceLocation.parse(f))));
            if (diet != null && (want < 0 || diet.ordinal() == want)) return f;
        }
        return foods[0];
    }

    /** the courier's health on the server: its max plus delta (a hurt drekki takes food from the hand) */
    private static void courierHealth(float delta) {
        var s = mc().getSingleplayerServer();
        DrekkiEntity c = SelfTest.pup();
        if (s == null || c == null) return;
        UUID id = c.getUUID();
        s.execute(() -> { for (var l : s.getAllLevels()) if (l.getEntity(id) instanceof DrekkiEntity d) d.setHealth(d.getMaxHealth() + delta); });
    }

    private static void aim() {
        DrekkiEntity d = SelfTest.pup();
        if (d != null) mc().player.lookAt(net.minecraft.commands.arguments.EntityAnchorArgument.Anchor.EYES, d.getBoundingBox().getCenter());
    }

    private static void setJob(int job) {
        var s = mc().getSingleplayerServer();
        DrekkiEntity c = SelfTest.pup();
        if (s == null || c == null) return;
        UUID id = c.getUUID();
        s.execute(() -> { for (var l : s.getAllLevels()) if (l.getEntity(id) instanceof DrekkiEntity d) d.setJob(job); });
    }

    /** the hotbar mod's contextual hints now as "label[key+key]" (KeyRules.prompts, by reflection: package-private) */
    private static List<String> hintRows() {
        try {
            var m = Class.forName("dev.frosthaven.havencreateuiux.hud.KeyRules").getDeclaredMethod("prompts", net.minecraft.client.Minecraft.class, net.minecraft.client.player.LocalPlayer.class);
            m.setAccessible(true);
            List<String> out = new java.util.ArrayList<>();
            for (Object r : (List<?>) m.invoke(null, mc(), mc().player)) {
                var label = r.getClass().getDeclaredMethod("label"); label.setAccessible(true);
                var keys = r.getClass().getDeclaredMethod("keys"); keys.setAccessible(true);
                StringBuilder k = new StringBuilder();
                for (Object km : (List<?>) keys.invoke(r)) k.append(k.isEmpty() ? "" : "+").append(((net.minecraft.client.KeyMapping) km).getName());
                out.add(label.invoke(r) + "[" + k + "]");
            }
            dev.frosthaven.ranchercompanion.RancherCompanion.LOG.info("[selftest] hint rows: {}", out);
            return out;
        } catch (ReflectiveOperationException e) { dev.frosthaven.ranchercompanion.RancherCompanion.LOG.warn("[selftest] hint rows: {}", e.toString()); return List.of(); }
    }

    static final String FRIEND_TEXT = "\u00a7cRest \u00a76well, \u00a7lold friend", MY_TEXT = "\u00a7bSleep \u00a7e\u00a7otight\u00a7r, Wisp";

    private static dev.frosthaven.ranchercompanion.client.screen.TombstoneScreen ts() { return mc().screen instanceof dev.frosthaven.ranchercompanion.client.screen.TombstoneScreen t ? t : null; }

    private static String tombMessage(BlockPos t) { return mc().level.getBlockEntity(t) instanceof dev.frosthaven.ranchercompanion.block.TombstoneBlockEntity b ? b.message() : null; }

    /** 0.11.12: a decorative tombstone whose message someone else wrote (two colors and bold), opened: styled, no codes; the
     *  pencil's tip; a click on it opens the field with the codes; a new message sent with Enter shows styled again. A
     *  decorative stone has no owner (anyone may edit it), so a viewer and the writer see the same screen */
    private static void tomb(BlockPos o) {
        BlockPos t = o.offset(3, 0, -4);
        quiet("fix_tomb_setup", 20, () -> { close(); scale(0); cmd("gamemode creative"); server(p -> {
            var l = p.serverLevel();
            l.setBlock(t.below(), net.minecraft.world.level.block.Blocks.STONE.defaultBlockState(), 3);
            l.setBlock(t, DrekkiBlocks.TOMBSTONE.get().defaultBlockState(), 3);
            if (l.getBlockEntity(t) instanceof dev.frosthaven.ranchercompanion.block.TombstoneBlockEntity b) b.setMessage(FRIEND_TEXT);  /* a friend's words */
        }); SelfTestMail.calm(); SelfTestMail.cam(t.getX() + 0.5, t.getY(), t.getZ() + 2.5, 180, 80); });
        step("fix_tomb_friend_view", 30, () -> { dev.frosthaven.ranchercompanion.client.screen.TombstoneScreen.testMouse = new int[]{2, 2};
                server(p -> p.serverLevel().getBlockState(t).useWithoutItem(p.serverLevel(), p,
                    new net.minecraft.world.phys.BlockHitResult(net.minecraft.world.phys.Vec3.atCenterOf(t), Direction.SOUTH, t, false))); },
            () -> ts() != null && ts().takesMessage() && !ts().editing() && ts().messageSpot() != null
                && tombMessage(t) != null && tombMessage(t).startsWith("\u00a7c"));
        step("fix_tomb_pencil_tip", 10, () -> { if (ts() != null) dev.frosthaven.ranchercompanion.client.screen.TombstoneScreen.testMouse = ts().messageSpot(); },
            () -> ts() != null && ts().shownTip() != null && ts().shownTip().get(ts().shownTip().size() - 1).getString().equals("Edit message"));
        step("fix_tomb_editing", 10, () -> { var s = ts(); if (s != null) { int[] c = s.messageSpot(); s.mouseClicked(c[0], c[1], 0);
                dev.frosthaven.ranchercompanion.client.screen.TombstoneScreen.testMouse = new int[]{2, 2}; } },
            () -> ts() != null && ts().editing() && ts().messageSpot() == null);
        step("fix_tomb_sent", 20, () -> { var s = ts(); if (s != null) { s.typeMessage(MY_TEXT); s.keyPressed(org.lwjgl.glfw.GLFW.GLFW_KEY_ENTER, 0, 0); } },
            () -> ts() != null && !ts().editing() && ts().messageSpot() != null && tombMessage(t) != null
                && tombMessage(t).startsWith("\u00a7b") && "Sleep tight, Wisp".equals(dev.frosthaven.ranchercompanion.ranch.Names.parse(tombMessage(t)).getString()));
        quiet("fix_tomb_done", 10, () -> { dev.frosthaven.ranchercompanion.client.screen.TombstoneScreen.testMouse = null; close(); SelfTestMail.gui(true);
            server(p -> p.serverLevel().removeBlock(t, false)); });
    }

    /** the player's mail courier, as the server sees it, still at its job and wearing its bag */
    private static boolean courierWearsBag(net.minecraft.server.MinecraftServer s) {
        for (var e : Ranch.roster(s).of(mc().player.getUUID())) {
            var d = Ranch.liveOf(e.id);
            dev.frosthaven.ranchercompanion.RancherCompanion.LOG.info("[selftest] {} where {} role {} job {} bag {}", e.id, e.where, e.role, d == null ? -1 : d.job(), d == null ? "-" : d.accessory());
            if (e.role == dev.frosthaven.ranchercompanion.mail.MailCourier.ROLE && d != null && !d.accessory().isEmpty()) return true;
        }
        return false;
    }

    private static boolean onServer(java.util.function.Function<net.minecraft.server.MinecraftServer, Boolean> read) {
        var s = mc().getSingleplayerServer();
        if (s == null) return false;
        try { return Boolean.TRUE.equals(s.submit(() -> read.apply(s)).get(2, java.util.concurrent.TimeUnit.SECONDS)); } catch (Exception e) { return false; }
    }
}
