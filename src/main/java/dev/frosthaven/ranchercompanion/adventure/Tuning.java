package dev.frosthaven.ranchercompanion.adventure;

import dev.frosthaven.ranchercompanion.adventure.Route.Member;
import dev.frosthaven.ranchercompanion.adventure.Route.Node;
import dev.frosthaven.ranchercompanion.adventure.Route.NodeType;
import dev.frosthaven.ranchercompanion.life.Ranks;
import dev.frosthaven.ranchercompanion.look.Astral;
import java.util.List;

/**
 * Every number of an adventure's outcome (spec, "Drekki Adventure Board": tuning), and the formulas the simulation and
 * the risk view share, so both always agree. The durations per tier are server config (DrekkiConfig). Pure.
 */
public final class Tuning {
    private Tuning() {}

    /** damage of one uncountered hazard (times its weight), by tier 1..3 */
    public static final float[] HAZARD_DAMAGE = {5, 9, 14};
    /** a FIGHT node's own damage by tier, before Power */
    public static final float[] FIGHT_DAMAGE = {8, 14, 22};
    /** a GATHER node's own damage by tier (scrapes) */
    public static final float[] GATHER_DAMAGE = {1, 2, 4};
    /** a structure's DESTINATION node fights at this share of a FIGHT node; a plain biome's gathers */
    public static final float DESTINATION_FIGHT = 0.75f;
    /** a tired member takes this much more */
    public static final float TIRED = 1.5f;
    /** a member at home on a node (either eye's astral is the node's; never a Dormant one) takes this share of its damage */
    public static final float HOME_GROUND = 0.85f;
    /** and fights there as this many Power ranks higher (fights: damage for the party) */
    public static final int HOME_POWER = 1;
    /** and on a FIGHT, GATHER or DESTINATION node gives this chance of one more loot roll */
    public static final double HOME_LOOT = 0.5;
    /** a hazard countered by a member at home there: one more loot roll (astral and traits combine) */
    public static final int HOME_COUNTER_ROLLS = 1;
    /** each hit is the formula's damage times 1 +- this, from the stored seed */
    public static final float JITTER = 0.15f;
    /** fresh nodes before a member tires: this plus its Stamina rank (D 0 .. S 4) */
    public static final int FRESH = 3;
    /** tired nodes before it is worn out */
    public static final int TIRED_NODES = 2;
    /** a worn out member goes on and takes this much more (2026-12-21: it stopped there, so a long route failed a healthy
     *  party whatever its strength; Need) */
    public static final float WORN_OUT = 2.0f;
    /** the party's mean Speed shortens the quest by up to this share (S: the whole of it, D: none) */
    public static final double SPEED_CUT = 0.25;
    /** each Power rank above B eases a fight by this share (damage and time); below B, harder */
    public static final float POWER_STEP = 0.1f;
    /** Patchwork: a barding that would break is kept at this share of its durability, once per quest */
    public static final float PATCHWORK_KEEP = 0.25f;
    /** the share of the journey's time that is the walk home after the site */
    public static final double HOME_LEG = 0.4;
    /** a failed quest turns back: home after this share of the time already traveled */
    public static final double FAIL_RETURN = 0.5;
    /** site nodes by tier (the last is the destination), and the journey's legs near and far */
    public static final int[] SITE_MIN = {2, 3, 4}, SITE_MAX = {3, 4, 5};
    public static final int LEGS_NEAR = 1, LEGS_FAR_MIN = 2, LEGS_FAR_MAX = 3;
    /** rest after a failed quest, and for a knocked out member even on success: one Minecraft day */
    public static final long REST_TICKS = 24000;
    /** party size */
    public static final int PARTY_MIN = 1, PARTY_MAX = 4;

    // ---- the three routes (spec "Routes"; by Route.Style order: shortcut, safe road, foraging trail) ----

