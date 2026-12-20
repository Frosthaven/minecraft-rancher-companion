package dev.frosthaven.ranchercompanion.compat.minecolonies;

import com.minecolonies.api.colony.buildings.IBuilding;
import com.minecolonies.api.colony.buildings.IGuardBuilding;
import com.minecolonies.core.colony.buildings.AbstractBuildingGuards;
import com.minecolonies.core.colony.buildings.modules.BuildingModules;
import com.minecolonies.core.colony.buildings.workerbuildings.BuildingMiner;
import dev.frosthaven.ranchercompanion.entity.DrekkiEntity;
import dev.frosthaven.ranchercompanion.ranch.Roster.Entry;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.levelgen.Heightmap;

/**
 * A guard drekki patrols as a MineColonies citizen guard of its hut does (MineColonies 1.1.1368, spec "Guard drekki
 * patrol with their hut"; a player's report, 2026-12-20: a barracks tower's citizens patrolled together, its drekki
 * walked alone).
 * <ul>
 * <li>A hut whose {@code requiresManualTarget()} is false (a barracks tower always; a guard tower with manual points)
 *     gives all its guards one point, {@code getNextPatrolTarget(false)}, which only reads it once it is set. A guard
 *     there reports {@code arrivedAtPatrolPoint}: the first arrival sets the hut's timer to 1, all its citizens arrived
 *     or the timer run out (one colony tick, 500 game ticks) calls {@code startPatrolNext}: the next point
 *     ({@code getNextPatrolTarget(true)}: the next manual point, else a random spot 20 to 40 from the last or a random
 *     building of level 1+, the hut past the patrol range) and the timer at 5 colony ticks, after which it moves on anyway.
 *     That bookkeeping counts only citizens and runs only while the hut has one: a drekki's arrival in a hut with
 *     citizens sets the timer to 1 (setPatrolTimer, as a first citizen arrival); a hut with no citizen gets the same
 *     bookkeeping here (Group), with its drekki as the members.</li>
 * <li>A guard tower on automatic patrol has no shared point: each guard walks to a random spot within 20 blocks of
 *     itself and after each such walk, 2 times in 5, to a random building of the colony.</li>
 * <li>The mine patrol: each guard on its own, to a random finished node of the mine's current level (the mine's hut while
 *     it has none).</li>
 * </ul>
 * Kept from before (Pom Pom, 2026-11-28): no point past the patrol range, off the colony's land, in water or in
 * unloaded ground; a shared point like that counts as reached where the drekki stands.
 */
final class GuardPatrol {
    private GuardPatrol() {}

    /** MineColonies' colony tick (Colony.worldTickSlow) and the timer startPatrolNext sets, in colony ticks */
    static final int COLONY_TICK = 500, NEXT_TIMER = 5, NEAR = 20;

    /** a hut with no citizen guard: MineColonies' arrivedAtPatrol and patrolTimer for its drekki */
    static final class Group {
        final Set<UUID> arrived = new HashSet<>();
        int timer;
        long lastTick = -1;
    }
    private static final Map<IBuilding, Group> GROUPS = new java.util.WeakHashMap<>();

    static void clear() { GROUPS.clear(); }

    /** tests: how often drekki moved each hut's shared point (by hut position); null: not counted */
    static volatile Map<BlockPos, Integer> MOVES_FOR_TESTS;

    /** the hut gives its guards one shared point */
    static boolean shared(IGuardBuilding g) { return g != null && !g.requiresManualTarget(); }

    /** once a second on the patrol task */
    static void patrol(DrekkiEntity d, Entry e, ColonyGuards.State s, IGuardBuilding g, IBuilding b, ServerLevel l) {
        if (!shared(g)) { alone(d, s, g, b, l); return; }
        boolean citizens = !b.getAllAssignedCitizen().isEmpty();
        BlockPos hut = b.getPosition();
        if (!s.started) { s.started = true; g.setTempNextPatrolPoint(hut); }  /* as a citizen guard starting work */
        long now = l.getGameTime();
        if (!citizens) tick(b, g, now);
        BlockPos p = read(g, hut);
        s.goal = p;
        boolean arrived;
        if (!l.isPositionEntityTicking(p) || !safe(g, b, l, p)) arrived = true;  /* MineColonies: unloaded is arrived; ours: unsafe too */
        else {
            var go = ColonyGuards.walk(d, p, 2, 1.0);
            arrived = go != ColonyWalk.Go.WALKING;  /* there, as near as it gets, or no way there: it waits where it is */
        }
        if (!arrived) return;
        if (citizens) { if (b instanceof AbstractBuildingGuards a) a.setPatrolTimer(1); return; }
        Group gr = GROUPS.computeIfAbsent(b, k -> new Group());
        if (gr.arrived.isEmpty()) gr.timer = 1;
        gr.arrived.add(e.id);
        int members = ColonyJobs.atHut(l.getServer(), b.getColony(), hut).size();
        if (members <= gr.arrived.size() || gr.timer <= 0) next(g, hut, gr);
    }

    /** MineColonies' onColonyTick for a hut with no citizen: the timer runs down one per colony tick */
    private static void tick(IBuilding b, IGuardBuilding g, long now) {
        Group gr = GROUPS.computeIfAbsent(b, k -> new Group());
        if (gr.lastTick < 0) gr.lastTick = now;
        if (now - gr.lastTick < COLONY_TICK) return;
        gr.lastTick = now;
        if (gr.timer > 0 && --gr.timer <= 0) next(g, b.getPosition(), gr);
    }

