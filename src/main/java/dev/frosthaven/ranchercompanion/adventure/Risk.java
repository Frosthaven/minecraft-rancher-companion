package dev.frosthaven.ranchercompanion.adventure;

import dev.frosthaven.ranchercompanion.adventure.Route.Member;
import dev.frosthaven.ranchercompanion.adventure.Route.Node;
import dev.frosthaven.ranchercompanion.adventure.Route.Quest;
import java.util.ArrayList;
import java.util.List;

/**
 * The risk a board shows before a party is sent (spec, "Drekki Adventure Board"): per node its hazards, which the chosen
 * party counters (by whom and with which trait), and the expected health each member loses against its health, by the
 * same formulas the simulation uses (Tuning) without the dice. Pure, so the client's screen and the tests share it.
 */
public final class Risk {
    private Risk() {}

    /** one hazard on a node: countered by member index with trait, or member -1 */
    public record Threat(Hazard hazard, int member, String trait) {
        public boolean countered() { return member >= 0; }
    }

    /** one node: its time, its astral place then (Astral index, DORMANT for none) and which members are at home there,
     *  its threats, each member's expected health loss and health left after it (members out show 0 loss) */
    public record NodeRisk(int node, long at, int astral, boolean[] home, List<Threat> threats, float[] loss, float[] left) {}

    /** the whole route: per node, the expected time home, the members expected to be knocked out on the way, and the
     *  party's strength over the route's requirement (Need: 1 meets it, Need.HALF and up arrives) */
    public record Report(List<NodeRisk> nodes, long ticks, boolean[] knockedOut, float ratio) {}

    /** a party exactly at a line (four plain Matures in iron on a tier 3 shortcut) is on it, not below it by rounding */
    static final float EPS = 1e-4f;

    /** the ratio shown for a party that takes no damage at all */
    static final float RATIO_MAX = 9.99f;

    /** the risk mark: 2 high below half the requirement (the party may turn back), 1 some below the whole of it or with a
     *  member expected to be knocked out, else 0 low */
    public static int level(Report r, List<Member> party) {
        if (r.ratio() < Need.HALF - EPS) return 2;
        for (boolean k : r.knockedOut()) if (k) return 1;
        return r.ratio() < 1 - EPS ? 1 : 0;
    }

    /** the health of the plain Mature a route's own risk is measured with: more than any route takes, so nothing caps it */
    static final float PLAIN_HEALTH = 10000;

    static Member plainMature() {
        return new Member(new java.util.UUID(0, 0), "", 3, PLAIN_HEALTH, PLAIN_HEALTH, dev.frosthaven.ranchercompanion.life.Ranks.average(),
            List.of(), dev.frosthaven.ranchercompanion.look.Astral.DORMANT, dev.frosthaven.ranchercompanion.look.Astral.DORMANT, null, 0, 0);
    }

    /** the health one plain Mature (B ranks, no traits, no barding, no astral eyes) is expected to lose on a route by its
     *  own hazards and fights, uncapped and before Need.scale */
    static float plainRaw(Quest q) { return lost(walk(q, List.of(plainMature()), 1000, 1f), 0); }

    /**
     * A route's own risk, before a party is picked: the health one plain Mature is expected to lose on it, uncapped, after
     * Need.scale (so at most its requirement over Need.MARGIN). The board ranks a quest's routes by it.
     */
    public static float plain(Quest q) { return plainRaw(q) * Need.scale(q); }

    private static float lost(Report r, int member) {
        float lost = 0;
        for (NodeRisk n : r.nodes()) lost += n.loss()[member];
        return lost;
    }

    /** the risk marks of a quest's routes before a party is picked: 0 for the safest, up to 2 for the riskiest (equal
     *  risks share a mark) */
    public static int[] ranks(List<Quest> routes) {
        float[] v = new float[routes.size()];
        for (int i = 0; i < v.length; i++) v[i] = plain(routes.get(i));
        int[] out = new int[v.length];
        for (int i = 0; i < v.length; i++) for (int j = 0; j < v.length; j++) if (v[j] < v[i] - 0.01f) out[i]++;
        return out;
    }

