package dev.frosthaven.ranchercompanion.entity;

import dev.frosthaven.ranchercompanion.life.Feeding;
import dev.frosthaven.ranchercompanion.life.Vitals;
import dev.frosthaven.ranchercompanion.look.Anim;
import dev.frosthaven.ranchercompanion.ranch.Ranch;
import java.util.EnumSet;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

/**
 * A hungry drekki eats at a trough (spec, Feeding at troughs): when not fighting or following its owner on the move, it
 * claims a spot at a random usable trough, walks to it, eats one item, lets the spot go and strolls a few blocks off,
 * then waits a short pause, so a waiting drekki gets the spot. A path that keeps failing marks the trough unreachable.
 */
final class EatGoal extends Goal {
    /** MEAL: the eating part of the page's feed loop, 4.2 s; the food goes at SWALLOW, where the loop swallows; a snack
     *  from its pack or a hand is the loop's first SNACK ticks. SETTLE: ticks to step onto the spot's middle and turn */
    private static final int LOOK_EVERY = 40, PAUSE = 200, PATIENCE = 100, MEAL = 84, SWALLOW = 72, SNACK = 30, SETTLE = 30;
    private final DrekkiEntity d;
    private Feeding.Spot spot;
    private int nextLook, stuck, chew, settle;
    private long pauseUntil;
    private Player still;
    private int stillTicks;
    private net.minecraft.world.phys.Vec3 stillAt;

    EatGoal(DrekkiEntity d) { this.d = d; setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK)); }

    /** a checked-out drekki eats only while its owner stands still */
    private boolean ownerStill() {
        Player p = d.leader();
        if (p == null) return false;
        if (p != still) { still = p; stillTicks = 0; stillAt = p.position(); }
        /* a server player's velocity is not kept up to date: compare positions (the goal is asked every other tick) */
        stillTicks = p.position().distanceToSqr(stillAt) < 0.01 ? stillTicks + 1 : 0;
        stillAt = p.position();
        return stillTicks > 20;
    }

    @Override
    public boolean canUse() {
        if (!d.owned() || d.life.ghost || d.getTarget() != null || d.isSleepingLoop() || !d.life.wantsFood()) return false;
        if (dev.frosthaven.ranchercompanion.trail.TrailWalks.walking(d)) return false;  /* out on a trail: it eats when home (walks start half full or more) */  /* a ghost does not eat */
        if (d.level().getGameTime() < pauseUntil) return false;
        boolean still = !d.isOut() || ownerStill();
        if (--nextLook > 0) return false;
        nextLook = adjustedTickDelay(LOOK_EVERY);
        if (still && !colony() && d.job() != dev.frosthaven.ranchercompanion.mail.MailCourier.ROLE && (spot = Feeding.claim(d)) != null) return true;  /* a mail courier sits by its mailbox: packMeal */  /* a colony drekki does not walk to a trough: packMeal */
        packMeal();  /* no usable trough, or on the move with its owner: its pack (spec, Hunger) */
        return false;
    }

    private boolean colony() { return d.atColonyWork() && dev.frosthaven.ranchercompanion.ranch.ColonyRules.colonyRole(d.job()); }

    private void packMeal() {
        /* at any job: its bag first. Then at a colony job the hut it works at (a courier's warehouse, a guard's tower or
           barracks; Shane, 2026-12-04), and last, at any job, its hatchery's troughs */
        ItemStack food = Feeding.fromPack(d);
        if (food.isEmpty() && colony()) food = dev.frosthaven.ranchercompanion.ranch.ColonyRules.colonyFood.apply(d);
        if (food.isEmpty() && dev.frosthaven.ranchercompanion.ranch.Jobs.employed(d)) food = Feeding.fromHome(d);
        if (food.isEmpty()) return;
        Vitals.eat(d, food, true);
        d.act(dev.frosthaven.ranchercompanion.look.Anim.FEED, SNACK);
        Ranch.touch(d);
        pauseUntil = d.level().getGameTime() + PAUSE;
    }

    @Override
    public boolean canContinueToUse() {
        return spot != null && d.getTarget() == null && (!d.isOut() || ownerStill()) && d.life.wantsFood();
    }

    @Override
    public void start() { stuck = 0; chew = 0; settle = 0; d.eating = true; walk(); }

    private void walk() {
        BlockPos at = spot.at();
        var path = d.getNavigation().createPath(at, 0);
        if (path != null && path.canReach()) d.getNavigation().moveTo(path, 1.0);
    }

    private boolean there() {
        BlockPos at = spot.at();
        return d.blockPosition().equals(at) || d.position().distanceToSqr(at.getX() + 0.5, at.getY(), at.getZ() + 0.5) < 0.6;
    }

    @Override
    public void tick() {
        BlockPos t = spot.trough();
        if (!there()) {
            if (d.getNavigation().isDone()) {
                if (++stuck > PATIENCE / 10) { Feeding.unreachable(d, spot); spot = null; return; }
                walk();
            }
            return;
        }
        d.getNavigation().stop();
        d.getLookControl().setLookAt(t.getX() + 0.5, t.getY() + 0.4, t.getZ() + 0.5);
        /* onto the middle of the spot and round to face the trough, on its feet, before the first bite: it stopped
           wherever it came within reach, turned any way, and the eating then looked like a jump into place */
        BlockPos at = spot.at();
        double dx = at.getX() + 0.5 - d.getX(), dz = at.getZ() + 0.5 - d.getZ();
        float face = (float) (net.minecraft.util.Mth.atan2(t.getZ() + 0.5 - d.getZ(), t.getX() + 0.5 - d.getX()) * 180 / Math.PI) - 90;
        d.setYRot(net.minecraft.util.Mth.approachDegrees(d.getYRot(), face, 12));
        d.yBodyRot = d.getYRot();
        boolean placed = dx * dx + dz * dz < 0.15 * 0.15, turned = Math.abs(net.minecraft.util.Mth.wrapDegrees(face - d.getYRot())) < 5;
        if (chew == 0 && (!placed || !turned) && settle++ < SETTLE) {
            if (!placed) d.getMoveControl().setWantedPosition(at.getX() + 0.5, d.getY(), at.getZ() + 0.5, 0.6);
            return;
        }
        if (chew == 0) d.act(Anim.FEED, MEAL);
        chew++;
        if (chew == SWALLOW) {
            ItemStack food = Feeding.take(d, t);
            if (!food.isEmpty()) { Vitals.eat(d, food, true); Ranch.touch(d); }
        }
        if (chew < MEAL) return;
        Feeding.release(d, spot);
        spot = null;
        pauseUntil = d.level().getGameTime() + PAUSE;
        stepAway(t);
    }

    /** a few blocks off the trough, inside its area, so the spot is clear */
    private void stepAway(BlockPos trough) {
        for (int i = 0; i < 8; i++) {
            BlockPos p = d.blockPosition().offset(d.getRandom().nextInt(-4, 5), 0, d.getRandom().nextInt(-4, 5));
            if (p.distSqr(trough) < 9 || d.isOut() || !d.inPen(p)) continue;
            if (d.getNavigation().moveTo(p.getX() + 0.5, p.getY(), p.getZ() + 0.5, 0.8)) return;
        }
    }

    @Override
    public void stop() {
        if (spot != null) Feeding.release(d, spot);
        spot = null;
        d.eating = false;
    }
}
