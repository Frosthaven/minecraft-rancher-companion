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

    /** the whole route: per node, the expected time home, and the members expected to be knocked out on the way */
    public record Report(List<NodeRisk> nodes, long ticks, boolean[] knockedOut) {}

    /** a route's risk mark: below LOW of the party's health expected lost is low, below HIGH some, else high */
    public static final float LOW = 0.25f, HIGH = 0.55f;

    /** the party's expected share of its health lost on the route (0 for no party) */
    public static float share(Report r, List<Member> party) {
        float health = 0, lost = 0;
        for (int i = 0; i < party.size(); i++) health += party.get(i).health();
        for (NodeRisk n : r.nodes()) for (float l : n.loss()) lost += l;
        return health <= 0 ? 0 : lost / health;
    }

    /** the risk mark: 0 low, 1 some, 2 high (any member expected to be knocked out is high) */
    public static int level(Report r, List<Member> party) {
        for (boolean k : r.knockedOut()) if (k) return 2;
        float s = share(r, party);
        return s < LOW ? 0 : s < HIGH ? 1 : 2;
    }

    /** the health of the plain Mature a route's own risk is measured with: more than any route takes, so nothing caps it */
    static final float PLAIN_HEALTH = 10000;

    /**
     * A route's own risk, before a party is picked: the health one plain Mature (B ranks, no traits, no barding, no
     * astral eyes) is expected to lose on it, uncapped. The board ranks a quest's routes by it.
     */
    public static float plain(Quest q) {
        List<Member> one = List.of(new Member(new java.util.UUID(0, 0), "", 3, PLAIN_HEALTH, PLAIN_HEALTH, dev.frosthaven.ranchercompanion.life.Ranks.average(),
            List.of(), dev.frosthaven.ranchercompanion.look.Astral.DORMANT, dev.frosthaven.ranchercompanion.look.Astral.DORMANT, null, 0, 0));
        float lost = 0;
        for (NodeRisk n : of(q, one, 1000).nodes()) lost += n.loss()[0];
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

    public static Report of(Quest q, List<Member> party, long startDayTime) {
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
            float[] loss = new float[n];
            for (int i = 0; i < n; i++) {
                if (out[i]) continue;
                Member m = party.get(i);
                float d = Tuning.memberDamage(base, m, done[i] >= Tuning.fresh(m), homeAt[i], 0);
                float absorbed = Tuning.absorbed(m, dur[i], d);
                if (absorbed > 0) dur[i] = Math.max(0, dur[i] - Math.round(m.barding().wear(absorbed, 0, m.stage())));
                loss[i] = Math.min(health[i], d - absorbed);
                health[i] -= loss[i];
                done[i]++;
                if (health[i] <= 0) { health[i] = 0; ko[i] = true; out[i] = true; }
                else if (done[i] >= Tuning.fresh(m) + Tuning.TIRED_NODES) out[i] = true;
            }
            nodes.add(new NodeRisk(k, at[k], astral, homeAt, threats, loss, health.clone()));
        }
        return new Report(nodes, at[q.nodes().size()], ko);
    }
}
