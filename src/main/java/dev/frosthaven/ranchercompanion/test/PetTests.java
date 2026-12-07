package dev.frosthaven.ranchercompanion.test;

import dev.frosthaven.ranchercompanion.RancherCompanion;
import dev.frosthaven.ranchercompanion.entity.DrekkiEntity;
import dev.frosthaven.ranchercompanion.ranch.Ranch;
import dev.frosthaven.ranchercompanion.ranch.Roster;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * Anyone may pet any drekki (Shane, 2026-12-07): a stranger with no grant pets (Recently pet) by the real interaction,
 * but does not hand feed; on claimed land (a stand-in claim that cancels every entity click of one player, as FTB Chunks
 * and MineColonies do) only the pet gesture goes through, nothing held in the hand.
 */
@GameTestHolder(RancherCompanion.ID)
@PrefixGameTestTemplate(false)
public final class PetTests {
    private PetTests() {}

    /** the stand-in claim: every entity click of this player is cancelled first, as a claim mod's for a visitor */
    static volatile UUID claimedFor;
    private static boolean listening;

    static synchronized void claim(UUID visitor) {
        if (!listening) {
            NeoForge.EVENT_BUS.addListener(EventPriority.HIGHEST, PlayerInteractEvent.EntityInteract.class, ev -> { if (ev.getEntity().getUUID().equals(claimedFor)) ev.setCanceled(true); });
            listening = true;
        }
        claimedFor = visitor;
    }

    /** the click as the game posts it before the entity's own interaction: true when it went through (not cancelled) */
    static boolean click(Player p, DrekkiEntity d) {
        return !NeoForge.EVENT_BUS.post(new PlayerInteractEvent.EntityInteract(p, InteractionHand.MAIN_HAND, d)).isCanceled();
    }

    static final BlockPos A = new BlockPos(8, 1, 8);

    /** the stand-in for Create's seat beside a Stock Ticker: every click on an employed drekki is cancelled (NORMAL, after
     *  DrekkiInteract's HIGH, before OwnClicks' LOWEST), as Create's handler takes it for its order screen */
    static volatile boolean seat;
    private static boolean seatListening;

    static synchronized void seat(boolean on) {
        if (!seatListening) {
            NeoForge.EVENT_BUS.addListener(EventPriority.NORMAL, PlayerInteractEvent.EntityInteractSpecific.class, ev -> {
                if (seat && ev.getTarget() instanceof DrekkiEntity d && d.job() > 0) { ev.setCanceled(true); ev.setCancellationResult(net.minecraft.world.InteractionResult.SUCCESS); }
            });
            seatListening = true;
        }
        seat = on;
    }

    /** a click on the drekki as the game sends it, through the server's own handler: INTERACT_AT (the
     *  EntityInteractSpecific event, then the entity's interactAt), then INTERACT (EntityInteract, then its interaction).
     *  A client sends the second when its own answer to the first did nothing; both are sent here, the worst case */
    static void packetClick(ServerPlayer p, DrekkiEntity d, boolean sneak) {
        p.teleportTo(d.getX() + 1.2, d.getY(), d.getZ());
        p.connection.handleInteract(net.minecraft.network.protocol.game.ServerboundInteractPacket.createInteractionPacket(d, sneak, InteractionHand.MAIN_HAND,
            new net.minecraft.world.phys.Vec3(0, d.getBbHeight() / 2, 0)));
        p.connection.handleInteract(net.minecraft.network.protocol.game.ServerboundInteractPacket.createInteractionPacket(d, sneak, InteractionHand.MAIN_HAND));
    }

    /** an empty-hand sneak click by packets: [screen opened, petted] */
    static boolean[] sneakClick(ServerPlayer p, DrekkiEntity d) {
        p.closeContainer();
        p.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
        d.life.petUntil = 0;
        packetClick(p, d, true);
        p.setShiftKeyDown(false);
        boolean screen = p.containerMenu instanceof dev.frosthaven.ranchercompanion.entity.DrekkiMenu m && m.drekki == d;
        p.closeContainer();
        return new boolean[] {screen, d.life.petUntil > System.currentTimeMillis()};
    }

