package dev.frosthaven.ranchercompanion.compat.minecolonies;

import com.ldtteam.structurize.api.RotationMirror;
import com.ldtteam.structurize.blueprints.v1.Blueprint;
import com.ldtteam.structurize.operations.PlaceStructureOperation;
import com.ldtteam.structurize.placement.StructurePlacer;
import com.ldtteam.structurize.storage.StructurePacks;
import com.minecolonies.api.colony.buildings.IBuilding;
import com.minecolonies.api.colony.buildings.IGuardBuilding;
import com.minecolonies.api.util.CreativeBuildingStructureHandler;
import com.minecolonies.core.colony.buildings.AbstractBuildingGuards;
import com.minecolonies.core.colony.buildings.modules.BuildingModules;
import com.minecolonies.core.colony.buildings.modules.settings.GuardPatrolModeSetting;
import com.minecolonies.core.colony.buildings.modules.settings.GuardTaskSetting;
import dev.frosthaven.ranchercompanion.entity.DrekkiEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;

/** GameTest helpers for employed drekki walking (spec, Employed drekki walking, the stuck net and Recall). Buildings
 *  are Object in the signatures, as in ColonyTestKit */
public final class WalkTestKit {
    private WalkTestKit() {}

    /** the guard hut's task: guard this spot */
    public static void guardAt(Object building, BlockPos spot) {
        IBuilding b = (IBuilding) building;
        b.getModule(BuildingModules.GUARD_SETTINGS).getSetting(AbstractBuildingGuards.GUARD_TASK).set(GuardTaskSetting.GUARD);
        ((IGuardBuilding) b).setGuardPos(spot);
    }

    /** the guard hut's task: patrol these points by hand, in order */
    public static void patrol(Object building, BlockPos... points) {
        IBuilding b = (IBuilding) building;
        var s = b.getModule(BuildingModules.GUARD_SETTINGS);
        s.getSetting(AbstractBuildingGuards.GUARD_TASK).set(GuardTaskSetting.PATROL);
        s.getSetting(AbstractBuildingGuards.PATROL_MODE).set(GuardPatrolModeSetting.MANUAL);
        IGuardBuilding g = (IGuardBuilding) b;
        g.resetPatrolTargets();
        for (BlockPos p : points) g.addPatrolTarget(p);
    }

    /** builds a MineColonies blueprint at the hut through Structurize's placer, the hut block kept (null when done) */
    public static String build(Object building, String pack, String path) {
        IBuilding b = (IBuilding) building;
        ServerLevel l = (ServerLevel) b.getColony().getWorld();
        Blueprint bp = StructurePacks.getBlueprint(pack, path, l.registryAccess());
        if (bp == null) return "no blueprint " + pack + " " + path;
        var hut = l.getBlockState(b.getPosition());
        var handler = new CreativeBuildingStructureHandler(l, b.getPosition(), bp, RotationMirror.NONE, true);
        var op = new PlaceStructureOperation(new StructurePlacer(handler), null);
        int steps = 0;
        while (!op.apply(l)) if (++steps > 100_000) return "the placer did not finish";
        if (!l.getBlockState(b.getPosition()).is(hut.getBlock())) return "the hut block was replaced by " + l.getBlockState(b.getPosition());
        b.setStructurePack(pack);
        b.setBlueprintPath(path);
        BlockPos lo = b.getPosition().subtract(bp.getPrimaryBlockOffset());
        b.setCorners(lo, lo.offset(bp.getSizeX() - 1, bp.getSizeY() - 1, bp.getSizeZ() - 1));
        return null;
    }

    /** a free spot for this drekki within 3 blocks of the block (the placement rule), or the block itself */
    public static BlockPos free(DrekkiEntity d, BlockPos near) { BlockPos p = new dev.frosthaven.ranchercompanion.ranch.Ground(d.level()).place(near, d.stage()); return p == null ? near : p; }

    /** the Drekki tab's Recall as the server gets it: through the packet's codec and the server's handler (the
     *  player must stand within 12 blocks of the hut, as the handler checks) */
    public static void recall(net.minecraft.server.level.ServerPlayer p, BlockPos hut, java.util.UUID id) {
        var buf = new net.minecraft.network.RegistryFriendlyByteBuf(io.netty.buffer.Unpooled.buffer(), p.registryAccess());
        var sent = new dev.frosthaven.ranchercompanion.net.ColonyAct(hut, dev.frosthaven.ranchercompanion.net.ColonyAct.RECALL, 0, id);
        dev.frosthaven.ranchercompanion.net.ColonyAct.CODEC.encode(buf, sent);
        var got = dev.frosthaven.ranchercompanion.net.ColonyAct.CODEC.decode(buf);
        dev.frosthaven.ranchercompanion.net.DrekkiNet.handleColonyAct(p, got);  /* the registered handler's own check and call */
    }

