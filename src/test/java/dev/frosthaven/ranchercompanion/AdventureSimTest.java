package dev.frosthaven.ranchercompanion;

import dev.frosthaven.ranchercompanion.adventure.Hazard;
import dev.frosthaven.ranchercompanion.adventure.Risk;
import dev.frosthaven.ranchercompanion.adventure.Route;
import dev.frosthaven.ranchercompanion.adventure.Route.Kind;
import dev.frosthaven.ranchercompanion.adventure.Route.Member;
import dev.frosthaven.ranchercompanion.adventure.Route.Node;
import dev.frosthaven.ranchercompanion.adventure.Route.NodeType;
import dev.frosthaven.ranchercompanion.adventure.Route.Quest;
import dev.frosthaven.ranchercompanion.adventure.Route.Timeline;
import dev.frosthaven.ranchercompanion.adventure.RouteGen;
import dev.frosthaven.ranchercompanion.adventure.Sim;
import dev.frosthaven.ranchercompanion.adventure.Tuning;
import dev.frosthaven.ranchercompanion.item.Barding;
import dev.frosthaven.ranchercompanion.life.Ranks;
import dev.frosthaven.ranchercompanion.look.Astral;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.SplittableRandom;
import java.util.UUID;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/** The adventure's pure rules (spec, "Drekki Adventure Board"): counters, damage, barding, knockouts, failure, routes. */
class AdventureSimTest {
    static Member drekki(float health, List<String> traits, Barding b, int dur, int... ranks) {
        int[] r = ranks.length == 4 ? ranks : Ranks.average();
        return new Member(UUID.randomUUID(), "d", 3, health, 50, r, traits, Astral.SOLAR, Astral.SOLAR, b, dur, b == null ? 0 : b.durability(3));
    }

    static Quest quest(int tier, NodeType... types) {
        List<Node> n = new java.util.ArrayList<>();
        for (NodeType t : types) n.add(new Node(t, "minecraft:plains", Astral.UNDERWORLD, t == NodeType.HAZARD ? List.of(Hazard.LAVA) : List.of()));
        return new Quest(0, "minecraft:overworld", "minecraft:fortress", "minecraft:nether_wastes", tier, n, 24000);
    }

    @Test
    void oneMemberWithTheTraitCountersTheHazardForTheParty() {
        Quest q = quest(2, NodeType.TRAVEL, NodeType.HAZARD, NodeType.DESTINATION);
        Member walker = drekki(50, List.of("lava_walker"), null, 0), plain = drekki(50, List.of(), null, 0);
        Timeline with = Sim.run(q, List.of(walker, plain), 1, 1000), without = Sim.run(q, List.of(drekki(50, List.of(), null, 0), plain), 1, 1000);
        var hazardStep = with.steps().get(1);
        assertTrue(hazardStep.events().stream().anyMatch(e -> e.kind() == Kind.COUNTERED && e.member() == 0 && "lava_walker".equals(e.trait())));
        assertEquals(0f, hazardStep.damage()[1], 1e-4, "the partner takes nothing from a countered hazard");
        assertTrue(without.steps().get(1).damage()[1] > 0, "uncountered lava hurts");
        assertTrue(Risk.of(q, List.of(walker, plain), 1000).nodes().get(1).threats().get(0).countered());
    }

    @Test
    void bardingAbsorbsWearsAndBreaksAndPatchworkSavesItOnce() {
        Quest q = quest(3, NodeType.TRAVEL, NodeType.HAZARD, NodeType.HAZARD, NodeType.HAZARD, NodeType.DESTINATION);
        Member worn = drekki(50, List.of(), Barding.IRON, 1);
        Timeline t = Sim.run(q, List.of(worn), 3, 1000);
        assertTrue(t.broke()[0], "one point left breaks on the first hit");
        assertEquals(0, t.durability()[0]);
        Member patched = drekki(50, List.of("patchwork"), Barding.IRON, 1);
        Timeline p = Sim.run(q, List.of(patched), 3, 1000);
        assertFalse(p.broke()[0], "Patchwork keeps it once");
        assertTrue(p.steps().stream().flatMap(s -> s.events().stream()).anyMatch(e -> e.kind() == Kind.BARDING_SAVED));
        Member bare = drekki(50, List.of(), null, 0), armored = drekki(50, List.of(), Barding.DIAMOND, Barding.DIAMOND.durability(3));
        float bareLoss = Sim.run(q, List.of(bare), 9, 1000).steps().get(1).damage()[0];
        float armoredLoss = Sim.run(q, List.of(armored), 9, 1000).steps().get(1).damage()[0];
        assertTrue(armoredLoss < bareLoss, "barding takes its share");
    }

