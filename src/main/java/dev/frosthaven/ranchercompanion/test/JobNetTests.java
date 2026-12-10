package dev.frosthaven.ranchercompanion.test;

import dev.frosthaven.ranchercompanion.compat.minecolonies.ColonyTestKit;
import dev.frosthaven.ranchercompanion.compat.minecolonies.WalkTestKit;
import dev.frosthaven.ranchercompanion.entity.DrekkiEntity;
import dev.frosthaven.ranchercompanion.look.Astral;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** The stuck net and Recall (spec, Employed drekki walking, the stuck net and Recall). Colony run, each its own batch */
@GameTestHolder("rancher_colonies")
@PrefixGameTestTemplate(false)
public final class JobNetTests {
    private JobNetTests() {}

    /** where the boxes stand: far from the hut at (1, 1, 11) */
    static final BlockPos BOXED = new BlockPos(25, 1, 25), POST = new BlockPos(25, 1, 5);

    /** a glass box round this spot, three wide and two high inside: no way out */
    static void box(GameTestHelper t, BlockPos at) {
        for (int dx = -2; dx <= 2; dx++) for (int dz = -2; dz <= 2; dz++) for (int y = 0; y <= 2; y++)
            if (Math.abs(dx) == 2 || Math.abs(dz) == 2 || y == 2) t.setBlock(at.offset(dx, y, dz), Blocks.GLASS);
    }

    static boolean boxed(GameTestHelper t, DrekkiEntity d, BlockPos at) { return d.blockPosition().distSqr(t.absolutePos(at)) <= 2 * 2 + 2 * 2; }

    static void put(GameTestHelper t, DrekkiEntity d, BlockPos rel) {
        BlockPos p = t.absolutePos(rel);
        d.moveTo(p.getX() + 0.5, p.getY(), p.getZ() + 0.5);
        d.getNavigation().stop();
    }

    static boolean byHut(GameTestHelper t, ColonyJobTests.Colony k) { return k.d().blockPosition().distSqr(k.hutPos()) <= 5 * 5; }

    /** a guard shut in with its post out of reach: "No path" at once, moved to its hut after NET_SECONDS of game time
     *  and not before, one log line */
    @GameTest(template = "field", timeoutTicks = 1000, batch = "net_fires")
    public static void theNetMovesAGuardWithNoWayToItsHut(GameTestHelper t) {
        if (ColonyJobTests.skip(t)) return;
        ColonyJobTests.Colony k = ColonyJobTests.colony(t, "Boxed", Astral.LUNAR, 3, false, 5);
        JobWalkTests.cleanup(t, k, 1000);
        JobWalkTests.ground(t);
        WalkTestKit.guardAt(k.hut(), t.absolutePos(POST));
        ColonyTestKit.hire(k.p(), k.hutPos(), k.d());
        box(t, BOXED);
        put(t, k.d(), BOXED);
        WalkTestKit.takeNet();
        int net = WalkTestKit.netSeconds() * 20;
        boolean[] noPath = {false};
        String[] early = {null}, moved = {null};
        t.onEachTick(() -> {
            if ("colony.status.no_path".equals(WalkTestKit.tabStatus(k.d()))) noPath[0] = true;
            String m = WalkTestKit.takeNet();
            if (m.isEmpty()) return;
            if (t.getTick() < net - 20) early[0] = m + " at tick " + t.getTick();
            else if (moved[0] == null) moved[0] = m + (byHut(t, k) ? " by the hut" : " not by the hut: " + WalkTestKit.info(k.d()));
        });
        t.runAtTickTime(net + 80, () -> {
            try {
                t.assertTrue(noPath[0], "the tab said No path");
                t.assertTrue(early[0] == null, "not moved before " + WalkTestKit.netSeconds() + " s (" + early[0] + ")");
                t.assertTrue(moved[0] != null && moved[0].endsWith(" hut by the hut"), "moved to its hut (" + moved[0] + "): " + WalkTestKit.info(k.d()));
                t.assertFalse(boxed(t, k.d(), BOXED), "out of the box");
                t.succeed();
            } finally { ColonyJobTests.done(t, k); }
        });
    }

