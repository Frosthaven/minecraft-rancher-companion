package dev.frosthaven.ranchercompanion.combat;

import dev.frosthaven.ranchercompanion.RancherCompanion;
import dev.frosthaven.ranchercompanion.entity.DrekkiEntity;
import dev.frosthaven.ranchercompanion.item.BardingEnchants;
import dev.frosthaven.ranchercompanion.life.Vitals;
import dev.frosthaven.ranchercompanion.look.Anim;
import dev.frosthaven.ranchercompanion.look.Diet;
import dev.frosthaven.ranchercompanion.look.LeapMath;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

/**
 * A Mature's cooldown ability, one by diet (spec, Combat): Raw the Pounce, Cooked the Elemental breath, Seed the Steel
 * edge, Root Rejuvenate. One 15 s cooldown, half in its astral home terrain. A ghost has none. Pounce and breath are
 * attacks (CombatGoals.Attack starts them); Steel edge and Rejuvenate are support and work in every stance.
 */
public final class Abilities {
    private Abilities() {}

    public static final int COOLDOWN = 300, EDGE_TICKS = 100;
    /** the Elemental breath as a channel (Shane, 2026-12-08): a hit every BREATH_EVERY ticks from BREATH_AT, BREATH_HITS
     *  in all, while its loop shows the flame (3.8 s loop, flame from 0.1 to 0.62: ticks 8 to 47). Ten ticks apart, so
     *  the game's hurt cooldown (10 ticks of half-hits) never eats one; each target's own cooldown is cleared before a
     *  hit as well, so a ball or another's hit just before does not eat it either */
    public static final int BREATH_AT = 10, BREATH_EVERY = 10, BREATH_HITS = 4, BREATH_LEN = BREATH_AT + (BREATH_HITS - 1) * BREATH_EVERY + 1;
    /** a full breath on one target is worth BREATH_WORTH times the balls the drekki could have thrown in the time it
     *  costs (BREATH_COST ticks: from the dash's start until it throws again, measured in RangedMoveTests; a Mature throws
     *  every BALL_EVERY ticks) */
    public static final float BREATH_WORTH = 1.5f;
    public static final int BREATH_COST = 75, BALL_EVERY = 30;  /* measured: DamageLog.breathCost, 62 to 84 ticks, 74.7 on average (2026-12-08) */
    /** the Pounce by the tick, as its loop on the page: a crouch, the leap, the landing with the bite, the jaws shut */
    public static final int POUNCE_CROUCH = 2, POUNCE_LANDS = 9, POUNCE_ENDS = 15;
    public static final double POUNCE_RANGE = 5, BREATH_RANGE = 4, SUPPORT_RANGE = 10;
    public static final float POUNCE = CombatGoals.BITE * 2, EDGE = 2, HEAL = 4;

    /** one hit of the breath: its share of BREATH_WORTH balls over BREATH_COST ticks; the ball's barding bonus and Power go
     *  with it (ElementalBall.damage) */
    public static float breathTick(DrekkiEntity d) { return ElementalBall.damage(d) * BREATH_WORTH * BREATH_COST / BALL_EVERY / BREATH_HITS; }
    private static final ResourceLocation EDGE_ID = ResourceLocation.fromNamespaceAndPath(RancherCompanion.ID, "steel_edge");

    public static boolean ready(DrekkiEntity d) {
        return d.stage() >= 3 && d.owned() && d.isAlive() && !d.life.ghost && !d.isSleepingLoop() && Vitals.now(d) >= d.abilityAt;
    }

    /** the cooldown: 15 s, half at home, Stamina's share off it (S 10% shorter, D 10% longer) */
    private static void spend(DrekkiEntity d) { d.abilityAt = Vitals.now(d) + cooldown(d); }

    public static long cooldown(DrekkiEntity d) {
        return Math.round((Vitals.atHome(d) ? COOLDOWN / 2 : COOLDOWN) * dev.frosthaven.ranchercompanion.life.Ranks.less(d.life.rank(dev.frosthaven.ranchercompanion.life.Ranks.Stat.STAMINA)));
    }

