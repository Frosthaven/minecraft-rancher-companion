package dev.frosthaven.ranchercompanion.test;

import static dev.frosthaven.ranchercompanion.ranch.Access.Group.BREED;
import static dev.frosthaven.ranchercompanion.ranch.Access.Group.CARE;
import static dev.frosthaven.ranchercompanion.ranch.Access.Group.HANDLE;

import dev.frosthaven.ranchercompanion.RancherCompanion;
import dev.frosthaven.ranchercompanion.block.DrekkiBlocks;
import dev.frosthaven.ranchercompanion.block.TroughBlock;
import dev.frosthaven.ranchercompanion.block.TroughBlockEntity;
import dev.frosthaven.ranchercompanion.entity.DrekkiEntity;
import dev.frosthaven.ranchercompanion.entity.DrekkiMenu;
import dev.frosthaven.ranchercompanion.life.DietPick;
import dev.frosthaven.ranchercompanion.life.Feeding;
import dev.frosthaven.ranchercompanion.life.Life;
import dev.frosthaven.ranchercompanion.look.Diet;
import dev.frosthaven.ranchercompanion.net.DrekkiNet;
import dev.frosthaven.ranchercompanion.net.LendAct;
import dev.frosthaven.ranchercompanion.ranch.Grant;
import dev.frosthaven.ranchercompanion.ranch.Ranch;
import dev.frosthaven.ranchercompanion.ranch.Roster;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.game.ServerboundContainerButtonClickPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * A pup's diet pick (spec, Pup diet pick; Shane, 2026-12-07) through the real paths: the drekki screen opened by the
 * real click, the pick sent through the server's own button packet handler, hand feeding by the real interaction, and
 * the trough filter a meal uses (Feeding.take).
 */
@GameTestHolder(RancherCompanion.ID)
@PrefixGameTestTemplate(false)
public final class PupDietTests {
    private PupDietTests() {}

    static final BlockPos A = new BlockPos(8, 1, 8);

    /** a click on a cell of the open drekki screen's selector, as the game sends it */
    static void pick(ServerPlayer p, int pick) {
        p.connection.handleContainerButtonClick(new ServerboundContainerButtonClickPacket(p.containerMenu.containerId, DietPick.BUTTON + pick));
    }

    static DrekkiEntity live(Roster.Entry e) { return Ranch.liveOf(e.id); }

    /** one food from the hand, by the real interaction: true when it ate (a meal counted) */
    static boolean handFeed(ServerPlayer p, DrekkiEntity d, ItemStack food) {
        p.closeContainer();
        d.life.food = 2;  /* room in its bar */
        d.syncLife();
        int before = java.util.Arrays.stream(d.life.meals).sum();
        p.setItemInHand(InteractionHand.MAIN_HAND, food.copy());
        d.interact(p, InteractionHand.MAIN_HAND);
        return java.util.Arrays.stream(d.life.meals).sum() > before;
    }

    /** an owner's trough of this food at dx from the hatchery, open side toward it */
    static BlockPos trough(GameTestHelper t, ServerPlayer owner, int dx, ItemStack food) {
        BlockPos rel = A.offset(dx, 0, 2);
        Diet diet = dev.frosthaven.ranchercompanion.FoodDiets.of(food);
        t.setBlock(rel, DrekkiBlocks.TROUGH.get().defaultBlockState().setValue(TroughBlock.FACING, Direction.NORTH).setValue(TroughBlock.DIET, diet.ordinal() + 1));
        ((TroughBlockEntity) t.getBlockEntity(rel)).claim(owner.getUUID());
        TroughBlock.lineInsert(t.getLevel(), t.absolutePos(rel), food, false);
        return t.absolutePos(rel);
    }

    /** grown to a Fledgling: checked out (growth is travel) with its travel just short of the stage */
    static void growSoon(ServerPlayer p, BlockPos h, Roster.Entry e) {
        PartnerReviewTests.act(p, h, Ranch.Action.CHECK_OUT, e.id);
        live(e).life.travel = Life.stageTicks(7) - 30;
    }

    @GameTest(template = "field", timeoutTicks = 200)
    public static void aRandomPupGrowsIntoWhatItAteMost(GameTestHelper t) {
        BlockPos h = SiteTests.stable(t, A);
        ServerPlayer p = PartnerReviewTests.named(t, "Rando", h);
        Roster.Entry e = SiteTests.hatch(t, p, h);
        DrekkiEntity d = live(e);
        DrekkiMenu m = PartnerReviewTests.clickDrekki(p, d);
        t.assertTrue(m != null && m.mayPickDiet(p) && DietPick.of(d) == DietPick.RANDOM, "a new pup is Random, and its owner may pick");
        for (int i = 0; i < 3; i++) t.assertTrue(handFeed(p, d, new ItemStack(Items.WHEAT_SEEDS)), "Random: seeds from the hand");
        t.assertTrue(handFeed(p, d, new ItemStack(Items.BEEF)), "Random: raw beef from the hand too");
        BlockPos raw = trough(t, p, -2, new ItemStack(Items.BEEF, 4)), root = trough(t, p, 2, new ItemStack(Items.CARROT, 4));
        t.assertTrue(Feeding.take(d, raw).is(Items.BEEF) && Feeding.take(d, root).is(Items.CARROT), "Random: any trough with food");
        growSoon(p, h, e);
        t.succeedWhen(() -> {
            t.assertTrue(live(e).stage() == 2, "grown: stage " + live(e).stage());
            t.assertTrue(live(e).diet() == Diet.SEED.ordinal(), "the diet it ate most: " + Diet.of(live(e).diet()));
            SiteTests.cleanUp(t, p);
            Ranch.TEST_SCREENS.remove(p.getUUID());
        });
    }

