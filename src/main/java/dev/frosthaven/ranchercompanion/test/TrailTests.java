package dev.frosthaven.ranchercompanion.test;

import dev.frosthaven.ranchercompanion.RancherCompanion;
import dev.frosthaven.ranchercompanion.block.DrekkiBlocks;
import dev.frosthaven.ranchercompanion.block.FootprintBlock;
import dev.frosthaven.ranchercompanion.entity.DrekkiEntity;
import dev.frosthaven.ranchercompanion.ranch.Ranch;
import dev.frosthaven.ranchercompanion.trail.TrailWalks;
import dev.frosthaven.ranchercompanion.trail.Trails;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** Footprint trails (spec, Trails): the graph, a record's walk, and a drekki that follows a trail out of its pen. */
@GameTestHolder(RancherCompanion.ID)
@PrefixGameTestTemplate(false)
public final class TrailTests {
    private TrailTests() {}

    static void ground(GameTestHelper t) {
        for (int x = 0; x < 33; x++) for (int z = 0; z < 33; z++) t.setBlock(new BlockPos(x, 0, z), Blocks.STONE);
    }

    static void print(GameTestHelper t, int x, int z, Direction f) {
        t.setBlock(new BlockPos(x, 1, z), DrekkiBlocks.FOOTPRINT.get().defaultBlockState().setValue(FootprintBlock.FACING, f));
    }

    /** these tests run in their own batch: other tests set the shared world's time, and a walk turns home at night */
    static void day(GameTestHelper t) {
        t.getLevel().setDayTime(1000);
        t.onEachTick(() -> { if (t.getLevel().getDayTime() % 24000 > 11000) t.getLevel().setDayTime(1000); });  /* kept: another batch's night may linger */
    }

    static long at(GameTestHelper t, int x, int z) { return t.absolutePos(new BlockPos(x, 1, z)).asLong(); }

    /** ahead along the facing; a fork gives either branch; a turn's corner leads on beside it; the end gives none */
    @GameTest(template = "field", timeoutTicks = 20)
    public static void theTrailLeadsOnForksTurnsAndEnds(GameTestHelper t) {
        ground(t);
        for (int x = 2; x <= 6; x++) print(t, x, 20, Direction.EAST);
        print(t, 7, 19, Direction.EAST); print(t, 7, 21, Direction.EAST);
        print(t, 10, 26, Direction.NORTH); print(t, 10, 25, Direction.NORTH); print(t, 11, 25, Direction.EAST); print(t, 12, 25, Direction.EAST);
        t.setBlock(new BlockPos(12, 1, 27), DrekkiBlocks.STRAW_BEDDING.get());
        Trails tr = Trails.get(t.getLevel());
        var rnd = t.getLevel().random;
        BlockPos n = tr.next(at(t, 2, 20), Long.MIN_VALUE, 1, rnd);
        t.assertTrue(n != null && n.asLong() == at(t, 3, 20), "the next print east: " + n);
        Set<Long> forks = new HashSet<>();
        for (int i = 0; i < 60; i++) { BlockPos f = tr.next(at(t, 6, 20), at(t, 5, 20), 1, rnd); if (f != null) forks.add(f.asLong()); }
        t.assertTrue(forks.equals(Set.of(at(t, 7, 19), at(t, 7, 21))), "the fork gives both branches: " + forks.size());
        BlockPos c = tr.next(at(t, 10, 25), at(t, 10, 26), 1, rnd);
        t.assertTrue(c != null && c.asLong() == at(t, 11, 25), "the corner leads east: " + c);
        t.assertTrue(tr.next(at(t, 7, 19), at(t, 6, 20), 1, rnd) == null, "the end of a branch has no next print");
        BlockPos back = tr.next(at(t, 3, 20), at(t, 4, 20), -1, rnd);
        t.assertTrue(back != null && back.asLong() == at(t, 2, 20), "back the other way: " + back);
        BlockPos bed = tr.restNear(at(t, 12, 25));
        t.assertTrue(bed != null && bed.asLong() == at(t, 12, 27), "the bedding by the trail is a rest stop: " + bed);
        t.setBlock(new BlockPos(3, 1, 20), Blocks.AIR);
        t.assertFalse(tr.isPrint(at(t, 3, 20)), "a broken print leaves the graph");
        t.succeed();
    }

