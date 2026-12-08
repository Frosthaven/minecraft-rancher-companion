package dev.frosthaven.ranchercompanion.test;

import dev.frosthaven.ranchercompanion.RancherCompanion;
import dev.frosthaven.ranchercompanion.combat.Abilities;
import dev.frosthaven.ranchercompanion.combat.CombatGoals;
import dev.frosthaven.ranchercompanion.entity.DrekkiEntity;
import dev.frosthaven.ranchercompanion.life.Life;
import dev.frosthaven.ranchercompanion.life.Ranks;
import dev.frosthaven.ranchercompanion.life.Vitals;
import dev.frosthaven.ranchercompanion.look.Diet;
import dev.frosthaven.ranchercompanion.ranch.Ranch;
import dev.frosthaven.ranchercompanion.ranch.Roster;
import dev.frosthaven.ranchercompanion.trait.Trait;
import java.util.Arrays;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** The drekki stat ranks in the world (spec, Drekki stats): the one-time roll and its save, and each stat's effect
 *  measured where the game applies it. The GameTest server's own rolls are fixed (Ranks.pinned); these set ranks. */
@GameTestHolder(RancherCompanion.ID)
@PrefixGameTestTemplate(false)
public final class StatTests {
    private StatTests() {}

    private static int[] with(Ranks.Stat s, int rank) { int[] r = Ranks.average(); r[s.ordinal()] = rank; return r; }

    private static DrekkiEntity mature(GameTestHelper t, ServerPlayer p) { return CombatTests.out(t, p, 3, Diet.RAW, Life.Stance.PASSIVE); }

    /** a drekki saved before 0.11.0 (no ranks, on the entity or its record) rolls once at its first tick within its
     *  coat's budget; the roll is saved on both and a later tick or a save and load never rolls again */
    @GameTest(template = "floor", timeoutTicks = 60)
    public static void anOldDrekkiRollsOnceAndKeepsIt(GameTestHelper t) {
        ServerPlayer p = LifeTests.player(t);
        DrekkiEntity d = mature(t, p);
        d.setLook(3, 4 + 2, d.diet(), d.astral(), d.horn());  /* vivid Slate: budget +1 */
        Roster.Entry e = Ranch.roster(t.getLevel().getServer()).get(d.drekkiId());
        d.life.ranks = null;
        Ranch.touch(d);
        e.save.getCompound("Life").remove("ranks");
        t.assertTrue(Ranks.valid(e.save.getCompound("Life").getIntArray("ranks")) == null, "setup: no ranks on the record either");
        t.runAfterDelay(3, () -> {
            int[] rolled = d.life.ranks;
            t.assertTrue(rolled != null && Ranks.sum(rolled) == Ranks.budget(d.line()), "rolled at its first tick within the vivid budget: " + Arrays.toString(rolled));
            t.assertTrue(Arrays.equals(Ranks.valid(e.save.getCompound("Life").getIntArray("ranks")), rolled), "the record keeps the same ranks");
            d.life.ranks = with(Ranks.Stat.POWER, Ranks.S);  /* a roll from now on would show as a change */
            d.life.ranks[1] = Ranks.C; d.life.ranks[2] = Ranks.A;  /* S C A B: marked, not a roll */
            int[] marked = d.life.ranks.clone();
            DrekkiEntity copy = RancherCompanion.DREKKI.get().create(t.getLevel());
            copy.load(d.saveWithoutId(new net.minecraft.nbt.CompoundTag()));
            t.assertTrue(Arrays.equals(copy.life.ranks, marked), "a save and load keeps them: " + Arrays.toString(copy.life.ranks));
            copy.discard();
            t.runAfterDelay(25, () -> {
                t.assertTrue(Arrays.equals(d.life.ranks, marked), "later ticks never roll again");
                /* the roster's one-time roll for records that are not loaded: once, then never again */
                e.save.getCompound("Life").remove("ranks");
                t.assertTrue(Ranch.roster(t.getLevel().getServer()).rollRanks(), "a record without ranks is rolled");
                int[] r = Ranks.valid(e.save.getCompound("Life").getIntArray("ranks"));
                t.assertTrue(r != null && Ranks.sum(r) == Ranks.budget(e.save.getInt("Line")), "within its budget: " + Arrays.toString(r));
                t.assertFalse(Ranch.roster(t.getLevel().getServer()).rollRanks(), "and not again");
                /* a copy that never ticked (no ranks) saving into its record keeps the record's ranks */
                int[] onRecord = Ranks.valid(e.save.getCompound("Life").getIntArray("ranks"));
                int[] live = d.life.ranks;
                d.life.ranks = null;
                Ranch.touch(d);
                t.assertTrue(Arrays.equals(Ranks.valid(e.save.getCompound("Life").getIntArray("ranks")), onRecord), "a rank-less save keeps the record's ranks");
                d.life.ranks = live;
                t.succeed();
            });
        });
    }