    @GameTest(template = "field", timeoutTicks = 200)
    public static void aPickedPupEatsOnlyItsPickAndGrowsIntoIt(GameTestHelper t) {
        BlockPos h = SiteTests.stable(t, A);
        ServerPlayer p = PartnerReviewTests.named(t, "Picker", h);
        Roster.Entry e = SiteTests.hatch(t, p, h);
        DrekkiEntity d = live(e);
        for (int i = 0; i < 3; i++) t.assertTrue(handFeed(p, d, new ItemStack(Items.BEEF)), "before the pick: raw beef");
        t.assertTrue(PartnerReviewTests.clickDrekki(p, d) != null, "its screen opens");
        pick(p, Diet.SEED.ordinal() + 1);
        t.assertTrue(DietPick.of(d) == Diet.SEED.ordinal() + 1, "picked Seed through the button packet: " + DietPick.of(d));
        t.assertTrue(DietPick.ofSave(Ranch.roster(t.getLevel().getServer()).get(e.id).save) == Diet.SEED.ordinal() + 1, "the pick is in its roster record");
        t.assertTrue(d.traitView().getInt("dietPick") == Diet.SEED.ordinal() + 1, "and in what clients are sent");
        t.assertFalse(handFeed(p, d, new ItemStack(Items.BEEF)), "raw beef from the hand is refused");
        t.assertTrue(handFeed(p, d, new ItemStack(Items.WHEAT_SEEDS)), "seeds from the hand are eaten");
        BlockPos raw = trough(t, p, -2, new ItemStack(Items.BEEF, 4)), seed = trough(t, p, 2, new ItemStack(Items.WHEAT, 4));
        t.assertTrue(Feeding.take(d, raw).isEmpty(), "a Raw trough does not feed it");
        t.assertTrue(Feeding.take(d, seed).is(Items.WHEAT), "a Seed trough does");
        growSoon(p, h, e);
        t.succeedWhen(() -> {
            DrekkiEntity g = live(e);
            t.assertTrue(g.stage() == 2, "grown: stage " + g.stage());
            t.assertTrue(g.diet() == Diet.SEED.ordinal(), "its diet is the pick, though it ate more raw: " + Diet.of(g.diet()) + " " + java.util.Arrays.toString(g.life.meals));
            SiteTests.cleanUp(t, p);
            Ranch.TEST_SCREENS.remove(p.getUUID());
        });
    }

    @GameTest(template = "field", timeoutTicks = 100)
    public static void thePickChangesAndGoesBackToRandom(GameTestHelper t) {
        BlockPos h = SiteTests.stable(t, A);
        ServerPlayer p = PartnerReviewTests.named(t, "Changer", h);
        Roster.Entry e = SiteTests.hatch(t, p, h);
        DrekkiEntity d = live(e);
        t.assertTrue(PartnerReviewTests.clickDrekki(p, d) != null, "its screen opens");
        pick(p, Diet.COOKED.ordinal() + 1);
        pick(p, Diet.ROOT.ordinal() + 1);
        t.assertTrue(DietPick.of(d) == Diet.ROOT.ordinal() + 1, "changed to Root");
        t.assertFalse(handFeed(p, d, new ItemStack(Items.COOKED_BEEF)), "the old pick's food is refused now");
        t.assertTrue(PartnerReviewTests.clickDrekki(p, d) != null, "its screen again");
        pick(p, DietPick.RANDOM);
        t.assertTrue(DietPick.of(d) == DietPick.RANDOM && d.traitView().getInt("dietPick") == 0, "back to Random");
        t.assertTrue(handFeed(p, d, new ItemStack(Items.COOKED_BEEF)) && handFeed(p, d, new ItemStack(Items.CARROT)), "Random eats any diet again");
        PartnerReviewTests.done(t, p);
    }