    /** a record walks to the trail's end and the whole way back, then the walk is over */
    @GameTest(template = "field", timeoutTicks = 40, batch = "trails_by_day")
    public static void aRecordWalksOutAndBack(GameTestHelper t) {
        ground(t);
        for (int x = 2; x <= 20; x++) print(t, x, 10, Direction.EAST);
        day(t);
        t.runAfterDelay(3, () -> {
            TrailWalks.Walk w = new TrailWalks.Walk(UUID.randomUUID(), t.getLevel().dimension(), at(t, 2, 10));
            TrailWalks walks = TrailWalks.get(t.getLevel().getServer());
            int far = 2, steps = 0;
            while (walks.walk(t.getLevel(), w, false) && steps++ < 100) far = Math.max(far, BlockPos.getX(w.node) - t.absolutePos(BlockPos.ZERO).getX());
            t.assertTrue(steps < 100, "the walk ends");
            t.assertTrue(far == 20, "it reached the trail's end: x " + far);
            t.assertTrue(BlockPos.getX(w.node) - t.absolutePos(BlockPos.ZERO).getX() == 2, "and ended back at the start: x " + (BlockPos.getX(w.node) - t.absolutePos(BlockPos.ZERO).getX()));
            t.succeed();
        });
    }

    /** a drekki walks a trail out of its pen to the far end, then back; never a second copy at the hatchery meanwhile */
    @GameTest(template = "field", timeoutTicks = 1800, batch = "trails_by_day")
    public static void aDrekkiFollowsTheTrailOutOfItsPen(GameTestHelper t) {
        ground(t);
        day(t);
        BlockPos h = LifeTests.stable(t);
        ServerPlayer p = LifeTests.player(t);
        DrekkiEntity d = LifeTests.hatchOne(t, p, h);
        d.setLook(2, d.line(), d.diet(), d.astral(), d.horn());  /* a Fledgling: pups keep to the pen */
        for (int x = 8; x <= 30; x++) print(t, x, 6, Direction.EAST);
        TrailWalks walks = TrailWalks.get(t.getLevel().getServer());
        t.runAfterDelay(3, () -> walks.start(d, t.absolutePos(new BlockPos(8, 1, 6))));
        int baseX = t.absolutePos(BlockPos.ZERO).getX();
        boolean[] reached = {false};
        StringBuilder log = new StringBuilder();
        t.onEachTick(() -> {
            if (d.getX() - baseX >= 27) reached[0] = true;
            if (t.getTick() % 40 == 0 && log.length() < 1500) {
                var w = walks.of(d.drekkiId());
                log.append(String.format(" | t%d x%.1f %s", t.getTick(), d.getX() - baseX, w == null ? "no walk" : "node " + (BlockPos.getX(w.node) - baseX) + " dir " + w.dir + " live " + w.live))
                   .append(" nav ").append(d.getNavigation().isDone() ? "done" : "on").append(" goals ")
                   .append(d.goalSelector.getAvailableGoals().stream().filter(g -> g.isRunning()).map(g -> g.getGoal().getClass().getSimpleName()).toList());
            }
            if (t.getTick() % 100 == 0) Ranch.syncHatchery(t.getLevel(), h);
            List<DrekkiEntity> mine = t.getLevel().getEntitiesOfClass(DrekkiEntity.class, new AABB(h).inflate(40), x -> p.getUUID().equals(x.owner()));
            t.assertTrue(mine.size() == 1, "one drekki: " + mine.size());
        });
        t.succeedWhen(() -> {
            t.assertTrue(reached[0], "out along the trail: x " + String.format("%.1f", d.getX() - baseX) + log);
            t.assertTrue(walks.of(d.drekkiId()) == null, "and back: the walk is over");
            t.assertTrue(d.getX() - baseX < 14, "near home again: x " + String.format("%.1f", d.getX() - baseX));
        });
    }

    /** a walking drekki whose ground stops ticking becomes a record; where its print ticks it appears there, one copy */
    @GameTest(template = "field", timeoutTicks = 200, batch = "trails_by_day")
    public static void aRecordAppearsAtItsPrint(GameTestHelper t) {
        ground(t);
        day(t);
        BlockPos h = LifeTests.stable(t);
        ServerPlayer p = LifeTests.player(t);
        DrekkiEntity d = LifeTests.hatchOne(t, p, h);
        d.setLook(2, d.line(), d.diet(), d.astral(), d.horn());  /* a Fledgling: pups keep to the pen */
        for (int x = 8; x <= 30; x++) print(t, x, 6, Direction.EAST);
        TrailWalks walks = TrailWalks.get(t.getLevel().getServer());
        var w = walks.start(d, t.absolutePos(new BlockPos(8, 1, 6)));
        UUID id = d.drekkiId();
        w.node = t.absolutePos(new BlockPos(20, 1, 6)).asLong();
        walks.toRecord(d);
        t.assertTrue(d.isRemoved() && !walks.of(id).live, "the entity went, the record walks");
        Ranch.syncHatchery(t.getLevel(), h);
        t.assertTrue(Ranch.liveOf(id) == null, "the hatchery does not put it back while it walks");
        t.succeedWhen(() -> {
            DrekkiEntity n = Ranch.liveOf(id);
            t.assertTrue(n != null, "it appeared");
            int bx = t.absolutePos(BlockPos.ZERO).getX();
            t.assertTrue(n.getX() - bx > 15, "at its print, not the hatchery: x " + String.format("%.1f", n.getX() - bx));
            List<DrekkiEntity> mine = t.getLevel().getEntitiesOfClass(DrekkiEntity.class, new AABB(h).inflate(40), x -> p.getUUID().equals(x.owner()) && !x.isRemoved());
            t.assertTrue(mine.size() == 1, "one copy: " + mine.size());
            walks.end(id);
        });
    }

