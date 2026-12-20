package dev.frosthaven.ranchercompanion.combat;

import dev.frosthaven.ranchercompanion.RancherCompanion;
import dev.frosthaven.ranchercompanion.entity.DrekkiEntity;
import dev.frosthaven.ranchercompanion.life.Life;
import dev.frosthaven.ranchercompanion.look.Anim;
import dev.frosthaven.ranchercompanion.look.Diet;
import java.util.EnumSet;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.NeutralMob;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.OwnableEntity;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.monster.Creeper;
import net.minecraft.world.entity.player.Player;

/**
 * Fighting by stance (spec, Combat; Growth release: stage 2's basic attack). Aggressive: any hostile within 10 blocks
 * (neutral mobs only while angry; never creepers), and what Reactive answers. Reactive: whatever hurts it or its owner,
 * and whatever its owner attacks. Passive: never. Stage 1 and ghosts never fight; players only with PvP on. Raw and Seed
 * bite in melee (4, plus the worn barding's Barding.bite, added in BardingEnchants.strike); Cooked and Root shoot the
 * Elemental ball (3, plus Barding.ball, added in ElementalBall) from range.
 */
public final class CombatGoals {
    private CombatGoals() {}

    public static final float BITE = 4;
    static final double AGGRO = 10, LEASH = 16, ORDER = 32;

    public static boolean fights(DrekkiEntity d) {
        if (d.guardian()) return !d.life.ghost && !d.isVehicle();  /* a graveyard's guardian: always (ranch/Guardians) */
        return d.owned() && d.stage() >= 2 && !d.life.ghost && !d.isVehicle() && (d.life.stance != Life.Stance.PASSIVE || order(d) != null
            || dev.frosthaven.ranchercompanion.ranch.ColonyRules.guarding(d)) && !d.isSleepingLoop() && !d.calm()  /* a colony guard fights whatever its stance */
            && !(d.atColonyWork() && d.job() == dev.frosthaven.ranchercompanion.ranch.ColonyRules.COURIER);  /* a courier at work never fights, as MineColonies' couriers */
    }

    /** in a fight now: it has a target, or a hostile mob has it as its own */
    public static boolean inFight(DrekkiEntity d) {
        if (d.getTarget() != null || order(d) != null) return true;
        return !d.level().getEntitiesOfClass(net.minecraft.world.entity.Mob.class, d.getBoundingBox().inflate(LEASH), m -> m.getTarget() == d && m.isAlive()).isEmpty();
    }

    /** an attack order still on (GoHere.attack): the mob alive, fair and within ORDER; else it is dropped */
    public static LivingEntity order(DrekkiEntity d) {
        LivingEntity o = d.ordered;
        if (o != null && (!fair(d, o) || o.level() != d.level() || o.distanceToSqr(d) > ORDER * ORDER)) { d.ordered = null; o = null; }
        return o;
    }

    /** a fair target: alive, not itself, its owner, the owner's pets or drekki; no creepers; players only with PvP on */
    public static boolean fair(DrekkiEntity d, LivingEntity t) {
        if (t == null || !t.isAlive() || t == d || t instanceof Creeper || t.isInvulnerable()) return false;
        /* a colony guard: the colony's rules alone (spec, MineColonies jobs: Guards), never a player */
        if (dev.frosthaven.ranchercompanion.ranch.ColonyRules.guarding(d)) return !(t instanceof Player) && dev.frosthaven.ranchercompanion.ranch.ColonyRules.guardFair.test(d, t);
        if (d.guardian()) return t instanceof Player p ? !p.isCreative() && !p.isSpectator() : t instanceof DrekkiEntity o && o.owned();  /* a guardian: players, PvP or not, and their drekki */
        var owner = d.owner();
        if (owner != null && owner.equals(t.getUUID())) return false;
        if (t instanceof DrekkiEntity o && owner != null && owner.equals(o.owner())) return false;
        if (t instanceof OwnableEntity o && owner != null && owner.equals(o.getOwnerUUID())) return false;
        if (t instanceof Player p && (p.isCreative() || p.isSpectator() || d.getServer() == null || !d.getServer().isPvpAllowed())) return false;
        /* only a hostile mob, in every stance (decided 2026-11-22): the red health bar's rule (Enemy). A village's guard
           or iron golem that turns on a player who hit a villager, an angry wolf or bee, is not fought back */
        return t instanceof Player || t instanceof Enemy;
    }

    /** Aggressive picks these by itself: a hostile mob, and a neutral one (an enderman, a zombified piglin) only while angry */
    private static boolean hostile(LivingEntity t) {
        return t instanceof Enemy && (!(t instanceof NeutralMob n) || n.isAngry());
    }

