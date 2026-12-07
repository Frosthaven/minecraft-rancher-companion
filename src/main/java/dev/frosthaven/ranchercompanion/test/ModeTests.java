package dev.frosthaven.ranchercompanion.test;

import static dev.frosthaven.ranchercompanion.ranch.Access.Group.CARE;
import static dev.frosthaven.ranchercompanion.ranch.Access.Group.MANAGE;

import dev.frosthaven.ranchercompanion.RancherCompanion;
import dev.frosthaven.ranchercompanion.ranch.Access;
import dev.frosthaven.ranchercompanion.ranch.AccessModes;
import dev.frosthaven.ranchercompanion.ranch.Grant;
import dev.frosthaven.ranchercompanion.ranch.Grants;
import dev.frosthaven.ranchercompanion.ranch.Hatcheries;
import dev.frosthaven.ranchercompanion.ranch.Ranch;
import dev.frosthaven.ranchercompanion.ranch.Roster;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * Permission modes per hatchery (spec, Permission modes per hatchery) without the mods they follow: a stand-in follow
 * mode in the chunk mode's slot (the real one needs FTB Chunks, the colony one MineColonies: their own suites test those).
 * It is offered only where its condition holds, answers by its mapping, keeps the owner-only rule, lets an All my
 * hatcheries grant still count but not a This hatchery grant, falls back to Manual when its condition ends, and a fixed
 * mode (a Drekki Stable) takes no grants at all.
 */
@GameTestHolder(RancherCompanion.ID)
@PrefixGameTestTemplate(false)
public final class ModeTests {
    private ModeTests() {}

    private static final BlockPos A = new BlockPos(6, 1, 6);

    /** a follow mode whose condition and mapping the test sets */
    static final class StandIn implements AccessModes.Mode {
        boolean on = true;
        final Set<UUID> members = new HashSet<>(), allies = new HashSet<>();
        @Override public String offer(ServerLevel l, BlockPos p, UUID owner) { return on ? "team" : null; }
        @Override public boolean holds(MinecraftServer s, GlobalPos at, UUID owner, String ref) { return on && "team".equals(ref); }
        @Override public int tier(MinecraftServer s, GlobalPos at, String ref, UUID player) {
            return members.contains(player) ? 0 : allies.contains(player) ? 1 : 2;
        }
    }

    @SuppressWarnings("removal")
    private static ServerPlayer player(GameTestHelper t) {
        ServerPlayer p = t.makeMockServerPlayerInLevel();
        p.moveTo(t.absoluteVec(A.offset(2, 0, 2).getCenter()));
        return p;
    }

    /** without MineColonies the server start sends colony drekki home; with it never (Part 2 review: an FTB check between
     *  the two branches made it run whenever FTB Chunks was absent). The colony run checks the other side. */
    @GameTest(template = "field", timeoutTicks = 20)
    public static void colonyDrekkiGoHomeAtStartOnlyWithoutMineColonies(GameTestHelper t) {
        boolean colonies = net.neoforged.fml.ModList.get().isLoaded("minecolonies");
        t.assertTrue(RancherCompanion.COLONY_GONE_CLEANUP == !colonies, "start cleanup " + RancherCompanion.COLONY_GONE_CLEANUP + " with MineColonies " + colonies);
        t.succeed();
    }

    @GameTest(template = "field", timeoutTicks = 200)
    public static void aFollowModeAnswersByItsMappingAndFallsBackToManual(GameTestHelper t) {
        if (AccessModes.available(AccessModes.CHUNK)) { t.succeed(); return; }  /* FTB Chunks loaded: its own suite */
        StandIn mode = new StandIn();
        AccessModes.register(AccessModes.CHUNK, mode);
        try {
            BlockPos a = SiteTests.stable(t, A);
            ServerPlayer p = player(t), member = player(t), ally = player(t), stranger = player(t), granted = player(t);
            MinecraftServer s = t.getLevel().getServer();
            Roster.Entry e = SiteTests.hatch(t, p, a);
            GlobalPos here = Roster.at(t.getLevel(), a);
            mode.members.add(member.getUUID());
            mode.allies.add(ally.getUUID());
            mode.on = false;
            t.assertTrue(AccessModes.offered(t.getLevel(), a, p.getUUID()) == 1, "its condition does not hold: only Manual is offered");
            t.assertFalse(AccessModes.set(t.getLevel(), a, p.getUUID(), AccessModes.CHUNK), "and cannot be chosen");
            mode.on = true;
            t.assertTrue((AccessModes.offered(t.getLevel(), a, p.getUUID()) & 1 << AccessModes.CHUNK) != 0, "its condition holds: offered");
            Grants g = Grants.get(s);
            g.add(p.getUUID(), member.getUUID(), "m", here);
            g.groups(p.getUUID(), member.getUUID(), 0);
            g.add(p.getUUID(), granted.getUUID(), "g", here);
            g.groups(p.getUUID(), granted.getUUID(), Access.Group.ALL_BITS);  /* This hatchery, everything */
            t.assertTrue(AccessModes.set(t.getLevel(), a, p.getUUID(), AccessModes.CHUNK), "the owner chooses it");
            t.assertTrue(Access.may(s, member.getUUID(), p.getUUID(), here, MANAGE) && Access.may(member, e, CARE) && Access.may(member, e, MANAGE)
                && !Access.may(member, e, Access.Group.HANDLE) && Access.may(ally, e, CARE) && Access.may(ally, e, MANAGE) && !Access.may(ally, e, Access.Group.HANDLE)
                && !Access.may(stranger, e, CARE),
                "the default tiers: members and allies Care and Manage (a friend checks in their own drekki), others nothing");
            t.assertFalse(Access.mayEgg(member, p.getUUID(), here), "an egg is never a tier's: the owner's egg stays theirs");
            t.assertFalse(Access.may(granted, e, CARE), "a This hatchery grant does not count in a follow mode");
            g.scope(p.getUUID(), granted.getUUID(), Grant.ALL, here);
            t.assertTrue(Access.may(granted, e, MANAGE), "an All my hatcheries grant still counts there");
            Ranch.act(member, a, Ranch.Action.RELEASE, e.id);
            Ranch.act(member, a, Ranch.Action.CHECK_OUT, e.id);
            t.assertTrue(Ranch.roster(s).get(e.id) != null && e.where == Roster.Where.HOME, "the default tiers: a member never releases or checks out");
            AccessModes.fix(s, here, AccessModes.CHUNK, "team");
            t.assertTrue(Access.may(granted, e, MANAGE), "a fixed mode (a Drekki Stable) counts the owner's All my hatcheries grant too (members' own lists)");
            Hatcheries.get(s).get(here).modeFixed = false;
            mode.on = false;
            t.assertTrue(AccessModes.mode(s, here) == AccessModes.MANUAL && Hatcheries.get(s).get(here).mode == AccessModes.MANUAL, "its condition ended: back to Manual");
            t.assertFalse(Access.may(member, e, CARE), "back in Manual the member has only their grant (nothing ticked)");
            SiteTests.cleanUp(t, p);
            t.succeed();
        } finally { AccessModes.register(AccessModes.CHUNK, null); }
    }
}
