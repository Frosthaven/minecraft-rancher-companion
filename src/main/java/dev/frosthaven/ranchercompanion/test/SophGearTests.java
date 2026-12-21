package dev.frosthaven.ranchercompanion.test;

import dev.frosthaven.ranchercompanion.RancherCompanion;
import dev.frosthaven.ranchercompanion.entity.DrekkiEntity;
import dev.frosthaven.ranchercompanion.entity.DrekkiMenu;
import dev.frosthaven.ranchercompanion.item.DrekkiItems;
import dev.frosthaven.ranchercompanion.ranch.Ranch;
import dev.frosthaven.ranchercompanion.ranch.Roster;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.ItemStack;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * A drekki's Sophisticated backpack full of written books (0.13.3, -PsophTests): its contents live in Sophisticated's
 * own storage, so the drekki screen's bag slot stays a few bytes, and the bag still opens.
 */
@GameTestHolder("rancher_soph")
@PrefixGameTestTemplate(false)
public final class SophGearTests {
    private SophGearTests() {}

    @GameTest(template = "field", timeoutTicks = 200)
    public static void aBackpackOfBooksStaysLightAndOpens(GameTestHelper t) {
        if (!ModList.get().isLoaded("sophisticatedbackpacks")) { t.succeed(); return; }
        var reg = t.getLevel().getServer().registryAccess();
        /* a fake player: Sophisticated sends its login payloads to a mock player, whose connection refuses them */
        ServerPlayer p = net.neoforged.neoforge.common.util.FakePlayerFactory.get(t.getLevel(), new com.mojang.authlib.GameProfile(java.util.UUID.randomUUID(), "SophGear"));
        p.moveTo(t.absoluteVec(new BlockPos(8, 1, 10).getCenter()));
        BlockPos h = SiteTests.stable(t, new BlockPos(6, 1, 6));
        Roster.Entry e = SiteTests.hatch(t, p, h);
        Ranch.act(p, h, Ranch.Action.CHECK_OUT, e.id);
        DrekkiEntity d = Ranch.liveOf(e.id);
        t.assertTrue(d != null, "the drekki is out");
        d.setLook(2, d.line(), d.diet(), d.astral(), d.horn());
        d.setAccessory(new ItemStack(DrekkiItems.BAGS.get(DrekkiItems.BAGS.size() - 1).get()));
        var store = d.bagStorage();
        RandomSource r = RandomSource.create(7L);
        int books = 0;
        for (int i = 0; i < store.getSlots(); i++) if (store.insertItem(i, MailSizeTests.book(r), false).isEmpty()) books++;
        t.assertTrue(books >= 27, "books in the backpack: " + books);
        GearSizeTests.Recorder dm = new GearSizeTests.Recorder(reg);
        new DrekkiMenu(1, p.getInventory(), d).setSynchronizer(dm);
        RancherCompanion.LOG.info("[gear size] a Sophisticated backpack of {} books: the drekki screen {} B, the bag stack {} B", books, dm.max(), GearSizeTests.stack(d.accessory(), reg));
        t.assertTrue(dm.max() < 4096, "the drekki screen stays light: " + dm.max());
        /* the bag's window: the opening packet carries the bag stack (light), the menu holds the books */
        int opening = GearSizeTests.stack(d.accessory(), reg) + 5;
        var menu = dev.frosthaven.ranchercompanion.compat.sophisticated.SophBagMenu.forTest(p, d);
        long inMenu = menu.slots.stream().filter(sl -> sl.getItem().is(net.minecraft.world.item.Items.WRITTEN_BOOK)).count();
        RancherCompanion.LOG.info("[gear size] the Sophisticated bag's opening packet: about {} B; its window holds {} books", opening, inMenu);
        t.assertTrue(opening < 4096 && inMenu == books, "the bag opens with its books: " + inMenu + " of " + books);
        menu.removed(p);
        d.discard();
        t.succeed();
    }
}
