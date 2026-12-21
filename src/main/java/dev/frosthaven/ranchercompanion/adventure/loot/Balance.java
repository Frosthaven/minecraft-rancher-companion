package dev.frosthaven.ranchercompanion.adventure.loot;

import dev.frosthaven.ranchercompanion.RancherCompanion;
import dev.frosthaven.ranchercompanion.adventure.AdventureRules;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.SpawnEggItem;

/**
 * What an adventure may bring home (spec, "Drekki Adventure Board": balance). Denied: the item tag
 * {@code rancher_companion:adventure_denied}, any spawn egg, anything netherite, and the datapack rules' {@code deny}
 * lists. Tier 3 only: the tag {@code rancher_companion:adventure_tier3} and the rules' {@code tier3_only}. At most
 * {@link #STACKS} stacks per quest by tier, times the quest's pay scale (QuestLoot.pay: a longer quest brings more).
 * Applied to every rolled result and to the reward preview.
 */
public final class Balance {
    private Balance() {}

    public static final TagKey<Item> DENIED = TagKey.create(Registries.ITEM, ResourceLocation.fromNamespaceAndPath(RancherCompanion.ID, "adventure_denied"));
    public static final TagKey<Item> TIER3 = TagKey.create(Registries.ITEM, ResourceLocation.fromNamespaceAndPath(RancherCompanion.ID, "adventure_tier3"));

    /** stacks a quest brings home at most, by tier 1..3 */
    public static final int[] STACKS = {9, 18, 27};

    private static boolean listed(ItemStack s, List<String> refs) {
        ResourceLocation id = BuiltInRegistries.ITEM.getKey(s.getItem());
        for (String r : refs) {
            if (r.startsWith("#")) { if (s.is(TagKey.create(Registries.ITEM, ResourceLocation.parse(r.substring(1))))) return true; }
            else if (r.equals(id.toString())) return true;
        }
        return false;
    }

    /** never from an adventure */
    public static boolean denied(ItemStack s, List<AdventureRules.Rule> rules) {
        if (s.isEmpty() || s.is(DENIED) || s.getItem() instanceof SpawnEggItem) return true;
        if (BuiltInRegistries.ITEM.getKey(s.getItem()).getPath().contains("netherite")) return true;
        for (AdventureRules.Rule r : rules) if (listed(s, r.deny)) return true;
        return false;
    }

    /** allowed at this tier */
    public static boolean allowed(ItemStack s, int tier, List<AdventureRules.Rule> rules) {
        if (denied(s, rules)) return false;
        if (tier >= 3) return true;
        if (s.is(TIER3)) return false;
        for (AdventureRules.Rule r : rules) if (listed(s, r.tier3)) return false;
        return true;
    }

    /** the rolled items kept: allowed ones, merged where they stack, at most the tier's stack count */
    public static List<ItemStack> filter(List<ItemStack> rolled, int tier, List<AdventureRules.Rule> rules, int alreadyStacks) {
        return filter(rolled, tier, rules, alreadyStacks, 1);
    }

    /** the same with the tier's stack cap times a quest's pay scale */
    public static List<ItemStack> filter(List<ItemStack> rolled, int tier, List<AdventureRules.Rule> rules, int alreadyStacks, double pay) {
        List<ItemStack> out = new ArrayList<>();
        int cap = (int) Math.round(STACKS[Math.max(1, Math.min(3, tier)) - 1] * Math.max(1, pay)) - alreadyStacks;
        for (ItemStack s : rolled) {
            if (!allowed(s, tier, rules)) continue;
            ItemStack left = s.copy();
            for (ItemStack o : out) {
                if (left.isEmpty()) break;
                if (ItemStack.isSameItemSameComponents(o, left) && o.getCount() < o.getMaxStackSize()) {
                    int move = Math.min(left.getCount(), o.getMaxStackSize() - o.getCount());
                    o.grow(move); left.shrink(move);
                }
            }
            if (!left.isEmpty() && out.size() < cap) out.add(left);
        }
        return out;
    }
}
