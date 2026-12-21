package dev.frosthaven.ranchercompanion.test;

import static dev.frosthaven.ranchercompanion.test.AdventureKit.s;

import com.google.gson.JsonParser;
import dev.frosthaven.ranchercompanion.RancherCompanion;
import dev.frosthaven.ranchercompanion.adventure.AdventureRules;
import dev.frosthaven.ranchercompanion.adventure.Danger;
import dev.frosthaven.ranchercompanion.adventure.QuestGen;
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

    @GameTest(template = "field", batch = "adventure")
    public static void aQuestIsTheJourneyPlusTheSite(GameTestHelper t) {
        long near1 = QuestGen.ticks(1, true), near3 = QuestGen.ticks(3, true), far1 = QuestGen.ticks(1, false), far3 = QuestGen.ticks(3, false);
        t.assertTrue(near3 > near1 && near3 < far3 && far1 > near1, "near 1 < near 3 < far 3, far 1 > near 1");
        t.assertTrue(near1 == 20 * 60 * 20 && near3 == 50 * 60 * 20 && far1 == 35 * 60 * 20 && far3 == 77 * 60 * 20, "the default minutes: 20, 50, 35, 77");
        t.succeed();
    }
}
