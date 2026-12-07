package dev.frosthaven.ranchercompanion.test;

import dev.frosthaven.ranchercompanion.compat.minecolonies.ColonyTestKit;
import dev.frosthaven.ranchercompanion.compat.minecolonies.stable.StableTestKit;
import dev.frosthaven.ranchercompanion.look.Astral;
import dev.frosthaven.ranchercompanion.ranch.ColonyRules;
import dev.frosthaven.ranchercompanion.ranch.Ranch;
import dev.frosthaven.ranchercompanion.ranch.Roster;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * A Drekki Stable's hatchery leaving its spot with no break (2026-12-07, Carry On in the Haven pack: the guard and courier
 * stayed employed with no base, the drekki at home stayed filed there): Carry On's sequence of calls ends the jobs and sends
 * its drekki to No hatchery at once; a block gone with no removal call at all (a section write) is caught by the stable's
 * colony tick, the net. Namespace rancher_colonies (-PcolonyTests).
 */
@GameTestHolder("rancher_colonies")
@PrefixGameTestTemplate(false)
public final class StableGoneTests {
    private StableGoneTests() {}

    static void check(GameTestHelper t, String name, boolean net) {
        if (ColonyJobTests.skip(t)) return;
        ServerPlayer p = StableTests.player(t, name);
        Object c = StableTests.colony(t, p);
        try {
            Object b = StableTests.handStable(t, c, 1);
            BlockPos h = StableTestKit.hatchery(b);
            Roster.Entry home = SiteTests.hatch(t, p, h);
            var guard = StableGearTests.drekki(t, p, h, c, 3, Astral.LUNAR, ColonyRules.GUARD);
            Roster.Entry job = Ranch.roster(t.getLevel().getServer()).get(guard.drekkiId());
            t.assertTrue(home.where == Roster.Where.HOME && job.where == Roster.Where.WORK, "setup: one at home, one employed from the stable");
            var l = t.getLevel();
            if (net) {  /* no removal call at all: the block written straight into its chunk section */
                var chunk = l.getChunkAt(h);
                l.removeBlockEntity(h);
                chunk.getSection(chunk.getSectionIndex(h.getY())).setBlockState(h.getX() & 15, h.getY() & 15, h.getZ() & 15, Blocks.AIR.defaultBlockState());
                t.assertTrue(home.where == Roster.Where.HOME, "setup: nothing told yet");
                StableTestKit.tick(b);
            } else HatcheryGoneTests.carry(t, h);
            t.assertTrue(home.where == Roster.Where.NONE, "the drekki at home: No hatchery (" + home.where + ")");
            t.assertTrue(job.where != Roster.Where.WORK, "the stable's guard: off its job (" + job.where + ")");
            SiteTests.cleanUp(t, p);
            t.succeed();
        } finally { ColonyTestKit.delete((com.minecolonies.api.colony.IColony) c); }
    }

    @GameTest(template = "field", timeoutTicks = 200, batch = "stable_gone_carry")
    public static void aCarriedStableHatcheryEndsItsJobs(GameTestHelper t) { check(t, "CarryStable", false); }

    @GameTest(template = "field", timeoutTicks = 200, batch = "stable_gone_net")
    public static void theStableTickCatchesAHatcheryGoneUntold(GameTestHelper t) { check(t, "NetStable", true); }
}
