package dev.frosthaven.ranchercompanion.test;

import dev.frosthaven.ranchercompanion.compat.minecolonies.ColonyTestKit;
import dev.frosthaven.ranchercompanion.compat.minecolonies.PatrolTestKit;
import dev.frosthaven.ranchercompanion.compat.minecolonies.WalkTestKit;
import dev.frosthaven.ranchercompanion.entity.DrekkiEntity;
import dev.frosthaven.ranchercompanion.look.Astral;
import dev.frosthaven.ranchercompanion.ranch.Roster;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Supplier;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.entity.Entity;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * Guard drekki patrol as their hut's citizen guards do (spec "Guard drekki patrol with their hut"; a player's report,
 * 2026-12-20): one shared point per barracks tower (or guard tower with manual points), the drekki and the citizens at
 * each point together, the point moved on only by MineColonies when the hut has citizens, by the drekki when it has
 * none; a guard tower's lone drekki walks on its own. Colony run; each its own batch (their colonies' claims overlap).
 */
@GameTestHolder("rancher_colonies")
@PrefixGameTestTemplate(false)
public final class GuardPatrolTests {
    private GuardPatrolTests() {}

    static final int TIMEOUT = 7000, NEAR = 5;
    static final BlockPos TOWER = new BlockPos(16, 1, 4);
    static final org.slf4j.Logger LOG = org.slf4j.LoggerFactory.getLogger("colony tests");

    /** the hut's shared point over time: at each point, which members stood within NEAR of it while it was the point */
    static final class Watch {
        final Map<String, Supplier<Entity>> members = new LinkedHashMap<>();
        final Object hut;
        BlockPos point;
        final Set<String> at = new HashSet<>();
        int points = -1, together, unwaited;
        long since;
        final List<String> log = new ArrayList<>();
        /** the points the group left, the start point not counted */
        final List<BlockPos> seen = new ArrayList<>();
        Watch(Object hut) { this.hut = hut; }

        void tick(GameTestHelper t) {
            BlockPos p = PatrolTestKit.shared(hut);
            long now = t.getTick();
            if (point != null && !p.equals(point) && p.distSqr(point) < 6 * 6) point = p;  /* a shift of a few blocks (the start: the hut, then a citizen's spot): the same point */
            if (!p.equals(point)) {
                if (point != null && points >= 1) {
                    together = at.size() == members.size() ? together + 1 : 0;
                    if (at.isEmpty() && now - since < 2400) unwaited++;  /* moved on with no member there, before MineColonies' 5 colony ticks */
                }
                if (point != null) { log.add(point.toShortString() + " " + at + " " + (now - since) + "t"); if (points >= 1) seen.add(point); }
                point = p; at.clear(); since = now; points++;
            }
            for (var m : members.entrySet()) {
                Entity e = m.getValue().get();
                if (e != null && Math.abs(e.getY() - p.getY()) <= 3 && e.position().distanceToSqr(p.getX() + 0.5, e.getY(), p.getZ() + 0.5) <= NEAR * NEAR) at.add(m.getKey());
            }
        }

        @Override public String toString() { return "points " + points + " together " + together + " unwaited " + unwaited + " now " + point + " " + at + " | " + log; }
    }

    static Supplier<Entity> citizen(Object data) { return () -> ColonyTestKit.citizenEntity(data); }

    /** a barracks tower on automatic patrol with a citizen knight and a drekki: both at the same point twice in a row;
     *  the group waits for a member to arrive; the drekki never moves the point */
    @GameTest(template = "field", timeoutTicks = TIMEOUT, batch = "patrol_mixed_auto")
    public static void aBarracksDrekkiPatrolsWithItsCitizens(GameTestHelper t) {
        if (ColonyJobTests.skip(t)) return;
        JobWalkTests.ground(t);
        var moves = PatrolTestKit.countMoves(true);
        ColonyJobTests.Colony k = ColonyJobTests.colony(t, "PatrolMix", Astral.LUNAR, 3, false, 5);
        JobWalkTests.cleanup(t, k, TIMEOUT);
        BlockPos tower = t.absolutePos(TOWER);
        Object b = PatrolTestKit.barracksTower(t.getLevel(), k.c(), tower, 1);
        PatrolTestKit.automatic(b);
        Object knight = PatrolTestKit.knight(t.getLevel(), k.c(), b, tower.offset(1, 0, 1));
        hireAt(t, k, tower);
        t.assertTrue(ColonyJobTests.entry(t, k.d()).where == Roster.Where.WORK, "setup: hired at the barracks tower (" + ColonyTestKit.why(k.p(), tower, k.d()) + ")");
        Watch w = new Watch(b);
        w.members.put("drekki", k::d);
        w.members.put("knight", citizen(knight));
        t.onEachTick(() -> { PatrolTestKit.keepAwake(knight); if (t.getTick() % 10 == 0) w.tick(t); });
        t.succeedWhen(() -> {
            t.assertTrue(w.unwaited == 0, "the group moved on only after a member arrived: " + w);
            t.assertTrue(moves.getOrDefault(tower, 0) == 0, "the drekki never moved its citizens' point");
            t.assertTrue(w.together >= 2, "drekki and knight at the same point twice in a row: " + w + " | knight " + PatrolTestKit.citizenInfo(knight) + " | " + WalkTestKit.info(k.d()));
            LOG.info("[guard patrol] {}: {}", t.testInfo.getTestName(), w);
            ColonyJobTests.done(t, k);
        });
    }