    /** a Fledgling takes a trail from its pen by itself; a pup beside it never does */
    @GameTest(template = "field", timeoutTicks = 7200, batch = "trails_by_day")   /* a trail start is a chance: 2400 ticks failed one run in five */
    public static void aFledglingTakesTheTrailAPupDoesNot(GameTestHelper t) {
        ground(t);
        day(t);
        BlockPos h = LifeTests.stable(t);
        ServerPlayer p = LifeTests.player(t);
        DrekkiEntity pup = LifeTests.hatchOne(t, p, h);
        for (int x = 8; x <= 30; x++) print(t, x, 6, Direction.EAST);
        TrailWalks walks = TrailWalks.get(t.getLevel().getServer());
        boolean[] grown = {false};
        t.onEachTick(() -> {
            if (!grown[0]) t.assertTrue(walks.of(pup.drekkiId()) == null, "a pup never walks a trail");
            if (t.getTick() == 600) { pup.setLook(2, pup.line(), pup.diet(), pup.astral(), pup.horn()); grown[0] = true; }  /* grown: now it may */
        });
        t.succeedWhen(() -> t.assertTrue(grown[0] && walks.of(pup.drekkiId()) != null, "the Fledgling took the trail by itself"));
    }

    /** its bedtime held: night, or day for a nocturnal eye */
    private static void bedtime(GameTestHelper t, DrekkiEntity d) {
        long at = dev.frosthaven.ranchercompanion.look.Astral.nocturnal(d.astral()) ? 6000 : 18000;  /* the sky's darkness follows a tick later */
        t.getLevel().setDayTime(at);
        t.onEachTick(() -> { long now = t.getLevel().getDayTime() % 24000; if (Math.abs(now - at) > 4000) t.getLevel().setDayTime(at); });
    }

    /** a walker out on the trail at bedtime, at the print x 28 (the trail runs x 8..30 on z 6 out of the pen) */
    private static DrekkiEntity outAtNight(GameTestHelper t, ServerPlayer p, BlockPos h) {
        DrekkiEntity d = LifeTests.hatchOne(t, p, h);
        d.setLook(2, d.line(), d.diet(), d.astral(), d.horn());
        for (int x = 8; x <= 30; x++) print(t, x, 6, Direction.EAST);
        /* bedding by the trail at x 26 fenced in all round: no way onto it */
        BlockPos fenced = new BlockPos(26, 1, 9);
        t.setBlock(fenced, DrekkiBlocks.STRAW_BEDDING.get());
        for (int dx = -1; dx <= 1; dx++) for (int dz = -1; dz <= 1; dz++)
            if (dx != 0 || dz != 0) t.setBlock(fenced.offset(dx, 0, dz), DrekkiBlocks.FENCE.get());
        TrailWalks.get(t.getLevel().getServer()).start(d, t.absolutePos(new BlockPos(28, 1, 6)));
        d.moveTo(t.absoluteVec(new BlockPos(28, 1, 6).getCenter().subtract(0, 0.5, 0)));
        bedtime(t, d);
        return d;
    }

    /** bedding by the trail it cannot get onto is given up quickly: it walks on back and sleeps on the next bedding stop
     *  (Finn stood at his pen's fence all night, 2026-11-27) */
    @GameTest(template = "field", timeoutTicks = 1100, batch = "trails_by_night_skip")
    public static void aWalkerSkipsBeddingItCannotReach(GameTestHelper t) {
        ground(t);
        BlockPos h = LifeTests.stable(t);
        ServerPlayer p = LifeTests.player(t);
        t.setBlock(new BlockPos(16, 1, 8), DrekkiBlocks.STRAW_BEDDING.get());
        DrekkiEntity d = outAtNight(t, p, h);
        TrailWalks walks = TrailWalks.get(t.getLevel().getServer());
        StringBuilder log = new StringBuilder();
        t.onEachTick(() -> {
            if (t.getTick() % 40 == 0 && log.length() < 1500) {
                var w = walks.of(d.drekkiId());
                log.append(" | t").append(t.getTick()).append(' ').append(t.relativePos(d.blockPosition()).toShortString())
                   .append(w == null ? " no walk" : " node " + t.relativePos(BlockPos.of(w.node)).toShortString() + " dir " + w.dir + " asleep " + w.asleep)
                   .append(" night ").append(d.restTime());
            }
        });
        t.succeedWhen(() -> {
            var w = walks.of(d.drekkiId());
            t.assertTrue(w != null && w.asleep && d.isSleepingLoop(), "asleep on the trail walk: " + (w == null ? "no walk" : "asleep " + w.asleep) + " at " + t.relativePos(d.blockPosition()) + log);
            t.assertTrue(d.blockPosition().equals(t.absolutePos(new BlockPos(16, 1, 8))), "on the reachable bedding: " + t.relativePos(d.blockPosition()) + log);
            walks.end(d.drekkiId());
        });
    }

