package dev.frosthaven.ranchercompanion;

import dev.frosthaven.ranchercompanion.adventure.Hazard;
import dev.frosthaven.ranchercompanion.adventure.Need;
import dev.frosthaven.ranchercompanion.adventure.Risk;
import dev.frosthaven.ranchercompanion.adventure.Route;
import dev.frosthaven.ranchercompanion.adventure.Route.Member;
import dev.frosthaven.ranchercompanion.adventure.Route.Quest;
import dev.frosthaven.ranchercompanion.adventure.Route.Timeline;
import dev.frosthaven.ranchercompanion.adventure.RouteGen;
import dev.frosthaven.ranchercompanion.adventure.Sim;
import dev.frosthaven.ranchercompanion.item.Barding;
import dev.frosthaven.ranchercompanion.life.Ranks;
import dev.frosthaven.ranchercompanion.look.Astral;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.SplittableRandom;
import java.util.UUID;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/**
 * What a route calls for (Need; Shane, 2026-12-21: "As long as healthy drekki can reach the end by meeting at least half
 * of the req should succeed."): for every tier, near and far, and each route, 1000 seeded quests to overworld, Nether and
 * End places with a party of 1 to 4 drekki of mixed ranks, barding, eyes and counters, at full health exactly at half its
 * requirement.
 */
class AdventureNeedTest {
    static final Map<String, RouteGen.Place> PLACES = Map.ofEntries(
        Map.entry("plains", new RouteGen.Place("plains", Route.SURFACE, EnumSet.noneOf(Hazard.class), EnumSet.of(Hazard.CREEPERS, Hazard.AMBUSH, Hazard.WEBS, Hazard.ENDERMEN))),
        Map.entry("forest", new RouteGen.Place("forest", Route.SURFACE, EnumSet.of(Hazard.AMBUSH), EnumSet.of(Hazard.CREEPERS, Hazard.AMBUSH, Hazard.WEBS))),
        Map.entry("peaks", new RouteGen.Place("peaks", Route.SURFACE, EnumSet.of(Hazard.FALLS, Hazard.COLD), EnumSet.of(Hazard.CREEPERS, Hazard.AMBUSH))),
        Map.entry("ocean", new RouteGen.Place("ocean", Route.SURFACE, EnumSet.of(Hazard.DEEP_WATER), EnumSet.of(Hazard.DEEP_WATER, Hazard.CREEPERS))),
        Map.entry("cave", new RouteGen.Place("cave", Astral.DEEP, EnumSet.of(Hazard.DARKNESS), EnumSet.of(Hazard.CREEPERS, Hazard.WEBS))),
        Map.entry("nether", new RouteGen.Place("nether", Astral.UNDERWORLD, EnumSet.of(Hazard.LAVA, Hazard.FIRE), EnumSet.of(Hazard.GHASTS, Hazard.PIGLINS, Hazard.HOGLINS, Hazard.FIRE))),
        Map.entry("end", new RouteGen.Place("end", Astral.END, EnumSet.of(Hazard.VOID, Hazard.FALLS), EnumSet.of(Hazard.ENDERMEN))));
    static final String[][] WORLDS = {{"plains", "forest", "peaks", "ocean", "cave"}, {"nether"}, {"end"}};
    static final List<Set<Hazard>> OWN = List.of(EnumSet.noneOf(Hazard.class), EnumSet.of(Hazard.WEBS, Hazard.DARKNESS), EnumSet.of(Hazard.FIRE, Hazard.LAVA),
        EnumSet.of(Hazard.FALLS, Hazard.VOID), EnumSet.of(Hazard.AMBUSH, Hazard.DARKNESS), EnumSet.of(Hazard.DEEP_WATER));
    static final Barding[] BARDING = {null, Barding.WOOD, Barding.LEATHER, Barding.STONE, Barding.IRON, Barding.GOLD, Barding.DIAMOND, Barding.NETHERITE};
    static final String[] TRAITS = {"lava_walker", "stamp_out", "downstream", "frost_strider", "soft_landing", "rewind", "night_watch", "duck_cover",
        "web_cutter", "open_road", "balm_salve", "hoglin_ward", "fallen_emperor", "hide_seek", "natural_repellant", "staring_contest", "patchwork"};
    static final int RUNS = 1000;

