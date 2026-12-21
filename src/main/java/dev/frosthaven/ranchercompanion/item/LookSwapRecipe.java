package dev.frosthaven.ranchercompanion.item;

import java.util.List;
import java.util.function.Predicate;
import java.util.function.Supplier;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.BlockItemStateProperties;
import net.minecraft.world.item.crafting.CraftingBookCategory;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.CustomRecipe;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.properties.BooleanProperty;

/**
 * A decorative block alone in the crafting grid comes out with its other look (Shane, 2026-12-21): a drekki tombstone
 * cracked or whole, a decorative colony grave fresh or decayed. The look is one boolean block state property, kept on the
 * item as its BLOCK_STATE component, so it places, breaks and shows in the hand the same. Nothing else on the item
 * changes. An item that is not decoration (a tombstone that keeps a drekki) is never an input.
 */
public final class LookSwapRecipe extends CustomRecipe {
    /** one swappable item: its look property, and which of its stacks may swap */
    public record Look(Supplier<? extends Item> item, BooleanProperty property, Predicate<ItemStack> swappable) {}

    private static final List<Look> LOOKS = new java.util.concurrent.CopyOnWriteArrayList<>();

    /** the drekki tombstone: decoration only, so no record, no name and no date (spec, Tombstone) */
    public static final Look TOMBSTONE = add(new Look(DrekkiItems.TOMBSTONE, dev.frosthaven.ranchercompanion.block.TombstoneBlock.CRACKED,
        s -> !s.has(DrekkiData.TOMB_DREKKI.get()) && !s.has(DrekkiData.TOMB_NAME.get()) && !s.has(DrekkiData.TOMB_DATE.get())));

    public static Look add(Look l) { LOOKS.add(l); return l; }

    public static List<Look> looks() { return List.copyOf(LOOKS); }

    public LookSwapRecipe(CraftingBookCategory category) { super(category); }

    /** the look an item shows: its property set in its BLOCK_STATE component */
    public static boolean swapped(ItemStack s, BooleanProperty p) {
        return Boolean.TRUE.equals(s.getOrDefault(DataComponents.BLOCK_STATE, BlockItemStateProperties.EMPTY).get(p));
    }

    /** a copy of one item with the other look; other block state values and components stay */
    public static ItemStack other(ItemStack s, BooleanProperty p) {
        ItemStack out = s.copyWithCount(1);
        var props = new java.util.HashMap<>(out.getOrDefault(DataComponents.BLOCK_STATE, BlockItemStateProperties.EMPTY).properties());
        if (swapped(s, p)) props.remove(p.getName());
        else props.put(p.getName(), "true");
        if (props.isEmpty()) out.remove(DataComponents.BLOCK_STATE);
        else out.set(DataComponents.BLOCK_STATE, new BlockItemStateProperties(props));
        return out;
    }

    /** the look of the one item in the grid, or null when the grid holds anything else */
    private static Look lookOf(CraftingInput in) {
        if (in.ingredientCount() != 1) return null;
        for (int i = 0; i < in.size(); i++) {
            ItemStack s = in.getItem(i);
            if (s.isEmpty()) continue;
            for (Look l : LOOKS) if (s.is(l.item().get()) && l.swappable().test(s)) return l;
            return null;
        }
        return null;
    }

    private static ItemStack only(CraftingInput in) {
        for (int i = 0; i < in.size(); i++) if (!in.getItem(i).isEmpty()) return in.getItem(i);
        return ItemStack.EMPTY;
    }

    @Override
    public boolean matches(CraftingInput in, Level level) { return lookOf(in) != null; }

    @Override
    public ItemStack assemble(CraftingInput in, HolderLookup.Provider reg) {
        Look l = lookOf(in);
        return l == null ? ItemStack.EMPTY : other(only(in), l.property());
    }

    @Override
    public boolean canCraftInDimensions(int w, int h) { return w * h >= 1; }

    @Override
    public RecipeSerializer<?> getSerializer() { return DrekkiRecipes.LOOK_SWAP.get(); }
}
