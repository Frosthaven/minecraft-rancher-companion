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
     *  other drekki; and what is never an ally: a zombie, an armor stand, the drekki itself, a golem after its owner */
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
        var angry = at(t, EntityType.IRON_GOLEM, d, 4, 0); angry.setTarget(p);  /* a golem after its owner: never an ally */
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
        villager.hurt(villager.damageSources().generic(), 10);  /* hurt now: a call for Rejuvenate */
        golem.hurt(golem.damageSources().generic(), 10);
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

    /** abilities help every player in range, PvP on or off (0.10.1's rule) */
    @GameTest(template = "floor", timeoutTicks = 20)
    @SuppressWarnings("removal")
    public static void anAbilityHelpsAnyPlayerWithPvpOn(GameTestHelper t) {
        ServerPlayer p = LifeTests.player(t);
        DrekkiEntity d = CombatTests.out(t, p, 3, Diet.SEED, Life.Stance.PASSIVE);
        ServerPlayer other = t.makeMockServerPlayerInLevel();
        other.moveTo(d.getX() + 2, d.getY(), d.getZ());
        other.setGameMode(net.minecraft.world.level.GameType.SURVIVAL);
        var server = t.getLevel().getServer();
        boolean was = server.isPvpAllowed();
        try {
            for (boolean pvp : new boolean[]{true, false}) {
                server.setPvpAllowed(pvp);
                t.assertTrue(Allies.is(d, other, Allies.Players.ANY), "PvP " + pvp + ": another player is helped by an ability");
                t.assertFalse(Allies.is(d, other, Allies.Players.OWNER), "PvP " + pvp + ": not by a trait (its owner only)");
            }
        } finally { server.setPvpAllowed(was); }
        t.succeed();
    }

    /** Steel edge's bonus comes off after its 5 s */
    @GameTest(template = "floor", timeoutTicks = 200)
    public static void aTimedBonusWearsOff(GameTestHelper t) {
        ServerPlayer p = LifeTests.player(t);
        DrekkiEntity d = CombatTests.out(t, p, 3, Diet.SEED, Life.Stance.PASSIVE);
        var golem = at(t, EntityType.IRON_GOLEM, d, 2, 0);
        Abilities.STEEL_EDGE.apply(d, golem);
        t.assertTrue(Abilities.edged(golem), "on");
        t.runAfterDelay(Abilities.EDGE_TICKS + 10, () -> { t.assertFalse(Abilities.edged(golem), "gone after 5 s"); t.succeed(); });
    }

    /** Rejuvenate's heal reaches one recipient once in 15 s, however many Root drekki cast it; a villager hurt long ago
     *  does not call for it */
    @GameTest(template = "floor", timeoutTicks = 200)
    public static void rejuvenateHealsARecipientOnceIn15Seconds(GameTestHelper t) {
        ServerPlayer p = LifeTests.player(t);
        p.moveTo(p.getX() + 30, p.getY(), p.getZ());
        DrekkiEntity d = CombatTests.out(t, p, 3, Diet.ROOT, Life.Stance.PASSIVE);
        DrekkiEntity e = second(t, p, d);
        e.setLook(3, e.line(), Diet.ROOT.ordinal(), e.astral(), e.horn());
        var villager = at(t, EntityType.VILLAGER, d, 2, 0);
        villager.setHealth(villager.getMaxHealth() - 12);
        d.abilityAt = 0; d.tickCount = 10;
        Abilities.tick(d);
        t.assertTrue(d.abilityAt == 0, "a villager hurt long ago (no recent damage) does not call for Rejuvenate");
        villager.hurt(villager.damageSources().generic(), 1);  /* hurt now */
        float before = villager.getHealth();
        Abilities.tick(d);
        e.abilityAt = 0; e.tickCount = 10;
        Abilities.tick(e);  /* a second Root drekki at once */
        t.assertTrue(Math.abs(villager.getHealth() - before - Abilities.HEAL) < 0.01f, "one heal of 4 from two drekki: " + before + " to " + villager.getHealth());
        t.succeed();
    }

    /** Duck & Cover never turns an ally's own shot: the owner's arrow into the villager lands */
    @GameTest(template = "floor", timeoutTicks = 60)
    public static void duckAndCoverLetsTheOwnersArrowThrough(GameTestHelper t) {
        ServerPlayer p = LifeTests.player(t);
        DrekkiEntity d = CombatTests.out(t, p, 3, Diet.SEED, Life.Stance.PASSIVE);
        d.life.traits.add(Trait.DUCK_COVER.id); d.syncLife();
        var villager = at(t, EntityType.VILLAGER, d, 3, 0);
        float full = villager.getHealth();
        var arrow = new net.minecraft.world.entity.projectile.Arrow(t.getLevel(), p, new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.ARROW), null);
        arrow.setPos(villager.getX(), villager.getY() + 1, villager.getZ() + 1.5);
        arrow.shoot(0, 0, -1, 1.5f, 0);
        t.getLevel().addFreshEntity(arrow);
        t.runAfterDelay(20, () -> {
            t.assertTrue(!d.life.cooldowns.containsKey(Trait.DUCK_COVER.id) && villager.getHealth() < full, "the owner's arrow was not turned (" + villager.getHealth() + ")");
            t.succeed();
        });
    }

    /** Patchwork mends an ally's tool, never a drekki's barding */
    @GameTest(template = "floor", timeoutTicks = 20)
    public static void patchworkLeavesBardingAlone(GameTestHelper t) {
        ServerPlayer p = LifeTests.player(t);
        DrekkiEntity d = CombatTests.out(t, p, 3, Diet.SEED, Life.Stance.PASSIVE);
        d.life.traits.add(Trait.PATCHWORK.id); d.syncLife();
        DrekkiEntity e = second(t, p, d);
        var b = GearTests.barding(dev.frosthaven.ranchercompanion.item.Barding.WOOD);
        t.assertFalse(dev.frosthaven.ranchercompanion.trait.Effects.patch(b, e), "a sibling's barding is not patched");
        var sword = new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.IRON_SWORD);
        var golem = at(t, EntityType.IRON_GOLEM, d, 2, 0);
        t.assertTrue(dev.frosthaven.ranchercompanion.trait.Effects.patch(sword, golem), "an ally's tool is");
        t.succeed();
    }

    /** Frost Strider on the server: an unridden horse near the holder walks on powder snow; ridden by a player, the
     *  rider's game answers (false), so the server says the same */
    @GameTest(template = "floor", timeoutTicks = 20)
    public static void aMountAPlayerSteersIsLeftToItsRidersGame(GameTestHelper t) {
        ServerPlayer p = LifeTests.player(t);
        DrekkiEntity d = CombatTests.out(t, p, 3, Diet.SEED, Life.Stance.PASSIVE);
        d.life.traits.add(Trait.FROST_STRIDER.id); d.syncLife();
        var horse = at(t, EntityType.HORSE, d, 2, 0); horse.tameWithName(p); horse.setNoAi(false);
        t.assertTrue(dev.frosthaven.ranchercompanion.trait.RoamTraits.near(horse, Trait.FROST_STRIDER), "an unridden horse: yes");
        horse.equipSaddle(new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.SADDLE), null);
        p.startRiding(horse, true);
        t.assertTrue(horse.getControllingPassenger() == p, "setup: ridden and steered by the player");
        t.assertFalse(dev.frosthaven.ranchercompanion.trait.RoamTraits.near(horse, Trait.FROST_STRIDER), "ridden: no (the rider's game decides)");
        p.stopRiding();
        t.succeed();
    }

    /** a colony drekki's citizens are its own colony's only (the colony hook stood in: a villager as a citizen of colony 7) */
    @GameTest(template = "floor", timeoutTicks = 20)
    public static void aColonyDrekkiHelpsOnlyItsOwnColony(GameTestHelper t) {
        ServerPlayer p = LifeTests.player(t);
        DrekkiEntity d = CombatTests.out(t, p, 3, Diet.SEED, Life.Stance.PASSIVE);
        var villager = at(t, EntityType.VILLAGER, d, 2, 0);
        var hook = dev.frosthaven.ranchercompanion.ranch.ColonyRules.citizenColony;
        var e = dev.frosthaven.ranchercompanion.ranch.Ranch.roster(t.getLevel().getServer()).get(d.drekkiId());
        int was = e.colony;
        try {
            dev.frosthaven.ranchercompanion.ranch.ColonyRules.citizenColony = x -> x == villager ? 7 : -1;
            t.assertTrue(Allies.is(d, villager, Allies.Players.ANY), "out with its owner: any colony's citizen");
            e.colony = 5;
            d.setColonyWork();
            t.assertFalse(Allies.is(d, villager, Allies.Players.ANY), "at work for colony 5: not colony 7's citizen");
            e.colony = 7;
            t.assertTrue(Allies.is(d, villager, Allies.Players.ANY), "its own colony's citizen");
        } finally {
            dev.frosthaven.ranchercompanion.ranch.ColonyRules.citizenColony = hook;
            e.colony = was;
            d.setStaying(false);
        }
        t.succeed();
    }

    /** Draconic Vampirism for allies: a golem's own hit heals it a tenth; the owner's as before; a non-ally nothing; five
     *  allies at once share one 2 health a second from the drekki */
    @GameTest(template = "floor", timeoutTicks = 100)
    public static void vampirismReachesAlliesFromOneSharedAllowance(GameTestHelper t) {
        ServerPlayer p = LifeTests.player(t);
        DrekkiEntity d = CombatTests.out(t, p, 3, Diet.RAW, Life.Stance.PASSIVE);
        d.life.traits.add(Trait.DRACONIC_VAMPIRISM.id); d.syncLife();
        dev.frosthaven.ranchercompanion.trait.RoamTraits.resetAllowance(d.getUUID());
        var dummy = at(t, EntityType.HUSK, d, 0, 6);
        dummy.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.MAX_HEALTH).setBaseValue(2000); dummy.setHealth(2000);
        dummy.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.ARMOR).setBaseValue(0);  /* the whole hit counts */
        var golem = at(t, EntityType.IRON_GOLEM, d, 2, 0);
        golem.setHealth(golem.getMaxHealth() - 30);
        float g0 = golem.getHealth();
        dummy.invulnerableTime = 0;
        dummy.hurt(dummy.damageSources().mobAttack(golem), 10);
        t.assertTrue(Math.abs(golem.getHealth() - g0 - 1) < 0.01f, "the golem's hit of 10 heals it 1: " + (golem.getHealth() - g0));
        p.setHealth(10);
        dummy.invulnerableTime = 0;
        dummy.hurt(dummy.damageSources().playerAttack(p), 5);
        t.assertTrue(Math.abs(p.getHealth() - 10.5f) < 0.01f, "its owner's hit of 5 heals 0.5, as before: " + p.getHealth());
        var stranger = at(t, EntityType.ZOMBIE, d, -2, 0);
        stranger.setHealth(stranger.getMaxHealth() - 10);
        float z0 = stranger.getHealth();
        var villager = at(t, EntityType.VILLAGER, d, -3, 2);
        villager.hurt(villager.damageSources().mobAttack(stranger), 5);
        t.assertTrue(stranger.getHealth() == z0, "a zombie (no ally) heals nothing");
        /* five golems hitting every tick of three seconds: at most 2 health a second among them all */
        java.util.List<net.minecraft.world.entity.animal.IronGolem> five = new java.util.ArrayList<>();
        for (int i = 0; i < 5; i++) { var g = at(t, EntityType.IRON_GOLEM, d, -2 + i, -2); g.setHealth(10); five.add(g); }
        dev.frosthaven.ranchercompanion.trait.RoamTraits.resetAllowance(d.getUUID());
        int[] ticks = {0};
        t.onEachTick(() -> {
            if (ticks[0]++ >= 60) return;
            for (var g : five) { dummy.invulnerableTime = 0; dummy.setHealth(2000); dummy.hurt(dummy.damageSources().mobAttack(g), 20); }
        });
        t.runAfterDelay(62, () -> {
            float healed = 0;
            for (var g : five) healed += g.getHealth() - 10;
            t.assertTrue(healed > 3.9f && healed <= 6.01f, "three seconds of five golems: at most 2 a second in all (with the window's edges): " + healed);
            t.succeed();
        });
    }
}