    /** quest k of a tier: one of 42 places and destinations, its own seed */
    static List<Quest> quest(int tier, boolean near, int k) {
        int w = k % 3;
        String b = WORLDS[w][k / 3 % WORLDS[w].length];
        RouteGen.Destination d = new RouteGen.Destination("x:dest" + k % 6, List.of(b), tier, OWN.get(k / 7 % OWN.size()), Set.of(), Set.of());
        return RouteGen.routes(0, tier, d, b, PLACES::get, List.of(WORLDS[w]), "w", 36000, 42000, near, k * 7919L + tier * 31 + (near ? 1 : 0));
    }

    /** a party of 1 to 4: each member's ranks, barding, eyes and up to two counter traits from the seed; health set later */
    static List<Member> party(SplittableRandom r) {
        List<Member> p = new ArrayList<>();
        int size = 1 + r.nextInt(4);
        for (int i = 0; i < size; i++) {
            int[] ranks = new int[Ranks.COUNT];
            for (int s = 0; s < ranks.length; s++) ranks[s] = r.nextInt(Ranks.S + 1);
            Barding b = BARDING[r.nextInt(BARDING.length)];
            List<String> traits = new ArrayList<>();
            for (int t = r.nextInt(3); t > 0; t--) traits.add(TRAITS[r.nextInt(TRAITS.length)]);
            int a = r.nextInt(7), a2 = r.nextInt(7);
            p.add(new Member(UUID.randomUUID(), "m" + i, 3, 50, 50, ranks, List.copyOf(traits), a, a2, b, b == null ? 0 : b.durability(3), b == null ? 0 : b.durability(3)));
        }
        return p;
    }

    /** the same party at full health with every health times f */
    static List<Member> times(List<Member> p, float f) {
        List<Member> out = new ArrayList<>();
        for (Member m : p) out.add(new Member(m.id(), m.name(), m.stage(), m.health() * f, m.maxHealth() * f, m.ranks(), m.traits(), m.astral(), m.astral2(), m.barding(), m.durability(), m.maxDurability()));
        return out;
    }

    /** the party moved to this share of the requirement by its health: strength follows the strongest member's health,
     *  and a little more where partners then stay standing (their counters), so the least factor that reaches it */
    static List<Member> at(Quest q, List<Member> p, float share, long day) {
        float ratio = Risk.of(q, p, day).ratio();
        List<Member> step = times(p, share / ratio);
        if (Math.abs(Risk.of(q, step, day).ratio() - share) < 0.002f) return step;
        float lo = 0, hi = share / ratio * 2;
        while (Risk.of(q, times(p, hi), day).ratio() < share) hi *= 2;
        for (int k = 0; k < 40; k++) {
            float mid = (lo + hi) / 2;
            if (Risk.of(q, times(p, mid), day).ratio() >= share) hi = mid; else lo = mid;
        }
        return times(p, hi);
    }

    record Outcome(int arrived, double halfShare, double fullShare, int halfKo, int fullKo) {}

    static Outcome run(int tier, boolean near, int route) {
        int arrived = 0, halfKo = 0, fullKo = 0, members = 0;
        double halfShare = 0, fullShare = 0;
        for (int k = 0; k < RUNS; k++) {
            SplittableRandom r = new SplittableRandom(k * 104729L + tier * 1009 + route * 17 + (near ? 3 : 0));
            Quest q = quest(tier, near, k).get(route);
            long day = r.nextInt(24000);
            List<Member> half = at(q, party(r), Need.HALF, day), full = at(q, half, 1f, day);
            Timeline h = Sim.run(q, half, k, day), f = Sim.run(q, full, k, day);
            if (h.success()) arrived++;
            members += half.size();
            for (int i = 0; i < half.size(); i++) {
                halfShare += 1 - h.health()[i] / half.get(i).health();
                fullShare += 1 - f.health()[i] / full.get(i).health();
                if (h.knockedOut()[i]) halfKo++;
                if (f.knockedOut()[i]) fullKo++;
            }
        }
        return new Outcome(arrived, halfShare / members, fullShare / members, halfKo, fullKo);
    }

