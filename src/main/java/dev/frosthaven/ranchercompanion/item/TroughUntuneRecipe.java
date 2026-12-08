package dev.frosthaven.ranchercompanion.item;

import dev.frosthaven.ranchercompanion.block.DrekkiBlocks;
import dev.frosthaven.ranchercompanion.block.TroughLinks;
import net.minecraft.core.HolderLookup;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingBookCategory;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.CustomRecipe;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.level.Level;

/** A tuned trough (or mailbox; spec, Mail) alone in the crafting grid comes out untuned, its dye kept (spec, trough links: crafting it alone clears the tuning). */
public final class TroughUntuneRecipe extends CustomRecipe {
    public TroughUntuneRecipe(CraftingBookCategory category) { super(category); }

    private static ItemStack only(CraftingInput in) {
        ItemStack found = ItemStack.EMPTY;
        for (int i = 0; i < in.size(); i++) {
            ItemStack s = in.getItem(i);
            if (s.isEmpty()) continue;
            if (!found.isEmpty() || !TroughLinks.tunes(s) || !s.has(DrekkiData.TROUGH_TUNE.get())) return ItemStack.EMPTY;
            found = s;
        }
        return found;
    }

    @Override
    public boolean matches(CraftingInput in, Level level) { return !only(in).isEmpty(); }

    @Override
    public ItemStack assemble(CraftingInput in, HolderLookup.Provider reg) {
        ItemStack s = only(in);
        return s.isEmpty() ? ItemStack.EMPTY : TroughLinks.untuned(s);
    }

    @Override
    public boolean canCraftInDimensions(int w, int h) { return w * h >= 1; }

    @Override
    public RecipeSerializer<?> getSerializer() { return DrekkiRecipes.TROUGH_UNTUNE.get(); }
}
