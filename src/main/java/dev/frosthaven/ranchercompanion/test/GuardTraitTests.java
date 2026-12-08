package dev.frosthaven.ranchercompanion.test;

import dev.frosthaven.ranchercompanion.compat.minecolonies.ColonyTestKit;
import dev.frosthaven.ranchercompanion.entity.DrekkiEntity;
import dev.frosthaven.ranchercompanion.item.DrekkiItems;
import dev.frosthaven.ranchercompanion.look.Astral;
import dev.frosthaven.ranchercompanion.ranch.ColonyRules;
import dev.frosthaven.ranchercompanion.ranch.Roster;
import dev.frosthaven.ranchercompanion.trait.Trait;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.monster.Husk;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * What the fight traits do for a drekki at a colony guard job (the traits-at-jobs report, 2026-12-07), as the code is
 * now: its owner is a fake player (never online, as an owner who logged off). A husk fights the guard. Barbed Coat hits
 * back and Point Break blasts when its barding breaks, owner or not; Provoke and Marked act only on a mob its owner's
 * whistle ordered it at, which a colony guard never has; Fade has no one to pass the mob to; and nothing is learned at
 * work (the learner is the owner's checked-out drekki only). Namespace rancher_colonies (-PcolonyTests).
 */
@GameTestHolder("rancher_colonies")
@PrefixGameTestTemplate(false)
public final class GuardTraitTests {
    private GuardTraitTests() {}

    /** thorns damage taken by these entities (Barbed Coat's hit back) */
    static final Set<UUID> THORNED = ConcurrentHashMap.newKeySet(), WATCHED = ConcurrentHashMap.newKeySet();
    private static boolean listening;

    static synchronized void watch(UUID id) {
        if (!listening) {
            NeoForge.EVENT_BUS.addListener(LivingDamageEvent.Post.class, e -> {
                if (WATCHED.contains(e.getEntity().getUUID()) && e.getSource().is(DamageTypes.THORNS)) THORNED.add(e.getEntity().getUUID());
            });
            listening = true;
        }
        WATCHED.add(id);
    }

    @GameTest(template = "floor", timeoutTicks = 400, batch = "guard_traits")
    public static void aGuardsFightTraitsAtWork(GameTestHelper t) {
        if (ColonyJobTests.skip(t)) return;
        ColonyJobTests.Colony k = ColonyJobTests.colony(t, "TraitGuard", Astral.LUNAR, 3, false, 5);
        DrekkiEntity d = k.d();
        Roster.Entry e = ColonyJobTests.entry(t, d);
        ColonyTestKit.hire(k.p(), k.hutPos(), d);
        t.assertTrue(e.where == Roster.Where.WORK && e.role == ColonyRules.GUARD, "setup: a colony guard (" + ColonyTestKit.why(k.p(), k.hutPos(), d) + ")");
        for (Trait tr : new Trait[]{Trait.BARBED_COAT, Trait.POINT_BREAK, Trait.PROVOKE, Trait.MARKED, Trait.FADE}) d.life.traits.add(tr.id);
        d.syncLife();
        ItemStack barding = new ItemStack(DrekkiItems.BARDING.get(dev.frosthaven.ranchercompanion.item.Barding.LEATHER).get());
        barding.setDamageValue(barding.getMaxDamage() - 1);  /* one more hit breaks it: Point Break */
        d.setBardingItem(barding);
        d.setHealth(d.getMaxHealth() / 2 - 1);  /* at half health: a hit would teach Fade to a drekki out with its owner */
        Husk husk = EntityType.HUSK.create(t.getLevel());
        husk.moveTo(d.getX() + 1.5, d.getY(), d.getZ());
        t.getLevel().addFreshEntity(husk);
        watch(husk.getUUID());
        husk.setTarget(d);
        /* one sure breaking hit from the husk (barding as armor: a husk's 3 costs leather only 0.41 durability, rounded at
           random, so its own first hit broke it 41% of the time): 8 puts 4.4 into the barding, 1.1 durability */
        d.invulnerableTime = 0;
        d.hurt(d.damageSources().mobAttack(husk), 8);
        t.runAtTickTime(300, () -> {
            try {
                t.assertTrue(d.ownerPlayer() == null, "its owner is not online");
                t.assertTrue(THORNED.contains(husk.getUUID()) || !husk.isAlive(), "Barbed Coat: the husk's hit came back as thorns");
                t.assertTrue(d.life.cooldowns.containsKey(Trait.POINT_BREAK.id), "Point Break: the barding broke and the blast went off (cooldown set)");
                t.assertTrue(d.ordered == null, "a colony guard has no whistle order");
                t.assertFalse(husk.isAlive() && husk.hasEffect(MobEffects.GLOWING), "Marked: no glow without an order");
                t.assertFalse(d.life.cooldowns.containsKey(Trait.PROVOKE.id), "Provoke: never used without an order");
                t.assertFalse(d.life.cooldowns.containsKey(Trait.FADE.id), "Fade: nobody to hand the husk to (its owner away), not spent");
                t.assertTrue(d.life.progress.isEmpty() && d.life.offer == null, "nothing learned or counted at work: " + d.life.progress);
                t.succeed();
            } finally { if (husk.isAlive()) husk.discard(); ColonyJobTests.done(t, k); }
        });
    }
}