    @Test
    void knockoutFailsTheQuestAndComesHomeAtOneHealth() {
        Quest q = quest(3, NodeType.TRAVEL, NodeType.HAZARD, NodeType.FIGHT, NodeType.HAZARD, NodeType.DESTINATION);
        Timeline t = Sim.run(q, List.of(drekki(5, List.of(), null, 0)), 4, 1000);
        assertFalse(t.success());
        assertTrue(t.knockedOut()[0]);
        assertEquals(1f, t.health()[0]);
        var last = t.steps().get(t.steps().size() - 1);
        assertTrue(last.events().stream().anyMatch(e -> e.kind() == Kind.FAILED));
        assertEquals(Math.round(last.at() * (1 + Tuning.FAIL_RETURN)), t.returnAt(), "home after half the time traveled again");
    }

    @Test
    void aStrongPartySucceedsAndKeepsItsHealthAboveZero() {
        Quest q = quest(1, NodeType.TRAVEL, NodeType.GATHER, NodeType.DESTINATION);
        Timeline t = Sim.run(q, List.of(drekki(50, List.of(), null, 0, Ranks.S, Ranks.B, Ranks.S, Ranks.S)), 5, 1000);
        assertTrue(t.success());
        assertTrue(t.health()[0] > 1);
        assertEquals(3, t.steps().size());
    }

    @Test
    void speedShortensAndToughnessLowersDamage() {
        Quest q = quest(2, NodeType.TRAVEL, NodeType.HAZARD, NodeType.DESTINATION);
        Member slow = drekki(50, List.of(), null, 0, Ranks.B, Ranks.D, Ranks.D, Ranks.B), fast = drekki(50, List.of(), null, 0, Ranks.B, Ranks.S, Ranks.S, Ranks.B);
        long a = Sim.run(q, List.of(slow), 1, 1000).returnAt(), b = Sim.run(q, List.of(fast), 1, 1000).returnAt();
        assertEquals(0.75, (double) b / a, 0.01, "S speed takes 25 % off");
        assertTrue(Risk.of(q, List.of(fast), 1000).nodes().get(1).loss()[0] < Risk.of(q, List.of(slow), 1000).nodes().get(1).loss()[0]);
    }

    @Test
    void homeGroundHalvesTheDamage() {
        Quest q = quest(2, NodeType.TRAVEL, NodeType.HAZARD, NodeType.DESTINATION);
        Member solar = drekki(50, List.of(), null, 0);
        Member under = new Member(UUID.randomUUID(), "u", 3, 50, 50, Ranks.average(), List.of(), Astral.UNDERWORLD, Astral.SOLAR, null, 0, 0);
        float a = Risk.of(q, List.of(solar), 1000).nodes().get(1).loss()[0], b = Risk.of(q, List.of(under), 1000).nodes().get(1).loss()[0];
        assertEquals(a * Tuning.HOME_GROUND, b, 1e-3);
    }

