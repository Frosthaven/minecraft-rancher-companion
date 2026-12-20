package dev.frosthaven.ranchercompanion.test;

import dev.frosthaven.ranchercompanion.block.TroughBlock;
import dev.frosthaven.ranchercompanion.block.TroughBlockEntity;
import dev.frosthaven.ranchercompanion.compat.minecolonies.ColonyTestKit;
import dev.frosthaven.ranchercompanion.compat.minecolonies.stable.StableSelfKit;
import dev.frosthaven.ranchercompanion.compat.minecolonies.stable.StableTestKit;
import dev.frosthaven.ranchercompanion.entity.DrekkiEntity;
import dev.frosthaven.ranchercompanion.life.Life;
import dev.frosthaven.ranchercompanion.look.Astral;
import dev.frosthaven.ranchercompanion.look.Diet;
import dev.frosthaven.ranchercompanion.ranch.Mentors;
import dev.frosthaven.ranchercompanion.ranch.Ranch;
import dev.frosthaven.ranchercompanion.ranch.Roster;
import dev.frosthaven.ranchercompanion.ranch.Stables;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * The rancher pets drekki as its lowest chore (0.11.13, stable/RancherAI and CitizenPets): an idle rancher pets an adult
 * drekki at home; a trough that runs low during its walk takes over and the pet comes later; a hurt drekki is tended
 * first; mentor time is the same with and without petting; a courier's round is never held by it; a sleeping drekki is
 * left alone; the drekki's 2 minute rest holds between the rancher and citizens. Each test has its own batch: the pet
 * switches are global. Namespace rancher_colonies (-PcolonyTests).
 */
@GameTestHolder("rancher_colonies")
@PrefixGameTestTemplate(false)
public final class RancherPetTests {
    private RancherPetTests() {}

    /** the pet switches back to the game's rules, the log capture on */
    private static List<String> begin() {
        ColonyTestKit.petRest(-1);
        ColonyTestKit.rancherPets(true);
        return ColonyTestKit.petLines(true);
    }

    private static void end(GameTestHelper t, ServerPlayer p, Object colony) {
        ColonyTestKit.petRest(-1);
        ColonyTestKit.rancherPets(true);
        ColonyTestKit.petLines(false);
        SiteTests.cleanUp(t, p);
        ColonyTestKit.delete((com.minecolonies.api.colony.IColony) colony);
    }

    /** an adult of the stable at home there, fed, on this diet */
    private static DrekkiEntity adult(GameTestHelper t, ServerPlayer p, BlockPos h, Object c, Diet diet) {
        DrekkiEntity d = StableGearTests.drekki(t, p, h, c, 3, Astral.SOLAR, 0);
        d.setLook(3, d.line(), diet.ordinal(), d.astral(), d.horn());
        d.life.food = Life.FOOD_MAX;
        d.setHealth(d.getMaxHealth());
        Ranch.touch(d);
        d.syncLife();
        return d;
    }

    private static String id(DrekkiEntity d) { return d.drekkiId().toString().substring(0, 8); }

    /** the lines of the rancher's walks to this drekki that contain this word (" sets out ", " petted ", " stopped ") */
    private static List<String> rancher(List<String> lines, DrekkiEntity d, String word) {
        return lines.stream().filter(l -> l.contains("] rancher ") && l.contains(word) && l.contains(id(d))).toList();
    }

    private static int held(GameTestHelper t, BlockPos trough) {
        return t.getLevel().getBlockEntity(trough) instanceof TroughBlockEntity tb ? tb.items().get(0).getCount() : -1;
    }

    @GameTest(template = "field", timeoutTicks = 1200, batch = "rancher_pet_idle")
    public static void anIdleRancherPetsAnAdultStableDrekki(GameTestHelper t) {
        if (ColonyJobTests.skip(t)) return;
        t.getLevel().setDayTime(1000);
        List<String> lines = begin();
        ServerPlayer p = StableTests.player(t, "RancherPets");
        Object c = StableTests.colony(t, p);
        Object b = StableTests.handStable(t, c, 1);
        DrekkiEntity d = adult(t, p, StableTestKit.hatchery(b), c, Diet.ROOT);
        long before = d.life.petUntil;
        StableSelfKit.rancher(t.getLevel(), b, new BlockPos(0, 0, 3));
        t.succeedWhen(() -> {
            t.assertTrue(d.life.petUntil > before && !rancher(lines, d, " petted ").isEmpty(), "the rancher pets the adult (rancher " + StableSelfKit.rancherInfo(b) + ", " + lines + ")");
            t.assertTrue(ColonyTestKit.petHappiness(StableTestKit.rancherCitizen(b)) > 1, "and is happier for it");
            end(t, p, c);
        });
    }

