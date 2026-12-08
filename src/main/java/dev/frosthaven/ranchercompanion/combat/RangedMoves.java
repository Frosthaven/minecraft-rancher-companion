package dev.frosthaven.ranchercompanion.combat;

import dev.frosthaven.ranchercompanion.entity.DrekkiEntity;
import dev.frosthaven.ranchercompanion.look.Diet;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.pathfinder.Node;
import net.minecraft.world.level.pathfinder.Path;
import net.minecraft.world.level.pathfinder.PathType;
import net.minecraft.world.phys.Vec3;

/**
 * Where a ranged drekki (Cooked, Root) stands in a fight (Shane, 2026-12-07, as a MineColonies Ranger does): it walks
 * in to STAND blocks and throws from THROW; a target nearer than CLOSE makes it back off to a safe spot about BACK_TO
 * blocks from it until CLEAR; a Cooked one with its breath ready dashes in to breathe and goes back. A spot is taken
 * only with a walk to it that drops at most one block, crosses no water, lava, fire or other harm, and stays inside the
 * drekki's allowed area (mayStand). With no such spot it holds its ground and keeps attacking.
 */
public final class RangedMoves {
    private RangedMoves() {}

    /** it walks in to here, throws from up to THROW (line of sight needed) */
    public static final double STAND = 12, THROW = 14;
    /** it starts to back off under CLOSE and stops once past CLEAR; it heads for a spot BACK_TO from the target */
    public static final double CLOSE = 5, CLEAR = 9, BACK_TO = 11;
    /** a pet's spot stays this near its leader (DrekkiGoals.CATCH_UP pulls it back from 16) */
    static final double PET_REACH = 14;
    /** ticks between two searches for a spot */
    static final int BACK_REPATH = 10;
    /** the breath dash: on, from within DASH_FROM blocks, given up after DASH_TICKS, not under DASH_HEALTH of its health */
    public static boolean DASH = true;
    public static final double DASH_FROM = 8;
    public static final int DASH_TICKS = 60;
    public static final float DASH_HEALTH = 0.3f;
    /** the directions tried for a spot, in degrees off straight away from the target */
    private static final int[] TURNS = {0, 30, -30, 60, -60, 90, -90};

    public static boolean ranged(DrekkiEntity d) { Diet diet = Diet.of(d.diet()); return diet == Diet.COOKED || diet == Diet.ROOT; }

    /** may it move in a fight at all: not told to Stay, not ridden or riding, not on a seat job, not a guardian */
    static boolean mayMove(DrekkiEntity d) {
        return !d.isStaying() && !d.isVehicle() && !d.isPassenger() && d.job() == 0 || dev.frosthaven.ranchercompanion.ranch.ColonyRules.guarding(d) && !d.isPassenger();
    }

    /** a spot inside its allowed area: a checked-in drekki's pen, a colony guard's patrol range in its colony's land
     *  (ColonyRules.guardArea), a pet's PET_REACH of its leader */
    static boolean mayStand(DrekkiEntity d, BlockPos p) {
        if (d.guardian() || !mayMove(d)) return false;
        if (dev.frosthaven.ranchercompanion.ranch.ColonyRules.guarding(d)) return dev.frosthaven.ranchercompanion.ranch.ColonyRules.guardArea.test(d, p);
        if (!d.isOut()) return d.inPen(p);
        Player leader = d.leader();
        return leader != null && leader.level() == d.level() && Vec3.atBottomCenterOf(p).distanceToSqr(leader.position()) <= PET_REACH * PET_REACH;
    }

    /** a path that never drops more than one block between nodes and crosses nothing that hurts */
    static boolean safe(DrekkiEntity d, Path path) {
        if (path == null || !path.canReach() || path.getNodeCount() == 0) return false;
        int y = d.blockPosition().getY();
        for (int i = 0; i < path.getNodeCount(); i++) {
            Node n = path.getNode(i);
            if (n.y < y - 1 || harmful(n.type)) return false;
            if (!d.level().getFluidState(n.asBlockPos()).isEmpty() || !d.level().getFluidState(n.asBlockPos().below()).isEmpty()) return false;
            if (!mayStand(d, n.asBlockPos())) return false;
            y = n.y;
        }
        return true;
    }

    private static boolean harmful(PathType t) {
        return switch (t) {
            case WATER, WATER_BORDER, LAVA, DAMAGE_FIRE, DANGER_FIRE, DAMAGE_OTHER, DANGER_OTHER, DAMAGE_CAUTIOUS, POWDER_SNOW,
                 DANGER_POWDER_SNOW, TRAPDOOR, BLOCKED -> true;
            default -> false;
        };
    }

    /** a safe path to a spot about BACK_TO blocks from the target, away from it; null when there is none */
    static Path backOff(DrekkiEntity d, LivingEntity t) {
        Vec3 away = d.position().subtract(t.position()).multiply(1, 0, 1);
        if (away.lengthSqr() < 1e-4) away = Vec3.directionFromRotation(0, d.yBodyRot + 180);
        away = away.normalize();
        for (int turn : TURNS) {
            Vec3 dir = away.yRot((float) Math.toRadians(turn));
            Vec3 want = t.position().add(dir.scale(BACK_TO));
            BlockPos spot = ground(d, BlockPos.containing(want.x, d.getY(), want.z));
            if (spot == null || !mayStand(d, spot) || Vec3.atBottomCenterOf(spot).distanceTo(t.position()) < CLEAR - 1) continue;
            Path path = d.getNavigation().createPath(spot, 1);
            if (safe(d, path) && path.getEndNode() != null && path.getEndNode().asBlockPos().distSqr(spot) <= 4) return path;
        }
        return null;
    }

    /** solid ground to stand on near this column: at most one block up or down from the drekki's level */
    private static BlockPos ground(DrekkiEntity d, BlockPos at) {
        var l = d.level();
        for (int dy = 1; dy >= -1; dy--) {
            BlockPos p = at.above(dy), below = p.below();
            if (l.getBlockState(below).isFaceSturdy(l, below, net.minecraft.core.Direction.UP) && l.getBlockState(p).getCollisionShape(l, p).isEmpty()
                && l.getBlockState(p.above()).getCollisionShape(l, p.above()).isEmpty() && l.getFluidState(p).isEmpty()) return p;
        }
        return null;
    }

    /** the breath dash may start: a Cooked Mature with the breath ready, the target near, seen and reachable by a safe
     *  walk inside its area, its health not low */
    static Path dash(DrekkiEntity d, LivingEntity t, long now, long noDashUntil) {
        if (!DASH || Diet.of(d.diet()) != Diet.COOKED || now < noDashUntil || !Abilities.ready(d) || !mayMove(d)) return null;
        if (d.getHealth() < d.getMaxHealth() * DASH_HEALTH || d.distanceToSqr(t) > DASH_FROM * DASH_FROM || !d.hasLineOfSight(t)) return null;
        Path path = d.getNavigation().createPath(t, (int) Abilities.BREATH_RANGE - 1);
        return safe(d, path) ? path : null;
    }
}