    @Test
    void anAtHomeMemberTakesLessOnTheSameSeedEitherEyeMatchesDormantNever() {
        Quest q = quest(2, NodeType.TRAVEL, NodeType.HAZARD, NodeType.DESTINATION);  /* Underworld nodes */
        Member away = new Member(UUID.randomUUID(), "a", 3, 50, 50, Ranks.average(), List.of(), Astral.SOLAR, Astral.SOLAR, null, 0, 0);
        Member home = new Member(UUID.randomUUID(), "h", 3, 50, 50, Ranks.average(), List.of(), Astral.UNDERWORLD, Astral.UNDERWORLD, null, 0, 0);
        Member second = new Member(UUID.randomUUID(), "s", 3, 50, 50, Ranks.average(), List.of(), Astral.SOLAR, Astral.UNDERWORLD, null, 0, 0);
        Member dormant = new Member(UUID.randomUUID(), "d", 3, 50, 50, Ranks.average(), List.of(), Astral.DORMANT, Astral.UNDERWORLD, null, 0, 0);
        float a = Sim.run(q, List.of(away), 11, 1000).steps().get(1).damage()[0], h = Sim.run(q, List.of(home), 11, 1000).steps().get(1).damage()[0];
        assertTrue(h < a, "at home takes less on the same seed");
        var st = Sim.run(q, List.of(second), 11, 1000).steps().get(1);
        assertTrue(st.home()[0] && st.astral() == Astral.UNDERWORLD, "the second eye matches");
        assertTrue(st.events().stream().anyMatch(e -> e.kind() == Kind.HOME_GROUND));
        assertFalse(Sim.run(q, List.of(dormant), 11, 1000).steps().get(1).home()[0], "a Dormant drekki never matches");
        var r = Risk.of(q, List.of(away, second), 1000).nodes().get(1);
        assertEquals(Astral.UNDERWORLD, r.astral());
        assertFalse(r.home()[0]); assertTrue(r.home()[1]);
    }

    @Test
    void lowStaminaTiresThenWearsOutAndGoesOn() {
        Quest q = quest(1, NodeType.TRAVEL, NodeType.HAZARD, NodeType.HAZARD, NodeType.HAZARD, NodeType.HAZARD, NodeType.HAZARD, NodeType.HAZARD, NodeType.DESTINATION);
        Member low = drekki(500, List.of(), null, 0, Ranks.B, Ranks.B, Ranks.B, Ranks.D);
        var nodes = Risk.of(q, List.of(low), 1000).nodes();
        float fresh = nodes.get(1).loss()[0];
        assertEquals(fresh * Tuning.TIRED, nodes.get(3).loss()[0], 1e-3, "3 fresh nodes, then tired");
        assertEquals(fresh * Tuning.WORN_OUT, nodes.get(5).loss()[0], 1e-3, "2 tired nodes, then worn out");
        Timeline t = Sim.run(q, List.of(low), 1, 1000);
        assertTrue(t.success(), "worn out goes on to the end (it stopped there before 0.13.1)");
        assertTrue(t.steps().stream().flatMap(s -> s.events().stream()).anyMatch(e -> e.kind() == Kind.EXHAUSTED));
        assertTrue(Risk.of(q, List.of(drekki(500, List.of(), null, 0, Ranks.B, Ranks.B, Ranks.B, Ranks.S)), 1000).nodes().get(5).loss()[0] < nodes.get(5).loss()[0],
            "Stamina still saves health");
    }

    @Test
    void theSameSeedGivesTheSameTimeline() {
        Quest q = quest(3, NodeType.TRAVEL, NodeType.HAZARD, NodeType.FIGHT, NodeType.DESTINATION);
        List<Member> p = List.of(drekki(40, List.of(), Barding.IRON, 100), drekki(30, List.of(), null, 0));
        Timeline a = Sim.run(q, p, 77, 1000), b = Sim.run(q, p, 77, 1000);
        assertArrayEquals(a.health(), b.health());
        assertArrayEquals(a.durability(), b.durability());
        assertEquals(a.returnAt(), b.returnAt());
    }

    static final Map<String, RouteGen.Place> PLACES = Map.of(
        "minecraft:plains", new RouteGen.Place("minecraft:plains", Route.SURFACE, EnumSet.of(Hazard.AMBUSH, Hazard.FALLS), EnumSet.of(Hazard.CREEPERS, Hazard.ENDERMEN)),
        "minecraft:forest", new RouteGen.Place("minecraft:forest", Route.SURFACE, EnumSet.of(Hazard.AMBUSH, Hazard.WEBS), EnumSet.of(Hazard.CREEPERS)));
    static final RouteGen.Destination OUTPOST = new RouteGen.Destination("minecraft:pillager_outpost", List.of("minecraft:plains"), 2,
        EnumSet.of(Hazard.AMBUSH), Set.of(), EnumSet.of(Hazard.ENDERMEN));

