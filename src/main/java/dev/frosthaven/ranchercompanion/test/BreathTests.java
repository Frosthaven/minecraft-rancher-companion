package dev.frosthaven.ranchercompanion.test;

import dev.frosthaven.ranchercompanion.RancherCompanion;
import dev.frosthaven.ranchercompanion.combat.Abilities;
import dev.frosthaven.ranchercompanion.entity.DrekkiEntity;
import dev.frosthaven.ranchercompanion.life.Life;
import dev.frosthaven.ranchercompanion.look.Diet;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Husk;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** The Elemental breath as a channel (Shane, 2026-12-08; spec, Combat): BREATH_HITS hits BREATH_EVERY ticks apart, each
 *  whole, to whatever is in the cone at that tick. */
@GameTestHolder(RancherCompanion.ID)
@PrefixGameTestTemplate(false)
public final class BreathTests {
    private BreathTests() {}

    private static Husk target(GameTestHelper t, DrekkiEntity d, double dx, double dz) {
        Husk h = MatureTests.EntityAt.husk(t, d, dx, dz);
        h.getAttribute(Attributes.MAX_HEALTH).setBaseValue(500);
        h.setHealth(500);
        return h;
    }

    /** one in the cone all along takes the whole breath (a ball's hurt cooldown just before eats nothing); one that walks
     *  in takes the hits from then; one that walks out takes them only until then */
    @GameTest(template = "floor", timeoutTicks = 120)
    public static void theBreathHitsWhileATargetIsInItsCone(GameTestHelper t) {
        ServerPlayer p = LifeTests.player(t);
        DrekkiEntity d = CombatTests.out(t, p, 3, Diet.COOKED, Life.Stance.AGGRESSIVE);
        d.setNoAi(true);
        d.setYRot(-90); d.yBodyRot = -90; d.yHeadRot = -90;  /* facing +x */
        Husk stays = target(t, d, 2, 0), comes = target(t, d, -3, 0), goes = target(t, d, 3, 1);
        t.runAfterDelay(Abilities.BREATH_AT - 2, () -> stays.invulnerableTime = 20);  /* a ball landed just before the first hit */
        float tick = Abilities.breathTick(d);
        d.breathIn = Abilities.BREATH_LEN;
        t.runAfterDelay(Abilities.BREATH_AT + Abilities.BREATH_EVERY / 2 + 1, () -> comes.moveTo(d.getX() + 2.5, d.getY(), d.getZ() + 0.5));
        t.runAfterDelay(Abilities.BREATH_AT + Abilities.BREATH_EVERY + Abilities.BREATH_EVERY / 2 + 1, () -> goes.moveTo(d.getX() - 3, d.getY(), d.getZ()));
        t.runAfterDelay(Abilities.BREATH_LEN + 3, () -> {
            float a = 500 - stays.getHealth(), b = 500 - comes.getHealth(), c = 500 - goes.getHealth();
            t.assertTrue(Math.abs(a - tick * Abilities.BREATH_HITS) < 0.01f, "all " + Abilities.BREATH_HITS + " hits of " + tick + " whole: " + a);
            t.assertTrue(Math.abs(b - tick * (Abilities.BREATH_HITS - 1)) < 0.01f, "walked in after the first: " + b);
            t.assertTrue(Math.abs(c - tick * 2) < 0.01f, "walked out after the second: " + c);
            t.assertTrue(d.breathIn == 0, "the breath is over");
            t.succeed();
        });
    }

    /** told to be Passive mid-breath, it breathes no more; a villager in the cone and a husk behind a wall take nothing */
    @GameTest(template = "floor", timeoutTicks = 120)
    public static void theBreathStopsWhenToldAndSparesFriendsAndWalls(GameTestHelper t) {
        ServerPlayer p = LifeTests.player(t);
        DrekkiEntity d = CombatTests.out(t, p, 3, Diet.COOKED, Life.Stance.AGGRESSIVE);
        d.setNoAi(true);
        d.setYRot(-90); d.yBodyRot = -90; d.yHeadRot = -90;
        Husk front = target(t, d, 2, 0), walled = target(t, d, 3, 1.2);
        var villager = net.minecraft.world.entity.EntityType.VILLAGER.create(t.getLevel());
        villager.moveTo(d.getX() + 2, d.getY(), d.getZ() - 1); villager.setNoAi(true); t.getLevel().addFreshEntity(villager);
        var wall = net.minecraft.core.BlockPos.containing(d.getX() + 2, d.getY(), d.getZ() + 1.2);
        t.getLevel().setBlockAndUpdate(wall, net.minecraft.world.level.block.Blocks.STONE.defaultBlockState());
        t.getLevel().setBlockAndUpdate(wall.above(), net.minecraft.world.level.block.Blocks.STONE.defaultBlockState());
        float vFull = villager.getHealth();
        d.breathIn = Abilities.BREATH_LEN;
        t.runAfterDelay(Abilities.BREATH_AT + 2, () -> d.life.stance = Life.Stance.PASSIVE);  /* after the first hit */
        t.runAfterDelay(Abilities.BREATH_LEN + 3, () -> {
            float tick = Abilities.breathTick(d);
            t.assertTrue(Math.abs(500 - front.getHealth() - tick) < 0.01f, "one hit, then none after Passive: " + (500 - front.getHealth()));
            t.assertTrue(walled.getHealth() == 500, "not through the wall: " + walled.getHealth());
            t.assertTrue(villager.getHealth() == vFull, "not the villager");
            t.getLevel().setBlockAndUpdate(wall, net.minecraft.world.level.block.Blocks.AIR.defaultBlockState());
            t.getLevel().setBlockAndUpdate(wall.above(), net.minecraft.world.level.block.Blocks.AIR.defaultBlockState());
            t.succeed();
        });
    }
}