    /** review finding 1: an employed drekki, clicked through the server's packet handler. Its owner (Handle) and a grantee
     *  with Handle get its screen and no pet; a stranger pets it and gets no screen; the same with a Create seat's cancel
     *  in the way. Without the fix OwnClicks let the Handle click through and the drekki's interaction petted it too */
    @GameTest(template = "field", timeoutTicks = 100)
    public static void atWorkHandleOpensTheScreenAndAnyoneElsePets(GameTestHelper t) {
        BlockPos h = SiteTests.stable(t, A);
        ServerPlayer p = PartnerReviewTests.named(t, "WorkPetOwner", h), g = PartnerReviewTests.named(t, "WorkPetHandle", h),
            s = PartnerReviewTests.named(t, "WorkPetStranger", h);
        Roster.Entry e = SiteTests.hatch(t, p, h);
        PartnerReviewTests.act(p, h, Ranch.Action.CHECK_OUT, e.id);
        DrekkiEntity d = Ranch.liveOf(e.id);
        Ranch.roster(t.getLevel().getServer()).move(e, Roster.Where.WORK, null);
        d.setStaying(true); d.setJob(1);  /* employed, as Jobs.employ leaves it */
        var grants = dev.frosthaven.ranchercompanion.ranch.Grants.get(t.getLevel().getServer());
        grants.add(p.getUUID(), g.getUUID(), "WorkPetHandle", null);
        grants.groups(p.getUUID(), g.getUUID(), dev.frosthaven.ranchercompanion.ranch.Access.Group.HANDLE.bit);
        t.assertTrue(dev.frosthaven.ranchercompanion.ranch.Access.may(g, d, dev.frosthaven.ranchercompanion.ranch.Access.Group.HANDLE)
            && !dev.frosthaven.ranchercompanion.ranch.Access.may(s, d, dev.frosthaven.ranchercompanion.ranch.Access.Group.HANDLE), "setup: the grantee has Handle, the stranger not");
        try {
            for (boolean createSeat : new boolean[] {false, true}) {
                seat(createSeat);
                String where = createSeat ? " (a Create seat's cancel)" : "";
                for (ServerPlayer handle : new ServerPlayer[] {p, g}) {
                    boolean[] r = sneakClick(handle, d);
                    t.assertTrue(r[0] && !r[1], handle.getGameProfile().getName() + ": its screen and no pet" + where + ": screen " + r[0] + ", pet " + r[1]);
                }
                boolean[] r = sneakClick(s, d);
                t.assertTrue(!r[0] && r[1], "the stranger pets it and gets no screen" + where + ": screen " + r[0] + ", pet " + r[1]);
            }
        } finally { seat(false); d.setJob(0); Ranch.roster(t.getLevel().getServer()).remove(e.id); }
        PartnerReviewTests.done(t, p, g, s);
    }

    @GameTest(template = "field", timeoutTicks = 100)
    public static void aStrangerPetsButDoesNotFeed(GameTestHelper t) {
        BlockPos h = SiteTests.stable(t, A);
        ServerPlayer p = PartnerReviewTests.named(t, "PetOwner", h), s = PartnerReviewTests.named(t, "PetStranger", h);
        Roster.Entry e = SiteTests.hatch(t, p, h);
        DrekkiEntity d = Ranch.liveOf(e.id);
        t.assertTrue(d.life.petUntil < System.currentTimeMillis(), "setup: not pet yet");
        s.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
        s.setShiftKeyDown(true);
        d.interact(s, InteractionHand.MAIN_HAND);
        t.assertTrue(d.life.petUntil > System.currentTimeMillis() && d.petLeft() > 0, "a stranger with no grant pets it: Recently pet");
        s.setShiftKeyDown(false);
        t.assertFalse(PupDietTests.handFeed(s, d, new ItemStack(Items.WHEAT_SEEDS)), "but a stranger does not hand feed it (Care)");
        t.assertTrue(PupDietTests.handFeed(p, d, new ItemStack(Items.WHEAT_SEEDS)), "its owner does");
        PartnerReviewTests.done(t, p, s);
    }

    @GameTest(template = "field", timeoutTicks = 100)
    public static void onClaimedLandOnlyThePetGoesThrough(GameTestHelper t) {
        BlockPos h = SiteTests.stable(t, A);
        ServerPlayer p = PartnerReviewTests.named(t, "ClaimPetOwner", h), s = PartnerReviewTests.named(t, "ClaimVisitor", h);
        Roster.Entry e = SiteTests.hatch(t, p, h);
        DrekkiEntity d = Ranch.liveOf(e.id);
        try {
            claim(s.getUUID());
            s.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
            s.setShiftKeyDown(true);
            t.assertTrue(click(s, d), "the pet gesture goes through the claim");
            s.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.WHEAT_SEEDS));
            t.assertFalse(click(s, d), "a sneak click with food stays cancelled");
            s.setShiftKeyDown(false);
            t.assertFalse(click(s, d), "a plain click with food stays cancelled");
            s.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.NAME_TAG));
            t.assertFalse(click(s, d), "a name tag stays cancelled");
            s.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
            t.assertFalse(click(s, d), "a plain empty-hand click (its screen, riding) stays cancelled");
        } finally { claimedFor = null; s.setShiftKeyDown(false); }
        PartnerReviewTests.done(t, p, s);
    }
}
