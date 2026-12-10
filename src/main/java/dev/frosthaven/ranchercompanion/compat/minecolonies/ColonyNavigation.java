package dev.frosthaven.ranchercompanion.compat.minecolonies;

import com.minecolonies.core.entity.pathfinding.PathfindingUtils;
import com.minecolonies.core.entity.pathfinding.navigation.MinecoloniesAdvancedPathNavigate;
import com.minecolonies.core.entity.pathfinding.navigation.PathingStuckHandler;
import com.minecolonies.core.entity.pathfinding.pathjobs.PathJobMoveToLocation;
import dev.frosthaven.ranchercompanion.entity.DrekkiEntity;
import dev.frosthaven.ranchercompanion.entity.JobWalker;
import net.minecraft.core.BlockPos;

/**
 * How a drekki at a colony job walks (spec, Employed drekki walking): MineColonies' own path finder and movement, as its
 * citizens walk (MineColonies' raiders use the same class, so it takes any mob). It plans through doors, fence gates and
 * ladders and knows its hut blocks; the drekki opens the doors and gates on its path and shuts them behind it (JobWalker's
 * Doors, inside its colony's land). Its stuck handler never breaks or places a block and never teleports: the drekki's
 * own net does the last step (ColonyWalk). Off the job the drekki walks with its own navigation again.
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
        setStuckHandler(PathingStuckHandler.createStuckHandler());
    }

    /** the search range of a plan: MineColonies' citizens' own (BASE_PATHFINDING_RANGE). Its walkTo takes the mob's follow
     *  range instead, 16 for a drekki: plans of more than 16 blocks came back short (the haven scene, 2026-12-09) */
    static final int RANGE = 100;

    /** plans a walk there (MineColonies' path job, made off the server thread) */
    Object plan(BlockPos to, double speed) {
        return setPathJob(new PathJobMoveToLocation(mob.level(), PathfindingUtils.prepareStart(mob), to, RANGE, mob), to, speed, false);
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