    /** the one-time roll is seeded from the drekki's id: rolled again (a rollback and re-upgrade, a record and its
     *  entity) it gives the same ranks; a muted coat's real roll sums to -2 with every rank in D..S */
    @GameTest(template = "floor")
    public static void theOneTimeRollIsTheSameForTheSameId(GameTestHelper t) {
        var pinned = Ranks.pinned;
        Ranks.pinned = null;  /* the real roll */
        try {
            for (int i = 0; i < 50; i++) {
                java.util.UUID id = java.util.UUID.randomUUID();
                int[] a = Ranks.oneTime(id, -2), b = Ranks.oneTime(id, -2);
                t.assertTrue(Arrays.equals(a, b), "same id, same roll: " + Arrays.toString(a) + " " + Arrays.toString(b));
                t.assertTrue(Ranks.sum(a) == -2 && Arrays.stream(a).allMatch(r -> r >= Ranks.D && r <= Ranks.S), "a muted roll: " + Arrays.toString(a));
            }
        } finally { Ranks.pinned = pinned; }
        t.succeed();
    }

    /** a parent that has not ticked (its live copy has no ranks yet) still passes its record's ranks to a pairing */
    @GameTest(template = "floor")
    public static void aParentThatHasNotTickedStillPassesItsRanks(GameTestHelper t) {
        ServerPlayer p = LifeTests.player(t);
        DrekkiEntity d = mature(t, p);
        Roster.Entry e = Ranch.roster(t.getLevel().getServer()).get(d.drekkiId());
        int[] onRecord = d.life.ranks.clone();
        Ranch.touch(d);
        d.life.ranks = null;
        t.assertTrue(Arrays.equals(dev.frosthaven.ranchercompanion.ranch.Pairing.parentRanks(e), onRecord), "the record's ranks");
        d.life.ranks = onRecord;
        t.succeed();
    }

