package dev.frosthaven.ranchercompanion.test;

import dev.frosthaven.ranchercompanion.RancherCompanion;
import dev.frosthaven.ranchercompanion.entity.DrekkiEntity;
import dev.frosthaven.ranchercompanion.item.Barding;
import dev.frosthaven.ranchercompanion.item.DrekkiItems;
import dev.frosthaven.ranchercompanion.mail.MailData;
import dev.frosthaven.ranchercompanion.ranch.Access;
import dev.frosthaven.ranchercompanion.ranch.Grant;
import dev.frosthaven.ranchercompanion.ranch.Ranch;
import dev.frosthaven.ranchercompanion.ranch.Roster;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.DyedItemColor;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * A released drekki's gear (Shane, 2026-12-11: "make sure that we get their hat/storage/barding if we release them and
 * not just their hat"): its hat, its named and dyed barding, its bag with what is in it and its saddle all reach the player
 * who released it, through the real release action; with a full inventory they drop at that player's feet, none lost; a
 * partner with Owner rights gets the gear while the owner gets the release count; a refused release gives nothing.
 * Before 0.11.8 only the hat came back (dropped where the drekki stood) and the rest was deleted.
 */
@GameTestHolder(RancherCompanion.ID)
@PrefixGameTestTemplate(false)
public final class ReleaseGearTests {
    private ReleaseGearTests() {}

    static final BlockPos A = new BlockPos(8, 1, 8);
    static final int HAT = 5, COLOR = 0x3366CC;

    /** a Mature wearing all its gear: hat, a named and dyed iron barding, a saddlebag holding 7 paper, a saddle */
    static DrekkiEntity dressed(GameTestHelper t, Roster.Entry e) {
        DrekkiEntity d = Ranch.liveOf(e.id);
        d.setLook(3, d.line(), d.diet(), d.astral(), d.horn());
        ItemStack barding = new ItemStack(DrekkiItems.BARDING.get(Barding.IRON).get());
        barding.set(DataComponents.CUSTOM_NAME, Component.literal("Sunday Best"));
        barding.set(DataComponents.DYED_COLOR, new DyedItemColor(COLOR, true));
        d.setBardingItem(barding);
        d.setAccessory(new ItemStack(DrekkiItems.BAGS.get(1).get()));
        d.bagStorage().insertItem(0, new ItemStack(Items.PAPER, 7), false);
        d.setSaddle(new ItemStack(Items.SADDLE));
        d.setGear(HAT, d.barding(), d.dye());
        Ranch.touch(d);
        return d;
    }

    private static final List<Predicate<ItemStack>> GEAR = List.of(
        s -> DrekkiItems.hatIndex(s) == HAT,
        s -> s.is(DrekkiItems.BARDING.get(Barding.IRON).get()) && "Sunday Best".equals(s.getHoverName().getString())
            && s.get(DataComponents.DYED_COLOR) != null && s.get(DataComponents.DYED_COLOR).rgb() == COLOR,
        s -> s.is(DrekkiItems.BAGS.get(1).get()) && dev.frosthaven.ranchercompanion.item.Dyeing.storage(s).getStackInSlot(0).is(Items.PAPER)
            && dev.frosthaven.ranchercompanion.item.Dyeing.storage(s).getStackInSlot(0).getCount() == 7,
        s -> s.is(Items.SADDLE));
    private static final String[] NAMES = {"the hat", "the named, dyed barding", "the bag with its 7 paper", "the saddle"};

    /** which of the four this player holds (inventory) or lies near them (dropped) */
    private static List<String> missing(GameTestHelper t, ServerPlayer p, boolean dropped) {
        List<ItemStack> seen = new ArrayList<>();
        if (dropped) for (ItemEntity ie : t.getLevel().getEntitiesOfClass(ItemEntity.class, p.getBoundingBox().inflate(4))) seen.add(ie.getItem());
        else seen.addAll(p.getInventory().items);
        List<String> out = new ArrayList<>();
        for (int i = 0; i < GEAR.size(); i++) if (seen.stream().noneMatch(GEAR.get(i))) out.add(NAMES[i]);
        return out;
    }

    private static int gearHeld(ServerPlayer p) {
        int n = 0;
        for (ItemStack s : p.getInventory().items) for (var g : GEAR) if (!s.isEmpty() && g.test(s)) n++;
        return n;
    }