    /** a guard tower with manual points, a citizen knight and a drekki: both at the same point twice in a row; the
     *  drekki never moves the hut's cursor */
    @GameTest(template = "field", timeoutTicks = TIMEOUT, batch = "patrol_mixed_manual")
    public static void aGuardTowerDrekkiFollowsTheManualPointsWithItsCitizen(GameTestHelper t) {
        if (ColonyJobTests.skip(t)) return;
        JobWalkTests.ground(t);
        var moves = PatrolTestKit.countMoves(true);
        ColonyJobTests.Colony k = ColonyJobTests.colony(t, "PatrolMan", Astral.LUNAR, 3, false, 5);
        JobWalkTests.cleanup(t, k, TIMEOUT);
        List<BlockPos> manual = List.of(t.absolutePos(new BlockPos(26, 1, 4)), t.absolutePos(new BlockPos(26, 1, 27)), t.absolutePos(new BlockPos(6, 1, 27)));
        WalkTestKit.patrol(k.hut(), manual.toArray(BlockPos[]::new));
        Object knight = PatrolTestKit.knight(t.getLevel(), k.c(), k.hut(), k.hutPos().offset(1, 0, 1));
        ColonyTestKit.hire(k.p(), k.hutPos(), k.d());
        Watch w = new Watch(k.hut());
        w.members.put("drekki", k::d);
        w.members.put("knight", citizen(knight));
        t.onEachTick(() -> { PatrolTestKit.keepAwake(knight); if (t.getTick() % 10 == 0) w.tick(t); });
        t.succeedWhen(() -> {
            t.assertTrue(w.unwaited == 0, "the cursor moved on only after a member arrived: " + w);
            t.assertTrue(moves.getOrDefault(k.hutPos(), 0) == 0, "the drekki never moved its citizens' cursor");
            t.assertTrue(manual.containsAll(w.seen), "only the manual points: " + w.seen + " of " + manual);
            t.assertTrue(w.together >= 2, "drekki and knight at the same point twice in a row: " + w + " | knight " + PatrolTestKit.citizenInfo(knight) + " | " + WalkTestKit.info(k.d()));
            LOG.info("[guard patrol] {}: {}", t.testInfo.getTestName(), w);
            ColonyJobTests.done(t, k);
        });
    }

    /** a guard tower on automatic patrol with no citizen: its drekki reaches two different spots, on its own */
    @GameTest(template = "field", timeoutTicks = 4800, batch = "patrol_alone")
    public static void aLoneDrekkiKeepsPatrolling(GameTestHelper t) {
        if (ColonyJobTests.skip(t)) return;
        JobWalkTests.ground(t);
        ColonyJobTests.Colony k = ColonyJobTests.colony(t, "PatrolLone", Astral.LUNAR, 3, false, 5);
        JobWalkTests.cleanup(t, k, 4800);
        PatrolTestKit.automatic(k.hut());
        ColonyTestKit.hire(k.p(), k.hutPos(), k.d());
        Set<BlockPos> reached = new HashSet<>();
        List<String> goals = new ArrayList<>();
        BlockPos[] last = {null};
        t.onEachTick(() -> {
            BlockPos g = PatrolTestKit.goal(k.d());
            if (g != null && !g.equals(last[0]) && goals.size() < 40) goals.add(g.toShortString() + " from " + k.d().blockPosition().toShortString() + " @" + t.getTick());
            last[0] = g;
            if (g != null && k.d().blockPosition().distSqr(g) <= 9) reached.add(g);
        });
        t.succeedWhen(() -> {
            t.assertTrue(reached.size() >= 2, "reached two different patrol spots: " + reached + " | " + WalkTestKit.info(k.d()) + " | goals " + goals);
            LOG.info("[guard patrol] {}: {}", t.testInfo.getTestName(), "reached " + reached + " goals " + goals);
            ColonyJobTests.done(t, k);
        });
    }

