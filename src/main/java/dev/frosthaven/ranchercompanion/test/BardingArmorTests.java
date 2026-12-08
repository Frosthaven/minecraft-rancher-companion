package dev.frosthaven.ranchercompanion.test;

import dev.frosthaven.ranchercompanion.RancherCompanion;
import dev.frosthaven.ranchercompanion.entity.DrekkiEntity;
import dev.frosthaven.ranchercompanion.item.Barding;
import dev.frosthaven.ranchercompanion.item.BardingEnchants;
import dev.frosthaven.ranchercompanion.life.Life;
import dev.frosthaven.ranchercompanion.life.Vitals;
import dev.frosthaven.ranchercompanion.look.Diet;
import dev.frosthaven.ranchercompanion.trait.Trait;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Husk;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** Barding as armor around the split (spec, Barding as armor; the split itself: GearTests.bardingSplitsEachHit): food
 *  healing's pause after a hit, Draconic Vampirism's cap, and the fights the balance report reads ("barding fight" lines). */
@GameTestHolder(RancherCompanion.ID)
@PrefixGameTestTemplate(false)
public final class BardingArmorTests {
    private BardingArmorTests() {}

    private static final org.slf4j.Logger LOG = org.slf4j.LoggerFactory.getLogger("barding fight");

    private static DrekkiEntity mature(GameTestHelper t, ServerPlayer p) { return CombatTests.out(t, p, 3, Diet.RAW, Life.Stance.PASSIVE); }

    /** food healing waits 5 s after a hit, then runs as before */
    @GameTest(template = "floor", timeoutTicks = 40)
    public static void foodHealingPausesAfterAHit(GameTestHelper t) {
        ServerPlayer p = LifeTests.player(t);
        DrekkiEntity d = mature(t, p);
        d.life.food = 10; d.life.sat = 5;
        d.setHealth(d.getMaxHealth() - 10);
        d.invulnerableTime = 0;
        d.hurt(d.damageSources().generic(), 1);
        float hurt = d.getHealth();
        d.life.stamp = Vitals.now(d) - 40;
        Vitals.update(d);
        t.assertTrue(d.getHealth() - hurt < 1, "2 s after a hit: no food healing (" + hurt + " to " + d.getHealth() + ")");
        d.hurtAt = t.getLevel().getGameTime() - Vitals.HEAL_PAUSE;
        d.life.stamp = Vitals.now(d) - 40;
        Vitals.update(d);
        t.assertTrue(d.getHealth() - hurt >= 3.99f, "5 s on: a full drekki heals 1 every half second again (" + hurt + " to " + d.getHealth() + ")");
        t.succeed();
    }

    /** Draconic Vampirism heals the drekki at most 1 a hit it lands (its owner's share is unchanged: RoamTraitTests) */
    @GameTest(template = "floor", timeoutTicks = 40)
    public static void vampirismHealsTheDrekkiOneAHitAtMost(GameTestHelper t) {
        ServerPlayer p = LifeTests.player(t);
        DrekkiEntity d = mature(t, p);
        d.life.traits.add(Trait.DRACONIC_VAMPIRISM.id);
        d.syncLife();
        Husk z = CombatTests.zombie(t, LifeTests.H.offset(-2, 0, 3));
        z.getAttribute(Attributes.MAX_HEALTH).setBaseValue(200);
        z.setHealth(200);
        d.setHealth(d.getMaxHealth() - 20);
        float before = d.getHealth();
        BardingEnchants.strike(d, z, d.damageSources().mobAttack(d), 40, false);
        t.assertTrue(Math.abs(d.getHealth() - before - 1) < 0.01f, "a hit of 40 heals it 1, not 4: " + (d.getHealth() - before));
        t.succeed();
    }

    /** Barbed Coat on a split hit returns a quarter of the whole hit (the barding's share counts), and the hit still costs
     *  its health share; Point Break on a break: NewTraitTests.pointBreakIsLearnedFromACreeperAndBlastsWhenBardingBreaks */
    @GameTest(template = "floor", timeoutTicks = 40)
    public static void barbedCoatOnASplitHit(GameTestHelper t) {
        ServerPlayer p = LifeTests.player(t);
        DrekkiEntity d = mature(t, p);
        d.life.traits.add(Trait.BARBED_COAT.id);
        d.syncLife();
        d.setBardingItem(GearTests.barding(Barding.IRON));
        Husk z = CombatTests.zombie(t, LifeTests.H.offset(-2, 0, 3));
        z.getAttribute(Attributes.ARMOR).setBaseValue(0);  /* the thorns' 2 whole */
        float full = z.getHealth(), own = d.getHealth();
        d.invulnerableTime = 0;
        d.hurt(d.damageSources().mobAttack(z), 8);
        t.assertTrue(Math.abs(full - z.getHealth() - 2) < 0.01f, "a quarter of the 8 back: " + (full - z.getHealth()));
        t.assertTrue(Math.abs(own - d.getHealth() - 8 * (1 - Barding.IRON.absorbs)) < 0.01f && d.bardingItem().getDamageValue() >= 1, "the drekki paid 2.4, the barding the rest");
        t.succeed();
    }

