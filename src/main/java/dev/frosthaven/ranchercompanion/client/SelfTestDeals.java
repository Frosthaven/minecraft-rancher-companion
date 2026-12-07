package dev.frosthaven.ranchercompanion.client;

import static dev.frosthaven.ranchercompanion.client.SelfTest.cmd;
import static dev.frosthaven.ranchercompanion.client.SelfTest.ds;
import static dev.frosthaven.ranchercompanion.client.SelfTest.mc;
import static dev.frosthaven.ranchercompanion.client.SelfTest.quiet;
import static dev.frosthaven.ranchercompanion.client.SelfTest.step;
import static dev.frosthaven.ranchercompanion.client.SelfTest.useOn;

import com.mojang.authlib.GameProfile;
import dev.frosthaven.ranchercompanion.client.screen.DrekkiScreen;
import dev.frosthaven.ranchercompanion.client.screen.HatcheryScreen;
import dev.frosthaven.ranchercompanion.entity.DrekkiEntity;
import dev.frosthaven.ranchercompanion.entity.DrekkiInteract;
import dev.frosthaven.ranchercompanion.ranch.Access;
import dev.frosthaven.ranchercompanion.ranch.Checkout;
import dev.frosthaven.ranchercompanion.ranch.GrantEdits;
import dev.frosthaven.ranchercompanion.ranch.Grants;
import dev.frosthaven.ranchercompanion.ranch.Lends;
import dev.frosthaven.ranchercompanion.ranch.Ranch;
import dev.frosthaven.ranchercompanion.ranch.Roster;
import java.nio.charset.StandardCharsets;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.common.util.FakePlayerFactory;

/**
 * The six-group window, Lend and the borrower's view in the real game (part of SelfTestPerms; spec, Owner decides how far
 * access goes): a full partner row beside a mixed one, a column head's and the info mark's hover, the Lend popup on the
 * player's own drekki, the drekki lent to "Sam" in the owner's roster and on its screen, then a drekki of "Alex" lent to
 * the player (its screen says Lent by). Sam and Alex are server-side stand-ins (fake players): one client drives one
 * player, so the other side's own screen is not shown.
 */
final class SelfTestDeals {
    private SelfTestDeals() {}

    private static final int HOLD = Integer.getInteger("rancher_companion.selftest.hold", 40);
    private static final UUID ALEX = UUID.nameUUIDFromBytes("OfflinePlayer:Alex".getBytes(StandardCharsets.UTF_8)),
        SAM = UUID.nameUUIDFromBytes("OfflinePlayer:Sam".getBytes(StandardCharsets.UTF_8));

    private static UUID taken;

    /** the shown roster's row index of the drekki lent out, or -1 */
    private static int lentRow() {
        if (hs() == null) return -1;
        var rows = hs().view().rows();
        for (int i = 0; i < rows.size(); i++) if (rows.get(i).note().getString().startsWith("Lent to")) return i;
        return -1;
    }

    /** the shown roster's row index of the drekki to take over, or -1 */
    private static int takeRow() {
        if (hs() == null || taken == null) return -1;
        var rows = hs().view().rows();
        for (int i = 0; i < rows.size(); i++) if (rows.get(i).id().equals(taken)) return i;
        return -1;
    }

    private static HatcheryScreen hs() { return mc().screen instanceof HatcheryScreen s ? s : null; }
    private static void hold(String n) { quiet(n + "_hold", HOLD, () -> {}); }

    /** runs on the server thread with the player as the server sees them */
    private static void server(java.util.function.Consumer<ServerPlayer> act) {
        var server = mc().getSingleplayerServer();
        UUID me = mc().player.getUUID();
        if (server != null) server.execute(() -> { var p = server.getPlayerList().getPlayer(me); if (p != null) act.accept(p); });
    }

    private static ServerPlayer fake(ServerPlayer near, UUID id, String name) {
        GameProfile profile = new GameProfile(id, name);
        if (near.server.getProfileCache() != null) near.server.getProfileCache().add(profile);  /* its name in the labels, as a real player's */
        ServerPlayer f = FakePlayerFactory.get(near.serverLevel(), profile);
        f.moveTo(near.getX() + 2, near.getY(), near.getZ() + 2);
        return f;
    }

    /** the player's drekki out with them (the self test checked one out before) */
    private static Roster.Entry out(ServerPlayer p) { return Ranch.roster(p.server).out(p.getUUID()); }