    /** every doze roll of every guard dozes, its next roll at its next work second (off: random again, or none in tests) */
    public static void alwaysDoze(DrekkiEntity d, boolean on) {
        ColonyGuards.alwaysDoze = on;
        if (on) ColonyGuards.state(d.drekkiId()).nextDoze = 20;
    }

    /** awake now, its doze over (a doze the scene did not ask for) */
    public static void wake(DrekkiEntity d) {
        if (d == null) return;
        d.setSleepingLoop(false);
        ColonyGuards.state(d.drekkiId()).sleepUntil = 0;
    }

    /** dozing on duty for this many ticks (its guard state, as its doze sets it) */
    public static void doze(DrekkiEntity d, int ticks) {
        d.getNavigation().stop();
        d.setSleepingLoop(true);
        ColonyGuards.state(d.drekkiId()).sleepUntil = d.level().getGameTime() + ticks;
    }

    /** the tab's status for it, as the hut's view sends it */
    public static String tabStatus(DrekkiEntity d) { return ColonyWalk.noPath(d.drekkiId()) ? "colony.status.no_path" : ColonyJobs.STATUS.get(d.drekkiId()); }

    /** the stuck net's last move ("<id> hut" or "<id> target"), cleared */
    public static String takeNet() { String s = ColonyWalk.lastNet; ColonyWalk.lastNet = ""; return s; }

    public static int netSeconds() { return ColonyWalk.NET_SECONDS; }

    /** walk steps that went the JobWalker way since the last call, with the navigation they had ("" when none) */
    public static String takeFallback() {
        String s = ColonyWalk.FALLBACK == 0 ? "" : ColonyWalk.FALLBACK + " (" + ColonyWalk.fallbackWhy + ")";
        ColonyWalk.FALLBACK = 0;
        return s;
    }

    /** set-downs off a perch since the last call */
    public static int takeBudges() { int n = ColonyWalk.BUDGES; ColonyWalk.BUDGES = 0; return n; }

    /** it walks with MineColonies' navigation (ColonyNavigation, a MinecoloniesAdvancedPathNavigate) */
    public static boolean minecoloniesNav(DrekkiEntity d) { return d.getNavigation() instanceof ColonyNavigation; }

    /** its request is still with the drekki couriers' services (not handed to the colony's others) */
    public static boolean withDrekki(Object building, Object token) {
        for (var r : ((IBuilding) building).getResolvers())
            if (r instanceof dev.frosthaven.ranchercompanion.compat.minecolonies.couriers.DrekkiCourierResolver<?> c && c.queue.contains(token)) return true;
        return dev.frosthaven.ranchercompanion.compat.minecolonies.couriers.CourierWork.holds(token);
    }

    /** where it is and what its walk says, for a failing test's line */
    public static String info(DrekkiEntity d) {
        var nav = d.getNavigation();
        var path = nav.getPath();
        String p = path == null ? "no path" : "path to " + (path.getTarget() == null ? "?" : path.getTarget().toShortString()) + " reach " + path.canReach()
            + " end " + (path.getEndNode() == null ? "?" : path.getEndNode().asBlockPos().toShortString()) + " node " + path.getNextNodeIndex() + "/" + path.getNodeCount();
        return "at " + d.blockPosition().toShortString() + ", " + p + ", status " + ColonyJobs.STATUS.get(d.drekkiId());
    }

    // ---- review 4: the walk's own answers, for tests ----

    /** one step of the job walk toward a spot (THERE, WALKING, NEAREST, NO_PATH) */
    public static String go(DrekkiEntity d, BlockPos to, int reach, int slack) { return ColonyWalk.go(d, to, reach, 1.0, slack).name(); }

    /** as if it had stood on its spot, asked to walk, for longer than the net waits */
    public static void stuckLong(DrekkiEntity d) {
        var t = ColonyWalk.track(d);
        long now = d.level().getGameTime();
        t.asked = true; t.anchor = d.position(); t.since = now - ColonyWalk.NET_SECONDS * 20L - 1; t.last = now - 1;
    }

    /** the stuck net's check for this drekki at its hut, as its job's second runs it */
    public static void net(DrekkiEntity d, Object hut) {
        IBuilding b = (IBuilding) hut;
        var e = dev.frosthaven.ranchercompanion.ranch.Ranch.roster(d.getServer()).get(d.drekkiId());
        ColonyWalk.check(d, e, b.getColony(), b);
    }

    /** the net gave up on this far target just now */
    public static void gaveUp(DrekkiEntity d, BlockPos to) { var t = ColonyWalk.track(d); t.gaveUp = to; t.gaveUpUntil = d.level().getGameTime() + ColonyWalk.GIVE_UP_TICKS; }

    /** the courier's current task's target, or null */
    public static BlockPos courierTarget(DrekkiEntity d) { return dev.frosthaven.ranchercompanion.compat.minecolonies.couriers.CourierWork.target(d.drekkiId()); }
}
