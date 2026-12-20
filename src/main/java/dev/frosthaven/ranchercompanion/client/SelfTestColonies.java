package dev.frosthaven.ranchercompanion.client;

import static dev.frosthaven.ranchercompanion.client.SelfTest.at;
import static dev.frosthaven.ranchercompanion.client.SelfTest.close;
import static dev.frosthaven.ranchercompanion.client.SelfTest.cmd;
import static dev.frosthaven.ranchercompanion.client.SelfTest.mc;
import static dev.frosthaven.ranchercompanion.client.SelfTest.pup;
import static dev.frosthaven.ranchercompanion.client.SelfTest.quiet;
import static dev.frosthaven.ranchercompanion.client.SelfTest.step;
import static dev.frosthaven.ranchercompanion.client.SelfTest.stepUntil;
import static dev.frosthaven.ranchercompanion.client.SelfTest.useOn;

import dev.frosthaven.ranchercompanion.compat.minecolonies.client.ColonyClientKit;
import dev.frosthaven.ranchercompanion.entity.DrekkiEntity;
import dev.frosthaven.ranchercompanion.look.Astral;
import dev.frosthaven.ranchercompanion.client.screen.HatcheryScreen;
import dev.frosthaven.ranchercompanion.ranch.ColonyRules;
import dev.frosthaven.ranchercompanion.ranch.Mentors;
import dev.frosthaven.ranchercompanion.ranch.Ranch;
import dev.frosthaven.ranchercompanion.ranch.Roster;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerPlayer;

/**
 * MineColonies jobs in the real game (with -Drancher_companion.selftest.colonies=true and MineColonies in run/mods; spec,
 * MineColonies jobs): a colony of five built huts 70 blocks east (town hall, guard tower, warehouse, two homes). The
 * guard tower's window lists the Drekki tab; the tab shows the drekki travelling with the player and Hire; hired, it
 * patrols and fights a husk; the town hall's Drekki button and list; Dismiss sends it home; a Solar drekki hired at the
 * warehouse picks up a home's cobblestone and brings it to the warehouse, then sleeps on Straw Bedding by it at night.
 */
final class SelfTestColonies {
    private SelfTestColonies() {}

    private static final int HOLD = Integer.getInteger("rancher_companion.selftest.hold", 40);
    private static void hold(String n) { quiet(n + "_hold", HOLD, () -> {}); }

    private static <T> T on(java.util.function.Supplier<T> f) {
        var s = mc().getSingleplayerServer();
        if (s == null) return null;
        return s.isSameThread() ? f.get() : s.submit(f).join();
    }

    private static ServerPlayer sp() { var s = mc().getSingleplayerServer(); return s == null ? null : s.getPlayerList().getPlayer(mc().player.getUUID()); }

    /** JourneyMap's full map, zoomed in on this spot (reflection: JourneyMap's client classes are not on the compile path) */
    private static void fullMap(double x, double z) {
        try {
            Class<?> ui = Class.forName("journeymap.client.ui.UIManager");
            Object map = ui.getMethod("getOrOpenFullscreenMap").invoke(ui.getField("INSTANCE").get(null));
            for (int i = 0; i < 4; i++) map.getClass().getMethod("zoomIn").invoke(map);
            map.getClass().getMethod("centerOn", double.class, double.class).invoke(map, x, z);
        } catch (ReflectiveOperationException e) { dev.frosthaven.ranchercompanion.RancherCompanion.LOG.warn("[selftest] no JourneyMap full map: {}", e.toString()); }
    }

    /** the mentor the scene sets for the settings shots */
    private static java.util.UUID mentorId;

    private static HatcheryScreen hs() { return mc().screen instanceof HatcheryScreen h ? h : null; }

    private static DrekkiEntity mine() {
        return on(() -> { var e = Ranch.roster(sp().server).out(sp().getUUID()); if (e == null) e = work(); return e == null ? null : Ranch.liveOf(e.id); });
    }

    private static Roster.Entry work() {
        return on(() -> Ranch.roster(sp().server).inColonies().stream().filter(e -> e.owner.equals(sp().getUUID())).findFirst().orElse(null));
    }

    private static Object colony;
    private static java.util.UUID hired;