    /** a barracks tower on automatic patrol with two drekki and no citizen: both at the same point twice in a row, and
     *  they move the point on themselves */
    @GameTest(template = "field", timeoutTicks = TIMEOUT, batch = "patrol_two_drekki")
    public static void twoDrekkiOfOneTowerPatrolTogether(GameTestHelper t) {
        if (ColonyJobTests.skip(t)) return;
        JobWalkTests.ground(t);
        var moves = PatrolTestKit.countMoves(true);
        ColonyJobTests.Colony k = ColonyJobTests.colony(t, "PatrolPair", Astral.LUNAR, 3, false, 5);
        JobWalkTests.cleanup(t, k, TIMEOUT);
        BlockPos tower = t.absolutePos(TOWER);
        Object b = PatrolTestKit.barracksTower(t.getLevel(), k.c(), tower, 3);
        PatrolTestKit.automatic(b);
        hireAt(t, k, tower);
        DrekkiEntity other = second(t, k, tower, "PatrolPairB");
        Watch w = new Watch(b);
        w.members.put("first", k::d);
        w.members.put("second", () -> other);
        t.onEachTick(() -> { if (t.getTick() % 10 == 0) w.tick(t); });
        t.succeedWhen(() -> {
            t.assertTrue(moves.getOrDefault(tower, 0) > 0, "the drekki moved their tower's point on");
            t.assertTrue(w.together >= 2, "both drekki at the same point twice in a row: " + w + " | " + WalkTestKit.info(k.d()) + " | " + WalkTestKit.info(other));
            LOG.info("[guard patrol] {}: {}", t.testInfo.getTestName(), w);
            ColonyJobTests.done(t, k);
        });
    }

    /** a barracks tower's knight leaves the hut after the group reached a point together: its drekki goes on, two more
     *  points */
    @GameTest(template = "field", timeoutTicks = TIMEOUT, batch = "patrol_citizen_leaves")
    public static void theDrekkiGoesOnWhenTheCitizenLeaves(GameTestHelper t) {
        if (ColonyJobTests.skip(t)) return;
        JobWalkTests.ground(t);
        ColonyJobTests.Colony k = ColonyJobTests.colony(t, "PatrolLeave", Astral.LUNAR, 3, false, 5);
        JobWalkTests.cleanup(t, k, TIMEOUT);
        BlockPos tower = t.absolutePos(TOWER);
        Object b = PatrolTestKit.barracksTower(t.getLevel(), k.c(), tower, 1);
        PatrolTestKit.automatic(b);
        Object knight = PatrolTestKit.knight(t.getLevel(), k.c(), b, tower.offset(1, 0, 1));
        hireAt(t, k, tower);
        Watch w = new Watch(b);
        w.members.put("drekki", k::d);
        w.members.put("knight", citizen(knight));
        Watch[] after = {null};
        t.onEachTick(() -> {
            if (after[0] == null) PatrolTestKit.keepAwake(knight);
            if (t.getTick() % 10 != 0) return;
            if (after[0] != null) { after[0].tick(t); return; }
            w.tick(t);
            if (w.together >= 1) {
                PatrolTestKit.unassign(b, knight);
                after[0] = new Watch(b);
                after[0].members.put("drekki", k::d);
            }
        });
        t.succeedWhen(() -> {
            t.assertTrue(after[0] != null, "setup: drekki and knight at one point together first: " + w + " | knight " + PatrolTestKit.citizenInfo(knight));
            t.assertTrue(after[0].points >= 3 && after[0].together >= 2, "alone, the drekki reaches two more points: " + after[0] + " | " + WalkTestKit.info(k.d()));
            LOG.info("[guard patrol] {}: {}", t.testInfo.getTestName(), w + " | alone " + after[0]);
            ColonyJobTests.done(t, k);
        });
    }

    /** the colony's drekki hired at this hut (a hire needs it within 5 blocks) */
    static void hireAt(GameTestHelper t, ColonyJobTests.Colony k, BlockPos hut) {
        k.d().moveTo(hut.getX() + 2.5, hut.getY(), hut.getZ() + 0.5);
        ColonyTestKit.hire(k.p(), hut, k.d());
        t.assertTrue(ColonyJobTests.entry(t, k.d()).where == Roster.Where.WORK, "setup: hired there (" + ColonyTestKit.why(k.p(), hut, k.d()) + ")");
    }

    /** a second guard drekki at this hut, with an owner of its own, an officer of the colony */
    static DrekkiEntity second(GameTestHelper t, ColonyJobTests.Colony k, BlockPos hut, String owner) {
        net.minecraft.server.level.ServerPlayer p = ColonyJobTests.player(t, owner);
        ColonyTestKit.officer(k.c(), p);
        DrekkiEntity d = ColonyJobTests.mature(t, p, Astral.LUNAR, TOWER.offset(2, 0, 1));
        ColonyTestKit.hire(p, hut, d);
        t.assertTrue(ColonyJobTests.entry(t, d).where == Roster.Where.WORK, "setup: the second drekki is a guard there too (" + ColonyTestKit.why(p, hut, d) + ")");
        return d;
    }
}
