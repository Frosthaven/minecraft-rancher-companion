package dev.frosthaven.ranchercompanion.test;

import dev.frosthaven.ranchercompanion.compat.minecolonies.ColonyTestKit;
import dev.frosthaven.ranchercompanion.compat.minecolonies.stable.StableTestKit;
import dev.frosthaven.ranchercompanion.entity.DrekkiEntity;
import dev.frosthaven.ranchercompanion.ranch.Hidden;
import dev.frosthaven.ranchercompanion.ranch.Ranch;
import dev.frosthaven.ranchercompanion.ranch.Roster;
import dev.frosthaven.ranchercompanion.ranch.Stables;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * The roster's eye at a Drekki Stable (spec, Hidden at the hatchery): a drekki living at the stable hides as at any
 * hatchery (its owner, at the stable's rules); the rancher's mentoring raises it while hidden at the mentor rate; Show
 * puts back one entity.
 */
@GameTestHolder("rancher_colonies")
@PrefixGameTestTemplate(false)
public final class StableHiddenTests {
    private StableHiddenTests() {}

    @GameTest(template = "field", timeoutTicks = 200, batch = "stable_hidden")
    public static void aStableDrekkiHidesAndTheRancherStillRaisesIt(GameTestHelper t) {
        if (ColonyJobTests.skip(t)) return;
        ServerPlayer p = StableTests.player(t, "Hider");
        Object c = StableTests.colony(t, p);
        try {
            Object b = StableTests.handStable(t, c, 1);
            BlockPos h = StableTestKit.hatchery(b);
            GlobalPos here = StableTests.at(t, h);
            t.assertTrue(Stables.shared.test(here), "setup: a stable's hatchery");
            Roster.Entry pup = SiteTests.hatch(t, p, h);
            StableTestKit.rancher(b);
            t.assertTrue(Hidden.set(p, pup.id, true), "its owner hides it at the stable");
            t.assertTrue(pup.offWorld() && Ranch.liveOf(pup.id) == null && pup.livesAt(here), "no entity, still at the stable");
            long t0 = HiddenTests.life(pup).travel;
            for (int i = 0; i < 7; i++) { HiddenTests.back(t, pup, 100); Hidden.tick(t.getLevel(), h); }
            double days = dev.frosthaven.ranchercompanion.DrekkiConfig.STAGE_DAYS.get();
            long want = (long) (700 * days / (days + 2)), got = HiddenTests.life(pup).travel - t0;
            t.assertTrue(Math.abs(got - want) <= 1, "hidden, the rancher raises it at " + days + "/" + (days + 2) + ": " + got + " of 700");
            t.assertTrue(Hidden.set(p, pup.id, false), "shown");
            Ranch.syncHatchery(t.getLevel(), h);
            Ranch.syncHatchery(t.getLevel(), h);
            long n = t.getLevel().getEntitiesOfClass(DrekkiEntity.class, new AABB(h).inflate(40), d -> pup.id.equals(d.drekkiId()) && !d.isRemoved()).size();
            t.assertTrue(n == 1, "one entity back at the stable: " + n);
            SiteTests.cleanUp(t, p);
            Hidden.clearForTest();
            t.succeed();
        } finally { ColonyTestKit.delete((com.minecolonies.api.colony.IColony) c); }
    }
}