    /** the same box, but it legitimately stands still: at its post (the box is its post), dozing, eating, fighting, ridden.
     *  Each for longer than NET_SECONDS: never moved. Ridden: a rider on its back */
    static void stillFor(GameTestHelper t, String what) {
        if (ColonyJobTests.skip(t)) return;
        ColonyJobTests.Colony k = ColonyJobTests.colony(t, "Still", Astral.LUNAR, 3, false, 5);
        JobWalkTests.cleanup(t, k, 1000);
        JobWalkTests.ground(t);
        WalkTestKit.guardAt(k.hut(), t.absolutePos(what.equals("post") ? BOXED : POST));
        ColonyTestKit.hire(k.p(), k.hutPos(), k.d());
        box(t, BOXED);
        put(t, k.d(), BOXED);
        WalkTestKit.takeNet();
        int ticks = WalkTestKit.netSeconds() * 20 + 200;
        Runnable hold = switch (what) {
            case "doze" -> () -> { if (!k.d().isSleepingLoop()) WalkTestKit.doze(k.d(), ticks + 100); };
            case "eat" -> () -> eating(k.d(), true);
            case "fight" -> () -> fight(t, k.d());
            case "ridden" -> () -> { if (!k.d().isVehicle()) { var rider = net.minecraft.world.entity.EntityType.ARMOR_STAND.create(t.getLevel());
                rider.moveTo(k.d().getX(), k.d().getY(), k.d().getZ()); t.getLevel().addFreshEntity(rider); rider.startRiding(k.d(), true); } };
            default -> () -> {};
        };
        fighting = false;
        hold.run();
        t.onEachTick(hold);
        if (what.equals("fight")) t.runAtTickTime(100, () -> t.assertTrue(k.d().getTarget() != null, "it fights the monster in its box"));
        t.runAtTickTime(ticks, () -> {
            try {
                String moved = WalkTestKit.takeNet();
                t.assertTrue(boxed(t, k.d(), BOXED) && moved.isEmpty(), what + ": never moved by the net (" + moved + "): " + WalkTestKit.info(k.d()));
                t.succeed();
            } finally { eating(k.d(), false); ColonyJobTests.done(t, k); }
        });
    }

    @GameTest(template = "field", timeoutTicks = 1000, batch = "net_post")
    public static void theNetLeavesAGuardAtItsPost(GameTestHelper t) { stillFor(t, "post"); }

    @GameTest(template = "field", timeoutTicks = 1000, batch = "net_doze")
    public static void theNetLeavesADozingGuard(GameTestHelper t) { stillFor(t, "doze"); }

    @GameTest(template = "field", timeoutTicks = 1000, batch = "net_eat")
    public static void theNetLeavesAnEatingGuard(GameTestHelper t) { stillFor(t, "eat"); }

    @GameTest(template = "field", timeoutTicks = 1000, batch = "net_fight")
    public static void theNetLeavesAFightingGuard(GameTestHelper t) { stillFor(t, "fight"); }

    @GameTest(template = "field", timeoutTicks = 1000, batch = "net_ridden")
    public static void theNetLeavesARiddenGuard(GameTestHelper t) { stillFor(t, "ridden"); }

    /** No path set while its post is shut off, cleared on the tab once a way opens (its next search, at most 20 s) */
    @GameTest(template = "field", timeoutTicks = 1000, batch = "net_nopath_clears")
    public static void noPathClearsWhenAWayOpens(GameTestHelper t) {
        if (ColonyJobTests.skip(t)) return;
        ColonyJobTests.Colony k = ColonyJobTests.colony(t, "Clear", Astral.LUNAR, 3, false, 5);
        JobWalkTests.cleanup(t, k, 1000);
        JobWalkTests.ground(t);
        WalkTestKit.guardAt(k.hut(), t.absolutePos(POST));
        ColonyTestKit.hire(k.p(), k.hutPos(), k.d());
        box(t, BOXED);
        put(t, k.d(), BOXED);
        int[] setAt = {-1};
        t.onEachTick(() -> {
            if (setAt[0] < 0 && "colony.status.no_path".equals(WalkTestKit.tabStatus(k.d()))) {
                setAt[0] = (int) t.getTick();
                for (int y = 0; y <= 1; y++) for (int dz = -1; dz <= 1; dz++) t.setBlock(BOXED.offset(-2, y, dz), Blocks.AIR);  /* its west wall gone */
            }
        });
        t.succeedWhen(() -> {
            t.assertTrue(setAt[0] >= 0, "the tab said No path while shut in: " + WalkTestKit.info(k.d()));
            t.assertTrue(!"colony.status.no_path".equals(WalkTestKit.tabStatus(k.d())), "No path cleared once a way opened: " + WalkTestKit.info(k.d()));
            ColonyJobTests.done(t, k);
        });
    }

