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
        /* the drekki may stand in the next chunk (the hatchery can sit on a chunk's edge): claim its chunk too */
        BlockPos drekkiAt = d.blockPosition();
        FtbTestKit.claim(p, drekkiAt);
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
        FtbTestKit.unclaim(p, drekkiAt);
        SiteTests.cleanUp(t, p);
        t.succeed();
    }

    /** every mailbox is everyone's (0.11.2): on a chunk the owner's team claimed, a stranger's click on the owner's
     *  mailbox goes through FTB Chunks' cancel (the real event) and opens the stranger's own mail; the same click on a
     *  barrel there stays cancelled, and the stranger cannot break the mailbox */
    @GameTest(template = "field", timeoutTicks = 200)
    public static void aStrangerOpensAMailboxOnAClaimedChunk(GameTestHelper t) {
        if (!ModList.get().isLoaded("ftbchunks") || !FtbTestKit.on()) { t.succeed(); return; }
        ServerPlayer p = player(t, "MailClaimOwner");
        ServerPlayer stranger = MailKit.plain(t, "MailClaimStranger", new BlockPos(14, 1, 14));
        BlockPos a = SiteTests.stable(t, new BlockPos(16, 1, 16));
        SiteTests.hatch(t, p, a);
        var box = MailKit.mailboxOf(t, p, new BlockPos(13, 1, 13));
        t.setBlock(new BlockPos(13, 1, 15), net.minecraft.world.level.block.Blocks.BARREL);
        t.assertTrue(FtbTestKit.claim(p, a) == null, "the owner's team claims the chunk");
        /* the barrel and the mailbox may stand in the next chunk (the plot's place varies by run): claim theirs too */
        BlockPos barrelAt = t.absolutePos(new BlockPos(13, 1, 15)), boxAt = box.getBlockPos();
        FtbTestKit.claim(p, barrelAt);
        FtbTestKit.claim(p, boxAt);
        var hand = net.minecraft.world.InteractionHand.MAIN_HAND;
        java.util.function.Function<BlockPos, Boolean> click = rel -> {
            BlockPos at = t.absolutePos(rel);
            var hit = new net.minecraft.world.phys.BlockHitResult(net.minecraft.world.phys.Vec3.atCenterOf(at), net.minecraft.core.Direction.UP, at, false);
            return !net.neoforged.neoforge.common.NeoForge.EVENT_BUS.post(new net.neoforged.neoforge.event.entity.player.PlayerInteractEvent.RightClickBlock(stranger, hand, at, hit)).isCanceled();
        };
        t.assertFalse(click.apply(new BlockPos(13, 1, 15)), "the claim cancels the stranger's click on a barrel");
        t.assertTrue(click.apply(new BlockPos(13, 1, 13)), "the click on the mailbox goes through the claim");
        var m = MailKit.open(stranger, box);
        t.assertTrue(m != null && stranger.getUUID().equals(m.listOwner), "and opens the stranger's own mail");
        boolean broke = !net.neoforged.neoforge.common.NeoForge.EVENT_BUS.post(new net.neoforged.neoforge.event.level.BlockEvent.BreakEvent(t.getLevel(), box.getBlockPos(), box.getBlockState(), stranger)).isCanceled();
        t.assertFalse(broke, "the stranger cannot break it");
        FtbTestKit.unclaim(p, a);
        FtbTestKit.unclaim(p, barrelAt);
        FtbTestKit.unclaim(p, boxAt);
        MailKit.cleanUp(t, stranger);
        SiteTests.cleanUp(t, p);
        t.succeed();
    }

    /** who may build on a claimed chunk (ranch/BuildRights; 0.13.3, a named grave's text): FTB Chunks' own answer, asked
     *  directly; the team's member may, a stranger may not; on the chunk unclaimed the stranger may */
    @GameTest(template = "field", timeoutTicks = 100)
    public static void buildRightsFollowTheClaim(GameTestHelper t) {
        if (!ModList.get().isLoaded("ftbchunks") || !FtbTestKit.on()) { t.succeed(); return; }
        ServerPlayer p = player(t, "BuildClaimOwner");
        ServerPlayer stranger = MailKit.plain(t, "BuildClaimStranger", new BlockPos(14, 1, 14));
        BlockPos at = t.absolutePos(new BlockPos(16, 1, 16));
        t.assertTrue(dev.frosthaven.ranchercompanion.ranch.BuildRights.may(stranger, at), "unclaimed: the stranger may build");
        t.assertTrue(FtbTestKit.claim(p, at) == null, "the owner's team claims the chunk");
        t.assertTrue(dev.frosthaven.ranchercompanion.ranch.BuildRights.may(p, at), "claimed: its owner may build");
        t.assertFalse(dev.frosthaven.ranchercompanion.ranch.BuildRights.may(stranger, at), "claimed: the stranger may not");
        FtbTestKit.unclaim(p, at);
        t.assertTrue(dev.frosthaven.ranchercompanion.ranch.BuildRights.may(stranger, at), "unclaimed again: the stranger may");
        MailKit.cleanUp(t, stranger);
        t.succeed();
    }

    /** the Drekki Adventure Board on a hatchery that follows the claim (AdventureModeCheck): the team's tier with
     *  Adventure opens, sends and recalls; an ally's without it and a stranger are refused */
    @GameTest(template = "field", timeoutTicks = 300, batch = "ftb_board")  /* alone: its unclaim must not reach a neighbor plot's claim */
    public static void aBoardFollowsTheClaimTeam(GameTestHelper t) {
        if (!ModList.get().isLoaded("ftbchunks") || !FtbTestKit.on()) { t.succeed(); return; }
        var l = t.getLevel();
        ServerPlayer p = player(t, "BoardClaimOwner"), member = player(t, "BoardClaimMember"), ally = player(t, "BoardClaimAlly"), stranger = player(t, "BoardClaimStranger");
        BlockPos a = SiteTests.stable(t, new BlockPos(16, 1, 16));
        SiteTests.hatch(t, p, a);
        t.assertTrue(FtbTestKit.party(p, member, ally) == null, "a party with a member and an ally");
        t.assertTrue(FtbTestKit.claim(p, a) == null, "the owner's team claims the chunk");
        try {
            t.assertTrue(AccessModes.set(l, a, p.getUUID(), AccessModes.CHUNK), "the owner sets Follow chunk");
            AdventureModeCheck.run(t, p, Roster.at(l, a), new BlockPos(10, 1, 3), AccessModes.CHUNK, member, ally, stranger);
        } finally { FtbTestKit.unclaim(p, a); }
        SiteTests.cleanUp(t, p);
        t.succeed();
    }
}