    static void steps(BlockPos hatch) {
        /* the six columns: Alex a full partner (all six), Sam mixed, the long name at No hatchery (SelfTestPerms) */
        quiet("deals_full_partner", 20, () -> server(p -> {
            Grants.get(p.server).groups(p.getUUID(), ALEX, Access.Group.ALL_BITS);
            GrantEdits.sync(p.server, p.getUUID());
        }));
        step("perms_six_full_partner_and_mixed", 30, () -> { useOn(hatch, Direction.NORTH); }, () -> hs() != null && hs().sites() != null);
        step("perms_six_window", 20, () -> { HatcheryScreen.testMouse = new int[]{2, 2}; hs().press("perms"); }, () -> hs() != null && hs().permissionsOpen() && hs().permissionRows() == 3);
        hold("perms_six_window");
        step("perms_head_take_out_tip", 10, () -> HatcheryScreen.testMouse = hs().spot("perm_head4"), () -> hs().shownTip() != null);
        hold("perms_head_take_out_tip");
        step("perms_info_tip", 10, () -> HatcheryScreen.testMouse = hs().spot("perm_info"), () -> hs().shownTip() != null);
        hold("perms_info_tip");
        quiet("deals_close_window", 10, () -> { HatcheryScreen.testMouse = null; SelfTest.close(); });
        /* the hatchery screen: the permissions button, its glyph centered */
        step("hatchery_perms_button", 20, () -> { useOn(hatch, Direction.NORTH); }, () -> hs() != null && hs().sites() != null);
        step("hatchery_perms_button_hover", 10, () -> HatcheryScreen.testMouse = hs().spot("perms"), () -> hs().shownTip() != null);
        hold("hatchery_perms_button_hover");
        quiet("deals_close_hatchery", 10, () -> { HatcheryScreen.testMouse = null; SelfTest.close(); });
        /* the Lend popup on the player's own drekki (out with them) */
        quiet("lend_near", 20, () -> SelfTest.near(SelfTest.pup()));
        step("lend_drekki_screen", 30, () -> SelfTest.interact("open its screen"), () -> ds() != null);
        step("lend_dialog", 20, () -> SelfTest.clickSpot("deal"), () -> ds() != null && ds().lending());
        quiet("lend_dialog_type", 5, () -> ds().typeLend("Sam"));
        step("lend_dialog_typed", 10, () -> {}, () -> ds() != null && ds().lending());
        hold("lend_dialog_typed");
        quiet("lend_dialog_cancel", 10, () -> { if (ds() != null) ds().keyPressed(org.lwjgl.glfw.GLFW.GLFW_KEY_ESCAPE, 0, 0); SelfTest.close(); });
        /* lent to Sam (a stand-in borrower near the player): the owner's roster and its screen */
        quiet("lend_to_sam", 30, () -> server(p -> { Roster.Entry e = out(p); if (e != null) Lends.lend(p, e, fake(p, SAM, "Sam")); }));
        step("lend_roster_owner", 30, () -> useOn(hatch, Direction.NORTH),
            () -> hs() != null && hs().view().rows().stream().anyMatch(r -> r.note().getString().startsWith("Lent to")));
        hold("lend_roster_owner");
        quiet("lend_roster_close", 10, SelfTest::close);
        step("lend_drekki_owner", 30, () -> server(p -> {
            for (Roster.Entry e : Ranch.roster(p.server).of(p.getUUID())) if (e.lent) { DrekkiEntity d = Ranch.liveOf(e.id); if (d != null) { p.teleportTo(d.getX() + 1.5, d.getY(), d.getZ() + 1.5); DrekkiInteract.openScreen(p, d, false); } }
        }), () -> ds() != null && ds().getMenu().drekki != null && ds().getMenu().drekki.lent());
        hold("lend_drekki_owner");
        /* the owner calls it home from the roster: the lent row's house icon (review 3b, finding 2) */
        quiet("lend_roster_reopen_close", 10, () -> { SelfTest.close();  /* back by the hatchery: the owner's screen step went to the drekki */
            cmd("tp @s " + (hatch.getX() - 2.5) + " " + hatch.getY() + " " + (hatch.getZ() + 0.5) + " -90 30"); });
        step("lend_roster_again", 30, () -> useOn(hatch, Direction.NORTH), () -> hs() != null && lentRow() >= 0 && hs().spot("rowcall" + lentRow()) != null);
        step("lend_roster_call_back_hover", 10, () -> HatcheryScreen.testMouse = hs().spot("rowcall" + lentRow()), () -> hs() != null && hs().shownTip() != null);
        hold("lend_roster_call_back_hover");
        step("lend_roster_called_back", 30, () -> { HatcheryScreen.testMouse = null; hs().press("rowcall" + lentRow()); },
            () -> { var sv = mc().getSingleplayerServer(); UUID me = mc().player.getUUID();
                return sv != null && Boolean.TRUE.equals(sv.submit(() -> Ranch.roster(sv).of(me).stream().noneMatch(e -> e.lent)).join()); });
        hold("lend_roster_called_back");
        quiet("lend_call_back", 20, () -> { SelfTest.close(); server(p -> {
            for (Roster.Entry e : Ranch.roster(p.server).of(p.getUUID())) if (e.lent) { DrekkiEntity d = Ranch.liveOf(e.id); if (d != null) Checkout.returnHome(p, d); }
        }); });
        /* a drekki of Alex's lent to the player: its screen says Lent by Alex */
        quiet("borrow_setup", 40, () -> server(p -> {
            dev.frosthaven.ranchercompanion.ranch.Nest.putEgg(p, hatch, dev.frosthaven.ranchercompanion.item.CreativeEggItem.egg(4));
            dev.frosthaven.ranchercompanion.ranch.Nest.hatch(p, hatch);
            var mine = Ranch.roster(p.server).of(p.getUUID());
            Roster.Entry e = mine.get(mine.size() - 1);
            Ranch.roster(p.server).setOwner(e, ALEX);
            DrekkiEntity d = Ranch.liveOf(e.id);
            if (d != null) d.bind(ALEX, e.id, d.home());
            Lends.lend(fake(p, ALEX, "Alex"), e, p);
        }));
        step("lend_drekki_borrower", 30, () -> server(p -> {
            Roster.Entry e = out(p);
            DrekkiEntity d = e == null ? null : Ranch.liveOf(e.id);
            if (d != null) { p.teleportTo(d.getX() + 1.5, d.getY(), d.getZ() + 1.5); DrekkiInteract.openScreen(p, d, false); }
        }), () -> ds() != null && ds().getMenu().drekki != null && ds().getMenu().drekki.lent());
        hold("lend_drekki_borrower");
        /* the borrower's gear slots: dimmed, nothing comes off (review 3b, finding 5) */
        step("lend_borrower_gear_locked", 10, () -> SelfTest.hoverSpot("gear_slot0"), () -> ds() != null && ds().shownTip() != null);
        hold("lend_borrower_gear_locked");
        quiet("lend_borrower_mouse", 1, () -> DrekkiScreen.testMouse = null);
        quiet("borrow_end", 20, () -> { SelfTest.close(); server(p -> {
            Roster.Entry e = out(p);
            if (e != null && e.lent) { DrekkiEntity d = Ranch.liveOf(e.id); if (d != null) d.discard(); Ranch.roster(p.server).remove(e.id); }
        }); });
        /* Take ownership: a drekki of Alex's at the player's hatchery, Alex a full partner of the player (all six) */
        quiet("own_setup", 40, () -> server(p -> {
            dev.frosthaven.ranchercompanion.ranch.Nest.putEgg(p, hatch, dev.frosthaven.ranchercompanion.item.CreativeEggItem.egg(4));
            dev.frosthaven.ranchercompanion.ranch.Nest.hatch(p, hatch);
            var mine = Ranch.roster(p.server).of(p.getUUID());
            Roster.Entry e = mine.get(mine.size() - 1);
            Ranch.roster(p.server).setOwner(e, ALEX);
            DrekkiEntity d = Ranch.liveOf(e.id);
            if (d != null) { d.bind(ALEX, e.id, d.home()); Ranch.touch(d); p.teleportTo(d.getX() + 1.5, d.getY(), d.getZ() + 1.5); }
            Grants.get(p.server).add(ALEX, p.getUUID(), p.getGameProfile().getName(), null);
            Grants.get(p.server).groups(ALEX, p.getUUID(), Access.Group.ALL_BITS);
            GrantEdits.sync(p.server, p.getUUID());
            taken = e.id;
            Roster.Entry mineOut = out(p);  /* Take ownership brings it out to the taker: the player's own one goes in first */
            if (mineOut != null) Ranch.act(p, hatch, Ranch.Action.CHECK_IN, null);
        }));
        step("own_take_screen", 30, () -> server(p -> { DrekkiEntity d = Ranch.liveOf(taken); if (d != null) DrekkiInteract.openScreen(p, d, false); }),
            () -> ds() != null && ds().getMenu().drekki != null && ALEX.equals(ds().getMenu().drekki.owner()));
        step("own_take_hover", 10, () -> SelfTest.hoverSpot("deal"), () -> ds() != null && ds().shownTip() != null);
        hold("own_take_hover");
        /* Take ownership on the roster: the row's key icon (review 3b, finding 3); it comes out with the taker (finding 10) */
        quiet("own_screen_close", 10, () -> { DrekkiScreen.testMouse = null; SelfTest.close(); });
        step("own_roster", 30, () -> useOn(hatch, Direction.NORTH), () -> hs() != null && takeRow() >= 0 && hs().spot("rowtake" + takeRow()) != null);
        step("own_roster_take_hover", 10, () -> HatcheryScreen.testMouse = hs().spot("rowtake" + takeRow()), () -> hs() != null && hs().shownTip() != null);
        hold("own_roster_take_hover");
        step("own_taken", 30, () -> { HatcheryScreen.testMouse = null; hs().press("rowtake" + takeRow()); },
            () -> { var sv = mc().getSingleplayerServer(); UUID me = mc().player.getUUID();
                return sv != null && Boolean.TRUE.equals(sv.submit(() -> { var e = Ranch.roster(sv).get(taken); return e != null && e.owner.equals(me); }).join()); });
        quiet("own_end", 20, () -> { SelfTest.close(); server(p -> {
            DrekkiEntity d = Ranch.liveOf(taken); if (d != null) d.discard(); Ranch.roster(p.server).remove(taken);
            Grants.get(p.server).groups(ALEX, p.getUUID(), 0); GrantEdits.sync(p.server, p.getUUID());
            p.teleportTo(hatch.getX() + 1.5, hatch.getY(), hatch.getZ() + 5.5);  /* back by the hatchery for the trough steps */
        }); });
    }
}