    /** the eating flag its trough walk sets (EatGoal) */
    static void eating(DrekkiEntity d, boolean on) {
        try { var f = DrekkiEntity.class.getDeclaredField("eating"); f.setAccessible(true); f.setBoolean(d, on); }
        catch (ReflectiveOperationException ex) { throw new IllegalStateException(ex); }
    }

    /** a monster it cannot hurt in its box with it (a fight that lasts): the guard picks it itself */
    static void fight(GameTestHelper t, DrekkiEntity d) {
        if (fighting) return;
        fighting = true;
        var z = CombatTests.zombie(t, BOXED.offset(1, 0, 1));
        z.setInvulnerable(true);
    }
    private static boolean fighting;

    /** a Mature courier whose delivery is a home on a tower top it does not fit on: "No path", and after the net the
     *  request goes to the colony's other couriers and it is by its warehouse; a Fledgling fits and delivers */
    static void courierToALowLoft(GameTestHelper t, int stage) {
        if (ColonyJobTests.skip(t)) return;
        t.getLevel().setDayTime(1000);
        ColonyJobTests.Colony k = ColonyJobTests.colony(t, "Loft", Astral.SOLAR, stage, true, 5);
        JobWalkTests.cleanup(t, k, 1400);
        JobWalkTests.ground(t);
        BlockPos top = JobWalkTests.tower(t, 6, 1);  /* one block of room over its top; 6 high: beyond a courier's work range of 5 from the ground */
        Object home = ColonyTestKit.home(t.getLevel(), k.c(), t.absolutePos(new BlockPos(JobWalkTests.MID, 7, JobWalkTests.MID)), 1);
        ColonyTestKit.hire(k.p(), k.hutPos(), k.d());
        net.neoforged.neoforge.items.ItemHandlerHelper.insertItemStacked(ColonyTestKit.items(k.hut()), new ItemStack(Items.BREAD, 8), false);
        Object token = ColonyTestKit.deliver(k.c(), k.hut(), home, new ItemStack(Items.BREAD, 8));
        WalkTestKit.takeNet();
        if (stage >= 3) {
            /* 0.11.6 (MineColonies' navigation): a Mature too tall for the loft works from the ladder within its work range
               of 5, or hands the request back; never squeezed under the loft's roof (JobWalker's walk handed it back) */
            boolean[] inWall = {false};
            t.onEachTick(() -> { if (k.d().isInWall()) inWall[0] = true; });
            t.succeedWhen(() -> {
                t.assertTrue(ColonyTestKit.count(home, Items.BREAD) == 8 || !WalkTestKit.withDrekki(k.hut(), token),
                    "delivered from within its reach or handed back (" + ColonyTestKit.state(k.c(), token) + "): " + WalkTestKit.info(k.d()));
                t.assertFalse(inWall[0], "never squeezed under the roof");
                ColonyJobTests.done(t, k);
            });
        } else t.succeedWhen(() -> {
            t.assertTrue(ColonyTestKit.count(home, Items.BREAD) == 8, "the Fledgling took the ladder and delivered (" + ColonyTestKit.state(k.c(), token) + "): " + WalkTestKit.info(k.d()) + " top " + top.toShortString());
            ColonyJobTests.done(t, k);
        });
    }

    @GameTest(template = "field", timeoutTicks = 1400, batch = "net_loft_mature")
    public static void aMatureCourierWithNoWayUpGivesItsRequestBack(GameTestHelper t) { courierToALowLoft(t, 3); }