    /** the trough runs empty while the rancher walks to its pet: it stops, fills the trough, and pets later */
    @GameTest(template = "field", timeoutTicks = 2400, batch = "rancher_pet_trough")
    public static void aTroughRunningLowStopsThePetAndItPetsLater(GameTestHelper t) {
        if (ColonyJobTests.skip(t)) return;
        var l = t.getLevel();
        l.setDayTime(1000);
        List<String> lines = begin();
        ServerPlayer p = StableTests.player(t, "RancherTrough");
        Object c = StableTests.colony(t, p);
        Object b = StableTests.handStable(t, c, 1);
        DrekkiEntity d = adult(t, p, StableTestKit.hatchery(b), c, Diet.ROOT);
        BlockPos tr = StableTestKit.troughs(b).get(0);
        TroughBlock.fill(l, tr, new ItemStack(Items.CARROT, 64));
        StableTestKit.stock(b, new ItemStack(Items.CARROT, 64));
        StableSelfKit.rancher(l, b, new BlockPos(0, 0, 3));
        long[] drained = {-1}, filled = {-1}, petted = {-1};
        t.succeedWhen(() -> {
            long now = t.getTick();
            if (drained[0] < 0) {
                if (!ColonyTestKit.rancherComing(d))
                    throw new GameTestAssertException("waiting for the rancher to set out to pet (rancher " + StableSelfKit.rancherInfo(b) + ", trough " + held(t, tr) + ")");
                t.assertTrue(rancher(lines, d, " petted ").isEmpty(), "no pet before the trough runs low");
                ((TroughBlockEntity) l.getBlockEntity(tr)).take(64, false);  /* eaten while it walks */
                drained[0] = now;
            }
            if (filled[0] < 0 && held(t, tr) > 0) filled[0] = now;
            if (petted[0] < 0 && !rancher(lines, d, " petted ").isEmpty()) petted[0] = now;
            t.assertTrue(filled[0] >= 0, "the rancher fills the trough first (rancher " + StableSelfKit.rancherInfo(b) + ", trough " + held(t, tr) + ")");
            t.assertTrue(rancher(lines, d, " stopped ").stream().anyMatch(s -> s.contains("a chore came up (fill")), "its walk stopped for the trough: " + lines);
            t.assertTrue(petted[0] >= 0, "and pets later (rancher " + StableSelfKit.rancherInfo(b) + ", " + lines + ")");
            t.assertTrue(petted[0] > filled[0], "the pet after the fill: fill tick " + filled[0] + ", pet tick " + petted[0]);
            end(t, p, c);
        });
    }

    /** a hurt drekki is tended (a meal by hand heals) before any pet */
    @GameTest(template = "field", timeoutTicks = 2400, batch = "rancher_pet_hurt")
    public static void aHurtDrekkiComesBeforeAPet(GameTestHelper t) {
        if (ColonyJobTests.skip(t)) return;
        t.getLevel().setDayTime(1000);
        List<String> lines = begin();
        ServerPlayer p = StableTests.player(t, "RancherHurt");
        Object c = StableTests.colony(t, p);
        Object b = StableTests.handStable(t, c, 1);
        BlockPos h = StableTestKit.hatchery(b);
        DrekkiEntity hurt = adult(t, p, h, c, Diet.ROOT), well = adult(t, p, h, c, Diet.ROOT);
        hurt.setHealth(hurt.getMaxHealth() - 6);
        TroughBlock.fill(t.getLevel(), StableTestKit.troughs(b).get(0), new ItemStack(Items.CARROT, 64));  /* full: the hut's carrots stay for care */
        StableTestKit.stock(b, new ItemStack(Items.CARROT, 16));
        StableSelfKit.rancher(t.getLevel(), b, new BlockPos(0, 0, 3));
        float[] atFirstWalk = {-1};
        t.succeedWhen(() -> {
            boolean walked = lines.stream().anyMatch(s -> s.contains("] rancher ") && s.contains(" sets out "));
            if (walked && atFirstWalk[0] < 0) atFirstWalk[0] = hurt.getHealth();
            t.assertTrue(walked, "the rancher sets out to pet after the care (rancher " + StableSelfKit.rancherInfo(b) + ", health " + hurt.getHealth() + " of " + hurt.getMaxHealth() + ")");
            t.assertTrue(ColonyTestKit.count(b, Items.CARROT) < 16, "the hurt drekki was fed by hand from the hut (carrots " + ColonyTestKit.count(b, Items.CARROT) + ")");
            t.assertTrue(atFirstWalk[0] >= hurt.getMaxHealth() - 1, "no pet walk while it was hurt: health " + atFirstWalk[0] + " of " + hurt.getMaxHealth() + " at the first walk");
            t.assertTrue(!rancher(lines, hurt, " petted ").isEmpty() || !rancher(lines, well, " petted ").isEmpty(), "and a pet follows: " + lines);
            end(t, p, c);
        });
    }

