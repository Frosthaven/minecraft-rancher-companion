package dev.frosthaven.ranchercompanion.client;

import static dev.frosthaven.ranchercompanion.client.SelfTest.at;
import static dev.frosthaven.ranchercompanion.client.SelfTest.close;
import static dev.frosthaven.ranchercompanion.client.SelfTest.cmd;
import static dev.frosthaven.ranchercompanion.client.SelfTest.mc;
import static dev.frosthaven.ranchercompanion.client.SelfTest.quiet;
import static dev.frosthaven.ranchercompanion.client.SelfTest.step;
import static dev.frosthaven.ranchercompanion.client.SelfTest.stepUntil;
import static dev.frosthaven.ranchercompanion.client.SelfTest.useOn;

import dev.frosthaven.ranchercompanion.compat.minecolonies.stable.StableSelfKit;
import dev.frosthaven.ranchercompanion.compat.minecolonies.stable.StableTestKit;
import dev.frosthaven.ranchercompanion.entity.DrekkiEntity;
import dev.frosthaven.ranchercompanion.look.Astral;
import dev.frosthaven.ranchercompanion.look.Diet;
import dev.frosthaven.ranchercompanion.ranch.Ranch;
import dev.frosthaven.ranchercompanion.ranch.Roster;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerPlayer;

/**
 * The Drekki Stable in the real game (with -Drancher_companion.selftest.stable=true and MineColonies in run/mods; spec,
 * Part 2): a colony 80 blocks east, the stable built level by level from our blueprint pack (Structurize's placer, the
 * placement rules a builder goes through), each level's outside and inside, the hut window's tabs (ours and Settings),
 * two colors, the rancher filling a trough, a hire refused for a drekki of a plain hatchery, then the same drekki
 * checked in at the stable and hired as a guard. Screenshots: run/screenshots/selftest_NN_stable_*.png.
 */
final class SelfTestStable {
    private SelfTestStable() {}

    private static final int HOLD = Integer.getInteger("rancher_companion.selftest.hold", 40);
    private static void hold(String n) { quiet(n + "_hold", HOLD, () -> {}); }

    private static <T> T on(java.util.function.Supplier<T> f) {
        var s = mc().getSingleplayerServer();
        if (s == null) return null;
        return s.isSameThread() ? f.get() : s.submit(f).join();
    }

    private static ServerPlayer sp() { var s = mc().getSingleplayerServer(); return s == null ? null : s.getPlayerList().getPlayer(mc().player.getUUID()); }

    private static Object colony, stable;

    /** the camera at this spot, looking at that one */
    private static void look(BlockPos from, double dy, BlockPos to, double ty) {
        cmd("tp @s " + (from.getX() + 0.5) + " " + (from.getY() + dy) + " " + (from.getZ() + 0.5) + " facing " + (to.getX() + 0.5) + " " + (to.getY() + ty) + " " + (to.getZ() + 0.5));
    }

    /**
     * The whole stable with its roof and yard, a raised front three-quarter view from the east: the same spot for every
     * level, far enough for level 5 (from the hatchery x -12..8, z -2..19, 14 high). Spectator: the camera holds in the air.
     */
    static void wideShot(BlockPos h) {
        cmd("gamemode spectator");
        look(h.offset(13, 10, 25), 0, h.offset(-2, 4, 8), 0);
    }

    /** inside the stall from its front east corner, toward the back west: the troughs, the hatchery and the level's room */
    private static void insideShot(BlockPos h, int level) {
        int half = level == 1 ? 5 : 6, depth = StableSelfKit.depth(level);
        cmd("gamemode spectator");
        look(h.offset(half - 1, 0, depth), 0.6, h.offset(-half + 1, 0, 0), 0.8);
    }

    private static Roster.Entry mine() { return on(() -> Ranch.roster(sp().server).out(sp().getUUID())); }

