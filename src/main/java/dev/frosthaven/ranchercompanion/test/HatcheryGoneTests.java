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
 */
@GameTestHolder(RancherCompanion.ID)
@PrefixGameTestTemplate(false)
public final class HatcheryGoneTests {
    private HatcheryGoneTests() {}

    /** Carry On's pickup: the block entity taken, then the block set to air */
    static void carry(GameTestHelper t, BlockPos abs) {
        t.getLevel().removeBlockEntity(abs);
        t.getLevel().setBlock(abs, Blocks.AIR.defaultBlockState(), 3);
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
        t.assertTrue(home.where == Roster.Where.HOME && at.equals(out.base), "setup: one at home, one out based there, an egg, a linked trough");
        switch (how) {
            case 0 -> carry(t, a);
            case 1 -> t.getLevel().destroyBlock(a, true);
            default -> { untold(t, a); t.assertTrue(home.where == Roster.Where.HOME, "setup: nothing told yet"); HatcheryGone.check(t.getLevel().getServer()); }
        }
        t.assertTrue(home.where == Roster.Where.NONE && Ranch.liveOf(home.id) == null, "the drekki at home: No hatchery, out of the world (" + home.where + ")");
        t.assertTrue(out.base == null, "the drekki out: its base cleared");
        t.assertTrue(PartnerReviewTests.at(t, b).equals(tr.link()), "the linked trough took the other hatchery at once: " + tr.link());
        long eggs = t.getLevel().getEntitiesOfClass(ItemEntity.class, new AABB(a).inflate(2), i -> i.getItem().getItem() instanceof dev.frosthaven.ranchercompanion.item.IntriguingEggItem).size();
        t.assertTrue(eggs == (how == 1 ? 1 : 0), how == 1 ? "broken: the egg dropped once (" + eggs + ")" : "carried or written over: no egg dropped here (" + eggs + ")");
        PartnerReviewTests.done(t, p);
    }

    @GameTest(template = "field", timeoutTicks = 100)
    public static void aCarriedHatcheryLetsGoAtOnce(GameTestHelper t) { gone(t, "Carrier", 0); }

    @GameTest(template = "field", timeoutTicks = 100)
    public static void aBrokenHatcheryLetsGoAtOnce(GameTestHelper t) { gone(t, "Breaker", 1); }

    @GameTest(template = "field", timeoutTicks = 100)
    public static void theNetCatchesAHatcheryGoneUntold(GameTestHelper t) { gone(t, "Untold", 2); }
}
