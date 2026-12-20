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
 * floats up.
 */
public final class Swim {
    private Swim() {}

    /** the drekki's swim input at a walk's factor and the drekki's own speed value (0.25), against which the square is
     *  taken: there the input is the game's own */
    static final double REF = 0.25;
    /** the stroke's scale for a player's pace at that input: 2.235 (a paddling player) / 0.490 (the game's mob stroke) */
    public static final double SCALE = 2.235 / 0.490;

    /** the move's size in water for a drekki the game moves itself (not ridden): the square of its speed value, scaled */
    static float stroke(DrekkiEntity d, float amount) {
        if (!d.isInWater() || d.getControllingPassenger() instanceof Player) return amount;
        return (float) (amount * SCALE * d.getSpeed() / REF);
    }

    /** its owner's eyes are in water */
    static boolean under(Player p) {
        return p.level().getFluidState(BlockPos.containing(p.getEyePosition())).is(FluidTags.WATER);
    }

    /** the owner it dives to now, or null: a Downstream holder out with them and following, not working, not ridden, in
     *  the water while their eyes are under it */
    static Player diveTo(DrekkiEntity d) {
        if (!d.isInWater() || d.job() != 0 || d.isVehicle() || d.isPassenger() || !Downstream.holds(d)) return null;
        Player p = d.leader();
        if (p == null || p.level() != d.level() || !d.isOut() || d.move() != 1 || d.held() || p.isSpectator() || !under(p)) return null;
        return p;
    }

    /** the surface float, except while it dives */
    static final class Float extends net.minecraft.world.entity.ai.goal.FloatGoal {
        private final DrekkiEntity d;
        Float(DrekkiEntity d) { super(d); this.d = d; }
        @Override public boolean canUse() { return diveTo(d) == null && super.canUse(); }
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
