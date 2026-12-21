package dev.frosthaven.ranchercompanion.item;

import dev.frosthaven.ranchercompanion.RancherCompanion;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.item.crafting.SimpleCraftingRecipeSerializer;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

/** The mod's recipe types: two-color dyeing, a shaped recipe that keeps a bag's data, and clearing a trough's tuning. */
public final class DrekkiRecipes {
    private DrekkiRecipes() {}

    public static final DeferredRegister<RecipeSerializer<?>> SERIALIZERS = DeferredRegister.create(Registries.RECIPE_SERIALIZER, RancherCompanion.ID);

    public static final DeferredHolder<RecipeSerializer<?>, SimpleCraftingRecipeSerializer<DyeRecipe>> DYE =
        SERIALIZERS.register("dye", () -> new SimpleCraftingRecipeSerializer<>(DyeRecipe::new));
    public static final DeferredHolder<RecipeSerializer<?>, SimpleCraftingRecipeSerializer<TroughUntuneRecipe>> TROUGH_UNTUNE =
        SERIALIZERS.register("trough_untune", () -> new SimpleCraftingRecipeSerializer<>(TroughUntuneRecipe::new));
    public static final DeferredHolder<RecipeSerializer<?>, SimpleCraftingRecipeSerializer<LookSwapRecipe>> LOOK_SWAP =
        SERIALIZERS.register("look_swap", () -> new SimpleCraftingRecipeSerializer<>(LookSwapRecipe::new));
    public static final DeferredHolder<RecipeSerializer<?>, KeepShapedRecipe.Serializer> KEEP_SHAPED =
        SERIALIZERS.register("keep_shaped", KeepShapedRecipe.Serializer::new);

    public static void register(IEventBus bus) { SERIALIZERS.register(bus); }
}
