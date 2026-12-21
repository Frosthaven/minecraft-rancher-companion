package dev.frosthaven.ranchercompanion.client;

import static dev.frosthaven.ranchercompanion.client.SelfTest.at;
import static dev.frosthaven.ranchercompanion.client.SelfTest.close;
import static dev.frosthaven.ranchercompanion.client.SelfTest.cmd;
import static dev.frosthaven.ranchercompanion.client.SelfTest.hotbar;
import static dev.frosthaven.ranchercompanion.client.SelfTest.mc;
import static dev.frosthaven.ranchercompanion.client.SelfTest.quiet;
import static dev.frosthaven.ranchercompanion.client.SelfTest.select;
import static dev.frosthaven.ranchercompanion.client.SelfTest.useOn;
import static dev.frosthaven.ranchercompanion.client.SelfTestBoardKit.caption;
import static dev.frosthaven.ranchercompanion.client.SelfTestBoardKit.id;
import static dev.frosthaven.ranchercompanion.client.SelfTestMail.cam;
import static dev.frosthaven.ranchercompanion.client.SelfTestMail.gui;
import static dev.frosthaven.ranchercompanion.client.SelfTestMail.server;

import dev.frosthaven.ranchercompanion.adventure.BoardData;
import dev.frosthaven.ranchercompanion.block.AdventureBoardBlock;
import dev.frosthaven.ranchercompanion.block.DrekkiBlocks;
import dev.frosthaven.ranchercompanion.client.screen.BoardScreen;
import dev.frosthaven.ranchercompanion.ranch.Roster;
import java.util.List;
import java.util.UUID;
import java.util.function.BooleanSupplier;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.state.BlockState;

/**
 * The Drekki Adventure Board in the real game (`./gradlew runSelfTestBoard`): the board placed by the item (it links to the
 * closest hatchery), seen idle and active from the front, at an angle, from the back, far off and at night, in three trim
 * colors; its item and the Guild Invitation Certificate; the screen as a non-member (Send locked) and as a member: the quest list,
 * a near and a far quest, the drekki picker, a party of four against the route (counters, home astrals, expected
 * damage), every hover, the send, the active view at its start, middle and end, a knock-out with a broken barding.
 * SelfTestBoardMail goes on with the recalls, the link, the letters and the hatchery. Each step's caption goes to
 * run/board_captions.json for the screenshots.
 */
final class SelfTestBoard {
    private SelfTestBoard() {}

    static BlockPos o, hatch, board;

    static BoardScreen bs() { return mc().screen instanceof BoardScreen s ? s : null; }

    /** a step with a screenshot and its caption */
    static void shot(String name, String section, String title, String text, int delay, Runnable act, BooleanSupplier check) {
        caption(name, section, title, text);
        SelfTest.step(name, delay, act, check);
    }

    static void park() { BoardScreen.testMouse = new int[]{2, 2}; }

    static void hover(String spot) { var s = bs(); if (s != null) s.hover(spot); }

    static boolean tip() { return bs() != null && bs().shownTip() != null; }

    static boolean tipHas(String text) { return tip() && bs().shownTip().stream().anyMatch(c -> c.getString().contains(text)); }

    static BlockState state() { return mc().level.getBlockState(board); }

    static boolean placed() { return state().is(DrekkiBlocks.ADVENTURE_BOARD.get()); }

    static boolean active() { return placed() && state().getValue(AdventureBoardBlock.STATUS) == AdventureBoardBlock.Status.ACTIVE; }

    /** the player in front of the board, the HUD off, the board's screen opened by a right click with an empty hand */
    static void open() {
        close(); gui(false); park();
        cmd("gamemode creative");
        cam(board.getX() + 0.5, board.getY(), board.getZ() + 2.5, 180, 10);
    }

    static void use() { select(8); useOn(board, Direction.SOUTH); }

    /** the world camera: spectator, the HUD hidden */
    static void view(double x, double y, double z, float yaw, float pitch) { close(); gui(false); cmd("gamemode spectator"); cam(x, y, z, yaw, pitch); }