    /** mentor time over 600 ticks with the rancher petting as often as it can, then 600 ticks without petting: the same
     *  growth, and the stable has its mentor at every tick */
    @GameTest(template = "field", timeoutTicks = 2400, batch = "rancher_pet_mentor")
    public static void mentorTimeIsTheSameWithAndWithoutPetting(GameTestHelper t) {
        if (ColonyJobTests.skip(t)) return;
        t.getLevel().setDayTime(1000);
        List<String> lines = begin();
        ColonyTestKit.petRest(0);  /* the rancher pets as often as it can: the most a pet could take from mentoring */
        var s = t.getLevel().getServer();
        ServerPlayer p = StableTests.player(t, "RancherMentor");
        Object c = StableTests.colony(t, p);
        Object b = StableTests.handStable(t, c, 1);
        BlockPos h = StableTestKit.hatchery(b);
        DrekkiEntity d = adult(t, p, h, c, Diet.ROOT);
        Roster.Entry e = Ranch.roster(s).get(d.drekkiId());
        var here = StableTests.at(t, h);
        StableSelfKit.rancher(t.getLevel(), b, new BlockPos(0, 0, 3));
        long[] start = {-1}, travel = new long[3];
        int[] petsA = {0};
        t.succeedWhen(() -> {
            long now = t.getTick();
            if (start[0] < 0) {
                if (rancher(lines, d, " sets out ").isEmpty()) throw new GameTestAssertException("waiting for the rancher's first walk (rancher " + StableSelfKit.rancherInfo(b) + ")");
                start[0] = now; travel[0] = d.life.travel;
            }
            t.assertTrue(Stables.rancherMentors.test(s, here) && Mentors.timePasses(s, e), "the rancher mentors at every tick (tick " + (now - start[0]) + ", state " + StableTestKit.rancherState(b) + ")");
            if (now - start[0] == 600) {
                travel[1] = d.life.travel;
                petsA[0] = rancher(lines, d, " petted ").size();
                ColonyTestKit.rancherPets(false);
            }
            if (now - start[0] < 1200) throw new GameTestAssertException("measuring, tick " + (now - start[0]));
            if (travel[2] == 0) travel[2] = d.life.travel;
            long with = travel[1] - travel[0], without = travel[2] - travel[1];
            double days = dev.frosthaven.ranchercompanion.DrekkiConfig.STAGE_DAYS.get();
            long want = (long) (600 * days / (days + 2));
            org.slf4j.LoggerFactory.getLogger("rancher pets").info("[rancher pets] mentor time over 600 ticks: {} with {} pets, {} without (rate {})", with, petsA[0], without, want);
            t.assertTrue(petsA[0] >= 2, "the rancher petted during the first 600 ticks: " + petsA[0]);
            t.assertTrue(Math.abs(with - without) <= 20, "the same mentor time with and without petting (one second's update): " + with + " against " + without);
            t.assertTrue(Math.abs(with - want) <= 20, "at the mentor rate: " + with + " of " + want);
            end(t, p, c);
        });
    }