    @GameTest(template = "field", timeoutTicks = 1400, batch = "net_loft_fledgling")
    public static void aFledglingCourierClimbsToALowLoft(GameTestHelper t) { courierToALowLoft(t, 2); }

    // ---- Recall -------------------------------------------------------------------------------------------------------

    /** Recall through the packet: a stranger without the hut rank is refused, the owner brings it back (its job state
     *  reset), a hut manager who is not its owner brings it back, and a second player's drekki answers its own owner
     *  even without the rank */
    @GameTest(template = "field", timeoutTicks = 300, batch = "recall")
    public static void recallBringsItBackForTheRightPlayers(GameTestHelper t) {
        if (ColonyJobTests.skip(t)) return;
        ColonyJobTests.Colony k = ColonyJobTests.colony(t, "Recall", Astral.LUNAR, 3, false, 10);
        try {
            JobWalkTests.ground(t);
            WalkTestKit.guardAt(k.hut(), t.absolutePos(POST));
            ColonyTestKit.hire(k.p(), k.hutPos(), k.d());
            box(t, BOXED);
            put(t, k.d(), BOXED);
            ServerPlayer stranger = ColonyJobTests.player(t, "Stranger");
            ColonyTestKit.rank(k.c(), stranger, "neutral");
            near(t, stranger);
            WalkTestKit.recall(stranger, k.hutPos(), k.d().drekkiId());
            t.assertFalse(byHut(t, k), "a neutral stranger cannot recall it: " + WalkTestKit.info(k.d()));
            near(t, k.p());
            WalkTestKit.recall(k.p(), k.hutPos(), k.d().drekkiId());
            t.assertTrue(byHut(t, k) && k.d().atColonyWork(), "its owner (who manages huts) recalled it, still at work: " + WalkTestKit.info(k.d()));
            t.assertTrue(!"colony.status.no_path".equals(WalkTestKit.tabStatus(k.d())), "its job state starts over (" + WalkTestKit.tabStatus(k.d()) + ")");
            /* a player whose rank may manage huts (who may Dismiss it today) recalls another player's drekki */
            ServerPlayer boss = ColonyJobTests.player(t, "Boss");
            ColonyTestKit.rank(k.c(), boss, "officer");
            put(t, k.d(), BOXED);
            t.assertFalse(byHut(t, k), "setup: boxed in again");
            near(t, boss);
            WalkTestKit.recall(boss, k.hutPos(), k.d().drekkiId());
            t.assertTrue(byHut(t, k) && k.d().atColonyWork(), "a hut manager who is not its owner recalled it: " + WalkTestKit.info(k.d()));
            /* a second player's guard at a barracks-less tower: the hut holds one, so it goes to a second tower */
            ServerPlayer q = ColonyJobTests.player(t, "Second");
            ColonyTestKit.rank(k.c(), q, "officer");
            BlockPos tower2 = t.absolutePos(new BlockPos(1, 1, 16));
            ColonyTestKit.guardTower(t.getLevel(), k.c(), tower2, 1);
            DrekkiEntity d2 = ColonyJobTests.theirs(t, q, Astral.LUNAR, new BlockPos(3, 1, 16));
            ColonyTestKit.hire(q, tower2, d2);
            t.assertTrue(d2.atColonyWork(), "the second guard is hired: " + ColonyTestKit.why(q, tower2, d2));
            box(t, new BlockPos(25, 1, 15));
            put(t, d2, new BlockPos(25, 1, 15));
            ColonyTestKit.rank(k.c(), q, "neutral");
            q.moveTo(tower2.getX() + 2.5, tower2.getY(), tower2.getZ() + 0.5);
            WalkTestKit.recall(q, tower2, d2.drekkiId());
            t.assertTrue(d2.blockPosition().distSqr(tower2) <= 25, "its owner recalls it without the hut rank: " + WalkTestKit.info(d2));
            t.succeed();
        } finally { ColonyJobTests.done(t, k); }
    }

    static void near(GameTestHelper t, ServerPlayer p) {
        BlockPos at = t.absolutePos(ColonyJobTests.HUT.offset(2, 0, 1));
        p.moveTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5);
    }
}
