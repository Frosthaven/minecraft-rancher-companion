package dev.frosthaven.ranchercompanion.compat.minecolonies;

import com.minecolonies.core.entity.pathfinding.PathfindingUtils;
import com.minecolonies.core.entity.pathfinding.navigation.MinecoloniesAdvancedPathNavigate;
import com.minecolonies.core.entity.pathfinding.pathjobs.PathJobMoveToLocation;
import dev.frosthaven.ranchercompanion.entity.DrekkiEntity;
import dev.frosthaven.ranchercompanion.entity.JobWalker;
import net.minecraft.core.BlockPos;

/**
 * How a drekki at a colony job walks (spec, Employed drekki walking): MineColonies' own path finder and movement, as its
 * citizens walk (MineColonies' raiders use the same class, so it takes any mob). It plans through doors, fence gates and
 * ladders and knows its hut blocks; the drekki opens the doors and gates on its path and shuts them behind it (JobWalker's
 * Doors, inside its colony's land). MineColonies' stuck handler runs only while the drekki is not settled where its job
 * wants it (DrekkiStuckHandler); ColonyWalk's steps and the drekki's own net do the rest. Off the job the drekki walks with its own navigation again.
 */
public final class ColonyNavigation extends MinecoloniesAdvancedPathNavigate implements JobWalker.JobNav {
    private final JobWalker.Doors doors = new JobWalker.Doors();

    ColonyNavigation(DrekkiEntity d) {
        super(d, d.level());
        var o = getPathingOptions();
        o.setEnterDoors(true);
        o.setEnterGates(true);
        o.setCanOpenDoors(true);
        o.setCanUseRails(false);  /* never along a rail or track (a passing train or cart pushes it about) */
        o.setCanSwim(true);
        setStuckHandler(new DrekkiStuckHandler());  /* 0.11.7: MineColonies' own handler sent a drekki standing at its post off on 20-40 block walks */
    }

    /** the search range of a plan: MineColonies' citizens' own (BASE_PATHFINDING_RANGE). Its walkTo takes the mob's follow
     *  range instead, 16 for a drekki: plans of more than 16 blocks came back short (the haven scene, 2026-12-09) */
    static final int RANGE = 100;

    /** plans a walk there (MineColonies' path job, made off the server thread) */
    Object plan(BlockPos to, double speed) {
        return setPathJob(new PathJobMoveToLocation(mob.level(), PathfindingUtils.prepareStart(mob), to, RANGE, mob), to, speed, false);
    }

    /** set by ColonyWalk: the drekki is where its job wants it (THERE, NEAREST) or waits for a pet; cleared when it plans
     *  a walk */
    boolean settled;

    /**
     * MineColonies' stuck handler, but never for a settled drekki (0.11.7). On 0.11.6 the handler ran on a drekki standing
     * where its job wants it (our plans set no safe destination, so its "near the goal" reset never applied, and a finished
     * plan counted as stuck): within seconds its "move away" step sent the drekki 20 to 40 blocks in a direction that turns
     * each time (her guard at its tower, 2026-12-11: 222 block changes in 5 minutes against 12 on 0.11.5). While a drekki
     * walks, or stands with no way (No path), the handler works as on 0.11.6: her courier's rounds need its steps (without
     * them 12 stuck-net moves in 147 rounds, 0 with them). A settled drekki gets a fresh handler (its stuck level starts over).
     */
    final class DrekkiStuckHandler implements com.minecolonies.api.entity.pathfinding.IStuckHandler<MinecoloniesAdvancedPathNavigate> {
        private com.minecolonies.core.entity.pathfinding.navigation.PathingStuckHandler<MinecoloniesAdvancedPathNavigate> steps =
            com.minecolonies.core.entity.pathfinding.navigation.PathingStuckHandler.createStuckHandler();
        private boolean used;

        @Override
        public void checkStuck(MinecoloniesAdvancedPathNavigate nav) {
            if (settled) {
                if (used) { steps = com.minecolonies.core.entity.pathfinding.navigation.PathingStuckHandler.createStuckHandler(); used = false; }
                return;
            }
            used = true;
            steps.checkStuck(nav);
        }

        @Override
        public void resetGlobalStuckTimers() { steps.resetGlobalStuckTimers(); }

        @Override
        public int getStuckLevel() { return settled ? 0 : steps.getStuckLevel(); }
    }

    @Override
    public void tick() {
        super.tick();
        if (mob instanceof DrekkiEntity d) doors.tick(d, getPath());
    }

    @Override
    public void closeDoors() { if (mob instanceof DrekkiEntity d) doors.closeAll(d); }

    @Override
    public boolean holdsDoors() { return doors.holds(); }

    @Override
    public void openForTest(BlockPos p) { if (mob instanceof DrekkiEntity d) doors.open(d, p); }
}
