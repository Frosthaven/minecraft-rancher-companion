package dev.frosthaven.ranchercompanion.test;

import static dev.frosthaven.ranchercompanion.ranch.Access.Group.CARE;
import static dev.frosthaven.ranchercompanion.ranch.Access.Group.MANAGE;

import dev.frosthaven.ranchercompanion.compat.minecolonies.ColonyTestKit;
import dev.frosthaven.ranchercompanion.ranch.Access;
import dev.frosthaven.ranchercompanion.ranch.AccessModes;
import dev.frosthaven.ranchercompanion.ranch.Ranch;
import dev.frosthaven.ranchercompanion.ranch.Roster;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * Follow colony permissions on a plain hatchery (spec, Permission modes per hatchery) with MineColonies loaded: offered
 * only inside a colony, the colony's ranks answer by the mapping, the owner-only rule holds, and the colony deleted
 * puts the hatchery back to Manual.
 */
@GameTestHolder("rancher_colonies")
@PrefixGameTestTemplate(false)
public final class ColonyModeTests {
    private ColonyModeTests() {}

    @GameTest(template = "field", timeoutTicks = 200, batch = "colony_mode")
    public static void aHatcheryInAColonyFollowsItsRanks(GameTestHelper t) {
        if (ColonyJobTests.skip(t)) return;
        var l = t.getLevel();
        ServerPlayer p = ColonyJobTests.player(t, "ModeOwner"), officer = ColonyJobTests.player(t, "ModeOfficer"),
            friend = ColonyJobTests.player(t, "ModeFriend"), neutral = ColonyJobTests.player(t, "ModeNeutral");
        BlockPos a = SiteTests.stable(t, new BlockPos(16, 1, 16));
        Roster.Entry e = SiteTests.hatch(t, p, a);
        t.assertTrue((AccessModes.offered(l, a, p.getUUID()) & 1 << AccessModes.COLONY) == 0, "no colony here: Follow colony is not offered (" + ColonyTestKit.colonyAt(l, a) + ")");
        t.assertFalse(AccessModes.set(l, a, p.getUUID(), AccessModes.COLONY), "and cannot be set");
        var c = ColonyTestKit.colony(l, t.absolutePos(new BlockPos(2, 1, 30)), p);
        try {
            ColonyTestKit.rank(c, officer, "officer");
            ColonyTestKit.rank(c, friend, "friend");
            t.assertTrue((AccessModes.offered(l, a, p.getUUID()) & 1 << AccessModes.COLONY) != 0, "inside the colony: offered");
            t.assertTrue(AccessModes.set(l, a, p.getUUID(), AccessModes.COLONY), "the owner sets it");
            t.assertTrue(Access.may(l.getServer(), officer.getUUID(), p.getUUID(), Roster.at(l, a), MANAGE), "an officer: Manage of the hatchery");
            for (Access.Group g : Access.Group.values()) {
                /* the default tiers (spec, Owner decides how far access goes): managers Care and Manage on the hatchery owner's drekki */
                t.assertTrue(Access.may(officer, e, g) == (g == CARE || g == MANAGE), "an officer on the owner's drekki: the first tier's defaults, " + g);
                t.assertTrue(Access.may(friend, e, g) == (g == CARE || g == MANAGE), "a friend: Care and Manage by default, " + g);
                t.assertFalse(Access.may(neutral, e, g), "a neutral player: nothing, " + g);
            }
            Ranch.act(officer, a, Ranch.Action.CHECK_OUT, e.id);
            Ranch.act(officer, a, Ranch.Action.RELEASE, e.id);
            t.assertTrue(Ranch.roster(l.getServer()).get(e.id) != null && e.where == Roster.Where.HOME, "owner-only stays the owner's in this mode");
        } finally { ColonyTestKit.delete(c); }
        GlobalPos at = Roster.at(l, a);
        t.assertTrue(AccessModes.mode(l.getServer(), at) == AccessModes.MANUAL, "the colony deleted: back to Manual");
        t.assertFalse(Access.may(officer, e, MANAGE), "and the former officer has nothing (no grant)");
        SiteTests.cleanUp(t, p);
        t.succeed();
    }

    /** the Mail group in Follow colony (spec, Mail): off by default for every tier, a tier ticked for Mail opens the owner's
     *  mail, never everyone else */
    @GameTest(template = "field", timeoutTicks = 200, batch = "colony_mode")
    public static void mailFollowsTheColonyTiers(GameTestHelper t) {
        if (ColonyJobTests.skip(t)) return;
        var l = t.getLevel();
        ServerPlayer p = ColonyJobTests.player(t, "MailOwner"), officer = ColonyJobTests.player(t, "MailOfficer"), neutral = ColonyJobTests.player(t, "MailNeutral");
        BlockPos a = SiteTests.stable(t, new BlockPos(16, 1, 16));
        SiteTests.hatch(t, p, a);
        var box = MailKit.mailboxOf(t, p, new BlockPos(13, 1, 13), a);
        var c = ColonyTestKit.colony(l, t.absolutePos(new BlockPos(2, 1, 30)), p);
        try {
            ColonyTestKit.rank(c, officer, "officer");
            t.assertTrue(AccessModes.set(l, a, p.getUUID(), AccessModes.COLONY), "Follow colony set");
            GlobalPos at = Roster.at(l, a);
            t.assertFalse(dev.frosthaven.ranchercompanion.mail.Mail.mayUse(officer, box) || dev.frosthaven.ranchercompanion.mail.Mail.mayUse(neutral, box), "the default tiers: no Mail");
            AccessModes.setTier(l.getServer(), at, 0, CARE.bit | Access.Group.MAIL.bit);
            AccessModes.setTier(l.getServer(), at, AccessModes.OPEN_TIER, Access.Group.MAIL.bit);
            t.assertTrue(dev.frosthaven.ranchercompanion.mail.Mail.mayUse(officer, box), "the managers' tier ticked for Mail: the officer opens the mail");
            t.assertFalse(dev.frosthaven.ranchercompanion.mail.Mail.mayUse(neutral, box), "everyone else never gets Mail");
        } finally { ColonyTestKit.delete(c); }
        SiteTests.cleanUp(t, p);
        t.succeed();
    }
}
