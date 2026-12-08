package dev.frosthaven.ranchercompanion.test;

import dev.frosthaven.ranchercompanion.RancherCompanion;
import dev.frosthaven.ranchercompanion.combat.RangedMoves;
import dev.frosthaven.ranchercompanion.entity.DrekkiEntity;
import dev.frosthaven.ranchercompanion.item.Barding;
import dev.frosthaven.ranchercompanion.life.Life;
import dev.frosthaven.ranchercompanion.look.Astral;
import dev.frosthaven.ranchercompanion.look.Diet;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.monster.Husk;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * A ranged drekki's footwork (combat/RangedMoves; Shane, 2026-12-07): it throws from 12 to 14 blocks, backs off from a
 * near target to a safe spot only, and a Cooked one dashes in to breathe. Husks stand in for zombies (same stats, no
 * burning by day). Layouts on the 33 by 33 "field"; distances are checked with tolerances.
 */
@GameTestHolder(RancherCompanion.ID)
@PrefixGameTestTemplate(false)
public final class RangedMoveTests {
    private RangedMoveTests() {}

    private static final Logger LOG = LoggerFactory.getLogger("combat balance");
    static final BlockPos MID = new BlockPos(16, 1, 16);

    /** a stone floor over the field and a 2-high rim */
    static void arena(GameTestHelper t) {
        for (int x = 0; x < 33; x++) for (int z = 0; z < 33; z++) {
            t.setBlock(new BlockPos(x, 0, z), Blocks.STONE);
            for (int y = 1; y <= 2; y++) t.setBlock(new BlockPos(x, y, z), x == 0 || z == 0 || x == 32 || z == 32 ? Blocks.STONE : Blocks.AIR);
        }
    }

    /** a checked-out Mature of this diet (a day eye, in daylight), Passive (it fights only its order), its owner at `owner` */
    static DrekkiEntity drekki(GameTestHelper t, ServerPlayer p, Diet diet, BlockPos at, BlockPos owner) { return drekki(t, p, diet, at, owner, false); }

    /** onDuty: at an employed guard's walking base (ColonyRules.GUARD_PACE, the colonist's; review 2026-12-08), its
     *  footwork's factors on top as on duty */
    static DrekkiEntity drekki(GameTestHelper t, ServerPlayer p, Diet diet, BlockPos at, BlockPos owner, boolean onDuty) {
        t.getLevel().setDayTime(6000);
        DrekkiEntity d = CombatTests.out(t, p, 3, diet, Life.Stance.PASSIVE);
        d.setLook(3, d.line(), diet.ordinal(), Astral.SOLAR, d.horn());
        d.applyStageHealth(true);
        d.abilityAt = Long.MAX_VALUE;  /* no breath unless a test readies it */
        if (onDuty) d.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.MOVEMENT_SPEED).addTransientModifier(new net.minecraft.world.entity.ai.attributes.AttributeModifier(
            net.minecraft.resources.ResourceLocation.fromNamespaceAndPath(RancherCompanion.ID, "test_guard_pace"), dev.frosthaven.ranchercompanion.ranch.ColonyRules.GUARD_PACE / 0.25 - 1,
            net.minecraft.world.entity.ai.attributes.AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
        p.moveTo(t.absoluteVec(owner.getCenter()));
        d.moveTo(t.absoluteVec(at.getBottomCenter()));
        return d;
    }

    static Husk husk(GameTestHelper t, BlockPos at, boolean ai) {
        Husk h = t.spawn(EntityType.HUSK, at);
        h.setNoAi(!ai);
        h.setPersistenceRequired();
        return h;
    }

    static void order(DrekkiEntity d, Husk h) { d.ordered = h; d.setTarget(h); }

    static double flat(DrekkiEntity d, Husk h) { return Math.hypot(d.getX() - h.getX(), d.getZ() - h.getZ()); }

    @GameTest(template = "field", timeoutTicks = 600)
    public static void itThrowsFromTwelveToFourteenBlocks(GameTestHelper t) { throwsFromTwelve(t, false); }

    @GameTest(template = "field", timeoutTicks = 600)
    public static void anOnDutyGuardThrowsFromTwelveToFourteenBlocks(GameTestHelper t) { throwsFromTwelve(t, true); }

    private static void throwsFromTwelve(GameTestHelper t, boolean onDuty) {
        arena(t);
        ServerPlayer p = LifeTests.player(t);
        DrekkiEntity d = drekki(t, p, Diet.ROOT, new BlockPos(16, 1, 3), MID, onDuty);
        Husk h = husk(t, new BlockPos(16, 1, 30), false);
        h.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.MAX_HEALTH).setBaseValue(100);
        h.setHealth(100);
        order(d, h);
        double[] closest = {99}, firstHitAt = {-1};
        t.onEachTick(() -> {
            if (!h.isAlive()) return;
            closest[0] = Math.min(closest[0], flat(d, h));
            if (firstHitAt[0] < 0 && h.getHealth() < 100) firstHitAt[0] = flat(d, h);
        });
        t.succeedWhen(() -> {
            t.assertTrue(h.getHealth() <= 100 - 3 * 3, "three balls landed (health " + h.getHealth() + ")");
            t.assertTrue(firstHitAt[0] >= 10 && firstHitAt[0] <= 14.6, "the first ball came from 10 to 14.6 blocks: " + firstHitAt[0]);
            t.assertTrue(closest[0] >= 10, "it never came under 10 blocks: " + closest[0]);
        });
    }

