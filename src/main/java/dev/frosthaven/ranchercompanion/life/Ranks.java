package dev.frosthaven.ranchercompanion.life;

/**
 * A drekki's four stat ranks (spec, Drekki stats; Shane, 2026-12-08). Pure: no Minecraft types, unit tested.
 * A rank is 0..4 for D, C, B, A, S; its points are rank - 2 (D -2 .. S +2), and a drekki's points sum to its coat's
 * budget (muted -2, clear -1, vivid +1, pure and every rare line +3). Each rank changes its stat by 5% a step from B.
 */
public final class Ranks {
    private Ranks() {}

    public enum Stat { POWER, SPEED, TOUGHNESS, STAMINA }

    public static final int D = 0, C = 1, B = 2, A = 3, S = 4, COUNT = 4;
    public static final String LETTERS = "DCBAS";
    /** a stat's chance to move one rank at a hatch from two parents */
    public static final double DRIFT = 0.10;
    /** one-point moves from one stat to another for an egg with no known parents */
    public static final int SWAPS = 2;

    public static int points(int rank) { return rank - B; }

    public static int sum(int[] ranks) { int s = 0; for (int r : ranks) s += points(r); return s; }

    /** the points a coat holds by purity tier (Shane, 2026-12-08): muted -2, clear -1, vivid +1, pure +3; a rare line
     *  counts as pure (Breeding.tier) */
    public static final int[] BUDGET = {-2, -1, 1, 3};

    public static int budget(int line) { return BUDGET[Breeding.tier(line)]; }

    /** the share a rank adds to its stat: D -0.10 .. S +0.10 */
    public static double effect(int rank) { return 0.05 * (rank - B); }

    /** a stat that grows with its rank (damage, speed, health, mood gain): S 1.10, D 0.90 */
    public static double more(int rank) { return 1 + effect(rank); }

    /** a stat that shrinks with its rank (cooldown, hunger): S 0.90, D 1.10 */
    public static double less(int rank) { return 1 - effect(rank); }

    /** every rank B: a drekki with no ranks yet (a guardian, a client that was sent none) */
    public static int[] average() { int[] r = new int[COUNT]; java.util.Arrays.fill(r, B); return r; }

    /** the rank of a stat; B when the drekki has none */
    public static int of(int[] ranks, Stat s) { return ranks == null ? B : ranks[s.ordinal()]; }

    /** to the budget: over it, a random stat above D one down; under it, a random stat below S one up (in place) */
    public static int[] balance(int[] r, int budget, Breeding.Rng rng) {
        while (sum(r) > budget) r[pick(r, true, rng)]--;
        while (sum(r) < budget) r[pick(r, false, rng)]++;
        return r;
    }

    private static int pick(int[] r, boolean down, Breeding.Rng rng) {
        int n = 0;
        for (int x : r) if (down ? x > D : x < S) n++;
        int k = rng.below(n);
        for (int i = 0; i < r.length; i++) if ((down ? r[i] > D : r[i] < S) && k-- == 0) return i;
        throw new IllegalStateException("no stat to move");
    }

    /** the GameTest server's rolls (RancherCompanion sets it there; null in a game): all B, then the budget on Stamina and
     *  Speed (a negative one taken from Stamina, then Speed), always summing to the budget, so the tests written before
     *  ranks keep their health and damage. The stat tests set ranks themselves */
    public static java.util.function.IntFunction<int[]> pinned;

    /** the GameTests' spread for a budget (see {@link #pinned}) */
    public static int[] testSpread(int budget) {
        int[] r = average();
        for (int k = 0; k < budget; k++) r[r[Stat.STAMINA.ordinal()] < S ? Stat.STAMINA.ordinal() : Stat.SPEED.ordinal()]++;
        for (int k = 0; k > budget; k--) r[r[Stat.STAMINA.ordinal()] > D ? Stat.STAMINA.ordinal() : Stat.SPEED.ordinal()]--;
        return r;
    }

    /** a stat tonic in the pairing (Greater: the pup favors the stat; Lesser: it neglects it), or none */
    public record Favor(Stat stat, boolean greater) {}

    /**
     * A hatch from two parents (Shane, 2026-12-08, final): (1) each stat the parents share is the pup's, a stat they
     * differ in is one parent's at even odds; (2) a stat tonic acts (Greater X: the higher parent's X, then one up;
     * Lesser X: X one down and that point to the lowest other stat); (3) the budget fit ({@link #fit}); (4) the variance:
     * each stat has DRIFT to move one rank up or down, then the fit again.
     */
    public static int[] inherit(int[] a, int[] b, int budget, Favor f, Breeding.Rng rng) {
        if (pinned != null) return pinned.apply(budget);
        int[] r = new int[COUNT];
        for (int i = 0; i < COUNT; i++) r[i] = a[i] == b[i] ? a[i] : rng.below(2) == 0 ? a[i] : b[i];
        if (f != null) {
            int x = f.stat().ordinal();
            if (f.greater()) r[x] = Math.min(S, Math.max(a[x], b[x]) + 1);
            else if (r[x] > D) {
                r[x]--;
                int low = lowest(r, x, rng);
                if (low >= 0) r[low]++;
            }
        }
        fit(r, a, b, budget, f, rng);
        for (int i = 0; i < COUNT; i++)
            if (rng.unit() < DRIFT) r[i] = Math.max(D, Math.min(S, r[i] + (rng.below(2) == 0 ? -1 : 1)));
        return fit(r, a, b, budget, f, rng);
    }

    public static int[] inherit(int[] a, int[] b, int budget, Breeding.Rng rng) { return inherit(a, b, budget, null, rng); }

