package dev.frosthaven.ranchercompanion.client;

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
import dev.frosthaven.ranchercompanion.life.DietPick;
import dev.frosthaven.ranchercompanion.life.Life;
import dev.frosthaven.ranchercompanion.look.Diet;
import dev.frosthaven.ranchercompanion.ranch.Access;
import dev.frosthaven.ranchercompanion.ranch.GrantEdits;
import dev.frosthaven.ranchercompanion.ranch.Grants;
import dev.frosthaven.ranchercompanion.ranch.Ranch;
import dev.frosthaven.ranchercompanion.ranch.Roster;
import java.nio.charset.StandardCharsets;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerPlayer;

/**
 * A pup's diet pick in the real game (with -Drancher_companion.selftest.diet=true, `./gradlew runSelfTestDiet`; spec,
 * Pup diet pick): the pup's screen on Random, a pick made by a click on its cell, a cell's hover, the selector dimmed
 * for a guest without Breed (a pup of the stand-in "Alex" with Care and Handle granted to the player), the roster's
 * marks (one Random pup, one picked) and the grown drekki's screen with its diet fixed.
 */
final class SelfTestDiet {
    private SelfTestDiet() {}

    private static final int HOLD = Integer.getInteger("rancher_companion.selftest.hold", 40);
    private static final UUID ALEX = UUID.nameUUIDFromBytes("OfflinePlayer:Alex".getBytes(StandardCharsets.UTF_8));
    private static UUID guest, second;

    private static HatcheryScreen hs() { return mc().screen instanceof HatcheryScreen s ? s : null; }
    private static void hold(String n) { quiet(n + "_hold", HOLD, () -> {}); }

    private static void server(java.util.function.Consumer<ServerPlayer> act) {
        var server = mc().getSingleplayerServer();
        UUID me = mc().player.getUUID();
        if (server != null) server.execute(() -> { var p = server.getPlayerList().getPlayer(me); if (p != null) act.accept(p); });
    }

    /** a pup hatched at the hatchery for the player; its roster id */
    private static UUID hatch(ServerPlayer p, BlockPos hatch) {
        dev.frosthaven.ranchercompanion.ranch.Nest.putEgg(p, hatch, dev.frosthaven.ranchercompanion.item.CreativeEggItem.egg(4));
        dev.frosthaven.ranchercompanion.ranch.Nest.hatch(p, hatch);
        var mine = Ranch.roster(p.server).of(p.getUUID());
        return mine.get(mine.size() - 1).id;
    }

    private static boolean picked(int pick) { DrekkiEntity d = SelfTest.pup(); return d != null && DietPick.of(d) == pick; }

