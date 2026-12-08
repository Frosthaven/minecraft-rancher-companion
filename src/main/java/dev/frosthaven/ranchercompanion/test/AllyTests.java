package dev.frosthaven.ranchercompanion.test;

import dev.frosthaven.ranchercompanion.RancherCompanion;
import dev.frosthaven.ranchercompanion.combat.Abilities;
import dev.frosthaven.ranchercompanion.combat.Allies;
import dev.frosthaven.ranchercompanion.combat.AllyEffects;
import dev.frosthaven.ranchercompanion.entity.DrekkiEntity;
import dev.frosthaven.ranchercompanion.life.Life;
import dev.frosthaven.ranchercompanion.look.Diet;
import dev.frosthaven.ranchercompanion.trait.Trait;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** Who a drekki's help reaches (combat/Allies) and the one way it is given (combat/AllyEffects): Shane, 2026-12-08,
 *  "anything that affects players should affect nearby guards, citizens, villagers, other drekki, iron golems". */
@GameTestHolder(RancherCompanion.ID)
@PrefixGameTestTemplate(false)
public final class AllyTests {
    private AllyTests() {}

    private static <T extends Mob> T at(GameTestHelper t, EntityType<T> type, DrekkiEntity d, int dx, int dz) {
        T m = type.create(t.getLevel());
        m.moveTo(d.getX() + dx, d.getY(), d.getZ() + dz);
        m.setNoAi(true);
        m.setPersistenceRequired();
        t.getLevel().addFreshEntity(m);
        return m;
    }

    /** a second drekki of the owner's, hatched as the first was (the roster refuses an entity it does not know), beside it */
    private static DrekkiEntity second(GameTestHelper t, ServerPlayer p, DrekkiEntity d) {
        BlockPos h = t.absolutePos(LifeTests.H);
        dev.frosthaven.ranchercompanion.ranch.Nest.putEgg(p, h, dev.frosthaven.ranchercompanion.item.CreativeEggItem.egg(4));
        dev.frosthaven.ranchercompanion.ranch.Nest.hatch(p, h);
        DrekkiEntity o = t.getLevel().getEntitiesOfClass(DrekkiEntity.class, d.getBoundingBox().inflate(30), x -> x != d && p.getUUID().equals(x.owner())).get(0);
        o.moveTo(d.getX() - 1, d.getY(), d.getZ() + 1);
        o.setNoAi(true);
        return o;
    }

    /** the cast of a test: a villager, a wandering trader, an iron golem, a snow golem, the owner's tame wolf and horse, its
     *  other drekki; and what is never an ally: a zombie, an armor stand, the drekki itself, a wolf after its owner */
    @GameTest(template = "floor", timeoutTicks = 40)
    public static void theResolverPicksFriendsNotFoes(GameTestHelper t) {
        ServerPlayer p = LifeTests.player(t);
        DrekkiEntity d = CombatTests.out(t, p, 3, Diet.SEED, Life.Stance.PASSIVE);
        var villager = at(t, EntityType.VILLAGER, d, 2, 0);
        var trader = at(t, EntityType.WANDERING_TRADER, d, -2, 0);
        var golem = at(t, EntityType.IRON_GOLEM, d, 3, 2);
        var snow = at(t, EntityType.SNOW_GOLEM, d, -3, 2);
        var wolf = at(t, EntityType.WOLF, d, 0, 3); wolf.tame(p);
        var horse = at(t, EntityType.HORSE, d, 2, -3); horse.tameWithName(p);
        var zombie = at(t, EntityType.ZOMBIE, d, -2, -3);
        var angry = at(t, EntityType.WOLF, d, 4, 0); angry.setTarget(p);
        var stand = EntityType.ARMOR_STAND.create(t.getLevel()); stand.moveTo(d.getX() + 1, d.getY(), d.getZ() - 1); t.getLevel().addFreshEntity(stand);
        DrekkiEntity other = second(t, p, d);
        for (LivingEntity e : List.<LivingEntity>of(villager, trader, golem, snow, wolf, horse, other))
            t.assertTrue(Allies.is(d, e, Allies.Players.OWNER), e.getType() + " is an ally");
        for (LivingEntity e : List.<LivingEntity>of(zombie, angry, stand, d))
            t.assertFalse(Allies.is(d, e, Allies.Players.OWNER), e.getType() + " is not");
        t.assertTrue(Allies.is(d, p, Allies.Players.OWNER), "its owner");
        List<LivingEntity> near = Allies.near(d, Allies.RANGE, Allies.Players.ANY);
        for (LivingEntity e : List.<LivingEntity>of(villager, golem, other)) t.assertTrue(near.contains(e), "near has " + e.getType());
        t.assertTrue(!near.contains(zombie) && !near.contains(d), "near has neither the zombie nor the drekki");
        t.succeed();
    }

