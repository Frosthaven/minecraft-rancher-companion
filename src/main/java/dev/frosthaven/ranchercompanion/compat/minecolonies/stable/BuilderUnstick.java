package dev.frosthaven.ranchercompanion.compat.minecolonies.stable;

import com.minecolonies.api.colony.IColony;
import com.minecolonies.core.colony.buildings.AbstractBuildingStructureBuilder;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;

/**
 * A builder working on a Drekki Stable that cannot reach its work spot. MineColonies 1.1.1368 sets the spot to stand on
 * (workFrom) to the end node of a move-close path search (EntityAIStructureBuilder: gotoPath's target); on a stable that
 * end node was often the top of the level 1 plank wall or a roof edge that the walk itself then never got onto, and the
 * builder jumped under it for good (levels 2 and up, measured 2026-12-07: the east wall top and the west eave, the
 * builder bouncing right under the spot). Once a second: a stable's builder placing blocks (BUILDING_STEP, no open
 * requests the whole time) that has neither moved 1.5 blocks nor advanced its work order's progress for 10 s of game
 * time (no block placed, however near its spot) is moved onto the spot when its hitbox fits there with ground under it, else onto the
 * nearest such spot within 2 (one log line with the level, the distances and where it went).
 * Reaches MineColonies' worker AI field "workFrom" by reflection; any change there turns this off with one log line.
 */
final class BuilderUnstick {
    private BuilderUnstick() {}

    /** where the builder stood and where its work order's progress was, since when */
    record Seen(BlockPos at, BlockPos progress, long since) {}
    private static final Map<UUID, Seen> SEEN = new HashMap<>();
    private static boolean broken;
    /** game ticks (20 a second on a normal server; the same at any tick rate) */
    static final long STUCK_TICKS = 200;

    /**
     * Stalled: it has not moved (1.5 blocks) and its work order's progress spot has not changed for STUCK_TICKS: no block
     * placed in that time, however near its spot it stands (a builder working from 2 to 4 blocks away moves the progress
     * on, so it never counts). Returns the record to keep (a new one when it moved or placed).
     */
    static Seen seen(Seen s, BlockPos at, BlockPos progress, long now) {
        if (s == null || s.at.distSqr(at) > 2.25 || !java.util.Objects.equals(s.progress, progress)) return new Seen(at, progress, now);
        return s;
    }

    static boolean stalled(Seen s, long now) { return now - s.since >= STUCK_TICKS; }

    /** every builder of this stable's colony whose work order is this stable */
    static void tick(StableBuilding b) {
        if (broken) return;
        IColony c = b.getColony();
        long now = c.getWorld().getGameTime();
        try {
            for (var building : c.getServerBuildingManager().getBuildings().values()) {
                if (!(building instanceof AbstractBuildingStructureBuilder hut) || !hut.hasWorkOrder() || hut.getWorkOrder() == null
                    || !b.getPosition().equals(hut.getWorkOrder().getLocation())) continue;
                BlockPos progress = hut.getProgress() == null ? null : hut.getProgress().getA();
                for (var cd : hut.getAllAssignedCitizen()) {
                    Entity e = cd.getEntity().orElse(null);
                    if (e == null || cd.getJob() == null || cd.getJob().getWorkerAI() == null) continue;
                    BlockPos workFrom = workFrom(cd.getJob().getWorkerAI());
                    if (!stateKnown()) return;
                    /* the whole 10 s in BUILDING_STEP with nothing asked of the colony: any other state (fetching a tool,
                       dumping at its hut, eating, sleeping, waiting) starts the count again */
                    boolean step = BUILDING_STEP.equals(String.valueOf(cd.getJob().getWorkerAI().getState())) && hut.getOpenRequests(cd.getId()).isEmpty()
                        && atWork(e);  /* a sick, eating or sleeping citizen keeps its job's state but walks off: not stuck */
                    Seen s = step ? seen(SEEN.get(e.getUUID()), e.blockPosition(), progress, now) : new Seen(e.blockPosition(), progress, now);
                    SEEN.put(e.getUUID(), s);
                    if (workFrom == null || !stalled(s, now) || e.blockPosition().equals(workFrom)) continue;
                    BlockPos to = clear(e, workFrom);
                    BlockPos at = e.blockPosition();
                    int dx = at.getX() - workFrom.getX(), dz = at.getZ() - workFrom.getZ();
                    if (to == null) {
                        StableCompat.LOG.info("[drekki stable] {}'s builder stalled at {}, its work spot {} ({} across, {} up): no clear spot there, left", c.getName(),
                            at.toShortString(), workFrom.toShortString(), String.format("%.1f", Math.sqrt(dx * dx + dz * dz)), workFrom.getY() - at.getY());
                        SEEN.put(e.getUUID(), new Seen(at, progress, now));
                        continue;
                    }
                    String ord = order(b, hut.getWorkOrder().getTargetLevel());
                    Moves m = MOVES.get(e.getUUID());
                    if (m == null || !m.order.equals(ord) || !m.stable.equals(b.getPosition())) { flush(c.getName(), m); MOVES.put(e.getUUID(), m = new Moves(b.getPosition(), ord)); }
                    m.count++;
                    /* the first move of a work order at INFO, the rest at DEBUG and counted (one line when the order ends) */
                    (m.count == 1 ? LOG_INFO : LOG_DEBUG).log("[drekki stable] {}'s builder stalled at {} for {} s, no block placed (stable {}, progress {}), its work spot {} ({} across, {} up): moved to {}",
                        c.getName(), at.toShortString(), (now - s.since) / 20, order(b, hut.getWorkOrder().getTargetLevel()), progress == null ? "-" : progress.toShortString(),
                        workFrom.toShortString(), String.format("%.1f", Math.sqrt(dx * dx + dz * dz)), workFrom.getY() - at.getY(), to.toShortString());
                    e.teleportTo(to.getX() + 0.5, to.getY(), to.getZ() + 0.5);
                    SEEN.put(e.getUUID(), new Seen(to, progress, now));
                }
            }
            /* a work order of this stable that ended (the level reached, or removed): its moves counted in one line */
            MOVES.entrySet().removeIf(en -> en.getValue().stable.equals(b.getPosition()) && !ordered(c, b, en.getValue().order) && flush(c.getName(), en.getValue()));
        } catch (ReflectiveOperationException | RuntimeException | LinkageError ex) {
            broken = true;
            StableCompat.LOG.warn("[drekki stable] builder unstick off: {}", ex.toString());
        }
    }

