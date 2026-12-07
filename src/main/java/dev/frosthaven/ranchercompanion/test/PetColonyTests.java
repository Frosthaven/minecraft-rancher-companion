package dev.frosthaven.ranchercompanion.test;

import dev.frosthaven.ranchercompanion.compat.minecolonies.ColonyTestKit;
import dev.frosthaven.ranchercompanion.compat.minecolonies.stable.StableTestKit;
import dev.frosthaven.ranchercompanion.entity.DrekkiEntity;
import dev.frosthaven.ranchercompanion.ranch.Access;
import dev.frosthaven.ranchercompanion.ranch.Ranch;
import dev.frosthaven.ranchercompanion.ranch.Roster;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** Anyone may pet (Shane, 2026-12-07): at a Drekki Stable (Follow colony) a neutral player pets the stable owner's drekki
 *  by the real interaction, and still may not hand feed it. Namespace rancher_colonies (-PcolonyTests). */
@GameTestHolder("rancher_colonies")
@PrefixGameTestTemplate(false)
public final class PetColonyTests {
    private PetColonyTests() {}

    @GameTest(template = "field", timeoutTicks = 200, batch = "stable_pet")
    public static void aNeutralPlayerPetsAStableDrekki(GameTestHelper t) {
        if (ColonyJobTests.skip(t)) return;
        ServerPlayer p = StableTests.player(t, "PetChief"), stranger = StableTests.player(t, "PetNeutral");
        Object c = StableTests.colony(t, p);
        try {
            Object b = StableTests.handStable(t, c, 1);
            Roster.Entry e = SiteTests.hatch(t, p, StableTestKit.hatchery(b));
            DrekkiEntity d = Ranch.liveOf(e.id);
            t.assertFalse(Access.may(stranger, e, Access.Group.CARE), "setup: a neutral player has no Care here");
            stranger.moveTo(d.getX() + 1, d.getY(), d.getZ() + 1);
            stranger.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
            stranger.setShiftKeyDown(true);
            d.interact(stranger, InteractionHand.MAIN_HAND);
            t.assertTrue(d.life.petUntil > System.currentTimeMillis(), "a neutral player pets it: Recently pet");
            stranger.setShiftKeyDown(false);
            d.life.food = 2; d.syncLife();
            int before = java.util.Arrays.stream(d.life.meals).sum();
            stranger.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.CARROT));
            d.interact(stranger, InteractionHand.MAIN_HAND);
            t.assertTrue(java.util.Arrays.stream(d.life.meals).sum() == before, "but does not hand feed it");
            SiteTests.cleanUp(t, p);
            t.succeed();
        } finally { ColonyTestKit.delete((com.minecolonies.api.colony.IColony) c); }
    }
}
