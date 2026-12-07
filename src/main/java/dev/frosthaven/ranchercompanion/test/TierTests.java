package dev.frosthaven.ranchercompanion.test;

import static dev.frosthaven.ranchercompanion.ranch.Access.Group.CARE;
import static dev.frosthaven.ranchercompanion.ranch.Access.Group.MANAGE;
import static dev.frosthaven.ranchercompanion.ranch.Access.Group.TAKE_OUT;

import dev.frosthaven.ranchercompanion.RancherCompanion;
import dev.frosthaven.ranchercompanion.block.HatcheryMenu;
import dev.frosthaven.ranchercompanion.net.GrantEdit;
import dev.frosthaven.ranchercompanion.ranch.Access;
import dev.frosthaven.ranchercompanion.ranch.AccessModes;
import dev.frosthaven.ranchercompanion.ranch.GrantEdits;
import dev.frosthaven.ranchercompanion.ranch.Hatcheries;
import dev.frosthaven.ranchercompanion.ranch.Keep;
import dev.frosthaven.ranchercompanion.ranch.Ranch;
import dev.frosthaven.ranchercompanion.ranch.Roster;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * Editable tiers (spec, Owner decides how far access goes, rule 5) with the stand-in follow mode (ModeTests.StandIn):
 * the hatchery owner sets what each tier gets across the six groups through the window's TIER edit (a member's edit is
 * ignored); the groups apply to the owner's own drekki (Take out then checks one out, and it comes home when the tier
 * loses Take out); the edit survives a save. The FTB and colony suites run the same against the real modes.
 */
@GameTestHolder(RancherCompanion.ID)
@PrefixGameTestTemplate(false)
public final class TierTests {
    private TierTests() {}

    @GameTest(template = "field", timeoutTicks = 200)
    public static void theOwnerEditsWhatEachTierGets(GameTestHelper t) {
        if (AccessModes.available(AccessModes.CHUNK)) { t.succeed(); return; }  /* FTB Chunks loaded: its own suite */
        ModeTests.StandIn mode = new ModeTests.StandIn();
        AccessModes.register(AccessModes.CHUNK, mode);
        try {
            BlockPos a = SiteTests.stable(t, KeepTests.A);
            ServerPlayer p = KeepTests.player(t), member = KeepTests.player(t), ally = KeepTests.player(t);
            MinecraftServer s = t.getLevel().getServer();
            Roster.Entry e = SiteTests.hatch(t, p, a);
            GlobalPos here = Roster.at(t.getLevel(), a);
            mode.members.add(member.getUUID());
            mode.allies.add(ally.getUUID());
            t.assertTrue(AccessModes.set(t.getLevel(), a, p.getUUID(), AccessModes.CHUNK), "setup: the follow mode");
            p.containerMenu = new HatcheryMenu(1, p.getInventory(), a, null);
            member.containerMenu = new HatcheryMenu(2, member.getInventory(), a, null);
            GrantEdits.apply(member, new GrantEdit(a, GrantEdit.TIER, null, "", 0 << 8 | Access.Group.ALL_BITS));
            t.assertFalse(Access.may(member, e, TAKE_OUT), "a member's tier edit is ignored: only the hatchery owner edits");
            GrantEdits.apply(p, new GrantEdit(a, GrantEdit.TIER, null, "", 0 << 8 | (CARE.bit | TAKE_OUT.bit)));
            GrantEdits.apply(p, new GrantEdit(a, GrantEdit.TIER, null, "", 1 << 8 | 0));
            t.assertTrue(Access.may(member, e, TAKE_OUT) && !Access.may(s, member.getUUID(), p.getUUID(), here, MANAGE, Access.HATCHERY) && !Access.may(ally, e, CARE),
                "the edited tiers answer: members Care and Take out (no Manage now), allies nothing");
            Ranch.act(member, a, Ranch.Action.CHECK_OUT, e.id);
            t.assertTrue(member.getUUID().equals(e.holder), "the member's tier with Take out checks the owner's drekki out");
            GrantEdits.apply(p, new GrantEdit(a, GrantEdit.TIER, null, "", 0 << 8 | CARE.bit));
            t.assertTrue(e.livesAt(here) && e.holder == null, "the tier loses Take out: it comes home");
            var saved = Hatcheries.load(Hatcheries.get(s).save(new CompoundTag(), t.getLevel().registryAccess()), t.getLevel().registryAccess()).get(here);
            t.assertTrue(AccessModes.tiers(saved, AccessModes.CHUNK)[0] == CARE.bit && AccessModes.tiers(saved, AccessModes.CHUNK)[1] == 0, "the tiers survive a save");
            t.assertTrue(AccessModes.tiers(null, AccessModes.COLONY)[0] == (CARE.bit | MANAGE.bit) && AccessModes.tiers(null, AccessModes.COLONY)[1] == (CARE.bit | MANAGE.bit)
                && AccessModes.tiers(null, AccessModes.COLONY)[2] == 0, "the defaults: Care and Manage for the first two tiers, nothing for everyone else");
            /* everyone else never gets Take out or Owner rights: an All on that row, sent through the server's handler from
               the screen opened by the owner's click, keeps the rest only */
            Ranch.TEST_SCREENS.add(p.getUUID());
            p.closeContainer();
            Ranch.openHatchery(p, a);
            dev.frosthaven.ranchercompanion.net.DrekkiNet.onGrantEdit(p, new GrantEdit(a, GrantEdit.TIER, null, "", AccessModes.OPEN_TIER << 8 | Access.Group.ALL_BITS));
            Ranch.TEST_SCREENS.remove(p.getUUID());
            int open = AccessModes.tiers(Hatcheries.get(s).get(here), AccessModes.CHUNK)[AccessModes.OPEN_TIER];
            /* a tier saved before this rule with Take out and Owner rights for everyone else: read without them */
            Hatcheries.get(s).get(here).tiers[AccessModes.CHUNK] = new int[]{CARE.bit, CARE.bit, Access.Group.ALL_BITS};
            int old = AccessModes.tiers(Hatcheries.get(s).get(here), AccessModes.CHUNK)[AccessModes.OPEN_TIER];
            t.assertTrue((old & (TAKE_OUT.bit | Access.Group.OWNER.bit)) == 0, "an old saved open tier never answers Take out or Owner rights (" + old + ")");
            t.assertTrue((open & (TAKE_OUT.bit | Access.Group.OWNER.bit)) == 0 && (open & CARE.bit) != 0 && (open & MANAGE.bit) != 0,
                "everyone else: the rest ticked, never Take out or Owner rights (" + open + ")");
            Keep.recheck(s);
            SiteTests.cleanUp(t, p);
            t.succeed();
        } finally { AccessModes.register(AccessModes.CHUNK, null); }
    }
}
