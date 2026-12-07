package dev.frosthaven.ranchercompanion.test;

import dev.frosthaven.ranchercompanion.block.DrekkiBlocks;
import dev.frosthaven.ranchercompanion.block.HatcheryBlockEntity;
import dev.frosthaven.ranchercompanion.compat.minecolonies.ColonyTestKit;
import dev.frosthaven.ranchercompanion.compat.minecolonies.stable.StableReviewKit;
import dev.frosthaven.ranchercompanion.compat.minecolonies.stable.StableSelfKit;
import dev.frosthaven.ranchercompanion.compat.minecolonies.stable.StableTestKit;
import dev.frosthaven.ranchercompanion.entity.DrekkiEntity;
import dev.frosthaven.ranchercompanion.entity.DrekkiMenu;
import dev.frosthaven.ranchercompanion.item.Barding;
import dev.frosthaven.ranchercompanion.item.DrekkiItems;
import dev.frosthaven.ranchercompanion.look.Astral;
import dev.frosthaven.ranchercompanion.ranch.ColonyRules;
import dev.frosthaven.ranchercompanion.ranch.Ranch;
import dev.frosthaven.ranchercompanion.ranch.Roster;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * Colony-issued gear (Phase 3 review, finding 2): it goes back into the stable's hut when the job ends by any way and
 * whenever a player gets it, never into a player's inventory; a player taking it off is the drekki's opt-out until it is
 * hired again. Namespace rancher_colonies, run with -PcolonyTests.
 */
@GameTestHolder("rancher_colonies")
@PrefixGameTestTemplate(false)
public final class IssuedGearTests {
    private IssuedGearTests() {}

    static Item leather() { return DrekkiItems.BARDING.get(Barding.LEATHER).get(); }

    /** an employed guard of the stable wearing the colony's leather barding */
    static DrekkiEntity issuedGuard(GameTestHelper t, ServerPlayer p, Object b, Object c) {
        DrekkiEntity d = StableGearTests.drekki(t, p, StableTestKit.hatchery(b), c, 3, Astral.LUNAR, ColonyRules.GUARD);
        StableReviewKit.issue(b, d, new ItemStack(leather()));
        t.assertTrue(StableReviewKit.issued(d.bardingItem()), "the rancher's barding carries the colony mark");
        return d;
    }

    /** it wears barding now (live, or on its saved record) */
    static boolean wears(GameTestHelper t, UUID id) {
        DrekkiEntity d = Ranch.liveOf(id);
        if (d != null) return !d.bardingItem().isEmpty();
        Roster.Entry e = Ranch.roster(t.getLevel().getServer()).get(id);
        return e != null && e.save.contains("BardingItem");
    }

    /** issued gear anywhere in the player's inventory or on the cursor */
    static boolean holdsIssued(ServerPlayer p) {
        for (int i = 0; i < p.getInventory().getContainerSize(); i++) if (StableReviewKit.issued(p.getInventory().getItem(i))) return true;
        return StableReviewKit.issued(p.containerMenu.getCarried());
    }

    @GameTest(template = "field", timeoutTicks = 200, batch = "issued_job_end")
    public static void colonyGearGoesBackWhenTheJobEnds(GameTestHelper t) {
        if (ColonyJobTests.skip(t)) return;
        var l = t.getLevel();
        ServerPlayer p = StableTests.player(t, "Quartermaster");
        Object c = StableTests.colony(t, p);
        try {
            Object b = StableTests.handStable(t, c, 3);
            BlockPos h = StableTestKit.hatchery(b), other = t.absolutePos(new BlockPos(4, 1, 4));
            for (int dx = -2; dx <= 2; dx++) for (int dz = -2; dz <= 2; dz++) t.setBlock(new BlockPos(4 + dx, 0, 4 + dz), net.minecraft.world.level.block.Blocks.STONE);
            l.setBlockAndUpdate(other, DrekkiBlocks.HATCHERY.get().defaultBlockState());
            ((HatcheryBlockEntity) l.getBlockEntity(other)).claim(p.getUUID());
            UUID[] g = new UUID[4];
            for (int i = 0; i < 4; i++) g[i] = issuedGuard(t, p, b, c).drekkiId();
            Roster r = Ranch.roster(l.getServer());
            dev.frosthaven.ranchercompanion.ranch.Jobs.dismissFromColony(l.getServer(), r.get(g[0]), Component.literal("test"));  /* dismissed */
            dev.frosthaven.ranchercompanion.ranch.Checkout.returnHome(p, Ranch.liveOf(g[1]));                                      /* sent home from the job */
            Ranch.act(p, other, Ranch.Action.CHECK_IN, g[2]);  /* transferred: Transfer here and Check in both recall it (Checkout.recall) */
            Ranch.act(p, h, Ranch.Action.RELEASE, g[3]);                                                                          /* released */
            for (int i = 0; i < 3; i++) {
                Roster.Entry e = r.get(g[i]);
                t.assertTrue(e != null && e.where != Roster.Where.WORK, "drekki " + i + " is off its job (" + (e == null ? "gone" : e.where) + ")");
                t.assertFalse(wears(t, g[i]), "drekki " + i + ": the colony's barding came off with the job");
            }
            t.assertTrue(r.get(g[3]) == null, "the fourth was released");
            t.assertTrue(StableReviewKit.inHut(b, leather()) == 4, "all four barding are back in the hut, in stock (" + StableReviewKit.inHut(b, leather()) + ")");
            t.assertFalse(holdsIssued(p), "none went to a player");
            SiteTests.cleanUp(t, p);
            t.succeed();
        } finally { ColonyTestKit.delete((com.minecolonies.api.colony.IColony) c); }
    }

