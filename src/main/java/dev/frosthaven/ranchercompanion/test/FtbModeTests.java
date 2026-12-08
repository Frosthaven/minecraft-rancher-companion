package dev.frosthaven.ranchercompanion.test;

import static dev.frosthaven.ranchercompanion.ranch.Access.Group.CARE;
import static dev.frosthaven.ranchercompanion.ranch.Access.Group.MANAGE;

import dev.frosthaven.ranchercompanion.compat.ftb.FtbTestKit;
import dev.frosthaven.ranchercompanion.ranch.Access;
import dev.frosthaven.ranchercompanion.ranch.AccessModes;
import dev.frosthaven.ranchercompanion.ranch.Ranch;
import dev.frosthaven.ranchercompanion.ranch.Roster;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * Follow chunk permissions (spec, Permission modes per hatchery) with FTB Chunks and Teams loaded (namespace
 * rancher_ftb, run with -PftbTests): offered only on a chunk its owner's team claimed; the claim team's members all
 * four groups, its allies Care and Manage, others nothing; the owner-only rule; unclaimed, back to Manual.
 */
@GameTestHolder("rancher_ftb")
@PrefixGameTestTemplate(false)
public final class FtbModeTests {
    private FtbModeTests() {}

    static ServerPlayer player(GameTestHelper t, String name) {
        ServerPlayer p = FtbTestKit.player(t.getLevel(), name);
        p.moveTo(t.absoluteVec(new BlockPos(18, 1, 18).getCenter()));
        p.setGameMode(net.minecraft.world.level.GameType.SURVIVAL);
        return p;
    }

    @GameTest(template = "field", timeoutTicks = 200)
    public static void aClaimedChunksTeamAnswers(GameTestHelper t) {
        if (!ModList.get().isLoaded("ftbchunks") || !FtbTestKit.on()) { t.succeed(); return; }
        var l = t.getLevel();
        ServerPlayer p = player(t, "ClaimOwner"), member = player(t, "ClaimMember"), ally = player(t, "ClaimAlly"), stranger = player(t, "ClaimStranger");
        BlockPos a = SiteTests.stable(t, new BlockPos(16, 1, 16));
        Roster.Entry e = SiteTests.hatch(t, p, a);
        t.assertTrue((AccessModes.offered(l, a, p.getUUID()) & 1 << AccessModes.CHUNK) == 0, "unclaimed: Follow chunk is not offered");
        String party = FtbTestKit.party(p, member, ally);
        t.assertTrue(party == null, "a party with a member and an ally: " + party);
        String claim = FtbTestKit.claim(p, a);
        t.assertTrue(claim == null, "the owner's team claims the chunk: " + claim);
        t.assertTrue((AccessModes.offered(l, a, p.getUUID()) & 1 << AccessModes.CHUNK) != 0, "claimed by the owner's team: offered");
        t.assertTrue(AccessModes.set(l, a, p.getUUID(), AccessModes.CHUNK), "the owner sets it");
        t.assertTrue(Access.may(l.getServer(), member.getUUID(), p.getUUID(), Roster.at(l, a), Access.Group.MANAGE), "a member: Manage of the hatchery");
        for (Access.Group g : Access.Group.values()) {
            /* the default tiers: team members and allies Care and Manage on the owner's drekki */
            t.assertTrue(Access.may(member, e, g) == (g == CARE || g == Access.Group.MANAGE), "a member on the owner's drekki: the first tier's defaults, " + g);
            t.assertTrue(Access.may(ally, e, g) == (g == CARE || g == MANAGE), "an ally: Care and Manage by default, " + g);
            t.assertFalse(Access.may(stranger, e, g), "a stranger: nothing, " + g);
        }
        Ranch.act(member, a, Ranch.Action.RELEASE, e.id);
        Ranch.act(member, a, Ranch.Action.CHECK_OUT, e.id);
        t.assertTrue(Ranch.roster(l.getServer()).get(e.id) != null && e.where == Roster.Where.HOME, "the default tiers: no release, no check out");
        /* the owner's tier editor in chunk mode: allies get Take out, members lose Manage */
        p.containerMenu = new dev.frosthaven.ranchercompanion.block.HatcheryMenu(1, p.getInventory(), a, null);
        dev.frosthaven.ranchercompanion.ranch.GrantEdits.apply(p, new dev.frosthaven.ranchercompanion.net.GrantEdit(a, dev.frosthaven.ranchercompanion.net.GrantEdit.TIER, null, "", 1 << 8 | CARE.bit | Access.Group.TAKE_OUT.bit));
        dev.frosthaven.ranchercompanion.ranch.GrantEdits.apply(p, new dev.frosthaven.ranchercompanion.net.GrantEdit(a, dev.frosthaven.ranchercompanion.net.GrantEdit.TIER, null, "", 0 << 8 | CARE.bit));
        t.assertTrue(Access.may(ally, e, Access.Group.TAKE_OUT) && !Access.may(member, e, Access.Group.MANAGE) && !Access.may(stranger, e, CARE), "the edited tiers answer in chunk mode");
        Ranch.act(ally, a, Ranch.Action.CHECK_OUT, e.id);
        t.assertTrue(ally.getUUID().equals(e.holder), "an ally with Take out checks the owner's drekki out");
        Ranch.act(ally, a, Ranch.Action.CHECK_IN, null);
        t.assertTrue(e.where == Roster.Where.HOME, "and back in at the owner's hatchery");
        FtbTestKit.unclaim(p, a);
        t.assertTrue(AccessModes.mode(l.getServer(), Roster.at(l, a)) == AccessModes.MANUAL && !Access.may(member, e, CARE), "unclaimed: back to Manual");
        SiteTests.cleanUp(t, p);
        t.succeed();
    }

