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
    void lowStaminaTiresAndStopsTheParty() {
        NodeType[] many = {NodeType.TRAVEL, NodeType.TRAVEL, NodeType.TRAVEL, NodeType.TRAVEL, NodeType.TRAVEL, NodeType.DESTINATION};
        Quest q = new Quest(0, "minecraft:overworld", null, "minecraft:plains", 1,
            java.util.Arrays.stream(many).map(t -> new Node(t, "minecraft:plains", Route.SURFACE, List.of())).toList(), 24000);
        Timeline t = Sim.run(q, List.of(drekki(50, List.of(), null, 0, Ranks.B, Ranks.B, Ranks.B, Ranks.D)), 1, 1000);
        assertFalse(t.success(), "3 fresh + 2 tired nodes, then out before the sixth");
        assertTrue(t.steps().stream().flatMap(s -> s.events().stream()).anyMatch(e -> e.kind() == Kind.EXHAUSTED));
        assertTrue(Sim.run(q, List.of(drekki(50, List.of(), null, 0, Ranks.B, Ranks.B, Ranks.B, Ranks.S)), 1, 1000).success());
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

    @Test
    void routesAreValidPerTierAndDeterministic() {
        Map<String, RouteGen.Place> places = Map.of("minecraft:plains", new RouteGen.Place("minecraft:plains", Route.SURFACE, EnumSet.of(Hazard.AMBUSH), EnumSet.of(Hazard.CREEPERS)));
        RouteGen.Destination d = new RouteGen.Destination("minecraft:pillager_outpost", List.of("minecraft:plains"), 2,
            EnumSet.of(Hazard.AMBUSH), Set.of(), EnumSet.of(Hazard.CREEPERS));
        for (int tier = 1; tier <= 3; tier++) for (long seed = 0; seed < 50; seed++) for (boolean near : new boolean[]{true, false}) {
            Quest a = RouteGen.make(0, tier, d, "minecraft:plains", places::get, List.of(), "minecraft:overworld", 6000, 18000, near, new SplittableRandom(seed));
            Quest b = RouteGen.make(0, tier, d, "minecraft:plains", places::get, List.of(), "minecraft:overworld", 6000, 18000, near, new SplittableRandom(seed));
            assertEquals(a, b);
            int i = tier - 1, site = a.nodes().size() - a.legs();
            assertTrue(site >= Tuning.SITE_MIN[i] && site <= Tuning.SITE_MAX[i], "site nodes by tier");
            assertTrue(near ? a.legs() == Tuning.LEGS_NEAR : a.legs() >= Tuning.LEGS_FAR_MIN && a.legs() <= Tuning.LEGS_FAR_MAX, "legs near and far");
            assertEquals(24000, a.ticks());
            assertEquals(near, a.nodes().stream().noneMatch(n -> n.hazards().contains(Hazard.LONG_ROAD)), "only a far journey is a long road");
            assertEquals(NodeType.DESTINATION, a.last().type());
            assertTrue(a.nodes().stream().noneMatch(n -> n.hazards().contains(Hazard.CREEPERS)), "a removed hazard never shows");
            if (tier >= 2) assertTrue(a.nodes().stream().anyMatch(n -> n.type() == NodeType.FIGHT), "tier 2 and up fight once");
        }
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
}
