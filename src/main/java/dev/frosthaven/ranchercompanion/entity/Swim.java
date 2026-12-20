package dev.frosthaven.ranchercompanion.entity;

import dev.frosthaven.ranchercompanion.trait.Downstream;
import java.util.EnumSet;
import net.minecraft.core.BlockPos;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.player.Player;

/**
 * A drekki in water (Shane, 2026-12-20: "base drekki swim in water as fast as players"; spec "Drekki swim as fast as
 * players" and "Downstream lets it dive").
 * <p>
 * The stroke: in water the game moves a mob by its swim input alone (linear in its speed value), on land by the square
 * of it. {@link #stroke} makes water follow the square too, so every walking rule holds in water at the same share
 * (Speed rank, Miserable, a colony job's pace, Open Road's root, a goal's factor), and scales it so a drekki at a walk's
 * factor (1.0) swims as a player does: 2.235 blocks a second paddling at the surface, 1.959 under water (measured
 * 2026-12-20, SwimTests). Its follow factors then give 1.21 and 2.56 of that: a sprint-swimming owner (3.82) is kept up
 * with. Ridden, the rider's keys are the input and none of this applies.
 * <p>
 * The dive: a Downstream holder following its owner (out, Follow, not at work, not ridden) dives while the owner's
 * eyes are under water and it is in the water: the surface float yields, and {@link Dive} swims it straight to its owner
 * in three dimensions (no path: open water). The owner's eyes out of the water, a Stay, a job or a rider end it, and it
 * floats up. An order dives too (`orderSpot`, `steer`): Go here to a spot under water, a fight with a target under
 * water; working drekki never dive. The ride: a wade through shallow water strokes at a paddling player's pace at Speed
 * B, its ridden speed's share on that (Speed rank and Open Road as on land; Downstream on its swim speed).
 */
public final class Swim {
    private Swim() {}

    /** the drekki's swim input at a walk's factor and the drekki's own speed value (0.25), against which the square is
     *  taken: there the input is the game's own */
    static final double REF = 0.25;
    /** a paddling player's pace, blocks a second (SwimTests) */
    public static final double PADDLE = 2.235;
    /** the stroke's scale for a player's pace at that input: a paddling player / 0.490 (the game's mob stroke) */
    public static final double SCALE = PADDLE / 0.490;
    /** a ridden wade's scale: a paddling player / 1.990 (the game's stroke from a rider's keys at Speed B) */
    public static final double WADE = PADDLE / 1.990;

    /** the move's size in water (the game's water stroke, not a walk on it). Moved by the game: the square of its speed
     *  value, scaled. Ridden: its ridden speed against the plain one (Speed rank and Open Road as on land), scaled so a
     *  plain wade is a paddling player's pace, the same as it swims on its own */
    static float stroke(DrekkiEntity d, float amount) {
        if (!d.isInWater() || d.canStandOnFluid(d.level().getFluidState(d.blockPosition()))) return amount;
        if (d.getControllingPassenger() instanceof Player) return (float) (amount * WADE * d.getSpeed() / dev.frosthaven.ranchercompanion.look.RideMath.SPEED);
        return (float) (amount * SCALE * d.getSpeed() / REF);
    }

    /** its eyes are in water */
    static boolean under(net.minecraft.world.entity.Entity e) {
        return e.level().getFluidState(BlockPos.containing(e.getEyePosition())).is(FluidTags.WATER);
    }

    /** it may dive at all: a Downstream holder (not a ghost) in the water, not at work, not ridden */
    static boolean mayDive(DrekkiEntity d) {
        return d.isInWater() && d.job() == 0 && !d.isVehicle() && !d.isPassenger() && Downstream.holds(d);
    }

    /** the owner it dives to now, or null: out with them and following, while their eyes are under water */
    static Player diveTo(DrekkiEntity d) {
        if (!mayDive(d)) return null;
        Player p = d.leader();
        if (p == null || p.level() != d.level() || !d.isOut() || d.move() != 1 || d.held() || p.isSpectator() || !under(p)) return null;
        return fighting(d) ? null : p;  /* a fight outranks the dive: it moves by the fight's rules (orderSpot), not to its owner */
    }

    /** it fights now: a live target and a stance or order that fights (CombatGoals.fights) */
    static boolean fighting(DrekkiEntity d) {
        var t = d.getTarget();
        return t != null && t.isAlive() && dev.frosthaven.ranchercompanion.combat.CombatGoals.fights(d);
    }

