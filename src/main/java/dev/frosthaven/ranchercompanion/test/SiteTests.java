package dev.frosthaven.ranchercompanion.test;

import dev.frosthaven.ranchercompanion.RancherCompanion;
import dev.frosthaven.ranchercompanion.block.DrekkiBlocks;
import dev.frosthaven.ranchercompanion.block.HatcheryBlockEntity;
import dev.frosthaven.ranchercompanion.block.HatcheryMenu;
import dev.frosthaven.ranchercompanion.entity.DrekkiEntity;
import dev.frosthaven.ranchercompanion.item.CreativeEggItem;
import dev.frosthaven.ranchercompanion.item.DrekkiData;
import dev.frosthaven.ranchercompanion.net.HatcheryEdit;
import dev.frosthaven.ranchercompanion.net.HatcherySites;
import dev.frosthaven.ranchercompanion.net.HatcheryView;
import dev.frosthaven.ranchercompanion.ranch.Hatcheries;
import dev.frosthaven.ranchercompanion.ranch.Ranch;
import dev.frosthaven.ranchercompanion.ranch.Roster;
import dev.frosthaven.ranchercompanion.ranch.Sites;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * The hatchery picker (spec, Checkout: the hatchery picker; Shane, 2026-11-28): two hatcheries 16 blocks apart on the
 * field, the screen open at B. Each place lists only its own drekki; another hatchery's nest is shown and shut; Transfer
 * here moves a drekki over (and stops at the cap); a broken hatchery's drekki are under No hatchery and come over too;
 * naming a drekki and a hatchery, and a rename that waits for an unloaded hatchery.
 */
@GameTestHolder(RancherCompanion.ID)
@PrefixGameTestTemplate(false)
public final class SiteTests {
    private SiteTests() {}

    private static final BlockPos A = new BlockPos(6, 1, 6), B = new BlockPos(22, 1, 6);

    static BlockPos stable(GameTestHelper t, BlockPos h) {
        for (int x = -6; x <= 6; x++) for (int z = -6; z <= 6; z++) t.setBlock(h.offset(x, -1, z), Blocks.STONE);
        t.setBlock(h, DrekkiBlocks.HATCHERY.get());
        for (int dx = -1; dx <= 1; dx++) for (int dz = -1; dz <= 1; dz++) t.setBlock(h.offset(dx, 4, dz), Blocks.OAK_PLANKS);
        t.setBlock(h.offset(-3, 0, -3), Blocks.TORCH);
        return t.absolutePos(h);
    }

    /** the player at B with B's screen open (the menu the picker's actions need) */
    private static ServerPlayer atB(GameTestHelper t, BlockPos b) {
        ServerPlayer p = t.makeMockServerPlayerInLevel();
        p.moveTo(t.absoluteVec(B.offset(2, 0, 2).getCenter()));
        p.containerMenu = new HatcheryMenu(1, p.getInventory(), b, null);
        return p;
    }

    private static HatcheryMenu menu(ServerPlayer p) { return (HatcheryMenu) p.containerMenu; }

    private static HatcheryBlockEntity be(GameTestHelper t, BlockPos abs) { return (HatcheryBlockEntity) t.getLevel().getBlockEntity(abs); }

    static Roster.Entry hatch(GameTestHelper t, ServerPlayer p, BlockPos h) {
        dev.frosthaven.ranchercompanion.ranch.Nest.putEgg(p, h, CreativeEggItem.egg(4));
        dev.frosthaven.ranchercompanion.ranch.Nest.hatch(p, h);
        List<Roster.Entry> mine = Ranch.roster(t.getLevel().getServer()).of(p.getUUID());
        return mine.get(mine.size() - 1);
    }

    private static List<String> names(HatcheryView v) { return v.rows().stream().map(r -> r.id().toString()).toList(); }

    static void cleanUp(GameTestHelper t, ServerPlayer p) {
        Roster r = Ranch.roster(t.getLevel().getServer());
        for (Roster.Entry e : r.of(p.getUUID())) { DrekkiEntity d = Ranch.liveOf(e.id); if (d != null) d.discard(); r.remove(e.id); }
    }

