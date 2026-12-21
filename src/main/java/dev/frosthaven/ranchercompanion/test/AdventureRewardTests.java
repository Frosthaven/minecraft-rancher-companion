package dev.frosthaven.ranchercompanion.test;

import static dev.frosthaven.ranchercompanion.test.AdventureKit.s;

import dev.frosthaven.ranchercompanion.RancherCompanion;
import dev.frosthaven.ranchercompanion.adventure.Danger;
import dev.frosthaven.ranchercompanion.adventure.QuestGen;
import dev.frosthaven.ranchercompanion.adventure.Route;
import dev.frosthaven.ranchercompanion.adventure.loot.BonusPool;
import dev.frosthaven.ranchercompanion.adventure.loot.LootValue;
import dev.frosthaven.ranchercompanion.adventure.loot.QuestLoot;
import dev.frosthaven.ranchercompanion.adventure.loot.StructureLoot;
import dev.frosthaven.ranchercompanion.item.DrekkiItems;
import dev.frosthaven.ranchercompanion.mail.Repopulation;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** The destination's reward against the quest's time (spec, "Drekki Adventure Board": loot): measured with LootValue over
 *  every structure of a tier and many seeds. A far quest pays more than a near one of its tier, the worth per hour does
 *  not fall with tier, and the route does not change the destination's loot. */
@GameTestHolder(RancherCompanion.ID)
@PrefixGameTestTemplate(false)
public final class AdventureRewardTests {
    private AdventureRewardTests() {}

    static final int SEEDS = 60;

    /** one rolled reward's worth: each stack's LootValue, its count by the square root (LootValue's own rule) */
    static double worth(List<ItemStack> got) {
        double v = 0;
        for (ItemStack it : got) v += LootValue.value(it, it.isEnchanted()) * Math.sqrt(it.getCount());
        return v;
    }

    /** a quest of one node: the destination, on this route */
    static Route.Quest quest(String structure, int tier, boolean near, int route) {
        var node = new Route.Node(Route.NodeType.DESTINATION, "minecraft:plains", Route.SURFACE, List.of());
        long base = QuestGen.ticks(tier, near), travel = QuestGen.travel(tier, near);
        Route.Style st = Route.Style.values()[route];
        return new Route.Quest(0, "minecraft:overworld", structure, "minecraft:plains", tier, List.of(node),
            dev.frosthaven.ranchercompanion.adventure.Tuning.routeTime(travel, st) + dev.frosthaven.ranchercompanion.adventure.Tuning.routeTime(base - travel, st),
            1, dev.frosthaven.ranchercompanion.adventure.Tuning.routeTime(travel, st), near, route);
    }

    static List<ItemStack> destination(GameTestHelper t, Route.Quest q, long seed) {
        var step = new Route.Step(0, 10L, true, 0, new boolean[1], new float[1], new int[1], 0, List.of());
        var tl = new Route.Timeline(List.of(step), true, 1000, new float[]{20}, new int[]{0}, new boolean[1], new boolean[1]);
        return QuestLoot.roll(t.getLevel(), Vec3.atCenterOf(t.absolutePos(new BlockPos(2, 1, 2))), q, tl, seed).get(0);
    }