    @GameTest(template = "field", timeoutTicks = 200, batch = "issued_removed")
    public static void aRemovedStableTakesItsGearBack(GameTestHelper t) {
        if (ColonyJobTests.skip(t)) return;
        ServerPlayer p = StableTests.player(t, "Disbander");
        Object c = StableTests.colony(t, p);
        try {
            Object b = StableTests.handStable(t, c, 1);
            UUID id = issuedGuard(t, p, b, c).drekkiId();
            StableTestKit.destroy(b);
            Roster.Entry e = Ranch.roster(t.getLevel().getServer()).get(id);
            t.assertTrue(e.where != Roster.Where.WORK, "the stable gone: its job ended (" + e.where + ")");
            t.assertFalse(wears(t, id), "its colony barding came off");
            BlockPos hut = t.absolutePos(new BlockPos(20, 1, 20));
            boolean ground = !t.getLevel().getEntitiesOfClass(ItemEntity.class, new net.minecraft.world.phys.AABB(hut).inflate(3), x -> x.getItem().is(leather())).isEmpty();
            t.assertTrue(StableReviewKit.inHut(b, leather()) == 1 || ground, "it went into the hut, or lies where the hut stood");
            t.assertFalse(holdsIssued(p), "not to a player");
            SiteTests.cleanUp(t, p);
            t.succeed();
        } finally { ColonyTestKit.delete((com.minecolonies.api.colony.IColony) c); }
    }

