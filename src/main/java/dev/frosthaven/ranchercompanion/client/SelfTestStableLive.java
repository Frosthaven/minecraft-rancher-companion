package dev.frosthaven.ranchercompanion.client;

import static dev.frosthaven.ranchercompanion.client.SelfTest.at;
import static dev.frosthaven.ranchercompanion.client.SelfTest.close;
import static dev.frosthaven.ranchercompanion.client.SelfTest.cmd;
import static dev.frosthaven.ranchercompanion.client.SelfTest.mc;
import static dev.frosthaven.ranchercompanion.client.SelfTest.quiet;
import static dev.frosthaven.ranchercompanion.client.SelfTest.step;
import static dev.frosthaven.ranchercompanion.client.SelfTest.stepUntil;

import dev.frosthaven.ranchercompanion.RancherCompanion;
import dev.frosthaven.ranchercompanion.compat.minecolonies.stable.StableLiveKit;
import dev.frosthaven.ranchercompanion.compat.minecolonies.stable.StableSelfKit;
import dev.frosthaven.ranchercompanion.compat.minecolonies.stable.StableTestKit;
import dev.frosthaven.ranchercompanion.look.Diet;
import dev.frosthaven.ranchercompanion.ranch.Ranch;
import dev.frosthaven.ranchercompanion.ranch.Roster;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/**
 * The Drekki Stable in a real colony (with -Drancher_companion.selftest.stablelive=true and MineColonies in run/mods):
 * a real builder citizen builds the stable's level 1 from its work order and upgrades it to 5, each level's materials
 * on racks by its hut (the colony's own request system is not asked for them); at every level the hatchery's drekki,
 * the egg, a trough's food and the color must still be there. The rancher, arriving from behind the stall, gets
 * carrots only from the warehouse through the request system and a courier citizen, and fills a trough at level 1 and
 * again at level 5. The server runs at 100 ticks a second while it waits (the builder's pace); every citizen is kept
 * fed (no restaurant here). Screenshots: run/screenshots/selftest_NN_live_*.png.
 */
final class SelfTestStableLive {
    private SelfTestStableLive() {}

    private static <T> T on(java.util.function.Supplier<T> f) {
        var s = mc().getSingleplayerServer();
        if (s == null) return null;
        return s.isSameThread() ? f.get() : s.submit(f).join();
    }

    private static ServerPlayer sp() { var s = mc().getSingleplayerServer(); return s == null ? null : s.getPlayerList().getPlayer(mc().player.getUUID()); }

    private static void look(BlockPos from, BlockPos to) {
        cmd("tp @s " + (from.getX() + 0.5) + " " + from.getY() + " " + (from.getZ() + 0.5) + " facing " + (to.getX() + 0.5) + " " + to.getY() + " " + (to.getZ() + 0.5));
    }

    /** -Prancher_post: the post corner (mailbox and board) in the builder's resource list and after each real build */
    private static final boolean POST = Boolean.getBoolean("rancher_companion.selftest.post");

    private static java.util.UUID drekki;
    private static int waits;

    /** a wait's log line every 10 checks: the builder and the work orders, the rancher, the courier */
    private static void log(String what) {
        if (waits++ % 10 != 0) return;
        RancherCompanion.LOG.info("[selftest] live {}: {}; rancher {}; courier {}", what, (String) on(StableLiveKit::progress),
            (String) on(() -> StableSelfKit.rancherInfo(StableLiveKit.live().stable())), (String) on(StableLiveKit::courier));
    }

    /** a Root drekki at home, carrots only in the warehouse, the rancher arriving from behind the stall */
    private static void hire(BlockPos h) {
        quiet("live_rancher_hire", 40, () -> on(() -> {
            var l = sp().serverLevel();
            dev.frosthaven.ranchercompanion.ranch.Nest.putEgg(sp(), h, dev.frosthaven.ranchercompanion.item.CreativeEggItem.egg(4));
            dev.frosthaven.ranchercompanion.ranch.Nest.hatch(sp(), h);
            for (var e : Ranch.roster(sp().server).at(Roster.at(l, h))) { var d = Ranch.liveOf(e.id);
                if (d != null) { d.setLook(2, d.line(), Diet.ROOT.ordinal(), d.astral(), d.horn()); Ranch.touch(d); drekki = e.id; } }
            StableLiveKit.stockWarehouse(new ItemStack(Items.CARROT, 64));
            StableSelfKit.rancher(l, StableLiveKit.live().stable(), new BlockPos(0, 0, -6));
            return null; }));
    }