    /** repeated hits of 3 (a zombie's) on a fed Mature per tier until it is down to its last heart: hits, the health
     *  each costs, the barding's wear; and hits until the barding breaks. Logged for the balance report */
    @GameTest(template = "floor", timeoutTicks = 100, required = false)
    public static void logFightsPerTier(GameTestHelper t) {
        ServerPlayer p = LifeTests.player(t);
        DrekkiEntity d = mature(t, p);
        Husk z = CombatTests.zombie(t, LifeTests.H.offset(-2, 0, 3));
        List<String> out = new ArrayList<>();
        int runs = 20;  /* the wear rounds at random: an average of 20 fights and 20 pieces */
        for (Barding tier : Barding.values()) {
            int hits = 0, worn = 0, toBreak = 0;
            for (int r = 0; r < runs; r++) {
                d.setBardingItem(GearTests.barding(tier));
                d.setHealth(d.getMaxHealth());
                while (d.getHealth() > 2 && hits < 1_000_000) { d.invulnerableTime = 0; d.hurt(d.damageSources().mobAttack(z), 3); hits++; }
                worn += d.bardingItem().isEmpty() ? tier.matureDurability : d.bardingItem().getDamageValue();
                d.setBardingItem(GearTests.barding(tier));
                while (!d.bardingItem().isEmpty() && toBreak < 10_000_000) { d.setHealth(d.getMaxHealth()); d.invulnerableTime = 0; d.hurt(d.damageSources().mobAttack(z), 3); toBreak++; }
            }
            String line = String.format("%s: %.1f hits of 3 to its last heart (48 of 50 health; a heart per %.2f hits), barding wear %.1f of %d; %.1f hits break it (averages of %d)",
                tier, hits / (float) runs, 2 / (3 * (1 - tier.absorbs)), worn / (float) runs, tier.matureDurability, toBreak / (float) runs, runs);
            LOG.info(line);
            out.add(line);
        }
        t.assertTrue(out.size() == Barding.values().length, "");
        t.succeed();
    }

    /** four husks on a well-fed Mature in netherite that does not fight back: with food healing paused it still goes
     *  down (it must be killable); the time is logged */
    @GameTest(template = "floor", timeoutTicks = 2400, required = false)
    public static void fourHusksWearDownAFedNetheriteMature(GameTestHelper t) {
        ServerPlayer p = LifeTests.player(t);
        DrekkiEntity d = mature(t, p);
        d.setBardingItem(new net.minecraft.world.item.ItemStack(dev.frosthaven.ranchercompanion.item.DrekkiItems.BARDING.get(Barding.NETHERITE).get()));
        d.life.food = 10; d.life.sat = 10;
        d.setStaying(true);
        List<Husk> foes = new ArrayList<>();
        for (int i = 0; i < 4; i++) {
            Husk h = t.spawn(EntityType.HUSK, LifeTests.H.offset(i % 2 == 0 ? -3 : 3, 0, i < 2 ? -3 : 3));
            h.setPersistenceRequired();
            foes.add(h);
        }
        long start = t.getTick();
        float[] low = {d.getMaxHealth()};
        t.onEachTick(() -> {
            for (Husk h : foes) if (h.isAlive()) h.setTarget(d);
            d.life.food = 10;  /* kept fed the whole fight */
            low[0] = Math.min(low[0], d.getHealth());
        });
        t.succeedWhen(() -> {
            t.assertTrue(d.getHealth() <= 5, "still at " + d.getHealth());
            LOG.info("four husks: a fed netherite Mature fell from {} to {} in {} s (barding wear {} of {})", d.getMaxHealth(), d.getHealth(),
                (t.getTick() - start) / 20f, d.bardingItem().isEmpty() ? -1 : d.bardingItem().getDamageValue(), Barding.NETHERITE.matureDurability);
            for (Husk h : foes) h.discard();
        });
    }
}