    /** each route's time against the quest's base time (journey and site alike) */
    public static final double[] ROUTE_TIME = {0.7, 1.35, 1.15};
    /** the site's middle stops by route: the weights of HAZARD, FIGHT, GATHER, TRAVEL */
    public static final int[][] ROUTE_MIDDLE = {{4, 6, 0, 0}, {2, 0, 3, 5}, {2, 2, 6, 0}};
    /** the foraging trail has at least this many gathering stops at the site (fewer when the site is shorter) */
    public static final int FORAGE_GATHERS = 2;
    /** a cleared gathering stop on the foraging trail rolls this many more finds */
    public static final int FORAGE_ROLLS = 1;
    /** the safe road: a stop on the way there carries a land hazard this share of the time */
    public static final double SAFE_LAND = 0.5;

    /** a route's time from a base time */
    public static long routeTime(long base, Route.Style s) { return Math.round(base * ROUTE_TIME[s.ordinal()]); }

    /** extra finds of a cleared gathering stop on this route */
    public static int gatherRolls(Route.Style s) { return s == Route.Style.FORAGE ? FORAGE_ROLLS : 0; }

    /** the least finds (stacks) a route brings on the way when every stop is cleared: each fight and each gathering roll
     *  gives at least one (QuestLoot), home ground can add more; the destination's not counted. A supply run: only every
     *  other fight or gathering stop yields */
    public static int finds(Route.Quest q, boolean supply) {
        int n = 0, k = 0;
        for (Node node : q.nodes()) {
            if (node.type() != NodeType.FIGHT && node.type() != NodeType.GATHER) continue;
            if (!supply || supplyYields(k)) n += node.type() == NodeType.FIGHT ? 1 : 1 + gatherRolls(q.style());
            k++;
        }
        return n;
    }

    public static int finds(Route.Quest q) { return finds(q, false); }

    /** a supply run's fight or gathering stops yield in turn: the first, the third, ... (k counts them from 0) */
    public static boolean supplyYields(int k) { return k % 2 == 0; }

    /** a node's share of the route time */
    public static double weight(NodeType t) {
        return switch (t) { case TRAVEL, HAZARD -> 1.0; case FIGHT -> 1.2; case GATHER -> 0.8; case DESTINATION -> 1.5; };
    }

    /**
     * The knocked-out rule in one place (the maintainer's assumption: no drekki dies on a quest). A member at 0 health
     * leaves the quest and comes home with the party at 1 health.
     */
    public static final boolean NO_DEATH = true;
    public static float homeHealth(float health, boolean knockedOut) { return knockedOut ? 1f : Math.max(1f, health); }

    // ---- the shared formulas ----

    static int tierIndex(int tier) { return Math.max(1, Math.min(3, tier)) - 1; }

    /** fights get this factor (damage and time): from the party's mean Power */
    public static float fightScale(List<Member> party) { return fightScale(party, null); }

    /** the same on one node: members at home there (home[i]) fight HOME_POWER ranks higher */
    public static float fightScale(List<Member> party, boolean[] home) {
        if (party.isEmpty()) return 1;
        double sum = 0;
        for (int i = 0; i < party.size(); i++) sum += party.get(i).rank(Ranks.Stat.POWER) - Ranks.B + (home != null && home[i] ? HOME_POWER : 0);
        return (float) Math.max(0.6, Math.min(1.4, 1 - POWER_STEP * sum / party.size()));
    }

    /** which members are at home on a node of this astral */
    public static boolean[] home(List<Member> party, int astral) {
        boolean[] h = new boolean[party.size()];
        for (int i = 0; i < h.length; i++) h[i] = homeGround(party.get(i), astral);
        return h;
    }

    /** the quest's time factor from the party's mean Speed rank: 1 at D, 0.75 at S */
    public static double speedFactor(List<Member> party) {
        if (party.isEmpty()) return 1;
        double sum = 0;
        for (Member m : party) sum += m.rank(Ranks.Stat.SPEED);
        return 1 - SPEED_CUT * (sum / party.size()) / Ranks.S;
    }

    /** nodes a member does fresh */
    public static int fresh(Member m) { return FRESH + m.rank(Ranks.Stat.STAMINA); }

    /** a member's damage factor after this many nodes: fresh 1, tired TIRED, worn out WORN_OUT */
    public static float fatigue(Member m, int done) {
        return done < fresh(m) ? 1f : done < fresh(m) + TIRED_NODES ? TIRED : WORN_OUT;
    }

