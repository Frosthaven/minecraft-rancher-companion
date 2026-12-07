package dev.frosthaven.ranchercompanion.test;

import dev.frosthaven.ranchercompanion.RancherCompanion;
import dev.frosthaven.ranchercompanion.block.DrekkiBlocks;
import dev.frosthaven.ranchercompanion.block.HatcheryBlockEntity;
import dev.frosthaven.ranchercompanion.block.TroughBlock;
import dev.frosthaven.ranchercompanion.block.TroughBlockEntity;
import dev.frosthaven.ranchercompanion.block.TroughLinks;
import dev.frosthaven.ranchercompanion.entity.DrekkiEntity;
import dev.frosthaven.ranchercompanion.item.DrekkiData;
import dev.frosthaven.ranchercompanion.item.TroughUntuneRecipe;
import dev.frosthaven.ranchercompanion.life.Feeding;
import dev.frosthaven.ranchercompanion.ranch.Access;
import dev.frosthaven.ranchercompanion.ranch.Grant;
import dev.frosthaven.ranchercompanion.ranch.Grants;
import dev.frosthaven.ranchercompanion.ranch.Ranch;
import dev.frosthaven.ranchercompanion.ranch.Roster;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.CraftingBookCategory;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * Trough links (spec, Permissions, trough links and the Drekki Stable: Part 1b): a placed trough links to its owner's
 * nearest hatchery, or to the hatchery its item was tuned to (the item glows; crafting it alone clears that); a trough
 * with no hatchery of its owner stays unlinked and links once one exists, and a trough from before the links links on
 * its load; a linked trough feeds only its hatchery's drekki (and any of its owner's checked-out drekki) and opens to Care there.
 */
@GameTestHolder(RancherCompanion.ID)
@PrefixGameTestTemplate(false)
public final class TroughLinkTests {
    private TroughLinkTests() {}

    private static final BlockPos A = new BlockPos(6, 1, 6), B = new BlockPos(22, 1, 6);

    @SuppressWarnings("removal")
    private static ServerPlayer player(GameTestHelper t) {
        ServerPlayer p = t.makeMockServerPlayerInLevel();
        p.moveTo(t.absoluteVec(A.offset(2, 0, 2).getCenter()));
        return p;
    }

    private static GlobalPos at(GameTestHelper t, BlockPos abs) { return GlobalPos.of(t.getLevel().dimension(), abs); }

    /** a trough placed by a player with this item, as the game places it */
    private static TroughBlockEntity place(GameTestHelper t, ServerPlayer p, BlockPos rel, ItemStack item) {
        t.setBlock(rel, DrekkiBlocks.TROUGH.get());
        BlockPos abs = t.absolutePos(rel);
        BlockState st = t.getLevel().getBlockState(abs);
        st.getBlock().setPlacedBy(t.getLevel(), abs, st, p, item);
        return (TroughBlockEntity) t.getLevel().getBlockEntity(abs);
    }

    private static HatcheryBlockEntity be(GameTestHelper t, BlockPos abs) { return (HatcheryBlockEntity) t.getLevel().getBlockEntity(abs); }

    @GameTest(template = "field", timeoutTicks = 200)
    public static void aTroughLinksToTheNearestHatcheryOrToItsTunedOne(GameTestHelper t) {
        BlockPos a = SiteTests.stable(t, A), b = SiteTests.stable(t, B);
        ServerPlayer p = player(t), q = player(t);
        SiteTests.hatch(t, p, a);
        SiteTests.hatch(t, p, b);
        TroughBlockEntity near = place(t, p, A.offset(3, 0, 0), new ItemStack(DrekkiBlocks.TROUGH.get()));
        t.assertTrue(at(t, a).equals(near.link()), "placed: linked to its owner's nearest hatchery (" + near.link() + ")");
        ItemStack tuned = new ItemStack(DrekkiBlocks.TROUGH.get(), 2);
        TroughLinks.tune(p, be(t, b), tuned);
        t.assertTrue(tuned.has(DrekkiData.TROUGH_TUNE.get()) && Boolean.TRUE.equals(tuned.get(DataComponents.ENCHANTMENT_GLINT_OVERRIDE)), "tuned at a hatchery: it glows");
        TroughBlockEntity far = place(t, p, A.offset(3, 0, 2), tuned);
        t.assertTrue(at(t, b).equals(far.link()), "a tuned trough links to its hatchery wherever it is placed");
        var recipe = new TroughUntuneRecipe(CraftingBookCategory.MISC);
        CraftingInput alone = CraftingInput.of(1, 1, List.of(tuned));
        ItemStack out = recipe.matches(alone, t.getLevel()) ? recipe.assemble(alone, t.getLevel().registryAccess()) : ItemStack.EMPTY;
        t.assertTrue(out.is(DrekkiBlocks.TROUGH.get().asItem()) && !out.has(DrekkiData.TROUGH_TUNE.get()) && !out.has(DataComponents.ENCHANTMENT_GLINT_OVERRIDE),
            "crafted alone: untuned and no glow");
        t.assertFalse(recipe.matches(CraftingInput.of(1, 1, List.of(new ItemStack(DrekkiBlocks.TROUGH.get()))), t.getLevel()), "an untuned trough is no recipe");
        ItemStack theirs = new ItemStack(DrekkiBlocks.TROUGH.get());
        TroughLinks.tune(q, be(t, a), theirs);
        t.assertFalse(theirs.has(DrekkiData.TROUGH_TUNE.get()), "a trough tunes only to its own player's hatchery");
        SiteTests.cleanUp(t, p);
        t.succeed();
    }

