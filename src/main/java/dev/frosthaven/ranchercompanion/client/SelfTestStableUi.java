package dev.frosthaven.ranchercompanion.client;

import static dev.frosthaven.ranchercompanion.client.SelfTest.close;
import static dev.frosthaven.ranchercompanion.client.SelfTest.cmd;
import static dev.frosthaven.ranchercompanion.client.SelfTest.mc;
import static dev.frosthaven.ranchercompanion.client.SelfTest.quiet;
import static dev.frosthaven.ranchercompanion.client.SelfTest.step;
import static dev.frosthaven.ranchercompanion.client.SelfTest.stepUntil;
import static dev.frosthaven.ranchercompanion.client.SelfTest.useOn;

import dev.frosthaven.ranchercompanion.compat.minecolonies.stable.StableSelfKit;
import dev.frosthaven.ranchercompanion.compat.minecolonies.stable.StableUiKit;
import dev.frosthaven.ranchercompanion.ranch.Access;
import dev.frosthaven.ranchercompanion.ranch.Ranch;
import java.util.List;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;

/**
 * The Drekki Stable's window hovers (-Prancher_stableui on runSelfTestStable: after level 1 only): the Stable tab's grid
 * heads and ticks and a rank letter show their own text in BlockUI's tooltip (an empty box before 0.11.5), and MineColonies'
 * hire window shows the rancher's skill text on the skill line (a raw lang key before). Each hover is a checked step with
 * its screenshot.
 */
final class SelfTestStableUi {
    private SelfTestStableUi() {}

    private static boolean tipIs(List<String> tip, String key) { return !tip.isEmpty() && tip.get(0).equals(I18n.get(key)); }

    static void steps(java.util.function.Supplier<Object> colony, BlockPos hut, BlockPos h) {  /* the colony: made by an earlier step */
        /* the player's drekki at home in the stable: a row with rank letters */
        quiet("stableui_check_in", 40, () -> SelfTestStableServer.checkIn(h));
        quiet("stableui_creative", 10, () -> { cmd("gamemode creative"); cmd("tp @s " + (hut.getX() + 2.5) + " " + (hut.getY() + 0.1) + " " + (hut.getZ() + 2.5) + " facing " + (hut.getX() + 0.5) + " " + (hut.getY() + 0.5) + " " + (hut.getZ() + 0.5)); });
        step("stableui_window", 40, () -> useOn(hut, Direction.UP), StableSelfKit::anyWindow);
        stepUntil("stableui_tab", 30, 5, () -> StableSelfKit.openStableTab(hut), () -> StableSelfKit.stableTabShown() && StableSelfKit.stableRows() >= 1);
        for (Access.Group g : Access.Group.values()) {
            String key = "screen.rancher_companion.access." + g.name().toLowerCase(java.util.Locale.ROOT);
            step("stableui_head_" + g.name().toLowerCase(java.util.Locale.ROOT), 10, () -> hover(StableUiKit.gridSpot(-1, g.ordinal())),
                () -> log(StableUiKit.gridTip()) && tipIs(StableUiKit.gridTip(), key));
        }
        step("stableui_tick_managers_care", 10, () -> hover(StableUiKit.gridSpot(0, Access.Group.CARE.ordinal())),
            () -> log(StableUiKit.gridTip()) && tipIs(StableUiKit.gridTip(), "screen.rancher_companion.access.care"));
        step("stableui_tick_everyone_owner", 10, () -> hover(StableUiKit.gridSpot(2, Access.Group.values().length - 1)),
            () -> log(StableUiKit.gridTip()) && StableUiKit.gridTip().size() == 2);
        step("stableui_rank_letter", 10, () -> hover(StableUiKit.rankSpot()), () -> log(StableUiKit.rankTip()) && !StableUiKit.rankTip().isEmpty());
        step("stableui_off_grid", 10, () -> hover(StableUiKit.gridSpot(-1, 0) == null ? null : new int[]{StableUiKit.gridSpot(-1, 0)[0], StableUiKit.gridSpot(-1, 0)[1] - 40}),
            () -> StableUiKit.gridTip().isEmpty());
        /* an unemployed citizen, then MineColonies' hire window for the stable: the skill line's hover */
        quiet("stableui_citizen", 40, () -> { close(); SelfTestStableServer.citizen(colony.get(), hut.offset(2, 0, 2)); });
        stepUntil("stableui_hire_window", 30, 5, () -> StableUiKit.openHire(hut), () -> StableUiKit.hireShown() && StableUiKit.hireSkillSpot() != null);
        step("stableui_hire_skill_tip", 15, () -> hover(StableUiKit.hireSkillSpot()), () -> {
            String t = StableUiKit.hireSkillTip();
            dev.frosthaven.ranchercompanion.RancherCompanion.LOG.info("[selftest] hire skill tip: {}", t);
            return t.equals(I18n.get("rancher_companion:rancher.skills.desc")) && !t.contains("skills.desc");
        });
        quiet("stableui_end", 20, () -> { close(); Caption.show("End of the stable window hovers", "See the [selftest] PASS lines."); });
    }

    private static void hover(int[] spot) { if (spot != null) SelfTest.hover(spot); }

    private static boolean log(List<String> tip) { dev.frosthaven.ranchercompanion.RancherCompanion.LOG.info("[selftest] tip: {}", tip); return true; }

    /** the server side of these steps, on the server thread */
    private static final class SelfTestStableServer {
        static void checkIn(BlockPos h) {
            on(() -> {
                var sp = sp();
                var e = Ranch.roster(sp.server).out(sp.getUUID());
                var d = e == null ? null : Ranch.liveOf(e.id);
                if (d != null) d.teleportTo(h.getX() + 1.5, h.getY(), h.getZ() + 2.5);
                Ranch.act(sp, h, Ranch.Action.CHECK_IN, null);
            });
        }

        static void citizen(Object colony, BlockPos at) {
            on(() -> dev.frosthaven.ranchercompanion.compat.minecolonies.ColonyTestKit.citizen((com.minecolonies.api.colony.IColony) colony, sp().serverLevel(), at));
        }

        private static net.minecraft.server.level.ServerPlayer sp() { return mc().getSingleplayerServer().getPlayerList().getPlayer(mc().player.getUUID()); }

        private static void on(Runnable r) { var s = mc().getSingleplayerServer(); if (s != null) s.submit(r).join(); }
    }
}
