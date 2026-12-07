package dev.frosthaven.ranchercompanion.client;

import static dev.frosthaven.ranchercompanion.client.SelfTest.*;

import dev.frosthaven.ranchercompanion.client.screen.DrekkiScreen;
import dev.frosthaven.ranchercompanion.client.screen.HatcheryScreen;
import dev.frosthaven.ranchercompanion.entity.DrekkiEntity;
import dev.frosthaven.ranchercompanion.item.DrekkiData;
import dev.frosthaven.ranchercompanion.item.DrekkiItems;
import dev.frosthaven.ranchercompanion.ranch.Mentors;
import dev.frosthaven.ranchercompanion.ranch.Ranch;
import dev.frosthaven.ranchercompanion.ranch.Roster;
import java.util.List;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.item.ItemStack;

/**
 * The watched walkthrough of the 0.9.0 work (-Drancher_companion.selftest.tour=true, `./gradlew runSelfTestTour`;
 * Shane, 2026-11-28), each scene under a {@link Caption}: the hatchery picker and names (SelfTestSites), the roster's
 * info popup, a Tonic of Unstable Knowledge brewed in a brewing stand and a hatchling from an egg bred with it, the
 * drekki screen's Check out and Return home, the home terrain buff, Soft Landing on a fall from the sky, then the
 * graveyards, the guardian and the abandoned stable (SelfTestGraves). Every scene is also a checked step.
 */
final class SelfTestTour {
    private SelfTestTour() {}

    private static UUID child, first;

    private static void hold(String n) { quiet(n + "_hold", Integer.getInteger("rancher_companion.selftest.hold", 40), () -> {}); }

    private static HatcheryScreen hs() { return mc().screen instanceof HatcheryScreen s ? s : null; }

    private static <T> T on(java.util.function.Supplier<T> f) {
        var s = mc().getSingleplayerServer();
        if (s == null) return null;
        return s.isSameThread() ? f.get() : s.submit(f).join();
    }

    private static ServerPlayer sp() { var s = mc().getSingleplayerServer(); return s == null ? null : s.getPlayerList().getPlayer(mc().player.getUUID()); }

    private static DrekkiEntity live(UUID id) { return id == null ? null : on(() -> sp().serverLevel().getEntity(id) instanceof DrekkiEntity d ? d : null); }

    private static Roster.Entry entry(UUID entity) {
        return on(() -> Ranch.roster(sp().server).of(sp().getUUID()).stream().filter(e -> e.save.hasUUID("UUID") && e.save.getUUID("UUID").equals(entity)).findFirst().orElse(null));
    }

    static void steps(BlockPos o, BlockPos hatch) {
        quiet("tour_intro", 80, () -> Caption.show("Drekki Rancher 0.9.0 walkthrough",
            "Hatchery picker and names, roster info, mentoring, Tonic of Unstable Knowledge, Check out and Return home, home terrain, Soft Landing, graveyards and abandoned stables."));
        SelfTestSites.steps(o, hatch);
        unstable(hatch);
        info(hatch);
        mentoring(hatch);
        screen(hatch);
        softLanding();
        SelfTestGraves.steps(o);
        quiet("tour_end", 100, () -> Caption.show("End of the walkthrough", "Each scene was also a checked step: see [selftest] PASS lines in the log."));
        quiet("tour_hide", 5, Caption::hide);
    }

    /** the roster's "i": traits with tooltips, the astral eye, a close model */
    private static void info(BlockPos hatch) {
        quiet("tour_info_tp", 15, () -> { close(); cmd("tp @s " + (hatch.getX() - 2.5) + " " + hatch.getY() + " " + (hatch.getZ() + 0.5) + " -90 30"); });  /* within reach */
        quiet("tour_info_open", 20, () -> useOn(hatch, Direction.NORTH));
        quiet("cap_tour_info", 1, () -> Caption.show("Roster info", "The i beside the pencil, here on the new hatchling: its traits with their tooltips, its astral eye, and a close look at the model."));
        step("tour_info", 20, () -> { if (hs() != null) hs().press("info" + hs().showRow(childRow())); }, () -> hs() != null && hs().infoOpen());
        step("tour_info_tooltip", 10, () -> HatcheryScreen.testMouse = hs() == null ? null : hs().infoTrait(0),
            () -> hs() != null && hs().infoTrait(0) != null && java.util.Arrays.equals(HatcheryScreen.testMouse, hs().infoTrait(0)));
        hold("tour_info_tooltip");
        quiet("tour_info_close", 10, () -> { HatcheryScreen.testMouse = null; close(); });
    }