    /** a builder's moves during one work order */
    static final class Moves {
        final BlockPos stable; final String order; int count;
        Moves(BlockPos stable, String order) { this.stable = stable; this.order = order; }
    }
    static final java.util.Map<java.util.UUID, Moves> MOVES = new java.util.HashMap<>();
    private interface Line { void log(String f, Object... a); }
    private static final Line LOG_INFO = StableCompat.LOG::info, LOG_DEBUG = StableCompat.LOG::debug;

    /** the moves' count line (from the second move on); true */
    static boolean flush(String colony, Moves m) {
        if (m != null && m.count > 1) StableCompat.LOG.info("[drekki stable] {}'s builder was moved {} times for stable {} at {}", colony, m.count, m.order, m.stable.toShortString());
        return true;
    }

    /** some builder of the colony still has this stable's work order with this description */
    static boolean ordered(IColony c, StableBuilding b, String ord) {
        for (var building : c.getServerBuildingManager().getBuildings().values())
            if (building instanceof AbstractBuildingStructureBuilder hut && hut.hasWorkOrder() && hut.getWorkOrder() != null
                && b.getPosition().equals(hut.getWorkOrder().getLocation()) && ord.equals(order(b, hut.getWorkOrder().getTargetLevel()))) return true;
        return false;
    }

    /** the citizen's own AI is at its job (not sick, eating, sleeping, fleeing or idle) */
    static boolean atWork(Entity e) {
        if (!(e instanceof com.minecolonies.core.entity.citizen.EntityCitizen ec) || ec.getCitizenAI() == null) return true;
        String st = String.valueOf(ec.getCitizenAI().getState());
        return st.equals("WORK") || st.equals("WORKING");
    }

    /** "level 1 to 2", or "removal" for a deconstruction (target level 0) */
    static String order(StableBuilding b, int target) {
        return target == 0 ? "removal" : "level " + b.getBuildingLevel() + " to " + target;
    }

    static final String BUILDING_STEP = "BUILDING_STEP";
    private static Boolean known;

    /** MineColonies still has the BUILDING_STEP state (else this is off, with one log line) */
    static boolean stateKnown() {
        if (known == null) {
            known = java.util.Arrays.stream(com.minecolonies.api.entity.ai.statemachine.states.AIWorkerState.values()).anyMatch(v -> v.name().equals(BUILDING_STEP));
            if (!known) StableCompat.LOG.warn("[drekki stable] builder unstick off: MineColonies has no {} state", BUILDING_STEP);
        }
        return known;
    }

    /** the spot, when the entity's hitbox fits there with ground under it, else the nearest such spot within 2, or null */
    static BlockPos clear(Entity e, BlockPos spot) {
        var l = e.level();
        BlockPos best = null;
        double bestD = Double.MAX_VALUE;
        for (BlockPos q : BlockPos.betweenClosed(spot.offset(-2, -1, -2), spot.offset(2, 1, 2))) {
            if (!l.getBlockState(q.below()).isFaceSturdy(l, q.below(), net.minecraft.core.Direction.UP)) continue;
            if (!l.noCollision(e, e.getDimensions(e.getPose()).makeBoundingBox(net.minecraft.world.phys.Vec3.atBottomCenterOf(q)))) continue;
            double dd = q.distSqr(spot);
            if (dd < bestD) { bestD = dd; best = q.immutable(); }
        }
        return best;
    }

    /** MineColonies' worker AI keeps the spot it walks to in "workFrom" */
    static BlockPos workFrom(Object ai) throws ReflectiveOperationException {
        for (Class<?> k = ai.getClass(); k != null && k != Object.class; k = k.getSuperclass()) {
            try {
                var f = k.getDeclaredField("workFrom");
                f.setAccessible(true);
                return (BlockPos) f.get(ai);
            } catch (NoSuchFieldException ignored) {}
        }
        throw new NoSuchFieldException("workFrom");
    }
}