    @GameTest(template = "field", timeoutTicks = 100)
    public static void theReleaserGetsEveryPieceOfGear(GameTestHelper t) {
        BlockPos h = SiteTests.stable(t, A);
        ServerPlayer p = PartnerReviewTests.named(t, "ReleaseOwner", h);
        Roster.Entry e = SiteTests.hatch(t, p, h);
        dressed(t, e);
        Ranch.act(p, h, Ranch.Action.RELEASE, e.id);
        t.assertTrue(Ranch.roster(t.getLevel().getServer()).get(e.id) == null, "released");
        t.assertTrue(missing(t, p, false).isEmpty(), "in the inventory, missing: " + missing(t, p, false));
        /* a hidden drekki (no entity): the gear comes from its record */
        Roster.Entry e2 = SiteTests.hatch(t, p, h);
        dressed(t, e2);
        dev.frosthaven.ranchercompanion.ranch.Hidden.set(p, e2.id, true);
        t.assertTrue(Ranch.liveOf(e2.id) == null, "setup: hidden, no entity");
        p.getInventory().clearContent();
        Ranch.act(p, h, Ranch.Action.RELEASE, e2.id);
        t.assertTrue(missing(t, p, false).isEmpty(), "from its record, missing: " + missing(t, p, false));
        PartnerReviewTests.done(t, p);
    }

    @GameTest(template = "field", timeoutTicks = 100)
    public static void aFullInventoryDropsTheGearAtTheReleasersFeet(GameTestHelper t) {
        BlockPos h = SiteTests.stable(t, A);
        ServerPlayer p = PartnerReviewTests.named(t, "ReleaseFull", h);
        Roster.Entry e = SiteTests.hatch(t, p, h);
        dressed(t, e);
        for (int i = 0; i < p.getInventory().items.size(); i++) p.getInventory().items.set(i, new ItemStack(Items.COBBLESTONE, 64));
        Ranch.act(p, h, Ranch.Action.RELEASE, e.id);
        t.assertTrue(Ranch.roster(t.getLevel().getServer()).get(e.id) == null, "released");
        t.assertTrue(missing(t, p, true).isEmpty(), "dropped at the player's feet, missing: " + missing(t, p, true));
        for (ItemEntity ie : t.getLevel().getEntitiesOfClass(ItemEntity.class, p.getBoundingBox().inflate(4))) ie.discard();
        PartnerReviewTests.done(t, p);
    }

    @GameTest(template = "field", timeoutTicks = 100)
    public static void aPartnerWithOwnerRightsGetsTheGearTheOwnerTheCount(GameTestHelper t) {
        BlockPos h = SiteTests.stable(t, A);
        ServerPlayer p = PartnerReviewTests.named(t, "ReleaseOwnerB", h), q = PartnerReviewTests.named(t, "ReleasePartner", h),
            s = PartnerReviewTests.named(t, "ReleaseStranger", h);
        Roster.Entry e = SiteTests.hatch(t, p, h);
        dressed(t, e);
        /* refused: a stranger releases nothing and gets nothing */
        Ranch.act(s, h, Ranch.Action.RELEASE, e.id);
        t.assertTrue(Ranch.roster(t.getLevel().getServer()).get(e.id) != null && gearHeld(s) == 0 && !Ranch.liveOf(e.id).accessory().isEmpty(),
            "a refused release keeps the drekki and its gear and gives nothing");
        KeepTests.grant(t, p, q, Grant.THIS, Roster.at(t.getLevel(), h), Access.Group.OWNER.bit);
        var mail = MailData.get(t.getLevel().getServer());
        int ownerBefore = mail.releasedEver(p.getUUID()), partnerBefore = mail.releasedEver(q.getUUID());
        Ranch.act(q, h, Ranch.Action.RELEASE, e.id);
        t.assertTrue(Ranch.roster(t.getLevel().getServer()).get(e.id) == null, "the partner released it");
        t.assertTrue(missing(t, q, false).isEmpty(), "the gear went to the partner, missing: " + missing(t, q, false));
        t.assertTrue(gearHeld(p) == 0, "the owner got no gear");
        t.assertTrue(mail.releasedEver(p.getUUID()) == ownerBefore + 1 && mail.releasedEver(q.getUUID()) == partnerBefore, "the release counts for the owner");
        PartnerReviewTests.done(t, p, q, s);
    }
}