    /** a courier's delivery round is never held by the rancher: the same delivery with the rancher petting as often as it
     *  can (and walking to the courier when the request comes) takes the same time as without, within noise */
    @GameTest(template = "floor", timeoutTicks = 3000, batch = "rancher_pet_courier")
    public static void aCouriersRoundIsNeverHeldByTheRancher(GameTestHelper t) {
        if (ColonyJobTests.skip(t)) return;
        var l = t.getLevel();
        l.setDayTime(1000);
        List<String> lines = begin();
        ColonyTestKit.petRest(0);
        ColonyTestKit.rancherPets(false);
        ColonyJobTests.Colony k = ColonyJobTests.colony(t, "RancherCourier", Astral.SOLAR, 3, true, 5);
        DrekkiEntity d = k.d();
        ColonyTestKit.hire(k.p(), k.hutPos(), d);
        Object stable = StableTestKit.stableAt(l, t.absolutePos(LifeTests.H));
        StableSelfKit.rancher(l, stable, new BlockPos(1, 0, 1));
        Object home = ColonyTestKit.building(k.c(), t.absolutePos(ColonyJobTests.HOMES[0]));
        Runnable order = () -> {
            net.neoforged.neoforge.items.ItemHandlerHelper.insertItemStacked(ColonyTestKit.items(k.hut()), new ItemStack(Items.BREAD, 8), false);
            ColonyTestKit.deliver(k.c(), k.hut(), home, new ItemStack(Items.BREAD, 8));
        };
        order.run();
        long[] start = {t.getTick(), -1, -1}, took = {-1, -1, -1}, idle = {-1};
        int[] phase = {0};
        t.succeedWhen(() -> {
            long now = t.getTick();
            boolean round = ColonyTestKit.onRound(d);
            if (round) t.assertFalse(ColonyTestKit.rancherHolds(d), "the rancher's walk never holds a courier on its round (phase " + phase[0] + ")");
            int bread = ColonyTestKit.count(home, Items.BREAD);
            switch (phase[0]) {
                case 0 -> {  /* a first round (from where it was hired), without petting */
                    if (bread < 8 || round) throw new GameTestAssertException("round 1: bread " + bread);
                    took[0] = now - start[0];
                    idle[0] = now;
                    phase[0] = 1;
                    throw new GameTestAssertException("round 1 took " + took[0]);
                }
                case 1 -> {  /* the control: the request comes while it waits by the warehouse, no petting */
                    if (now - idle[0] < 60) throw new GameTestAssertException("idle by the warehouse");
                    order.run();
                    start[1] = now;
                    phase[0] = 2;
                    throw new GameTestAssertException("round 2 posted");
                }
                case 2 -> {
                    if (bread < 16 || round) throw new GameTestAssertException("round 2 (no petting): bread " + bread);
                    took[1] = now - start[1];
                    ColonyTestKit.rancherPets(true);
                    phase[0] = 3;
                    throw new GameTestAssertException("round 2 took " + took[1]);
                }
                case 3 -> {  /* the rancher sets out to pet the idle courier; the request comes while it walks */
                    if (!ColonyTestKit.rancherComing(d)) throw new GameTestAssertException("waiting for the rancher to set out to the courier (rancher " + StableSelfKit.rancherInfo(stable) + ")");
                    order.run();
                    start[2] = now;
                    phase[0] = 4;
                    throw new GameTestAssertException("round 3 posted");
                }
                default -> {
                    if (bread < 24 || round) throw new GameTestAssertException("round 3 (rancher petting): bread " + bread);
                    if (took[2] < 0) took[2] = now - start[2];
                }
            }
            org.slf4j.LoggerFactory.getLogger("rancher pets").info("[rancher pets] courier rounds: first {} ticks, from the warehouse without petting {}, with the rancher walking to it {}; its lines {}",
                took[0], took[1], took[2], rancher(lines, d, ""));
            t.assertTrue(took[2] <= took[1] + 100, "the round with the rancher petting takes the same time as without, within noise (a hold is 200 ticks; measured spread -35 to +55): " + took[2] + " against " + took[1]);
            ColonyTestKit.petRest(-1);
            ColonyTestKit.rancherPets(true);
            ColonyTestKit.petLines(false);
            ColonyJobTests.done(t, k);
        });
    }

    /** a sleeping drekki is left alone; awake, the same drekki is petted */
    @GameTest(template = "field", timeoutTicks = 1600, batch = "rancher_pet_sleep")
    public static void aSleepingDrekkiIsLeftAlone(GameTestHelper t) {
        if (ColonyJobTests.skip(t)) return;
        t.getLevel().setDayTime(1000);
        List<String> lines = begin();
        ColonyTestKit.petRest(0);
        ServerPlayer p = StableTests.player(t, "RancherSleep");
        Object c = StableTests.colony(t, p);
        Object b = StableTests.handStable(t, c, 1);
        DrekkiEntity d = adult(t, p, StableTestKit.hatchery(b), c, Diet.ROOT);
        d.setSleepingLoop(true);
        long before = d.life.petUntil;
        StableSelfKit.rancher(t.getLevel(), b, new BlockPos(0, 0, 3));
        long start = t.getTick();
        boolean[] woke = {false};
        /* asleep by the test's hand at day: its pen goals would walk it, and a sleeper that walks wakes (0.11.15) */
        t.onEachTick(() -> { if (!woke[0]) { d.getNavigation().stop(); d.setSleepingLoop(true); } });
        t.succeedWhen(() -> {
            if (!woke[0]) {
                t.assertTrue(d.isSleepingLoop(), "setup: it sleeps on");
                t.assertTrue(rancher(lines, d, " sets out ").isEmpty() && d.life.petUntil == before, "the rancher leaves a sleeping drekki alone: " + lines);
                if (t.getTick() - start < 600) throw new GameTestAssertException("watching the sleeper (rancher " + StableSelfKit.rancherInfo(b) + ")");
                woke[0] = true;
                d.setSleepingLoop(false);
            }
            t.assertTrue(!rancher(lines, d, " petted ").isEmpty(), "awake, it is petted (the rancher was free to pet): " + lines + ", state " + StableTestKit.rancherState(b));
            end(t, p, c);
        });
    }