    /** the hatchling's row in the hatchery's roster (0 when not found) */
    private static int childRow() {
        UUID id = on(() -> { DrekkiEntity d = live(child); return d == null ? null : d.drekkiId(); });
        if (hs() == null || id == null) return 0;
        var rows = hs().view().rows();
        for (int i = 0; i < rows.size(); i++) if (rows.get(i).id().equals(id)) return i;
        return 0;
    }

    private static UUID elder, elderEntity;

    /** mentoring (Shane, 2026-11-28): the egg up top, the mentor panel below; a Mature mentors, cannot be checked out, stops
     *  from its own screen or the panel's Cancel */
    private static void mentoring(BlockPos hatch) {
        quiet("tour_mentor_setup", 20, () -> on(() -> {
            ServerPlayer p = sp();
            var before = new java.util.HashSet<UUID>();
            for (var e : Ranch.roster(p.server).of(p.getUUID())) before.add(e.id);
            dev.frosthaven.ranchercompanion.ranch.Nest.putEgg(p, hatch, dev.frosthaven.ranchercompanion.item.CreativeEggItem.egg(4));
            dev.frosthaven.ranchercompanion.ranch.Nest.hatch(p, hatch);
            for (var e : Ranch.roster(p.server).of(p.getUUID())) if (!before.contains(e.id)) elder = e.id;
            DrekkiEntity d = Ranch.liveOf(elder);
            if (d != null) {
                elderEntity = d.getUUID();
                d.setLook(3, d.line(), d.diet(), d.astral(), d.horn());
                d.setCustomName(net.minecraft.network.chat.Component.literal("Elder"));
                Ranch.touch(d);  /* its roster copy: Mature, named */
            }
            dev.frosthaven.ranchercompanion.ranch.Nest.putEgg(p, hatch, dev.frosthaven.ranchercompanion.item.CreativeEggItem.egg(2));  /* an egg in the nest, not Ready: the new top half */
            return true;
        }));
        quiet("tour_mentor_open", 20, () -> { close(); cmd("clear @s"); select(8); cmd("tp @s " + (hatch.getX() - 2.5) + " " + hatch.getY() + " " + (hatch.getZ() + 0.5) + " -90 30"); });
        quiet("tour_mentor_use", 10, () -> useOn(hatch, Direction.NORTH));
        quiet("cap_tour_mentor", 1, () -> Caption.show("Mentoring", "The egg sits up top; below it the mentor panel. Select a Mature drekki checked in here and press Set mentor."));
        step("tour_mentor_layout", 15, () -> { if (hs() != null) { hs().select(elder); hs().showRow(rowOf(elder)); HatcheryScreen.testMouse = hs().spot("mentor"); } },
            () -> hs() != null && !hs().view().egg().isEmpty());
        hold("tour_mentor_layout");
        quiet("cap_tour_mentor_set", 1, () -> Caption.show("Mentoring", "While a hatchery has a mentor, every drekki checked in here grows and kindles its astral as if out with you."));
        step("tour_mentor_set", 20, () -> { if (hs() != null) hs().press("mentor"); },
            () -> hs() != null && hs().view().rows().stream().anyMatch(r -> r.mentoring() && r.id().equals(elder)) && on(() -> Mentors.of(sp().server, Roster.at(sp().serverLevel(), hatch)) != null));
        hold("tour_mentor_set");
        quiet("cap_tour_mentor_stays", 1, () -> Caption.show("A mentor stays", "It cannot be checked out or transferred until it stops mentoring."));
        step("tour_mentor_no_checkout", 10, () -> { if (hs() != null) { hs().select(elder); HatcheryScreen.testMouse = hs().spot("out"); } },
            () -> hs() != null && hs().shownTip() != null && hs().shownTip().get(0).getString().startsWith("Mentoring"));
        hold("tour_mentor_no_checkout");
        /* its own screen: Stop mentoring in Check out's place */
        quiet("tour_mentor_to_elder", 15, () -> { HatcheryScreen.testMouse = null; close(); DrekkiEntity d = clientEntity(elderEntity); if (d != null) near(d); });
        step("tour_mentor_screen", 20, () -> { DrekkiEntity d = clientEntity(elderEntity); if (d != null) mc().gameMode.interact(mc().player, d, net.minecraft.world.InteractionHand.MAIN_HAND); },
            () -> SelfTest.ds() != null);
        quiet("cap_tour_mentor_stop", 1, () -> Caption.show("Stop mentoring", "On the mentor's own screen, Stop mentoring takes Check out's place."));
        step("tour_mentor_stop_button", 15, () -> hoverSpot("stop_mentoring"), () -> SelfTest.ds() != null && SelfTest.ds().spot("stop_mentoring") != null);
        hold("tour_mentor_stop_button");
        step("tour_mentor_stopped", 20, () -> clickSpot("stop_mentoring"), () -> on(() -> Mentors.of(sp().server, Roster.at(sp().serverLevel(), hatch)) == null));
        /* and the panel's Cancel */
        quiet("tour_mentor_reopen", 15, () -> { DrekkiScreen.testMouse = null; close(); cmd("clear @s"); select(8); cmd("tp @s " + (hatch.getX() - 2.5) + " " + hatch.getY() + " " + (hatch.getZ() + 0.5) + " -90 30"); });
        quiet("tour_mentor_reuse", 10, () -> useOn(hatch, Direction.NORTH));
        step("tour_mentor_again", 20, () -> { if (hs() != null) { hs().select(elder); hs().press("mentor"); } },
            () -> hs() != null && hs().view().rows().stream().anyMatch(r -> r.mentoring() && r.id().equals(elder)));
        quiet("cap_tour_mentor_cancel", 1, () -> Caption.show("Cancel", "The panel's Cancel ends it too."));
        step("tour_mentor_cancel_button", 10, () -> { if (hs() != null) HatcheryScreen.testMouse = hs().spot("mentor"); },
            () -> hs() != null && hs().shownTip() != null && hs().shownTip().get(0).getString().contains("steps down"));
        hold("tour_mentor_cancel_button");
        step("tour_mentor_cancelled", 20, () -> { if (hs() != null) hs().press("mentor"); },
            () -> hs() != null && hs().view().rows().stream().noneMatch(HatcheryView_mentoring()) && on(() -> Mentors.of(sp().server, Roster.at(sp().serverLevel(), hatch)) == null));
        quiet("tour_mentor_end", 10, () -> { HatcheryScreen.testMouse = null; on(() -> { dev.frosthaven.ranchercompanion.ranch.Nest.takeEgg(sp(), hatch); return true; }); close(); });
    }