    /** the rc2 upgrade defect: a 0.10.x entity save (no ranks, max health 50 in its attributes) joining the world takes
     *  its record's ranks, and with them its max health (its health's fraction kept) and its speed modifier, at once and
     *  once; for D, C, A and S */
    @GameTest(template = "floor", timeoutTicks = 60)
    public static void ranksCopiedOnJoinSetHealthAndSpeed(GameTestHelper t) {
        ServerPlayer p = LifeTests.player(t);
        DrekkiEntity d = LifeTests.hatchOne(t, p, LifeTests.stable(t));
        d.setLook(3, d.line(), d.diet(), d.astral(), d.horn());
        d.life.ranks = Ranks.average();
        d.applyStageHealth(true);
        Roster.Entry e = Ranch.roster(t.getLevel().getServer()).get(d.drekkiId());
        DrekkiEntity[] cur = {d};
        for (int rank : new int[]{Ranks.D, Ranks.C, Ranks.A, Ranks.S}) {
            DrekkiEntity old = cur[0];
            old.setHealth(old.getMaxHealth() / 2);  /* half health: the fraction to keep */
            var tag = old.saveWithoutId(new net.minecraft.nbt.CompoundTag());
            tag.getCompound("Life").remove("ranks");  /* as 0.10.1 wrote it */
            var attrs = tag.getList("attributes", net.minecraft.nbt.Tag.TAG_COMPOUND);
            for (int k = 0; k < attrs.size(); k++) if (attrs.getCompound(k).getString("id").endsWith("max_health")) attrs.getCompound(k).putDouble("base", 50);
            tag.putFloat("Health", 25);
            old.discard();
            int[] onRecord = Ranks.average(); onRecord[Ranks.Stat.TOUGHNESS.ordinal()] = rank; onRecord[Ranks.Stat.SPEED.ordinal()] = rank;
            e.save.getCompound("Life").putIntArray("ranks", onRecord);
            DrekkiEntity fresh = RancherCompanion.DREKKI.get().create(t.getLevel());
            fresh.load(tag);
            t.assertTrue(Math.abs(fresh.getMaxHealth() - 50) < 0.01f && fresh.life.ranks == null, "setup: the old save, 50 and no ranks (" + fresh.getMaxHealth() + ")");
            t.getLevel().addFreshEntity(fresh);
            double want = 50 * Ranks.more(rank);
            t.assertTrue(Arrays.equals(fresh.life.ranks, onRecord), "joined with its record's ranks: " + Arrays.toString(fresh.life.ranks));
            t.assertTrue(Math.abs(fresh.getMaxHealth() - want) < 0.01f, Ranks.LETTERS.charAt(rank) + " Toughness: max " + want + ", got " + fresh.getMaxHealth());
            t.assertTrue(Math.abs(fresh.getHealth() - want / 2) < 0.01f, "half health kept as half: " + fresh.getHealth() + " of " + fresh.getMaxHealth());
            var speed = fresh.getAttribute(Attributes.MOVEMENT_SPEED);
            t.assertTrue(Math.abs(speed.getValue() - 0.25 * Math.sqrt(Ranks.more(rank))) < 1e-6, "Speed " + Ranks.LETTERS.charAt(rank) + " at once: " + speed.getValue());
            fresh.ranksChanged();
            t.assertTrue(Math.abs(speed.getValue() - 0.25 * Math.sqrt(Ranks.more(rank))) < 1e-6, "once, not twice: " + speed.getValue());
            cur[0] = fresh;
        }
        t.succeed();
    }

