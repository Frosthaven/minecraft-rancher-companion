package dev.frosthaven.ranchercompanion.test;

import dev.frosthaven.ranchercompanion.combat.Abilities;
import dev.frosthaven.ranchercompanion.compat.minecolonies.ColonyTestKit;
import dev.frosthaven.ranchercompanion.look.Astral;
import dev.frosthaven.ranchercompanion.look.Diet;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** A drekki's abilities for a MineColonies citizen (combat/Allies through ColonyRules.citizenColony; colony run):
 *  Steel edge's mob share on a citizen in a fight, Rejuvenate called by a hurt citizen. */
@GameTestHolder("rancher_colonies")
@PrefixGameTestTemplate(false)
public final class ColonyAllyTests {
    private ColonyAllyTests() {}

    @GameTest(template = "floor", timeoutTicks = 200, batch = "colony_allies")
    public static void aCitizenIsAnAlly(GameTestHelper t) {
        if (ColonyJobTests.skip(t)) return;
        ColonyJobTests.Colony k = ColonyJobTests.colony(t, "Allies", Astral.SOLAR, 3, false, 5);
        try {
            var d = k.d();
            d.setLook(3, d.line(), Diet.SEED.ordinal(), d.astral(), d.horn());
            k.p().moveTo(k.p().getX() + 40, k.p().getY(), k.p().getZ());  /* no player near: the citizen calls */
            Object data = ColonyTestKit.citizen(k.c(), t.getLevel(), d.blockPosition().offset(2, 0, 0));
            LivingEntity c = ColonyTestKit.citizenEntity(data);
            t.assertTrue(c != null, "a citizen spawned");
            t.assertTrue(dev.frosthaven.ranchercompanion.combat.Allies.is(d, c, dev.frosthaven.ranchercompanion.combat.Allies.Players.ANY), "the citizen is an ally");
            var zombie = net.minecraft.world.entity.EntityType.ZOMBIE.create(t.getLevel());
            zombie.moveTo(d.getX() + 6, d.getY(), d.getZ()); zombie.setNoAi(true); t.getLevel().addFreshEntity(zombie);
            zombie.getAttribute(Attributes.ARMOR).setBaseValue(0);  /* a hit counts whole (Vampirism below) */
            c.setLastHurtByMob(zombie);  /* in a fight */
            double base = c.getAttributeValue(Attributes.ATTACK_DAMAGE);
            d.abilityAt = 0; d.tickCount = 10;
            Abilities.tick(d);
            t.assertTrue(Abilities.edged(c) && Math.abs(c.getAttributeValue(Attributes.ATTACK_DAMAGE) - base * (1 + Abilities.EDGE_MOB)) < 1e-6,
                "Steel edge on the citizen: x" + (1 + Abilities.EDGE_MOB) + " (" + base + " to " + c.getAttributeValue(Attributes.ATTACK_DAMAGE) + ")");
            d.setLook(3, d.line(), Diet.ROOT.ordinal(), d.astral(), d.horn());
            c.setHealth(c.getMaxHealth() - 8);
            float before = c.getHealth();
            d.abilityAt = 0;
            Abilities.tick(d);
            t.assertTrue(c.getHealth() >= before + Abilities.HEAL - 0.01f, "Rejuvenate called by the hurt citizen healed it: " + before + " to " + c.getHealth());
            /* Draconic Vampirism: a citizen's own hit heals it a tenth (the hit given straight: the colony test world runs no
               guard's attack; a Knight's hit is MineColonies' GUARD damage source with the citizen as its entity, the same event) */
            d.life.traits.add(dev.frosthaven.ranchercompanion.trait.Trait.DRACONIC_VAMPIRISM.id); d.syncLife();
            dev.frosthaven.ranchercompanion.trait.RoamTraits.resetAllowance(d.getUUID());
            c.setHealth(c.getMaxHealth() - 5);
            float c0 = c.getHealth();
            zombie.invulnerableTime = 0;
            zombie.hurt(t.getLevel().damageSources().mobAttack(c), 8);
            t.assertTrue(Math.abs(c.getHealth() - c0 - 0.8f) < 0.01f, "the citizen's hit of 8 heals it 0.8: " + (c.getHealth() - c0));
            zombie.discard();
            t.succeed();
        } finally { ColonyJobTests.done(t, k); }
    }
}