    @GameTest(template = "field")
    public static void eachPlaceListsItsOwnAndTransferBringsOneHere(GameTestHelper t) {
        BlockPos a = stable(t, A), b = stable(t, B);
        ServerPlayer p = atB(t, b);
        Roster.Entry e = hatch(t, p, a);
        GlobalPos ga = Roster.at(t.getLevel(), a), gb = Roster.at(t.getLevel(), b);
        HatcheryView here = HatcheryView.of(p, be(t, b));
        t.assertTrue(here.rows().isEmpty(), "B's roster lists none of A's drekki: " + names(here));
        HatcherySites list = Sites.places(p, be(t, b));
        t.assertTrue(list.places().size() == 2 && list.places().get(0).here() && gb.equals(list.places().get(0).at()) && ga.equals(list.places().get(1).at()),
            "the picker lists B (here) first, then A: " + list.places());
        t.assertTrue(list.shown() == 0 && !list.remote(), "the screen shows B at first");

        Sites.edit(p, new HatcheryEdit(b, HatcheryEdit.VIEW, ga, null, ""));
        HatcheryView there = HatcheryView.of(p, be(t, b));
        t.assertTrue(there.rows().size() == 1 && there.rows().get(0).id().equals(e.id) && there.rows().get(0).where() == HatcheryView.HERE, "A's place lists its drekki");
        t.assertTrue(there.pairBlock().equals("pair.remote"), "no pairing from B for A's drekki");
        t.assertFalse(menu(p).clickMenuButton(p, 1) || menu(p).breeding, "no Breeding tab while A shows");
        t.assertTrue(Sites.places(p, be(t, b)).remote(), "the list says another place shows");

        Sites.edit(p, new HatcheryEdit(b, HatcheryEdit.TRANSFER, null, e.id, ""));
        t.assertTrue(e.livesAt(gb), "transferred: it lives at B");
        t.assertTrue(Ranch.roster(t.getLevel().getServer()).kin(e) == 0 && gb.equals(e.base), "its base is B now");
        t.runAfterDelay(2, () -> {
            DrekkiEntity d = Ranch.liveOf(e.id);
            t.assertTrue(d != null && d.blockPosition().closerThan(b, 6), "it stands at B");
            t.assertTrue(HatcheryView.of(p, be(t, b)).rows().isEmpty(), "A's place has none left");
            menu(p).viewing = null;
            t.assertTrue(HatcheryView.of(p, be(t, b)).rows().size() == 1, "B's place lists it");
            cleanUp(t, p);
            t.succeed();
        });
    }

    @GameTest(template = "field")
    public static void transferStopsAtTheCap(GameTestHelper t) {
        BlockPos a = stable(t, A), b = stable(t, B);
        ServerPlayer p = atB(t, b);
        Roster r = Ranch.roster(t.getLevel().getServer());
        Roster.Entry e = hatch(t, p, a);
        GlobalPos gb = Roster.at(t.getLevel(), b);
        List<UUID> filler = new ArrayList<>();
        for (int i = 0; i < HatcheryBlockEntity.CAP; i++) { UUID id = UUID.randomUUID(); filler.add(id); r.add(id, UUID.randomUUID(), new CompoundTag(), Roster.Where.HOME, gb); }
        Sites.edit(p, new HatcheryEdit(b, HatcheryEdit.TRANSFER, null, e.id, ""));
        boolean stayed = e.livesAt(Roster.at(t.getLevel(), a));
        for (UUID id : filler) r.remove(id);
        t.assertTrue(stayed, "a full hatchery takes no transfer");
        cleanUp(t, p);
        t.succeed();
    }

    @GameTest(template = "field")
    public static void aRemoteNestIsShownAndShut(GameTestHelper t) {
        BlockPos a = stable(t, A), b = stable(t, B);
        ServerPlayer p = atB(t, b);
        hatch(t, p, a);
        dev.frosthaven.ranchercompanion.ranch.Nest.putEgg(p, a, CreativeEggItem.egg(2));
        GlobalPos ga = Roster.at(t.getLevel(), a);
        Sites.edit(p, new HatcheryEdit(b, HatcheryEdit.VIEW, ga, null, ""));
        HatcheryView v = HatcheryView.of(p, be(t, b));
        t.assertTrue(!v.egg().isEmpty() && !v.ready(), "A's egg shows, not Ready");
        Long shown = v.egg().get(DrekkiData.INCUBATION.get());
        Hatcheries.Site site = Hatcheries.get(t.getLevel().getServer()).get(ga);
        t.assertTrue(site != null && !site.egg.isEmpty() && Math.abs(site.incubation(t.getLevel().getServer()) - shown) <= 2,
            "the saved copy counts the same incubation as the hatchery: " + (site == null ? "none" : site.incubation(t.getLevel().getServer())) + " vs " + shown);
        HatcheryMenu m = menu(p);
        t.assertFalse(m.slots.get(HatcheryMenu.NEST).mayPickup(p), "the nest slot is shut while A shows");
        t.assertFalse(m.slots.get(HatcheryMenu.NEST).mayPlace(CreativeEggItem.egg(1)), "nothing goes in while A shows");
        t.assertTrue(be(t, a).hasEgg(), "A's egg stays in A");
        be(t, a).takeEgg();
        cleanUp(t, p);
        t.succeed();
    }