    /** rare blood over two generations, its save and the join path: a vivid pup of two carriers carries it dormant (+1);
     *  its pure child of two carriers holds +5 and may hold two S; the flag survives a save and load; a rare-line drekki
     *  saved without the flag gets it at load; an old save joining takes its record's flag with its ranks */
    @GameTest(template = "floor", timeoutTicks = 60)
    public static void rareBloodDormantThenAwake(GameTestHelper t) {
        var pinned = Ranks.pinned;
        Ranks.pinned = null;
        try {
            var bred = new net.minecraft.nbt.CompoundTag();
            bred.putInt("Line", 4 + 2);  /* vivid Slate */
            bred.putIntArray("RanksA", new int[]{Ranks.A, Ranks.B, Ranks.B, Ranks.B});
            bred.putIntArray("RanksB", new int[]{Ranks.A, Ranks.B, Ranks.B, Ranks.B});
            bred.putBoolean("BloodA", true); bred.putBoolean("BloodB", true);
            DrekkiEntity vivid = RancherCompanion.DREKKI.get().create(t.getLevel());
            dev.frosthaven.ranchercompanion.ranch.Pairing.hatchBred(vivid, bred, t.getLevel().getRandom());
            t.assertTrue(vivid.life.rareBlood && Ranks.sum(vivid.life.ranks) == 1, "a vivid carrier, dormant: +1 (" + Arrays.toString(vivid.life.ranks) + ")");
            bred.putInt("Line", 4 + 3);  /* its pure child, both parents carrying */
            bred.putIntArray("RanksA", vivid.life.ranks);
            DrekkiEntity pure = RancherCompanion.DREKKI.get().create(t.getLevel());
            dev.frosthaven.ranchercompanion.ranch.Pairing.hatchBred(pure, bred, t.getLevel().getRandom());
            t.assertTrue(pure.life.rareBlood && Ranks.sum(pure.life.ranks) == 5 && Ranks.sCount(pure.life.ranks) <= 2, "awake on a pure coat: +5 (" + Arrays.toString(pure.life.ranks) + ")");
            var copy = RancherCompanion.DREKKI.get().create(t.getLevel());
            copy.load(pure.saveWithoutId(new net.minecraft.nbt.CompoundTag()));
            t.assertTrue(copy.life.rareBlood, "kept over a save and load");
            DrekkiEntity rare = RancherCompanion.DREKKI.get().create(t.getLevel());
            rare.setLook(3, dev.frosthaven.ranchercompanion.look.Lineage.BLOODLINES + 2, 0, 1, 0);
            var tag = rare.saveWithoutId(new net.minecraft.nbt.CompoundTag());
            tag.getCompound("Life").remove("rareBlood");
            DrekkiEntity loaded = RancherCompanion.DREKKI.get().create(t.getLevel());
            loaded.load(tag);
            t.assertTrue(loaded.life.rareBlood, "a rare-line drekki saved without the flag gets it at load");
            vivid.discard(); pure.discard(); copy.discard(); rare.discard(); loaded.discard();
        } finally { Ranks.pinned = pinned; }
        /* the join path: an old save (no ranks, no flag) takes both from its record */
        ServerPlayer p = LifeTests.player(t);
        DrekkiEntity d = LifeTests.hatchOne(t, p, LifeTests.stable(t));
        Roster.Entry e = Ranch.roster(t.getLevel().getServer()).get(d.drekkiId());
        var tag = d.saveWithoutId(new net.minecraft.nbt.CompoundTag());
        tag.getCompound("Life").remove("ranks"); tag.getCompound("Life").remove("rareBlood");
        d.discard();
        e.save.getCompound("Life").putIntArray("ranks", Ranks.average());
        e.save.getCompound("Life").putBoolean("rareBlood", true);
        DrekkiEntity joined = RancherCompanion.DREKKI.get().create(t.getLevel());
        joined.load(tag);
        t.getLevel().addFreshEntity(joined);
        t.assertTrue(joined.life.rareBlood && joined.life.ranks != null, "joined with its record's flag and ranks");
        t.succeed();
    }

