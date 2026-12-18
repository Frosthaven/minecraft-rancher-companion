package dev.frosthaven.ranchercompanion.life;

/**
 * A drekki's four stat ranks (spec, Drekki stats; Shane, 2026-12-08). Pure: no Minecraft types, unit tested.
 * A rank is 0..4 for D, C, B, A, S; its points are rank - 2 (D -2 .. S +2), and a drekki's points sum to its coat's
 * budget (muted -2, clear -1, vivid +1, pure +3; rare blood awake, a rare line or a carrying pure coat, +5). Each rank
 * changes its stat by 5% a step from B.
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

    /** the points a coat holds by purity tier (Shane, 2026-12-08): muted -2, clear -1, vivid +1, pure +3; awake rare blood
     *  (every rare line, a carrying pure coat) +5 instead (coat(line, rareBlood)) */
    public static final int[] BUDGET = {-2, -1, 1, 3};

    public static int budget(int line) { return coat(line).budget(); }

    /** the best rank a coat can hold in any stat (Shane, 2026-12-08): muted and clear A, vivid, pure and every rare line S.
     *  Every budget stays reachable: muted -2 and clear -1 lie between all D (-8) and all A (+4) */
    public static final int[] TOP = {A, A, S, S};

    public static int top(int line) { return TOP[Breeding.tier(line)]; }

    /** how many S a coat may hold (Shane, 2026-12-08): muted 0, clear 0, vivid 1, pure 1 (by tier); awake rare blood 2 */
    public static final int[] S_COUNT = {0, 0, 1, 1};

    /** what a coat allows: its budget, its top rank, its number of S */
    public record Coat(int budget, int top, int maxS) {}

    /** rare blood (Shane, 2026-12-08), awake: a rare line's coat, or a pure coat that carries it, holds +5 and two S */
    public static final int RARE_BLOOD_BUDGET = 5, RARE_BLOOD_S = 2;
    /** the chance a pup of exactly one carrier carries rare blood */
    public static final double CARRY = 0.25;  /* Shane, 2026-12-08: was 1/2 */

    /** a coat without rare blood (or a rare line, which always carries) */
    public static Coat coat(int line) { return coat(line, false); }

    /** a coat by its line and whether it carries rare blood: the one place budget, top and S allowance come from. Rare blood
     *  wakes only on a pure coat or a rare line (+5, two S); on a lower coat it is carried and passed on, no more */
    public static Coat coat(int line, boolean rareBlood) {
        int t = Breeding.tier(line);
        boolean awake = Breeding.family(line) < 0 || rareBlood && t == TOP.length - 1;
        if (awake) return new Coat(RARE_BLOOD_BUDGET, S, RARE_BLOOD_S);
        return new Coat(BUDGET[t], TOP[t], S_COUNT[t]);
    }

    /** rare blood is awake on this coat */
    public static boolean bloodAwake(int line, boolean rareBlood) { return Breeding.family(line) < 0 || rareBlood && Breeding.tier(line) == TOP.length - 1; }

    /** a pup's rare blood: a rare line always; both parents carrying, always; one, at CARRY; none, never */
    public static boolean carries(boolean a, boolean b, boolean rareLine, Breeding.Rng rng) {
        if (rareLine || a && b) return true;
        return (a || b) && rng.unit() < CARRY;
    }

    /** the coat a bare budget names (each tier has its own; +3 is pure, +5 awake rare blood); any other budget (the pure
     *  tests): S, no S limit */
    public static Coat coatFor(int budget) {
        for (int i = 0; i < BUDGET.length; i++) if (BUDGET[i] == budget) return new Coat(budget, TOP[i], S_COUNT[i]);
        if (budget == RARE_BLOOD_BUDGET) return new Coat(budget, S, RARE_BLOOD_S);
        return new Coat(budget, S, COUNT);
    }

    public static int sCount(int[] r) { int n = 0; for (int x : r) if (x == S) n++; return n; }

    /** one more rank in stat i keeps the coat's rules: under its top, and no S past its allowance */
    static boolean canRaise(int[] r, int i, Coat c) { return r[i] < c.top() && !(r[i] + 1 == S && sCount(r) >= c.maxS()); }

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

    /** to the budget: over it, a random stat above D one down; under it, a random stat the coat lets rise one up (in place) */
    public static int[] balance(int[] r, int budget, Breeding.Rng rng) { return balance(r, coatFor(budget), rng); }

    static int[] balance(int[] r, Coat c, Breeding.Rng rng) {
        while (sum(r) > c.budget()) r[pickDown(r, rng)]--;
        while (sum(r) < c.budget()) r[pickUp(r, c, -1, rng)]++;
        return r;
    }

    private static int pickDown(int[] r, Breeding.Rng rng) {
        int n = 0;
        for (int x : r) if (x > D) n++;
        int k = rng.below(n);
        for (int i = 0; i < r.length; i++) if (r[i] > D && k-- == 0) return i;
        throw new IllegalStateException("no stat to lower");
    }

    /** a random stat other than `not` the coat lets rise */
    private static int pickUp(int[] r, Coat c, int not, Breeding.Rng rng) {
        int n = 0;
        for (int i = 0; i < r.length; i++) if (i != not && canRaise(r, i, c)) n++;
        int k = rng.below(n);
        for (int i = 0; i < r.length; i++) if (i != not && canRaise(r, i, c) && k-- == 0) return i;
        throw new IllegalStateException("no stat to raise");
    }

    /** the GameTest server's rolls (RancherCompanion sets it there; null in a game): all B, then the budget on Stamina and
     *  Speed (a negative one taken from Stamina, then Speed), always summing to the budget, so the tests written before
     *  ranks keep their health and damage. The stat tests set ranks themselves */
    public static java.util.function.IntFunction<int[]> pinned;

    /** the GameTests' spread for a budget (see {@link #pinned}) */
    public static int[] testSpread(int budget) {
        int[] r = average();
        for (int k = 0; k < budget; k++) r[r[Stat.STAMINA.ordinal()] < S ? Stat.STAMINA.ordinal() : r[Stat.SPEED.ordinal()] < A ? Stat.SPEED.ordinal() : Stat.TOUGHNESS.ordinal()]++;  /* one S: Stamina's */
        for (int k = 0; k > budget; k--) r[r[Stat.STAMINA.ordinal()] > D ? Stat.STAMINA.ordinal() : Stat.SPEED.ordinal()]--;
        return r;
    }

    /** a stat tonic in the pairing (Greater X: X takes the pup's highest value; Lesser X: its lowest), or none */
    public record Favor(Stat stat, boolean greater) {}

    /**
     * A hatch from two parents (Shane, 2026-12-08; the cut order and the kept variance 2026-12-18): (1) each stat the
     * parents share is the pup's, a stat they differ in is one parent's at even odds, cut to the pup's coat (its top rank;
     * S past its allowance: the S both parents share is kept, else a random one, the others lowered to A); (2) the budget
     * fit ({@link #fit}); (3) the variance: each stat has DRIFT to move one rank up or down (up only where the coat
     * allows), then the fit again, which leaves the stats that just moved alone while another stat can pay or take the
     * point (before, the fit gave a shared top stat its lost rank straight back); (4) a stat tonic rearranges the result
     * ({@link #rearrange}; Shane, 2026-12-08, 0.11.1). So a stat the parents share changes by its own variance, by the
     * coat's top and S allowance, or, for a shared stat that is not one of the two highest shared, when the unshared stats cannot pay for the budget.
     * Every budget is reachable: muted -2 and clear -1 with ranks D..A (+4 at best), vivid +1 and pure +3 with one S
     * (S A A A is +5), awake rare blood +5 with two (S S A B).
     */
    public static int[] inherit(int[] a, int[] b, int budget, Favor f, Breeding.Rng rng) { return inherit(a, b, coatFor(budget), f, rng); }

    public static int[] inherit(int[] a, int[] b, int budget, Breeding.Rng rng) { return inherit(a, b, budget, null, rng); }

    public static int[] inherit(int[] a, int[] b, Coat c, Favor f, Breeding.Rng rng) {
        int[] r;
        if (pinned != null) r = pinned.apply(c.budget());
        else {
            r = new int[COUNT];
            for (int i = 0; i < COUNT; i++) r[i] = Math.min(c.top(), a[i] == b[i] ? a[i] : rng.below(2) == 0 ? a[i] : b[i]);
            trimS(r, a, b, c, rng);
            fit(r, a, b, c, null, rng);
            int[] moved = new int[COUNT];  /* the variance: +1 up, -1 down */
            for (int i = 0; i < COUNT; i++)
                if (rng.unit() < DRIFT) {
                    boolean up = rng.below(2) == 1;
                    if (!up) { if (r[i] > D) { r[i]--; moved[i] = -1; } }
                    else if (canRaise(r, i, c)) { r[i]++; moved[i] = 1; }  /* past the top or a new S past the allowance: nothing */
                }
            fit(r, a, b, c, moved, rng);
        }
        int[] out = rearrange(r, f);
        if (sum(out) != c.budget() || sCount(out) > c.maxS()) throw new IllegalStateException("a tonic broke the coat's rules: " + java.util.Arrays.toString(out));
        for (int x : out) if (x < D || x > c.top()) throw new IllegalStateException("a tonic broke the coat's top: " + java.util.Arrays.toString(out));
        return out;
    }

    /**
     * A stat tonic, the last step of a hatch (Shane, 2026-12-08, 0.11.1): the four values are kept and only moved between
     * the stats. Greater X: X holds the highest value; if it already holds a value equal to it, nothing changes, else X
     * swaps with the stat holding it (the first in stat order on a tie). Lesser X: the same with the lowest value. A
     * permutation, so the sum, the top and the S count stay as they were. Returns a new array; none: a copy.
     */
    public static int[] rearrange(int[] r, Favor f) {
        int[] out = r.clone();
        if (f == null) return out;
        int x = f.stat().ordinal(), pick = 0;
        for (int i = 1; i < COUNT; i++) if (f.greater() ? out[i] > out[pick] : out[i] < out[pick]) pick = i;
        if (out[x] != out[pick]) { int t = out[x]; out[x] = out[pick]; out[pick] = t; }
        return out;
    }

    /** S past the coat's allowance: kept in stats both parents hold at S, then at random; every other S lowered to A */
    private static void trimS(int[] r, int[] a, int[] b, Coat c, Breeding.Rng rng) {
        while (sCount(r) > c.maxS()) {
            java.util.List<Integer> drop = new java.util.ArrayList<>();
            for (int i = 0; i < COUNT; i++) if (r[i] == S && !(a[i] == S && b[i] == S)) drop.add(i);
            if (drop.isEmpty()) for (int i = 0; i < COUNT; i++) if (r[i] == S) drop.add(i);
            r[drop.get(rng.below(drop.size()))] = A;
        }
    }

    /**
     * The budget fit of a hatch (in place). Spare points, one at a time, to a stat the coat lets rise (under its top, no S
     * past its allowance): the stat both parents share at their highest shared rank (ties at random); with no shared rank
     * left to raise, a random one. Over budget, one point at a time (Shane, 2026-12-18: the two highest stats the
     * parents share are locked): first from the highest stat the parents do not share (ties at random), down to D; then
     * from the other shared stats, the lowest first; the two locked stats pay only when nothing else is above D. `held`
     * (null: none) names stats the variance just moved (+1 up, -1 down): they take no point while another stat can; one
     * moved up pays only after each unlocked shared stat paid one (its move is given back; a locked stat never pays for
     * a move), one moved down pays last of all; spare points go one to a stat before any takes two.
     */
    static int[] fit(int[] r, int[] a, int[] b, Coat c, int[] held, Breeding.Rng rng) {
        boolean[] got = new boolean[COUNT];  /* after the variance: each stat takes one point before any takes two */
        while (sum(r) < c.budget()) {
            boolean[] ok = new boolean[COUNT];
            boolean left = false;
            for (int i = 0; i < COUNT; i++) if (canRaise(r, i, c) && !got[i]) left = true;
            if (!left || held == null) java.util.Arrays.fill(got, false);  /* the first fit keeps its order: all to the highest shared */
            for (int i = 0; i < COUNT; i++) ok[i] = canRaise(r, i, c) && !got[i];
            free(ok, held);
            int top = -1, n = 0, open = 0;
            for (int i = 0; i < COUNT; i++) if (ok[i]) { open++; if (a[i] == b[i]) { if (a[i] > top) { top = a[i]; n = 1; } else if (a[i] == top) n++; } }
            int k = rng.below(n > 0 ? n : open);
            for (int i = 0; i < COUNT; i++) if (ok[i] && (n == 0 || a[i] == b[i] && a[i] == top) && k-- == 0) { r[i]++; got[i] = true; break; }
        }
        /* who pays, by class: 0 unshared, 1 shared and not locked, 2 the two highest shared (locked), 3 moved up by the
           variance, 4 moved down by it (pays last of all).
           The unshared pay down to D first; then the other shared stats and the ones moved up take turns, a shared stat first
           (so a move the others cannot pay for is given back); a locked stat pays only when nothing else is above D */
        int[] cls = new int[COUNT];
        int l1 = -1, l2 = -1;
        for (int i = 0; i < COUNT; i++) {
            if (a[i] != b[i]) continue;
            cls[i] = 1;
            if (l1 < 0 || a[i] > a[l1] || a[i] == a[l1] && rng.below(2) == 0) { l2 = l1; l1 = i; }
            else if (l2 < 0 || a[i] > a[l2] || a[i] == a[l2] && rng.below(2) == 0) l2 = i;
        }
        if (l1 >= 0) cls[l1] = 2;
        if (l2 >= 0) cls[l2] = 2;
        if (held != null) for (int i = 0; i < COUNT; i++) if (held[i] != 0) cls[i] = held[i] > 0 ? 3 : 4;
        int[] tier = new int[COUNT];  /* 0 unshared, 1 shared or moved up, 2 locked, 3 moved down */
        for (int i = 0; i < COUNT; i++) tier[i] = cls[i] == 3 ? 1 : cls[i] == 4 ? 3 : cls[i];
        boolean[] paid = new boolean[COUNT];  /* in tiers 1 and 2 each stat pays once before any pays twice */
        while (sum(r) > c.budget()) {
            int t = 9;
            for (int i = 0; i < COUNT; i++) if (r[i] > D) t = Math.min(t, tier[i]);
            boolean left = false;
            for (int i = 0; i < COUNT; i++) if (r[i] > D && tier[i] == t && !paid[i]) left = true;
            if (!left) java.util.Arrays.fill(paid, false);
            int pick = -1, n = 0;  /* unshared: the highest; else a shared stat before a moved one, the lowest first */
            for (int i = 0; i < COUNT; i++) {
                if (r[i] <= D || tier[i] != t || t > 0 && paid[i]) continue;
                int d = pick < 0 ? 1 : cls[i] != cls[pick] ? cls[pick] - cls[i] : t == 0 ? r[i] - r[pick] : r[pick] - r[i];
                if (d > 0) { pick = i; n = 1; } else if (d == 0) n++;
            }
            int k = rng.below(n);
            for (int i = 0; i < COUNT; i++) if (r[i] > D && cls[i] == cls[pick] && r[i] == r[pick] && !(t > 0 && paid[i]) && k-- == 0) { r[i]--; paid[i] = true; break; }
        }
        return r;
    }

    /** the held stats leave the candidates while another candidate is left */
    private static void free(boolean[] ok, int[] held) {
        if (held == null) return;
        boolean other = false;
        for (int i = 0; i < COUNT; i++) if (ok[i] && held[i] == 0) other = true;
        if (other) for (int i = 0; i < COUNT; i++) if (held[i] != 0) ok[i] = false;
    }

    /** no known parents (a trader or found egg, an egg laid before 0.11.0, a drekki from before 0.11.0): all B, two
     *  one-point moves from a stat above D to another the coat lets rise, then the budget at random (under it: a random
     *  stat the coat lets rise up; over it, a muted or clear coat: a random stat above D down) */
    public static int[] fresh(int budget, Breeding.Rng rng) { return fresh(coatFor(budget), rng); }

    public static int[] fresh(Coat c, Breeding.Rng rng) {
        if (pinned != null) return pinned.apply(c.budget());
        int[] r = average();
        for (int k = 0; k < SWAPS; k++) {
            int from = pickDown(r, rng);
            r[from]--;
            r[pickUp(r, c, from, rng)]++;
        }
        return balance(r, c, rng);
    }

    /** the one-time roll of a drekki from before 0.11.0 (or a tamed stray), seeded from its id: whenever and wherever it
     *  is rolled (its record at load, the entity at its first tick, again after a rollback and re-upgrade) it gives the
     *  same ranks */
    public static int[] oneTime(java.util.UUID id, int budget) { return oneTime(id, coatFor(budget)); }

    public static int[] oneTime(java.util.UUID id, Coat c) {
        java.util.Random r = new java.util.Random(id.getMostSignificantBits() ^ id.getLeastSignificantBits());
        return fresh(c, new Breeding.Rng() {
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

    /** Power on a bite or Pounce (spec, Drekki stats; Shane, 2026-12-08: no cap, so every rank means something at every
     *  tier): the bite's base (a Pounce's is two bites') with its barding bonus, times the rank's share; the enchantments
     *  add theirs after */
    public static float bite(float base, float bonus, int rank) { return (float) ((base + bonus) * more(rank)); }
}
