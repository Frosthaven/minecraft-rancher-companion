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

    /** a random line: any bloodline at any tier, or a rare one */
    private static int line(Breeding.Rng r) { return r.below(3) == 0 ? Breeding.BLOODLINES + r.below(20) : r.below(Breeding.BLOODLINES); }

    private static void inRange(int[] r) { for (int x : r) assertTrue(x >= Ranks.D && x <= Ranks.S, Arrays.toString(r)); }

    /** every pup of many seeded hatches, from parents of every budget, sums to its own coat's budget, each rank D..S */
    @Test
    void everyHatchSumsToItsBudget() {
        Breeding.Rng r = rng(7);
        for (int i = 0; i < 40_000; i++) {
            Ranks.Coat ca = Ranks.coat(line(r), r.below(2) == 0), cb = Ranks.coat(line(r), r.below(2) == 0), cc = Ranks.coat(line(r), r.below(2) == 0);
            int[] a = Ranks.fresh(ca, r), b = Ranks.fresh(cb, r);
            Ranks.Favor f = r.below(3) == 0 ? null : new Ranks.Favor(Ranks.Stat.values()[r.below(4)], r.below(2) == 0);
            int[] child = Ranks.inherit(a, b, cc, f, r);
            assertEquals(cc.budget(), Ranks.sum(child), Arrays.toString(child));
            inRange(child);
            for (int x : child) assertTrue(x <= cc.top(), "under the coat's top: " + Arrays.toString(child));
            assertTrue(Ranks.sCount(child) <= cc.maxS(), cc + " holds at most " + cc.maxS() + " S: " + Arrays.toString(child));
        }
    }

    @Test
    void aParentlessEggAndAnOldDrekkiSumToTheirBudget() {
        Breeding.Rng r = rng(11);
        int[] seenS = new int[Ranks.BUDGET.length];
        for (int t = 0; t < Ranks.BUDGET.length; t++)
            for (int i = 0; i < 5_000; i++) {
                int budget = Ranks.BUDGET[t];
                int[] x = Ranks.fresh(budget, r);
                assertEquals(budget, Ranks.sum(x));
                inRange(x);
                for (int v : x) { assertTrue(v <= Ranks.TOP[t], "tier " + t + " holds no rank over its top: " + Arrays.toString(x)); if (v == Ranks.S) seenS[t]++; }
            }
        assertTrue(seenS[2] > 0 && seenS[3] > 0, "vivid and pure eggs can roll an S");
        int twoS = 0;
        for (int i = 0; i < 5_000; i++) {  /* every coat, a rare line too: S within its allowance, the sum exact */
            Ranks.Coat c = Ranks.coat(line(r));
            int[] x = Ranks.fresh(c, r);
            assertEquals(c.budget(), Ranks.sum(x));
            assertTrue(Ranks.sCount(x) <= c.maxS(), c + ": " + Arrays.toString(x));
        }
        Ranks.Coat rare = Ranks.coat(Breeding.BLOODLINES + 2);
        for (int i = 0; i < 2_000; i++) if (Ranks.sCount(Ranks.inherit(new int[]{4, 4, 2, 1}, new int[]{4, 4, 2, 1}, rare, null, r)) == 2) twoS++;
        assertTrue(twoS > 500, "rare pups reach two S: " + twoS + " of 2000");
        for (int i = 0; i < 2000; i++) {  /* the one-time roll, seeded from the id: capped, and the same twice */
            java.util.UUID id = new java.util.UUID(i, i * 31L);
            int[] m = Ranks.oneTime(id, -2), c = Ranks.oneTime(id, -1);
            assertEquals(Arrays.toString(m), Arrays.toString(Ranks.oneTime(id, -2)));
            for (int v : m) assertTrue(v <= Ranks.A);
            for (int v : c) assertTrue(v <= Ranks.A);
        }
    }

    /** a muted coat's -2 is reached with no stat under D (the fit lowers random stats above D) */
    @Test
    void negativeBudgetsAreReachable() {
        Breeding.Rng r = rng(13);
        for (int i = 0; i < 5000; i++) {
            int[] x = Ranks.fresh(-2, r);
            assertEquals(-2, Ranks.sum(x));
            inRange(x);
        }
    }

    /** a muted egg (budget -2): its two swaps and the fit spread the points, not always the same stat */
    @Test
    void aMutedEggIsNotAlwaysTheSame() {
        Breeding.Rng r = rng(3);
        java.util.Set<String> seen = new java.util.HashSet<>();
        int[] lowered = new int[Ranks.COUNT];
        for (int i = 0; i < 1000; i++) {
            int[] x = Ranks.fresh(-2, r);
            assertEquals(-2, Ranks.sum(x));
            inRange(x);
            seen.add(Arrays.toString(x));
            for (int k = 0; k < Ranks.COUNT; k++) if (x[k] < Ranks.B) lowered[k]++;
        }
        assertTrue(seen.size() > 10, seen.size() + " different muted spreads");
        for (int k = 0; k < Ranks.COUNT; k++) assertTrue(lowered[k] > 100, "stat " + k + " lowered " + lowered[k] + " times");
    }

    /** two A-Power parents give an A-Power pup, or one rank off by the drift, never C or D (the rest B, a vivid pup) */
    @Test
    void twoAPowerParentsGiveAOrAdjacent() {
        Breeding.Rng r = rng(5);
        int[] parent = {Ranks.A, Ranks.B, Ranks.B, Ranks.B};
        int a = 0, n = 20_000;
        for (int i = 0; i < n; i++) {
            int p = Ranks.inherit(parent, parent, 1, r)[Ranks.Stat.POWER.ordinal()];
            assertTrue(p >= Ranks.B, "Power " + Ranks.LETTERS.charAt(p));
            if (p == Ranks.A) a++;
        }
        assertTrue(a > n * 0.6, a + " of " + n + " kept A");
    }

    /** a stat the parents differ in is one parent's at even odds: Power A or C when Speed takes the other parent's (sum
     *  0, nothing for the fit to do at budget 0, no variance) */
    @Test
    void eachStatComesFromEitherParentAtEvenOdds() {
        Breeding.Rng r = new Breeding.Rng() { final Random x = new Random(9); public int below(int n) { return x.nextInt(n); } public double unit() { return 0.99; } };
        int[] a = {Ranks.A, Ranks.C, Ranks.B, Ranks.B}, b = {Ranks.C, Ranks.A, Ranks.B, Ranks.B};
        int high = 0, low = 0, n = 20_000;
        for (int i = 0; i < n; i++) {
            int[] c = Ranks.inherit(a, b, 0, r);
            if (c[0] == Ranks.A && c[1] == Ranks.C) high++; else if (c[0] == Ranks.C && c[1] == Ranks.A) low++;
        }
        assertTrue(Math.abs(high - low) < n * 0.03 && high + low > n * 0.45, high + " from a, " + low + " from b");
    }

    @Test
    void theSameSeedGivesTheSameRanks() {
        assertEquals(Arrays.toString(Ranks.inherit(new int[]{4, 3, 1, 0}, new int[]{0, 1, 3, 4}, 3, rng(42))),
            Arrays.toString(Ranks.inherit(new int[]{4, 3, 1, 0}, new int[]{0, 1, 3, 4}, 3, rng(42))));
    }

    @Test
    void budgetsByCoat() {
        assertEquals(-2, Ranks.budget(0));                              /* muted */
        assertEquals(-1, Ranks.budget(1));                              /* clear */
        assertEquals(1, Ranks.budget(2));                               /* vivid */
        assertEquals(3, Ranks.budget(3));                               /* pure */
        assertEquals(5, Ranks.budget(Breeding.BLOODLINES + 4));         /* a rare line: rare blood awake, +5 */
    }

    /** Power on a bite and a Pounce: the base and barding bonus times the rank's share, at every tier, no cap */
    @Test
    void powerOnABite() {
        assertEquals(4.4f, Ranks.bite(4, 0, Ranks.S), 1e-4);
        assertEquals(3.6f, Ranks.bite(4, 0, Ranks.D), 1e-4);
        assertEquals(8.8f, Ranks.bite(4, 4, Ranks.S), 1e-4, "iron S");
        assertEquals(12.1f, Ranks.bite(4, 7, Ranks.S), 1e-4, "netherite S");
        assertEquals(8f, Ranks.bite(4, 4, Ranks.B), 1e-4);
        assertEquals(12 * 1.1f, Ranks.bite(8, 4, Ranks.S), 1e-4, "a Pounce (8 base, 4 bonus) takes the same share");
    }

    /** identical parents give an exact copy when the variance moves nothing; with it, about 2 in 3 pups are exact and
     *  none is more than one rank off in a stat */
    @Test
    void identicalParentsGiveAnIdenticalPup() {
        int[] p = {Ranks.A, Ranks.B, Ranks.B, Ranks.C};  /* sums to 0, the budget given */
        Breeding.Rng never = new Breeding.Rng() { final Random x = new Random(1); public int below(int n) { return x.nextInt(n); } public double unit() { return 0.99; } };
        assertEquals(Arrays.toString(p), Arrays.toString(Ranks.inherit(p, p, 0, never)));
        int[] q = {Ranks.A, Ranks.A, Ranks.B, Ranks.C};  /* vivid's +1 */
        Breeding.Rng r = rng(21);
        int exact = 0, n = 10_000;
        for (int i = 0; i < n; i++) {
            int[] c = Ranks.inherit(q, q, 1, r);
            if (Arrays.equals(c, q)) exact++;
            for (int k = 0; k < Ranks.COUNT; k++) assertTrue(Math.abs(c[k] - q[k]) <= 1, Arrays.toString(c));
        }
        System.out.println("identical parents: " + exact + " of " + n + " pups exact");
        assertTrue(exact > n * 0.55 && exact < n * 0.8, exact + " of " + n);
    }

    /** spare points: to the stat both parents share at their highest shared rank */
    @Test
    void sparePointsGoToTheHighestSharedStat() {
        Breeding.Rng never = new Breeding.Rng() { final Random x = new Random(2); public int below(int n) { return x.nextInt(n); } public double unit() { return 0.99; } };
        int[] a = {Ranks.C, Ranks.A, Ranks.B, Ranks.C}, b = {Ranks.C, Ranks.A, Ranks.C, Ranks.B};  /* shared: Power C, Speed A */
        for (int i = 0; i < 200; i++) {
            int[] c = Ranks.inherit(a, b, 1, never);
            assertEquals(Ranks.S, c[1], "the spare point went to Speed, the highest shared: " + Arrays.toString(c));
        }
    }

    /** over budget (Shane, 2026-12-18): the stats the parents do not share pay first, so a shared stat stays the pup's
     *  (no variance here); with every stat shared, the lowest shared pays and the highest stay */
    @Test
    void sharedStatsPayLastWhenOverBudget() {
        Breeding.Rng never = new Breeding.Rng() { final Random x = new Random(2); public int below(int n) { return x.nextInt(n); } public double unit() { return 0.99; } };
        Ranks.Coat pure = Ranks.coatFor(3);
        int[] a = {Ranks.A, Ranks.B, Ranks.B, Ranks.S}, b = {Ranks.B, Ranks.A, Ranks.B, Ranks.S};  /* shared: Toughness B, Stamina S */
        for (int i = 0; i < 2_000; i++) {
            int[] c = Ranks.inherit(a, b, pure, null, never);
            assertEquals(Ranks.S, c[3], "the shared S stays: " + Arrays.toString(c));
        }
        int[] rare = {Ranks.S, Ranks.A, Ranks.B, Ranks.S};  /* +5 parents, a +3 pup with one S: 2 over */
        for (int i = 0; i < 2_000; i++) {
            int[] c = Ranks.inherit(rare, rare, pure, null, never);
            assertEquals(1, Ranks.sCount(c), "one S is the coat's allowance: " + Arrays.toString(c));
            assertEquals(Ranks.A, c[1], "Speed (A) is above the lowest shared stat and stays: " + Arrays.toString(c));
            assertEquals(Ranks.C, c[2], "Toughness, the lowest shared stat, paid: " + Arrays.toString(c));
        }
        int[] all = {Ranks.A, Ranks.A, Ranks.B, Ranks.B};  /* every stat shared, 2 over a muted -2... 4 over: the two A stay, the two B pay */
        for (int i = 0; i < 2_000; i++) {
            int[] c = Ranks.inherit(all, all, Ranks.coatFor(-2), null, never);
            assertEquals(Ranks.A, c[0], "locked: " + Arrays.toString(c));
            assertEquals(Ranks.A, c[1], "locked: " + Arrays.toString(c));
            assertEquals(Ranks.D, c[2], Arrays.toString(c));
            assertEquals(Ranks.D, c[3], Arrays.toString(c));
        }
        int[] hi = {Ranks.S, Ranks.A, Ranks.B, Ranks.B};  /* every stat shared, 3 over 2: a B pays, the S stays */
        int[] c = Ranks.inherit(hi, hi, 2, never);
        assertEquals(Ranks.S, c[0], Arrays.toString(c));
        assertEquals(Ranks.A, c[1], Arrays.toString(c));
    }

    /** the variance is the one thing that moves a shared top stat: identical pure parents with S Stamina lose it only by
     *  its own 5% move down, and that move is kept (the fit does not hand the rank back) */
    @Test
    void aSharedTopStatMovesOnlyByItsOwnVariance() {
        Breeding.Rng r = rng(21);
        Ranks.Coat pure = Ranks.coatFor(3);
        int[] p = {Ranks.A, Ranks.B, Ranks.B, Ranks.S}, q = {Ranks.B, Ranks.A, Ranks.B, Ranks.S};
        int n = 40_000;
        for (int[][] pair : new int[][][] {{p, p}, {p, q}}) {
            int kept = 0;
            for (int i = 0; i < n; i++) {
                int s = Ranks.inherit(pair[0], pair[1], pure, null, r)[3];
                assertTrue(s >= Ranks.A, "one rank at most");
                if (s == Ranks.S) kept++;
            }
            System.out.println("shared S kept: " + kept + " of " + n);
            assertTrue(kept > n * 0.93 && kept < n * 0.97, kept + " of " + n + " kept the shared S (5% variance down)");
        }
    }

    /** a stat tonic only rearranges the spread the same seed gives without it (Shane, 2026-12-08, 0.11.1): Greater X puts
     *  the highest value on X, Lesser X the lowest; the same values, the sum, the top and the S allowance, every coat (rare
     *  blood too); at most two stats change (X and the one it swapped with), none when X already held the extreme */
    @Test
    void statTonicsRearrangeTheSameSpread() {
        Breeding.Rng pick = rng(31);
        for (int i = 0; i < 40_000; i++) {
            Ranks.Coat ca = Ranks.coat(line(pick), pick.below(2) == 0), cb = Ranks.coat(line(pick), pick.below(2) == 0), cc = Ranks.coat(line(pick), pick.below(2) == 0);
            int[] a = Ranks.fresh(ca, pick), b = Ranks.fresh(cb, pick);
            int x = pick.below(Ranks.COUNT);
            long seed = pick.below(Integer.MAX_VALUE);
            int[] plain = Ranks.inherit(a, b, cc, null, rng(seed));
            for (boolean greater : new boolean[]{true, false}) {
                int[] t = Ranks.inherit(a, b, cc, new Ranks.Favor(Ranks.Stat.values()[x], greater), rng(seed));
                String what = (greater ? "Greater " : "Lesser ") + x + " on " + Arrays.toString(plain) + " -> " + Arrays.toString(t);
                int[] ps = plain.clone(), ts = t.clone();
                Arrays.sort(ps); Arrays.sort(ts);
                assertEquals(Arrays.toString(ps), Arrays.toString(ts), "the same values: " + what);
                assertEquals(greater ? ps[Ranks.COUNT - 1] : ps[0], t[x], "X holds the " + (greater ? "highest" : "lowest") + ": " + what);
                assertEquals(cc.budget(), Ranks.sum(t), what);
                for (int v : t) assertTrue(v >= Ranks.D && v <= cc.top(), "under the coat's top: " + what);
                assertTrue(Ranks.sCount(t) <= cc.maxS(), cc + ": " + what);
                int moved = 0;
                for (int k = 0; k < Ranks.COUNT; k++) if (t[k] != plain[k]) moved++;
                if (plain[x] == t[x]) assertEquals(0, moved, "X already held it: unchanged: " + what);
                else assertEquals(2, moved, "one swap: " + what);
            }
        }
    }

    /** ties: X already holding a value equal to the extreme keeps the spread; else X swaps with the first stat in stat order
     *  (Power, Speed, Toughness, Stamina) holding it */
    @Test
    void statTonicTies() {
        int[] r = {Ranks.A, Ranks.S, Ranks.S, Ranks.B};
        assertEquals(Arrays.toString(r), Arrays.toString(Ranks.rearrange(r, new Ranks.Favor(Ranks.Stat.TOUGHNESS, true))), "Toughness already holds an S");
        assertEquals(Arrays.toString(new int[]{Ranks.A, Ranks.B, Ranks.S, Ranks.S}), Arrays.toString(Ranks.rearrange(r, new Ranks.Favor(Ranks.Stat.STAMINA, true))), "Stamina swaps with Speed, the first S");
        assertEquals(Arrays.toString(new int[]{Ranks.S, Ranks.A, Ranks.S, Ranks.B}), Arrays.toString(Ranks.rearrange(r, new Ranks.Favor(Ranks.Stat.POWER, true))), "Power swaps with Speed");
        int[] l = {Ranks.C, Ranks.B, Ranks.C, Ranks.A};
        assertEquals(Arrays.toString(l), Arrays.toString(Ranks.rearrange(l, new Ranks.Favor(Ranks.Stat.TOUGHNESS, false))), "Toughness already holds a C");
        assertEquals(Arrays.toString(new int[]{Ranks.A, Ranks.B, Ranks.C, Ranks.C}), Arrays.toString(Ranks.rearrange(l, new Ranks.Favor(Ranks.Stat.STAMINA, false))), "Stamina swaps with Power, the first C");
        assertEquals(Arrays.toString(l), Arrays.toString(Ranks.rearrange(l, null)), "no tonic");
        int[] flat = {Ranks.B, Ranks.B, Ranks.B, Ranks.B};
        assertEquals(Arrays.toString(flat), Arrays.toString(Ranks.rearrange(flat, new Ranks.Favor(Ranks.Stat.SPEED, true))), "all equal: nothing moves");
    }

    /** the top by coat: Greater X on a clear pup leaves X at most A (its highest value), the sum exact; an S parent gives
     *  a muted pup at most A. Muted -2 and clear -1 are always reachable with ranks in D..A (all A is +4, all D -8) */
    @Test
    void theCoatsTopRank() {
        Breeding.Rng never = new Breeding.Rng() { final Random x = new Random(4); public int below(int n) { return x.nextInt(n); } public double unit() { return 0.99; } };
        int[] a = {Ranks.A, Ranks.B, Ranks.C, Ranks.C}, b = {Ranks.B, Ranks.B, Ranks.C, Ranks.C};
        for (int i = 0; i < 200; i++) {
            int[] c = Ranks.inherit(a, b, -1, new Ranks.Favor(Ranks.Stat.POWER, true), never);
            assertEquals(Ranks.A, c[0], "Greater Power on a clear pup: its highest, A: " + Arrays.toString(c));
            assertEquals(-1, Ranks.sum(c));
        }
        Breeding.Rng r = rng(17);
        int[] s = {Ranks.S, Ranks.S, Ranks.D, Ranks.D};
        for (int i = 0; i < 5000; i++) {
            int[] c = Ranks.inherit(s, s, -2, r);
            for (int v : c) assertTrue(v <= Ranks.A, "an S parent gives a muted pup at most A: " + Arrays.toString(c));
            assertEquals(-2, Ranks.sum(c));
        }
    }

    /** pure allows one S: two S-S-x-x parents give a pure pup one S at most; Greater X moves the single S to X. Vivid +1
     *  and pure +3 stay reachable with one S (S A A A is +5), a rare line +3 with two (S S B C) */
    @Test
    void howManySACoatHolds() {
        Breeding.Rng r = rng(23);
        Ranks.Coat pure = Ranks.coat(3);
        int[] p = {Ranks.S, Ranks.S, Ranks.B, Ranks.C};
        for (int i = 0; i < 5000; i++) {
            int[] c = Ranks.inherit(p, p, pure, null, r);
            assertTrue(Ranks.sCount(c) <= 1 && Ranks.sum(c) == 3, "a pure pup holds one S at most: " + Arrays.toString(c));
        }
        Breeding.Rng never = new Breeding.Rng() { final Random x = new Random(6); public int below(int n) { return x.nextInt(n); } public double unit() { return 0.99; } };
        int[] a = {Ranks.S, Ranks.B, Ranks.A, Ranks.C}, b = {Ranks.S, Ranks.A, Ranks.B, Ranks.C};
        for (int i = 0; i < 200; i++) {
            int[] c = Ranks.inherit(a, b, pure, new Ranks.Favor(Ranks.Stat.SPEED, true), never);
            assertEquals(Ranks.S, c[1], "Greater Speed takes the single S: " + Arrays.toString(c));
            assertTrue(Ranks.sCount(c) == 1 && Ranks.sum(c) == 3, "one S, the sum exact: " + Arrays.toString(c));
        }
    }

    /** rare blood: +5 and two S only on a pure coat or a rare line; a pure non-carrier stays at +3 and one S; a pure carrier
     *  reaches S S A B (+5 with ranks to S and two S: reachable); carried on a vivid coat it does nothing */
    @Test
    void rareBloodWakesOnAPureCoat() {
        assertEquals(new Ranks.Coat(5, Ranks.S, 2), Ranks.coat(3, true));
        assertEquals(new Ranks.Coat(3, Ranks.S, 1), Ranks.coat(3, false));
        assertEquals(new Ranks.Coat(1, Ranks.S, 1), Ranks.coat(2, true), "vivid: dormant");
        assertEquals(new Ranks.Coat(-1, Ranks.A, 0), Ranks.coat(1, true), "clear: dormant");
        assertEquals(new Ranks.Coat(5, Ranks.S, 2), Ranks.coat(Breeding.BLOODLINES + 1, false), "a rare line: awake whatever the flag");
        Breeding.Rng r = rng(29);
        int ssab = 0;
        int[] p = {Ranks.S, Ranks.A, Ranks.A, Ranks.B};
        for (int i = 0; i < 5000; i++) {
            int[] c = Ranks.inherit(p, new int[]{Ranks.A, Ranks.S, Ranks.A, Ranks.B}, Ranks.coat(3, true), null, r);
            assertEquals(5, Ranks.sum(c)); assertTrue(Ranks.sCount(c) <= 2);
            int[] sorted = c.clone(); Arrays.sort(sorted);
            if (Arrays.equals(sorted, new int[]{Ranks.B, Ranks.A, Ranks.S, Ranks.S})) ssab++;
            int[] n = Ranks.inherit(p, p, Ranks.coat(3, false), null, r);
            assertTrue(Ranks.sum(n) == 3 && Ranks.sCount(n) <= 1, "a pure non-carrier: +3, one S: " + Arrays.toString(n));
        }
        assertTrue(ssab > 0, "a pure carrier reaches S S A B");
    }

    /** rare blood's inheritance: both parents carry, always; one, about half; none, never (a rare line always) */
    @Test
    void rareBloodPassesAtTheseOdds() {
        Breeding.Rng r = rng(37);
        int one = 0, n = 10_000;
        for (int i = 0; i < n; i++) {
            assertTrue(Ranks.carries(true, true, false, r));
            assertTrue(!Ranks.carries(false, false, false, r));
            assertTrue(Ranks.carries(false, false, true, r), "a rare line always carries");
            if (Ranks.carries(true, false, false, r)) one++;
        }
        assertTrue(Math.abs(one - n * Ranks.CARRY) < n * 0.03, one + " of " + n + " with one carrier");
    }

    @Test
    void packAndUnpack() {
        int[] r = {4, 0, 3, 1};
        assertEquals(Arrays.toString(r), Arrays.toString(Ranks.unpack(Ranks.pack(r))));
    }
}
