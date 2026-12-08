package dev.frosthaven.ranchercompanion;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.frosthaven.ranchercompanion.life.Breeding;
import dev.frosthaven.ranchercompanion.life.Ranks;
import java.util.Arrays;
import java.util.Random;
import org.junit.jupiter.api.Test;

/** The drekki stat ranks (spec, Drekki stats): budgets, inheritance, the parentless roll and Power's sword cap. */
class RanksTest {
    private static Breeding.Rng rng(long seed) {
        Random r = new Random(seed);
        return new Breeding.Rng() {
            public int below(int n) { return r.nextInt(n); }
            public double unit() { return r.nextDouble(); }
        };
    }

    private static void inRange(int[] r) { for (int x : r) assertTrue(x >= Ranks.D && x <= Ranks.S, Arrays.toString(r)); }

    /** every pup of many seeded hatches, from parents of every budget, sums to its own coat's budget, each rank D..S */
    @Test
    void everyHatchSumsToItsBudget() {
        Breeding.Rng r = rng(7);
        for (int i = 0; i < 20_000; i++) {
            int[] a = Ranks.fresh(r.below(4), r), b = Ranks.fresh(r.below(4), r);
            int budget = r.below(4);
            int[] child = Ranks.inherit(a, b, budget, r);
            assertEquals(budget, Ranks.sum(child), Arrays.toString(child));
            inRange(child);
        }
    }

    @Test
    void aParentlessEggAndAnOldDrekkiSumToTheirBudget() {
        Breeding.Rng r = rng(11);
        for (int budget = 0; budget <= 3; budget++)
            for (int i = 0; i < 5_000; i++) {
                int[] x = Ranks.fresh(budget, r);
                assertEquals(budget, Ranks.sum(x));
                inRange(x);
            }
    }

    /** a muted egg's three swaps move points, they do not always cancel out: some stat leaves B */
    @Test
    void aMutedEggIsNotAlwaysAllB() {
        Breeding.Rng r = rng(3);
        int plain = 0;
        for (int i = 0; i < 1000; i++) if (Arrays.equals(Ranks.fresh(0, r), Ranks.average())) plain++;
        assertTrue(plain < 200, plain + " of 1000 all B");
    }

    /** two A-Power parents give an A-Power pup, or one rank off by the drift, never C or D (the rest B, a vivid pup) */
    @Test
    void twoAPowerParentsGiveAOrAdjacent() {
        Breeding.Rng r = rng(5);
        int[] parent = {Ranks.A, Ranks.B, Ranks.B, Ranks.B, Ranks.B};
        int a = 0, n = 20_000;
        for (int i = 0; i < n; i++) {
            int p = Ranks.inherit(parent, parent, 2, r)[Ranks.Stat.POWER.ordinal()];
            assertTrue(p >= Ranks.B, "Power " + Ranks.LETTERS.charAt(p));
            if (p == Ranks.A) a++;
        }
        assertTrue(a > n * 0.6, a + " of " + n + " kept A");
    }

    /** each stat is one parent's at even odds: S from one parent and D from the other split about half and half */
    @Test
    void eachStatComesFromEitherParentAtEvenOdds() {
        Breeding.Rng r = rng(9);
        int[] a = {Ranks.S, Ranks.B, Ranks.B, Ranks.B, Ranks.B}, b = {Ranks.D, Ranks.B, Ranks.B, Ranks.B, Ranks.B};
        int high = 0, low = 0, n = 20_000;
        for (int i = 0; i < n; i++) {
            int p = Ranks.inherit(a, b, 0, r)[0];
            if (p >= Ranks.A) high++; else if (p <= Ranks.C) low++;
        }
        assertTrue(Math.abs(high - low) < n * 0.05, high + " high, " + low + " low");
    }

    @Test
    void theSameSeedGivesTheSameRanks() {
        assertEquals(Arrays.toString(Ranks.inherit(new int[]{4, 3, 2, 1, 0}, new int[]{0, 1, 2, 3, 4}, 3, rng(42))),
            Arrays.toString(Ranks.inherit(new int[]{4, 3, 2, 1, 0}, new int[]{0, 1, 2, 3, 4}, 3, rng(42))));
    }

    @Test
    void budgetsByCoat() {
        assertEquals(0, Ranks.budget(0));                               /* muted */
        assertEquals(1, Ranks.budget(1));                               /* clear */
        assertEquals(2, Ranks.budget(2));                               /* vivid */
        assertEquals(3, Ranks.budget(3));                               /* pure */
        assertEquals(3, Ranks.budget(Breeding.BLOODLINES + 4));         /* a rare line */
    }

    /** Power on a bite: S and D move the bite with its bonus by a tenth, never past the same tier's sword a bite; a
     *  Pounce (two bites' base) takes the same share */
    @Test
    void powerOnABite() {
        float wood = 5.76f, iron = 8.64f, netherite = 11.52f;
        assertEquals(4.4f, Ranks.bite(4, 4, 0, Ranks.S, wood), 1e-4);
        assertEquals(3.6f, Ranks.bite(4, 4, 0, Ranks.D, wood), 1e-4);
        assertEquals(8.64f, Ranks.bite(4, 4, 4, Ranks.S, iron), 1e-4, "iron S: 8.8 capped at the iron sword's 8.64");
        assertEquals(7.2f, Ranks.bite(4, 4, 4, Ranks.D, iron), 1e-4);
        assertEquals(11.52f, Ranks.bite(4, 4, 7, Ranks.S, netherite), 1e-4);
        assertEquals(9, Ranks.bite(4, 4, 5, Ranks.S, 5.76f), 1e-4, "gold's B bite is past its sword already: no more");
        assertEquals(8f, Ranks.bite(4, 4, 4, Ranks.B, iron), 1e-4);
        assertEquals(12 * 1.1f, Ranks.bite(8, 4, 4, Ranks.S, 100), 1e-4, "a Pounce (8 base, 4 bonus) takes the bite's tenth");
    }

    @Test
    void packAndUnpack() {
        int[] r = {4, 0, 3, 1, 2};
        assertEquals(Arrays.toString(r), Arrays.toString(Ranks.unpack(Ranks.pack(r))));
    }
}
