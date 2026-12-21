package dev.frosthaven.ranchercompanion.adventure;

import dev.frosthaven.ranchercompanion.item.Barding;
import java.util.List;
import java.util.UUID;

/**
 * The plain data of an adventure (spec, "Drekki Adventure Board"): a quest's route of nodes, the members of a party and
 * the decided timeline. Pure: no Minecraft types, so the server, the client's risk view and the unit tests share them.
 */
public final class Route {
    private Route() {}

    public enum NodeType { TRAVEL, HAZARD, FIGHT, GATHER, DESTINATION }

    /** a node's astral place when it depends on the time of day (a surface node): Solar by day, Lunar by night
     *  (life/Places' rule). Astral.DORMANT means the node has none */
    public static final int SURFACE = -1;

    /** one stop on the route: its biome (an id), its astral place (Astral index or SURFACE) and its hazards */
    public record Node(NodeType type, String biome, int astral, List<Hazard> hazards) {}

    /**
     * One quest of a board's day: its slot in the day's list (0..4, a forced one 100 and up), the dimension, the
     * destination (a structure id, or null for a plain biome quest) in its biome, the tier (1..3), the route (the last
     * node is the DESTINATION), its base duration in ticks before the party's Speed, the first {@code legs} nodes as the
     * journey there, the journey's ticks (there and back) and whether the destination's biome is near the hatchery.
     * The rest of the time is the site.
     */
    public record Quest(int slot, String dimension, String structure, String biome, int tier, List<Node> nodes, long ticks,
                        int legs, long travel, boolean near) {
        /** a quest with one leg and a quarter of its time as the journey (tests, hand-built quests) */
        public Quest(int slot, String dimension, String structure, String biome, int tier, List<Node> nodes, long ticks) {
            this(slot, dimension, structure, biome, tier, nodes, ticks, 1, ticks / 4, true);
        }

        public Node last() { return nodes.get(nodes.size() - 1); }
    }

    /**
     * A drekki as the party takes it along: its real health and max health, ranks (Ranks order), traits, both eyes'
     * astral, and its worn barding (tier or null) with the durability left and the item's full durability.
     */
    public record Member(UUID id, String name, int stage, float health, float maxHealth, int[] ranks, List<String> traits,
                         int astral, int astral2, Barding barding, int durability, int maxDurability) {
        public int rank(dev.frosthaven.ranchercompanion.life.Ranks.Stat s) { return dev.frosthaven.ranchercompanion.life.Ranks.of(ranks, s); }
        public boolean wears() { return barding != null && durability > 0; }
    }

    /** what happened on a node, to whom (member index, -1 for the party), by which hazard and trait */
    public enum Kind { COUNTERED, HOME_GROUND, TIRED, EXHAUSTED, KNOCKED_OUT, BARDING_BROKE, BARDING_SAVED, FAILED }

    public record Event(Kind kind, int member, Hazard hazard, String trait) {}

    /** one node played out: its time from the start (ticks), whether it was cleared, its astral place as it was then
     *  (Astral index, DORMANT for none), which members were at home there, each member's health lost and barding wear
     *  (durability; negative when Patchwork mended it), the extra loot rolls it earned, and its events */
    public record Step(int node, long at, boolean cleared, int astral, boolean[] home, float[] damage, int[] wear, int bonusRolls, List<Event> events) {}

    /**
     * The whole decided adventure: the steps played (up to the last cleared or the failing node), success, the time the
     * party is home (ticks from the start), and each member at the end: health (1 or more for a knocked out one at home,
     * Tuning.homeHealth), barding durability left, barding broken, knocked out.
     */
    public record Timeline(List<Step> steps, boolean success, long returnAt, float[] health, int[] durability, boolean[] broke,
                           boolean[] knockedOut) {
        /** the steps revealed at this many ticks from the start */
        public int revealed(long elapsed) {
            int n = 0;
            for (Step s : steps) if (s.at() <= elapsed) n++;
            return n;
        }
    }
}
