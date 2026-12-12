package dev.frosthaven.ranchercompanion.test;

import dev.frosthaven.ranchercompanion.RancherCompanion;
import dev.frosthaven.ranchercompanion.combat.Abilities;
import dev.frosthaven.ranchercompanion.combat.CombatGoals;
import dev.frosthaven.ranchercompanion.combat.ElementalBall;
import dev.frosthaven.ranchercompanion.entity.DrekkiEntity;
import dev.frosthaven.ranchercompanion.item.Barding;
import dev.frosthaven.ranchercompanion.item.BardingEnchants;
import dev.frosthaven.ranchercompanion.life.Life;
import dev.frosthaven.ranchercompanion.look.Diet;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.animal.Pig;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * The barding's bite bonus (Barding.bite; Shane, 2026-12-07): a melee bite (and the Pounce) deals 4 + the worn tier's
 * bonus, through BardingEnchants.strike as CombatGoals' bite does; the Elemental ball deals 3 + Barding.ball, and the
 * Breath's hits grow in step (Abilities.breathTick); a broken
 * barding gives nothing. Measured on a pig with 100 health and no armor, so the damage dealt is the bite itself.
 */
@GameTestHolder(RancherCompanion.ID)
@PrefixGameTestTemplate(false)
public final class BiteBonusTests {
    private BiteBonusTests() {}

    private static final Logger LOG = LoggerFactory.getLogger("combat balance");

    /** an armorless target with room for any bite */
    private static Pig target(GameTestHelper t, int dx, int dz) {
        Pig pig = t.spawn(EntityType.PIG, LifeTests.H.offset(dx, 0, dz));
        pig.setNoAi(true);
        pig.getAttribute(Attributes.MAX_HEALTH).setBaseValue(100);
        pig.setHealth(100);
        return pig;
    }

    private static float hit(DrekkiEntity d, LivingEntity target, float base) {
        float before = target.getHealth();
        target.invulnerableTime = 0;
        BardingEnchants.strike(d, target, d.damageSources().mobAttack(d), base, true);
        return before - target.getHealth();
    }

    @GameTest(template = "floor")
    public static void theBiteGainsTheBardingsBonus(GameTestHelper t) {
        ServerPlayer p = LifeTests.player(t);
        DrekkiEntity d = CombatTests.out(t, p, 3, Diet.RAW, Life.Stance.PASSIVE);
        Pig pig = target(t, -3, 3);
        float bare = hit(d, pig, CombatGoals.BITE);
        t.assertTrue(Math.abs(bare - 4) < 0.01f, "no barding: a bite of 4, got " + bare);
        for (Barding tier : new Barding[]{Barding.STONE, Barding.IRON, Barding.NETHERITE}) {
            d.setBardingItem(GearTests.barding(tier));
            float dealt = hit(d, pig, CombatGoals.BITE);
            t.assertTrue(Math.abs(dealt - (4 + tier.bite)) < 0.01f, tier + " barding: a bite of " + (4 + tier.bite) + ", got " + dealt);
            pig.setHealth(100);
        }
        /* the Pounce strikes through the same place: twice the base bite, the bonus once */
        float pounce = hit(d, pig, Abilities.POUNCE);
        t.assertTrue(Math.abs(pounce - (Abilities.POUNCE + Barding.NETHERITE.bite)) < 0.01f, "netherite Pounce: " + (Abilities.POUNCE + Barding.NETHERITE.bite) + ", got " + pounce);
        pig.setHealth(100);
        /* broken: a hit that wears it out takes it off, and the bite is back to 4 */
        d.invulnerableTime = 0;
        d.hurt(d.damageSources().generic(), 1000);
        t.assertTrue(d.bardingItem().isEmpty(), "the barding broke");
        float after = hit(d, pig, CombatGoals.BITE);
        t.assertTrue(Math.abs(after - 4) < 0.01f, "broken barding: a bite of 4 again, got " + after);
        /* removed */
        d.setBardingItem(GearTests.barding(Barding.DIAMOND));
        d.setBardingItem(ItemStack.EMPTY);
        float removed = hit(d, pig, CombatGoals.BITE);
        t.assertTrue(Math.abs(removed - 4) < 0.01f, "removed barding: a bite of 4, got " + removed);
        t.succeed();
    }

    /** a real bite through the Attack goal (the drekki ordered at a husk with no armor): the health it takes is 4 + iron's 4 */
    @GameTest(template = "floor", timeoutTicks = 200)
    public static void aRealBiteInIronBardingTakesEight(GameTestHelper t) {
        ServerPlayer p = LifeTests.player(t);
        DrekkiEntity d = CombatTests.out(t, p, 3, Diet.RAW, Life.Stance.PASSIVE);
        d.setBardingItem(GearTests.barding(Barding.IRON));
        d.abilityAt = Long.MAX_VALUE;  /* no Pounce: a plain bite */
        net.minecraft.world.entity.monster.Husk h = t.spawn(EntityType.HUSK, LifeTests.H.offset(-2, 0, 3));
        h.setNoAi(true);
        h.getAttribute(Attributes.ARMOR).setBaseValue(0);
        h.getAttribute(Attributes.MAX_HEALTH).setBaseValue(100);
        h.setHealth(100);
        d.moveTo(h.getX() + 1.5, h.getY(), h.getZ());
        d.ordered = h;
        d.setTarget(h);
        float[] first = {-1};
        t.onEachTick(() -> { if (first[0] < 0 && h.getHealth() < 100) first[0] = 100 - h.getHealth(); });
        t.succeedWhen(() -> t.assertTrue(first[0] > 0 && Math.abs(first[0] - (CombatGoals.BITE + Barding.IRON.bite)) < 0.01f,
            "the first real bite took " + first[0] + ", expected " + (CombatGoals.BITE + Barding.IRON.bite)));
    }