    static void steps(BlockPos o, BlockPos hatch) {
        BlockPos c = o.offset(80, 0, 0), hall = c.offset(-6, 0, 30), hut = c.offset(10, 0, 6), tower = c.offset(-4, 0, 16);
        BlockPos h = hut.offset(5, 0, -3);  /* the stable's hatchery (the blueprint's: 5 east, 3 north of the hut) */
        quiet("stable_intro", 60, () -> Caption.show("The Drekki Stable", "A MineColonies hut: a hatchery and four troughs inside, run by a rancher. Levels 1 to 5."));
        quiet("stable_ground", 60, () -> {
            close();
            cmd("time set 1000"); cmd("weather clear"); cmd("gamerule doWeatherCycle false");  /* daylight and a clear sky for the pictures */
            cmd("fill " + at(c.offset(-12, -1, -10)) + " " + at(c.offset(40, -1, 40)) + " grass_block");
            for (int z = -10; z <= 40; z += 10)  /* in slices: one fill takes at most 32768 blocks */
                cmd("fill " + at(c.offset(-12, 0, z)) + " " + at(c.offset(40, 16, Math.min(40, z + 9))) + " air");  /* level 5's cupola tops out at 15 */
            on(() -> { colony = StableSelfKit.colony(sp().serverLevel(), hall, sp()); StableSelfKit.tower(sp().serverLevel(), colony, tower);
                stable = StableTestKit.hut(sp().serverLevel(), colony, hut); return null; });
        });
        for (int level = 1; level <= 5; level++) {
            int lv = level;
            quiet("stable_build" + lv, 40, () -> { close(); String err = on(() -> StableTestKit.build(stable, lv));
                if (err != null) dev.frosthaven.ranchercompanion.RancherCompanion.LOG.warn("[selftest] level {}: {}", lv, err);
                Caption.show("Level " + lv, lv == 1 ? "The stall: hatchery, four troughs, straw, hay, a fenced yard with a water cauldron." : lv == 2 ? "Closed sides of tufted leather, racks, a barrel, a composter."
                    : lv == 3 ? "A tack room to the west with a tack rail, footprints in the yard, a mailbox by the yard's east fence."
                    : lv == 4 ? "A barn roof with a hay loft, a bedding barn beside the yard, the Drekki Adventure Board beside the mailbox." : "A cupola, a gate arch, more hay."); });
            step("stable_level" + lv + "_exterior", 40, () -> { Caption.hide(); wideShot(h); },
                () -> Integer.valueOf(lv).equals(on(() -> StableSelfKit.level(stable))) && mc().level.getBlockEntity(h) instanceof dev.frosthaven.ranchercompanion.block.HatcheryBlockEntity);
            hold("stable_level" + lv + "_exterior");
            step("stable_level" + lv + "_interior", 30, () -> { Caption.hide(); insideShot(h, lv); }, () -> true);
            if (lv >= 3) SelfTestStablePost.shots(h, lv, () -> stable, "stable");  /* the mailbox from level 3, the board from 4 */
            if (lv == 1 || lv == 5) {  /* the lanterns at midnight (spec, Lighting) */
                step("stable_level" + lv + "_interior_night", 40, () -> cmd("time set 18000"), () -> true);
                quiet("stable_level" + lv + "_day", 20, () -> cmd("time set 1000"));
            }
            if (lv == 1 && Boolean.getBoolean("rancher_companion.selftest.stableui")) { SelfTestStableUi.steps(() -> colony, hut, h); return; }  /* -Prancher_stableui: the window hovers only */
            if (lv == 1) { SelfTestHut.steps(c, hut); if (Boolean.getBoolean("rancher_companion.selftest.hutonly")) return; }  /* the hut block close up, in the stall, as an item, beside a MineColonies hut; -Prancher_hutonly stops there */
        }
        quiet("stable_creative", 10, () -> cmd("gamemode creative"));
        /* the hut's window: MineColonies' main page, our Stable tab, the Settings tab with the color */
        quiet("cap_stable_window", 1, () -> Caption.show("The hut's window", "MineColonies' own window: the rancher's slot, our Stable tab and the Settings tab with the color."));
        quiet("stable_walk_hut", 30, () -> look(hut.offset(2, 0, 2), 1.6, hut, 0.5));
        step("stable_window_main", 40, () -> useOn(hut, Direction.UP), StableSelfKit::anyWindow);
        hold("stable_window_main");
        step("stable_window_tab", 30, () -> StableSelfKit.openStableTab(hut), StableSelfKit::stableTabShown);
        hold("stable_window_tab");
        /* the tab's Permissions button opens the stable hatchery's permissions window (the tiers, its owner's list) */
        step("stable_perms_from_tab", 30, StableSelfKit::pressStablePerms,
            () -> mc().screen instanceof dev.frosthaven.ranchercompanion.client.screen.HatcheryScreen s && s.permissionsOpen());
        hold("stable_perms_from_tab");
        /* a tier edit (AccessModes.setTier, as the window's edit does) while the tab stays open: its grid follows without a reopen */
        int[] tier = new int[2];
        quiet("stable_tab_tier_open", 40, () -> { close(); useOn(hut, Direction.UP); });
        step("stable_tab_before_tier_edit", 30, () -> StableSelfKit.openStableTab(hut), StableSelfKit::stableTabShown);
        stepUntil("stable_tab_after_tier_edit", 20, 10, () -> on(() -> {
                var at = StableTestKit.at(stable);
                tier[0] = dev.frosthaven.ranchercompanion.ranch.AccessModes.tiers(dev.frosthaven.ranchercompanion.ranch.Hatcheries.get(sp().server).get(at), dev.frosthaven.ranchercompanion.ranch.AccessModes.COLONY)[1];
                tier[1] = tier[0] ^ dev.frosthaven.ranchercompanion.ranch.Access.Group.TAKE_OUT.bit;
                dev.frosthaven.ranchercompanion.ranch.AccessModes.setTier(sp().server, at, 1, tier[1]);
                return null; }),
            () -> StableSelfKit.stableTabShown() && StableSelfKit.tabTier(hut, 1) == tier[1]);
        hold("stable_tab_after_tier_edit");
        quiet("stable_tab_tier_back", 20, () -> on(() -> { var at = StableTestKit.at(stable);
            dev.frosthaven.ranchercompanion.ranch.AccessModes.setTier(sp().server, at, 1, tier[0]); return null; }));
        step("stable_window_settings_reopen", 40, () -> { close(); useOn(hut, Direction.UP); }, StableSelfKit::anyWindow);
        step("stable_window_settings", 30, () -> StableSelfKit.openSettingsTab(hut), StableSelfKit::settingsShown);
        hold("stable_window_settings");
        /* two colors, set on the Settings tab's value (the server's copy), shown from outside */
        for (int[] color : new int[][]{{15, 0}, {12, 1}}) {  /* red, blue (0 undyed, then the dyes in the game's order) */
            String name = color[1] == 0 ? "red" : "blue";
            quiet("stable_color_" + name + "_set", 40, () -> { close(); on(() -> { StableTestKit.color(stable, color[0]); StableTestKit.tick(stable); return null; }); });
            step("stable_color_" + name, 30, () -> { Caption.hide(); wideShot(h); },
                () -> mc().level.getBlockState(h).getValue(dev.frosthaven.ranchercompanion.block.TroughBlock.COLOR) == color[0]);
            hold("stable_color_" + name);
        }
        quiet("stable_colors_creative", 10, () -> cmd("gamemode creative"));
        /* a hire refused: the player's drekki lives at a plain hatchery, not at a stable of this colony */
        quiet("cap_stable_refused", 1, () -> Caption.show("Hiring", "Only a drekki whose home is a Drekki Stable of the colony takes a colony job."));
        quiet("stable_guard_ready", 30, () -> on(() -> { var e = Ranch.roster(sp().server).out(sp().getUUID()); var d = Ranch.liveOf(e.id);
            d.setLook(3, d.line(), d.diet(), Astral.LUNAR, d.horn()); d.applyStageHealth(true); Ranch.touch(d);
            d.teleportTo(tower.getX() + 2.5, tower.getY(), tower.getZ() + 1.5); return null; }));
        quiet("stable_at_tower", 40, () -> look(tower.offset(3, 0, 0), 1.6, tower, 0.5));
        step("stable_hire_refused", 40, () -> { close(); var e = mine(); if (e != null && Ranch.liveOf(e.id) != null)
                net.neoforged.neoforge.network.PacketDistributor.sendToServer(new dev.frosthaven.ranchercompanion.net.ColonyAct(tower, dev.frosthaven.ranchercompanion.net.ColonyAct.HIRE,
                    mc().level.getEntitiesOfClass(DrekkiEntity.class, new net.minecraft.world.phys.AABB(tower).inflate(8), d -> mc().player.getUUID().equals(d.owner())).stream().findFirst().map(DrekkiEntity::getId).orElse(-1),
                    dev.frosthaven.ranchercompanion.net.ColonyAct.NONE)); },
            () -> { var e = mine(); return e != null && e.where == Roster.Where.OUT; });
        hold("stable_hire_refused");
        /* checked in at the stable (Transfer here's check in, by rank: the owner manages), out again from there, hired */
        quiet("cap_stable_hired", 1, () -> Caption.show("A guard from the stable", "Checked in at the stable, out again with you, and hired at the tower: one of the stable's job slots (2 at level 1, up to 6)."));
        quiet("stable_check_in", 40, () -> { look(h.offset(2, 0, 3), 1.6, h, 0.5); on(() -> { var e = Ranch.roster(sp().server).out(sp().getUUID());
            var d = Ranch.liveOf(e.id); if (d != null) d.teleportTo(h.getX() + 1.5, h.getY(), h.getZ() + 2.5);
            Ranch.act(sp(), h, Ranch.Action.CHECK_IN, null); Ranch.act(sp(), h, Ranch.Action.CHECK_OUT, e.id); return null; }); });
        quiet("stable_back_to_tower", 40, () -> { on(() -> { var e = Ranch.roster(sp().server).out(sp().getUUID()); var d = e == null ? null : Ranch.liveOf(e.id);
            if (d != null) d.teleportTo(tower.getX() + 2.5, tower.getY(), tower.getZ() + 1.5); return null; }); look(tower.offset(3, 0, 0), 1.6, tower, 0.5); });
        step("stable_hired_guard", 40, () -> { var d = mc().level.getEntitiesOfClass(DrekkiEntity.class, new net.minecraft.world.phys.AABB(tower).inflate(8), x -> mc().player.getUUID().equals(x.owner())).stream().findFirst().orElse(null);
                if (d != null) net.neoforged.neoforge.network.PacketDistributor.sendToServer(new dev.frosthaven.ranchercompanion.net.ColonyAct(tower, dev.frosthaven.ranchercompanion.net.ColonyAct.HIRE, d.getId(), dev.frosthaven.ranchercompanion.net.ColonyAct.NONE)); },
            () -> Boolean.TRUE.equals(on(() -> Ranch.roster(sp().server).inColonies().stream().anyMatch(e -> e.owner.equals(sp().getUUID())))));
        hold("stable_hired_guard");
        step("stable_tab_slots", 30, () -> { useOn(hut, Direction.UP); }, StableSelfKit::anyWindow);
        step("stable_tab_with_guard", 30, () -> StableSelfKit.openStableTab(hut), () -> StableSelfKit.stableRows() >= 1);
        hold("stable_tab_with_guard");
        step("stable_tab_ranks", 20, () -> {}, () -> StableSelfKit.stableRows() >= 1);  /* its row's rank letters (RankStrip) */
        /* the drekki lists' sort icons (Shane, 2026-12-20): Name turned round on a click, kept for this stable */
        step("stable_tab_sort_name_desc", 20, () -> { var p = StableSelfKit.stableSort(); if (p != null) p.press(dev.frosthaven.ranchercompanion.look.ListSort.Key.NAME); },
            () -> StableSelfKit.stableSort() != null && StableSelfKit.stableSort().state().equals(new dev.frosthaven.ranchercompanion.look.ListSort.State(dev.frosthaven.ranchercompanion.look.ListSort.Key.NAME, true)));
        /* a member's view: the stable's hatchery held by another owner for a moment, the player's guard based there: the
           permissions window shows the player's own list for their own drekki at the stable */
        java.util.UUID[] was = new java.util.UUID[1];
        quiet("stable_member_setup", 20, () -> { close(); look(h.offset(2, 0, 3), 1.6, h, 0.5);
            on(() -> { was[0] = StableSelfKit.hatcheryOwner(stable, java.util.UUID.nameUUIDFromBytes("OfflinePlayer:Chief".getBytes(java.nio.charset.StandardCharsets.UTF_8))); return null; }); });
        step("stable_member_screen", 30, () -> useOn(h, Direction.NORTH),
            () -> mc().screen instanceof dev.frosthaven.ranchercompanion.client.screen.HatcheryScreen s && s.sites() != null);
        step("stable_member_list", 20, () -> ((dev.frosthaven.ranchercompanion.client.screen.HatcheryScreen) mc().screen).press("perms"),
            () -> mc().screen instanceof dev.frosthaven.ranchercompanion.client.screen.HatcheryScreen s && s.permissionsOpen());
        hold("stable_member_list");
        quiet("stable_member_end", 20, () -> { close(); on(() -> { StableSelfKit.hatcheryOwner(stable, was[0]); return null; }); });
        /* the rancher at work: a Root drekki at home there, carrots delivered to the hut, an empty trough */
        quiet("cap_stable_rancher", 1, () -> Caption.show("The rancher", "Chores only: it fills the troughs from the colony's stock (the trough is the filter), collects eggs, feeds hatchlings."));
        quiet("stable_rancher_hire", 40, () -> { close(); on(() -> {
            dev.frosthaven.ranchercompanion.ranch.Nest.putEgg(sp(), h, dev.frosthaven.ranchercompanion.item.CreativeEggItem.egg(4));
            dev.frosthaven.ranchercompanion.ranch.Nest.hatch(sp(), h);
            for (var e : Ranch.roster(sp().server).at(Roster.at(sp().serverLevel(), h))) { var d = Ranch.liveOf(e.id);
                if (d != null && d.job() == 0) { d.setLook(2, d.line(), Diet.ROOT.ordinal(), d.astral(), d.horn()); Ranch.touch(d); } }
            StableSelfKit.deliver(stable, new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.CARROT, 48));
            StableSelfKit.rancher(sp().serverLevel(), stable, false);
            return null; }); look(h.offset(4, 3, 6), 0, h.offset(-2, 0, 0), 0.5); });
        quiet("stable_rancher_probe", 1, () -> dev.frosthaven.ranchercompanion.RancherCompanion.LOG.info("[selftest] rancher paths: {}", (String) on(() -> StableSelfKit.probe(stable))));
        stepUntil("stable_rancher_fills", 40, 60, () -> {}, () -> {
            dev.frosthaven.ranchercompanion.RancherCompanion.LOG.info("[selftest] rancher now: {}", (String) on(() -> StableSelfKit.rancherInfo(stable)));
            return Boolean.TRUE.equals(on(() -> StableTestKit.troughs(stable).stream().anyMatch(p ->
                sp().serverLevel().getBlockEntity(p) instanceof dev.frosthaven.ranchercompanion.block.TroughBlockEntity t && t.items().get(0).is(net.minecraft.world.item.Items.CARROT)))); });
        hold("stable_rancher_fills");
        step("stable_rancher_where", 30, () -> { close(); BlockPos r = on(() -> StableSelfKit.rancherAt(stable)); if (r != null) look(h.offset(3, 0, 4), 1.6, h.offset(-2, 0, 0), 0.5); }, () -> true);
        quiet("stable_rancher_info", 1, () -> dev.frosthaven.ranchercompanion.RancherCompanion.LOG.info("[selftest] rancher: {}", (String) on(() -> StableSelfKit.rancherInfo(stable))));
        quiet("stable_end", 40, () -> { close(); Caption.show("End of the stable scene", "Each scene was a checked step: see the [selftest] PASS lines."); });
    }
}