    private static java.util.function.Predicate<dev.frosthaven.ranchercompanion.net.HatcheryView.Row> HatcheryView_mentoring() { return dev.frosthaven.ranchercompanion.net.HatcheryView.Row::mentoring; }

    private static int rowOf(UUID id) {
        if (hs() == null || id == null) return 0;
        var rows = hs().view().rows();
        for (int i = 0; i < rows.size(); i++) if (rows.get(i).id().equals(id)) return i;
        return 0;
    }

    private static DrekkiEntity clientEntity(UUID id) {
        if (mc().level == null || id == null) return null;
        for (var e : mc().level.entitiesForRendering()) if (e instanceof DrekkiEntity d && d.getUUID().equals(id)) return d;
        return null;
    }

    /** brewed for real: three Potions of Horizons and a shulker shell (the End's material) */
    private static void unstable(BlockPos hatch) {
        BlockPos stand = hatch.offset(-4, 0, 3);
        quiet("tour_brew_place", 20, () -> {
            String horizons = "{id:\"minecraft:potion\",count:1,components:{\"minecraft:potion_contents\":{potion:\"rancher_companion:horizons\"}}";
            cmd("setblock " + at(stand) + " minecraft:brewing_stand{Fuel:20b,Items:[" + horizons + ",Slot:0b}," + horizons + ",Slot:1b}," + horizons + ",Slot:2b},"
                + "{id:\"minecraft:shulker_shell\",count:1,Slot:3b}]} replace");
            cmd("tp @s " + (stand.getX() - 1.5) + " " + stand.getY() + " " + (stand.getZ() + 0.5) + " facing " + (stand.getX() + 0.5) + " " + (stand.getY() + 0.5) + " " + (stand.getZ() + 0.5));
        });
        quiet("cap_tour_brew", 1, () -> Caption.show("Tonic of Unstable Knowledge", "Brewed: Potion of Horizons + shulker shell (power from the End). Also mixes in a heated Create basin."));
        quiet("tour_brew_open", 15, () -> useOn(stand, Direction.WEST));
        stepUntil("tour_brewed", 20, 30, () -> {}, () -> mc().player.containerMenu.getSlot(0).getItem().is(DrekkiItems.TONICS.get(9).get()));
        hold("tour_brewed");
        quiet("tour_brew_close", 10, () -> { close(); cmd("setblock " + at(stand) + " air"); });
        /* its effect: an egg bred with it, ready, put in the nest and hatched */
        quiet("cap_tour_hatch", 1, () -> Caption.show("Bred with Unstable Knowledge", "The child hatches with the Horizons slot already open and all 6 slots filled: its rolled traits, then random ones by rarity."));
        step("tour_hatched", 40, () -> on(() -> {
            ServerPlayer p = sp();
            var r = p.getRandom();
            List<String> traits = dev.frosthaven.ranchercompanion.ranch.Pairing.lessened(List.of("soft_landing", "hearty"), new ItemStack(DrekkiItems.TONICS.get(9).get()), r);
            CompoundTag bred = new CompoundTag();
            bred.putInt("Line", 3); bred.putInt("Astral", 1); bred.putInt("Horn", 1);
            ListTag t = new ListTag();
            for (String s : traits) t.add(StringTag.valueOf(s));
            bred.put("Traits", t);
            bred.putBoolean("Horizons", true);
            ItemStack egg = dev.frosthaven.ranchercompanion.item.CreativeEggItem.egg(4);
            egg.set(DrekkiData.BRED.get(), bred);
            var before = new java.util.HashSet<UUID>();
            for (var e : Ranch.roster(p.server).of(p.getUUID())) before.add(e.id);
            dev.frosthaven.ranchercompanion.ranch.Nest.putEgg(p, hatch, egg);
            dev.frosthaven.ranchercompanion.ranch.Nest.hatch(p, hatch);
            for (var e : Ranch.roster(p.server).of(p.getUUID())) if (!before.contains(e.id) && e.save.hasUUID("UUID")) child = e.save.getUUID("UUID");
            Roster.Entry out = Ranch.roster(p.server).out(p.getUUID());
            first = out != null && out.save.hasUUID("UUID") ? out.save.getUUID("UUID") : null;
            return true;
        }), () -> { DrekkiEntity d = live(child); return d != null && on(() -> d.life.traits.size() == 6 && d.life.horizons); });
    }

