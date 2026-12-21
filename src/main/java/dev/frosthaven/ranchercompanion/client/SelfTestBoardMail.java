package dev.frosthaven.ranchercompanion.client;

import static dev.frosthaven.ranchercompanion.client.SelfTest.close;
import static dev.frosthaven.ranchercompanion.client.SelfTest.cmd;
import static dev.frosthaven.ranchercompanion.client.SelfTest.hotbar;
import static dev.frosthaven.ranchercompanion.client.SelfTest.mc;
import static dev.frosthaven.ranchercompanion.client.SelfTest.quiet;
import static dev.frosthaven.ranchercompanion.client.SelfTest.select;
import static dev.frosthaven.ranchercompanion.client.SelfTest.useOn;
import static dev.frosthaven.ranchercompanion.client.SelfTestBoard.bs;
import static dev.frosthaven.ranchercompanion.client.SelfTestBoard.park;
import static dev.frosthaven.ranchercompanion.client.SelfTestBoard.shot;
import static dev.frosthaven.ranchercompanion.client.SelfTestBoardKit.id;
import static dev.frosthaven.ranchercompanion.client.SelfTestMail.ms;
import static dev.frosthaven.ranchercompanion.client.SelfTestMail.server;

import dev.frosthaven.ranchercompanion.adventure.Guild;
import dev.frosthaven.ranchercompanion.client.screen.HatcheryScreen;
import dev.frosthaven.ranchercompanion.client.screen.MailScreen;
import dev.frosthaven.ranchercompanion.mail.Mail;
import dev.frosthaven.ranchercompanion.net.MailSync;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.InteractionHand;

/**
 * The board self test's second half (SelfTestBoard): the D.A.G. invite and its certificate, a turned-back party, the two
 * recall questions at the hatchery (a quest, a job), the roster's Adventuring rows, the board's own recall, the hatchery
 * link, then the report letters (success, knocked out, turned back, recalled) with their couriers.
 */
final class SelfTestBoardMail {
    private SelfTestBoardMail() {}

    static HatcheryScreen hs() { return mc().screen instanceof HatcheryScreen s ? s : null; }

    /** a letter in the open mailbox: lore "party" from this drekki (a report's first letter: the oldest of its parts, as a
     *  list row carries no text since 0.13.2), or the guild's invite (name null) */
    static MailSync.Mail letter(String from) {
        var m = ms();
        if (m == null || m.sync() == null) return null;
        MailSync.Mail found = null;
        for (MailSync.Mail l : m.sync().letters()) {
            if (from == null && l.lore().equals(Guild.LORE)) return l;
            boolean match = from != null && l.lore().equals(Mail.PARTY) && l.from().equals(from) && !l.text().contains("party.more");
            if (match) found = l;  /* newest first, a report's parts side by side: the last of the first run is its first part */
            else if (found != null) break;
        }
        return found;
    }

    /** the open letter scrolls and shows its last line */
    static boolean letterAtEnd() { int[] t = letterOpen() ? ms().letterText() : null; return t != null && t[1] > t[2] && t[0] == t[1] - t[2]; }

    static boolean letterOpen() { return ms() != null && ms().viewName().equals("LETTER"); }

    static void openMail() { quiet("bm_stand_" + (n++), 20, SelfTestMail::stand); quiet("bm_open_" + (n++), 30, SelfTestMail::openBox); }

    private static int n;

