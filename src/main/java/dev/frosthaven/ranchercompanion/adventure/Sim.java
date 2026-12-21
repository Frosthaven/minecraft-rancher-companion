package dev.frosthaven.ranchercompanion.adventure;

import dev.frosthaven.ranchercompanion.adventure.Route.Event;
import dev.frosthaven.ranchercompanion.adventure.Route.Kind;
import dev.frosthaven.ranchercompanion.adventure.Route.Member;
import dev.frosthaven.ranchercompanion.adventure.Route.Node;
import dev.frosthaven.ranchercompanion.adventure.Route.NodeType;
import dev.frosthaven.ranchercompanion.adventure.Route.Quest;
import dev.frosthaven.ranchercompanion.adventure.Route.Step;
import dev.frosthaven.ranchercompanion.adventure.Route.Timeline;
import java.util.ArrayList;
import java.util.List;
import java.util.SplittableRandom;

/**
 * Plays a quest out once, at send time, from a stored seed (spec, "Drekki Adventure Board": simulation). The board then
 * reveals the timeline by time, so a restart needs nothing but the stored result. Per-drekki health, real barding wear
 * and breakage, knockouts, tiredness, home ground; the rules and numbers are in {@link Tuning}. Pure.
 */
public final class Sim {
    private Sim() {}

    /** the counter of a hazard among the members still active: "index:trait", or null */
    static int[] counter(Hazard h, List<Member> party, boolean[] out, String[] trait) {
        for (int i = 0; i < party.size(); i++) {
            if (out[i]) continue;
            String t = h.counterIn(party.get(i).traits());
            if (t != null) { trait[0] = t; return new int[]{i}; }
        }
        return null;
    }

    public static Timeline run(Quest q, List<Member> party, long seed, long startDayTime) {
        SplittableRandom rng = new SplittableRandom(seed);
        int n = party.size();
        float[] health = new float[n];
        int[] dur = new int[n], done = new int[n];
        boolean[] out = new boolean[n], ko = new boolean[n], broke = new boolean[n], tiredSaid = new boolean[n];
        for (int i = 0; i < n; i++) { health[i] = party.get(i).health(); dur[i] = party.get(i).wears() ? party.get(i).durability() : 0; }
        long[] at = Tuning.schedule(q, Tuning.speedFactor(party), Tuning.fightScale(party));
        boolean patchUsed = false;
        List<Step> steps = new ArrayList<>();
        boolean success = false;
        long failAt = -1;
        for (int k = 0; k < q.nodes().size(); k++) {
            Node node = q.nodes().get(k);
            List<Event> ev = new ArrayList<>();
            boolean[] startActive = new boolean[n];
            for (int i = 0; i < n; i++) startActive[i] = !out[i];
            int astral = Tuning.astralAt(node, startDayTime + (k == 0 ? 0 : at[k - 1]));
            boolean[] homeAt = Tuning.home(party, astral);
            for (int i = 0; i < n; i++) if (out[i]) homeAt[i] = false;
            int rolls = 0;
            float base = Tuning.nodeDamage(q.tier(), node.type(), q.structure() != null, Tuning.fightScale(party, homeAt));
            for (Hazard h : node.hazards()) {
                String[] t = new String[1];
                int[] by = counter(h, party, out, t);
                if (by != null) { ev.add(new Event(Kind.COUNTERED, by[0], h, t[0])); if (homeAt[by[0]]) rolls += Tuning.HOME_COUNTER_ROLLS; }
                else base += Tuning.hazardDamage(q.tier(), h);
            }
            if (node.type() == NodeType.GATHER) rolls += Tuning.gatherRolls(q.style());
            boolean yields = node.type() == NodeType.FIGHT || node.type() == NodeType.GATHER || node.type() == NodeType.DESTINATION;
            for (int i = 0; i < n; i++) {
                if (!homeAt[i]) continue;
                ev.add(new Event(Kind.HOME_GROUND, i, null, null));
                if (yields && rng.nextDouble() < Tuning.HOME_LOOT) rolls++;
            }
            float[] dmg = new float[n];
            int[] wear = new int[n];
            for (int i = 0; i < n; i++) {
                if (out[i]) continue;
                Member m = party.get(i);
                boolean tired = done[i] >= Tuning.fresh(m), home = homeAt[i];
                double jitter = (rng.nextDouble() * 2 - 1) * Tuning.JITTER;
                float d = Tuning.memberDamage(base, m, tired, home, jitter);
                float absorbed = Tuning.absorbed(m, dur[i], d);
                if (absorbed > 0) {
                    float raw = m.barding().wear(absorbed, 0, m.stage());
                    int w = (int) raw + (rng.nextDouble() < raw - (int) raw ? 1 : 0);
                    if (w >= dur[i]) {
                        int keeper = patchUsed ? -1 : holder(party, out, "patchwork");
                        if (keeper >= 0) {
                            patchUsed = true;
                            int kept = Math.max(1, Math.round(m.maxDurability() * Tuning.PATCHWORK_KEEP));
                            w = dur[i] - kept;  /* restored to the kept share: negative wear when it had less */
                            ev.add(new Event(Kind.BARDING_SAVED, i, null, "patchwork"));
                        } else { w = dur[i]; broke[i] = true; ev.add(new Event(Kind.BARDING_BROKE, i, null, null)); }
                    }
                    dur[i] -= w;
                    wear[i] = w;
                }
                float lost = Math.min(health[i], d - absorbed);
                health[i] -= lost;
                dmg[i] = lost;
                done[i]++;
                if (health[i] <= 0) { health[i] = 0; ko[i] = true; out[i] = true; ev.add(new Event(Kind.KNOCKED_OUT, i, null, null)); continue; }
                if (done[i] >= Tuning.fresh(m) + Tuning.TIRED_NODES) { out[i] = true; ev.add(new Event(Kind.EXHAUSTED, i, null, null)); }
                else if (done[i] >= Tuning.fresh(m) && !tiredSaid[i]) { tiredSaid[i] = true; ev.add(new Event(Kind.TIRED, i, null, null)); }
            }
            /* cleared: a member who started it came through standing (one exhausted at its end still did it) */
            boolean cleared = false, anyActive = false;
            for (int i = 0; i < n; i++) { if (startActive[i] && !ko[i]) cleared = true; if (!out[i]) anyActive = true; }
            boolean last = k == q.nodes().size() - 1;
            if (!cleared || !anyActive && !last) {  /* everyone down or worn out before the destination is cleared */
                ev.add(new Event(Kind.FAILED, -1, null, null));
                steps.add(new Step(k, at[k], cleared, astral, homeAt, dmg, wear, rolls, ev));
                failAt = at[k];
                break;
            }
            steps.add(new Step(k, at[k], cleared, astral, homeAt, dmg, wear, rolls, ev));
            if (node.type() == NodeType.DESTINATION) success = true;
        }
        long back = success ? at[q.nodes().size()] : Math.round(failAt + failAt * Tuning.FAIL_RETURN);
        float[] home = new float[n];
        for (int i = 0; i < n; i++) home[i] = Tuning.homeHealth(health[i], ko[i]);
        return new Timeline(steps, success, back, home, dur, broke, ko);
    }

    /** the first active member with this trait, or -1 */
    static int holder(List<Member> party, boolean[] out, String trait) {
        for (int i = 0; i < party.size(); i++) if (!out[i] && party.get(i).traits().contains(trait)) return i;
        return -1;
    }
}
