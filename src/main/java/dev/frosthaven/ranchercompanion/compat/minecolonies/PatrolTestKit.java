package dev.frosthaven.ranchercompanion.compat.minecolonies;

import com.minecolonies.api.blocks.ModBlocks;
import com.minecolonies.api.colony.ICitizenData;
import com.minecolonies.api.colony.IColony;
import com.minecolonies.api.colony.buildings.IBuilding;
import com.minecolonies.api.colony.buildings.IGuardBuilding;
import com.minecolonies.api.colony.buildings.modules.IAssignsJob;
import com.minecolonies.api.colony.jobs.ModJobs;
import com.minecolonies.core.colony.buildings.AbstractBuildingGuards;
import com.minecolonies.core.colony.buildings.modules.BuildingModules;
import com.minecolonies.core.colony.buildings.modules.settings.GuardPatrolModeSetting;
import com.minecolonies.core.colony.buildings.modules.settings.GuardTaskSetting;
import dev.frosthaven.ranchercompanion.entity.DrekkiEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;

/** GameTest helpers for guard patrols with citizen guards (test/GuardPatrolTests); MineColonies types stay out of the
 *  test's signatures (Object), as in ColonyTestKit */
public final class PatrolTestKit {
    private PatrolTestKit() {}

    public static Object barracksTower(ServerLevel l, Object colony, BlockPos pos, int level) {
        return ColonyTestKit.hut(l, (IColony) colony, pos, ModBlocks.blockHutBarracksTower, level);
    }

    /** the hut's task: patrol, automatic points */
    public static void automatic(Object building) {
        var s = ((IBuilding) building).getModule(BuildingModules.GUARD_SETTINGS);
        s.getSetting(AbstractBuildingGuards.GUARD_TASK).set(GuardTaskSetting.PATROL);
        s.getSetting(AbstractBuildingGuards.PATROL_MODE).set(GuardPatrolModeSetting.AUTO);
    }

    /** a knight citizen of this hut with a wooden sword, fed, spawned here; returns its citizen data */
    public static Object knight(ServerLevel l, Object colony, Object building, BlockPos at) {
        IColony c = (IColony) colony;
        ICitizenData data = c.getCitizenManager().createAndRegisterCivilianData();
        for (IAssignsJob m : ((IBuilding) building).getModulesByType(IAssignsJob.class))
            if (m.getJobEntry() == ModJobs.knight.get()) { m.assignCitizen(data); break; }
        data.getInventory().insertItem(0, new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.WOODEN_SWORD), false);
        data.setSaturation(ICitizenData.MAX_SATURATION);
        c.getCitizenManager().spawnOrCreateCitizen(data, l, at);
        return data;
    }

    /** the citizen taken off the hut (no longer one of its guards) */
    public static void unassign(Object building, Object citizen) {
        for (IAssignsJob m : ((IBuilding) building).getModulesByType(IAssignsJob.class)) m.removeCitizen((ICitizenData) citizen);
    }

    /** a citizen guard dozing on duty (AbstractEntityAIGuard.shouldSleep, up to 3000 ticks) wakes at its next sleep tick,
     *  and it is kept fed */
    public static void keepAwake(Object citizen) {
        var data = (ICitizenData) citizen;
        data.setSaturation(ICitizenData.MAX_SATURATION);
        var ai = data.getJob() == null ? null : data.getJob().getWorkerAI();
        if (ai == null || ai.getState() != com.minecolonies.api.entity.ai.statemachine.states.AIWorkerState.GUARD_SLEEP) return;
        try {
            var f = com.minecolonies.core.entity.ai.workers.guard.AbstractEntityAIGuard.class.getDeclaredField("sleepTimer");
            f.setAccessible(true);
            f.setInt(ai, 0);
        } catch (ReflectiveOperationException ex) { throw new IllegalStateException("MineColonies' guard sleepTimer: " + ex, ex); }
    }

    /** the hut's shared patrol point, read as its guards read it */
    public static BlockPos shared(Object building) {
        IBuilding b = (IBuilding) building;
        return GuardPatrol.read((IGuardBuilding) b, b.getPosition());
    }

    /** the drekki's patrol goal now, or null */
    public static BlockPos goal(DrekkiEntity d) { var s = ColonyGuards.STATES.get(d.drekkiId()); return s == null ? null : s.goal; }

    /** count drekki moves of shared points (on) or stop counting (off); the map by hut position */
    public static java.util.Map<BlockPos, Integer> countMoves(boolean on) {
        if (on && GuardPatrol.MOVES_FOR_TESTS == null) GuardPatrol.MOVES_FOR_TESTS = new java.util.concurrent.ConcurrentHashMap<>();
        return GuardPatrol.MOVES_FOR_TESTS;
    }

    /** the citizen's work state, for a failure message */
    public static String citizenInfo(Object citizen) {
        var data = (ICitizenData) citizen;
        var e = data.getEntity().orElse(null);
        var ai = data.getJob() == null ? null : data.getJob().getWorkerAI();
        return (e == null ? "no entity" : "at " + e.blockPosition().toShortString()) + " job " + (ai == null ? "none" : ai.getState()) + " " + ColonyTestKit.aiState(citizen);
    }
}