    static void steps(BlockPos o, BlockPos hatch) {
        BlockPos c = o.offset(70, 0, 0), hall = c, tower = c.offset(0, 0, 10), warehouse = c.offset(12, 0, 0),
            home1 = c.offset(12, 0, 10), home2 = c.offset(6, 0, 16), bed = warehouse.offset(3, 0, 3),
            stableHatch = c.offset(-2, 0, 18), stableHut = c.offset(-2, 0, 21);  /* the colony's Drekki Stable: only its drekki take colony jobs (Part 2) */
        quiet("col_intro", 80, () -> Caption.show("MineColonies jobs", "Drekki hired as colony guards and couriers through a Drekki tab in the guard tower, barracks tower and warehouse."));
        quiet("col_build", 60, () -> {
            close();
            cmd("time set 1000");
            cmd("fill " + at(c.offset(-4, -1, -4)) + " " + at(c.offset(20, -1, 22)) + " stone");
            cmd("fill " + at(c.offset(-4, 0, -4)) + " " + at(c.offset(20, 8, 22)) + " air");
            on(() -> {
                var l = sp().serverLevel();
                var col = dev.frosthaven.ranchercompanion.compat.minecolonies.ColonyTestKit.colony(l, hall, sp());
                colony = col;
                dev.frosthaven.ranchercompanion.compat.minecolonies.ColonyTestKit.guardTower(l, col, tower, 1);
                dev.frosthaven.ranchercompanion.compat.minecolonies.ColonyTestKit.warehouse(l, col, warehouse, 1);
                dev.frosthaven.ranchercompanion.compat.minecolonies.ColonyTestKit.home(l, col, home1, 1);
                dev.frosthaven.ranchercompanion.compat.minecolonies.ColonyTestKit.home(l, col, home2, 1);
                dev.frosthaven.ranchercompanion.compat.minecolonies.stable.StableTestKit.stable(l, col, stableHut, 1, stableHatch, java.util.List.of());
                l.setBlockAndUpdate(stableHatch.above(4), net.minecraft.world.level.block.Blocks.OAK_PLANKS.defaultBlockState());
                return null;
            });
        });
        quiet("col_buildings", 40, () -> dev.frosthaven.ranchercompanion.RancherCompanion.LOG.info("[selftest] colony buildings: {}",
            (String) on(() -> dev.frosthaven.ranchercompanion.compat.minecolonies.ColonyTestKit.describe((com.minecolonies.api.colony.IColony) colony))));
        /* the pup out with the player becomes a Mature with a Lunar eye: a guard */
        quiet("col_guard_ready", 20, () -> on(() -> { DrekkiEntity d = pup(); if (d == null) d = mine(); var s = Ranch.liveOf(Ranch.roster(sp().server).out(sp().getUUID()).id);
            s.setLook(3, s.line(), s.diet(), Astral.LUNAR, s.horn()); s.applyStageHealth(true); Ranch.touch(s);
            var r = Ranch.roster(sp().server); r.setBase(r.get(s.drekkiId()), Roster.at(sp().serverLevel(), stableHatch));  /* its home the colony's stable */
            return null; }));
        /* the scene is about the jobs: the drekki is brought along beside the player (following after a teleport is the tour's) */
        quiet("col_walk", 60, () -> cmd("tp @s " + (tower.getX() + 3.5) + " " + tower.getY() + " " + (tower.getZ() + 0.5) + " 90 20"));
        quiet("col_bring_guard", 40, () -> on(() -> { var e = Ranch.roster(sp().server).out(sp().getUUID()); var d = e == null ? null : Ranch.liveOf(e.id);
            if (d != null) d.teleportTo(tower.getX() + 2.5, tower.getY(), tower.getZ() + 1.5); return null; }));
        stepUntil("col_drekki_near", 10, 150, () -> {}, () -> { DrekkiEntity d = mine(); return d != null && d.position().distanceTo(net.minecraft.world.phys.Vec3.atCenterOf(tower)) < 5; });
        quiet("cap_col_tab", 1, () -> Caption.show("The guard tower's window", "MineColonies' own hut window: the Drekki tab sits among its tabs."));
        step("col_tower_window", 40, () -> useOn(tower, Direction.UP), () -> ColonyClientKit.anyWindow() && ColonyClientKit.tabListed(tower));
        hold("col_tower_window");
        quiet("cap_col_hire", 1, () -> Caption.show("The Drekki tab", "The stables' job slots (2 per stable at level 1, one more per level), the hut's, and your drekki beside the hut with Hire."));
        step("col_tab", 30, () -> ColonyClientKit.openTab(tower), () -> ColonyClientKit.tab() != null && ColonyClientKit.why().isEmpty());
        hold("col_tab");
        step("col_hired", 40, () -> ColonyClientKit.pressHire(), () -> { var e = work(); return e != null && e.role == ColonyRules.GUARD && ColonyClientKit.hiredShown() == 1; });
        hold("col_hired");
        /* its rank letters in the hired row, with a long name (cut before the letters) and rare blood's star */
        net.minecraft.network.chat.Component[] named = new net.minecraft.network.chat.Component[1];
        quiet("col_long_name", 20, () -> { close(); on(() -> { var e = work(); DrekkiEntity d = e == null ? null : Ranch.liveOf(e.id);
            if (d != null) { named[0] = d.getCustomName(); d.setCustomName(net.minecraft.network.chat.Component.literal("Bartholomew Thistlewaite")); d.life.rareBlood = true; d.ranksChanged(); Ranch.touch(d); }
            return null; }); });
        step("col_tab_long_name_window", 40, () -> useOn(tower, Direction.UP), () -> ColonyClientKit.anyWindow());
        step("hut_drekki_tab_ranks_long_name", 30, () -> ColonyClientKit.openTab(tower), () -> ColonyClientKit.tab() != null && ColonyClientKit.hiredShown() == 1);
        hold("hut_drekki_tab_ranks_long_name");
        quiet("col_long_name_off", 20, () -> on(() -> { var e = work(); DrekkiEntity d = e == null ? null : Ranch.liveOf(e.id);
            if (d != null) { d.setCustomName(named[0]); d.life.rareBlood = false; d.ranksChanged(); Ranch.touch(d); } return null; }));
        step("col_tab_reopen", 40, () -> { close(); useOn(tower, Direction.UP); }, () -> ColonyClientKit.anyWindow());
        step("hut_drekki_tab_ranks", 30, () -> ColonyClientKit.openTab(tower), () -> ColonyClientKit.tab() != null && ColonyClientKit.hiredShown() == 1);
        hold("hut_drekki_tab_ranks");
        /* the drekki lists' sort icons (Shane, 2026-12-20): Coat on a click, kept for this hut; its name on hover */
        step("hut_drekki_tab_sort_coat", 20, () -> { var p = ColonyClientKit.hutSort(); if (p != null) p.press(dev.frosthaven.ranchercompanion.look.ListSort.Key.COAT); },
            () -> ColonyClientKit.hutSort() != null && ColonyClientKit.hutSort().state().equals(new dev.frosthaven.ranchercompanion.look.ListSort.State(dev.frosthaven.ranchercompanion.look.ListSort.Key.COAT, false)) && ColonyClientKit.hiredShown() == 1);
        stepUntil("hut_drekki_tab_sort_hover", 10, 5, () -> { int[] spot = ColonyClientKit.spotOf("sort"); if (spot != null) SelfTest.hover(spot); },
            () -> ColonyClientKit.hutSort() != null && ColonyClientKit.hutSort().tipText().equals(java.util.List.of("Sort by coat", "A to Z")));
        /* no drekki of the player's out near the hut now (its one is hired): the candidate line's short label, how near on hover */
        step("col_tab_no_drekki_near", 20, () -> { int[] spot = ColonyClientKit.spotOf("candidate"); if (spot != null) SelfTest.hover(spot); },
            () -> ColonyClientKit.tab() != null && "none".equals(ColonyClientKit.why()));
        hold("col_tab_no_drekki_near");
        quiet("cap_col_nametag", 1, () -> Caption.show("At work in the colony", "Its name always shows, as a citizen's does; on the minimap, its own face in its bloodline's colors."));
        /* the guard stands still for the shot (it walks its patrol), the camera 6 blocks off and aimed above it: it and its
           tag sit below the crosshair and the caption, so the tag shows without looking at it */
        quiet("col_nametag_pose", 40, () -> { close(); on(() -> { DrekkiEntity d = mine(); if (d != null) { d.setNoAi(true); d.setDeltaMovement(net.minecraft.world.phys.Vec3.ZERO); } return null; });
            DrekkiEntity d = mine();
            if (d != null) cmd("tp @s " + (d.getX() + 4.6) + " " + (d.getY() + 0.5) + " " + (d.getZ() + 4.6) + " facing " + d.getX() + " " + (d.getY() + 2.5) + " " + d.getZ()); });
        step("col_nametag", 30, () -> {}, () -> {
            DrekkiEntity d = mine();
            var ce = d == null ? null : mc().level.getEntity(d.getId());
            return ce instanceof DrekkiEntity cd && cd.shouldShowName() && mc().crosshairPickEntity != cd && mc().player.distanceTo(cd) < 10 && mc().player.hasLineOfSight(cd); });
        hold("col_nametag");
        quiet("col_nametag_free", 1, () -> on(() -> { DrekkiEntity d = mine(); if (d != null) d.setNoAi(false); return null; }));
        if (net.neoforged.fml.ModList.get().isLoaded("journeymap")) {  /* the map steps need JourneyMap in run/mods */
            quiet("cap_col_map", 1, () -> Caption.show("On the map", "Each drekki shows on JourneyMap as a front shot of itself: its coat, horns, hat and eyes."));
            step("col_minimap", 60, () -> { DrekkiEntity d = mine(); if (d != null) cmd("tp @s " + (d.getX() + 10) + " " + (d.getY() + 1) + " " + (d.getZ() + 6)); },
                () -> dev.frosthaven.ranchercompanion.compat.journeymap.DrekkiMap.markersForTest() > 0);
            /* the map icons to look at (Shane, 2026-11-29: a front shot of the drekki): a Mature of each family, a rare line, a
               Pup and a Fledgling, saved under run/map_icons */
            quiet("col_map_icons_ask", 20, () -> {
                for (int f = 0; f < dev.frosthaven.ranchercompanion.look.Lineage.FAMILIES; f++) dev.frosthaven.ranchercompanion.compat.journeymap.DrekkiIcons.askForTest(3, f * 4, 0, f % 3, 1 + f % 6);
                dev.frosthaven.ranchercompanion.compat.journeymap.DrekkiIcons.askForTest(3, dev.frosthaven.ranchercompanion.look.Lineage.BLOODLINES, 1, 0, 2);
                dev.frosthaven.ranchercompanion.compat.journeymap.DrekkiIcons.askForTest(1, 8, 0, 0, 1);
                dev.frosthaven.ranchercompanion.compat.journeymap.DrekkiIcons.askForTest(2, 8, 0, 1, 1); });
            step("col_map_icons_saved", 10, () -> {}, () -> dev.frosthaven.ranchercompanion.compat.journeymap.DrekkiIcons.saveForTest(mc().gameDirectory.toPath().resolve("map_icons")) >= 12);
            quiet("col_map_splash", 30, () -> { DrekkiEntity d = mine(); fullMap(d.getX(), d.getZ()); });  /* JourneyMap's one-time what's new first */
            step("col_fullmap", 40, () -> { close(); DrekkiEntity d = mine(); fullMap(d.getX(), d.getZ()); }, () -> mc().screen != null && mc().screen.getClass().getSimpleName().equals("Fullscreen"));
            hold("col_fullmap");
        }
        quiet("cap_col_screen", 1, () -> Caption.show("Its own screen", "Return home's tooltip: Employed, its job in cyan, then what the button does."));
        /* employed: its owner's sneak click opens its screen (DrekkiInteract.onEntityInteractSpecific); opened as that does */
        step("col_drekki_screen", 40, () -> { close(); DrekkiEntity d = mine(); SelfTest.near(d);
            on(() -> { var w = Ranch.liveOf(work().id); w.setNoAi(true);  /* held still: its patrol would walk it out of the screen's 12 blocks */
                dev.frosthaven.ranchercompanion.entity.DrekkiInteract.openScreen(sp(), w, false); return null; }); },
            () -> SelfTest.ds() != null && SelfTest.ds().getMenu().drekki != null);  /* the client has the entity (after the teleport) */
        step("col_return_home_tip", 20, () -> SelfTest.hoverSpot("recall"), () -> SelfTest.ds() != null && SelfTest.ds().spot("recall") != null);
        hold("col_return_home_tip");
        quiet("col_return_home_free", 1, () -> on(() -> { var w = Ranch.liveOf(work().id); if (w != null) w.setNoAi(false); return null; }));
        quiet("cap_col_roster", 1, () -> Caption.show("At its hatchery", "Its row names its job, and one that cannot be checked out (at a job, breeding, resting, mentoring) is dimmed."));
        step("col_hatchery_rows", 60, () -> { close(); cmd("tp @s " + (hatch.getX() + 2.5) + " " + hatch.getY() + " " + (hatch.getZ() + 2.5)); },
            () -> mc().level.isLoaded(hatch));
        step("col_hatchery_roster", 40, () -> useOn(hatch, Direction.NORTH),
            () -> mc().screen instanceof dev.frosthaven.ranchercompanion.client.screen.HatcheryScreen);
        hold("col_hatchery_roster");
        /* the mentor settings (Shane, 2026-11-29): no mentor first (kept, raising nobody), then with one */
        quiet("cap_col_mentor_idle", 1, () -> Caption.show("Mentor settings", "The gear by Mentor picks whom a mentor raises. With no mentor they are kept, but raise nobody."));
        step("col_mentor_gear", 20, () -> { if (hs() != null) HatcheryScreen.testMouse = hs().spot("mentor_gear"); },
            () -> hs() != null && hs().shownTip() != null && hs().shownTip().get(0).getString().startsWith("Mentor settings"));
        hold("col_mentor_gear");
        step("col_mentor_settings_idle", 20, () -> { HatcheryScreen.testMouse = null; HatcheryScreen.allGroupsForTest = true; if (hs() != null) hs().press("mentor_gear"); },
            () -> hs() != null && hs().raiseShown() == Mentors.ALL);
        hold("col_mentor_settings_idle");
        step("col_mentor_untick_home", 20, () -> { if (hs() != null) hs().press("raise0"); },
            () -> hs() != null && hs().raiseShown() == (Mentors.ALL & ~Mentors.HOME) && on(() -> Mentors.raises(sp().server, Roster.at(sp().serverLevel(), hatch)) == (Mentors.ALL & ~Mentors.HOME)));
        quiet("col_mentor_mature", 40, () -> { if (hs() != null) hs().press("raise_done"); close(); on(() -> {
            dev.frosthaven.ranchercompanion.ranch.Nest.putEgg(sp(), hatch, dev.frosthaven.ranchercompanion.item.CreativeEggItem.egg(4));
            dev.frosthaven.ranchercompanion.ranch.Nest.hatch(sp(), hatch);
            for (DrekkiEntity d : sp().serverLevel().getEntitiesOfClass(DrekkiEntity.class, new net.minecraft.world.phys.AABB(hatch).inflate(20), x -> sp().getUUID().equals(x.owner()))) {
                Roster.Entry e = Ranch.roster(sp().server).get(d.drekkiId());
                if (e == null || e.where != Roster.Where.HOME) continue;
                d.setLook(3, d.line(), d.diet(), d.astral(), d.horn());
                if (Mentors.set(sp(), Roster.at(sp().serverLevel(), hatch), e.id)) { mentorId = e.id; break; }
            }
            return null; }); });
        quiet("cap_col_mentor_live", 1, () -> Caption.show("With a mentor", "It raises the ticked groups; here its colony and Create drekki, not the ones at the hatchery."));
        step("col_mentor_reopen", 40, () -> useOn(hatch, Direction.NORTH), () -> hs() != null && hs().view().rows().stream().anyMatch(r -> r.mentoring()));
        step("col_mentor_settings_live", 20, () -> { if (hs() != null) hs().press("mentor_gear"); }, () -> hs() != null && hs().raiseShown() == (Mentors.ALL & ~Mentors.HOME));
        hold("col_mentor_settings_live");
        step("col_mentor_retick", 20, () -> { if (hs() != null) { hs().press("raise0"); hs().press("raise_done"); } },
            () -> on(() -> Mentors.raises(sp().server, Roster.at(sp().serverLevel(), hatch)) == Mentors.ALL));
        quiet("col_mentor_end", 20, () -> { HatcheryScreen.allGroupsForTest = false; close(); on(() -> {
            Mentors.clear(sp(), Roster.at(sp().serverLevel(), hatch));
            if (mentorId != null) { DrekkiEntity d = Ranch.liveOf(mentorId); if (d != null) d.discard(); Ranch.roster(sp().server).remove(mentorId); }
            return null; }); });
        /* the nest's one row (Shane, 2026-11-29): a Ready egg that cannot hatch shows the first reason in Empty Nest's place
           (a block right above the hatchery: no room for a roof); with the room clear, Hatch takes that place */
        String above = (hatch.getX()) + " " + (hatch.getY() + 2) + " " + (hatch.getZ());
        quiet("cap_col_nest", 1, () -> Caption.show("The nest's row", "Under the egg, one row: Empty Nest, Hatch, or why it cannot hatch now (every reason on hover)."));
        quiet("col_nest_egg", 20, () -> { cmd("setblock " + above + " minecraft:stone"); on(() -> { dev.frosthaven.ranchercompanion.ranch.Nest.putEgg(sp(), hatch, dev.frosthaven.ranchercompanion.item.CreativeEggItem.egg(4)); return null; }); });
        step("col_nest_reason", 40, () -> useOn(hatch, Direction.NORTH),
            () -> hs() != null && hs().view().ready() && !hs().view().problems().isEmpty());
        step("col_nest_reason_tip", 10, () -> { if (hs() != null) HatcheryScreen.testMouse = hs().spot("hatch"); },
            () -> hs() != null && hs().shownTip() != null && !hs().shownTip().isEmpty());
        hold("col_nest_reason_tip");
        step("col_nest_reason_long", 10, () -> { HatcheryScreen.testMouse = null; HatcheryScreen.reasonForTest = "full"; }, () -> hs() != null);
        hold("col_nest_reason_long");
        quiet("col_nest_clear", 20, () -> { HatcheryScreen.testMouse = null; HatcheryScreen.reasonForTest = null; close(); cmd("setblock " + above + " minecraft:air"); });
        step("col_nest_hatch", 40, () -> useOn(hatch, Direction.NORTH),
            () -> hs() != null && hs().view().ready() && hs().view().problems().isEmpty());
        hold("col_nest_hatch");
        quiet("col_nest_end", 20, () -> { close(); on(() -> { dev.frosthaven.ranchercompanion.ranch.Nest.takeEgg(sp(), hatch); return null; }); });
        quiet("col_back_to_tower", 40, () -> { close(); cmd("tp @s " + (tower.getX() + 6.5) + " " + (tower.getY() + 1) + " " + (tower.getZ() + 4.5) + " 135 25"); });
        quiet("cap_col_patrol", 1, () -> Caption.show("On guard", "It walks the tower's patrol (MineColonies' settings: patrol, guard, follow, rally, mine) with its own walk and run."));
        quiet("col_close_tab", 100, () -> { close(); cmd("tp @s " + (tower.getX() + 6.5) + " " + (tower.getY() + 6) + " " + (tower.getZ() + 6.5) + " 135 40"); });
        step("col_patrols", 20, () -> {}, () -> { DrekkiEntity d = mine(); return d != null && d.atColonyWork() && ColonyRules.guarding(d); });
        quiet("cap_col_fight", 1, () -> Caption.show("A monster near the colony", "A husk: the guard takes it on, as the colony's guards do; players, citizens and pets are never its targets."));
        quiet("col_husk", 1, () -> cmd("summon husk " + (tower.getX() + 4.5) + " " + tower.getY() + " " + (tower.getZ() - 4.5)));
        stepUntil("col_fights", 20, 30, () -> {}, () -> on(() -> sp().serverLevel().getEntitiesOfClass(net.minecraft.world.entity.monster.Husk.class, new net.minecraft.world.phys.AABB(tower).inflate(20)).isEmpty()));
        SelfTestWalk.guard(c, tower, () -> colony, SelfTestColonies::mine);  /* gates, a ladder, No path, Recall */
        quiet("col_citizen", 40, () -> on(() -> { dev.frosthaven.ranchercompanion.compat.minecolonies.ColonyTestKit.citizen((com.minecolonies.api.colony.IColony) colony, sp().serverLevel(), hall.offset(3, 0, 3));
            dev.frosthaven.ranchercompanion.compat.minecolonies.ColonyTestKit.sweepNow(sp().server); return null; }));
        quiet("cap_col_hall", 1, () -> Caption.show("The town hall", "The Citizens page has a People / Drekki toggle above its title: Drekki shows the colony's hired drekki in the page's own layout."));
        step("col_hall_people", 40, () -> { close(); cmd("tp @s " + (hall.getX() + 2.5) + " " + hall.getY() + " " + (hall.getZ() + 2.5)); useOn(hall, Direction.UP); },
            () -> ColonyClientKit.townHallWindow());
        step("col_hall_citizens", 30, () -> { Caption.hide(); ColonyClientKit.openCitizensPage(); }, () -> ColonyClientKit.citizensPage());
        hold("col_hall_citizens");
        /* the wheel must reach the page's own lists (0.9.3: our toggle's view lay over the whole window and took it) */
        step("col_hall_people_lists", 10, () -> {}, () -> ColonyClientKit.paneAt(174, 150).equals("happinessList") && ColonyClientKit.paneAt(350, 160).equals("citizenList"));
        step("col_hall_drekki", 30, () -> ColonyClientKit.toggle(true), () -> ColonyClientKit.drekkiShown() && ColonyClientKit.listRows() == 1);
        hold("col_hall_drekki");
        /* on Drekki our lists take the wheel and the bookmarks on the left stay clickable (0.9.3: our page covered them) */
        step("col_hall_drekki_lists", 10, () -> {}, () -> ColonyClientKit.paneAt(174, 150).equals("drekkiPage") && ColonyClientKit.paneAt(350, 160).equals("drekkiRight"));
        step("col_hall_drekki_sort_status", 20, () -> { var p = ColonyClientKit.hallSort(); if (p != null) p.press(dev.frosthaven.ranchercompanion.look.ListSort.Key.STATUS); },
            () -> ColonyClientKit.hallSort() != null && ColonyClientKit.hallSort().state().key() == dev.frosthaven.ranchercompanion.look.ListSort.Key.STATUS && ColonyClientKit.listRows() == 1);
        step("col_hall_bookmarks", 10, () -> {}, () -> { String at = ColonyClientKit.paneAt(70, 128); dev.frosthaven.ranchercompanion.RancherCompanion.LOG.info("[selftest] bookmark spot: pane '{}'", at); return !at.isEmpty() && !at.startsWith("drekki"); });
        quiet("cap_col_dismiss", 1, () -> Caption.show("Dismiss", "Anyone whose colony rank may manage huts can dismiss any hired drekki: it goes home to its stable."));
        step("col_dismissed", 40, () -> { close(); var e = work(); if (e != null) { hired = e.id; net.neoforged.neoforge.network.PacketDistributor.sendToServer(new dev.frosthaven.ranchercompanion.net.ColonyAct(tower, dev.frosthaven.ranchercompanion.net.ColonyAct.DISMISS, 0, e.id)); } },
            () -> on(() -> { var e = Ranch.roster(sp().server).get(hired); return e != null && e.where == Roster.Where.HOME; }));
        /* the same drekki, given a Solar eye, back out with the player: a courier */
        quiet("col_back_home", 80, () -> cmd("tp @s " + (stableHatch.getX() + 2.5) + " " + stableHatch.getY() + " " + (stableHatch.getZ() + 2.5)));
        step("col_checked_out_again", 40, () -> on(() -> { Ranch.act(sp(), stableHatch, Ranch.Action.CHECK_OUT, hired); return null; }),
            () -> on(() -> { var e = Ranch.roster(sp().server).get(hired); return e != null && e.where == Roster.Where.OUT && Ranch.liveOf(e.id) != null; }));
        quiet("col_courier_ready", 20, () -> on(() -> {
            var d = Ranch.liveOf(hired);
            d.setLook(3, d.line(), d.diet(), Astral.SOLAR, d.horn()); Ranch.touch(d);
            return null;
        }));
        quiet("col_to_warehouse", 60, () -> cmd("tp @s " + (warehouse.getX() + 3.5) + " " + warehouse.getY() + " " + (warehouse.getZ() + 0.5) + " 90 20"));
        quiet("col_bring_courier", 40, () -> on(() -> { var d = Ranch.liveOf(hired); if (d != null) d.teleportTo(warehouse.getX() + 2.5, warehouse.getY(), warehouse.getZ() + 1.5); return null; }));
        stepUntil("col_courier_near", 10, 150, () -> {}, () -> { DrekkiEntity d = mine(); return d != null && d.position().distanceTo(net.minecraft.world.phys.Vec3.atCenterOf(warehouse)) < 5; });
        quiet("cap_col_courier", 1, () -> Caption.show("A courier", "At the warehouse: a daytime drekki (Solar, Aero, End or Dormant eyes) carries for the colony through MineColonies' own requests."));
        step("col_courier_hired", 40, () -> { useOn(warehouse, Direction.UP); }, () -> ColonyClientKit.anyWindow());
        step("col_courier_needs_bag", 30, () -> ColonyClientKit.openTab(warehouse), () -> ColonyClientKit.tab() != null && ColonyClientKit.why().contains("bag"));
        hold("col_courier_needs_bag");
        quiet("cap_col_bag", 1, () -> Caption.show("A courier carries in its bag", "A satchel on a Fledgling, a saddlebag on a Mature, empty at the hire: its load is the bag's contents, open to its owner."));
        quiet("col_satchel", 20, () -> { close(); on(() -> { var d = Ranch.liveOf(hired);
            d.setAccessory(new net.minecraft.world.item.ItemStack(dev.frosthaven.ranchercompanion.item.DrekkiItems.BAGS.get(0).get())); Ranch.touch(d); return null; }); });
        step("col_courier_satchel_reopened", 40, () -> useOn(warehouse, Direction.UP), () -> ColonyClientKit.anyWindow());
        step("col_courier_needs_saddlebag", 30, () -> ColonyClientKit.openTab(warehouse), () -> ColonyClientKit.tab() != null && ColonyClientKit.why().contains("saddlebag"));
        hold("col_courier_needs_saddlebag");
        quiet("col_saddlebag", 20, () -> { close(); on(() -> { var d = Ranch.liveOf(hired);
            d.setAccessory(new net.minecraft.world.item.ItemStack(dev.frosthaven.ranchercompanion.item.DrekkiItems.BAGS.get(1).get())); Ranch.touch(d); return null; }); });
        step("col_courier_reopened", 40, () -> useOn(warehouse, Direction.UP), () -> ColonyClientKit.anyWindow());
        step("col_courier_tab", 30, () -> ColonyClientKit.openTab(warehouse), () -> ColonyClientKit.tab() != null && ColonyClientKit.why().isEmpty());
        step("col_courier_on", 40, () -> ColonyClientKit.pressHire(), () -> { var e = work(); return e != null && e.role == ColonyRules.COURIER; });
        hold("col_courier_on");
        step("warehouse_drekki_tab_ranks", 30, () -> {}, () -> ColonyClientKit.tab() != null && ColonyClientKit.hiredShown() == 1);
        hold("warehouse_drekki_tab_ranks");
        quiet("cap_col_pickup", 1, () -> Caption.show("A pickup", "A home asks for its cobblestone to be picked up: the drekki fetches what the home does not keep and brings it to the warehouse."));
        quiet("col_pickup", 1, () -> { close(); cmd("tp @s " + (warehouse.getX() + 6.5) + " " + (warehouse.getY() + 8) + " " + (warehouse.getZ() + 4.5) + " 90 50");
            on(() -> { var col = (com.minecolonies.api.colony.IColony) colony; Object h = dev.frosthaven.ranchercompanion.compat.minecolonies.ColonyTestKit.building(col, home1);
                net.neoforged.neoforge.items.ItemHandlerHelper.insertItemStacked(dev.frosthaven.ranchercompanion.compat.minecolonies.ColonyTestKit.items(h), new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.COBBLESTONE, 32), false);
                dev.frosthaven.ranchercompanion.compat.minecolonies.ColonyTestKit.pickup(h); return null; }); });
        stepUntil("col_picked_up", 20, 60, () -> {}, () -> on(() -> { var col = (com.minecolonies.api.colony.IColony) colony;
            return dev.frosthaven.ranchercompanion.compat.minecolonies.ColonyTestKit.count(dev.frosthaven.ranchercompanion.compat.minecolonies.ColonyTestKit.building(col, warehouse), net.minecraft.world.item.Items.COBBLESTONE) == 32; }));
        SelfTestWalk.courier(warehouse, home2, () -> colony, SelfTestColonies::mine);  /* through a closed door */
        quiet("cap_col_night", 1, () -> Caption.show("Night", "A courier sleeps at night on the nearest free Straw Bedding within 50 blocks of its warehouse, inside the colony and outside any pen."));
        quiet("col_night", 1, () -> { cmd("setblock " + at(bed) + " rancher_companion:straw_bedding"); cmd("time set 14000"); });
        stepUntil("col_sleeps", 20, 40, () -> {}, () -> { DrekkiEntity d = mine();
            if (d == null || !d.isSleepingLoop()) dev.frosthaven.ranchercompanion.RancherCompanion.LOG.info("[selftest] col sleep: {} at {}; {}", d == null ? "no drekki" : "awake",
                d == null ? "-" : d.blockPosition().toShortString(), (String) on(() -> dev.frosthaven.ranchercompanion.compat.minecolonies.ColonyTestKit.bedInfo((com.minecolonies.api.colony.IColony) colony, sp().serverLevel(), warehouse, bed)));
            return d != null && d.isSleepingLoop() && d.blockPosition().equals(bed); });
        hold("col_sleeps");
        quiet("col_end", 60, () -> { cmd("time set 1000"); Caption.show("End of the colony scene", "Each scene was a checked step: see the [selftest] PASS lines."); });
    }
}