    /** asleep by the trail at night, checked out there: awake at once and still awake after its goals ran (Clive followed
     *  his owner in the sleep pose, 2026-12-18: the trail's goal left a night sleeper asleep for the pen's Sleep goal,
     *  which never runs for a drekki that is out) */
    @GameTest(template = "field", timeoutTicks = 1200, batch = "trails_by_night_out")
    public static void aTrailSleeperCheckedOutWakes(GameTestHelper t) {
        ground(t);
        BlockPos h = LifeTests.stable(t);
        ServerPlayer p = LifeTests.player(t);
        t.setBlock(new BlockPos(16, 1, 8), DrekkiBlocks.STRAW_BEDDING.get());
        DrekkiEntity d = outAtNight(t, p, h);
        TrailWalks walks = TrailWalks.get(t.getLevel().getServer());
        boolean[] done = {false};
        t.onEachTick(() -> {
            var w = walks.of(d.drekkiId());
            if (done[0] || w == null || !w.asleep || !d.isSleepingLoop()) return;
            done[0] = true;
            dev.frosthaven.ranchercompanion.ranch.Checkout.checkOutHere(p, d);
            t.assertTrue(d.isOut() && d.restTime(), "checked out at night: out " + d.isOut() + " night " + d.restTime());
            t.assertTrue(!d.isSleepingLoop(), "awake at the check out");
            t.runAfterDelay(20, () -> {
                t.assertTrue(d.isOut() && !d.isSleepingLoop(), "still awake a second later: out " + d.isOut() + " asleep " + d.isSleepingLoop());
                t.succeed();
            });
        });
    }

    /** the net under every sleep: a drekki left asleep that walks a path wakes within a second (its goals removed and its
     *  sleep flag set by hand here, as a path that forgot to end the sleep would leave it); standing still it sleeps on */
    @GameTest(template = "field", timeoutTicks = 200)
    public static void aSleeperThatWalksAPathWakes(GameTestHelper t) {
        ground(t);
        BlockPos h = LifeTests.stable(t);
        ServerPlayer p = LifeTests.player(t);
        DrekkiEntity d = LifeTests.hatchOne(t, p, h);
        d.goalSelector.removeAllGoals(g -> true);
        d.getNavigation().stop();
        d.setSleepingLoop(true);
        t.runAfterDelay(30, () -> {
            t.assertTrue(d.isSleepingLoop(), "standing still it sleeps on");
            t.assertTrue(d.getNavigation().moveTo(d.getX() + 3, d.getY(), d.getZ(), 0.3), "a path to walk");
        });
        t.runAfterDelay(55, () -> { t.assertTrue(!d.isSleepingLoop(), "walking a path it woke"); t.succeed(); });
    }

    /** with no bedding it can reach by the trail, it walks home: the walk ends near the pen */
    @GameTest(template = "field", timeoutTicks = 1100, batch = "trails_by_night_home")
    public static void aWalkerWithNoReachableBeddingGoesHome(GameTestHelper t) {
        ground(t);
        BlockPos h = LifeTests.stable(t);
        ServerPlayer p = LifeTests.player(t);
        DrekkiEntity d = outAtNight(t, p, h);
        TrailWalks walks = TrailWalks.get(t.getLevel().getServer());
        int baseX = t.absolutePos(BlockPos.ZERO).getX();
        t.succeedWhen(() -> {
            t.assertTrue(walks.of(d.drekkiId()) == null, "the walk is over: " + (walks.of(d.drekkiId()) == null ? "" : "asleep " + walks.of(d.drekkiId()).asleep) + " x " + String.format("%.1f", d.getX() - baseX));
            t.assertTrue(d.getX() - baseX < 14, "home: x " + String.format("%.1f", d.getX() - baseX));
        });
    }