    /** Toughness on max health (S 55, D 45 for a Mature; Hearty's 6 on top), keeping the health's fraction; Speed on the
     *  walking speed attribute; Stamina on hunger and the ability cooldown */
    @GameTest(template = "floor", timeoutTicks = 40)
    public static void eachStatChangesItsNumber(GameTestHelper t) {
        ServerPlayer p = LifeTests.player(t);
        DrekkiEntity d = mature(t, p);
        d.life.ranks = with(Ranks.Stat.TOUGHNESS, Ranks.S);
        d.applyStageHealth(true);
        t.assertTrue(Math.abs(d.getMaxHealth() - 55) < 0.01f, "Toughness S: 55, got " + d.getMaxHealth());
        d.setHealth(27.5f);
        d.life.ranks = with(Ranks.Stat.TOUGHNESS, Ranks.D);
        d.applyStageHealth(false);
        t.assertTrue(Math.abs(d.getMaxHealth() - 45) < 0.01f && Math.abs(d.getHealth() - 22.5f) < 0.01f, "Toughness D: 45, half health kept as half: " + d.getHealth() + " of " + d.getMaxHealth());
        d.life.traits.add(Trait.HEARTY.id);
        d.applyStageHealth(true);
        t.assertTrue(Math.abs(d.getMaxHealth() - 51) < 0.01f, "Hearty adds its 6 to D's 45: " + d.getMaxHealth());
        d.life.traits.remove(Trait.HEARTY.id);
        var speed = d.getAttribute(Attributes.MOVEMENT_SPEED);
        for (int rank : new int[]{Ranks.S, Ranks.D, Ranks.B}) {
            d.life.ranks = with(Ranks.Stat.SPEED, rank);
            Vitals.speedRank(d, speed);
            t.assertTrue(Math.abs(speed.getValue() - 0.25 * Math.sqrt(Ranks.more(rank))) < 1e-6, "Speed " + Ranks.LETTERS.charAt(rank) + ": the root of its share on the attribute (pace grows with its square; PaceTests measures it): " + speed.getValue());
        }
        long base = Vitals.atHome(d) ? Abilities.COOLDOWN / 2 : Abilities.COOLDOWN;
        d.life.ranks = with(Ranks.Stat.STAMINA, Ranks.S);
        t.assertTrue(Abilities.cooldown(d) == Math.round(base * 0.9), "Stamina S: a tenth off the cooldown, " + Abilities.cooldown(d) + " of " + base);
        d.life.ranks = with(Ranks.Stat.STAMINA, Ranks.D);
        t.assertTrue(Abilities.cooldown(d) == Math.round(base * 1.1), "Stamina D: a tenth on: " + Abilities.cooldown(d));
        /* Stamina: the same 199 ticks of living cost S 0.9 and D 1.1 of the plain hunger */
        double[] spent = new double[2];
        int[] ranks = {Ranks.S, Ranks.D};
        for (int i = 0; i < 2; i++) {
            d.life.ranks = with(Ranks.Stat.STAMINA, ranks[i]);
            d.life.food = 10; d.life.sat = 0;
            d.life.stamp = Vitals.now(d) - 199;  /* within the live gap of one update: counted */
            long dt = Vitals.now(d) - d.life.stamp;
            Vitals.update(d);
            spent[i] = (10 - d.life.food) / dt;
        }
        t.assertTrue(spent[0] > 0 && Math.abs(spent[0] / spent[1] - 0.9 / 1.1) < 1e-6, "Stamina S eats 0.9 / 1.1 of D: " + spent[0] + " / " + spent[1]);
        d.life.traits.add(Trait.HIBERNATION_PLAN);
        d.life.ranks = with(Ranks.Stat.STAMINA, Ranks.S);
        t.assertTrue(Math.abs(Vitals.hungerShare(d.life) - 0.57) < 1e-9, "Hibernation Plan and S add: 0.57 of the rate, got " + Vitals.hungerShare(d.life));
        t.succeed();
    }