    @Test
    void aHealthyPartyAtHalfTheRequirementArrives() {
        String[] names = {"shortcut", "safe road", "foraging"};
        for (int tier = 1; tier <= 3; tier++) for (boolean near : new boolean[]{true, false}) for (int route = 0; route < Route.ROUTES; route++) {
            Outcome o = run(tier, near, route);
            System.out.printf("[need] tier %d %s %-9s: half arrives %4d of %d; a member's share of health lost half %.2f full %.2f; knocked out half %d full %d%n",
                tier, near ? "near" : "far ", names[route], o.arrived(), RUNS, o.halfShare(), o.fullShare(), o.halfKo(), o.fullKo());
            String at = "tier " + tier + (near ? " near " : " far ") + names[route];
            assertTrue(o.arrived() >= RUNS * 0.95, at + ": " + o.arrived() + " of " + RUNS + " arrived");
            assertTrue(o.fullShare() < o.halfShare(), at + ": the full-strength party loses less of its health");
            assertTrue(o.fullKo() <= o.halfKo(), at + ": and has no more knocked out");
        }
    }

    /** the requirement keeps its order: tier 3 calls for more than tier 1, the shortcut for more than the safe road */
    @Test
    void theRequirementGrowsWithTierAndRoute() {
        for (int tier = 1; tier <= 3; tier++) {
            List<Quest> rs = quest(tier, false, 5);
            assertTrue(Need.requirement(rs.get(1)) < Need.requirement(rs.get(2)) && Need.requirement(rs.get(2)) < Need.requirement(rs.get(0)), "safe, foraging, shortcut");
            for (Quest q : rs) assertTrue(Risk.plain(q) <= Need.requirement(q) / Need.MARGIN + 1e-3, "a route takes at most its share from a plain Mature");
        }
        assertTrue(Need.requirement(quest(1, true, 0).get(0)) < Need.requirement(quest(2, true, 0).get(0)));
        assertTrue(Need.requirement(quest(2, true, 0).get(0)) < Need.requirement(quest(3, true, 0).get(0)));
    }

    /** four plain Matures in netherite meet tier 3 (Low risk); in iron they are at half of it, arrive, show Some risk */
    @Test
    void tierThreeCallsForNetherite() {
        for (long seed = 0; seed < 50; seed++) {
            Quest q = quest(3, seed % 2 == 0, (int) seed).get(0);
            List<Member> iron = new ArrayList<>(), neth = new ArrayList<>();
            for (int i = 0; i < 4; i++) {
                iron.add(new Member(UUID.randomUUID(), "i", 3, 50, 50, Ranks.average(), List.of(), Astral.DORMANT, Astral.DORMANT, Barding.IRON, 104, 104));
                neth.add(new Member(UUID.randomUUID(), "n", 3, 50, 50, Ranks.average(), List.of(), Astral.DORMANT, Astral.DORMANT, Barding.NETHERITE, 211, 211));
            }
            Risk.Report ri = Risk.of(q, iron, 1000), rn = Risk.of(q, neth, 1000);
            assertTrue(ri.ratio() >= Need.HALF - 0.01f && ri.ratio() < 1, "iron: " + ri.ratio());
            assertTrue(rn.ratio() >= 0.99f, "netherite: " + rn.ratio());
            assertEquals(1, Risk.level(ri, iron));
            assertTrue(Risk.level(rn, neth) <= 1);
            assertTrue(Sim.run(q, iron, seed, 1000).success());
        }
    }
}
