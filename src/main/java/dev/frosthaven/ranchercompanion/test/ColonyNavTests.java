package dev.frosthaven.ranchercompanion.test;

import dev.frosthaven.ranchercompanion.compat.minecolonies.ColonyTestKit;
import dev.frosthaven.ranchercompanion.entity.DrekkiEntity;
import dev.frosthaven.ranchercompanion.look.Diet;
import dev.frosthaven.ranchercompanion.life.Life;
import dev.frosthaven.ranchercompanion.look.Astral;
import dev.frosthaven.ranchercompanion.ranch.Ranch;
import dev.frosthaven.ranchercompanion.ranch.Roster;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * Which navigation a drekki walks with (0.11.6): MineColonies' at a colony job, its own anywhere else, and the same
 * after it is saved and loaded again (a chunk, a restart). A drekki employed in a 0.11.5 save takes MineColonies'
 * navigation on load and keeps its job, bag, health and ranks.
 */
@GameTestHolder("rancher_colonies")
@PrefixGameTestTemplate(false)
public final class ColonyNavTests {
    private ColonyNavTests() {}

    static boolean colonyNav(DrekkiEntity d) { return d.colonyNavigating() && d.getNavigation().getClass().getSimpleName().equals("ColonyNavigation"); }

    /** its own navigation and its own move control (MineColonies' navigation puts a move control of its own on a mob) */
    static boolean ownNav(DrekkiEntity d) {
        return !d.colonyNavigating() && d.getNavigation().getClass().getSimpleName().equals("PenNavigation")
            && !d.getMoveControl().getClass().getName().startsWith("com.minecolonies");
    }

    static String nav(DrekkiEntity d) { return d.getNavigation().getClass().getSimpleName() + " / " + d.getMoveControl().getClass().getSimpleName(); }

    /** saved, unloaded and loaded again as a chunk's entities are */
    static DrekkiEntity reload(GameTestHelper t, DrekkiEntity d) {
        CompoundTag tag = new CompoundTag();
        t.assertTrue(d.save(tag), "saved");
        d.remove(Entity.RemovalReason.UNLOADED_TO_CHUNK);
        Entity e = EntityType.loadEntityRecursive(tag, t.getLevel(), x -> x);
        t.assertTrue(e instanceof DrekkiEntity, "loaded a drekki: " + e);
        t.getLevel().addLegacyChunkEntities(java.util.stream.Stream.of(e));
        return (DrekkiEntity) e;
    }

    /** what must not change: its job, its bag, its health and its ranks */
    static String state(GameTestHelper t, DrekkiEntity d) {
        Roster.Entry e = Ranch.roster(t.getLevel().getServer()).get(d.drekkiId());
        return e.where + " role " + e.role + " colony " + e.colony + " post " + e.post + " work " + d.atColonyWork() + " bag " + d.accessory().getItem()
            + " stage " + d.stage() + " max " + d.getMaxHealth() + " ranks " + java.util.Arrays.toString(d.life.ranks);
    }

    static void employed(GameTestHelper t, boolean courier) {
        if (ColonyJobTests.skip(t)) return;
        t.getLevel().setDayTime(1000);
        ColonyJobTests.Colony k = ColonyJobTests.colony(t, courier ? "NavCourier" : "NavGuard", courier ? Astral.SOLAR : Astral.LUNAR, 3, courier, 5);
        ColonyTestKit.hire(k.p(), k.hutPos(), k.d());
        String[] before = {null};
        DrekkiEntity[] d = {k.d()};
        t.runAtTickTime(40, () -> {
            t.assertTrue(colonyNav(d[0]), "hired: MineColonies' navigation (" + nav(d[0]) + ")");
            before[0] = state(t, d[0]);
            d[0] = reload(t, d[0]);
        });
        t.runAtTickTime(100, () -> {
            try {
                t.assertTrue(colonyNav(d[0]), "loaded again: MineColonies' navigation (" + nav(d[0]) + ")");
                t.assertTrue(before[0].equals(state(t, d[0])), "loaded again unchanged: " + before[0] + " | " + state(t, d[0]));
                ColonyTestKit.dismiss(k.p(), k.hutPos(), d[0].drekkiId());
            } catch (RuntimeException ex) { ColonyJobTests.done(t, k); throw ex; }
        });
        t.runAtTickTime(140, () -> {
            try {
                DrekkiEntity live = Ranch.liveOf(d[0].drekkiId());  /* dismissed, it may be a new entity (sent home) or none (kept at its stable) */
                if (live == null) { t.assertTrue(d[0].isRemoved(), "dismissed: gone from the world, kept at its stable"); d[0] = null; return; }
                d[0] = live;
                t.assertTrue(!d[0].atColonyWork() && ownNav(d[0]), "dismissed: its own navigation (" + nav(d[0]) + ")");
                d[0] = reload(t, d[0]);
            } catch (RuntimeException ex) { ColonyJobTests.done(t, k); throw ex; }
        });
        t.runAtTickTime(200, () -> {
            try {
                if (d[0] != null) t.assertTrue(ownNav(d[0]), "dismissed and loaded again: its own navigation (" + nav(d[0]) + ")");
                t.succeed();
            } finally { ColonyJobTests.done(t, k); }
        });
    }

    @GameTest(template = "field", timeoutTicks = 300, batch = "nav_courier")
    public static void anEmployedCourierWalksWithMineColoniesAfterALoad(GameTestHelper t) { employed(t, true); }

    @GameTest(template = "field", timeoutTicks = 300, batch = "nav_guard")
    public static void anEmployedGuardWalksWithMineColoniesAfterALoad(GameTestHelper t) { employed(t, false); }

