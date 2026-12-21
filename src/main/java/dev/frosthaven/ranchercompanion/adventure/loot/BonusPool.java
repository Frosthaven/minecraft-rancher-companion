package dev.frosthaven.ranchercompanion.adventure.loot;

import dev.frosthaven.ranchercompanion.item.DrekkiItems;
import dev.frosthaven.ranchercompanion.mail.Repopulation;
import java.util.ArrayList;
import java.util.List;
import java.util.SplittableRandom;
import net.minecraft.world.item.ItemStack;

/**
 * The bonus on top of a cleared destination (spec, "Drekki Adventure Board": bonus pool), by tier: a tonic or potion of
 * the Benefactor's reward pool (Repopulation.pool, the same list), Drekki Lotus Seeds, and on tier 2 and up, rarely, a
 * drekki hat (the board is the only new source of hats since the wandering trader stopped selling them).
 */
public final class BonusPool {
    private BonusPool() {}

    /** chance of a tonic or potion, by tier 1..3 */
    public static final double[] TONIC = {0.25, 0.40, 0.60};
    /** chance of lotus seeds and their count range, by tier */
    public static final double[] LOTUS = {0.20, 0.30, 0.40};
    public static final int[] LOTUS_MIN = {1, 1, 2}, LOTUS_MAX = {2, 3, 4};
    /** chance of a hat, by tier (none on tier 1) */
    public static final double[] HAT = {0, 0.05, 0.10};

    /** the most a chance reaches with a long quest's pay scale: no extra comes on every run */
    public static final double TONIC_CAP = 0.8, LOTUS_CAP = 0.6, HAT_CAP = 0.2;

    /** the extras of one cleared destination; each chance times the quest's pay scale (QuestLoot.pay), capped */
    public static List<ItemStack> roll(int tier, double pay, SplittableRandom r) {
        int i = Math.max(1, Math.min(3, tier)) - 1;
        List<ItemStack> out = new ArrayList<>();
        if (r.nextDouble() < Math.min(TONIC_CAP, TONIC[i] * pay)) { List<ItemStack> p = Repopulation.pool(); out.add(p.get(r.nextInt(p.size())).copy()); }
        if (r.nextDouble() < Math.min(LOTUS_CAP, LOTUS[i] * pay)) out.add(new ItemStack(DrekkiItems.LOTUS_SEEDS.get(), LOTUS_MIN[i] + r.nextInt(LOTUS_MAX[i] - LOTUS_MIN[i] + 1)));
        if (r.nextDouble() < Math.min(HAT_CAP, HAT[i] * pay)) { var hats = DrekkiItems.obtainableHats(); out.add(new ItemStack(hats.get(r.nextInt(hats.size())).get())); }
        return out;
    }

    /** every item the pool can give at this tier (the reward preview) */
    public static List<ItemStack> possible(int tier) {
        List<ItemStack> out = new ArrayList<>(Repopulation.pool());
        out.add(new ItemStack(DrekkiItems.LOTUS_SEEDS.get()));
        if (tier >= 2) for (var h : DrekkiItems.obtainableHats()) out.add(new ItemStack(h.get()));
        return out;
    }
}