    /** its screen: six traits and the open sixth slot; Check out (the one out goes home first), then Return home; the home buff */
    private static void screen(BlockPos hatch) {
        quiet("tour_to_child", 20, () -> { close(); cmd("clear @s"); select(8); DrekkiEntity d = live(child); if (d != null) near(d); });
        step("tour_child_screen", 20, () -> { DrekkiEntity d = clientChild(); if (d != null) mc().gameMode.interact(mc().player, d, net.minecraft.world.InteractionHand.MAIN_HAND); },
            () -> SelfTest.ds() != null);
        quiet("cap_tour_traits", 1, () -> Caption.show("Six traits", "The hatchling's six traits; the emerald marks the sixth slot that Horizons opens."));
        step("tour_child_traits", 15, () -> { clickSpot("tab_traits"); hoverSpot("horizons"); }, () -> SelfTest.ds() != null && SelfTest.ds().spot("trait5") != null);
        hold("tour_child_traits");
        quiet("cap_tour_check_out", 1, () -> Caption.show("Check out", "A drekki at its hatchery while you have one out: Check out sends the other home to its own hatchery first."));
        step("tour_check_out_button", 15, () -> { clickSpot("tab_details"); hoverSpot("check_out"); }, () -> SelfTest.ds() != null && SelfTest.ds().spot("check_out") != null);
        hold("tour_check_out_button");
        step("tour_checked_out", 30, () -> clickSpot("check_out"), () -> {
            Roster.Entry c = entry(child), f = first == null ? null : entry(first);
            return c != null && c.where == Roster.Where.OUT && (f == null || f.where == Roster.Where.HOME);
        });
        /* checked out, the screen closes: open it again on the drekki now out with the player */
        stepUntil("tour_child_reopen", 20, 5, () -> {
            DrekkiEntity d = clientChild();
            if (SelfTest.ds() == null && d != null) { near(d); mc().gameMode.interact(mc().player, d, net.minecraft.world.InteractionHand.MAIN_HAND); }
        }, () -> SelfTest.ds() != null);
        quiet("tour_child_details", 5, () -> clickSpot("tab_details"));
        quiet("cap_tour_return_home", 1, () -> Caption.show("Return home", "Any drekki of yours away from home, working or with you: off its job if needed, then back to its hatchery."));
        step("tour_return_home_button", 20, () -> hoverSpot("recall"), () -> SelfTest.ds() != null && SelfTest.ds().spot("recall") != null);
        hold("tour_return_home_button");
        /* the home terrain buff: its astral made the one of where it stands */
        quiet("cap_tour_home", 1, () -> Caption.show("Home terrain", "On ground that matches its astral, the mood line shows a house in the eye's color: half cooldowns there."));
        step("tour_home_buff", 40, () -> on(() -> {
            DrekkiEntity d = live(child);
            if (d != null) d.setLook(d.stage(), d.line(), d.diet(), dev.frosthaven.ranchercompanion.life.Places.astral(d.level(), d.blockPosition()), d.horn());
            return true;
        }), () -> { DrekkiEntity d = clientChild(); return d != null && d.homeLift() && SelfTest.ds() != null && SelfTest.ds().spot("home") != null; });
        step("tour_home_tooltip", 10, () -> hoverSpot("home"), () -> SelfTest.ds() != null && java.util.Arrays.equals(DrekkiScreen.testMouse, SelfTest.ds().spot("home")));
        hold("tour_home_tooltip");
        quiet("tour_screen_close", 10, () -> { DrekkiScreen.testMouse = null; close(); });
    }