    @GameTest(template = "field", timeoutTicks = 300)
    public static void anUnlinkedTroughLinksOnceAHatcheryExists(GameTestHelper t) {
        ServerPlayer p = player(t);
        TroughBlockEntity first = place(t, p, A.offset(3, 0, 0), new ItemStack(DrekkiBlocks.TROUGH.get()));
        t.assertTrue(first.link() == null, "no hatchery of its owner: unlinked");
        BlockPos a = SiteTests.stable(t, A);
        SiteTests.hatch(t, p, a);
        t.setBlock(A.offset(3, 0, 2), DrekkiBlocks.TROUGH.get());  /* a trough from before the links: an owner, no link */
        TroughBlockEntity old = (TroughBlockEntity) t.getLevel().getBlockEntity(t.absolutePos(A.offset(3, 0, 2)));
        old.claim(p.getUUID());
        old.onLoad();
        GlobalPos home = at(t, a);
        /* on its load, not by the 5 s retry: checked well before 100 ticks */
        t.runAfterDelay(5, () -> t.assertTrue(home.equals(old.link()), "a trough from before the links links on its load"));
        t.succeedWhen(() -> t.assertTrue(home.equals(first.link()) && home.equals(old.link()), "the unlinked one links once a hatchery exists"));
    }

    @GameTest(template = "field", timeoutTicks = 300)
    public static void aLinkedTroughFeedsOnlyItsHatcherysDrekki(GameTestHelper t) {
        BlockPos a = SiteTests.stable(t, A), b = SiteTests.stable(t, B);
        ServerPlayer p = player(t), q = player(t);
        Roster.Entry ea = SiteTests.hatch(t, p, a), eb = SiteTests.hatch(t, p, b);
        TroughBlockEntity tr = place(t, p, A.offset(3, 0, 0), new ItemStack(DrekkiBlocks.TROUGH.get()));
        BlockPos tp = tr.getBlockPos();
        t.getLevel().setBlockAndUpdate(tp, t.getLevel().getBlockState(tp).setValue(TroughBlock.DIET, 4));  /* Root */
        tr.put(new ItemStack(Items.CARROT, 8), false);
        DrekkiEntity da = Ranch.liveOf(ea.id), db = Ranch.liveOf(eb.id);
        t.assertTrue(at(t, a).equals(tr.link()) && da != null && db != null, "setup: linked to A, both drekki live");
        t.assertTrue(Feeding.take(db, tp).isEmpty(), "a drekki of another hatchery does not eat at a trough linked to A");
        t.assertTrue(Feeding.take(da, tp).is(Items.CARROT), "A's drekki eats there");
        Ranch.act(p, b, Ranch.Action.CHECK_OUT, eb.id);
        DrekkiEntity out = Ranch.liveOf(eb.id);
        t.assertTrue(out != null && out.isOut() && Feeding.take(out, tp).is(Items.CARROT), "a checked-out drekki eats at any trough of its owner");
        t.assertFalse(TroughLinks.mayCare(q, tr), "no grant: the trough does not open");
        Grants g = Grants.get(t.getLevel().getServer());
        g.add(p.getUUID(), q.getUUID(), "guest", at(t, b));
        g.groups(p.getUUID(), q.getUUID(), Access.Group.CARE.bit);
        t.assertFalse(TroughLinks.mayCare(q, tr), "Care at B does not open a trough linked to A");
        g.scope(p.getUUID(), q.getUUID(), Grant.THIS, at(t, a));
        t.assertTrue(TroughLinks.mayCare(q, tr), "Care at A opens and fills it");
        SiteTests.cleanUp(t, p);
        t.succeed();
    }
}