    /** the guild's letter: Manj'o's visit, the letter with its certificate, the courier's details; the certificate used */
    static void invite() {
        quiet("bm_invite_cam", 30, () -> { close(); SelfTestMail.gui(false); cmd("gamemode spectator");
            var mb = SelfTestMail.mb; SelfTestMail.cam(mb.getX() + 5.5, mb.getY() + 1.6, mb.getZ() + 2.5, 110, 12); });
        quiet("bm_invite_send", 2, () -> server(p -> Guild.invite(p.server, p.getUUID(), p.getGameProfile().getName())));
        for (int i = 1; i <= 4; i++) shot("dag_visit_" + i, "Guild", "Manj'o brings the invite (" + i + "/4)", "The guild's courier runs the letter to the mailbox.", 12, () -> {}, () -> true);
        quiet("bm_invite_wait", 80, () -> {});
        quiet("bm_invite_clear", 5, () -> { cmd("gamemode creative"); cmd("clear @s"); });
        openMail();
        shot("dag_letter", "Guild", "The invite", "From D.A.G., delivered by Manj'o, signed by Catherine of the Drekki Adventurers Guild, with a Guild Invitation Certificate.", 20,
            () -> { var l = letter(null); if (l != null) ms().openLetter(l.id()); SelfTestMail.park(); }, () -> letterOpen() && letter(null) != null);
        shot("dag_letter_signed", "Guild", "The invite's signature", "Scrolled to the end: signed Catherine, Drekki Adventurers Guild.", 15,
            () -> { for (int i = 0; i < 30; i++) SelfTestMail.wheel(-1); }, SelfTestBoardMail::letterAtEnd);
        shot("dag_certificate_hover", "Guild", "The certificate in the letter", "Its tooltip in the letter's cell.", 10, () -> SelfTestMail.hover("cell0"), () -> letterOpen());
        shot("dag_courier_hover", "Guild", "Delivered by Manj'o", "Hover on the courier: its name and line.", 10, () -> SelfTestMail.hover("view"), () -> ms() != null && ms().shownTip() != null);
        shot("dag_courier_details", "Guild", "Manj'o's details", "Solar eyes, leather barding, a saddlebag.", 15, () -> { ms().press("view"); pointAway(); }, () -> ms() != null && ms().infoOpen());
        shot("dag_courier_stats", "Guild", "Manj'o's stats", "", 10, () -> ms().infoView("STATS"), () -> ms() != null && ms().infoOpen());
        shot("dag_courier_traits", "Guild", "Manj'o's traits", "", 10, () -> ms().infoView("TRAITS"), () -> ms() != null && ms().infoOpen());
        quiet("bm_dag_details_close", 5, () -> { ms().infoView("DETAILS"); ms().keyPressed(org.lwjgl.glfw.GLFW.GLFW_KEY_ESCAPE, 0, 0); });
        shot("dag_certificate_taken", "Guild", "The certificate taken", "", 20, () -> { SelfTestMail.park(); ms().press("cell0"); },
            () -> mc().player.getInventory().countItem(dev.frosthaven.ranchercompanion.item.DrekkiItems.GUILD_CERTIFICATE.get()) == 1);
        quiet("bm_dag_close", 10, () -> { close(); SelfTestMail.gui(true); });
        SelfTest.step("guild_joined", 30, () -> {
            cmd("gamemode survival");  /* creative keeps a used item */
            var inv = mc().player.getInventory();
            for (int i = 0; i < 9; i++) if (inv.getItem(i).is(dev.frosthaven.ranchercompanion.item.DrekkiItems.GUILD_CERTIFICATE.get())) select(i);
            mc().gameMode.useItem(mc().player, InteractionHand.MAIN_HAND);
        }, () -> mc().player.getInventory().countItem(dev.frosthaven.ranchercompanion.item.DrekkiItems.GUILD_CERTIFICATE.get()) == 0);
    }