    static List<Quest> routes(int tier, boolean near, long seed) {
        return RouteGen.routes(0, tier, OUTPOST, "minecraft:plains", PLACES::get, List.of("minecraft:forest"), "minecraft:overworld", 6000, 18000, near, seed);
    }

    @Test
    void threeRoutesAreValidDeterministicAndShareTheDestination() {
        for (int tier = 1; tier <= 3; tier++) for (long seed = 0; seed < 60; seed++) for (boolean near : new boolean[]{true, false}) {
            List<Quest> a = routes(tier, near, seed), b = routes(tier, near, seed);
            assertEquals(a, b, "the same seed, the same three routes");
            assertEquals(Route.ROUTES, a.size());
            int i = tier - 1;
            for (int r = 0; r < a.size(); r++) {
                Quest q = a.get(r);
                assertEquals(r, q.route());
                assertEquals(a.get(0).last(), q.last(), "one destination stop on every route");
                int site = q.nodes().size() - q.legs();
                assertTrue(site >= Tuning.SITE_MIN[i] && site <= Tuning.SITE_MAX[i], "site stops by tier");
                assertTrue(near ? q.legs() == Tuning.LEGS_NEAR : q.legs() >= Tuning.LEGS_FAR_MIN && q.legs() <= Tuning.LEGS_FAR_MAX, "legs near and far");
                assertTrue(q.nodes().size() <= 8, "at most eight stops: the board's chain fits");
                assertEquals(near, q.nodes().stream().noneMatch(n -> n.hazards().contains(Hazard.LONG_ROAD)), "only a far journey is a long road");
                assertTrue(q.nodes().stream().noneMatch(n -> n.hazards().contains(Hazard.ENDERMEN)), "a removed hazard never shows");
                if (tier >= 2 || q.style() == Route.Style.SHORT) assertTrue(q.nodes().stream().anyMatch(n -> n.type() == NodeType.FIGHT), "a fight on the shortcut and from tier 2");
                assertEquals(Tuning.routeTime(6000, q.style()) + Tuning.routeTime(18000, q.style()), q.ticks());
            }
            assertTrue(a.get(0).ticks() < a.get(2).ticks() && a.get(2).ticks() < a.get(1).ticks(), "shortcut, foraging trail, safe road: shortest to longest");
            assertNotEquals(a.get(0).nodes(), a.get(1).nodes());
            assertNotEquals(a.get(1).nodes(), a.get(2).nodes());
            assertNotEquals(a.get(0).nodes(), a.get(2).nodes());
            assertTrue(routes(tier, near, seed + 1000).get(0).slot() == 0);
        }
    }

    /** per route, over many quests: the mean health one plain Mature is expected to lose (Risk.plain), and the mean finds */
    static double[][] means(int tier) {
        double[][] m = new double[2][Route.ROUTES];
        int n = 0;
        for (long seed = 0; seed < 300; seed++) for (boolean near : new boolean[]{true, false}) {
            n++;
            List<Quest> rs = routes(tier, near, seed);
            for (int r = 0; r < rs.size(); r++) {
                m[0][r] += Risk.plain(rs.get(r));
                m[1][r] += Tuning.finds(rs.get(r));
            }
        }
        for (double[] row : m) for (int r = 0; r < row.length; r++) row[r] /= n;
        return m;
    }

    @Test
    void theRoutesTradeTimeRiskAndFinds() {
        for (int tier = 1; tier <= 3; tier++) {
            double[][] m = means(tier);
            System.out.printf("[routes] tier %d expected loss short %.2f safe %.2f forage %.2f; finds short %.2f safe %.2f forage %.2f%n",
                tier, m[0][0], m[0][1], m[0][2], m[1][0], m[1][1], m[1][2]);
            assertTrue(m[0][1] < m[0][0] && m[0][1] < m[0][2], "the safe road is the safest, tier " + tier);
            assertTrue(m[1][2] > m[1][0] && m[1][2] > m[1][1], "the foraging trail finds the most, tier " + tier);
            List<Quest> rs = routes(tier, false, 5);
            int[] marks = Risk.ranks(rs);
            for (int a = 0; a < 3; a++) for (int b = 0; b < 3; b++)
                if (Risk.plain(rs.get(a)) < Risk.plain(rs.get(b)) - 0.01f) assertTrue(marks[a] < marks[b], "a safer route has a lower mark");
        }
    }

