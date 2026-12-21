package dev.frosthaven.ranchercompanion.test;

import dev.frosthaven.ranchercompanion.RancherCompanion;
import dev.frosthaven.ranchercompanion.block.DrekkiBlocks;
import dev.frosthaven.ranchercompanion.block.TombHandler;
import dev.frosthaven.ranchercompanion.block.TombstoneBlock;
import dev.frosthaven.ranchercompanion.block.TombstoneBlockEntity;
import dev.frosthaven.ranchercompanion.entity.DrekkiEntity;
import dev.frosthaven.ranchercompanion.item.DrekkiData;
import dev.frosthaven.ranchercompanion.item.DrekkiItems;
import dev.frosthaven.ranchercompanion.item.LookSwapRecipe;
import dev.frosthaven.ranchercompanion.life.Life;
import dev.frosthaven.ranchercompanion.look.Diet;
import dev.frosthaven.ranchercompanion.ranch.Rebirth;
import java.util.List;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** A crafted drekki tombstone (Shane, 2026-12-21): decoration only, cracked or whole by crafting it alone (spec, Tombstone). */
@GameTestHolder(RancherCompanion.ID)
@PrefixGameTestTemplate(false)
public final class CraftedTombTests {
    private CraftedTombTests() {}

    /** the recipe the game itself picks for this grid, as the crafting table asks */
    static Optional<RecipeHolder<CraftingRecipe>> recipe(GameTestHelper t, int w, int h, List<ItemStack> grid) {
        return t.getLevel().getRecipeManager().getRecipeFor(RecipeType.CRAFTING, CraftingInput.of(w, h, grid), t.getLevel());
    }

    /** one item alone in a 3x3 grid, as a player puts it in */
    static Optional<RecipeHolder<CraftingRecipe>> alone(GameTestHelper t, ItemStack s) {
        List<ItemStack> grid = new java.util.ArrayList<>(java.util.Collections.nCopies(9, ItemStack.EMPTY));
        grid.set(4, s);
        return recipe(t, 3, 3, grid);
    }

    static ItemStack craft(GameTestHelper t, RecipeHolder<CraftingRecipe> r, int w, int h, List<ItemStack> grid) {
        return r.value().assemble(CraftingInput.of(w, h, grid), t.getLevel().registryAccess());
    }

    static ItemStack swap(GameTestHelper t, ItemStack s) {
        var r = alone(t, s).orElseThrow(() -> new net.minecraft.gametest.framework.GameTestAssertException("no recipe takes " + s + " alone"));
        List<ItemStack> grid = new java.util.ArrayList<>(java.util.Collections.nCopies(9, ItemStack.EMPTY));
        grid.set(4, s);
        return craft(t, r, 3, 3, grid);
    }

    /** a survival miner (the mock test player is creative, and creative mining drops nothing) */
    static ServerPlayer miner(GameTestHelper t) {
        ServerPlayer p = net.neoforged.neoforge.common.util.FakePlayerFactory.get(t.getLevel(), new com.mojang.authlib.GameProfile(java.util.UUID.randomUUID(), "Miner"));
        p.gameMode.changeGameModeForPlayer(net.minecraft.world.level.GameType.SURVIVAL);
        return p;
    }

    /** a player places the item on the block below rel, facing north */
    static void place(GameTestHelper t, ServerPlayer p, ItemStack s, BlockPos rel) {
        BlockPos below = t.absolutePos(rel).below();
        p.setItemInHand(InteractionHand.MAIN_HAND, s);
        var ctx = new BlockPlaceContext(t.getLevel(), p, InteractionHand.MAIN_HAND, s, new BlockHitResult(Vec3.atCenterOf(below).add(0, 0.5, 0), Direction.UP, below, false));
        ((BlockItem) s.getItem()).place(ctx);
    }

