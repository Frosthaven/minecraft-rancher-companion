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