    @Test
    void theForagingTrailsGatheringStopsFindMore() {
        Quest q = routes(1, true, 7).get(2);
        int gathers = (int) q.nodes().stream().filter(n -> n.type() == NodeType.GATHER).count();
        assertTrue(gathers >= 2, "two gathering stops");
        Timeline t = Sim.run(q, List.of(drekki(50, List.of(), null, 0)), 3, 1000);
        for (var st : t.steps()) if (st.cleared() && q.nodes().get(st.node()).type() == NodeType.GATHER) assertTrue(st.bonusRolls() >= Tuning.FORAGE_ROLLS);
        Quest plain = q.asRoute(0);
        Timeline u = Sim.run(plain, List.of(drekki(50, List.of(), null, 0)), 3, 1000);
        int a = t.steps().stream().mapToInt(Route.Step::bonusRolls).sum(), b = u.steps().stream().mapToInt(Route.Step::bonusRolls).sum();
        long reached = t.steps().stream().filter(st -> q.nodes().get(st.node()).type() == NodeType.GATHER).count();
        assertEquals(t.steps().size(), u.steps().size());
        assertEquals(b + reached * Tuning.FORAGE_ROLLS, a, "the same stops as another route find one more at each gathering stop");
    }

    @Test
    void theJourneyAndTheSiteShareTheTime() {
        List<Route.Node> nodes = List.of(new Route.Node(NodeType.TRAVEL, "p", Route.SURFACE, List.of()), new Route.Node(NodeType.TRAVEL, "p", Route.SURFACE, List.of()),
            new Route.Node(NodeType.GATHER, "p", Route.SURFACE, List.of()), new Route.Node(NodeType.DESTINATION, "p", Route.SURFACE, List.of()));
        Quest q = new Quest(0, "minecraft:overworld", null, "p", 1, nodes, 30000, 2, 10000, false);
        long[] s = Tuning.schedule(q, 1.0, 1f);
        assertEquals(Math.round(10000 * (1 - Tuning.HOME_LEG)), s[1], "the legs take the way there");
        assertEquals(Math.round(10000 * (1 - Tuning.HOME_LEG)) + 20000, s[3], "the site takes its time");
        assertEquals(30000, s[4], "home at the whole time");
        assertEquals(Math.round(30000 * 0.75), Tuning.schedule(q, 0.75, 1f)[4], "Speed shortens the whole");
    }
    /** the mean health a strong party (four Solar-eyed S-rank drekki in diamond barding) loses on each route, over seeds and start times across the day,
     *  with these journey and site minutes by tier (day or night decides a surface stop's astral, so time could move it) */
    static double[] lossWith(int tier, boolean near, double travelMin, double siteMin) {
        double[] out = new double[Route.ROUTES];
        int n = 0;
        for (long seed = 0; seed < 120; seed++) {
            List<Quest> rs = RouteGen.routes(0, tier, OUTPOST, "minecraft:plains", PLACES::get, List.of("minecraft:forest"), "minecraft:overworld",
                Math.round(travelMin * 1200), Math.round(siteMin * 1200), near, seed);
            for (long day = 0; day < 24000; day += 3000) {
                n++;
                for (int r = 0; r < rs.size(); r++) {
                    List<Route.Member> party = new java.util.ArrayList<>();
                    for (int m = 0; m < 4; m++) party.add(drekki(50, List.of(), Barding.DIAMOND, Barding.DIAMOND.durability(3), 4, 4, 4, 4));
                    Timeline t = Sim.run(rs.get(r), party, seed * 31 + day, day);
                    for (float h : t.health()) out[r] += 50 - h;
                }
            }
        }
        for (int r = 0; r < out.length; r++) out[r] /= n;
        return out;
    }