    /** the guard against a rank that means nothing (Shane, 2026-12-08: no meaningless S): at every barding tier and none,
     *  S beats B and B beats D by the rank's share within rounding, for every stat through its real path: bite and Pounce
     *  (BardingEnchants.strike), ball (ElementalBall), breath (a real breath hit), max health, the walking speed
     *  attribute, the ability cooldown and the hunger rate. Damage and health are floats end to end (LivingEntity.hurt
     *  and setHealth take floats), so +5% of a bite of 4 is dealt whole: 4.2 */
    @GameTest(template = "floor", timeoutTicks = 60)
    public static void everyRankMattersAtEveryTier(GameTestHelper t) {
        ServerPlayer p = LifeTests.player(t);
        DrekkiEntity d = CombatTests.out(t, p, 3, Diet.COOKED, Life.Stance.AGGRESSIVE);
        d.setNoAi(true);
        d.setYRot(-90); d.yBodyRot = -90; d.yHeadRot = -90;
        var h = MatureTests.EntityAt.husk(t, d, 2, 0);
        h.getAttribute(Attributes.ARMOR).setBaseValue(0);
        h.getAttribute(Attributes.MAX_HEALTH).setBaseValue(1000);
        int[] ranks = {Ranks.D, Ranks.B, Ranks.S};
        java.util.List<dev.frosthaven.ranchercompanion.item.Barding> tiers = new java.util.ArrayList<>();
        tiers.add(null);
        tiers.addAll(java.util.List.of(dev.frosthaven.ranchercompanion.item.Barding.values()));
        for (var tier : tiers) {
            d.setBardingItem(tier == null ? net.minecraft.world.item.ItemStack.EMPTY : GearTests.barding(tier));
            String name = tier == null ? "none" : tier.name();
            for (int k = 0; k < 4; k++) {
                double[] v = new double[3];
                for (int i = 0; i < 3; i++) {
                    d.life.ranks = with(Ranks.Stat.POWER, ranks[i]);
                    h.setHealth(1000); h.invulnerableTime = 0;
                    switch (k) {
                        case 0 -> dev.frosthaven.ranchercompanion.item.BardingEnchants.strike(d, h, d.damageSources().mobAttack(d), CombatGoals.BITE, true);
                        case 1 -> dev.frosthaven.ranchercompanion.item.BardingEnchants.strike(d, h, d.damageSources().mobAttack(d), Abilities.POUNCE, true);
                        case 2 -> { var b = RancherCompanion.ELEMENTAL_BALL.get().create(t.getLevel()); b.setOwner(d); b.strike(h); b.discard(); }
                        default -> { d.breathIn = Abilities.BREATH_LEN - Abilities.BREATH_AT; Abilities.tick(d); d.breathIn = 0; }
                    }
                    v[i] = 1000 - h.getHealth();
                }
                String what = new String[]{"bite", "Pounce", "ball", "breath"}[k] + " " + name;
                ratio(t, what, v);
            }
        }
        d.setBardingItem(net.minecraft.world.item.ItemStack.EMPTY);
        /* the stats that do not hang on barding: once is enough, but each with D, B, S */
        double[] hp = new double[3], speed = new double[3], cool = new double[3], hunger = new double[3];
        var attr = d.getAttribute(Attributes.MOVEMENT_SPEED);
        for (int i = 0; i < 3; i++) {
            d.life.ranks = with(Ranks.Stat.TOUGHNESS, ranks[i]); d.applyStageHealth(true); hp[i] = d.getMaxHealth();
            d.life.ranks = with(Ranks.Stat.SPEED, ranks[i]); Vitals.speedRank(d, attr); speed[i] = attr.getValue() * attr.getValue();  /* pace: the value squared (PaceTests) */
            d.life.ranks = with(Ranks.Stat.STAMINA, ranks[i]); cool[i] = 1.0 / Abilities.cooldown(d); hunger[i] = 1 / Vitals.hungerShare(d.life);
        }
        d.life.ranks = Ranks.average(); d.applyStageHealth(true); Vitals.speedRank(d, attr);
        ratio(t, "max health", hp); ratio(t, "speed", speed);
        t.assertTrue(cool[2] > cool[1] && cool[1] > cool[0], "cooldown shorter with a better Stamina: " + java.util.Arrays.toString(cool));
        t.assertTrue(hunger[2] > hunger[1] && hunger[1] > hunger[0], "hunger slower with a better Stamina: " + java.util.Arrays.toString(hunger));
        t.succeed();
    }

    /** D, B, S values: S is B x 1.1 and D is B x 0.9, within rounding, and none is equal */
    private static void ratio(GameTestHelper t, String what, double[] v) {
        t.assertTrue(v[1] > 0 && Math.abs(v[2] / v[1] - 1.1) < 2e-3 && Math.abs(v[0] / v[1] - 0.9) < 2e-3,
            what + ": D " + v[0] + ", B " + v[1] + ", S " + v[2] + " (want 0.9, 1, 1.1 of B)");
    }

