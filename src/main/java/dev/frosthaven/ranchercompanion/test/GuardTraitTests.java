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
                /* a hut with no citizen guard in a fight: the mob it fights is its order (0.11.17) */
                t.assertTrue(!husk.isAlive() || d.ordered == husk, "a colony guard's fight is its order: " + d.ordered);
                t.assertTrue(!husk.isAlive() || husk.hasEffect(MobEffects.GLOWING), "Marked: the mob it fights glows");
                t.assertTrue(!husk.isAlive() || d.life.cooldowns.containsKey(Trait.PROVOKE.id), "Provoke: used on the mob it fights (unless the blast and thorns killed it first)");
                t.assertFalse(d.life.cooldowns.containsKey(Trait.FADE.id), "Fade: nobody to hand the husk to (its owner away), not spent");
                t.assertTrue(d.life.progress.isEmpty() && d.life.offer == null, "nothing learned or counted at work: " + d.life.progress);
                t.succeed();
            } finally { if (husk.isAlive()) husk.discard(); ColonyJobTests.done(t, k); }
        });
    }

    /** a citizen guard's fight is read from its threat table: the mob it fights is the one a guard drekki of its hut is
     *  sent at (ColonyGuards.order). Here the citizen is asked directly, not through the hut's roster */
    @GameTest(template = "floor", timeoutTicks = 200, batch = "guard_order")
    public static void aGuardDrekkiReadsACitizenGuardsTarget(GameTestHelper t) {
        if (ColonyJobTests.skip(t)) return;
        ColonyJobTests.Colony k = ColonyJobTests.colony(t, "OrderGuard", Astral.LUNAR, 3, false, 5);
        DrekkiEntity d = k.d();
        ColonyTestKit.hire(k.p(), k.hutPos(), d);
        Husk husk = EntityType.HUSK.create(t.getLevel());
        husk.moveTo(d.getX() + 4, d.getY(), d.getZ());
        husk.setNoAi(true);
        t.getLevel().addFreshEntity(husk);
        Object citizen = ColonyTestKit.citizen(k.c(), t.getLevel(), t.absolutePos(new BlockPos(11, 1, 1)));
        t.runAfterDelay(40, () -> {
            try {
                t.assertTrue(ColonyTestKit.citizenEntity(citizen) != null, "setup: the citizen is in the world");
                t.assertTrue(ColonyTestKit.threatenAndRead(d, citizen, husk) == husk, "the citizen's fight is read as the drekki's order");
                t.succeed();
            } finally { husk.discard(); ColonyJobTests.done(t, k); }
        });
    }

    /** two guard drekki, one with Marked: the mob the marker fights is the marked mob, and the other guard goes for it
     *  too, though another mob stands nearer to it */
    @GameTest(template = "floor", timeoutTicks = 300, batch = "guard_marked_focus")
    public static void guardsGoForTheMarkedMob(GameTestHelper t) {
        if (ColonyJobTests.skip(t)) return;
        ColonyJobTests.Colony k = ColonyJobTests.colony(t, "MarkGuard", Astral.LUNAR, 3, false, 5);   /* a guard needs a night eye; its Marked is given below */
        DrekkiEntity marker = k.d();
        ColonyTestKit.hire(k.p(), k.hutPos(), marker);
        DrekkiEntity other = second(t, k, "MarkGuardB");
        t.assertTrue(ColonyJobTests.entry(t, marker).where == Roster.Where.WORK && marker.isAlive(), "setup: the marker is still a guard: where " + ColonyJobTests.entry(t, marker).where + " alive " + marker.isAlive() + " removed " + marker.getRemovalReason() + " live same " + (dev.frosthaven.ranchercompanion.ranch.Ranch.liveOf(marker.drekkiId()) == marker) + " at " + marker.position() + " health " + marker.getHealth());
        marker.life.traits.add(Trait.MARKED.id); marker.syncLife();
        Husk far = EntityType.HUSK.create(t.getLevel()), near = EntityType.HUSK.create(t.getLevel());
        for (Husk h : new Husk[]{far, near}) { h.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.MAX_HEALTH).setBaseValue(400); h.setHealth(400); h.setNoAi(true); }
        far.moveTo(marker.getX() + 2, marker.getY(), marker.getZ() - 6);
        near.moveTo(other.getX() + 1.5, other.getY(), other.getZ() + 1.5);
        t.getLevel().addFreshEntity(far); t.getLevel().addFreshEntity(near);
        t.runAfterDelay(20, () -> { marker.setTarget(far); marker.ordered = far; });
        t.runAtTickTime(200, () -> {
            try {
                t.assertTrue(ColonyJobTests.entry(t, other).where == Roster.Where.WORK, "setup: the second drekki is a guard too (" + ColonyTestKit.why(k.p(), k.hutPos(), other) + ")");
                t.assertTrue(marker.ordered == far, "the marker keeps its mob: " + marker.ordered);
                t.assertTrue(far.hasEffect(MobEffects.GLOWING), "the marked mob glows (holder listed " + dev.frosthaven.ranchercompanion.trait.Traits.holders(Trait.MARKED).contains(marker) + ", traits " + marker.life.traits + ", far alive " + far.isAlive() + ", effects " + far.getActiveEffects() + ", marker asleep " + marker.isSleepingLoop() + ", live same " + (dev.frosthaven.ranchercompanion.ranch.Ranch.liveOf(marker.drekkiId()) == marker) + ", live " + dev.frosthaven.ranchercompanion.ranch.Ranch.liveOf(marker.drekkiId()) + ", removed " + marker.isRemoved() + ", ghost " + marker.life.ghost + ", holders " + dev.frosthaven.ranchercompanion.trait.Traits.holders(Trait.MARKED).size() + ")");
                t.assertTrue(other.getTarget() == far && other.ordered == far, "the other guard goes for the marked mob, not the nearer one: far " + far.getId() + " near " + near.getId() + " | " + ColonyTestKit.orderInfo(other));
                t.succeed();
            } finally { far.discard(); near.discard(); ColonyJobTests.done(t, k); }
        });
    }

    /** a guard drekki with Provoke ready goes for the mob that is after another drekki, and holds it */
    @GameTest(template = "floor", timeoutTicks = 300, batch = "guard_provoke_pull")
    public static void aProvokeGuardPullsAMobOffAnother(GameTestHelper t) {
        if (ColonyJobTests.skip(t)) return;
        ColonyJobTests.Colony k = ColonyJobTests.colony(t, "PullGuard", Astral.LUNAR, 3, false, 5);
        DrekkiEntity tank = k.d();
        ColonyTestKit.hire(k.p(), k.hutPos(), tank);
        DrekkiEntity other = second(t, k, "PullGuardB");
        t.assertTrue(ColonyJobTests.entry(t, tank).where == Roster.Where.WORK && tank.isAlive(), "setup: the Provoke guard is still a guard");
        tank.life.traits.add(Trait.PROVOKE.id); tank.syncLife();
        Husk husk = EntityType.HUSK.create(t.getLevel());
        husk.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.MAX_HEALTH).setBaseValue(400); husk.setHealth(400);
        husk.moveTo(other.getX() + 1.5, other.getY(), other.getZ());
        t.getLevel().addFreshEntity(husk);
        husk.setTarget(other);
        boolean[] pulled = {false};
        t.onEachTick(() -> { if (husk.isAlive() && husk.getTarget() == tank && dev.frosthaven.ranchercompanion.trait.FightTraits.held(tank) == husk) pulled[0] = true; });
        t.runAtTickTime(240, () -> {
            try {
                t.assertTrue(tank.life.cooldowns.containsKey(Trait.PROVOKE.id), "Provoke was used");
                t.assertTrue(pulled[0], "the mob that was after the other drekki turned on the Provoke guard");
                t.succeed();
            } finally { husk.discard(); ColonyJobTests.done(t, k); }
        });
    }

    /** a second guard drekki at a guard tower of its own (a level 1 tower takes one drekki), with an owner of its own, an
     *  officer of the colony: a second check out by the first owner would take the first off its duty */
    private static DrekkiEntity second(GameTestHelper t, ColonyJobTests.Colony k, String owner) {
        net.minecraft.server.level.ServerPlayer p = ColonyJobTests.player(t, owner);
        ColonyTestKit.officer(k.c(), p);
        BlockPos rel = new BlockPos(7, 1, 12);
        DrekkiEntity d = ColonyJobTests.mature(t, p, Astral.LUNAR, rel.offset(1, 0, -1));
        BlockPos tower = t.absolutePos(rel);
        ColonyTestKit.guardTower(t.getLevel(), k.c(), tower, 1);
        ColonyTestKit.hire(p, tower, d);
        t.assertTrue(ColonyJobTests.entry(t, d).where == Roster.Where.WORK, "setup: the second drekki is a guard too (" + ColonyTestKit.why(p, tower, d) + ")");
        return d;
    }
}