    /** Shane's stable (2026-11-27): a fenced pen of bedding with one opening on its south side and a trail spur out of it;
     *  two nocturnal Matures come back along the spur at bedtime and each lies down on a bedding block of its own */
    @GameTest(template = "field", timeoutTicks = 900, batch = "trails_pen_bedtime")
    public static void nocturnalWalkersComeHomeToTheirOwnBedding(GameTestHelper t) {
        ground(t);
        BlockPos h = LifeTests.stable(t);
        ServerPlayer p = LifeTests.player(t);
        t.setBlock(new BlockPos(3, 1, 3), Blocks.AIR);  /* the stable's torch: the fence runs there */
        for (int x = 2; x <= 13; x++) for (int z = 2; z <= 12; z++) {
            boolean edge = x == 2 || x == 13 || z == 2 || z == 12;
            boolean gap = z == 12 && x >= 6 && x <= 9;
            if (edge && !gap) t.setBlock(new BlockPos(x, 1, z), DrekkiBlocks.FENCE.get());
        }
        for (int x = 4; x <= 11; x++) for (int z = 8; z <= 11; z++) t.setBlock(new BlockPos(x, 1, z), DrekkiBlocks.STRAW_BEDDING.get());
        for (int z = 13; z <= 15; z++) { print(t, 7, z, Direction.SOUTH); print(t, 8, z, Direction.SOUTH); }
        for (int x = 3; x <= 12; x++) print(t, x, 16, Direction.WEST);
        DrekkiEntity a = LifeTests.hatchOne(t, p, h);
        dev.frosthaven.ranchercompanion.ranch.Nest.putEgg(p, h, dev.frosthaven.ranchercompanion.item.CreativeEggItem.egg(4));
        dev.frosthaven.ranchercompanion.ranch.Nest.hatch(p, h);
        DrekkiEntity b = t.getLevel().getEntitiesOfClass(DrekkiEntity.class, new AABB(h).inflate(20), x -> p.getUUID().equals(x.owner()) && x != a).get(0);
        TrailWalks walks = TrailWalks.get(t.getLevel().getServer());
        for (DrekkiEntity d : new DrekkiEntity[]{a, b}) {
            d.setLook(3, d.line(), d.diet(), dev.frosthaven.ranchercompanion.look.Astral.LUNAR, d.horn());
            var w = walks.start(d, t.absolutePos(new BlockPos(d == a ? 5 : 10, 1, 16)));
            w.dir = -1;
            d.moveTo(t.absoluteVec(new BlockPos(d == a ? 5 : 10, 1, 16).getCenter().subtract(0, 0.5, 0)));
        }
        bedtime(t, a);
        StringBuilder log = new StringBuilder();
        t.onEachTick(() -> {
            if (t.getTick() % 60 == 0 && log.length() < 2500) for (DrekkiEntity d : new DrekkiEntity[]{a, b}) {
                var w = walks.of(d.drekkiId());
                log.append(" | t").append(t.getTick()).append(d == a ? " A " : " B ").append(t.relativePos(d.blockPosition()).toShortString())
                   .append(w == null ? " no walk" : " node " + t.relativePos(BlockPos.of(w.node)).toShortString() + " asleep " + w.asleep).append(" sleeping ").append(d.isSleepingLoop());
            }
        });
        t.succeedWhen(() -> {
            for (DrekkiEntity d : new DrekkiEntity[]{a, b}) {
                boolean onBed = t.getLevel().getBlockState(d.blockPosition()).is(DrekkiBlocks.STRAW_BEDDING.get());
                t.assertTrue(d.isSleepingLoop() && onBed, (d == a ? "A" : "B") + " asleep on bedding: sleeping " + d.isSleepingLoop() + " on " + t.getLevel().getBlockState(d.blockPosition()).getBlock() + log);
            }
            t.assertFalse(a.blockPosition().equals(b.blockPosition()), "each on its own block");
            walks.end(a.drekkiId()); walks.end(b.drekkiId());
        });
    }

