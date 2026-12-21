package dev.frosthaven.ranchercompanion.test;

import static dev.frosthaven.ranchercompanion.test.AdventureKit.s;

import com.google.gson.JsonParser;
import dev.frosthaven.ranchercompanion.RancherCompanion;
import dev.frosthaven.ranchercompanion.adventure.AdventureRules;
import dev.frosthaven.ranchercompanion.adventure.Danger;
import dev.frosthaven.ranchercompanion.adventure.QuestGen;
import dev.frosthaven.ranchercompanion.adventure.Route;
import dev.frosthaven.ranchercompanion.adventure.Tuning;
import java.util.List;
import java.util.Map;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** Destination danger and quest time (spec, "Drekki Adventure Board": danger): the vanilla structures' tiers, all three
 *  tiers present, the same score each time, a datapack rule wins, and the journey plus the site. */
@GameTestHolder(RancherCompanion.ID)
@PrefixGameTestTemplate(false)
public final class AdventureDangerTests {
    private AdventureDangerTests() {}

    /** the vanilla structures' expected tiers (low, high): the maintainer's sanity targets. One tolerance: a ruined portal's
     *  chest holds an enchanted golden apple and gold gear, a rich table for an unguarded place, so it may score tier 2 */
    static final Map<String, int[]> TARGETS = Map.ofEntries(
        Map.entry("village_plains", new int[]{1, 1}), Map.entry("ruined_portal", new int[]{1, 2}), Map.entry("shipwreck", new int[]{1, 1}),
        Map.entry("pillager_outpost", new int[]{1, 2}), Map.entry("mineshaft", new int[]{1, 2}), Map.entry("desert_pyramid", new int[]{1, 2}),
        Map.entry("jungle_pyramid", new int[]{1, 2}), Map.entry("igloo", new int[]{1, 2}),
        Map.entry("monument", new int[]{3, 3}), Map.entry("stronghold", new int[]{3, 3}), Map.entry("mansion", new int[]{3, 3}),
        Map.entry("fortress", new int[]{3, 3}), Map.entry("bastion_remnant", new int[]{3, 3}), Map.entry("ancient_city", new int[]{3, 3}),
        Map.entry("trial_chambers", new int[]{3, 3}), Map.entry("end_city", new int[]{3, 3}));

    @GameTest(template = "field", batch = "adventure")
    public static void vanillaStructuresTakeTheirTiers(GameTestHelper t) {
        AdventureRules.setForTest(List.of());
        Danger.Table a = Danger.get(s(t));
        for (String line : Danger.lines(a)) RancherCompanion.LOG.info("[adventure danger] {}", line);
        int[] counts = new int[4];
        a.structures().values().forEach(p -> counts[p.tier()]++);
        t.assertTrue(counts[1] > 0 && counts[2] > 0 && counts[3] > 0, "all three tiers: " + java.util.Arrays.toString(counts));
        StringBuilder wrong = new StringBuilder();
        for (var e : TARGETS.entrySet()) {
            Danger.Parts p = a.structures().get("minecraft:" + e.getKey());
            if (p == null) { wrong.append(e.getKey()).append(" missing; "); continue; }
            if (p.tier() < e.getValue()[0] || p.tier() > e.getValue()[1]) wrong.append(e.getKey()).append(" tier ").append(p.tier()).append("; ");
        }
        t.assertTrue(wrong.isEmpty(), "sanity targets: " + wrong);
        Danger.invalidate();
        Danger.Table b = Danger.get(s(t));
        for (var e : a.structures().entrySet()) t.assertTrue(b.structures().get(e.getKey()).score() == e.getValue().score(), "the same score: " + e.getKey());
        t.assertTrue(a.biomes().values().stream().allMatch(p -> p.tier() <= Danger.BIOME_CAP), "a plain biome is tier 2 at most");
        t.succeed();
    }

    @GameTest(template = "field", batch = "adventure")
    public static void aDatapackTierWins(GameTestHelper t) {
        AdventureRules.setForTest(List.of(
            AdventureRules.parse(JsonParser.parseString("{\"targets\": [\"minecraft:ancient_city\"], \"tier\": 1}").getAsJsonObject()),
            AdventureRules.parse(JsonParser.parseString("{\"targets\": [\"minecraft:village_plains\"], \"tier_offset\": 2}").getAsJsonObject())));
        t.assertTrue(Danger.structureTier(s(t), "minecraft:ancient_city") == 1, "a set tier wins");
        t.assertTrue(Danger.structureTier(s(t), "minecraft:village_plains") == 3, "an offset moves it");
        AdventureRules.setForTest(List.of());
        t.assertTrue(Danger.structureTier(s(t), "minecraft:ancient_city") == 3, "back without the rule");
        t.succeed();
    }

    /** the default base minutes (an hour on average, near below and far above), tiers 1 to 3 */
    static final int[] NEAR_MINUTES = {35, 45, 55}, FAR_MINUTES = {60, 75, 90};

    @GameTest(template = "field", batch = "adventure")
    public static void aQuestIsTheJourneyPlusTheSite(GameTestHelper t) {
        double sum = 0;
        for (int tier = 1; tier <= 3; tier++) for (boolean near : new boolean[]{true, false}) {
            long base = QuestGen.ticks(tier, near), want = (near ? NEAR_MINUTES : FAR_MINUTES)[tier - 1] * 1200L;
            t.assertTrue(base == want, "tier " + tier + (near ? " near " : " far ") + base / 1200.0 + " minutes, want " + want / 1200);
            sum += base;
            StringBuilder line = new StringBuilder();
            for (Route.Style st : Route.Style.values())
                line.append(st).append(' ').append((Tuning.routeTime(QuestGen.travel(tier, near), st) + Tuning.routeTime(QuestGen.site(tier), st)) / 1200.0).append(" min  ");
            RancherCompanion.LOG.info("[adventure times] tier {} {}: base {} min; {}", tier, near ? "near" : "far", base / 1200.0, line);
        }
        t.assertTrue(Math.abs(sum / 6 - 60 * 1200) < 1200, "an hour on average: " + sum / 6 / 1200);
        t.succeed();
    }
}
