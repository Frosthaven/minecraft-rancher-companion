package dev.frosthaven.ranchercompanion.test;

import dev.frosthaven.ranchercompanion.compat.minecolonies.ColonyTestKit;
import dev.frosthaven.ranchercompanion.compat.minecolonies.stable.StableTestKit;
import dev.frosthaven.ranchercompanion.entity.DrekkiEntity;
import dev.frosthaven.ranchercompanion.ranch.Hatcheries;
import dev.frosthaven.ranchercompanion.ranch.Mentors;
import dev.frosthaven.ranchercompanion.ranch.Ranch;
import dev.frosthaven.ranchercompanion.ranch.Roster;
import dev.frosthaven.ranchercompanion.ranch.Stables;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * The Drekki Stable's mentor is its rancher colonist (0.11.2): no rancher, no mentor and no growth by mentoring; a rancher
 * at work is named on the panel and raises at the mentor rate (stage days / (stage days + 2) of travel); another rancher
 * is named at once; no drekki is set or cancelled as mentor there and one saved there before is cleared; the settings
 * still choose whom it raises.
 */
@GameTestHolder("rancher_colonies")
@PrefixGameTestTemplate(false)
public final class StableMentorTests {
    private StableMentorTests() {}

    @GameTest(template = "field", timeoutTicks = 200, batch = "stable_mentor")
    public static void theRancherIsTheStablesMentor(GameTestHelper t) {
        if (ColonyJobTests.skip(t)) return;
        MinecraftServer s = t.getLevel().getServer();
        ServerPlayer p = StableTests.player(t, "Mentor");
        Object c = StableTests.colony(t, p);
        try {
            Object b = StableTests.handStable(t, c, 1);
            BlockPos h = StableTestKit.hatchery(b);
            GlobalPos here = StableTests.at(t, h);
            t.assertTrue(Stables.shared.test(here), "setup: a stable's hatchery");
            Roster.Entry pup = SiteTests.hatch(t, p, h), mature = SiteTests.hatch(t, p, h);
            DrekkiEntity pd = Ranch.liveOf(pup.id), md = Ranch.liveOf(mature.id);
            md.setLook(3, md.line(), md.diet(), md.astral(), md.horn());
            Ranch.touch(md);
            /* no rancher: no mentor, nothing raised */
            t.assertTrue(Stables.rancherName.apply(s, here) == null && !Mentors.timePasses(s, pup), "no rancher: no mentor, no time passes");
            t.assertTrue(MentorTests.tick(pd, 100) == 0, "no rancher: the pup does not grow at home");
            /* a drekki mentor saved at the stable before 0.11.2 is cleared when asked */
            Hatcheries.get(s).site(here).mentor = mature.id;
            t.assertTrue(Mentors.of(s, here) == null && Hatcheries.get(s).get(here).mentor == null, "an old drekki mentor at a stable is cleared");
            /* no Set mentor, no Cancel at a stable */
            t.assertFalse(Mentors.set(p, here, mature.id), "no drekki is set as mentor at a stable");
            t.assertFalse(Mentors.clear(p, here), "the rancher is not cancelled");
            /* a rancher at work: named, raises at the two-days rate */
            String first = StableTestKit.rancher(b);
            var named = Stables.rancherName.apply(s, here);
            t.assertTrue(named != null && named.getString().equals(first), "the panel names the rancher: " + named);
            t.assertTrue(Mentors.timePasses(s, pup), "the rancher raises the stable's drekki");
            double days = dev.frosthaven.ranchercompanion.DrekkiConfig.STAGE_DAYS.get();
            long want = (long) (700 * days / (days + 2)), got = 0;
            for (int i = 0; i < 7; i++) got += MentorTests.tick(pd, 100);
            t.assertTrue(Math.abs(got - want) <= 1, "the rancher raises at " + days + "/" + (days + 2) + " of travel: " + got + " of 700");
            /* the settings still choose whom it raises */
            Mentors.setRaise(p, here, 0);
            t.assertFalse(Mentors.timePasses(s, pup), "settings with nothing ticked: no time passes");
            Mentors.setRaise(p, here, Mentors.ALL);
            t.assertTrue(Mentors.timePasses(s, pup), "ticked again: time passes");
            /* another rancher: named at once */
            StableTestKit.fireRanchers(b);
            t.assertTrue(Stables.rancherName.apply(s, here) == null && !Mentors.timePasses(s, pup), "the rancher fired: no mentor");
            String second = StableTestKit.rancher(b);
            named = Stables.rancherName.apply(s, here);
            t.assertTrue(named != null && named.getString().equals(second), "the new rancher is named: " + named + " (was " + first + ")");
            SiteTests.cleanUp(t, p);
            t.succeed();
        } finally { ColonyTestKit.delete((com.minecolonies.api.colony.IColony) c); }
    }
}