    /** two walkers meet head-on in a corridor one block wide: they pass through each other only once they are blocked,
     *  and both get through (Shane, 2026-11-28: they pushed against each other and stood there) */
    @GameTest(template = "field", timeoutTicks = 1200, batch = "trails_by_day_narrow")
    public static void twoWalkersPassInAOneBlockCorridor(GameTestHelper t) {
        ground(t);
        day(t);
        BlockPos h = LifeTests.stable(t);
        ServerPlayer p = LifeTests.player(t);
        DrekkiEntity a = LifeTests.hatchOne(t, p, h);
        dev.frosthaven.ranchercompanion.ranch.Nest.putEgg(p, h, dev.frosthaven.ranchercompanion.item.CreativeEggItem.egg(4));
        dev.frosthaven.ranchercompanion.ranch.Nest.hatch(p, h);
        DrekkiEntity b = t.getLevel().getEntitiesOfClass(DrekkiEntity.class, new AABB(h).inflate(20), x -> p.getUUID().equals(x.owner()) && x != a).get(0);
        for (int x = 8; x <= 30; x++) print(t, x, 6, Direction.EAST);
        for (int x = 12; x <= 28; x++) for (int y = 1; y <= 3; y++) { t.setBlock(new BlockPos(x, y, 5), Blocks.STONE); t.setBlock(new BlockPos(x, y, 7), Blocks.STONE); }
        TrailWalks walks = TrailWalks.get(t.getLevel().getServer());
        int baseX = t.absolutePos(BlockPos.ZERO).getX();
        boolean[] met = {false}, passedEarly = {false};
        int[] aMax = {0}, bMin = {99};
        t.runAfterDelay(3, () -> {
            for (DrekkiEntity d : new DrekkiEntity[]{a, b}) d.setLook(2, d.line(), d.diet(), d.astral(), d.horn());
            var wa = walks.start(a, t.absolutePos(new BlockPos(13, 1, 6)));
            a.moveTo(t.absoluteVec(new BlockPos(13, 1, 6).getCenter().subtract(0, 0.5, 0)));
            var wb = walks.start(b, t.absolutePos(new BlockPos(27, 1, 6)));
            wb.dir = -1;
            b.moveTo(t.absoluteVec(new BlockPos(27, 1, 6).getCenter().subtract(0, 0.5, 0)));
        });
        t.onEachTick(() -> {
            int ax = (int) Math.floor(a.getX()) - baseX, bx = (int) Math.floor(b.getX()) - baseX;
            if (Math.abs(a.getX() - b.getX()) < 1.5) met[0] = true;
            if (dev.frosthaven.ranchercompanion.trail.Passing.through(a, b) && !met[0]) passedEarly[0] = true;
            aMax[0] = Math.max(aMax[0], ax); bMin[0] = Math.min(bMin[0], bx);
        });
        t.succeedWhen(() -> {
            t.assertFalse(passedEarly[0], "pass-through only once they were blocked");
            t.assertTrue(met[0], "they met");
            t.assertTrue(aMax[0] >= 24 && bMin[0] <= 16, "both got past each other: a reached x " + aMax[0] + ", b x " + bMin[0]);
        });
    }