    /** the rancher and the trough it filled, both in frame (the server at 20 ticks a second again), then a shot */
    private static void framed(String name) {
        quiet(name + "_camera", 20, () -> { cmd("tick rate 20"); var r = on(() -> StableSelfKit.rancherAt(StableLiveKit.live().stable()));
            var t = on(() -> StableLiveKit.carrotTroughs(sp().serverLevel()));
            if (r != null && t != null && !t.isEmpty()) SelfTestStableExtras.pairLook(net.minecraft.world.phys.Vec3.atBottomCenterOf(r).add(0, 1.2, 0), net.minecraft.world.phys.Vec3.atCenterOf(t.get(0))); });
        step(name, 20, () -> {}, () -> true);
    }

    /** empty troughs, the rancher behind the stall with nothing in hand, carrots in the warehouse: the next fill comes
     *  from the warehouse through the colony's request system and a courier */
    private static void courierRound(BlockPos h, String tag) {
        /* level 5: empty troughs, the rancher behind the stall again with nothing in hand, more carrots in the warehouse */
        quiet("live_round5", 40, () -> { cmd("tick rate 100"); on(() -> { var l = sp().serverLevel(); StableLiveKit.emptyTroughs(l);
            dev.frosthaven.ranchercompanion.block.TroughBlock.fill(l, StableTestKit.troughs(StableLiveKit.live().stable()).get(3), new ItemStack(Items.WHEAT_SEEDS, 40));
            StableLiveKit.clearRancherFood(); StableLiveKit.stockWarehouse(new ItemStack(Items.CARROT, 64));
            StableSelfKit.moveRancher(StableLiveKit.live().stable(), h.offset(0, 0, -6)); return null; }); });
        int[] before = {0};
        quiet("live_round5_count", 1, () -> before[0] = on(() -> StableLiveKit.inWarehouse(Items.CARROT)));
        stepUntil("live_rancher_fills_" + tag, 40, 1500, () -> look(h.offset(0, 2, 5), h.offset(0, 0, 0)),  /* all four troughs in frame, the rancher at one */
            () -> { on(() -> { StableLiveKit.feed(); return null; }); log("rancher " + tag);
                return !on(() -> StableLiveKit.carrotTroughs(sp().serverLevel())).isEmpty() && on(() -> StableLiveKit.inWarehouse(Items.CARROT)) < before[0]; });
        framed("live_rancher_fills_" + tag + "_framed");
    }