    /** where an order takes it under water, or null: Go here's spot with water over it, else its fight's target with its
     *  eyes under water (an attack order or a fight it picked) */
    static net.minecraft.world.phys.Vec3 orderSpot(DrekkiEntity d) {
        if (!mayDive(d)) return null;
        GoHere.Target g = d.goHere;
        if (g != null) return g.seat() == null && g.stand() != null && d.level().getFluidState(g.stand().above()).is(FluidTags.WATER) ? net.minecraft.world.phys.Vec3.atBottomCenterOf(g.stand()) : null;
        var t = d.getTarget();
        if (!fighting(d) || !under(t) && !under(d)) return null;  /* a target on land with its head above water: the walk's way */
        if (!dev.frosthaven.ranchercompanion.combat.RangedMoves.ranged(d)) return t.position();
        /* a ranged drekki keeps its spacing in three dimensions, as its footwork does on land: in to STAND, back out to
           CLEAR when nearer than CLOSE, in to breath range while its breath is ready (the dash), still while it breathes */
        var to = d.position().subtract(t.position()).multiply(1, 0, 1);  /* level with it: the breath's cone and the ball's aim are flat */
        if (to.lengthSqr() < 1e-6) to = net.minecraft.world.phys.Vec3.directionFromRotation(0, d.yBodyRot + 180);
        double dist = to.length(), want = dev.frosthaven.ranchercompanion.combat.RangedMoves.STAND;
        if (dev.frosthaven.ranchercompanion.combat.Abilities.breathing(d)) want = dist;
        else if (dev.frosthaven.ranchercompanion.combat.RangedMoves.swimDash(d, t)) want = dev.frosthaven.ranchercompanion.combat.Abilities.BREATH_RANGE - 1;
        else if (dist >= dev.frosthaven.ranchercompanion.combat.RangedMoves.CLOSE && dist <= want) want = dist;  /* in its band: it holds */
        else if (dist < dev.frosthaven.ranchercompanion.combat.RangedMoves.CLOSE) want = dev.frosthaven.ranchercompanion.combat.RangedMoves.CLEAR;
        return t.position().add(to.scale(want / dist));
    }

    /** each server tick, after its goals and path, before its move control: an order's dive steers it to the spot in
     *  three dimensions (no path in open water), at that order's factor (Go here 1.3, a fight 1.2). Go here's and the
     *  fight's own rules still decide arriving, biting and giving up. When none, it lets go of the height it steered */
    static void steer(DrekkiEntity d) {
        var at = orderSpot(d);
        if (at == null) { if (d.orderDive) { d.orderDive = false; d.setYya(0); } return; }
        d.orderDive = true;
        double factor = d.goHere != null ? 1.3 : 1.2;
        if (Math.hypot(at.x - d.getX(), at.z - d.getZ()) > 0.3) d.getMoveControl().setWantedPosition(at.x, at.y, at.z, factor);
        else { d.getNavigation().stop(); d.getMoveControl().setWantedPosition(d.getX(), d.getY(), d.getZ(), 0); }  /* there: no drift on a stale path */
        double s = factor * d.getAttributeValue(Attributes.MOVEMENT_SPEED);
        d.setYya((float) (s * Mth.clamp((at.y - d.getY()) / 2, -1, 1)));
    }

    /** the surface float, except while it dives */
    static final class Float extends net.minecraft.world.entity.ai.goal.FloatGoal {
        private final DrekkiEntity d;
        Float(DrekkiEntity d) { super(d); this.d = d; }
        @Override public boolean canUse() { return diveTo(d) == null && orderSpot(d) == null && super.canUse(); }
        @Override public boolean canContinueToUse() { return canUse(); }
    }

    /** swims to its owner under water: across by its move control, up and down by its swim input's height (a mob's
     *  input has one: Entity.moveRelative), at its follow factors */
    static final class Dive extends Goal {
        private final DrekkiEntity d;
        private Player owner;

        Dive(DrekkiEntity d) { this.d = d; setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK)); }

        @Override public boolean canUse() { owner = diveTo(d); return owner != null; }
        @Override public boolean canContinueToUse() { return diveTo(d) == owner && owner != null; }

        @Override
        public void start() { d.getNavigation().stop(); d.setSleepingLoop(false); }

        @Override
        public void stop() { owner = null; d.setYya(0); d.setZza(0); }

        @Override
        public void tick() {
            double far = d.distanceToSqr(owner);
            if (far >= DrekkiGoals.CATCH_UP * DrekkiGoals.CATCH_UP) { d.teleportNear(owner); return; }  /* as Follow's catch-up */
            d.getLookControl().setLookAt(owner, 10f, d.getMaxHeadXRot());
            double factor = far > 8 * 8 ? 1.6 : 1.1;
            if (far > 2.5 * 2.5) d.getMoveControl().setWantedPosition(owner.getX(), owner.getY(), owner.getZ(), factor);
            double s = factor * d.getAttributeValue(Attributes.MOVEMENT_SPEED);
            d.setYya((float) (s * Mth.clamp((owner.getY() - d.getY()) / 2, -1, 1)));  /* level with its owner, near or far */
        }
    }
}