    /** the Pounce begins: the crouch. The leap follows POUNCE_CROUCH ticks later (leap), the bite at POUNCE_LANDS for
     *  twice the base bite plus the barding's bite bonus once (BardingEnchants.strike); the loop is over at POUNCE_ENDS, and a bite can follow at once */
    static void pounce(DrekkiEntity d, LivingEntity t) {
        spend(d);
        d.act(Anim.POUNCE, POUNCE_ENDS);
        d.getNavigation().stop();
        d.playSound(dev.frosthaven.ranchercompanion.DrekkiSounds.BITE2.get(), 0.8f, 0.8f);
    }

    /** the leap: launched to land at biting reach of the target, where it is now, when the bite lands. The drekki
     *  itself flies there (its loop draws no leap of its own on a live one), so what is seen is where it is */
    static void leap(DrekkiEntity d, LivingEntity t) {
        if (d.isInWater()) { lunge(d, t); return; }
        Vec3 to = t.position().subtract(d.position());
        double h = Math.hypot(to.x, to.z), dist = Math.max(0, h - (d.getBbWidth() / 2 + t.getBbWidth() / 2 + 0.3));
        var under = d.getBlockPosBelowThatAffectsMyMovement();
        double ground = d.onGround() ? d.level().getBlockState(under).getFriction(d.level(), under, d) * LeapMath.AIR : LeapMath.AIR;
        double[] v = LeapMath.launch(dist, Math.max(-3, Math.min(2, to.y)), POUNCE_LANDS - POUNCE_CROUCH, ground);
        Vec3 dir = h > 1e-4 ? new Vec3(to.x / h, 0, to.z / h) : Vec3.ZERO;
        d.getNavigation().stop();
        d.setDeltaMovement(dir.scale(v[0]).add(0, Math.min(v[1], 0.8), 0));
        d.hasImpulse = true;
    }

    /** the Pounce in water: a swim lunge, the same reach and timing. One push, so water's drag (a mob keeps 0.8 of its
     *  move each tick) carries it to biting reach of the target, where it is now, in the leap's ticks */
    static void lunge(DrekkiEntity d, LivingEntity t) {
        Vec3 to = t.position().subtract(d.position());
        double len = to.length(), dist = Math.max(0, len - (d.getBbWidth() / 2 + t.getBbWidth() / 2 + 0.3));
        int n = POUNCE_LANDS - POUNCE_CROUCH;
        double v = dist * (1 - WATER_DRAG) / (1 - Math.pow(WATER_DRAG, n));
        d.getNavigation().stop();
        d.setDeltaMovement(len > 1e-4 ? to.scale(v / len) : Vec3.ZERO);
        d.hasImpulse = true;
    }

    /** the share of its move a mob keeps each tick in water (LivingEntity.travel, getWaterSlowDown) */
    static final double WATER_DRAG = 0.8;

    /** the Elemental breath: a cone ahead, 4 blocks, BREATH_HITS hits over its flame; the drekki stands and faces its
     *  target until it ends (CombatGoals: d.breathIn is the ticks left) */
    static void breath(DrekkiEntity d) {
        spend(d);
        d.act(Anim.BREATH, 60);
        d.breathIn = BREATH_LEN;
    }

    /** a breath runs: the ticks left (0 none) */
    public static boolean breathing(DrekkiEntity d) { return d.breathIn > 0; }

    private static void breathHits(DrekkiEntity d) {
        Vec3 ahead = Vec3.directionFromRotation(0, d.yBodyRot);
        for (LivingEntity t : d.level().getEntitiesOfClass(LivingEntity.class, d.getBoundingBox().inflate(BREATH_RANGE), e -> CombatGoals.fair(d, e))) {
            Vec3 to = t.position().subtract(d.position());
            double dist = to.multiply(1, 0, 1).length();
            if (dist > BREATH_RANGE + t.getBbWidth() / 2 || Math.abs(to.y) > 2.5) continue;
            if (dist > 0.8 && to.multiply(1, 0, 1).normalize().dot(ahead) < 0.7) continue;  /* a cone of about 45 degrees a side */
            if (!(t instanceof Player) && !(t instanceof net.minecraft.world.entity.monster.Enemy)) continue;
            if (!d.hasLineOfSight(t)) continue;  /* not through a wall */
            t.invulnerableTime = 0;  /* each hit whole (see BREATH_EVERY) */
            BardingEnchants.strike(d, t, d.damageSources().indirectMagic(d, d), breathTick(d), false);
        }
    }