    /** the board seen from the front, at an angle, from the back and from afar */
    static void world(String state, String title, String what) {
        double x = board.getX() + 0.5, y = board.getY(), z = board.getZ() + 0.5;
        quiet("bv_" + state + "_front_cam", 25, () -> view(x, y + 0.4, z + 5.5, 180, 6));
        shot("board_" + state + "_front", "World", title + ": front", what, 10, () -> {}, SelfTestBoard::placed);
        quiet("bv_" + state + "_angle_cam", 25, () -> view(x + 4.2, y + 1.6, z + 3.6, 130, 14));
        shot("board_" + state + "_angle", "World", title + ": at an angle", "The posts, the roof and the paper's edges from the side.", 10, () -> {}, SelfTestBoard::placed);
        quiet("bv_" + state + "_back_cam", 25, () -> view(x - 2.5, y + 1.2, z - 4.5, -30, 8));
        shot("board_" + state + "_back", "World", title + ": back", "The back: the panel's planks on two beams.", 10, () -> {}, SelfTestBoard::placed);
        quiet("bv_" + state + "_far_cam", 25, () -> view(x + 3, y + 3, z + 16, 170, 8));
        shot("board_" + state + "_far", "World", title + ": from afar", "The board from 16 blocks.", 10, () -> {}, SelfTestBoard::placed);
    }

