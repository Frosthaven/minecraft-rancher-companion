package dev.frosthaven.ranchercompanion.test;

import dev.frosthaven.ranchercompanion.RancherCompanion;
import dev.frosthaven.ranchercompanion.block.DrekkiBlocks;
import dev.frosthaven.ranchercompanion.block.TroughBlockEntity;
import dev.frosthaven.ranchercompanion.ranch.HatcheryGone;
import dev.frosthaven.ranchercompanion.ranch.Ranch;
import dev.frosthaven.ranchercompanion.ranch.Roster;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * A plain hatchery leaving its spot, every way (Shane, 2026-12-07: "that breakage of the hatchery behavior should
 * definitely be in the default non colony hatcheries too"): taken as Carry On takes it (the block entity first, then the
 * block, no break), broken (destroyBlock), or gone with no call at all (written straight into its chunk section) and
 * caught by the 5 s net. Each time at once: the drekki at home and the one out whose base it was go to No hatchery, a
 * trough linked to it takes the other hatchery near it, and the egg drops on a break but travels with a carried block.
 * A mentor there is no longer one. A breeding there ends: a break or a replacing block drops its tonic (review finding 2),
 * a carried one keeps it and gives it back once put down, its parents gone.
 */
@GameTestHolder(RancherCompanion.ID)
@PrefixGameTestTemplate(false)
public final class HatcheryGoneTests {
    private HatcheryGoneTests() {}

    /** Carry On's pickup: the block entity's save kept (returned, with the block state), the block entity taken, then the
     *  block set to air */
    static Carried carry(GameTestHelper t, BlockPos abs) {
        var l = t.getLevel();
        Carried c = new Carried(l.getBlockState(abs), l.getBlockEntity(abs).saveWithId(l.registryAccess()));
        l.removeBlockEntity(abs);
        l.setBlock(abs, Blocks.AIR.defaultBlockState(), 3);
        return c;
    }

    record Carried(net.minecraft.world.level.block.state.BlockState state, net.minecraft.nbt.CompoundTag tag) {}

    /** Carry On's placing: the block put down, then the carried save loaded into its new block entity */
    static dev.frosthaven.ranchercompanion.block.HatcheryBlockEntity putDown(GameTestHelper t, BlockPos abs, Carried c) {
        var l = t.getLevel();
        l.setBlock(abs, c.state(), 3);
        var be = (dev.frosthaven.ranchercompanion.block.HatcheryBlockEntity) l.getBlockEntity(abs);
        be.loadWithComponents(c.tag(), l.registryAccess());
        be.setChanged();
        return be;
    }

    static long items(GameTestHelper t, BlockPos abs, java.util.function.Predicate<net.minecraft.world.item.ItemStack> what) {
        return t.getLevel().getEntitiesOfClass(ItemEntity.class, new AABB(abs).inflate(3), i -> what.test(i.getItem())).stream().mapToInt(i -> i.getItem().getCount()).sum();
    }

    /** gone with no removal call: the block entity dropped and the block written into its chunk section */
    static void untold(GameTestHelper t, BlockPos abs) {
        var l = t.getLevel();
        var chunk = l.getChunkAt(abs);
        l.removeBlockEntity(abs);
        chunk.getSection(chunk.getSectionIndex(abs.getY())).setBlockState(abs.getX() & 15, abs.getY() & 15, abs.getZ() & 15, Blocks.AIR.defaultBlockState());
    }

    static final BlockPos A = new BlockPos(8, 1, 8), B = new BlockPos(24, 1, 8);

    static void gone(GameTestHelper t, String name, int how) {
        BlockPos a = SiteTests.stable(t, A), b = SiteTests.stable(t, B);
        ServerPlayer p = PartnerReviewTests.named(t, name, a);
        Roster.Entry home = SiteTests.hatch(t, p, a), out = SiteTests.hatch(t, p, a);
        var homeD = Ranch.liveOf(home.id);
        homeD.setLook(3, homeD.line(), homeD.diet(), homeD.astral(), homeD.horn());  /* a Mature at home: the hatchery's mentor */
        Ranch.touch(homeD);
        PartnerReviewTests.act(p, a, Ranch.Action.CHECK_OUT, out.id);
        var bBe = (dev.frosthaven.ranchercompanion.block.HatcheryBlockEntity) t.getLevel().getBlockEntity(b);
        bBe.claim(p.getUUID());
        dev.frosthaven.ranchercompanion.ranch.Hatcheries.get(t.getLevel().getServer()).note(bBe);  /* the player's other hatchery, as its tick records it */
        GlobalPos at = PartnerReviewTests.at(t, a);
        dev.frosthaven.ranchercompanion.ranch.Nest.putEgg(p, a, dev.frosthaven.ranchercompanion.item.CreativeEggItem.egg(1));
        BlockPos trRel = A.offset(3, 0, 0);
        t.setBlock(trRel, DrekkiBlocks.TROUGH.get());
        TroughBlockEntity tr = (TroughBlockEntity) t.getBlockEntity(trRel);
        tr.claim(p.getUUID()); tr.setLink(at);
        var server = t.getLevel().getServer();
        t.assertTrue(dev.frosthaven.ranchercompanion.ranch.Mentors.set(p, at, home.id), "setup: the Mature at home mentors");
        t.assertTrue(home.where == Roster.Where.HOME && at.equals(out.base), "setup: one at home, one out based there, an egg, a linked trough, a mentor");
        Carried carried = null;
        switch (how) {
            case 0 -> carried = carry(t, a);
            case 1 -> t.getLevel().destroyBlock(a, true);
            default -> { untold(t, a); t.assertTrue(home.where == Roster.Where.HOME, "setup: nothing told yet"); HatcheryGone.check(t.getLevel().getServer()); }
        }
        t.assertTrue(home.where == Roster.Where.NONE && Ranch.liveOf(home.id) == null, "the drekki at home: No hatchery, out of the world (" + home.where + ")");
        t.assertTrue(out.base == null, "the drekki out: its base cleared");
        t.assertTrue(PartnerReviewTests.at(t, b).equals(tr.link()), "the linked trough took the other hatchery at once: " + tr.link());
        long eggs = t.getLevel().getEntitiesOfClass(ItemEntity.class, new AABB(a).inflate(2), i -> i.getItem().getItem() instanceof dev.frosthaven.ranchercompanion.item.IntriguingEggItem).size();
        t.assertTrue(eggs == (how == 1 ? 1 : 0), how == 1 ? "broken: the egg dropped once (" + eggs + ")" : "carried or written over: no egg dropped here (" + eggs + ")");
        t.assertTrue(dev.frosthaven.ranchercompanion.ranch.Mentors.of(server, at) == null, "no mentor there any more");
        if (carried != null) {
            /* put down where it was: the egg is in it again (name, incubation), its drekki stay at No hatchery, no mentor */
            var be = putDown(t, a, carried);
            t.assertTrue(be.hasEgg() && be.owner() != null && be.owner().equals(p.getUUID()), "put down: its egg and owner came with it");
            t.assertTrue(home.where == Roster.Where.NONE && out.base == null, "its drekki are not filed back (" + home.where + ")");
            t.assertTrue(dev.frosthaven.ranchercompanion.ranch.Mentors.of(server, at) == null, "and it has no mentor");
        }
        PartnerReviewTests.done(t, p);
    }