    /** each server tick of an owned Mature: the breath's hit, and the support abilities when they are of use */
    public static void tick(DrekkiEntity d) {
        if (d.breathIn > 0 && (!CombatGoals.fights(d) || d.isVehicle())) d.breathIn = 0;  /* told off (Passive, Stay) or mounted: the breath ends */
        if (d.breathIn > 0) {
            int at = BREATH_LEN - d.breathIn--;  /* ticks since it began */
            if (at >= BREATH_AT && (at - BREATH_AT) % BREATH_EVERY == 0 && d.isAlive()) breathHits(d);
        }
        if (d.tickCount % 10 != 0 || !ready(d)) return;
        Diet diet = Diet.of(d.diet());
        if (diet != Diet.SEED && diet != Diet.ROOT) return;
        if (diet == Diet.SEED) {
            /* Steel edge: +2 attack damage (+1 for a mob ally: STEEL_EDGE) for every ally within 10 blocks, 5 s; when one of
               them, or the drekki, is in a fight (combat/Allies, AllyEffects) */
            if (!AllyEffects.any(d, SUPPORT_RANGE, Allies.Players.ANY, true, AllyEffects.FIGHTING)) return;
            /* only when some ally takes the bonus (a villager or a drekki has no attack damage to raise) */
            if (Allies.near(d, SUPPORT_RANGE, Allies.Players.ANY).stream().noneMatch(a -> a.getAttribute(Attributes.ATTACK_DAMAGE) != null)) return;
            AllyEffects.apply(d, SUPPORT_RANGE, Allies.Players.ANY, false, STEEL_EDGE);
            spend(d);
            d.act(Anim.GUARD, 60);
        } else {
            /* Rejuvenate: heals itself and every ally within 10 blocks, then very slow regeneration for 5 s; when one is hurt */
            if (!AllyEffects.any(d, SUPPORT_RANGE, Allies.Players.ANY, true, AllyEffects.hurtLately(HEAL))) return;
            spend(d);
            d.act(Anim.REJUV, 60);
            AllyEffects.apply(d, SUPPORT_RANGE, Allies.Players.ANY, true, REJUVENATE);
        }
    }

    /** Steel edge on one ally: the edge's 2 for a player; an eighth more attack damage for a mob ally (Shane, 2026-12-08:
     *  about 10-15% on a MineColonies Knight, whose sword hit reads the attribute once, MeleeCombatAI.getAttackDamage; a
     *  flat 2 there was 29-50% by tower level) */
    public static final float EDGE_MOB = 0.125f;
    public static final AllyEffects.Effect STEEL_EDGE = AllyEffects.timed(EDGE_ID, Attributes.ATTACK_DAMAGE, EDGE, AttributeModifier.Operation.ADD_VALUE,
        EDGE_MOB, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL, EDGE_TICKS);
    /** Rejuvenate on one ally (the drekki too): 4 health at most once in 15 s per recipient from any number of drekki
     *  (REJUV_ONCE: a pack of Root drekki does not out-heal a fight), then 5 s of Regeneration I (one instance) */
    public static final int REJUV_ONCE = COOLDOWN;
    private static final ResourceLocation REJUV_ID = ResourceLocation.fromNamespaceAndPath(RancherCompanion.ID, "rejuvenate");
    public static final AllyEffects.Effect REJUVENATE = (by, a) -> {
        AllyEffects.once(REJUV_ID, REJUV_ONCE, AllyEffects.heal(HEAL)).apply(by, a);
        AllyEffects.effect(MobEffects.REGENERATION, EDGE_TICKS, 0).apply(by, a);
    };

    public static boolean edged(LivingEntity p) { return AllyEffects.has(p, EDGE_ID, Attributes.ATTACK_DAMAGE); }
}