    /** night by the overworld's day time (the sky's dark part) */
    public static boolean night(long dayTime) { long t = Math.floorMod(dayTime, 24000L); return t >= 13000 && t < 23000; }

    /** the astral place of a node at this day time */
    public static int astralAt(Node n, long dayTime) { return n.astral() != Route.SURFACE ? n.astral() : night(dayTime) ? Astral.LUNAR : Astral.SOLAR; }

    /** at home on a node: either eye's astral is the node's; a Dormant drekki and a node with no astral never match */
    public static boolean homeGround(Member m, int astral) {
        return astral != Astral.DORMANT && m.astral() != Astral.DORMANT && (m.astral() == astral || m.astral2() == astral);
    }

    /** the node's own damage before hazards: the fight, the destination's fight or gathering, or nothing */
    public static float nodeDamage(int tier, NodeType t, boolean structure, float fightScale) {
        int i = tierIndex(tier);
        return switch (t) {
            case FIGHT -> FIGHT_DAMAGE[i] * fightScale;
            case GATHER -> GATHER_DAMAGE[i];
            case DESTINATION -> structure ? FIGHT_DAMAGE[i] * DESTINATION_FIGHT * fightScale : GATHER_DAMAGE[i];
            default -> 0;
        };
    }

    /** one uncountered hazard's damage */
    public static float hazardDamage(int tier, Hazard h) { return HAZARD_DAMAGE[tierIndex(tier)] * h.weight; }

    /** quests only: each Toughness rank above B takes this share off a member's damage, below B adds it (Ranks.less, the
     *  other systems' rule, stays 0.05) */
    public static final double TOUGH_STEP = 0.05;

    /** a member's damage factor from its Toughness: B 1, linear over the ranks (TOUGH_STEP a rank) */
    public static double toughness(Member m) { return 1 - TOUGH_STEP * (m.rank(Ranks.Stat.TOUGHNESS) - Ranks.B); }

    /** a member's share of a node's damage: Toughness (toughness), fatigue, home ground, jitter (0 for the expected value).
     *  The board's preview (Risk) and the quest (Sim) both use it */
    public static float memberDamage(float base, Member m, float fatigue, boolean home, double jitter) {
        double d = base * toughness(m) * fatigue * (home ? HOME_GROUND : 1) * (1 + jitter);
        return (float) Math.max(0, d);
    }

    /** the part a worn barding absorbs (Barding.absorbs; none without one or with none left) */
    public static float absorbed(Member m, int durabilityLeft, float damage) { return m.barding() != null && durabilityLeft > 0 ? damage * m.barding().absorbs : 0; }

    /**
     * The schedule: each node's end time (ticks from the start) and, last, the time home on success. The journey's legs
     * share the way there (the journey less the walk home), the site's nodes share the site's time; fights take
     * fightScale of their share. Everything is times the Speed factor.
     */
    public static long[] schedule(Route.Quest q, double speedFactor, float fightScale) {
        int legs = Math.max(0, Math.min(q.legs(), q.nodes().size() - 1));
        double travel = Math.min(q.travel(), q.ticks()) * speedFactor, site = (q.ticks() - Math.min(q.travel(), q.ticks())) * speedFactor;
        double legBase = 0, siteBase = 0, siteScaled = 0;
        for (int i = 0; i < q.nodes().size(); i++) {
            double w = weight(q.nodes().get(i).type());
            if (i < legs) legBase += w;
            else { siteBase += w; siteScaled += q.nodes().get(i).type() == NodeType.FIGHT ? w * fightScale : w; }
        }
        double there = travel * (1 - HOME_LEG), siteTime = site * siteScaled / siteBase, t = 0;
        long[] out = new long[q.nodes().size() + 1];
        for (int i = 0; i < q.nodes().size(); i++) {
            Node n = q.nodes().get(i);
            double w = weight(n.type());
            if (i < legs) t += there * w / legBase;
            else t += siteTime * (n.type() == NodeType.FIGHT ? w * fightScale : w) / siteScaled;
            out[i] = Math.round(t);
        }
        out[q.nodes().size()] = Math.round(t + travel * HOME_LEG);
        return out;
    }
}
