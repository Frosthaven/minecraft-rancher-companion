package dev.frosthaven.ranchercompanion.test;

import dev.frosthaven.ranchercompanion.block.DrekkiBlocks;
import dev.frosthaven.ranchercompanion.block.MailboxBlockEntity;
import dev.frosthaven.ranchercompanion.block.TroughBlock;
import dev.frosthaven.ranchercompanion.block.TroughBlockEntity;
import dev.frosthaven.ranchercompanion.compat.sophisticated.SophBags;
import dev.frosthaven.ranchercompanion.entity.DrekkiEntity;
import dev.frosthaven.ranchercompanion.mail.MailCourier;
import dev.frosthaven.ranchercompanion.ranch.Hatcheries;
import dev.frosthaven.ranchercompanion.ranch.Ranch;
import dev.frosthaven.ranchercompanion.ranch.Roster;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.GlobalPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * A mail courier's meals with Sophisticated Backpacks loaded (spec, Mail; namespace rancher_soph, run with -PsophTests):
 * the chain of every job, through the same EatGoal: its bag when the bag has a feeding upgrade, then the linked
 * hatchery's troughs while that hatchery is loaded. The courier and a Create job drekki are set up alike, both far from
 * every trough, so only the chain decides where the meal comes from.
 */
@GameTestHolder("rancher_soph")
@PrefixGameTestTemplate(false)
public final class CourierFoodTests {
    private CourierFoodTests() {}

    /* the hatchery and its trough in one corner of the 33 x 33 field, the worker 20+ blocks away (beyond a drekki's
       16-block walk to a trough), so no trough is walked to */
    private static final BlockPos HATCHERY = new BlockPos(6, 1, 6), BOX = new BlockPos(28, 1, 26);
    private static final int BAG = 4, TROUGH = 8;

    /** where a hungry worker's meal came from */
    private enum Meal { BAG, TROUGH }

    /** with a feeding upgrade the bag comes first, the trough untouched: the courier ... */
    @GameTest(template = "field", timeoutTicks = 300)
    public static void aCourierWithAFeedingBagEatsFromItFirst(GameTestHelper t) { meal(t, true, true, false, Meal.BAG); }

    /** ... as a Create job drekki in the same place */
    @GameTest(template = "field", timeoutTicks = 300)
    public static void aCreateJobWithAFeedingBagEatsFromItFirst(GameTestHelper t) { meal(t, false, true, false, Meal.BAG); }

    /** without the upgrade the bag never feeds: the linked hatchery's troughs, for the courier ... */
    @GameTest(template = "field", timeoutTicks = 300)
    public static void aCourierWithoutTheUpgradeEatsFromTheTroughs(GameTestHelper t) { meal(t, true, false, false, Meal.TROUGH); }

    /** ... as for the Create job drekki */
    @GameTest(template = "field", timeoutTicks = 300)
    public static void aCreateJobWithoutTheUpgradeEatsFromTheTroughs(GameTestHelper t) { meal(t, false, false, false, Meal.TROUGH); }

    /** its home hatchery far away, its chunk unloaded: the courier still eats from its feeding bag */
    @GameTest(template = "field", timeoutTicks = 300)
    public static void aCourierWithAnUnloadedHatcheryEatsFromItsBag(GameTestHelper t) { meal(t, true, true, true, Meal.BAG); }