    static void steps(BlockPos o) {
        BlockPos c = o.offset(-160, 0, 0), h = c.offset(5, 0, -3), racks = c.offset(24, 0, 38);
        quiet("live_intro", 40, () -> Caption.show("A real colony", "A builder builds the Drekki Stable from its work orders; a courier brings the rancher's food from the warehouse."));
        quiet("live_ground", 80, () -> {
            close(); Caption.hide();
            cmd("time set 1000"); cmd("gamerule doDaylightCycle false"); cmd("weather clear"); cmd("gamerule doWeatherCycle false"); cmd("gamerule doMobSpawning false");
            for (int y = -4; y <= -2; y++) cmd("fill " + at(c.offset(-50, y, -20)) + " " + at(c.offset(60, y, 30)) + " stone");
            for (int y = -4; y <= -2; y++) cmd("fill " + at(c.offset(-50, y, 31)) + " " + at(c.offset(60, y, 70)) + " stone");
            cmd("fill " + at(c.offset(-50, -1, -20)) + " " + at(c.offset(60, -1, 70)) + " grass_block");
            for (int y = 0; y <= 16; y++) cmd("fill " + at(c.offset(-50, y, -20)) + " " + at(c.offset(60, y, 70)) + " air");
        });
        quiet("live_colony", 60, () -> on(() -> { StableLiveKit.setup(sp().serverLevel(), sp(), c); return null; }));
        if (Boolean.getBoolean("rancher_companion.selftest.extras")) {  /* Part 3 only: the stable built at once (Structurize's placer), a rancher hired */
            quiet("live_instant", 60, () -> on(() -> { for (int lv = 1; lv <= 5; lv++) StableTestKit.build(StableLiveKit.live().stable(), lv);
                return null; }));
            hire(h);
            courierRound(h, "instant");
            if (!Boolean.getBoolean("rancher_companion.selftest.nopart3")) SelfTestStableExtras.steps(c);  /* -Prancher_nopart3: the courier round only */
            return;
        }
        int from = Integer.getInteger("rancher_companion.selftest.from", 1);  /* -Prancher_from=N: levels below N built at once */
        if (from > 1) quiet("live_instant_below", 40, () -> on(() -> { for (int lv = 1; lv < from; lv++) StableTestKit.build(StableLiveKit.live().stable(), lv); return null; }));
        int to = Integer.getInteger("rancher_companion.selftest.to", 5);  /* -Prancher_to=N: stop after level N (its pictures) */
        for (int level = from; level <= to; level++) {
            int lv = level;
            quiet("live_order" + lv, 20, () -> { on(() -> { StableLiveKit.requestLevel(sp().serverLevel(), sp(), racks.offset(0, 0, 2 * lv), lv); return null; }); cmd("tick rate 100"); });
            if (POST && (lv == 3 || lv == 4)) SelfTestStablePost.resources(lv);  /* -Prancher_post: the mailbox, then the board, in the builder's list */
            if (lv == from || lv == 3)  /* the builder at work, mid-build */
                stepUntil("live_builder_mid_l" + lv, 20, 3000, () -> look(c.offset(-8, 9, 18), h.offset(0, 0, 4)),
                    () -> { on(() -> { StableLiveKit.feed(); return null; }); log("building " + lv);
                        BlockPos b = on(StableLiveKit::builderAt);
                        boolean near = b != null && b.distSqr(h) < 30 * 30;
                        if (near) look(b.offset(-6, 5, 8), b);
                        return near && (lv == 1 ? on(() -> StableLiveKit.placed(sp().serverLevel(), c)) > 40 : Integer.valueOf(lv - 1).equals(on(StableLiveKit::level))); });
            stepUntil("live_level" + lv + "_built", 20, 6000, () -> {},
                () -> { on(() -> { StableLiveKit.feed(); return null; }); log("building " + lv); return Integer.valueOf(lv).equals(on(StableLiveKit::level)); });
            /* no lantern or footprints dropped by the upgrade (their support changed before the builder took them: 2026-12-07) */
            step("live_level" + lv + "_no_loose_lantern", 1, () -> {}, () -> { String[] k = on(() -> StableLiveKit.loose(sp().serverLevel()));
                RancherCompanion.LOG.info("[selftest] live level {} items in the stable: {}", lv, k[0]); return k[1] == null; });
            quiet("live_level" + lv + "_rate", 20, () -> { cmd("tick rate 20"); SelfTestStable.wideShot(h); });
            step("live_level" + lv + "_exterior", 30, () -> {}, () -> true);
            if (POST && lv >= 3) SelfTestStablePost.shots(h, lv, () -> StableLiveKit.live().stable(), "live");
            quiet("live_level" + lv + "_creative", 5, () -> cmd("gamemode creative"));
            if (lv == from) {
                /* the stable at work: a Root drekki at home, carrots only in the warehouse, the rancher arriving from behind */
                hire(h);
                stepUntil("live_rancher_fills_l1", 40, 1500, () -> look(h.offset(0, 2, 5), h.offset(0, 0, 0)),  /* all four troughs in frame, the rancher at one */
                    () -> { on(() -> { StableLiveKit.feed(); return null; }); log("rancher l1");
                        return !on(() -> StableLiveKit.carrotTroughs(sp().serverLevel())).isEmpty() && on(() -> StableLiveKit.inWarehouse(Items.CARROT)) < 64; });
                framed("live_rancher_fills_l1_framed");
                quiet("live_rancher_info_l1", 1, () -> RancherCompanion.LOG.info("[selftest] live l1 filled: warehouse carrots {}, troughs {}, rancher {}",
                    (Object) on(() -> StableLiveKit.inWarehouse(Items.CARROT)), on(() -> StableLiveKit.carrotTroughs(sp().serverLevel())), (String) on(() -> StableSelfKit.rancherInfo(StableLiveKit.live().stable()))));
                /* what the upgrades must keep: an egg in the nest, 20 seeds in the fourth trough, a red stable */
                quiet("live_keep", 40, () -> on(() -> {
                    var l = sp().serverLevel();
                    dev.frosthaven.ranchercompanion.ranch.Nest.putEgg(sp(), h, dev.frosthaven.ranchercompanion.item.CreativeEggItem.egg(1));
                    dev.frosthaven.ranchercompanion.block.TroughBlock.fill(l, StableTestKit.troughs(StableLiveKit.live().stable()).get(3), new ItemStack(Items.WHEAT_SEEDS, 40));
                    StableTestKit.color(StableLiveKit.live().stable(), 15); StableTestKit.tick(StableLiveKit.live().stable());
                    return null; }));
            } else {
                step("live_level" + lv + "_kept", 20, () -> {}, () -> { String why = on(() -> StableLiveKit.kept(sp().serverLevel(), drekki, 15));
                    if (why != null) RancherCompanion.LOG.warn("[selftest] live level {}: {}", lv, why); return why == null; });
            }
        }
        if (to < 5) return;
        courierRound(h, "l5");
        quiet("live_end", 40, () -> { cmd("tick rate 20"); RancherCompanion.LOG.info("[selftest] live end: {}", (String) on(() -> StableSelfKit.rancherInfo(StableLiveKit.live().stable()))); });
        SelfTestStableExtras.steps(c);
    }
}