    /** startPatrolNext for a hut with no citizen */
    private static void next(IGuardBuilding g, BlockPos hut, Group gr) {
        if (MOVES_FOR_TESTS != null) MOVES_FOR_TESTS.merge(hut, 1, Integer::sum);
        try { g.getNextPatrolTarget(true); }
        catch (java.util.NoSuchElementException ex) { g.setTempNextPatrolPoint(hut); g.getNextPatrolTarget(true); }  /* no point yet and no citizen to start from */
        gr.timer = NEXT_TIMER;
        gr.arrived.clear();
    }

    /** the shared point, read as a citizen guard reads it */
    static BlockPos read(IGuardBuilding g, BlockPos hut) {
        BlockPos p;
        try { p = g.getNextPatrolTarget(false); }
        catch (java.util.NoSuchElementException ex) { g.setTempNextPatrolPoint(hut); p = g.getNextPatrolTarget(false); }  /* unset, no citizen to start from */
        return p == null ? hut : p;
    }

    /** within the patrol range, on the colony's land, not in water */
    static boolean safe(IGuardBuilding g, IBuilding b, ServerLevel l, BlockPos p) {
        int range = g == null ? 32 : g.getPatrolDistance();
        return p.distSqr(b.getPosition()) <= (double) range * range && b.getColony().isCoordInColony(l, p)
            && l.getFluidState(p).isEmpty() && l.getFluidState(p.below()).isEmpty();
    }

    /** a guard tower on automatic patrol: a random walk near itself, then 2 times in 5 a random building */
    static void alone(DrekkiEntity d, ColonyGuards.State s, IGuardBuilding g, IBuilding b, ServerLevel l) {
        if (s.goal == null || d.blockPosition().distSqr(s.goal) < 9) pick(d, s, g, b, l);
        var go = ColonyGuards.walk(d, s.goal, 2, 1.0);
        if (go == ColonyWalk.Go.NO_PATH || go == ColonyWalk.Go.NEAREST) pick(d, s, g, b, l);  /* a spot it cannot reach: on to the next one */
    }

    /** the next spot of a guard on its own (AbstractEntityAIGuard.patrol with requiresManualTarget) */
    static void pick(DrekkiEntity d, ColonyGuards.State s, IGuardBuilding g, IBuilding b, ServerLevel l) {
        BlockPos building = s.goal != null && s.goalRandom && d.getRandom().nextInt(5) <= 1 ? building(d, g, b, l) : null;
        s.goalRandom = building == null;
        s.goal = building != null ? building : near(d, g, b, l);
    }

    /** a random building of the colony, in patrol range and loaded ground */
    static BlockPos building(DrekkiEntity d, IGuardBuilding g, IBuilding b, ServerLevel l) {
        int range = g == null ? 32 : g.getPatrolDistance();
        var all = new java.util.ArrayList<>(b.getColony().getServerBuildingManager().getBuildings().keySet());
        java.util.Collections.shuffle(all, new java.util.Random(d.getRandom().nextLong()));
        for (BlockPos p : all) if (p.distSqr(b.getPosition()) <= (double) range * range && l.isPositionEntityTicking(p)) return p;
        return null;
    }

    /** a random spot within 20 blocks of the drekki: dry ground on the colony's land, in patrol range, loaded; else the
     *  hut. Its ground is looked for from 4 above the drekki's height down to 8 below, not from the column's top: a top
     *  is often a roof it cannot reach (MineColonies' walkToRandomPos takes a spot its path finder reaches); the column's
     *  top only where that band has no ground */
    static BlockPos near(DrekkiEntity d, IGuardBuilding g, IBuilding b, ServerLevel l) {
        int range = g == null ? 32 : g.getPatrolDistance();
        BlockPos hut = b.getPosition(), at = d.blockPosition();
        for (int i = 0; i < 24; i++) {
            BlockPos p = new BlockPos(at.getX() + d.getRandom().nextInt(NEAR * 2 + 1) - NEAR, at.getY(), at.getZ() + d.getRandom().nextInt(NEAR * 2 + 1) - NEAR);
            if (!l.isPositionEntityTicking(p) || !b.getColony().isCoordInColony(l, p)) continue;
            BlockPos spot = null;
            for (int dy = 4; dy >= -8 && spot == null; dy--) if (ColonyGuards.dryGround(l, p.above(dy))) spot = p.above(dy);
            if (spot == null) spot = l.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, p);
            if (spot.distSqr(hut) <= (double) range * range && ColonyGuards.dryGround(l, spot)) return spot;
        }
        return hut;
    }

    /** the mine patrol (AbstractEntityAIGuard.patrolMine): a random finished node of the mine's current level, the
     *  mine's hut while it has none. False when the spot is not a mine (MineColonies then sets the hut to patrol; a
     *  drekki changes no setting and patrols) */
    static boolean mine(DrekkiEntity d, ColonyGuards.State s, IGuardBuilding g, IBuilding b, ServerLevel l) {
        if (!(b.getColony().getServerBuildingManager().getBuilding(g.getMinePos()) instanceof BuildingMiner m)) return false;
        if (s.goal == null || d.blockPosition().distSqr(s.goal) < 9) {
            var level = m.getModule(BuildingModules.MINER_LEVELS).getCurrentLevel();
            BlockPos node = level == null ? null : level.getRandomCompletedNode(m);
            s.goal = node != null ? node : m.getPosition();
        }
        if (ColonyGuards.walk(d, ColonyGuards.clamp(b.getPosition(), g, s.goal), 2, 1.0) == ColonyWalk.Go.NO_PATH) s.goal = null;  /* no way there: another node next second */
        return true;
    }
}