    /** a citizen's pet rests the drekki from the rancher, and the rancher's pet rests it from citizens (2 minutes) */
    @GameTest(template = "field", timeoutTicks = 3000, batch = "rancher_pet_rest")
    public static void theDrekkisRestHoldsBetweenRancherAndCitizens(GameTestHelper t) {
        if (ColonyJobTests.skip(t)) return;
        t.getLevel().setDayTime(1000);
        List<String> lines = begin();
        ColonyTestKit.rancherPets(false);
        ServerPlayer p = StableTests.player(t, "RancherRest");
        Object c = StableTests.colony(t, p);
        Object b = StableTests.handStable(t, c, 1);
        BlockPos h = StableTestKit.hatchery(b);
        DrekkiEntity a = adult(t, p, h, c, Diet.ROOT), z = adult(t, p, h, c, Diet.ROOT);
        z.setSleepingLoop(true);  /* only a is pettable at first */
        Object citizen = ColonyTestKit.citizen((com.minecolonies.api.colony.IColony) c, t.getLevel(), a.blockPosition().offset(2, 0, 0));
        StableSelfKit.rancher(t.getLevel(), b, new BlockPos(0, 0, 3));
        int[] phase = {0};
        long[] since = {0};
        /* z stays asleep until the test wakes it: the wake net (0.11.15) wakes a sleeper that was put to sleep by hand */
        t.onEachTick(() -> { if (phase[0] < 2) { z.getNavigation().stop(); z.setSleepingLoop(true); } });
        t.succeedWhen(() -> {
            ColonyTestKit.idle(citizen);
            long now = t.getTick();
            switch (phase[0]) {
                case 0 -> {  /* a citizen pets a: its walk's own steps (the PET state's; MineColonies' choice of it is aColonistPetsAStableDrekki's) */
                    if (now % 10 == 0) {
                        String step = ColonyTestKit.petStep(citizen, a);
                        t.assertTrue(!step.equals("GAVE_UP") && !step.equals("ENDED"), "the citizen's walk ended without a pet: " + step + ", " + lines);
                    }
                    if (lines.stream().noneMatch(s -> s.contains("] citizen ") && s.contains(" petted ") && s.contains(id(a))))
                        throw new GameTestAssertException("waiting for the citizen's pet (" + ColonyTestKit.aiState(citizen) + "; " + ColonyTestKit.petWhy(a) + ")");
                    ColonyTestKit.rancherPets(true);
                    since[0] = now;
                    phase[0] = 1;
                    throw new GameTestAssertException("the citizen petted");
                }
                case 1 -> {  /* the rancher, free and looking, does not walk to a resting drekki */
                    t.assertFalse(ColonyTestKit.rancherMayPet(a), "a citizen's pet rests it from the rancher");
                    t.assertTrue(lines.stream().noneMatch(s -> s.contains("] rancher ") && s.contains(" sets out ")), "the rancher sets out to no resting drekki: " + lines);
                    if (now - since[0] < 300) throw new GameTestAssertException("watching the rancher (rancher " + StableSelfKit.rancherInfo(b) + ")");
                    z.setSleepingLoop(false);
                    phase[0] = 2;
                    throw new GameTestAssertException("z awake");
                }
                default -> {  /* the rancher pets z; then the citizen finds nothing to pet: both rest */
                    if (rancher(lines, z, " petted ").isEmpty()) throw new GameTestAssertException("waiting for the rancher's pet of z (rancher " + StableSelfKit.rancherInfo(b) + ", " + lines + ")");
                    t.assertTrue(!z.isSleepingLoop() && !a.isSleepingLoop() && !ColonyTestKit.petComing(z), "setup: both awake, no citizen on its way");
                    t.assertFalse(ColonyTestKit.petLook(citizen), "the rancher's pet rests z from citizens (and a still rests): " + ColonyTestKit.petWhy(z));
                }
            }
            end(t, p, c);
        });
    }
}