    /** the hour-long quests (2026-12-21) are no deadlier than the old times: the same seeds lose about the same health on
     *  every route (damage and wear come per stop, not per minute) */
    @Test
    void longerQuestsAreNoDeadlier() {
        double[][] old = {{5, 15}, {5, 30}, {5, 45}, {20, 15}, {26, 30}, {32, 45}}, now = {{5, 30}, {5, 40}, {5, 50}, {30, 30}, {35, 40}, {40, 50}};
        for (int k = 0; k < 6; k++) {
            int tier = k % 3 + 1;
            boolean near = k < 3;
            double[] a = lossWith(tier, near, old[k][0], old[k][1]), b = lossWith(tier, near, now[k][0], now[k][1]);
            System.out.printf("[routes loss] tier %d %s: old short %.2f safe %.2f forage %.2f; new short %.2f safe %.2f forage %.2f%n",
                tier, near ? "near" : "far", a[0], a[1], a[2], b[0], b[1], b[2]);
            for (int r = 0; r < a.length; r++) assertTrue(Math.abs(b[r] - a[r]) <= Math.max(0.5, a[r] * 0.10), "route " + r + " tier " + tier + (near ? " near" : " far") + ": " + a[r] + " -> " + b[r]);
        }
    }
    /** one rank of each stat for a four-member party (diamond barding, every stat B, then one stat A for all four), over
     *  seeds and start times: mean health lost (party total), knock-outs and minutes, by tier, near (40 min) and far (75) */
    static double[][] statValue(int tier, boolean near) {
        double[][] out = new double[5][3];  /* B, then +1 Power, Speed, Toughness, Stamina; loss, KOs, minutes */
        int n = 0;
        for (long seed = 0; seed < 150; seed++) {
            List<Quest> rs = RouteGen.routes(0, tier, OUTPOST, "minecraft:plains", PLACES::get, List.of("minecraft:forest"), "minecraft:overworld",
                near ? 6000 : 36000, near ? 42000 : 54000, near, seed);
            for (long day = 0; day < 24000; day += 6000) for (Quest q : rs) {
                n++;
                for (int v = 0; v < 5; v++) {
                    int[] ranks = {2, 2, 2, 2};
                    if (v > 0) ranks[v - 1] = 3;
                    List<Route.Member> party = new java.util.ArrayList<>();
                    for (int m = 0; m < 4; m++) party.add(drekki(50, List.of(), Barding.DIAMOND, Barding.DIAMOND.durability(3), ranks));
                    Timeline t = Sim.run(q, party, seed * 31 + day, day);
                    for (int m = 0; m < 4; m++) { out[v][0] += 50 - t.health()[m]; if (t.knockedOut()[m]) out[v][1]++; }
                    out[v][2] += t.returnAt() / 1200.0;
                }
            }
        }
        for (double[] row : out) for (int k = 0; k < 3; k++) row[k] /= n;
        return out;
    }

    /** one Toughness rank saves about what one Power rank saves on the party's loss, at most three times as much (2026-12-21) */
    @Test
    void toughnessCompetesWithPower() {
        String[] names = {"B", "Power", "Speed", "Toughness", "Stamina"};
        for (int tier = 1; tier <= 3; tier++) for (boolean near : new boolean[]{true, false}) {
            double[][] v = statValue(tier, near);
            StringBuilder line = new StringBuilder(String.format("[stat value] tier %d %s: B loss %.2f KO %.3f %.1f min;", tier, near ? "near" : "far", v[0][0], v[0][1], v[0][2]));
            for (int k = 1; k < 5; k++) line.append(String.format(" %s loss %+.2f KO %+.3f time %+.1f;", names[k], v[k][0] - v[0][0], v[k][1] - v[0][1], v[k][2] - v[0][2]));
            System.out.println(line);
            double power = v[0][0] - v[1][0], tough = v[0][0] - v[3][0];
            assertTrue(tough >= 0.75 * power && tough <= 3 * power, "Toughness " + tough + " against Power " + power + ", tier " + tier + (near ? " near" : " far"));
        }
    }
}