    /** Rejuvenate called by a hurt villager (not a player) heals the villager, an iron golem and another drekki; Steel edge
     *  called by a golem in a fight gives the golem its mob share (an eighth more), never twice from two drekki */
    @GameTest(template = "floor", timeoutTicks = 40)
    public static void abilitiesReachMobAllies(GameTestHelper t) {
        ServerPlayer p = LifeTests.player(t);
        p.moveTo(p.getX() + 30, p.getY(), p.getZ());  /* no player in range: the mobs alone call for help */
        DrekkiEntity root = CombatTests.out(t, p, 3, Diet.ROOT, Life.Stance.PASSIVE);
        var villager = at(t, EntityType.VILLAGER, root, 2, 0);
        var golem = at(t, EntityType.IRON_GOLEM, root, -2, 2);
        villager.setHealth(villager.getMaxHealth() - 10);
        golem.setHealth(golem.getMaxHealth() - 10);
        float v0 = villager.getHealth(), g0 = golem.getHealth();
        root.abilityAt = 0; root.tickCount = 10;
        Abilities.tick(root);
        t.assertTrue(villager.getHealth() >= v0 + Abilities.HEAL - 0.01f && golem.getHealth() >= g0 + Abilities.HEAL - 0.01f, "Rejuvenate healed both: " + villager.getHealth() + ", " + golem.getHealth());
        t.assertTrue(villager.hasEffect(net.minecraft.world.effect.MobEffects.REGENERATION), "and gave Regeneration");
        t.assertTrue(root.abilityAt > 0, "the cooldown runs");
        root.setLook(3, root.line(), Diet.SEED.ordinal(), root.astral(), root.horn());
        var zombie = at(t, EntityType.ZOMBIE, root, 6, 6);
        golem.setTarget(zombie);  /* the golem is in a fight */
        double base = golem.getAttributeValue(Attributes.ATTACK_DAMAGE);
        root.abilityAt = 0;
        Abilities.tick(root);
        t.assertTrue(Abilities.edged(golem) && Math.abs(golem.getAttributeValue(Attributes.ATTACK_DAMAGE) - base * (1 + Abilities.EDGE_MOB)) < 1e-6,
            "Steel edge on the golem: x" + (1 + Abilities.EDGE_MOB) + " (" + base + " to " + golem.getAttributeValue(Attributes.ATTACK_DAMAGE) + ")");
        root.abilityAt = 0;
        Abilities.tick(root);  /* again, as a second Seed drekki would: one modifier id, no stacking */
        t.assertTrue(Math.abs(golem.getAttributeValue(Attributes.ATTACK_DAMAGE) - base * (1 + Abilities.EDGE_MOB)) < 1e-6, "not stacked: " + golem.getAttributeValue(Attributes.ATTACK_DAMAGE));
        zombie.discard();
        t.succeed();
    }

    /** the guarantee for later traits and abilities: an effect written only against AllyEffects (a mark in the entity's
     *  persistent data here) reaches every kind of ally with no ally-specific code, and no foe */
    @GameTest(template = "floor", timeoutTicks = 40)
    public static void aNewEffectReachesEveryAllyKind(GameTestHelper t) {
        ServerPlayer p = LifeTests.player(t);
        DrekkiEntity d = CombatTests.out(t, p, 3, Diet.SEED, Life.Stance.PASSIVE);
        var villager = at(t, EntityType.VILLAGER, d, 2, 0);
        var golem = at(t, EntityType.IRON_GOLEM, d, -2, 2);
        var wolf = at(t, EntityType.WOLF, d, 0, 3); wolf.tame(p);
        var zombie = at(t, EntityType.ZOMBIE, d, -2, -3);
        DrekkiEntity other = second(t, p, d);
        AllyEffects.Effect mark = (by, a) -> a.getPersistentData().putBoolean("rancher_test_mark", true);
        int n = AllyEffects.apply(d, Allies.RANGE, Allies.Players.OWNER, false, mark);
        for (LivingEntity e : List.<LivingEntity>of(villager, golem, wolf, other, p))
            t.assertTrue(e.getPersistentData().getBoolean("rancher_test_mark"), e.getType() + " got the new effect");
        t.assertFalse(zombie.getPersistentData().getBoolean("rancher_test_mark") || d.getPersistentData().getBoolean("rancher_test_mark"), "not the zombie, not the drekki");
        t.assertTrue(n >= 5, "count " + n);
        t.succeed();
    }

    /** a trait's help, triggered by a mob ally: Duck & Cover turns an arrow aimed at a villager, then rests 6 s */
    @GameTest(template = "floor", timeoutTicks = 60)
    public static void duckAndCoverCoversAVillagerOncePerCooldown(GameTestHelper t) {
        ServerPlayer p = LifeTests.player(t);
        DrekkiEntity d = CombatTests.out(t, p, 3, Diet.SEED, Life.Stance.PASSIVE);
        d.life.traits.add(Trait.DUCK_COVER.id); d.syncLife();
        var villager = at(t, EntityType.VILLAGER, d, 3, 0);
        var skel = at(t, EntityType.SKELETON, d, 3, 8);
        float full = villager.getHealth();
        for (int i = 0; i < 2; i++) {
            var arrow = new net.minecraft.world.entity.projectile.Arrow(t.getLevel(), skel, new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.ARROW), null);
            arrow.setPos(villager.getX(), villager.getY() + 1, villager.getZ() + 1.5);
            arrow.shoot(0, 0, -1, 1.5f, 0);
            t.getLevel().addFreshEntity(arrow);
        }
        t.runAfterDelay(30, () -> {
            t.assertTrue(d.life.cooldowns.containsKey(Trait.DUCK_COVER.id), "Duck & Cover was used for the villager");
            t.assertTrue(villager.getHealth() < full, "the second arrow within its 6 s landed (" + villager.getHealth() + ")");
            skel.discard();
            t.succeed();
        });
    }
}