    /** anyone may pet (Shane, 2026-12-07): on a chunk the owner's team claimed, a stranger's pet gesture goes through FTB
     *  Chunks' cancel (the real event); a click with an item in hand stays cancelled */
    @GameTest(template = "field", timeoutTicks = 200)
    public static void aStrangerPetsOnAClaimedChunk(GameTestHelper t) {
        if (!ModList.get().isLoaded("ftbchunks") || !FtbTestKit.on()) { t.succeed(); return; }
        ServerPlayer p = player(t, "PetClaimOwner"), stranger = player(t, "PetClaimStranger");
        BlockPos a = SiteTests.stable(t, new BlockPos(16, 1, 16));
        Roster.Entry e = SiteTests.hatch(t, p, a);
        String claim = FtbTestKit.claim(p, a);
        t.assertTrue(claim == null, "the owner's team claims the chunk: " + claim);
        var d = Ranch.liveOf(e.id);
        stranger.moveTo(d.getX() + 1, d.getY(), d.getZ() + 1);
        stranger.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, net.minecraft.world.item.ItemStack.EMPTY);
        stranger.setShiftKeyDown(true);
        boolean pet = !net.neoforged.neoforge.common.NeoForge.EVENT_BUS.post(new net.neoforged.neoforge.event.entity.player.PlayerInteractEvent.EntityInteract(stranger, net.minecraft.world.InteractionHand.MAIN_HAND, d)).isCanceled();
        t.assertTrue(pet, "the pet gesture goes through the claim");
        d.interact(stranger, net.minecraft.world.InteractionHand.MAIN_HAND);
        t.assertTrue(d.life.petUntil > System.currentTimeMillis(), "and pets it");
        stranger.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.WHEAT_SEEDS));
        boolean food = !net.neoforged.neoforge.common.NeoForge.EVENT_BUS.post(new net.neoforged.neoforge.event.entity.player.PlayerInteractEvent.EntityInteract(stranger, net.minecraft.world.InteractionHand.MAIN_HAND, d)).isCanceled();
        t.assertFalse(food, "a click with food in hand stays cancelled by the claim");
        stranger.setShiftKeyDown(false);
        FtbTestKit.unclaim(p, a);
        SiteTests.cleanUp(t, p);
        t.succeed();
    }

    /** the Mail group in Follow chunk (spec, Mail): off by default, the team's tier ticked for Mail opens it, never a stranger */
    @GameTest(template = "field", timeoutTicks = 200)
    public static void mailFollowsTheChunkTiers(GameTestHelper t) {
        if (!ModList.get().isLoaded("ftbchunks") || !FtbTestKit.on()) { t.succeed(); return; }
        var l = t.getLevel();
        ServerPlayer p = player(t, "MailClaimOwner"), member = player(t, "MailClaimMember"), ally = player(t, "MailClaimAlly"), stranger = player(t, "MailClaimStranger");
        BlockPos a = SiteTests.stable(t, new BlockPos(16, 1, 16));
        SiteTests.hatch(t, p, a);
        var box = MailKit.mailboxOf(t, p, new BlockPos(13, 1, 13), a);
        t.assertTrue(FtbTestKit.party(p, member, ally) == null && FtbTestKit.claim(p, a) == null, "a team and its claim");
        t.assertTrue(AccessModes.set(l, a, p.getUUID(), AccessModes.CHUNK), "Follow chunk set");
        var at = Roster.at(l, a);
        t.assertFalse(dev.frosthaven.ranchercompanion.mail.Mail.mayUse(member, box), "the default tiers: no Mail");
        AccessModes.setTier(l.getServer(), at, 0, CARE.bit | Access.Group.MAIL.bit);
        AccessModes.setTier(l.getServer(), at, AccessModes.OPEN_TIER, Access.Group.MAIL.bit);
        t.assertTrue(dev.frosthaven.ranchercompanion.mail.Mail.mayUse(member, box) && !dev.frosthaven.ranchercompanion.mail.Mail.mayUse(stranger, box), "the team's tier ticked: a member opens the mail, a stranger never");
        FtbTestKit.unclaim(p, a);
        SiteTests.cleanUp(t, p);
        t.succeed();
    }
}