    @GameTest(template = "field", timeoutTicks = 1200, batch = "issued_opt_out")
    public static void aPlayerTakingColonyGearOffOptsOut(GameTestHelper t) {
        if (ColonyJobTests.skip(t)) return;
        t.getLevel().setDayTime(1000);
        ServerPlayer p = StableTests.player(t, "OptOut");
        Object c = StableTests.colony(t, p);
        Object b = StableTests.handStable(t, c, 1);
        DrekkiEntity d = issuedGuard(t, p, b, c);
        UUID id = d.drekkiId();
        /* the drekki screen opened by the owner's click (review 3b, findings 4 and 11): the slot refuses the pickup; a
           shift-click takes it off straight back into the hut, never through the player's hands */
        dev.frosthaven.ranchercompanion.ranch.Ranch.TEST_SCREENS.add(p.getUUID());
        p.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, ItemStack.EMPTY);
        p.setShiftKeyDown(true);  /* employed: its screen opens on the sneak click */
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.post(new net.neoforged.neoforge.event.entity.player.PlayerInteractEvent.EntityInteractSpecific(p, net.minecraft.world.InteractionHand.MAIN_HAND, d, net.minecraft.world.phys.Vec3.ZERO));
        p.setShiftKeyDown(false);
        dev.frosthaven.ranchercompanion.ranch.Ranch.TEST_SCREENS.remove(p.getUUID());
        t.assertTrue(p.containerMenu instanceof DrekkiMenu dm && dm.drekki == d, "the owner's sneak click opens the drekki screen");
        DrekkiMenu menu = (DrekkiMenu) p.containerMenu;
        t.assertFalse(menu.getSlot(1).mayPickup(p), "colony barding is never picked up from the slot");
        menu.clicked(1, 0, ClickType.PICKUP, p);
        t.assertTrue(!d.bardingItem().isEmpty() && menu.getCarried().isEmpty(), "a click does not take it");
        menu.clicked(1, 0, ClickType.QUICK_MOVE, p);
        t.assertTrue(d.bardingItem().isEmpty() && !holdsIssued(p), "a shift-click took it off, not into the inventory");
        t.assertTrue(StableReviewKit.inHut(b, leather()) == 1, "into the hut (" + StableReviewKit.inHut(b, leather()) + ")");
        t.assertTrue(StableReviewKit.optedOut(b, id), "taken off by a player: that drekki's opt-out");
        /* any other way into a player's hands: from the hut's own inventory, then thrown away from the hut */
        ItemStack s = StableReviewKit.takeFromHut(b, leather());
        p.getInventory().add(s);
        StableReviewKit.sweep(p);
        t.assertTrue(!holdsIssued(p) && StableReviewKit.inHut(b, leather()) == 1, "taken from the hut: back in the hut");
        /* taken from the hut and put into a container item (a shulker box) in the same tick: the sweep finds it there */
        ItemStack boxed = StableReviewKit.takeFromHut(b, leather());
        ItemStack box = new ItemStack(net.minecraft.world.item.Items.SHULKER_BOX);
        box.set(net.minecraft.core.component.DataComponents.CONTAINER, net.minecraft.world.item.component.ItemContainerContents.fromItems(java.util.List.of(boxed)));
        p.getInventory().add(box);
        StableReviewKit.sweep(p);
        var inBox = box.get(net.minecraft.core.component.DataComponents.CONTAINER);
        t.assertTrue(inBox == null || inBox.nonEmptyStream().noneMatch(x -> x.is(leather())), "out of the shulker box");
        t.assertTrue(StableReviewKit.inHut(b, leather()) == 1, "inside a container item: back in the hut (" + StableReviewKit.inHut(b, leather()) + ")");
        ItemStack thrown = StableReviewKit.takeFromHut(b, leather());
        ItemEntity ie = new ItemEntity(t.getLevel(), p.getX(), p.getY(), p.getZ(), thrown);
        ie.setThrower(p);
        t.assertFalse(t.getLevel().addFreshEntity(ie), "thrown: it never lies on the ground");
        t.assertTrue(StableReviewKit.inHut(b, leather()) == 1, "thrown: back in the hut");
        /* the rancher works (it equips a second guard) but leaves the opted-out one bare */
        DrekkiEntity other = StableGearTests.drekki(t, p, StableTestKit.hatchery(b), c, 3, Astral.LUNAR, ColonyRules.GUARD);
        StableTestKit.stock(b, new ItemStack(leather()));
        StableSelfKit.rancher(t.getLevel(), b, new BlockPos(0, 0, 3));
        t.startSequence()
            .thenWaitUntil(() -> t.assertTrue(other.bardingItem().is(leather()), "the rancher equips the other guard (" + StableSelfKit.rancherInfo(b) + ")"))
            .thenIdle(200)
            .thenExecute(() -> {
                t.assertTrue(Ranch.liveOf(id).bardingItem().isEmpty(), "the opted-out guard stays bare");
                /* hired anew: the opt-out ends */
                var r = Ranch.roster(t.getLevel().getServer());
                dev.frosthaven.ranchercompanion.ranch.Jobs.dismissFromColony(t.getLevel().getServer(), r.get(id), Component.literal("test"));
                Ranch.act(p, StableTestKit.hatchery(b), Ranch.Action.CHECK_OUT, id);
                dev.frosthaven.ranchercompanion.ranch.Jobs.employColony(Ranch.liveOf(id), ColonyRules.GUARD, ((com.minecolonies.api.colony.IColony) c).getID(),
                    StableTests.at(t, StableTestKit.hatchery(b).offset(3, 0, 3)));
                t.assertFalse(StableReviewKit.optedOut(b, id), "hired again: no opt-out");
            })
            .thenWaitUntil(() -> t.assertTrue(Ranch.liveOf(id) != null && Ranch.liveOf(id).bardingItem().is(leather()), "hired again, it is equipped again"))
            .thenExecute(() -> { SiteTests.cleanUp(t, p); ColonyTestKit.delete((com.minecolonies.api.colony.IColony) c); })
            .thenSucceed();
    }

    /** the equip request flow (finding 10): with nothing in the hut the rancher asks the colony for the exact barding;
     *  delivered to the hut (the stand-in for the warehouse's courier), it puts it on, marked as the colony's */
    @GameTest(template = "field", timeoutTicks = 2400, batch = "issued_request")
    public static void theRancherAsksTheColonyForGear(GameTestHelper t) {
        if (ColonyJobTests.skip(t)) return;
        t.getLevel().setDayTime(1000);
        ServerPlayer p = StableTests.player(t, "Requester");
        Object c = StableTests.colony(t, p);
        Object b = StableTests.handStable(t, c, 1);
        DrekkiEntity d = StableGearTests.drekki(t, p, StableTestKit.hatchery(b), c, 3, Astral.LUNAR, ColonyRules.GUARD);
        StableSelfKit.rancher(t.getLevel(), b, new BlockPos(0, 0, 3));
        t.startSequence()
            .thenWaitUntil(() -> t.assertTrue(StableReviewKit.asked(b, StableReviewKit.gearKey(), leather()), "the rancher asks for leather barding (" + StableSelfKit.rancherInfo(b) + ")"))
            .thenExecute(() -> { t.assertTrue(d.bardingItem().isEmpty(), "nothing on before the delivery"); StableSelfKit.deliver(b, new ItemStack(leather())); })
            .thenWaitUntil(() -> t.assertTrue(d.bardingItem().is(leather()) && StableReviewKit.issued(d.bardingItem()), "delivered: it is put on, marked as the colony's (" + d.bardingItem() + ")"))
            .thenExecute(() -> { SiteTests.cleanUp(t, p); ColonyTestKit.delete((com.minecolonies.api.colony.IColony) c); })
            .thenSucceed();
    }
}