    /** mined by a survival player with a pickaxe: what lands in their inventory */
    static ItemStack mine(GameTestHelper t, BlockPos rel, net.minecraft.world.item.Item item) {
        ServerPlayer p = miner(t);
        BlockPos pos = t.absolutePos(rel);
        p.moveTo(Vec3.atCenterOf(pos.east(2)));
        p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.DIAMOND_PICKAXE));
        p.gameMode.destroyBlock(pos);
        t.assertTrue(t.getLevel().getBlockState(pos).isAir(), "mined");
        for (ItemStack s : p.getInventory().items) if (s.is(item)) return s;
        /* dropped where it stood: taken, so the next block mined nearby finds only its own */
        for (var e : t.getLevel().getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class, new net.minecraft.world.phys.AABB(pos).inflate(1)))
            if (e.getItem().is(item)) { ItemStack s = e.getItem().copy(); e.discard(); return s; }
        throw new net.minecraft.gametest.framework.GameTestAssertException("mined: no " + item + " came back");
    }

    @GameTest(template = "floor", timeoutTicks = 20)
    public static void theStoneRecipeMakesAnInertTombstone(GameTestHelper t) {
        ItemStack d = new ItemStack(Items.COBBLED_DEEPSLATE), c = new ItemStack(Items.PURPLE_CANDLE), s = new ItemStack(Items.COBBLED_DEEPSLATE_SLAB);
        List<ItemStack> grid = List.of(ItemStack.EMPTY, d, ItemStack.EMPTY, ItemStack.EMPTY, d, c, s, s, s);
        var r = recipe(t, 3, 3, grid);
        t.assertTrue(r.isPresent() && r.get().id().equals(ResourceLocation.fromNamespaceAndPath(RancherCompanion.ID, "tombstone")),
            "the game picks our recipe for the grid, no other: " + r.map(RecipeHolder::id));
        ItemStack out = craft(t, r.get(), 3, 3, grid);
        t.assertTrue(out.is(DrekkiItems.TOMBSTONE.get()) && out.getCount() == 1, "one tombstone: " + out);
        t.assertTrue(!out.has(DrekkiData.TOMB_DREKKI.get()) && !out.has(DrekkiData.TOMB_NAME.get()) && !out.has(DrekkiData.TOMB_DATE.get())
            && !out.has(DataComponents.BLOCK_STATE), "no record, no name, no date, whole: " + out.getComponentsPatch());
        ItemStack plain = new ItemStack(Items.CANDLE);
        t.assertTrue(recipe(t, 3, 3, List.of(ItemStack.EMPTY, d, ItemStack.EMPTY, ItemStack.EMPTY, d, plain, s, s, s)).isPresent(), "any candle does");
        t.succeed();
    }

    @GameTest(template = "floor", timeoutTicks = 20)
    public static void craftedAloneItSwapsItsLookBothWaysAndKeepsTheRest(GameTestHelper t) {
        ItemStack whole = new ItemStack(DrekkiItems.TOMBSTONE.get());
        whole.set(DrekkiData.TOMB_MESSAGE.get(), "In memory");  /* a decorative one's message stays through the swap */
        ItemStack cracked = swap(t, whole);
        t.assertTrue(cracked.is(DrekkiItems.TOMBSTONE.get()) && cracked.getCount() == 1 && LookSwapRecipe.swapped(cracked, TombstoneBlock.CRACKED),
            "whole to cracked: " + cracked.getComponentsPatch());
        t.assertTrue("In memory".equals(cracked.get(DrekkiData.TOMB_MESSAGE.get())), "the message kept");
        ItemStack back = swap(t, cracked);
        t.assertTrue(ItemStack.isSameItemSameComponents(back, whole) && back.getCount() == 1, "cracked to whole: the same item as before: " + back.getComponentsPatch());
        List<ItemStack> two = new java.util.ArrayList<>(java.util.Collections.nCopies(9, ItemStack.EMPTY));
        two.set(0, whole.copy());
        two.set(1, new ItemStack(Items.COBBLESTONE));
        t.assertTrue(recipe(t, 3, 3, two).isEmpty(), "with anything else in the grid: no recipe");
        t.succeed();
    }

    @GameTest(template = "floor", timeoutTicks = 60)
    public static void aTombstoneThatKeepsADrekkiIsNeverAnInput(GameTestHelper t) {
        ServerPlayer owner = LifeTests.player(t);
        DrekkiEntity d = CombatTests.out(t, owner, 2, Diet.RAW, Life.Stance.PASSIVE);
        TombstoneBlockEntity be = TombTests.dieForGood(t, d);
        BlockPos pos = be.getBlockPos();
        ItemStack active = Block.getDrops(t.getLevel().getBlockState(pos), t.getLevel(), pos, be).get(0);
        t.assertTrue(active.has(DrekkiData.TOMB_DREKKI.get()), "the mined tombstone keeps its drekki");
        t.assertTrue(alone(t, active).isEmpty(), "an active tombstone alone: no recipe (no record wiped or copied)");
        t.assertTrue(alone(t, LookSwapRecipe.other(active, TombstoneBlock.CRACKED)).isEmpty(), "nor one with a cracked look");
        ItemStack named = new ItemStack(DrekkiItems.TOMBSTONE.get());
        named.set(DrekkiData.TOMB_NAME.get(), "Ember");
        t.assertTrue(alone(t, named).isEmpty(), "nor one with a name");
        ItemStack dated = new ItemStack(DrekkiItems.TOMBSTONE.get());
        dated.set(DrekkiData.TOMB_DATE.get(), "12-21-2026");
        t.assertTrue(alone(t, dated).isEmpty(), "nor one with a date");
        List<ItemStack> grid = new java.util.ArrayList<>(java.util.Collections.nCopies(9, ItemStack.EMPTY));
        grid.set(0, active);
        grid.set(1, new ItemStack(DrekkiItems.TOMBSTONE.get()));
        t.assertTrue(recipe(t, 3, 3, grid).isEmpty(), "beside a crafted one: no recipe");
        t.succeed();
    }

    /** placed, even on soul soil with a blossom in, it is decoration: no ghost, no day, no Reclaim, it never vanishes */
    @GameTest(template = "floor", timeoutTicks = TombstoneBlockEntity.VANISH + 120)
    public static void aPlacedCraftedTombstoneIsInert(GameTestHelper t) {
        BlockPos rel = new BlockPos(2, 2, 2);
        t.setBlock(rel.below(), Blocks.SOUL_SOIL);
        ServerPlayer p = miner(t);
        place(t, p, new ItemStack(DrekkiItems.TOMBSTONE.get()), rel);
        t.assertTrue(t.getLevel().getBlockEntity(t.absolutePos(rel)) instanceof TombstoneBlockEntity, "placed");
        TombstoneBlockEntity be = (TombstoneBlockEntity) t.getLevel().getBlockEntity(t.absolutePos(rel));
        t.assertTrue(!be.hasRecord() && be.name().isEmpty() && be.date().isEmpty() && !be.natural() && be.onSoulSoil(), "no record, no name, no date, on soul soil");
        ItemStack blossom = new ItemStack(DrekkiItems.LOTUS_BLOSSOM.get());
        t.assertTrue(new TombHandler(be).insertItem(0, blossom, false).getCount() == 1, "automation puts no blossom in");
        t.assertFalse(Rebirth.owner(p, be), "no one is its owner: no blossom by hand");
        be.items().setItem(0, blossom.copy());  /* and one that got in anyway */
        t.assertTrue(!be.summoned() && !be.light() && be.reviveStart() == 0, "no ghost, and the candle starts no day");
        t.assertTrue(be.lightDecor() && t.getLevel().getBlockState(be.getBlockPos()).getValue(TombstoneBlock.CANDLE) == TombstoneBlock.Candle.LIT,
            "its candle lights as a plain light");
        be.items().setItem(0, ItemStack.EMPTY);
        t.runAfterDelay(TombstoneBlockEntity.VANISH + 60, () -> {
            t.assertTrue(t.getLevel().getBlockState(be.getBlockPos()).is(DrekkiBlocks.TOMBSTONE.get()) && !be.summoned() && !be.hasRecord(),
                "still there, empty, past the vanish time, and still inert");
            t.succeed();
        });
    }

    @GameTest(template = "floor", timeoutTicks = 40)
    public static void aMinedCraftedTombstoneKeepsItsLook(GameTestHelper t) {
        ItemStack whole = new ItemStack(DrekkiItems.TOMBSTONE.get()), cracked = LookSwapRecipe.other(whole, TombstoneBlock.CRACKED);
        BlockPos a = new BlockPos(1, 0, 2), b = new BlockPos(4, 0, 2);
        place(t, miner(t), whole.copy(), a);
        place(t, miner(t), cracked.copy(), b);
        t.assertFalse(t.getLevel().getBlockState(t.absolutePos(a)).getValue(TombstoneBlock.CRACKED), "the whole one places whole");
        t.assertTrue(t.getLevel().getBlockState(t.absolutePos(b)).getValue(TombstoneBlock.CRACKED), "the cracked one places cracked");
        ItemStack gotWhole = mine(t, a, DrekkiItems.TOMBSTONE.get()), gotCracked = mine(t, b, DrekkiItems.TOMBSTONE.get());
        t.assertTrue(ItemStack.isSameItemSameComponents(gotWhole, whole), "mined whole: the same item: " + gotWhole.getComponentsPatch());
        t.assertTrue(ItemStack.isSameItemSameComponents(gotCracked, cracked), "mined cracked: the same item: " + gotCracked.getComponentsPatch());
        t.succeed();
    }
}