    private static DrekkiEntity clientChild() {
        if (mc().level == null || child == null) return null;
        for (var e : mc().level.entitiesForRendering()) if (e instanceof DrekkiEntity d && d.getUUID().equals(child)) return d;
        return null;
    }

    /** Soft Landing: the drekki stays on the ground; the player drops from 45 blocks up beside it, in survival */
    private static void softLanding() {
        quiet("tour_fall_prep", 30, () -> {
            on(() -> { DrekkiEntity d = live(child); if (d != null) { d.setStaying(true); d.goHere = null; } return true; });
            DrekkiEntity d = clientChild();
            if (d == null) return;
            cmd("effect clear @s");
            cmd("gamemode survival");
            cmd("tp @s " + (d.getX() + 1) + " " + (d.getY() + 45) + " " + d.getZ() + " 90 70");  /* above the drekki's own ground: never off the edge */
        });
        quiet("cap_tour_fall", 1, () -> Caption.show("Soft Landing", "Out of fuel, 45 blocks up: the drekki on the ground (any height, 32 blocks across) casts Slow Falling just before the landing."));
        stepUntil("tour_soft_landing", 10, 10, () -> {}, () -> mc().player.hasEffect(MobEffects.SLOW_FALLING));
        stepUntil("tour_landed_unhurt", 10, 20, () -> {}, () -> mc().player.onGround() && mc().player.getHealth() >= mc().player.getMaxHealth());
        hold("tour_landed");
        quiet("tour_fall_end", 10, () -> cmd("gamemode creative"));
        /* Return home, used: the hatchling goes back to its hatchery (it would follow into the graveyards and pick up the loot) */
        quiet("cap_tour_sent_home", 1, () -> Caption.show("Return home", "Pressed: the hatchling goes back to its hatchery from out here."));
        step("tour_sent_home", 30, () -> on(() -> { DrekkiEntity d = live(child); if (d != null) dev.frosthaven.ranchercompanion.ranch.Checkout.returnHome(sp(), d); return true; }),
            () -> { Roster.Entry e = entry(child); return e != null && e.where == Roster.Where.HOME; });
        hold("tour_sent_home");
    }
}