    /** Power through the real Attack goal: the first bite of a bare Mature on an armorless husk takes 4.4 at S and 3.6 at D */
    @GameTest(template = "floor", timeoutTicks = 200)
    public static void powerOnARealBite(GameTestHelper t) {
        ServerPlayer p = LifeTests.player(t);
        float[][] first = {{-1}, {-1}};
        int[] ranks = {Ranks.S, Ranks.D};
        net.minecraft.world.entity.monster.Husk[] hs = new net.minecraft.world.entity.monster.Husk[2];
        DrekkiEntity d = mature(t, p);
        d.life.ranks = with(Ranks.Stat.POWER, ranks[0]);
        d.abilityAt = Long.MAX_VALUE;
        hs[0] = husk(t, -2);
        bite(d, hs[0]);
        t.onEachTick(() -> {
            if (first[0][0] < 0 && hs[0].getHealth() < 100) {
                first[0][0] = 100 - hs[0].getHealth();
                hs[0].discard();
                d.life.ranks = with(Ranks.Stat.POWER, ranks[1]);
                hs[1] = husk(t, 2);
                bite(d, hs[1]);
            }
            if (hs[1] != null && first[1][0] < 0 && hs[1].getHealth() < 100) first[1][0] = 100 - hs[1].getHealth();
        });
        t.succeedWhen(() -> t.assertTrue(Math.abs(first[0][0] - CombatGoals.BITE * 1.1f) < 0.01f && Math.abs(first[1][0] - CombatGoals.BITE * 0.9f) < 0.01f,
            "the first real bites took " + first[0][0] + " (S) and " + first[1][0] + " (D)"));
    }

    /** Power scales every damage source the stat names: bite, Pounce, Elemental ball, breath (S 1.1, D 0.9 of B;
     *  bare, so the bite's sword cap is not reached) */
    @GameTest(template = "floor", timeoutTicks = 40)
    public static void powerScalesBitePounceBallAndBreath(GameTestHelper t) {
        ServerPlayer p = LifeTests.player(t);
        DrekkiEntity d = CombatTests.out(t, p, 3, Diet.COOKED, Life.Stance.AGGRESSIVE);
        d.setNoAi(true);
        d.setYRot(-90); d.yBodyRot = -90; d.yHeadRot = -90;  /* facing +x */
        var h = MatureTests.EntityAt.husk(t, d, 2, 0);
        h.getAttribute(Attributes.ARMOR).setBaseValue(0);
        h.getAttribute(Attributes.MAX_HEALTH).setBaseValue(1000);
        String[] names = {"bite", "Pounce", "ball", "breath"};
        float[] base = {CombatGoals.BITE, Abilities.POUNCE, dev.frosthaven.ranchercompanion.combat.ElementalBall.DAMAGE, -1};
        for (int k = 0; k < 4; k++) {
            float[] dealt = new float[2];
            int[] ranks = {Ranks.S, Ranks.D};
            for (int i = 0; i < 2; i++) {
                d.life.ranks = with(Ranks.Stat.POWER, ranks[i]);
                h.setHealth(1000); h.invulnerableTime = 0;
                switch (k) {
                    case 0, 1 -> dev.frosthaven.ranchercompanion.item.BardingEnchants.strike(d, h, d.damageSources().mobAttack(d), base[k], true);
                    case 2 -> { var b = RancherCompanion.ELEMENTAL_BALL.get().create(t.getLevel()); b.setOwner(d); b.strike(h); b.discard(); }
                    default -> { d.breathIn = Abilities.BREATH_LEN - Abilities.BREATH_AT; Abilities.tick(d); d.breathIn = 0; }
                }
                dealt[i] = 1000 - h.getHealth();
            }
            float b = k == 3 ? Abilities.breathTick(d) / 0.9f : base[k];  /* the breath's B hit from D's */
            t.assertTrue(Math.abs(dealt[0] - b * 1.1f) < 0.01f && Math.abs(dealt[1] - b * 0.9f) < 0.01f,
                names[k] + ": S " + dealt[0] + " and D " + dealt[1] + ", expected " + b * 1.1f + " and " + b * 0.9f);
        }
        t.succeed();
    }

    private static net.minecraft.world.entity.monster.Husk husk(GameTestHelper t, int dx) {
        var h = t.spawn(EntityType.HUSK, LifeTests.H.offset(dx, 0, 3));
        h.setNoAi(true);
        h.getAttribute(Attributes.ARMOR).setBaseValue(0);
        h.getAttribute(Attributes.MAX_HEALTH).setBaseValue(100);
        h.setHealth(100);
        return h;
    }

    private static void bite(DrekkiEntity d, net.minecraft.world.entity.monster.Husk h) {
        d.moveTo(h.getX() + 1.5, h.getY(), h.getZ());
        d.ordered = h;
        d.setTarget(h);
    }
}