    static void steps(BlockPos o0, BlockPos hatch0) {
        o = o0; hatch = hatch0;
        board = o.offset(4, 0, -30);  /* away from the hatchery's drekki: the world shots see only the board */
        SelfTestMail.setup(o);  /* the mailbox (the letters come there), Alex, the pup Biscuit staying */
        if (Boolean.getBoolean("rancher_companion.selftest.boardcolony")) { SelfTestBoardColony.steps(o); return; }
        quiet("board_setup", 40, () -> {
            close();
            cmd("time set 1000");
            cmd("weather clear");
            cmd("drekki guild revoke @s");
            cmd("fill " + at(board.offset(-8, -1, -10)) + " " + at(board.offset(8, -1, 22)) + " stone");
            cmd("fill " + at(board.offset(-8, 0, -10)) + " " + at(board.offset(8, 8, 22)) + " air");
            server(p -> {
                var h = Roster.at(p.serverLevel(), hatch);
                SelfTestBoardKit.clearOldSites(p, h, board);
                SelfTestBoardKit.ranch(p.server, p, h);
                SelfTestBoardKit.quests(p.server, p, h);
                dev.frosthaven.ranchercompanion.adventure.AdventureData.get(p.server).setInvited(p.getUUID());  /* no invite of its own: the test sends one */
            });
            cam(board.getX() + 0.5, board.getY(), board.getZ() + 3.5, 180, 30);
        });
        /* the placing: the item, used on the floor while facing north; the board faces the player and links to the hatchery */
        shot("board_place", "World", "Placing the board", "The item placed on the floor: six parts, 3 wide and 2 high, facing the player. It links to the closest hatchery.", 30,
            () -> { hotbar(0, "rancher_companion:drekki_adventure_board"); select(0); useOn(board.below(), Direction.UP); },
            () -> placed() && state().getValue(AdventureBoardBlock.FACING) == Direction.SOUTH
                && mc().level.getBlockState(board.relative(Direction.EAST).above()).is(DrekkiBlocks.ADVENTURE_BOARD.get()));
        world("idle", "Idle board", "Idle: a few notices, the lantern dark. The trim is undyed leather.");
        /* three trims: dyes on the board as on a trough */
        for (String[] c : new String[][]{{"red", "Red"}, {"light_blue", "Light blue"}, {"lime", "Lime"}}) {
            quiet("bv_dye_" + c[0], 20, () -> { close(); cmd("gamemode creative"); cam(board.getX() + 0.5, board.getY(), board.getZ() + 2.5, 180, 10);
                hotbar(1, "minecraft:" + c[0] + "_dye"); select(1); });
            quiet("bv_dye_use_" + c[0], 15, () -> useOn(board, Direction.SOUTH));
            quiet("bv_dye_cam_" + c[0], 20, () -> view(board.getX() + 3.5, board.getY() + 1.2, board.getZ() + 4.5, 145, 8));
            shot("board_trim_" + c[0], "World", c[1] + " trim", "A dye used on the board: the leather wraps, caps and valance take the color.", 10, () -> {},
                () -> placed() && state().getValue(dev.frosthaven.ranchercompanion.block.TroughBlock.COLOR) > 0);
        }
        /* the items: the board in the hotbar, the certificate's tooltip */
        quiet("bv_items", 20, () -> { close(); cmd("gamemode survival"); hotbar(0, "rancher_companion:drekki_adventure_board"); hotbar(1, "rancher_companion:guild_certificate"); hotbar(2, "minecraft:air"); select(0); });
        shot("board_item_inventory", "Items", "Board and certificate items", "The board's item (the whole board, small) and the Guild Invitation Certificate in the hotbar.", 25,
            () -> { gui(true); SelfTestMail.calm(); gui(true); mc().setScreen(new net.minecraft.client.gui.screens.inventory.InventoryScreen(mc().player)); slotHover(36); },
            () -> mc().screen instanceof net.minecraft.client.gui.screens.inventory.InventoryScreen);
        shot("board_certificate_tooltip", "Items", "Guild Invitation Certificate", "Its tooltip says what it does.", 10, () -> slotHover(37),
            () -> mc().screen instanceof net.minecraft.client.gui.screens.inventory.InventoryScreen);
        quiet("bv_items_done", 10, () -> { close(); cmd("clear @s rancher_companion:guild_certificate"); cmd("gamemode creative"); });
        /* not a member: the list, the routes and the stops show, Send is locked */
        quiet("b_open_nonmember", 30, () -> { open(); });
        shot("board_nonmember", "Screen", "Not a member", "The board works for anyone: quests, their three routes, the stops and the rewards show. Send carries a lock.", 25,
            SelfTestBoard::use, () -> bs() != null && !bs().data().member());
        shot("board_nonmember_send_hover", "Screen", "Send locked", "Hover on the lock: quests are open to members of the guild.", 10, () -> hover("send"),
            () -> tipHas("Drekki Adventurers Guild"));
        quiet("b_close_nonmember", 10, () -> { close(); });
        SelfTest.stepUntil("facts_nonmember", 10, 5, () -> {}, () -> !AdventureClient.member() && AdventureClient.mayOpen(board));  /* the key hints' facts */
        SelfTestBoardMail.invite();  /* the D.A.G. letter, its certificate taken and used: a member now */
        SelfTest.stepUntil("facts_member", 10, 5, () -> {}, AdventureClient::member);
        /* a member: the list, a near and a far quest */
        quiet("b_open_member", 30, SelfTestBoard::open);
        shot("board_quests", "Screen", "The quest list", "Today's quests: a picture of the place, its name, the tier's pips, the picked route's time and Near or Far.", 25,
            SelfTestBoard::use, () -> bs() != null && bs().data().member() && bs().questRow(SelfTestBoardKit.NEAR) >= 0);
        shot("board_tier1_near", "Routes", "A tier 1 quest, no party yet", "Three routes to the village, each a row of framed stops (red fight, green gathering, orange hazard, blue travel; the flag the destination). The first is picked (gold frame). Without a party the risk pips compare the three routes.", 15,
            () -> { park(); bs().press("row" + bs().questRow(SelfTestBoardKit.NEAR)); }, () -> bs() != null && bs().questSlot() == SelfTestBoardKit.NEAR && bs().data().quests().get(bs().questRow(SelfTestBoardKit.NEAR)).routes().size() == 3);
        shot("board_hover_route", "Hovers", "Route hover", "A row's time and risk pips: the route's name, what it is like, its time, risk and finds.", 10, () -> hover("risk1"), () -> tipHas("Safe road"));
        shot("board_hover_tier", "Hovers", "Tier hover", "The tier's pips explained.", 10, () -> hover("rowtier" + bs().questRow(SelfTestBoardKit.NEAR)), SelfTestBoard::tip);
        shot("board_hover_reward", "Hovers", "Reward hover", "A reward cell shows the item's own tooltip.", 10, () -> hover("reward0"), () -> bs() != null);
        shot("board_hover_time", "Hovers", "Time hover", "There and back on the picked route: the way and the time at the place.", 10, () -> hover("time"), SelfTestBoard::tip);
        shot("board_tier3_far", "Routes", "A tier 3 quest, far", "Three routes through other lands to an ancient city.", 15,
            () -> { park(); bs().press("row" + bs().questRow(SelfTestBoardKit.FAR)); }, () -> bs() != null && bs().questSlot() == SelfTestBoardKit.FAR);
        shot("board_far_forage", "Routes", "The far quest's Foraging route", "Eight stops: the longest chain fits the row. The list names every stop.", 10,
            () -> { park(); bs().press("route2"); }, () -> bs() != null && bs().routeIndex() == 2);
        shot("board_hover_stop_noparty", "Hovers", "Stop hover, no party", "A stop: its kind and land, its astral ground, each hazard with the traits that counter it.", 10, () -> hover("stop2_1"), () -> tipHas("Countered by"));
        /* the party: the picker, then four drekki */
        quiet("b_back_near", 10, () -> { park(); bs().press("row" + bs().questRow(SelfTestBoardKit.NEAR)); });
        shot("board_picker", "Party", "The drekki picker", "The linked hatchery's drekki as roster rows with sort icons. Those that cannot go are dimmed, the reason on hover.", 15,
            () -> { park(); bs().press("change0"); }, () -> bs() != null && bs().pickerOpen());
        String[] four = {"Bramble", "Cinder", "Moss", "Pebble"};
        for (int i = 0; i < 4; i++) {
            int slot = i;
            quiet("b_pick_" + four[i], 12, () -> { if (!bs().pickerOpen()) bs().press("change" + slot); });
            quiet("b_pick_row_" + four[i], 12, () -> { int k = bs().pickIndex(id(four[slot])); if (k >= 0) bs().press("pick" + k); park(); });
        }
        shot("board_party_four", "Party", "A party of four", "Each drekki's bar at its slot: green what it should have left at the end of the picked route, red the expected loss. The badges on the stops: green, every hazard there countered; red, one is open.", 15,
            () -> { park(); bs().press("route0"); park(); }, () -> bs() != null && bs().partyIds().size() == 4 && bs().routeIndex() == 0);
        for (int r = 0; r < 3; r++) {
            int route = r;
            String[] what = {"The shortcut picked: quick, but a fight and rough ground. The pips: this party's risk on each route.",
                "The safe road picked: slower, gentler stops; the bars lose less.", "Foraging picked: two gathering stops and a river nobody in the party can cross safely (red badge)."};
            shot("board_route_" + new String[]{"short", "safe", "forage"}[r], "Routes", new String[]{"Shortcut", "Safe road", "Foraging"}[r] + " picked", what[r], 10,
                () -> { park(); bs().press("route" + route); park(); }, () -> bs() != null && bs().routeIndex() == route);
        }
        shot("board_hover_route_strength", "Hovers", "A route's risk", "The row's hover: this party's strength against what the route calls for. Half or more gets there.", 10,
            () -> { park(); hover("risk1"); }, () -> tipHas("Strength"));
        shot("board_hover_stop_open", "Hovers", "A stop with an open hazard", "Deep water at the river: nobody in the party counters it; the traits that would are named.", 10,
            () -> hover("stop2_2"), () -> tipHas("open"));
        shot("board_hover_stop_countered", "Hovers", "A stop with countered hazards", "The shortcut's forest: Bramble counters the ambush and the webs (the green badge on the chain).", 10,
            () -> { park(); bs().press("route0"); hover("stop0_2"); }, () -> tipHas("counters"));
        shot("board_hover_line", "Hovers", "A stop in the list", "The same hover from the stop's line in the list.", 10, () -> hover("line1"), () -> tipHas("Creepers"));
        shot("board_hover_home", "Hovers", "At home on a stop", "The small house on a frame: a member is at home on the stop's astral ground. The hover names who.", 10,
            () -> hover("stop0_0"), () -> tipHas("At home"));
        shot("board_hover_damage", "Hovers", "Expected damage", "A member's bar: its expected loss on the picked route and the health left.", 10, () -> hover("bar1"), () -> tipHas("left"));
        shot("board_hover_member", "Hovers", "Party member", "The mod's standard drekki hover on the mini model: its name as tooltips show it elsewhere, its health and barding, and Click to view.", 10,
            () -> hover("slot1"), () -> tipHas("Click to view"));
        shot("board_member_info", "Party", "A member's details", "A click on the mini model opens the shared details popup (Details, Traits, Stats), the one the roster and the mail use.", 15,
            () -> { park(); bs().press("slot1"); }, () -> bs() != null && bs().infoOpen());
        quiet("b_member_info_close", 5, () -> { bs().keyPressed(org.lwjgl.glfw.GLFW.GLFW_KEY_ESCAPE, 0, 0); park(); });
        /* the send on the foraging trail: the Active list, the party's view */
        shot("board_sent", "Active", "Sent on Foraging", "After Send the Active tab opens on the party: its route's chain with a pointer where it is, the members' health, the time left.", 30,
            () -> { park(); bs().press("route2"); bs().press("send"); }, () -> bs() != null && bs().showsActive() && shown() != null && shown().quest().route() == 2);
        shot("board_active_list_hover", "Active", "Party health hover", "The active row's bar: the party's health.", 10, () -> hover("rowbar0"), SelfTestBoard::tip);
        hops("b_mid_ff", 2);
        shot("board_active_mid", "Active", "Midway", "Passed stops are bright, those ahead dim; under each passed stop the health lost there and marks for finds.", 60, SelfTestBoard::park,
            () -> shown() != null && shown().revealed().steps().size() >= 2);
        shot("board_hover_result", "Hovers", "A passed stop", "Its hover: what happened there, who lost what, what it found.", 10, () -> hover("result1"), () -> tipHas("Cleared"));
        world("active", "Active board", "Active: the route map pinned up, the lantern lit.");
        quiet("bv_night", 20, () -> cmd("time set 18000"));
        quiet("bv_night_cam", 25, () -> view(board.getX() + 3.5, board.getY() + 3, board.getZ() + 16.5, 170, 8));
        shot("board_active_night", "World", "Active board at night", "The lit lantern marks a board with a party out.", 10, () -> {}, SelfTestBoard::active);
        quiet("bv_night_close_cam", 25, () -> view(board.getX() + 2.5, board.getY() + 1, board.getZ() + 4.5, 150, 6));
        shot("board_active_night_near", "World", "Active board at night, near", "Its lantern lights the board.", 10, () -> {}, SelfTestBoard::active);
        quiet("bv_day", 10, () -> cmd("time set 1000"));
        quiet("b_open_end", 30, SelfTestBoard::open);
        quiet("b_use_end", 25, SelfTestBoard::use);
        quiet("b_end_tab", 10, () -> { park(); bs().press("tab_active"); bs().press("row0"); });
        hops("b_end_ff", 99);
        shot("board_active_end", "Active", "At the destination", "Every stop revealed, the finds so far on the right, the party on its way home.", 40, SelfTestBoard::park,
            () -> shown() != null && shown().revealed().steps().size() == shown().quest().nodes().size());
        quiet("b_close_end", 10, SelfTest::close);
        /* a knock-out and a broken barding: Wisp (3 health, its iron barding nearly worn out) with Thistle */
        quiet("b_open_ko", 30, SelfTestBoard::open);
        quiet("b_use_ko", 25, SelfTestBoard::use);
        quiet("b_quests_ko", 10, () -> { park(); bs().press("tab_quests"); });
        quiet("b_row_ko", 10, () -> bs().press("row" + bs().questRow(SelfTestBoardKit.KO)));
        party("ko", "Thistle", "Wisp");
        shot("board_ko_preview", "Party", "A risky party", "Wisp's bar is all red with KO under it: it will be knocked out on this route. Every row's pips are red.", 10, SelfTestBoard::park,
            () -> bs() != null && bs().partyIds().size() == 2);
        shot("board_ko_sent", "Active", "Sent: Thistle and Wisp", "The party in the Active list.", 30, () -> { park(); bs().press("send"); },
            () -> shown() != null && shown().quest().slot() == SelfTestBoardKit.KO);
        hops("b_ko_ff", 1);  /* to the first stop, where the knock-out happens */
        shot("board_active_ko", "Active", "Knocked out, barding broken", "Under the first stop: the loss, a knock-out cross and a broken plate. Wisp's slot shows both.", 60, SelfTestBoard::park,
            () -> shown() != null && shown().revealed().knockedOut().length > 1 && shown().revealed().knockedOut()[1] && !shown().revealed().steps().isEmpty());
        shot("board_hover_ko_result", "Hovers", "What happened at the stop", "The stop's hover names the knock-out and the broken barding.", 10, () -> hover("result0"), () -> tipHas("knocked out"));
        shot("board_hover_ko_slot", "Hovers", "Knocked-out member", "The slot's hover: the name, what happened, and Click to view.", 10, () -> hover("slot1"), () -> tipHas("Click to view"));
        shot("board_ko_info", "Active", "A knocked-out member's details", "On a party out the mini model opens the same details popup.", 15,
            () -> { park(); bs().press("slot1"); }, () -> bs() != null && bs().infoOpen());
        quiet("b_ko_info_close", 5, () -> bs().keyPressed(org.lwjgl.glfw.GLFW.GLFW_KEY_ESCAPE, 0, 0));
        quiet("b_close_ko", 10, SelfTest::close);
        SelfTestBoardMail.steps();
    }