    static void steps(BlockPos hatch) {
        quiet("diet_quiet_chat", 10, () -> { SelfTest.cmd("gamerule sendCommandFeedback false"); mc().gui.getChat().clearMessages(false); });  /* no command lines over the pictures */
        quiet("diet_near", 20, () -> { SelfTest.near(SelfTest.pup()); SelfTest.look(); });
        step("pup_screen_diet_random", 30, () -> { DrekkiScreen.testMouse = new int[]{2, 2}; SelfTest.interact("open its screen"); },
            () -> ds() != null && ds().spot("diet_pick0") != null && picked(DietPick.RANDOM));
        hold("pup_screen_diet_random");
        step("pup_screen_diet_picked", 20, () -> { SelfTest.clickSpot("diet_pick" + (Diet.SEED.ordinal() + 1)); DrekkiScreen.testMouse = new int[]{2, 2}; },
            () -> ds() != null && picked(Diet.SEED.ordinal() + 1));
        hold("pup_screen_diet_picked");
        step("pup_screen_diet_hover", 10, () -> SelfTest.hoverSpot("diet_pick" + (Diet.RAW.ordinal() + 1)), () -> ds() != null && ds().shownTip() != null);
        hold("pup_screen_diet_hover");
        quiet("diet_close", 10, () -> { DrekkiScreen.testMouse = null; SelfTest.close(); });
        /* a guest: a pup of Alex's at the player's hatchery, Care and Handle granted to the player, no Breed */
        quiet("diet_guest_setup", 40, () -> server(p -> {
            UUID id = hatch(p, hatch);
            Roster.Entry e = Ranch.roster(p.server).get(id);
            Ranch.roster(p.server).setOwner(e, ALEX);
            DrekkiEntity d = Ranch.liveOf(id);
            if (d != null) { d.bind(ALEX, id, d.home()); Ranch.touch(d); p.teleportTo(d.getX() + 1.5, d.getY(), d.getZ() + 1.5); }
            Grants.get(p.server).add(ALEX, p.getUUID(), p.getGameProfile().getName(), null);
            Grants.get(p.server).groups(ALEX, p.getUUID(), Access.Group.CARE.bit | Access.Group.HANDLE.bit);
            GrantEdits.sync(p.server, p.getUUID());
            if (p.server.getProfileCache() != null) p.server.getProfileCache().add(new GameProfile(ALEX, "Alex"));
            guest = id;
        }));
        step("pup_screen_diet_locked_for_guest", 30, () -> server(p -> { DrekkiEntity d = Ranch.liveOf(guest); if (d != null) DrekkiInteract.openScreen(p, d, false); }),
            () -> ds() != null && ds().getMenu().drekki != null && ALEX.equals(ds().getMenu().drekki.owner()) && ds().spot("diet_pick0") != null);
        step("pup_screen_diet_locked_for_guest_hover", 10, () -> SelfTest.hoverSpot("diet_pick" + (Diet.ROOT.ordinal() + 1)), () -> ds() != null && ds().shownTip() != null);
        hold("pup_screen_diet_locked_for_guest");
        quiet("diet_guest_end", 20, () -> { DrekkiScreen.testMouse = null; SelfTest.close(); server(p -> {
            DrekkiEntity d = Ranch.liveOf(guest); if (d != null) d.discard(); Ranch.roster(p.server).remove(guest);
            Grants.get(p.server).groups(ALEX, p.getUUID(), 0); GrantEdits.sync(p.server, p.getUUID());
            second = hatch(p, hatch);  /* a Random pup at home beside the picked one out with the player */
            p.teleportTo(hatch.getX() - 2.5, hatch.getY(), hatch.getZ() + 0.5);
        }); });
        step("roster_pup_diet_marks", 30, () -> { HatcheryScreen.testMouse = new int[]{2, 2}; useOn(hatch, Direction.NORTH); },
            () -> hs() != null && hs().view().rows().stream().filter(r -> r.stage() == 1).count() >= 2);
        hold("roster_pup_diet_marks");
        quiet("diet_roster_close", 10, () -> { HatcheryScreen.testMouse = null; SelfTest.close(); server(p -> {  /* the Random pup at home goes: the grown shot is the picked one's */
            DrekkiEntity d = Ranch.liveOf(second); if (d != null) d.discard(); Ranch.roster(p.server).remove(second); }); });
        /* grown: travel just short of the Fledgling stage; its diet is the pick, the selector gone */
        quiet("diet_grow", 60, () -> { SelfTest.life(d -> d.life.travel = Life.stageTicks(7) - 20); });
        quiet("diet_grow_near", 20, () -> { SelfTest.near(SelfTest.pup()); SelfTest.look(); mc().gui.getChat().clearMessages(false); });
        step("grown_drekki_screen_diet_fixed", 30, () -> { DrekkiScreen.testMouse = new int[]{2, 2}; SelfTest.interact("open its screen"); },
            () -> ds() != null && ds().getMenu().drekki.stage() == 2 && ds().getMenu().drekki.diet() == Diet.SEED.ordinal() && ds().spot("diet_pick0") == null);
        hold("grown_drekki_screen_diet_fixed");
        /* the hatchery picker's name (its default, 16 characters, a long one): it fits or ends in "...", the full name on hover */
        for (String[] n : new String[][]{{"default", ""}, {"sixteen", "Sunny Meadow Pen"}, {"long", "The Great Northern Drekki Ranch"}}) {
            quiet("picker_name_" + n[0], 10, () -> { SelfTest.close(); server(p -> {
                if (p.level().getBlockEntity(hatch) instanceof dev.frosthaven.ranchercompanion.block.HatcheryBlockEntity be)
                    be.setName(n[1].isEmpty() ? null : net.minecraft.network.chat.Component.literal(n[1]));
                p.teleportTo(hatch.getX() - 2.5, hatch.getY(), hatch.getZ() + 0.5); }); });
            step("hatchery_picker_" + n[0], 30, () -> { HatcheryScreen.testMouse = new int[]{2, 2}; useOn(hatch, Direction.NORTH); }, () -> hs() != null && hs().spot("picker") != null);
            step("hatchery_picker_" + n[0] + "_hover", 10, () -> HatcheryScreen.testMouse = hs().spot("picker"), () -> hs() != null && hs().shownTip() != null);
            hold("hatchery_picker_" + n[0]);
        }
        quiet("picker_name_reset", 10, () -> { HatcheryScreen.testMouse = null; SelfTest.close(); server(p -> {
            if (p.level().getBlockEntity(hatch) instanceof dev.frosthaven.ranchercompanion.block.HatcheryBlockEntity be) be.setName(null); }); });
        /* the trough window's link label: centered on the strip's wood, no box (Shane, 2026-12-07); linked, a long name cut
           with its full name on hover, and not linked (a trough far from any hatchery) */
        BlockPos tr = hatch.offset(-3, 0, 2), far = hatch.offset(-3, 0, 300);
        quiet("trough_label_setup", 20, () -> { SelfTest.close(); server(p -> {
            var l = p.serverLevel();
            for (BlockPos at : new BlockPos[]{tr, far}) {
                l.setBlockAndUpdate(at.below(), net.minecraft.world.level.block.Blocks.STONE.defaultBlockState());
                l.setBlockAndUpdate(at, dev.frosthaven.ranchercompanion.block.DrekkiBlocks.TROUGH.get().defaultBlockState());
                if (l.getBlockEntity(at) instanceof dev.frosthaven.ranchercompanion.block.TroughBlockEntity be) {
                    be.claim(p.getUUID()); be.setLink(at == tr ? net.minecraft.core.GlobalPos.of(l.dimension(), hatch) : null); }
            }
            p.teleportTo(tr.getX() + 0.5, tr.getY(), tr.getZ() + 2.5); }); });
        step("trough_window_link_label_centered", 20, () -> useOn(tr, Direction.UP),
            () -> mc().screen instanceof dev.frosthaven.ranchercompanion.client.screen.TroughScreen ts && ts.getMenu().link != null && ts.getMenu().link.getString().startsWith("Linked"));
        hold("trough_window_link_label_centered");
        quiet("trough_label_long", 10, () -> { SelfTest.close(); server(p -> { if (p.level().getBlockEntity(hatch) instanceof dev.frosthaven.ranchercompanion.block.HatcheryBlockEntity be)
            be.setName(net.minecraft.network.chat.Component.literal("The Great Northern Drekki Hatchery of the Silver Hills")); }); });
        step("trough_window_link_label_long_name", 20, () -> useOn(tr, Direction.UP),
            () -> mc().screen instanceof dev.frosthaven.ranchercompanion.client.screen.TroughScreen ts && ts.getMenu().link != null && ts.getMenu().link.getString().contains("Silver"));
        step("trough_window_link_label_long_name_hover", 10, () -> dev.frosthaven.ranchercompanion.client.screen.TroughScreen.testMouse = ((dev.frosthaven.ranchercompanion.client.screen.TroughScreen) mc().screen).linkSpot(),
            () -> mc().screen instanceof dev.frosthaven.ranchercompanion.client.screen.TroughScreen);
        hold("trough_window_link_label_long_name");
        quiet("trough_label_far", 20, () -> { dev.frosthaven.ranchercompanion.client.screen.TroughScreen.testMouse = null; SelfTest.close(); server(p -> {
            if (p.level().getBlockEntity(hatch) instanceof dev.frosthaven.ranchercompanion.block.HatcheryBlockEntity be) {
                be.setName(null); be.claim(ALEX); dev.frosthaven.ranchercompanion.ranch.Hatcheries.get(p.server).note(be); }  /* the player has no hatchery for a while: nothing to link to */
            if (p.serverLevel().getBlockEntity(far) instanceof dev.frosthaven.ranchercompanion.block.TroughBlockEntity t) t.setLink(null);
            p.teleportTo(far.getX() + 0.5, far.getY(), far.getZ() + 2.5); }); });
        step("trough_window_not_linked_label", 30, () -> useOn(far, Direction.UP),
            () -> mc().screen instanceof dev.frosthaven.ranchercompanion.client.screen.TroughScreen ts && ts.getMenu().link != null && ts.getMenu().link.getString().startsWith("Not"));
        hold("trough_window_not_linked_label");
        quiet("trough_label_end", 10, () -> { SelfTest.close(); server(p -> { p.serverLevel().removeBlock(tr, false); p.serverLevel().removeBlock(far, false);
            if (p.level().getBlockEntity(hatch) instanceof dev.frosthaven.ranchercompanion.block.HatcheryBlockEntity be) { be.claim(p.getUUID()); dev.frosthaven.ranchercompanion.ranch.Hatcheries.get(p.server).note(be); }
            p.teleportTo(hatch.getX() - 2.5, hatch.getY(), hatch.getZ() + 0.5); }); });
        quiet("diet_end", 10, () -> { DrekkiScreen.testMouse = null; SelfTest.close(); SelfTest.cmd("gamerule sendCommandFeedback true"); });
    }
}