    /** an owner's follower walks with its own navigation, before and after a load */
    @GameTest(template = "field", timeoutTicks = 300, batch = "nav_follower")
    public static void aFollowerKeepsItsOwnNavigation(GameTestHelper t) {
        if (ColonyJobTests.skip(t)) return;
        DrekkiEntity[] d = {CombatTests.out(t, ColonyJobTests.player(t, "NavFollower"), 3, Diet.RAW, Life.Stance.PASSIVE)};
        own(t, d);
    }

    /** a hatchery's drekki (checked in) walks with its own navigation, before and after a load */
    @GameTest(template = "field", timeoutTicks = 300, batch = "nav_hatchery")
    public static void aHatcheryDrekkiKeepsItsOwnNavigation(GameTestHelper t) {
        if (ColonyJobTests.skip(t)) return;
        DrekkiEntity[] d = {LifeTests.hatchOne(t, ColonyJobTests.player(t, "NavHatchery"), LifeTests.stable(t))};
        own(t, d);
    }

    static void own(GameTestHelper t, DrekkiEntity[] d) {
        t.runAtTickTime(40, () -> {
            t.assertTrue(ownNav(d[0]), "own navigation (" + nav(d[0]) + ", work " + d[0].atColonyWork() + ")");
            d[0] = reload(t, d[0]);
        });
        t.runAtTickTime(100, () -> {
            t.assertTrue(ownNav(d[0]), "loaded again: own navigation (" + nav(d[0]) + ")");
            t.succeed();
        });
    }

    /** Speed still sets the pace on MineColonies' navigation (0.11.0's rule: a colonist's pace, faster or slower by
     *  Speed): a Speed D and a Speed S courier walk home the same 29 blocks side by side; the S one arrives sooner, at the
     *  ranks' ratio of speeds (Ranks.more) within 20 % */
    @GameTest(template = "field", timeoutTicks = 1200, batch = "nav_speed")
    public static void speedRankSetsACouriersPaceOnMineColoniesNavigation(GameTestHelper t) {
        if (ColonyJobTests.skip(t)) return;
        t.getLevel().setDayTime(1000);
        ColonyJobTests.Colony k = ColonyJobTests.colony(t, "SpeedD", Astral.SOLAR, 3, true, 5);
        JobWalkTests.cleanup(t, k, 1200);
        try { speedSetup(t, k); } catch (RuntimeException ex) { ColonyTestKit.delete((com.minecolonies.api.colony.IColony) k.c()); throw ex; }
    }

    static void speedSetup(GameTestHelper t, ColonyJobTests.Colony k) {
        ((com.minecolonies.api.colony.buildings.IBuilding) k.hut()).setBuildingLevel(2);  /* room for two couriers */
        JobWalkTests.ground(t);
        var q = ColonyJobTests.player(t, "SpeedS");
        ColonyTestKit.rank((com.minecolonies.api.colony.IColony) k.c(), q, "officer");
        DrekkiEntity s = ColonyJobTests.theirs(t, q, Astral.SOLAR, ColonyJobTests.HUT.offset(2, 0, 2));  /* beside the hut, as a hire asks */
        ColonyTestKit.courierBag(s);
        DrekkiEntity[] two = {k.d(), s};
        int[] ranks = {dev.frosthaven.ranchercompanion.life.Ranks.D, dev.frosthaven.ranchercompanion.life.Ranks.S};
        ColonyTestKit.hire(k.p(), k.hutPos(), k.d());
        ColonyTestKit.hire(q, k.hutPos(), s);
        long[] arrived = {-1, -1};
        for (int i = 0; i < 2; i++) {
            DrekkiEntity d = two[i];
            t.assertTrue(d.atColonyWork() && colonyNav(d), "hired on MineColonies' navigation: " + nav(d) + " " + ColonyTestKit.why(i == 0 ? k.p() : q, k.hutPos(), d));
            d.life.ranks = dev.frosthaven.ranchercompanion.life.Ranks.average();
            d.life.ranks[dev.frosthaven.ranchercompanion.life.Ranks.Stat.SPEED.ordinal()] = ranks[i];
            d.ranksChanged();
            dev.frosthaven.ranchercompanion.life.Vitals.speedRank(d, d.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.MOVEMENT_SPEED));
            var at = t.absolutePos(new net.minecraft.core.BlockPos(30, 1, 9 + i * 4));
            d.getNavigation().stop();
            d.moveTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5);
        }
        long start = t.getTick();
        t.onEachTick(() -> {
            for (int i = 0; i < 2; i++)
                if (arrived[i] < 0 && Math.abs(two[i].getX() - (k.hutPos().getX() + 0.5)) <= 8) arrived[i] = t.getTick() - start;
        });
        t.succeedWhen(() -> {
            t.assertTrue(arrived[0] > 0 && arrived[1] > 0, "both home: D " + arrived[0] + ", S " + arrived[1] + " ticks");
            double want = dev.frosthaven.ranchercompanion.life.Ranks.more(ranks[1]) / dev.frosthaven.ranchercompanion.life.Ranks.more(ranks[0]);
            double got = (double) arrived[0] / arrived[1];
            org.slf4j.LoggerFactory.getLogger("colony nav").info("[colony nav] speed: D {} ticks, S {} ticks, ratio {} (ranks want {})", arrived[0], arrived[1], String.format("%.2f", got), String.format("%.2f", want));
            t.assertTrue(arrived[1] < arrived[0] && Math.abs(got - want) <= want * 0.2, "S sooner at the ranks' ratio: D " + arrived[0] + ", S " + arrived[1] + ", ratio " + got + " wants " + want);
            ColonyJobTests.done(t, k);
        });
    }
}