    static void steps() {
        BlockPos board = SelfTestBoard.board, hatch = SelfTestBoard.hatch, o = SelfTestBoard.o;
        /* a party that turns back: Sorrel alone on a tier 3 quest */
        quiet("bm_open_fail", 30, SelfTestBoard::open);
        quiet("bm_use_fail", 25, SelfTestBoard::use);
        quiet("bm_quests_fail", 10, () -> { park(); bs().press("tab_quests"); });
        quiet("bm_row_fail", 10, () -> bs().press("row" + bs().questRow(SelfTestBoardKit.FAIL)));
        quiet("bm_fail_picker", 12, () -> bs().press("change0"));
        shot("board_picker_hover_ineligible", "Party", "Picker: a drekki that cannot go", "Thistle is on a quest: dimmed, the reason on hover.", 10,
            () -> { int k = bs().pickIndex(id("Thistle")); if (k >= 0) bs().hover("pick" + k); }, SelfTestBoard::tip);
        quiet("bm_fail_picker_close", 5, () -> bs().keyPressed(org.lwjgl.glfw.GLFW.GLFW_KEY_ESCAPE, 0, 0));
        SelfTestBoard.party("fail", "Sorrel");
        quiet("bm_send_fail", 30, () -> { park(); bs().press("send"); });
        /* a party to recall: Juniper and Fennel on a long quest */
        quiet("bm_quests_recall", 10, () -> { park(); bs().press("tab_quests"); });
        quiet("bm_row_recall", 10, () -> bs().press("row" + bs().questRow(SelfTestBoardKit.RECALL)));
        SelfTestBoard.party("recall", "Juniper", "Fennel");
        SelfTest.step("board_four_parties", 30, () -> { park(); bs().press("send"); }, () -> bs() != null && has("Juniper"));
        shot("board_active_list", "Active", "Parties out", "The Active tab: each party's name, time left and health.", 10, () -> { park(); bs().press("tab_active"); },
            () -> bs() != null && bs().showsActive());
        quiet("bm_close_board", 10, SelfTest::close);
        /* the hatchery: Adventuring rows, the two recall questions */
        quiet("bm_hatch_stand", 20, () -> {
            dev.frosthaven.ranchercompanion.client.screen.ListSorts.set(dev.frosthaven.ranchercompanion.client.screen.ListSorts.key(
                net.minecraft.core.GlobalPos.of(mc().level.dimension(), hatch), dev.frosthaven.ranchercompanion.client.screen.ListSorts.ROSTER),
                new dev.frosthaven.ranchercompanion.look.ListSort.State(dev.frosthaven.ranchercompanion.look.ListSort.Key.STATUS, false));  /* Adventuring first */ SelfTestMail.gui(false); cmd("tp @s " + (hatch.getX() - 2.5) + " " + hatch.getY() + " " + (hatch.getZ() + 0.5) + " -90 30"); });
        shot("hatchery_adventuring", "Hatchery", "Roster: Adventuring", "Drekki out on a quest show as Adventuring in the roster.", 30,
            () -> { select(8); useOn(hatch, Direction.NORTH); }, () -> hs() != null);
        shot("hatchery_recall_quest", "Hatchery", "Recall from a quest", "Check in on an adventuring drekki asks first: the whole party comes home and the quest ends.", 20,
            () -> { hs().select(id("Juniper")); hs().press("in"); }, () -> hs() != null && hs().confirmOpen());
        quiet("bm_keep1", 10, () -> hs().press("keep"));
        shot("hatchery_recall_job", "Hatchery", "Recall from a job", "Check in on a drekki at a job asks too.", 20,
            () -> { hs().select(id("Sentry")); hs().press("in"); }, () -> hs() != null && hs().confirmOpen());
        SelfTest.step("hatchery_keep_closes", 10, () -> hs().press("keep"), () -> hs() != null && !hs().confirmOpen());
        quiet("bm_hatch_close", 10, () -> { close();
            dev.frosthaven.ranchercompanion.client.screen.ListSorts.set(dev.frosthaven.ranchercompanion.client.screen.ListSorts.key(
                net.minecraft.core.GlobalPos.of(mc().level.dimension(), hatch), dev.frosthaven.ranchercompanion.client.screen.ListSorts.ROSTER),
                dev.frosthaven.ranchercompanion.look.ListSort.State.DEFAULT); });
        /* the board's own recall */
        quiet("bm_open_recall", 30, SelfTestBoard::open);
        quiet("bm_use_recall", 25, SelfTestBoard::use);
        quiet("bm_pick_recall_party", 10, () -> { park(); bs().press("tab_active"); for (int i = 0; i < bs().data().parties().size(); i++)
            if (bs().data().parties().get(i).members().stream().anyMatch(m -> m.id().equals(id("Juniper")))) bs().press("row" + i); });
        shot("board_recall_ask", "Active", "Recall from the board", "Recall asks first, naming the party.", 15, () -> { park(); bs().press("recall"); }, () -> bs() != null && bs().confirmOpen());
        SelfTest.step("board_recalled", 30, () -> bs().press("yes"), () -> bs() != null && !bs().confirmOpen() && !has("Juniper"));
        quiet("bm_close_recall", 10, SelfTest::close);
        /* the link: a second hatchery, picked in the header's drop-down, then back */
        BlockPos barn = o.offset(-6, 0, 5);
        quiet("bm_barn_stand", 20, () -> { cmd("gamemode creative"); cmd("tp @s " + (barn.getX() + 0.5) + " " + barn.getY() + " " + (barn.getZ() + 2.5) + " 180 40"); });
        quiet("bm_barn_place", 20, () -> { hotbar(2, "rancher_companion:hatchery"); select(2); useOn(barn.below(), Direction.UP); });
        quiet("bm_barn_name", 20, () -> server(p -> {
            if (p.serverLevel().getBlockEntity(hatch) instanceof dev.frosthaven.ranchercompanion.block.HatcheryBlockEntity be) be.setName(dev.frosthaven.ranchercompanion.ranch.Names.parse("Home Ranch"));
            if (p.serverLevel().getBlockEntity(barn) instanceof dev.frosthaven.ranchercompanion.block.HatcheryBlockEntity be) be.setName(dev.frosthaven.ranchercompanion.ranch.Names.parse("North Barn"));
        }));
        quiet("bm_open_link", 30, SelfTestBoard::open);
        quiet("bm_use_link", 25, SelfTestBoard::use);
        shot("board_link_open", "Link", "The hatchery link", "The header's drop-down: the owner's hatcheries.", 15, () -> { park(); bs().press("link"); }, () -> bs() != null && bs().data().hatcheries().size() >= 2);
        shot("board_link_barn", "Link", "Linked to North Barn", "Another hatchery: its quests and its drekki (none there yet).", 30, () -> press(siteIndex(barn)),
            () -> bs() != null && barn.equals(bs().data().hatchery() == null ? null : bs().data().hatchery().pos()));
        SelfTest.step("board_link_back", 30, () -> { park(); bs().press("link"); press(siteIndex(hatch)); },
            () -> bs() != null && hatch.equals(bs().data().hatchery() == null ? null : bs().data().hatchery().pos()));
        quiet("bm_close_link", 10, SelfTest::close);
        /* every party home: the letters */
        quiet("bm_finish", 60, () -> cmd("drekki adventure fastforward @s 9000"));
        openMail();
        report("success", "Bramble", "Cinder", "Moss", "Pebble", "A finished quest", "The report from a party member: stops cleared, the loot in the cells.");
        report("ko", "Thistle", "Wisp", null, null, "A knock-out", "Wisp was knocked out and its barding broke; Thistle carried the letter.");
        report("turned_back", "Sorrel", null, null, null, "Turned back", "Sorrel was knocked out at the first stop and came home.");
        report("recalled", "Juniper", "Fennel", null, null, "Recalled", "The party was called home.");
        ponder();
        quiet("board_end", 10, () -> { close(); SelfTestMail.gui(true); SelfTestBoardKit.writeCaptions(); });
    }

