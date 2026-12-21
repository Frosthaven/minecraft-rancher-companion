package dev.frosthaven.ranchercompanion.test;

import dev.frosthaven.ranchercompanion.RancherCompanion;
import dev.frosthaven.ranchercompanion.ranch.Access;
import dev.frosthaven.ranchercompanion.ranch.AccessModes;
import dev.frosthaven.ranchercompanion.ranch.Grants;
import dev.frosthaven.ranchercompanion.ranch.Roster;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * The Drekki Adventure Board in each permission mode of its hatchery (AdventureModeCheck): Manual with grants, and the
 * two follow modes through the stand-in mode (ModeTests.StandIn) in their slots when their mods are not loaded. The real
 * modes run the same check in their own suites (ColonyModeTests, FtbModeTests).
 */
@GameTestHolder(RancherCompanion.ID)
@PrefixGameTestTemplate(false)
public final class AdventureModeTests {
    private AdventureModeTests() {}

    static final BlockPos A = new BlockPos(6, 1, 6), BOARD = new BlockPos(10, 1, 3);

    @GameTest(template = "field", batch = "adventure", timeoutTicks = 200)
    public static void manualGrantsAnswerTheBoard(GameTestHelper t) {
        ServerPlayer p = MailKit.player(t, A.offset(2, 0, 2)), with = MailKit.player(t, A.offset(3, 0, 2)), without = MailKit.player(t, A.offset(2, 0, 3)),
            open = MailKit.player(t, A.offset(3, 0, 3));
        GlobalPos h = AdventureKit.hatchery(t, p, A);
        Grants g = Grants.get(AdventureKit.s(t));
        g.add(p.getUUID(), with.getUUID(), "with", h);
        g.groups(p.getUUID(), with.getUUID(), Access.Group.CARE.bit | Access.Group.ADVENTURE.bit);
        g.add(p.getUUID(), without.getUUID(), "without", h);
        g.groups(p.getUUID(), without.getUUID(), Access.Group.CARE.bit);
        AdventureModeCheck.run(t, p, h, BOARD, AccessModes.MANUAL, with, without, open);
        g.groups(p.getUUID(), with.getUUID(), 0);
        g.groups(p.getUUID(), without.getUUID(), 0);
        t.succeed();
    }

    @GameTest(template = "field", batch = "adventure", timeoutTicks = 200)
    public static void aFollowColonyHatcheryAnswersTheBoardByTier(GameTestHelper t) { followMode(t, AccessModes.COLONY); }

    @GameTest(template = "field", batch = "adventure", timeoutTicks = 200)
    public static void aFollowChunkHatcheryAnswersTheBoardByTier(GameTestHelper t) { followMode(t, AccessModes.CHUNK); }

    /** the stand-in in the mode's slot: the first tier, the second, everyone else */
    static void followMode(GameTestHelper t, int id) {
        if (AccessModes.available(id)) { t.succeed(); return; }  /* the real mod is loaded: its own suite */
        ModeTests.StandIn mode = new ModeTests.StandIn();
        AccessModes.register(id, mode);
        try {
            ServerPlayer p = MailKit.player(t, A.offset(2, 0, 2)), with = MailKit.player(t, A.offset(3, 0, 2)), without = MailKit.player(t, A.offset(2, 0, 3)),
                open = MailKit.player(t, A.offset(3, 0, 3));
            BlockPos a = SiteTests.stable(t, A);
            SiteTests.hatch(t, p, a);
            mode.members.add(with.getUUID());
            mode.allies.add(without.getUUID());
            t.assertTrue(AccessModes.set(t.getLevel(), a, p.getUUID(), id), "the owner sets the mode");
            AdventureModeCheck.run(t, p, Roster.at(t.getLevel(), a), BOARD, id, with, without, open);
            t.succeed();
        } finally { AccessModes.register(id, null); }
    }
}