    @GameTest(template = "field", timeoutTicks = 100)
    public static void whoMayPick(GameTestHelper t) {
        BlockPos h = SiteTests.stable(t, A);
        ServerPlayer p = PartnerReviewTests.named(t, "Owner5", h), s = PartnerReviewTests.named(t, "Handler5", h),
            b = PartnerReviewTests.named(t, "Breeder5", h), q = PartnerReviewTests.named(t, "Borrower5", h);
        Roster.Entry e = SiteTests.hatch(t, p, h);
        var home = PartnerReviewTests.at(t, h);
        KeepTests.grant(t, p, s, Grant.ALL, home, CARE.bit | HANDLE.bit);  /* opens the screen, no Breed */
        KeepTests.grant(t, p, b, Grant.ALL, home, HANDLE.bit | BREED.bit);
        DrekkiMenu sm = PartnerReviewTests.clickDrekki(s, live(e));
        t.assertTrue(sm != null && !sm.mayPickDiet(s), "a player with Handle but not Breed opens the screen, the pick dimmed");
        pick(s, Diet.RAW.ordinal() + 1);
        t.assertTrue(DietPick.of(live(e)) == DietPick.RANDOM, "their pick is refused");
        DrekkiMenu bm = PartnerReviewTests.clickDrekki(b, live(e));
        t.assertTrue(bm != null && bm.mayPickDiet(b), "a Breed grantee may pick");
        pick(b, Diet.RAW.ordinal() + 1);
        t.assertTrue(DietPick.of(live(e)) == Diet.RAW.ordinal() + 1, "the Breed grantee picked Raw");
        t.assertTrue(PartnerReviewTests.clickDrekki(p, live(e)) != null, "the owner's screen");
        pick(p, Diet.COOKED.ordinal() + 1);
        t.assertTrue(DietPick.of(live(e)) == Diet.COOKED.ordinal() + 1, "the owner picked Cooked");
        DrekkiNet.onLend(p, new LendAct(live(e).getUUID(), LendAct.LEND, "Borrower5"));
        t.assertTrue(e.lent && q.getUUID().equals(e.holder), "lent to the borrower");
        DrekkiMenu qm = PartnerReviewTests.clickDrekki(q, live(e));
        t.assertTrue(qm != null && !qm.mayPickDiet(q), "the borrower opens its screen, the pick dimmed");
        pick(q, Diet.ROOT.ordinal() + 1);
        t.assertTrue(DietPick.of(live(e)) == Diet.COOKED.ordinal() + 1, "the borrower's pick is refused");
        PartnerReviewTests.done(t, p, s, b, q);
    }

    @GameTest(template = "field", timeoutTicks = 200)
    public static void noPickOnceTheDietIsFixed(GameTestHelper t) {
        BlockPos h = SiteTests.stable(t, A);
        ServerPlayer p = PartnerReviewTests.named(t, "Grower", h);
        Roster.Entry e = SiteTests.hatch(t, p, h);
        t.assertTrue(PartnerReviewTests.clickDrekki(p, live(e)) != null, "its screen opens");
        pick(p, Diet.ROOT.ordinal() + 1);
        growSoon(p, h, e);
        t.succeedWhen(() -> {
            DrekkiEntity g = live(e);
            t.assertTrue(g.stage() == 2 && g.diet() == Diet.ROOT.ordinal(), "grown into its pick: " + Diet.of(g.diet()));
            DrekkiMenu m = PartnerReviewTests.clickDrekki(p, g);
            t.assertTrue(m != null && !m.mayPickDiet(p) && !DietPick.open(g), "no pick on a Fledgling's screen");
            pick(p, Diet.RAW.ordinal() + 1);
            t.assertTrue(g.diet() == Diet.ROOT.ordinal() && DietPick.of(g) == DietPick.RANDOM, "a late button changes nothing: " + Diet.of(g.diet()));
            t.assertFalse(handFeed(p, g, new ItemStack(Items.BEEF)), "it eats only its own diet");
            SiteTests.cleanUp(t, p);
            Ranch.TEST_SCREENS.remove(p.getUUID());
        });
    }

    @GameTest(template = "field", timeoutTicks = 100)
    public static void anOldSaveLoadsAsRandom(GameTestHelper t) {
        BlockPos h = SiteTests.stable(t, A);
        ServerPlayer p = PartnerReviewTests.named(t, "Saver", h);
        Roster.Entry e = SiteTests.hatch(t, p, h);
        DrekkiEntity d = live(e);
        d.life.dietPick = Diet.SEED.ordinal() + 1;
        CompoundTag tag = d.saveWithoutId(new CompoundTag());
        t.assertTrue(tag.getCompound("Life").getInt("dietPick") == Diet.SEED.ordinal() + 1, "a pick is saved");
        DrekkiEntity back = new DrekkiEntity(dev.frosthaven.ranchercompanion.RancherCompanion.DREKKI.get(), t.getLevel());
        back.load(tag);
        t.assertTrue(back.life.dietPick == Diet.SEED.ordinal() + 1, "and loads");
        tag.getCompound("Life").remove("dietPick");  /* a save from before the pick */
        DrekkiEntity old = new DrekkiEntity(dev.frosthaven.ranchercompanion.RancherCompanion.DREKKI.get(), t.getLevel());
        old.load(tag);
        t.assertTrue(old.life.dietPick == DietPick.RANDOM, "an old save is Random");
        d.life.dietPick = DietPick.RANDOM;
        PartnerReviewTests.done(t, p);
    }
}