    /** one hungry worker of the raw diet with beef in its bag (a feeding upgrade or none) and in the hatchery's trough;
     *  its first meal must come from the expected source */
    private static void meal(GameTestHelper t, boolean courier, boolean upgrade, boolean farHome, Meal expected) {
        if (!ModList.get().isLoaded("sophisticatedbackpacks")) { t.succeed(); return; }
        /* a fake player: Sophisticated sends its login payloads to a mock player, whose connection refuses them */
        ServerPlayer p = net.neoforged.neoforge.common.util.FakePlayerFactory.get(t.getLevel(), new com.mojang.authlib.GameProfile(java.util.UUID.randomUUID(), "CourierFood"));
        p.moveTo(t.absoluteVec(BOX.offset(0, 0, 3).getCenter()));
        BlockPos h = SiteTests.stable(t, HATCHERY);
        BlockPos trough = trough(t, p, HATCHERY.offset(2, 0, 0));
        MailboxBlockEntity box = courier ? MailKit.mailboxOf(t, p, BOX) : null;
        Roster.Entry e;
        if (courier) e = MailKit.courier(t, p, h, box, 2);
        else {
            e = SiteTests.hatch(t, p, h);
            Ranch.act(p, h, Ranch.Action.CHECK_OUT, e.id);
            Ranch.roster(t.getLevel().getServer()).move(e, Roster.Where.WORK, null);  /* on a Create seat, as WorkTests */
            DrekkiEntity c = Ranch.liveOf(e.id);
            c.setStaying(true); c.setJob(1);
            c.setAccessory(new ItemStack(dev.frosthaven.ranchercompanion.item.DrekkiItems.BAGS.get(0).get()));
            c.teleportTo(t.absolutePos(BOX).getX() + 0.5, t.absolutePos(BOX).getY(), t.absolutePos(BOX).getZ() + 2.5);
        }
        DrekkiEntity d = Ranch.liveOf(e.id);
        GlobalPos far = GlobalPos.of(t.getLevel().dimension(), t.absolutePos(BOX).offset(20000, 0, 20000));
        GlobalPos home = e.base;
        if (farHome) {
            Hatcheries.get(t.getLevel().getServer()).site(far).owner = p.getUUID();  /* an owned hatchery's record, its chunk never loaded */
            e.base = far;  /* its home hatchery there (a mailbox has no link since 0.11.2); set back before the clean up, so the
                              roster's base count stays in step */
        }
        d.setLook(2, d.line(), dev.frosthaven.ranchercompanion.FoodDiets.of(new ItemStack(Items.BEEF)).ordinal(), d.astral(), d.horn());
        if (upgrade) SophBags.installForTest(d.accessory(), "sophisticatedbackpacks:feeding_upgrade");
        d.bagStorage().insertItem(0, new ItemStack(Items.BEEF, BAG), false);
        d.getNavigation().stop();
        d.life.food = 0;
        if (courier) t.assertTrue(e.role == MailCourier.ROLE && e.base != null, "a hired courier with a home hatchery");
        String who = courier ? "the courier" : "the Create job drekki";
        t.succeedWhen(() -> {
            t.assertTrue(d.life.food > 0, who + ": not fed yet");
            int inBag = d.bagStorage().getStackInSlot(0).getCount(), inTrough = LifeTests.food(t, trough);
            Meal m = inBag < BAG ? Meal.BAG : Meal.TROUGH;
            t.assertTrue(m == expected && (inBag < BAG) != (inTrough < TROUGH), who + " ate from the " + expected + ": bag " + inBag + " of " + BAG + ", trough " + inTrough + " of " + TROUGH);
            if (farHome) { Hatcheries.get(t.getLevel().getServer()).remove(far); e.base = home; }
            MailKit.cleanUp(t, p);
        });
    }

    /** an owned trough of the raw diet by the hatchery, holding beef; returns its absolute position */
    static BlockPos trough(GameTestHelper t, ServerPlayer owner, BlockPos rel) {
        t.setBlock(rel, DrekkiBlocks.TROUGH.get().defaultBlockState().setValue(TroughBlock.FACING, Direction.WEST)
            .setValue(TroughBlock.DIET, dev.frosthaven.ranchercompanion.FoodDiets.of(new ItemStack(Items.BEEF)).ordinal() + 1));
        ((TroughBlockEntity) t.getBlockEntity(rel)).claim(owner.getUUID());
        TroughBlock.lineInsert(t.getLevel(), t.absolutePos(rel), new ItemStack(Items.BEEF, TROUGH), false);
        return t.absolutePos(rel);
    }
}