    /** the expected route for this party (the dice left out), with its strength over the route's requirement */
    public static Report of(Quest q, List<Member> party, long startDayTime) {
        float scale = Need.scale(q);
        Report r = walk(q, party, startDayTime, scale);
        return new Report(r.nodes(), r.ticks(), r.knockedOut(), Need.ratio(q, strength(q, party, startDayTime, scale)));
    }

    /**
     * The party's strength on a route (Need): its strongest member's health times the plain Mature's expected loss over
     * the member's own, each member measured with nothing to cap its loss while the others keep their real health (a
     * partner knocked out takes its counters with it).
     */
    static float strength(Quest q, List<Member> party, long startDayTime, float scale) {
        float plain = plainRaw(q) * scale, best = 0;
        for (int i = 0; i < party.size(); i++) {
            Member m = party.get(i);
            if (m.health() <= 0) continue;
            List<Member> p = new ArrayList<>(party);
            p.set(i, new Member(m.id(), m.name(), m.stage(), PLAIN_HEALTH, PLAIN_HEALTH, m.ranks(), m.traits(), m.astral(), m.astral2(), m.barding(), m.durability(), m.maxDurability()));
            float own = lost(walk(q, p, startDayTime, scale), i);
            best = Math.max(best, own <= 0 ? Float.MAX_VALUE : m.health() * plain / own);
        }
        return Math.min(best, RATIO_MAX * Need.requirement(q));
    }

    /** the route played with the expected values: every hit times scale, no jitter; ratio left 0 */
    static Report walk(Quest q, List<Member> party, long startDayTime, float scale) {
        int n = party.size();
        float[] health = new float[n];
        int[] dur = new int[n], done = new int[n];
        boolean[] out = new boolean[n], ko = new boolean[n];
        for (int i = 0; i < n; i++) { health[i] = party.get(i).health(); dur[i] = party.get(i).wears() ? party.get(i).durability() : 0; }
        long[] at = Tuning.schedule(q, Tuning.speedFactor(party), Tuning.fightScale(party));
        List<NodeRisk> nodes = new ArrayList<>();
        for (int k = 0; k < q.nodes().size(); k++) {
            Node node = q.nodes().get(k);
            List<Threat> threats = new ArrayList<>();
            int astral = Tuning.astralAt(node, startDayTime + (k == 0 ? 0 : at[k - 1]));
            boolean[] homeAt = Tuning.home(party, astral);
            for (int i = 0; i < n; i++) if (out[i]) homeAt[i] = false;
            float base = Tuning.nodeDamage(q.tier(), node.type(), q.structure() != null, Tuning.fightScale(party, homeAt));
            for (Hazard h : node.hazards()) {
                String[] t = new String[1];
                int[] by = Sim.counter(h, party, out, t);
                threats.add(by != null ? new Threat(h, by[0], t[0]) : new Threat(h, -1, null));
                if (by == null) base += Tuning.hazardDamage(q.tier(), h);
            }
            base *= scale;
            float[] loss = new float[n];
            for (int i = 0; i < n; i++) {
                if (out[i]) continue;
                Member m = party.get(i);
                float d = Tuning.memberDamage(base, m, Tuning.fatigue(m, done[i]), homeAt[i], 0);
                float absorbed = Tuning.absorbed(m, dur[i], d);
                if (absorbed > 0) dur[i] = Math.max(0, dur[i] - Math.round(m.barding().wear(absorbed, 0, m.stage())));
                loss[i] = Math.min(health[i], d - absorbed);
                health[i] -= loss[i];
                done[i]++;
                if (health[i] <= 0) { health[i] = 0; ko[i] = true; out[i] = true; }
            }
            nodes.add(new NodeRisk(k, at[k], astral, homeAt, threats, loss, health.clone()));
        }
        return new Report(nodes, at[q.nodes().size()], ko, 0);
    }
}