    /** picks its target twice a second by the stance's rules, nearest first */
    public static final class PickTarget extends Goal {
        private final DrekkiEntity d;
        private int next;

        public PickTarget(DrekkiEntity d) { this.d = d; setFlags(EnumSet.of(Flag.TARGET)); }

        @Override
        public boolean canUse() {
            if (--next > 0 || !fights(d) || dev.frosthaven.ranchercompanion.ranch.Stables.holdHome.test(d)) return false;  /* a raided stable's drekki keeps out of it */
            next = 10;
            LivingEntity t = choose();
            if (t == null || t == d.getTarget()) return false;
            d.setTarget(t);
            if (dev.frosthaven.ranchercompanion.ranch.ColonyRules.guarding(d)) d.ordered = t;  /* a guard's fight is its order (ColonyGuards.order steers it once a second) */
            return false;  /* setting the target is the whole job */
        }

        private LivingEntity choose() {
            LivingEntity cur = d.getTarget();
            LivingEntity o = order(d);
            if (o != null) return o == cur ? null : o;  /* an attack order: that mob, nothing else */
            if (cur != null && fair(d, cur) && cur.distanceToSqr(d) <= LEASH * LEASH) return null;  /* keeps its fight */
            d.setTarget(null);
            if (dev.frosthaven.ranchercompanion.ranch.ColonyRules.guarding(d)) return dev.frosthaven.ranchercompanion.ranch.ColonyRules.guardPick.apply(d);
            if (d.guardian()) {  /* the nearest player it may fight */
                Player near = d.level().getNearestPlayer(d.getX(), d.getY(), d.getZ(), LEASH, e -> e instanceof LivingEntity l && fair(d, l));
                if (near != null) return near;
                LivingEntity hit = d.getLastHurtByMob();  /* else what hits it: a player's drekki */
                return hit != null && fair(d, hit) && d.tickCount - d.getLastHurtByMobTimestamp() < 200 ? hit : null;
            }
            Player owner = d.leader();
            /* only hits since it last left Passive count: it starts fresh (DrekkiEntity.setStance) */
            if (d.getLastHurtByMob() != null && fair(d, d.getLastHurtByMob()) && d.tickCount - d.getLastHurtByMobTimestamp() < 200
                && d.getLastHurtByMobTimestamp() >= d.fightsFrom) return d.getLastHurtByMob();
            if (owner != null) {
                boolean fresh = owner == d.fightsFromOwner;
                if (owner.getLastHurtByMob() != null && fair(d, owner.getLastHurtByMob()) && owner.tickCount - owner.getLastHurtByMobTimestamp() < 200
                    && (!fresh || owner.getLastHurtByMobTimestamp() >= d.fightsFromOwnerTick)
                    && owner.getLastHurtByMob().distanceToSqr(d) <= LEASH * LEASH) return owner.getLastHurtByMob();
                if (owner.getLastHurtMob() != null && fair(d, owner.getLastHurtMob()) && owner.tickCount - owner.getLastHurtMobTimestamp() < 200
                    && (!fresh || owner.getLastHurtMobTimestamp() >= d.fightsFromOwnerTick)
                    && owner.getLastHurtMob().distanceToSqr(d) <= LEASH * LEASH) return owner.getLastHurtMob();
            }
            if (d.life.stance != Life.Stance.AGGRESSIVE) return null;
            LivingEntity best = null;
            for (LivingEntity t : d.level().getEntitiesOfClass(LivingEntity.class, d.getBoundingBox().inflate(AGGRO), e -> fair(d, e) && hostile(e) && !(e instanceof Player)))
                if (d.hasLineOfSight(t) && (best == null || t.distanceToSqr(d) < best.distanceToSqr(d)) && (d.isOut() || d.inPen(t.blockPosition()))) best = t;
            return best;
        }
    }

    /** closes in and bites, or keeps its range and shoots */
    public static final class Attack extends Goal {
        /** a breath or a ball goes out only with the body this near to the way to the target, in degrees */
        static final float FACING = 15;
        private final DrekkiEntity d;
        private int cooldown, strikeIn, repath, leapIn;
        private boolean pouncing;
        /** a ranged drekki's moves (RangedMoves): backing off, the breath dash and its ticks, no dash before this time */
        private boolean backing, dashing;
        private int backRepath, dashTicks;
        private long noDashUntil;

