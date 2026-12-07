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
 * requests) that has stood within 1.5 blocks of one place for 10 s of game time, more than 4 blocks from its work spot
 * (MineColonies counts it arrived within 4 and places from up to 5), is moved onto the spot when its hitbox fits there
 * with ground under it, else onto the nearest such spot within 2 (one log line with the level).
 * Reaches MineColonies' worker AI field "workFrom" by reflection; any change there turns this off with one log line.
 */
final class BuilderUnstick {
    private BuilderUnstick() {}

    private record Seen(BlockPos at, long since) {}
    private static final Map<UUID, Seen> SEEN = new HashMap<>();
    private static boolean broken;
    /** game ticks (20 a second on a normal server; the same at any tick rate) */
    static final long STUCK_TICKS = 200;

    /** every builder of this stable's colony whose work order is this stable */
    static void tick(StableBuilding b) {
        if (broken) return;
        IColony c = b.getColony();
        long now = c.getWorld().getGameTime();
        try {
            for (var building : c.getServerBuildingManager().getBuildings().values()) {
                if (!(building instanceof AbstractBuildingStructureBuilder hut) || !hut.hasWorkOrder() || hut.getWorkOrder() == null
                    || !b.getPosition().equals(hut.getWorkOrder().getLocation())) continue;
                for (var cd : hut.getAllAssignedCitizen()) {
                    Entity e = cd.getEntity().orElse(null);
                    if (e == null || cd.getJob() == null || cd.getJob().getWorkerAI() == null) continue;
                    BlockPos workFrom = workFrom(cd.getJob().getWorkerAI());
                    Seen s = SEEN.get(e.getUUID());
                    if (s == null || s.at.distSqr(e.blockPosition()) > 2.25 || workFrom == null) { SEEN.put(e.getUUID(), new Seen(e.blockPosition(), now)); continue; }
                    if (now - s.since < STUCK_TICKS || atSpot(e.blockPosition(), workFrom)) continue;
                    /* only while it places blocks with nothing asked of the colony (not eating, sleeping, fetching or waiting) */
                    if (!stateKnown()) return;
                    if (!BUILDING_STEP.equals(String.valueOf(cd.getJob().getWorkerAI().getState())) || !hut.getOpenRequests(cd.getId()).isEmpty()) continue;
                    BlockPos to = clear(e, workFrom);
                    if (to == null) continue;  /* no room by its spot: it stays (the next second tries again) */
                    StableCompat.LOG.info("[drekki stable] {}'s builder stood at {} for {} s (stable level {} to {}), its work spot {} out of reach: moved there",
                        c.getName(), e.blockPosition().toShortString(), (now - s.since) / 20, b.getBuildingLevel(), b.getBuildingLevel() + 1, workFrom.toShortString());
                    e.teleportTo(to.getX() + 0.5, to.getY(), to.getZ() + 0.5);
                    SEEN.put(e.getUUID(), new Seen(to, now));
                }
            }
        } catch (ReflectiveOperationException | RuntimeException | LinkageError ex) {
            broken = true;
            StableCompat.LOG.warn("[drekki stable] builder unstick off: {}", ex.toString());
        }
    }

    /** arrived as MineColonies counts it: within 4 blocks of its work spot */
    static boolean atSpot(BlockPos at, BlockPos spot) { return at.distSqr(spot) <= 16; }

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