    /** two walkers that stand together but do not block each other (here: they cannot move at all): the pass does not
     *  free them, so they get no new pass and both walks end. Before, they renewed the pass every 1.5 s for good
     *  (live, 2026-12-18: Clive and Clayton, 586 times) */
    @GameTest(template = "field", timeoutTicks = 1200, batch = "trails_by_day_stuck_pair")
    public static void walkersStuckTogetherDoNotPassForGood(GameTestHelper t) {
        ground(t);
        day(t);
        BlockPos h = LifeTests.stable(t);
        ServerPlayer p = LifeTests.player(t);
        DrekkiEntity a = LifeTests.hatchOne(t, p, h);
        dev.frosthaven.ranchercompanion.ranch.Nest.putEgg(p, h, dev.frosthaven.ranchercompanion.item.CreativeEggItem.egg(4));
        dev.frosthaven.ranchercompanion.ranch.Nest.hatch(p, h);
        DrekkiEntity b = t.getLevel().getEntitiesOfClass(DrekkiEntity.class, new AABB(h).inflate(20), x -> p.getUUID().equals(x.owner()) && x != a).get(0);
        for (int x = 8; x <= 30; x++) print(t, x, 6, Direction.EAST);
        TrailWalks walks = TrailWalks.get(t.getLevel().getServer());
        int[] passes = {0};
        boolean[] was = {false}, started = {false};
        t.runAfterDelay(3, () -> {
            for (DrekkiEntity d : new DrekkiEntity[]{a, b}) {
                d.setLook(2, d.line(), d.diet(), d.astral(), d.horn());
                d.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.MOVEMENT_SPEED).setBaseValue(0);
            }
            walks.start(a, t.absolutePos(new BlockPos(13, 1, 6)));
            a.moveTo(t.absoluteVec(new BlockPos(13, 1, 6).getCenter().subtract(0, 0.5, 0)));
            walks.start(b, t.absolutePos(new BlockPos(14, 1, 6)));
            b.moveTo(t.absoluteVec(new BlockPos(14, 1, 6).getCenter().subtract(0, 0.5, 0)));
            started[0] = true;
        });
        t.onEachTick(() -> {
            boolean now = dev.frosthaven.ranchercompanion.trail.Passing.through(a, b);
            if (now && !was[0]) passes[0]++;
            was[0] = now;
        });
        t.succeedWhen(() -> {
            t.assertTrue(started[0] && walks.of(a.drekkiId()) == null && walks.of(b.drekkiId()) == null, "both walks ended (passes so far: " + passes[0] + ")");
            t.assertTrue(passes[0] <= 2, "no pass after the one that did not free them: " + passes[0]);
        });
    }

    /** a walker inside its fenced pen whose walk is at a print behind the fence (no way round): the walk ends within
     *  moments instead of pacing the fence for good (Tulip, 2026-11-28) */
    @GameTest(template = "field", timeoutTicks = 800, batch = "trails_by_day_fenced")
    public static void aWalkerFencedOffItsTrailEndsTheWalk(GameTestHelper t) {
        ground(t);
        day(t);
        BlockPos h = LifeTests.stable(t);
        ServerPlayer p = LifeTests.player(t);
        DrekkiEntity d = LifeTests.hatchOne(t, p, h);
        for (int x = 1; x <= 12; x++) for (int y = 1; y <= 3; y++) t.setBlock(new BlockPos(x, y, 12), Blocks.STONE);   /* a wall south of the pen */
        for (int x = 2; x <= 10; x++) print(t, x, 15, Direction.EAST);
        TrailWalks walks = TrailWalks.get(t.getLevel().getServer());
        long[] startedAt = {-1};
        t.runAfterDelay(3, () -> {
            d.setLook(2, d.line(), d.diet(), d.astral(), d.horn());
            walks.start(d, t.absolutePos(new BlockPos(6, 1, 15)));
            startedAt[0] = t.getTick();
        });
        StringBuilder log = new StringBuilder();
        int baseX = t.absolutePos(BlockPos.ZERO).getX(), baseZ = t.absolutePos(BlockPos.ZERO).getZ();
        t.onEachTick(() -> {
            if (t.getTick() % 50 == 0 && log.length() < 2000) {
                var w = walks.of(d.drekkiId());
                log.append(String.format(" | t%d at %.1f,%.1f", t.getTick(), d.getX() - baseX, d.getZ() - baseZ))
                   .append(w == null ? " no walk" : " node " + (BlockPos.getX(w.node) - baseX) + "," + (BlockPos.getZ(w.node) - baseZ) + " dir " + w.dir)
                   .append(" nav ").append(d.getNavigation().isDone() ? "done" : "on")
                   .append(" goals ").append(d.goalSelector.getAvailableGoals().stream().filter(g -> g.isRunning()).map(g -> g.getGoal().getClass().getSimpleName()).toList());
            }
        });
        t.succeedWhen(() -> {
            t.assertTrue(startedAt[0] >= 0 && walks.of(d.drekkiId()) == null, "the walk ended (still walking after " + (t.getTick() - startedAt[0]) + " ticks)" + log);
            t.assertTrue(t.getTick() - startedAt[0] < 600, "within 30 s: " + (t.getTick() - startedAt[0]));
        });
    }

    /** Shane's live stable and trails (copied 2026-11-28, rancher_companion_test/shane_stable.txt; blocks of mods this
     *  server lacks as stand-ins of the same shape): three Matures walk the trails a day and a night. None may stand
     *  still for 10 s while it walks (stuck at a fence, a trough, each other), and by the night's end each is asleep */
    @GameTest(template = "field", timeoutTicks = 3400, batch = "trails_shane_stable")
    public static void shanesStableHasNoStuckWalkers(GameTestHelper t) {
        ground(t);
        var lookup = t.getLevel().holderLookup(net.minecraft.core.registries.Registries.BLOCK);
        try (var in = TrailTests.class.getResourceAsStream("/rancher_companion_test/shane_stable.txt")) {
            for (String line : new String(in.readAllBytes()).split("\n")) {
                if (line.isBlank() || line.startsWith("#")) continue;
                String[] f = line.split(" ", 4);
                var st = net.minecraft.commands.arguments.blocks.BlockStateParser.parseForBlock(lookup, f[3], false).blockState();
                t.setBlock(new BlockPos(Integer.parseInt(f[0]), Integer.parseInt(f[1]), Integer.parseInt(f[2])), st);
            }
        } catch (Exception e) { throw new net.minecraft.gametest.framework.GameTestAssertException("layout: " + e); }
        BlockPos hRel = new BlockPos(18, 1, 6);
        for (int dx = -1; dx <= 1; dx++) for (int dz = -1; dz <= 1; dz++) t.setBlock(hRel.offset(dx, 4, dz), Blocks.OAK_PLANKS);  /* the hatch checks' roof */
        BlockPos h = t.absolutePos(hRel);
        t.getLevel().setDayTime(1000);
        ServerPlayer p = t.makeMockServerPlayerInLevel();
        p.moveTo(t.absoluteVec(new BlockPos(16, 1, 8).getCenter()));
        List<DrekkiEntity> mine = new java.util.ArrayList<>();
        for (int i = 0; i < 3; i++) {
            dev.frosthaven.ranchercompanion.ranch.Nest.putEgg(p, h, dev.frosthaven.ranchercompanion.item.CreativeEggItem.egg(4));
            dev.frosthaven.ranchercompanion.ranch.Nest.hatch(p, h);
        }
        mine.addAll(t.getLevel().getEntitiesOfClass(DrekkiEntity.class, new AABB(h).inflate(20), x -> p.getUUID().equals(x.owner())));
        t.assertTrue(mine.size() == 3, "three hatched: " + mine.size());
        TrailWalks walks = TrailWalks.get(t.getLevel().getServer());
        BlockPos[] heads = {new BlockPos(12, 1, 14), new BlockPos(13, 1, 15), new BlockPos(12, 1, 16)};
        t.runAfterDelay(5, () -> {
            for (int i = 0; i < 3; i++) {
                DrekkiEntity d = mine.get(i);
                d.setLook(3, d.line(), d.diet(), dev.frosthaven.ranchercompanion.look.Astral.SOLAR, d.horn());
                walks.start(d, t.absolutePos(heads[i]));
            }
        });
        t.onEachTick(() -> {
            long want = t.getTick() < 1600 ? 1000 : 18000;
            if (Math.abs(t.getLevel().getDayTime() % 24000 - want) > 3000) t.getLevel().setDayTime(want);
        });
        /* where each walker stands still since which tick, while it walks: 200 ticks there in a row is stuck. Two samples
           200 ticks apart failed one run in five: a walker out to a trail's dead end and back (or one walk ended and the
           next begun) passed the same spot again (merged-pass trace, 2026-12-20) */
        java.util.Map<DrekkiEntity, net.minecraft.world.phys.Vec3> at = new java.util.HashMap<>();
        java.util.Map<DrekkiEntity, Integer> since = new java.util.HashMap<>();
        StringBuilder stuck = new StringBuilder();
        int[] range = {99, -99, 99, -99};
        int baseX = t.absolutePos(BlockPos.ZERO).getX(), baseZ = t.absolutePos(BlockPos.ZERO).getZ();
        t.onEachTick(() -> {
            for (DrekkiEntity d : mine) {
                int x = (int) d.getX() - baseX, z = (int) d.getZ() - baseZ;
                range[0] = Math.min(range[0], x); range[1] = Math.max(range[1], x); range[2] = Math.min(range[2], z); range[3] = Math.max(range[3], z);
                var w = walks.of(d.drekkiId());
                boolean walking = w != null && !w.asleep && !d.isSleepingLoop();
                var was = at.get(d);
                if (!walking || was == null || was.distanceTo(d.position()) >= 0.5) {
                    if (walking) { at.put(d, d.position()); since.put(d, (int) t.getTick()); } else at.remove(d);
                    continue;
                }
                if (t.getTick() - since.get(d) == 200 && stuck.length() < 1500)
                    stuck.append(String.format(" | t%d %s stood at %.1f,%.1f (print %d,%d dir %d)", t.getTick(), d.drekkiId().toString().substring(0, 4),
                        d.getX() - baseX, d.getZ() - baseZ, BlockPos.getX(w.node) - baseX, BlockPos.getZ(w.node) - baseZ, w.dir));
            }
        });
        t.runAfterDelay(3300, () -> {
            StringBuilder state = new StringBuilder();
            boolean allAsleep = true;
            for (DrekkiEntity d : mine) {
                var w = walks.of(d.drekkiId());
                boolean asleep = d.isSleepingLoop() && t.getLevel().getBlockState(d.blockPosition()).is(DrekkiBlocks.STRAW_BEDDING.get());
                allAsleep &= asleep;
                state.append(String.format(" | %s at %.1f,%.1f %s %s", d.drekkiId().toString().substring(0, 4), d.getX() - baseX, d.getZ() - baseZ,
                    w == null ? "home" : "on the trail", asleep ? "asleep on bedding" : d.isSleepingLoop() ? "ASLEEP OFF BEDDING on " + t.getLevel().getBlockState(d.blockPosition()).getBlock() : "AWAKE"));
            }
            RancherCompanion.LOG.info("[trails test] Shane's stable: walkers reached x {}..{}, z {}..{};{}", range[0], range[1], range[2], range[3], state);
            t.assertTrue(stuck.length() == 0, "no walker stood still for 10 s:" + stuck);
            t.assertTrue(allAsleep, "all asleep on bedding by the night's end (it is reachable from everywhere here):" + state);
            for (DrekkiEntity d : mine) walks.end(d.drekkiId());
            t.succeed();
        });
    }
}