        public Attack(DrekkiEntity d) { this.d = d; setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK)); }

        /** a breath dash runs (the logged fights time it) */
        public boolean dashing() { return dashing; }

        private boolean ranged() { return RangedMoves.ranged(d); }

        @Override
        public boolean canUse() { return fights(d) && fair(d, d.getTarget()); }

        @Override
        public boolean canContinueToUse() { return canUse() && d.getTarget().distanceToSqr(d) <= (d.ordered == d.getTarget() ? ORDER * ORDER : LEASH * LEASH); }

        @Override
        public void start() { repath = 0; strikeIn = 0; leapIn = 0; pouncing = false; backing = false; dashing = false; backRepath = 0; }

        /** a Mature attacks a third faster than a Fledgling, bite and ball (Shane, 2026-11-23): 3/4 of the wait */
        private int pace(int ticks) { return d.stage() >= 3 ? Math.round(ticks * 0.75f) : ticks; }

        @Override
        public void stop() {
            d.getNavigation().stop();
            if (!fair(d, d.getTarget())) d.setTarget(null);
            /* the attack is over (its target died, got away or is no longer fair): so is its loop, at once, not at the
               end of its fixed time. The drekki is back to what it does: the next target if its stance fights, else
               its owner's side or its post (Shane, 2026-11-24). A breath not yet out still comes */
            strikeIn = 0;
            d.endAct(Anim.BITE); d.endAct(Anim.BALL);
            if (d.breathIn <= 0) d.endAct(Anim.BREATH);
        }

        @Override
        public boolean requiresUpdateEveryTick() { return true; }

        @Override
        public void tick() {
            LivingEntity t = d.getTarget();
            if (t == null) return;
            d.getLookControl().setLookAt(t, 30, 30);
            double dist = d.distanceToSqr(t);
            if (cooldown > 0) cooldown--;
            if (leapIn > 0 && --leapIn == 0) Abilities.leap(d, t);
            if (strikeIn > 0 && --strikeIn == 0) strike(t);
            boolean sees = d.hasLineOfSight(t);
            if (ranged()) {
                rangedMoves(t, dist, sees);
                /* it turns to its target first and breathes or throws only once it faces it; standing, it keeps facing
                   it, so the cone goes where it looks (Shane, 2026-11-24: a breath went out sideways, then it turned) */
                boolean faces = d.getNavigation().isDone() ? face(t) : aimed(t);
                if (Abilities.breathing(d)) { face(t); return; }  /* the cone follows its target for the whole breath */
                if (cooldown == 0 && faces && sees && dist <= Abilities.BREATH_RANGE * Abilities.BREATH_RANGE && Abilities.ready(d)) { Abilities.breath(d); cooldown = 50; dashing = false; }
                else if (!dashing && cooldown == 0 && faces && sees && dist <= RangedMoves.THROW * RangedMoves.THROW) { d.act(Anim.BALL, 56); strikeIn = 8; cooldown = pace(d.surged() ? 20 : 40); }
            } else {
                /* it reaches as far as the game's melee mobs do (a zombie's rule: its box grown 0.83 a side meets the
                   target's), and never less than before. A zombie hit it from further off than it could bite */
                double reach = d.getBbWidth() / 2 + t.getBbWidth() / 2 + 1.0;
                if (!pouncing && --repath <= 0) { d.getNavigation().moveTo(t, 1.2); repath = 8; }  /* a pounce is its own way there */
                if (cooldown == 0 && sees && dist <= Abilities.POUNCE_RANGE * Abilities.POUNCE_RANGE && Abilities.ready(d)) {
                    Abilities.pounce(d, t); pouncing = true; leapIn = Abilities.POUNCE_CROUCH; strikeIn = Abilities.POUNCE_LANDS; cooldown = Abilities.POUNCE_ENDS; repath = 0;
                } else if (cooldown == 0 && (dist <= reach * reach || d.isWithinMeleeAttackRange(t))) { d.act(Anim.BITE, 32); strikeIn = 6; cooldown = pace(d.surged() ? 12 : 24); }
            }
        }

        /** the dash is given up until the next breath cooldown */
        private void endDash(long now) { dashing = false; noDashUntil = now + Abilities.COOLDOWN; d.getNavigation().stop(); }

        /** a ranged drekki's footwork (RangedMoves, Shane 2026-12-07): the breath dash while it runs; else backing off
         *  from a near target to a safe spot (from under CLOSE until past CLEAR), else in to STAND and stand */
        private void rangedMoves(LivingEntity t, double distSqr, boolean sees) {
            /* a breath runs (Abilities: hits from BREATH_AT to its end): it stands and faces its target until it ends; no back
               off, no other move before (Shane, 2026-12-08) */
            if (d.breathIn > 0) { d.getNavigation().stop(); backing = false; return; }
            double dist = Math.sqrt(distSqr);
            long now = dev.frosthaven.ranchercompanion.life.Vitals.now(d);
            if (!dashing && cooldown == 0 && RangedMoves.mayDash(d, t, now, noDashUntil)) {
                var path = RangedMoves.dashPath(d, t);
                if (path != null) { dashing = true; dashTicks = 0; backing = false; d.getNavigation().moveTo(path, 1.25); repath = 8; }
                else noDashUntil = now + RangedMoves.DASH_RETRY;  /* no safe way in: not another search every tick */
            }
            if (dashing) {
                if (!Abilities.ready(d)) { dashing = false; }  /* breathed (or spent elsewhere): back to its spacing */
                else if (++dashTicks > RangedMoves.DASH_TICKS || !RangedMoves.mayMove(d)) { endDash(now); }
                else {
                    if (dist <= Abilities.BREATH_RANGE && sees) d.getNavigation().stop();
                    else if (--repath <= 0) {
                        /* a target that moves: each new way in is checked as the first was, else the dash ends */
                        var path = RangedMoves.dashPath(d, t);
                        if (path == null) { endDash(now); return; }
                        d.getNavigation().moveTo(path, 1.25); repath = 8;
                    }
                    return;
                }
            }
            if (backing && (dist >= RangedMoves.CLEAR || d.getNavigation().isDone())) backing = false;
            if (!backing && dist < RangedMoves.CLOSE && --backRepath <= 0) {
                var path = RangedMoves.mayMove(d) ? RangedMoves.backOff(d, t) : null;
                backRepath = path == null ? RangedMoves.BACK_NONE : RangedMoves.BACK_REPATH;  /* none found: look again less often */
                if (path != null) { backing = true; d.getNavigation().moveTo(path, 1.25); }
            }
            if (backing) return;
            if ((dist > RangedMoves.STAND || !sees) && --repath <= 0) { d.getNavigation().moveTo(t, 1.1); repath = 10; }
            else if (dist <= RangedMoves.STAND && sees) d.getNavigation().stop();
        }

        /** degrees its body is off the way to its target */
        private float off(LivingEntity t) {
            float want = (float) (net.minecraft.util.Mth.atan2(t.getZ() - d.getZ(), t.getX() - d.getX()) * (180 / Math.PI)) - 90;
            return net.minecraft.util.Mth.wrapDegrees(want - d.yBodyRot);
        }

        private boolean aimed(LivingEntity t) { return Math.abs(off(t)) <= FACING; }

        /** standing: its body turns to its target, 30 degrees a tick at most; true once it faces it */
        private boolean face(LivingEntity t) {
            float off = off(t), turn = net.minecraft.util.Mth.clamp(off, -30, 30);
            d.setYRot(d.yBodyRot + turn); d.yBodyRot = d.getYRot(); d.yHeadRot = d.getYRot();
            return Math.abs(off - turn) <= FACING;
        }

        private void strike(LivingEntity t) {
            boolean pounce = pouncing;
            pouncing = false;
            if (!t.isAlive()) return;
            if (ranged()) {
                ElementalBall b = RancherCompanion.ELEMENTAL_BALL.get().create(d.level());
                if (b == null) return;
                b.setOwner(d);
                /* point blank: a ball made inside the target's box never meets it, so it hits at once */
                double close = d.getBbWidth() / 2 + t.getBbWidth() / 2 + 1.5;
                if (d.distanceToSqr(t) <= close * close) { b.setPos(t.getX(), t.getY(0.5), t.getZ()); b.strike(t); return; }
                b.setPos(d.getX(), d.getEyeY() - 0.1, d.getZ());
                double dx = t.getX() - d.getX(), dy = t.getY(0.5) - (d.getEyeY() - 0.1), dz = t.getZ() - d.getZ();
                b.shoot(dx, dy, dz, 1.0f, 1.0f);
                d.level().addFreshEntity(b);
                d.playSound(dev.frosthaven.ranchercompanion.DrekkiSounds.FIRE_SHOT.get(), 0.7f, 1.2f);
            } else {
                /* a bite begun in reach lands: a hit that knocks the drekki back in its 6 ticks no longer spoils it
                   (2026-11-21: in water a zombie kept it from ever biting). Not on a target that has gone far */
                if (d.level() != t.level() || d.distanceToSqr(t) > 6 * 6) return;
                if (dev.frosthaven.ranchercompanion.item.BardingEnchants.strike(d, t, d.damageSources().mobAttack(d), pounce ? Abilities.POUNCE : BITE, true)) d.playSound(dev.frosthaven.ranchercompanion.DrekkiSounds.BITE2.get(), 0.8f, 1.1f);
            }
        }
    }
}