    /** the lowest stat other than x below S (ties at random), or -1 */
    private static int lowest(int[] r, int x, Breeding.Rng rng) {
        int best = S, n = 0;
        for (int i = 0; i < COUNT; i++) if (i != x && r[i] < S) { if (r[i] < best) { best = r[i]; n = 1; } else if (r[i] == best) n++; }
        if (n == 0) return -1;
        int k = rng.below(n);
        for (int i = 0; i < COUNT; i++) if (i != x && r[i] == best && k-- == 0) return i;
        return -1;
    }

    /**
     * The budget fit of a hatch (in place). Spare points, one at a time, to a stat below S: a Greater tonic's stat first;
     * else the stat both parents share at their highest shared rank (ties at random; never a Lesser tonic's stat while
     * another can take it); with no shared rank left to raise, a random one. Over budget, one point at a time from the
     * pup's highest stat (ties at random): a Lesser tonic's stat first while above D, a Greater tonic's stat last.
     */
    static int[] fit(int[] r, int[] a, int[] b, int budget, Favor f, Breeding.Rng rng) {
        int x = f == null ? -1 : f.stat().ordinal();
        while (sum(r) < budget) {
            if (f != null && f.greater() && r[x] < S) { r[x]++; continue; }
            boolean[] ok = new boolean[COUNT];
            int open = 0;
            for (int i = 0; i < COUNT; i++) if (r[i] < S && !(f != null && !f.greater() && i == x)) { ok[i] = true; open++; }
            if (open == 0) for (int i = 0; i < COUNT; i++) if (r[i] < S) { ok[i] = true; open++; }
            int top = -1, n = 0;
            for (int i = 0; i < COUNT; i++) if (ok[i] && a[i] == b[i]) { if (a[i] > top) { top = a[i]; n = 1; } else if (a[i] == top) n++; }
            int k = rng.below(n > 0 ? n : open);
            for (int i = 0; i < COUNT; i++) if (ok[i] && (n == 0 || a[i] == b[i] && a[i] == top) && k-- == 0) { r[i]++; break; }
        }
        while (sum(r) > budget) {
            if (f != null && !f.greater() && r[x] > D) { r[x]--; continue; }
            int top = -1, n = 0;
            for (int i = 0; i < COUNT; i++) if (r[i] > D && i != (f != null && f.greater() ? x : -1)) { if (r[i] > top) { top = r[i]; n = 1; } else if (r[i] == top) n++; }
            if (n == 0) { r[x]--; continue; }  /* only a Greater tonic's stat is left above D */
            int k = rng.below(n);
            for (int i = 0; i < COUNT; i++) if (r[i] == top && i != (f != null && f.greater() ? x : -1) && k-- == 0) { r[i]--; break; }
        }
        return r;
    }

    /** no known parents (a trader or found egg, an egg laid before 0.11.0, a drekki from before 0.11.0): all B, two
     *  one-point moves from a stat above D to another below S, then the budget at random (under it: a random stat below S
     *  up; over it, a muted or clear coat: a random stat above D down) */
    public static int[] fresh(int budget, Breeding.Rng rng) {
        if (pinned != null) return pinned.apply(budget);
        int[] r = average();
        for (int k = 0; k < SWAPS; k++) {
            int from = pick(r, true, rng);
            int n = 0;
            for (int i = 0; i < COUNT; i++) if (i != from && r[i] < S) n++;
            int to = -1, j = rng.below(n);
            for (int i = 0; i < COUNT; i++) if (i != from && r[i] < S && j-- == 0) { to = i; break; }
            r[from]--; r[to]++;
        }
        return balance(r, budget, rng);
    }

    /** the one-time roll of a drekki from before 0.11.0 (or a tamed stray), seeded from its id: whenever and wherever it
     *  is rolled (its record at load, the entity at its first tick, again after a rollback and re-upgrade) it gives the
     *  same ranks */
    public static int[] oneTime(java.util.UUID id, int budget) {
        java.util.Random r = new java.util.Random(id.getMostSignificantBits() ^ id.getLeastSignificantBits());
        return fresh(budget, new Breeding.Rng() {
            public int below(int n) { return r.nextInt(n); }
            public double unit() { return r.nextDouble(); }
        });
    }

    /** packed 3 bits a stat, stat order, for saves and the screens */
    public static int pack(int[] r) { int p = 0; for (int i = 0; i < COUNT; i++) p |= (r[i] & 7) << 3 * i; return p; }

    public static int[] unpack(int p) {
        int[] r = new int[COUNT];
        for (int i = 0; i < COUNT; i++) r[i] = Math.max(D, Math.min(S, p >> 3 * i & 7));
        return r;
    }

    /** a saved array, or null when it is not four ranks in D..S */
    public static int[] valid(int[] r) {
        if (r == null || r.length != COUNT) return null;
        for (int x : r) if (x < D || x > S) return null;
        return r.clone();
    }

    /** Power on a bite (spec, Drekki stats; "a barded drekki never out-damages a same-tier player sword"): the rank scales
     *  the bite with its barding bonus, but never past the same tier's sword per bite ({@code cap}) unless the B bite is
     *  already there (gold), where Power adds nothing. {@code base} is the bite's own damage (a Pounce is two bites' base),
     *  {@code bite} the plain bite's base (4), bonus the barding's. Returns the damage before enchantments */
    public static float bite(float base, float bite, float bonus, int rank, float cap) {
        float plain = bite + bonus, extra = (float) (plain * effect(rank));
        if (extra > 0) extra = Math.min(extra, Math.max(0, cap - plain));
        return (base + bonus) + extra * (base + bonus) / plain;
    }
}