    @GameTest(template = "field", timeoutTicks = 800)
    public static void aZombieThatWalksUpIsLeftBehind(GameTestHelper t) { leftBehind(t, false); }

    @GameTest(template = "field", timeoutTicks = 800)
    public static void anOnDutyGuardLeavesAZombieBehind(GameTestHelper t) { leftBehind(t, true); }

    private static void leftBehind(GameTestHelper t, boolean onDuty) {
        arena(t);
        ServerPlayer p = LifeTests.player(t);
        DrekkiEntity d = drekki(t, p, Diet.ROOT, MID, MID.offset(0, 0, -2), onDuty);
        Husk h = husk(t, MID.offset(0, 0, 7), true);
        h.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.MAX_HEALTH).setBaseValue(200);
        h.setHealth(200);  /* it must live long enough to reach the drekki */
        order(d, h);
        boolean[] near = {false}, restored = {false};
        t.onEachTick(() -> {
            if (h.getTarget() != d) h.setTarget(d);
            double f = flat(d, h);
            if (f < RangedMoves.CLOSE) near[0] = true;
            else if (near[0] && f > 7.5) restored[0] = true;
        });
        t.succeedWhen(() -> {
            t.assertTrue(near[0] && restored[0], "the husk came under " + RangedMoves.CLOSE + " blocks and the drekki got back past 7.5 (now " + flat(d, h) + ")");
            h.discard();
        });
    }

    /** a target 3 blocks off, no safe spot to back off to: it stays put and keeps throwing */
    private static void holds(GameTestHelper t, DrekkiEntity d, Husk h, String why) {
        h.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.MAX_HEALTH).setBaseValue(200);
        h.setHealth(200);
        order(d, h);
        Vec3 from = d.position();
        double[] moved = {0};
        t.onEachTick(() -> moved[0] = Math.max(moved[0], Math.hypot(d.getX() - from.x, d.getZ() - from.z)));
        t.runAfterDelay(200, () -> {
            t.assertTrue(moved[0] < 1.5, why + ": it held its ground (moved " + moved[0] + ")");
            t.assertTrue(h.getHealth() < 200 - 6, why + ": and kept attacking (husk " + h.getHealth() + ")");
            t.succeed();
        });
    }

    @GameTest(template = "field", timeoutTicks = 400)
    public static void noBackingOffAPlatformsEdge(GameTestHelper t) {
        arena(t);
        for (int x = 14; x <= 18; x++) for (int z = 12; z <= 18; z++) for (int y = 1; y <= 3; y++) t.setBlock(new BlockPos(x, y, z), Blocks.STONE);
        ServerPlayer p = LifeTests.player(t);
        DrekkiEntity d = drekki(t, p, Diet.ROOT, new BlockPos(16, 4, 15), new BlockPos(16, 4, 17));
        holds(t, d, husk(t, new BlockPos(16, 4, 12), false), "on a platform 3 high");
    }

    private static void island(GameTestHelper t, Block around) {
        arena(t);
        /* the island one block up, level with the liquid, so nothing flows onto it */
        for (int x = 1; x < 32; x++) for (int z = 1; z < 32; z++) t.setBlock(new BlockPos(x, 1, z), Math.abs(x - 16) > 1 || z < 11 || z > 17 ? around : Blocks.STONE);
    }

    @GameTest(template = "field", timeoutTicks = 400)
    public static void noBackingOffIntoWater(GameTestHelper t) {
        island(t, Blocks.WATER);
        ServerPlayer p = LifeTests.player(t);
        DrekkiEntity d = drekki(t, p, Diet.ROOT, new BlockPos(16, 2, 15), new BlockPos(16, 2, 17));
        holds(t, d, husk(t, new BlockPos(16, 2, 12), false), "on an island in water");
    }

    @GameTest(template = "field", timeoutTicks = 400)
    public static void noBackingOffIntoLava(GameTestHelper t) {
        island(t, Blocks.LAVA);
        ServerPlayer p = LifeTests.player(t);
        DrekkiEntity d = drekki(t, p, Diet.ROOT, new BlockPos(16, 2, 15), new BlockPos(16, 2, 17));
        holds(t, d, husk(t, new BlockPos(16, 2, 12), false), "on an island in lava");
    }

    @GameTest(template = "field", timeoutTicks = 400)
    public static void noBackingOffWhenToldToStay(GameTestHelper t) {
        arena(t);
        ServerPlayer p = LifeTests.player(t);
        DrekkiEntity d = drekki(t, p, Diet.COOKED, MID, MID.offset(0, 0, 2));
        d.setStaying(true);
        d.abilityAt = 0;  /* the breath ready: no dash on Stay either */
        holds(t, d, husk(t, MID.offset(0, 0, -3), false), "told to Stay");
    }

    /** a pet backs off only within 14 blocks of its owner: with the owner right behind the target, every spot is too far */
    @GameTest(template = "field", timeoutTicks = 400)
    public static void noBackingOffPastItsOwnersReach(GameTestHelper t) {
        arena(t);
        ServerPlayer p = LifeTests.player(t);
        DrekkiEntity d = drekki(t, p, Diet.ROOT, new BlockPos(16, 1, 20), new BlockPos(16, 1, 6));
        holds(t, d, husk(t, new BlockPos(16, 1, 17), false), "its owner 14 blocks off, beyond the target");
    }

    @GameTest(template = "field", timeoutTicks = 400)
    public static void noDashWhenToldToStay(GameTestHelper t) {
        arena(t);
        ServerPlayer p = LifeTests.player(t);
        DrekkiEntity d = drekki(t, p, Diet.COOKED, MID, MID.offset(0, 0, 2));
        d.setStaying(true);
        d.abilityAt = 0;  /* the breath ready, the target at 7: outside its reach, a dash it may not make */
        holds(t, d, husk(t, MID.offset(0, 0, -7), false), "told to Stay, breath ready, target at 7");
    }

    /** a 3-wide corridor running north and south (walls 5 high), its floor `floor` blocks up; the drekki at z 16, its
     *  target 3 north; the only spot 11 south of the target is at z 24 */
    private static void corridor(GameTestHelper t) {
        arena(t);
        for (int z = 1; z < 32; z++) for (int y = 1; y <= 5; y++) { t.setBlock(new BlockPos(14, y, z), Blocks.STONE); t.setBlock(new BlockPos(18, y, z), Blocks.STONE); }
    }

    /** the spot exists and a path reaches it: what rejects it is the walk's own check (RangedMoves.safe) */
    private static void reachable(GameTestHelper t, DrekkiEntity d, BlockPos spot) {
        var path = d.getNavigation().createPath(t.absolutePos(spot), 1);
        t.assertTrue(path != null && path.canReach(), "a path to the spot exists (" + path + ")");
    }

    @GameTest(template = "field", timeoutTicks = 400)
    public static void noBackingOffAcrossAWaterStrip(GameTestHelper t) {
        corridor(t);
        for (int z = 1; z < 32; z++) for (int x = 15; x <= 17; x++) t.setBlock(new BlockPos(x, 1, z), z == 20 ? Blocks.WATER : Blocks.STONE);
        ServerPlayer p = LifeTests.player(t);
        DrekkiEntity d = drekki(t, p, Diet.ROOT, new BlockPos(16, 2, 16), new BlockPos(16, 2, 17));
        holds(t, d, husk(t, new BlockPos(16, 2, 13), false), "the only spot behind a 1-wide water strip");
        t.runAfterDelay(20, () -> reachable(t, d, new BlockPos(16, 2, 24)));  /* once it stands on the ground */
    }

    @GameTest(template = "field", timeoutTicks = 400)
    public static void noBackingOffDownATwoBlockStep(GameTestHelper t) {
        corridor(t);
        for (int z = 1; z < 32; z++) for (int x = 15; x <= 17; x++) {
            int top = z == 21 ? 0 : z == 22 ? 1 : 2;  /* down 2 at z 21, back up one at a time */
            for (int y = 1; y <= 2; y++) t.setBlock(new BlockPos(x, y, z), y <= top ? Blocks.STONE : Blocks.AIR);
        }
        ServerPlayer p = LifeTests.player(t);
        DrekkiEntity d = drekki(t, p, Diet.ROOT, new BlockPos(16, 3, 16), new BlockPos(16, 3, 17));
        holds(t, d, husk(t, new BlockPos(16, 3, 13), false), "the only spot past a 2-block drop");
        t.runAfterDelay(20, () -> reachable(t, d, new BlockPos(16, 3, 24)));
    }

    /** a wall right behind it, across the way straight back: the spot there has no sight of the target; it takes one off to
     *  the side that has, and keeps hitting */
    @GameTest(template = "field", timeoutTicks = 600)
    public static void itBacksOffOnlyToASpotWithSight(GameTestHelper t) {
        arena(t);
        for (int x = 14; x <= 18; x++) for (int y = 1; y <= 3; y++) t.setBlock(new BlockPos(x, y, 22), Blocks.STONE);
        ServerPlayer p = LifeTests.player(t);
        DrekkiEntity d = drekki(t, p, Diet.ROOT, MID, new BlockPos(16, 1, 18));
        Husk h = husk(t, MID.offset(0, 0, -3), false);
        h.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.MAX_HEALTH).setBaseValue(200);
        h.setHealth(200);
        order(d, h);
        t.runAfterDelay(300, () -> {
            t.assertTrue(flat(d, h) > 7 && d.hasLineOfSight(h), "it stands off (" + flat(d, h) + ") with the target in sight (" + d.hasLineOfSight(h) + ") at " + d.blockPosition());
            t.assertTrue(h.getHealth() < 200 - 9, "and keeps hitting it (" + h.getHealth() + ")");
            t.succeed();
        });
    }

    /** its ball passes through its owner's other drekki in the line of fire and still hits the target */
    @GameTest(template = "field", timeoutTicks = 600)
    public static void theBallPassesThroughItsOwnersOtherDrekki(GameTestHelper t) {
        arena(t);
        ServerPlayer p = LifeTests.player(t);
        DrekkiEntity d = drekki(t, p, Diet.ROOT, new BlockPos(16, 1, 4), new BlockPos(14, 1, 4));
        BlockPos nest = t.absolutePos(LifeTests.H);
        dev.frosthaven.ranchercompanion.ranch.Nest.putEgg(p, nest, dev.frosthaven.ranchercompanion.item.CreativeEggItem.egg(4));
        dev.frosthaven.ranchercompanion.ranch.Nest.hatch(p, nest);
        DrekkiEntity other = t.getLevel().getEntitiesOfClass(DrekkiEntity.class, new net.minecraft.world.phys.AABB(nest).inflate(40), x -> x != d && p.getUUID().equals(x.owner())).get(0);
        other.setLook(3, other.line(), Diet.RAW.ordinal(), Astral.SOLAR, other.horn());
        other.applyStageHealth(true);
        other.setNoAi(true);
        other.moveTo(t.absoluteVec(new BlockPos(16, 1, 10).getBottomCenter()));
        float otherFull = other.getHealth();
        Husk h = husk(t, new BlockPos(16, 1, 16), false);
        h.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.MAX_HEALTH).setBaseValue(200);
        h.setHealth(200);
        order(d, h);
        t.runAfterDelay(200, () -> {
            t.assertTrue(other.getHealth() == otherFull, "the owner's other drekki took nothing (" + other.getHealth() + ")");
            t.assertTrue(h.getHealth() < 200 - 6, "the target was hit (" + h.getHealth() + ")");
            t.succeed();
        });
    }

    @GameTest(template = "field", timeoutTicks = 600)
    public static void aCookedDrekkiDashesInToBreatheAndGoesBack(GameTestHelper t) { dashes(t, false); }

    @GameTest(template = "field", timeoutTicks = 600)
    public static void anOnDutyGuardDashesInToBreatheAndGoesBack(GameTestHelper t) { dashes(t, true); }

    private static void dashes(GameTestHelper t, boolean onDuty) {
        arena(t);
        ServerPlayer p = LifeTests.player(t);
        DrekkiEntity d = drekki(t, p, Diet.COOKED, MID, MID.offset(0, 0, 2), onDuty);
        Husk h = husk(t, MID.offset(0, 0, -7), false);
        h.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.MAX_HEALTH).setBaseValue(200);
        h.setHealth(200);
        d.abilityAt = 0;
        order(d, h);
        boolean[] breathed = {false}, back = {false};
        t.onEachTick(() -> {
            /* the breath's hit is the drekki's own magic (a ball's comes from the ball); the game's hurt immunity may cut a
               breath right after a ball to the difference, so the source tells it, not the amount */
            var last = h.getLastDamageSource();
            if (!breathed[0] && last != null && last.getDirectEntity() == d && h.getHealth() < 200) breathed[0] = true;
            else if (breathed[0] && flat(d, h) > 7) back[0] = true;
        });
        t.succeedWhen(() -> t.assertTrue(breathed[0] && back[0], "it breathed on the husk (" + breathed[0] + ") and was back past 7 blocks (" + flat(d, h) + ")"));
    }

    /** no dash: a Root drekki (no breath), a Cooked one under 30% health */
    private static void neverDashes(GameTestHelper t, Diet diet, float health) {
        arena(t);
        ServerPlayer p = LifeTests.player(t);
        DrekkiEntity d = drekki(t, p, diet, MID, MID.offset(0, 0, 2));
        if (health > 0) d.setHealth(d.getMaxHealth() * health);
        Husk h = husk(t, MID.offset(0, 0, -7), false);
        d.abilityAt = 0;
        order(d, h);
        double[] closest = {99};
        t.onEachTick(() -> closest[0] = Math.min(closest[0], flat(d, h)));
        t.runAfterDelay(160, () -> {
            t.assertTrue(closest[0] > 6, diet + (health > 0 ? " at " + Math.round(health * 100) + "% health" : "") + ": no dash (closest " + closest[0] + ")");
            t.succeed();
        });
    }

    @GameTest(template = "field", timeoutTicks = 400)
    public static void aRootDrekkiNeverDashes(GameTestHelper t) { neverDashes(t, Diet.ROOT, 0); }

    @GameTest(template = "field", timeoutTicks = 400)
    public static void noDashUnderThirtyPercentHealth(GameTestHelper t) { neverDashes(t, Diet.COOKED, 0.2f); }

    // ---- logged fights for the report (not gates) ----

    private static void fight(GameTestHelper t, Diet diet, int count) {
        arena(t);
        ServerPlayer p = LifeTests.player(t);
        DrekkiEntity d = drekki(t, p, diet, MID, MID.offset(0, 0, 3));
        d.setBardingItem(GearTests.barding(Barding.IRON));
        d.abilityAt = 0;
        d.life.stance = Life.Stance.AGGRESSIVE;
        d.syncLife();
        List<Husk> foes = new ArrayList<>();
        for (int i = 0; i < count; i++) foes.add(husk(t, MID.offset((i - count / 2) * 2, 0, -9), true));
        int[] tick = {0}, hits = {0};
        float[] lastHealth = {d.getHealth()};
        int[] lastWear = {0};
        boolean[] done = {false};
        String label = diet + " iron barding vs " + count;
        t.onEachTick(() -> {
            if (done[0]) return;
            tick[0]++;
            int alive = 0;
            for (Husk z : foes) if (z.isAlive()) { alive++; if (z.getTarget() != d) z.setTarget(d); }
            int wear = d.bardingItem().isEmpty() ? 999 : d.bardingItem().getDamageValue();
            if (d.getHealth() < lastHealth[0] || wear > lastWear[0]) hits[0]++;
            lastHealth[0] = d.getHealth(); lastWear[0] = wear;
            if (alive == 0 || !d.isAlive() || tick[0] >= 2300) {
                done[0] = true;
                LOG.info("[ranged fight] {}: {} after {} ticks ({} s), hits taken {}, health {}/{}, barding wear {}",
                    label, alive == 0 ? "won" : !d.isAlive() ? "lost" : "unfinished", tick[0], tick[0] / 20f, hits[0], d.getHealth(), d.getMaxHealth(), wear);
                for (Husk z : foes) z.discard();
                t.succeed();
            }
        });
    }

    @GameTest(template = "field", timeoutTicks = 2400, required = false, batch = "ranged_fights")
    public static void cookedVsOneZombie(GameTestHelper t) { fight(t, Diet.COOKED, 1); }

    @GameTest(template = "field", timeoutTicks = 2400, required = false, batch = "ranged_fights")
    public static void cookedVsThreeZombies(GameTestHelper t) { fight(t, Diet.COOKED, 3); }

    @GameTest(template = "field", timeoutTicks = 2400, required = false, batch = "ranged_fights")
    public static void rootVsOneZombie(GameTestHelper t) { fight(t, Diet.ROOT, 1); }

    @GameTest(template = "field", timeoutTicks = 2400, required = false, batch = "ranged_fights")
    public static void rootVsThreeZombies(GameTestHelper t) { fight(t, Diet.ROOT, 3); }
}