    /** the party slots filled with these drekki (the picker as a player uses it) */
    static void party(String key, String... names) {
        for (int i = 0; i < names.length; i++) {
            int slot = i;
            quiet("b_" + key + "_pick_" + i, 12, () -> { if (!bs().pickerOpen()) bs().press("change" + slot); });
            quiet("b_" + key + "_row_" + i, 12, () -> { int k = bs().pickIndex(id(names[slot])); if (k >= 0) bs().press("pick" + k); park(); });
        }
    }

    /** the party the board shows */
    /** fast-forward the shown party in small hops (hop) until it has revealed this many steps (or all): a party is home
     *  soon after its destination, so one big jump could miss the moment */
    static void hops(String name, int steps) {
        for (int i = 0; i < 40; i++) quiet(name + "_" + i, 6, () -> { park();
            var p = shown();
            if (p != null && p.revealed().steps().size() < Math.min(steps, p.quest().nodes().size())) cmd("drekki adventure fastforward @s " + hop(p)); });
    }

    /** a hop: a sixtieth of the party's quest, at least 10 seconds */
    static long hop(BoardData.PartyView p) { return Math.max(10, p.quest().ticks() / 20 / 60); }

    static BoardData.PartyView shown() {
        var s = bs();
        if (s == null || s.partyId() == null) return null;
        for (BoardData.PartyView p : s.data().parties()) if (p.id().equals(s.partyId())) return p;
        return null;
    }

    private static void hoverPick(String name) {
        var s = bs();
        if (s == null) return;
        int k = s.pickIndex(id(name));
        if (k >= 0) s.hover("pick" + k);
    }

    /** the pointer over a slot of the open inventory screen */
    static void slotHover(int slot) {
        if (!(mc().screen instanceof net.minecraft.client.gui.screens.inventory.AbstractContainerScreen<?> sc)) return;
        var sl = sc.getMenu().slots.get(slot);
        SelfTest.hover(new int[]{sc.getGuiLeft() + sl.x + 8, sc.getGuiTop() + sl.y + 8});
    }
}
