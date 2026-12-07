package dev.frosthaven.ranchercompanion.compat.minecolonies.stable;

import com.minecolonies.api.colony.IColony;
import com.minecolonies.core.colony.buildings.AbstractBuildingStructureBuilder;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;

/**
 * A builder working on a Drekki Stable that cannot reach its work spot. MineColonies picks the spot to stand on by
 * "solid below, air above" without asking whether it can walk there; on a stable that is often the top of a two-high
 * wall or a roof edge, and the builder then jumps under it for good (levels 2 and up, measured 2026-12-07: the east wall
 * top and the west eave, its work spot on the level 1 planks, the builder jumping right under it). Once a second: a
 * stable's builder placing blocks (BUILDING_STEP, no open requests) that has stood within 1.5 blocks of one place for
 * 10 s of game time, not on its work spot, is moved onto that spot (one log line with the level).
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
                    if (!"BUILDING_STEP".equals(String.valueOf(cd.getJob().getWorkerAI().getState())) || !hut.getOpenRequests(cd.getId()).isEmpty()) continue;
                    StableCompat.LOG.info("[drekki stable] {}'s builder stood at {} for {} s (stable level {} to {}), its work spot {} out of reach: moved there",
                        c.getName(), e.blockPosition().toShortString(), (now - s.since) / 20, b.getBuildingLevel(), b.getBuildingLevel() + 1, workFrom.toShortString());
                    e.teleportTo(workFrom.getX() + 0.5, workFrom.getY(), workFrom.getZ() + 0.5);
                    SEEN.put(e.getUUID(), new Seen(workFrom, now));
                }
            }
        } catch (ReflectiveOperationException | RuntimeException | LinkageError ex) {
            broken = true;
            StableCompat.LOG.warn("[drekki stable] builder unstick off: {}", ex.toString());
        }
    }

    /** on its work spot: the same column within a block, the same height */
    static boolean atSpot(BlockPos at, BlockPos spot) { return Math.abs(at.getX() - spot.getX()) <= 1 && Math.abs(at.getZ() - spot.getZ()) <= 1 && at.getY() == spot.getY(); }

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