    @GameTest(template = "field")
    public static void noHatcheryIsListedAndTransfers(GameTestHelper t) {
        BlockPos a = stable(t, A), b = stable(t, B);
        ServerPlayer p = atB(t, b);
        Roster.Entry e = hatch(t, p, a);
        t.assertTrue(Sites.places(p, be(t, b)).places().stream().noneMatch(HatcherySites.Place::none), "no No hatchery while every drekki has one");
        t.setBlock(A, Blocks.AIR);
        Ranch.hatcheryBroken(t.getLevel(), a);
        t.assertTrue(e.where == Roster.Where.NONE, "A broke: its drekki has no hatchery");
        HatcherySites list = Sites.places(p, be(t, b));
        HatcherySites.Place last = list.places().get(list.places().size() - 1);
        t.assertTrue(list.places().size() == 2 && last.none() && last.count() == 1, "the picker ends with No hatchery (1): " + list.places());
        Sites.edit(p, new HatcheryEdit(b, HatcheryEdit.VIEW, null, null, ""));
        HatcheryView v = HatcheryView.of(p, be(t, b));
        t.assertTrue(v.rows().size() == 1 && v.rows().get(0).where() == HatcheryView.NO_HATCHERY && v.pairBlock().equals("pair.none"), "No hatchery lists it");
        Ranch.act(p, b, Ranch.Action.CHECK_OUT, e.id);
        t.assertTrue(e.where == Roster.Where.NONE, "no check out from No hatchery: it needs a hatchery first");
        Sites.edit(p, new HatcheryEdit(b, HatcheryEdit.TRANSFER, null, e.id, ""));
        t.assertTrue(e.livesAt(Roster.at(t.getLevel(), b)), "transferred from No hatchery");
        t.assertTrue(Sites.places(p, be(t, b)).places().size() == 1, "No hatchery is gone from the picker once empty");
        cleanUp(t, p);
        t.succeed();
    }

    @GameTest(template = "field")
    public static void namesADrekkiAndAHatchery(GameTestHelper t) {
        BlockPos a = stable(t, A), b = stable(t, B);
        ServerPlayer p = atB(t, b);
        Roster.Entry e = hatch(t, p, a);
        String bloodline = Ranch.label(e.save).getString();
        Sites.edit(p, new HatcheryEdit(b, HatcheryEdit.NAME_DREKKI, null, e.id, "  Pip§c  "));
        t.assertTrue(Ranch.label(e.save).getString().equals("Pip") && Ranch.liveOf(e.id).getCustomName().getString().equals("Pip"), "named Pip (codes and spaces gone): " + Ranch.label(e.save).getString());
        Sites.edit(p, new HatcheryEdit(b, HatcheryEdit.NAME_DREKKI, null, e.id, "\u00a76Sun\u00a7r \u00a7lPip\u00a7z"));
        Component styled = Ranch.label(e.save);
        t.assertTrue(styled.getString().equals("Sun Pip"), "codes kept as styles, not as text: " + styled.getString());
        t.assertTrue(styled.getSiblings().get(0).getStyle().getColor() != null && styled.getSiblings().get(0).getStyle().getColor().getValue() == 0xFFAA00
            && styled.getSiblings().get(2).getStyle().isBold(), "gold, then bold (an unknown code dropped): " + styled.getSiblings());
        t.assertTrue(dev.frosthaven.ranchercompanion.ranch.Names.legacy(styled).equals("\u00a76Sun\u00a7r \u00a7lPip"), "back to codes for editing: " + dev.frosthaven.ranchercompanion.ranch.Names.legacy(styled));
        Sites.edit(p, new HatcheryEdit(b, HatcheryEdit.NAME_DREKKI, null, e.id, ""));
        t.assertTrue(Ranch.label(e.save).getString().equals(bloodline) && Ranch.liveOf(e.id).getCustomName() == null, "an empty name clears it");

        GlobalPos ga = Roster.at(t.getLevel(), a);
        Sites.edit(p, new HatcheryEdit(b, HatcheryEdit.NAME_HATCHERY, ga, null, "North Barn"));
        t.assertTrue(be(t, a).name() != null && be(t, a).name().getString().equals("North Barn"), "a loaded hatchery takes its name at once");
        t.assertTrue(Sites.places(p, be(t, b)).places().stream().anyMatch(pl -> ga.equals(pl.at()) && pl.named() && pl.name().getString().equals("North Barn")), "the picker shows it");

        Hatcheries h = Hatcheries.get(t.getLevel().getServer());
        h.renameLater(h.site(ga), "South Barn");
        t.assertTrue(h.get(ga).name.getString().equals("South Barn"), "an unloaded hatchery's new name shows in the picker at once");
        be(t, a).onLoad();  /* as when its chunk loads */
        t.runAfterDelay(2, () -> {
            t.assertTrue(be(t, a).name() != null && be(t, a).name().getString().equals("South Barn"), "it takes the waiting name when it loads");
            t.assertTrue(h.get(ga).rename == null, "the waiting rename is used up");
            ServerPlayer other = t.makeMockServerPlayerInLevel();
            other.containerMenu = new HatcheryMenu(2, other.getInventory(), b, null);
            be(t, a).claim(p.getUUID());
            Sites.edit(other, new HatcheryEdit(b, HatcheryEdit.NAME_HATCHERY, ga, null, "Mine now"));
            t.assertTrue(be(t, a).name().getString().equals("South Barn"), "another player cannot rename it");
            be(t, a).setName(null);
            cleanUp(t, p);
            t.succeed();
        });
    }
}