    private static float ball(GameTestHelper t, DrekkiEntity d, int dx) {
        Pig pig = target(t, dx, 3);
        ElementalBall b = RancherCompanion.ELEMENTAL_BALL.get().create(t.getLevel());
        b.setOwner(d);
        b.strike(pig);  /* the point-blank hit CombatGoals uses: the same land() as a ball in flight */
        return 100 - pig.getHealth();
    }

    /** the Elemental ball's bonus (Barding.ball): magic damage, no armor step, so the health removed is the number */
    @GameTest(template = "floor")
    public static void theElementalBallGainsTheBardingsBallBonus(GameTestHelper t) {
        ServerPlayer p = LifeTests.player(t);
        DrekkiEntity d = CombatTests.out(t, p, 3, Diet.COOKED, Life.Stance.PASSIVE);
        float bare = ball(t, d, -4);
        t.assertTrue(Math.abs(bare - ElementalBall.DAMAGE) < 0.01f, "no barding: a ball of 3, got " + bare);
        /* the Breath grows with the same bonus (its tooltip line says "Ball and Breath"): each hit is in step with the ball */
        float bareBreath = Abilities.breathTick(d);
        int dx = -3;
        for (Barding tier : new Barding[]{Barding.LEATHER, Barding.IRON, Barding.NETHERITE}) {
            d.setBardingItem(GearTests.barding(tier));
            float dealt = ball(t, d, dx++);
            t.assertTrue(Math.abs(dealt - (ElementalBall.DAMAGE + tier.ball)) < 0.01f, tier + " barding: a ball of " + (ElementalBall.DAMAGE + tier.ball) + ", got " + dealt);
            float breath = Abilities.breathTick(d), want = bareBreath * (ElementalBall.DAMAGE + tier.ball) / ElementalBall.DAMAGE;
            t.assertTrue(Math.abs(breath - want) < 0.01f, tier + " barding: a Breath hit of " + want + ", got " + breath);
        }
        d.invulnerableTime = 0;
        d.hurt(d.damageSources().generic(), 1000);
        t.assertTrue(d.bardingItem().isEmpty(), "the barding broke");
        float broken = ball(t, d, dx);
        t.assertTrue(Math.abs(broken - ElementalBall.DAMAGE) < 0.01f, "broken barding: a ball of 3 again, got " + broken);
        t.succeed();
    }

    /** a log, not a gate: bites to kill a vanilla zombie (20 health, 2 armor) per tier, through the bite's own strike */
    @GameTest(template = "floor", required = false)
    public static void bitesToKillAZombieByTier(GameTestHelper t) {
        ServerPlayer p = LifeTests.player(t);
        DrekkiEntity d = CombatTests.out(t, p, 3, Diet.RAW, Life.Stance.PASSIVE);
        StringBuilder line = new StringBuilder("bites to kill a zombie:");
        int i = 0;
        for (Barding tier : Barding.values()) {
            d.setBardingItem(GearTests.barding(tier));
            Zombie z = t.spawn(EntityType.ZOMBIE, LifeTests.H.offset(-3 + i++, 0, -3));
            z.setNoAi(true);
            float first = 0;
            int bites = 0;
            while (z.isAlive() && bites < 50) {
                float before = z.getHealth();
                z.invulnerableTime = 0;
                BardingEnchants.strike(d, z, d.damageSources().mobAttack(d), CombatGoals.BITE, true);
                if (bites++ == 0) first = before - z.getHealth();
            }
            line.append(' ').append(tier).append(" (bite ").append(4 + tier.bite).append(", ").append(String.format("%.3f", first))
                .append(" after armor): ").append(bites).append(';');
            z.discard();
        }
        /* diamond with Sharpness I (+1 as coded, EnchantMath.bonus): 3 bites bare, 2 with it */
        ItemStack sharp = GearTests.barding(Barding.DIAMOND);
        sharp.enchant(t.getLevel().registryAccess().lookupOrThrow(net.minecraft.core.registries.Registries.ENCHANTMENT).getOrThrow(net.minecraft.world.item.enchantment.Enchantments.SHARPNESS), 1);
        d.setBardingItem(sharp);
        Zombie z = t.spawn(EntityType.ZOMBIE, LifeTests.H.offset(4, 0, -3));
        z.setNoAi(true);
        int bites = 0;
        float first = 0;
        while (z.isAlive() && bites < 50) {
            float before = z.getHealth();
            z.invulnerableTime = 0;
            BardingEnchants.strike(d, z, d.damageSources().mobAttack(d), CombatGoals.BITE, true);
            if (bites++ == 0) first = before - z.getHealth();
        }
        line.append(" DIAMOND + Sharpness I (").append(String.format("%.3f", first)).append(" after armor): ").append(bites).append(';');
        z.discard();
        LOG.info(line.toString());
        t.succeed();
    }
}