    @GameTest(template = "field", batch = "adventure", timeoutTicks = 1200)
    public static void farPaysMoreAndTheHourlyWorthRisesWithTier(GameTestHelper t) {
        Danger.Table table = Danger.get(s(t));
        double[] hourly = new double[4];
        StringBuilder wrong = new StringBuilder();
        for (int tier = 1; tier <= 3; tier++) {
            List<String> places = new ArrayList<>();
            for (var e : table.structures().entrySet())
                if (e.getValue().tier() == tier && !StructureLoot.of(s(t), ResourceLocation.parse(e.getKey())).tables().isEmpty()) places.add(e.getKey());
            double[] per = new double[2];
            for (int k = 0; k < 2; k++) {
                boolean near = k == 0;
                double sum = 0, tonic = 0, lotus = 0, hat = 0, stacks = 0;
                int n = 0;
                for (String place : places) for (long seed = 0; seed < SEEDS; seed++) {
                    List<ItemStack> got = destination(t, quest(place, tier, near, 0), seed * 104729 + tier * 7 + place.hashCode() * 31L);
                    sum += worth(got); stacks += got.size(); n++;
                    for (ItemStack it : got) {
                        if (Repopulation.pool().stream().anyMatch(p -> ItemStack.isSameItemSameComponents(p, it))) tonic++;
                        if (it.is(DrekkiItems.LOTUS_SEEDS.get())) lotus++;
                        if (DrekkiItems.obtainableHats().stream().anyMatch(h -> it.is(h.get()))) hat++;
                    }
                }
                double minutes = QuestGen.ticks(tier, near) / 1200.0, mean = sum / Math.max(1, n);
                double pay = QuestLoot.pay(quest(places.get(0), tier, near, 0));
                int i = tier - 1;
                int[] seen = new int[3];
                for (long j = 0; j < 20000; j++) for (ItemStack it : BonusPool.roll(tier, pay, new java.util.SplittableRandom(j * 7919 + tier))) {
                    if (it.is(DrekkiItems.LOTUS_SEEDS.get())) seen[1]++;
                    else if (DrekkiItems.obtainableHats().stream().anyMatch(h -> it.is(h.get()))) seen[2]++;
                    else seen[0]++;
                }
                RancherCompanion.LOG.info("[adventure extras] tier {} {}: sampled tonic {} lotus {} hat {}", tier, near ? "near" : "far",
                    String.format("%.3f", seen[0] / 20000.0), String.format("%.3f", seen[1] / 20000.0), String.format("%.3f", seen[2] / 20000.0));
                RancherCompanion.LOG.info("[adventure extras] tier {} {}: pay x{}; chance tonic {} lotus {} hat {}", tier, near ? "near" : "far", String.format("%.2f", pay),
                    String.format("%.3f", Math.min(BonusPool.TONIC_CAP, BonusPool.TONIC[i] * pay)), String.format("%.3f", Math.min(BonusPool.LOTUS_CAP, BonusPool.LOTUS[i] * pay)),
                    String.format("%.3f", Math.min(BonusPool.HAT_CAP, BonusPool.HAT[i] * pay)));
                per[k] = mean;
                hourly[tier] += mean / minutes * 60 / 2;
                RancherCompanion.LOG.info("[adventure reward] tier {} {}: {} places, {} quests, {} min; worth {} a quest, {} an hour; stacks {}; tonic {} lotus {} hat {} a quest",
                    tier, near ? "near" : "far", places.size(), n, minutes, String.format("%.2f", mean), String.format("%.2f", mean / minutes * 60),
                    String.format("%.2f", stacks / n), String.format("%.3f", tonic / n), String.format("%.3f", lotus / n), String.format("%.3f", hat / n));
            }
            if (per[1] <= per[0]) wrong.append("tier ").append(tier).append(": far ").append(per[1]).append(" against near ").append(per[0]).append("; ");
        }
        t.assertTrue(wrong.isEmpty(), "far pays more than near: " + wrong);
        t.assertTrue(hourly[2] >= hourly[1] && hourly[3] >= hourly[2], "the worth an hour does not fall with tier: " + hourly[1] + ", " + hourly[2] + ", " + hourly[3]);
        t.succeed();
    }

    /** the route's time share never changes the destination's loot: the same seed, the same items on all three routes */
    @GameTest(template = "field", batch = "adventure")
    public static void theRouteDoesNotChangeTheDestinationLoot(GameTestHelper t) {
        for (int tier = 1; tier <= 3; tier++) for (long seed = 0; seed < 10; seed++) {
            String place = tier == 3 ? "minecraft:stronghold" : tier == 2 ? "minecraft:desert_pyramid" : "minecraft:village_plains";
            List<ItemStack> a = destination(t, quest(place, tier, false, 0), seed);
            for (int r = 1; r < Route.ROUTES; r++) {
                List<ItemStack> b = destination(t, quest(place, tier, false, r), seed);
                t.assertTrue(a.size() == b.size() && java.util.stream.IntStream.range(0, a.size()).allMatch(i -> ItemStack.matches(a.get(i), b.get(i))),
                    "tier " + tier + " seed " + seed + " route " + r + ": " + a + " against " + b);
            }
        }
        t.succeed();
    }
}