    @GameTest(template = "field", timeoutTicks = 100)
    public static void aCarriedHatcheryLetsGoAtOnce(GameTestHelper t) { gone(t, "Carrier", 0); }

    @GameTest(template = "field", timeoutTicks = 100)
    public static void aBrokenHatcheryLetsGoAtOnce(GameTestHelper t) { gone(t, "Breaker", 1); }

    @GameTest(template = "field", timeoutTicks = 100)
    public static void theNetCatchesAHatcheryGoneUntold(GameTestHelper t) { gone(t, "Untold", 2); }

    /** a breeding at the hatchery, a tonic in it: two Matures at home paired, as Pairing.pair leaves them */
    static void breeding(GameTestHelper t, String name, int how) {
        BlockPos a = SiteTests.stable(t, A);
        ServerPlayer p = PartnerReviewTests.named(t, name, a);
        Roster r = Ranch.roster(t.getLevel().getServer());
        Roster.Entry ea = SiteTests.hatch(t, p, a), eb = SiteTests.hatch(t, p, a);
        for (Roster.Entry e : new Roster.Entry[] {ea, eb}) { var d = Ranch.liveOf(e.id); d.setLook(3, d.line(), d.diet(), d.astral(), d.horn()); Ranch.touch(d); }
        var be = (dev.frosthaven.ranchercompanion.block.HatcheryBlockEntity) t.getLevel().getBlockEntity(a);
        var tonic = new net.minecraft.world.item.ItemStack(dev.frosthaven.ranchercompanion.item.DrekkiItems.TONICS.get(3).get());
        long now = Roster.now(t.getLevel().getServer());
        be.startBreeding(ea.id, eb.id, now, tonic);
        r.startBreeding(ea, now); r.startBreeding(eb, now);
        java.util.function.Predicate<net.minecraft.world.item.ItemStack> isTonic = i -> i.is(tonic.getItem());
        switch (how) {
            case 0 -> {
                Carried c = carry(t, a);
                t.assertTrue(items(t, a, isTonic) == 0 && c.tag().contains("BreedTonic"), "carried: no tonic dropped, it is in the carried block");
                t.assertTrue(ea.breedUntil == 0 && eb.breedUntil == 0 && ea.where == Roster.Where.NONE, "the parents' breeding ended, at No hatchery");
                var put = putDown(t, a, c);
                /* put down: its parents are gone, so its next breeding second ends it and the tonic comes back */
                t.succeedWhen(() -> {
                    t.assertTrue(!put.breeding() && items(t, a, isTonic) == 1, "put down: the breeding ended and the tonic came back once (" + items(t, a, isTonic) + ")");
                    SiteTests.cleanUp(t, p); Ranch.TEST_SCREENS.remove(p.getUUID());
                });
                return;
            }
            case 1 -> t.getLevel().destroyBlock(a, true);
            default -> t.getLevel().setBlock(a, Blocks.STONE.defaultBlockState(), 3);  /* /setblock, a builder, another mod's block */
        }
        t.assertTrue(items(t, a, isTonic) == 1, (how == 1 ? "broken" : "replaced") + ": the tonic dropped once (" + items(t, a, isTonic) + ")");
        t.assertTrue(ea.breedUntil == 0 && eb.breedUntil == 0, "the parents' breeding ended");
        PartnerReviewTests.done(t, p);
    }

    @GameTest(template = "field", timeoutTicks = 100)
    public static void aCarriedBreedingKeepsItsTonicUntilPutDown(GameTestHelper t) { breeding(t, "BreedCarrier", 0); }

    @GameTest(template = "field", timeoutTicks = 100)
    public static void aBrokenBreedingDropsItsTonic(GameTestHelper t) { breeding(t, "BreedBreaker", 1); }

    @GameTest(template = "field", timeoutTicks = 100)
    public static void aReplacedBreedingDropsItsTonic(GameTestHelper t) { breeding(t, "BreedReplacer", 2); }
}