    /** the board's four Ponder scenes (with -PwithPonder): three pictures each, six of Reading a quest (its route texts) */
    static void ponder() {
        if (!net.neoforged.fml.ModList.get().isLoaded("ponder")) return;
        String[][] scenes = {{"board_place", "Placing the board"}, {"board_quests", "Reading a quest"}, {"board_party", "Building a party"}, {"board_send", "Sending a party"}};
        int[][] times = {{60, 260, 520}, {285, 395, 505, 615, 725, 825}, {60, 260, 520}, {60, 260, 520}};  /* Reading a quest: each route text */
        quiet("bm_ponder_open", 30, () -> { close(); dev.frosthaven.ranchercompanion.compat.ponder.DrekkiPonder.open(net.minecraft.resources.ResourceLocation.parse("rancher_companion:drekki_adventure_board")); });
        for (int i = 0; i < scenes.length; i++) {
            if (i > 0) quiet("bm_ponder_next_" + i, 3, dev.frosthaven.ranchercompanion.compat.ponder.DrekkiPonder::next);
            int last = 0;
            int[] at = times[i];
            for (int k = 0; k < at.length; k++) {
                shot("ponder_" + scenes[i][0] + "_" + (k + 1), "Ponder", "Ponder: " + scenes[i][1] + " (" + (k + 1) + "/" + at.length + ")", "", at[k] - last, () -> {},
                    () -> mc().screen != null && mc().screen.getClass().getSimpleName().equals("PonderUI"));
                last = at[k];
            }
        }
        quiet("bm_ponder_close", 10, () -> mc().setScreen(null));
    }

    /** a report letter from one of these drekki: the letter, the courier's hover, its details */
    static void report(String key, String a, String b, String c, String d, String title, String text) {
        String[] who = java.util.Arrays.stream(new String[]{a, b, c, d}).filter(java.util.Objects::nonNull).toArray(String[]::new);
        java.util.function.Supplier<MailSync.Mail> find = () -> { for (String w : who) { var l = letter(w); if (l != null) return l; } return null; };
        quiet("bm_report_back_" + key, 5, () -> { if (letterOpen()) ms().press("back"); });
        shot("report_" + key, "Letters", title, text, 20, () -> { var l = find.get(); if (l != null) ms().openLetter(l.id()); SelfTestMail.park(); },
            () -> letterOpen() && find.get() != null);
        shot("report_" + key + "_courier", "Letters", title + ": delivered by", "The courier is the party member who carried it.", 10,
            () -> SelfTestMail.hover("view"), () -> ms() != null && ms().shownTip() != null);
        if (key.equals("success")) {
            shot("report_success_details", "Letters", "The carrier's details", "A click on the courier opens its details.", 15, () -> { ms().press("view"); pointAway(); }, () -> ms() != null && ms().infoOpen());
            quiet("bm_report_details_close", 5, () -> ms().keyPressed(org.lwjgl.glfw.GLFW.GLFW_KEY_ESCAPE, 0, 0));
        }
    }

    static int siteIndex(BlockPos pos) {
        var s = bs();
        if (s == null) return -1;
        for (int i = 0; i < s.data().hatcheries().size(); i++) if (s.data().hatcheries().get(i).pos().pos().equals(pos)) return i;
        return -1;
    }

    /** a party out with this drekki */
    static boolean has(String name) { return bs().data().parties().stream().anyMatch(p -> p.members().stream().anyMatch(m -> m.id().equals(id(name)))); }

    static void press(int i) { if (i >= 0 && bs() != null) bs().press("link" + i); }

    private static void pointAway() { var m = ms(); if (m != null) MailScreen.testMouse = new int[]{m.getGuiLeft() - 80, m.getGuiTop() + 40}; }
}
