package dev.frosthaven.ranchercompanion.client;

import static dev.frosthaven.ranchercompanion.client.SelfTest.at;
import static dev.frosthaven.ranchercompanion.client.SelfTest.cmd;
import static dev.frosthaven.ranchercompanion.client.SelfTest.mc;
import static dev.frosthaven.ranchercompanion.client.SelfTest.quiet;
import static dev.frosthaven.ranchercompanion.client.SelfTest.step;
import static dev.frosthaven.ranchercompanion.client.SelfTest.stepUntil;
import static dev.frosthaven.ranchercompanion.client.SelfTest.useOn;

import dev.frosthaven.ranchercompanion.RancherCompanion;
import dev.frosthaven.ranchercompanion.block.HatcheryBlockEntity;
import dev.frosthaven.ranchercompanion.block.HatcheryMenu;
import dev.frosthaven.ranchercompanion.client.screen.HatcheryScreen;
import dev.frosthaven.ranchercompanion.entity.DrekkiEntity;
import dev.frosthaven.ranchercompanion.item.CreativeEggItem;
import dev.frosthaven.ranchercompanion.look.Astral;
import dev.frosthaven.ranchercompanion.look.Lineage;
import dev.frosthaven.ranchercompanion.net.HatcheryView;
import dev.frosthaven.ranchercompanion.net.HatcheryView.Row;
import dev.frosthaven.ranchercompanion.ranch.Names;
import dev.frosthaven.ranchercompanion.ranch.Ranch;
import dev.frosthaven.ranchercompanion.ranch.Roster;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;

/**
 * The hatchery picker in the real game (with -Drancher_companion.selftest.sites=true; spec, Checkout: the hatchery picker):
 * three hatcheries (this one, "Home Stable"; "North Barn" beside it; an unnamed one 40 blocks east with an egg in its
 * nest) and a drekki at No hatchery. The drop-down closed and open, each place's own Roster and Breeding tabs, Transfer
 * here from a hatchery and from No hatchery, the shut far nest, naming an unnamed drekki on its row and a hatchery in the
 * picker. Each screen holds for the watcher (-Drancher_companion.selftest.hold, ticks).
 */
final class SelfTestSites {
    private SelfTestSites() {}

    private static final int HOLD = Integer.getInteger("rancher_companion.selftest.hold", 40);

    private static HatcheryScreen hs() { return mc().screen instanceof HatcheryScreen s ? s : null; }

    private static void hold(String n) { quiet(n + "_hold", HOLD, () -> {}); }

    private static int rowOf(String name) {
        List<Row> rows = hs().view().rows();
        for (int i = 0; i < rows.size(); i++) if (rows.get(i).name().getString().equals(name)) return i;
        return -1;
    }

    private static int unnamedRow() {
        List<Row> rows = hs().view().rows();
        for (int i = 0; i < rows.size(); i++) if (rows.get(i).name().getString().equals(Lineage.of(rows.get(i).line()).name())) return i;
        return -1;
    }

    private static String title() { return hs() == null ? "" : hs().view().title().getString(); }

    private static int placeOf(String name) {
        var ps = hs().sites().places();
        for (int i = 0; i < ps.size(); i++) if (ps.get(i).name().getString().equals(name)) return i;
        return -1;
    }

    /** picks a place in the drop-down by its name, as two clicks would */
    private static void pick(String place) {
        if (!hs().pickerOpen()) hs().press("picker");
        hs().press("site" + placeOf(place));
    }

    private static void mouse(int[] at) { HatcheryScreen.testMouse = at; }

    private static void away() { HatcheryScreen.testMouse = new int[]{2, 2}; }

    static void steps(BlockPos o, BlockPos hatch) {
        BlockPos barn = o.offset(-6, 0, -6), far = o.offset(40, 0, 0);
        quiet("sites_build", 40, () -> {
            SelfTest.close();
            for (BlockPos h : new BlockPos[]{barn, far}) {
                cmd("setblock " + at(h) + " rancher_companion:hatchery[facing=south]");
                cmd("fill " + at(h.offset(-1, 4, -1)) + " " + at(h.offset(1, 4, 1)) + " oak_planks");
                cmd("setblock " + at(h.offset(-2, 0, 2)) + " torch");
            }
            cmd("time set 1000");
            cmd("tp @s " + (hatch.getX() - 2.5) + " " + hatch.getY() + " " + (hatch.getZ() + 0.5) + " -90 30");
        });
        quiet("sites_drekki", 60, () -> {
            var server = mc().getSingleplayerServer();
            java.util.UUID me = mc().player.getUUID();
            if (server == null) return;
            server.execute(() -> {
                var p = server.getPlayerList().getPlayer(me);
                var level = p.serverLevel();
                Roster r = Ranch.roster(server);
                /* hatcheries an earlier run left elsewhere in this world: forgotten, so the picker holds this run's three */
                var known = dev.frosthaven.ranchercompanion.ranch.Hatcheries.get(server);
                for (var site : known.all()) if (!site.pos.pos().equals(hatch) && !site.pos.pos().equals(barn) && !site.pos.pos().equals(far)) known.remove(site.pos);
                /* names in their colors and styles, typed as the name popup takes them (ranch/Names) */
                if (level.getBlockEntity(hatch) instanceof HatcheryBlockEntity be) be.setName(Names.parse("\u00a76\u00a7lHome Stable"));
                if (level.getBlockEntity(barn) instanceof HatcheryBlockEntity be) be.setName(Names.parse("\u00a7a\u00a7oNorth Barn"));
                if (level.getBlockEntity(far) instanceof HatcheryBlockEntity be) { be.setName(null); while (be.hasEgg()) be.takeEgg(); }  /* unnamed and empty, as a first run finds it */
                /* name, hatchery, stage, line, horn; null name: unnamed */
                Object[][] who = {{"\u00a7cAsh\u00a76ford", hatch, 3, 9, 2}, {"\u00a7d\u00a7lBramble", hatch, 2, 12, 1}, {null, hatch, 1, 16, 0},
                    {"\u00a79\u00a7nCinder", barn, 3, 35, 0}, {"\u00a7e\u00a7oDune", barn, 3, 10, 2}, {null, barn, 2, 0, 3},
                    {"\u00a74Ember", far, 3, 8, 1}, {"\u00a72Fern", far, 3, 24, 4}, {"\u00a7b\u00a7mGale", far, 3, 20, 1}};
                for (Object[] w : who) {
                    BlockPos h = (BlockPos) w[1];
                    dev.frosthaven.ranchercompanion.ranch.Nest.putEgg(p, h, CreativeEggItem.egg(4));
                    dev.frosthaven.ranchercompanion.ranch.Nest.hatch(p, h);
                    var mine = r.of(me);
                    Roster.Entry e = mine.get(mine.size() - 1);
                    DrekkiEntity d = Ranch.liveOf(e.id);
                    if (d == null) { RancherCompanion.LOG.warn("[selftest] no live drekki for {}", w[0]); continue; }
                    if (w[0] != null) d.setCustomName(Names.parse((String) w[0]));
                    d.setLook((Integer) w[2], (Integer) w[3], 1, Astral.SOLAR, (Integer) w[4]);
                    d.applyStageHealth(true);
                    Ranch.touch(d);
                    if (d.getCustomName() != null && d.getCustomName().getString().equals("Gale")) { d.discard(); r.move(e, Roster.Where.NONE, null); }  /* lost its hatchery */
                }
                dev.frosthaven.ranchercompanion.ranch.Nest.putEgg(p, far, CreativeEggItem.egg(3));  /* the far nest's egg */
                p.closeContainer();
            });
        });
        quiet("sites_close", 10, SelfTest::close);

        /* closed: this hatchery's name with the caret */
        quiet("cap_sites_closed", 1, () -> Caption.show("Hatchery picker", "The hatchery's title is now a drop-down with a caret. This is the hatchery you stand at."));
        step("sites_closed", 30, () -> useOn(hatch, Direction.NORTH),
            () -> hs() != null && hs().sites() != null && title().equals("Home Stable") && !hs().sites().remote() && hs().sites().places().size() == 4);
        hold("sites_closed");
        step("sites_picker_tip", 10, () -> mouse(hs().spot("picker")),
            () -> hs().shownTip() != null && hs().shownTip().stream().anyMatch(c -> c.getString().equals("Show your other hatcheries")));
        /* open: Home Stable (Here), Drekki Hatchery, North Barn, No hatchery; counts against the cap */
        quiet("cap_sites_open", 1, () -> Caption.show("Picker open", "Every hatchery you own, plus No hatchery while any drekki are there. The pencil renames a hatchery."));
        step("sites_open", 15, () -> { hs().press("picker"); mouse(hs().spot("site2")); }, () -> {
            var ps = hs().sites().places();
            return hs().pickerOpen() && ps.get(0).here() && ps.get(0).name().getString().equals("Home Stable") && ps.get(1).name().getString().equals("Drekki Hatchery")
                && ps.get(2).name().getString().equals("North Barn") && ps.get(3).none() && ps.get(3).count() == 1;
        });
        hold("sites_open");
        step("sites_pencil_tip", 10, () -> mouse(hs().spot("sitepen1")),
            () -> hs().shownTip() != null && hs().shownTip().stream().anyMatch(c -> c.getString().equals("Name this hatchery")));
        hold("sites_pencil_tip");

        /* North Barn: only its drekki; Transfer here instead of Check out and Check in; Release is its own */
        quiet("cap_sites_barn", 1, () -> Caption.show("Another hatchery", "Its own roster, only its drekki. Check in and Check out become Transfer drekki here."));
        step("sites_barn", 20, () -> { away(); hs().press("site" + placeOf("North Barn")); },
            () -> title().equals("North Barn") && hs().sites().remote() && hs().view().rows().size() == 3 && !hs().pickerOpen());
        hold("sites_barn");
        step("sites_barn_transfer_ready", 10, () -> { hs().press("row" + rowOf("Cinder")); mouse(hs().spot("transfer")); },
            () -> hs().shownTip() == null);
        hold("sites_barn_transfer_ready");
        /* no Breeding tab for another place: it stays on the Roster, and says why */
        quiet("cap_sites_barn_no_breeding", 1, () -> Caption.show("No remote breeding", "Another hatchery's Breeding tab is shut: breed at that hatchery."));
        /* the header drop-down (0.11.0): opened, its Breeding entry is shut here and says why on hover */
        step("sites_barn_no_breeding", 15, () -> { away(); hs().press("tab_breeding"); int[] b = hs().spot("view"); hs().mouseClicked(b[0], b[1], 0); mouse(hs().spot("view_breeding")); },
            () -> !hs().getMenu().breeding && hs().shownTip() != null && hs().shownTip().stream().anyMatch(c -> c.getString().equals("Breed at that hatchery")));
        hold("sites_barn_no_breeding");
        quiet("sites_barn_no_breeding_close", 2, () -> { int[] b = hs().spot("view"); hs().mouseClicked(b[0], b[1], 0); });
        quiet("cap_sites_transfer", 1, () -> Caption.show("Transfer drekki here", "The drekki moves to the hatchery you stand at (refused when it holds 20)."));
        stepUntil("sites_transfer", 20, 5, () -> { away(); hs().press("row" + rowOf("Cinder")); hs().press("transfer"); },
            () -> hs().view().rows().size() == 2 && rowOf("Cinder") < 0 && hs().sites().places().get(0).count() == 4);
        hold("sites_transfer");

        /* the far, unnamed hatchery: its egg is shown and cannot be taken from here */
        quiet("cap_sites_far", 1, () -> Caption.show("A far hatchery", "Shown from its saved copy without loading it. Its egg cannot be touched from here."));
        step("sites_far", 20, () -> pick("Drekki Hatchery"),
            () -> hs().sites().remote() && !hs().view().egg().isEmpty() && hs().view().rows().size() == 2
                && !hs().getMenu().slots.get(HatcheryMenu.NEST).isActive());
        step("sites_far_egg", 10, () -> mouse(hs().eggCenter()),
            () -> hs().shownTip() != null && hs().shownTip().stream().anyMatch(c -> c.getString().toLowerCase().contains("egg")));
        hold("sites_far");

        /* No hatchery: Gale, brought here */
        quiet("cap_sites_none", 1, () -> Caption.show("No hatchery", "Drekki with no home. Transfer here gives them this one."));
        step("sites_none", 20, () -> { away(); pick("No hatchery"); },
            () -> title().equals("No hatchery") && hs().view().rows().size() == 1 && hs().view().rows().get(0).where() == HatcheryView.NO_HATCHERY);
        hold("sites_none");
        stepUntil("sites_none_transfer", 20, 5, () -> { hs().press("row0"); hs().press("transfer"); },
            () -> title().equals("Home Stable") && rowOf("Gale") >= 0);  /* No hatchery is empty now: the screen is back here */
        hold("sites_none_transfer");

        /* an unnamed drekki gets a name in the popup, no name tag; codes as Unlocked Typing's buttons give them */
        boolean ut = net.neoforged.fml.ModList.get().isLoaded("unlocked_typing");
        quiet("cap_sites_name_popup", 1, () -> Caption.show("Name a drekki", "The pencil names an unnamed drekki without a name tag. Unlocked Typing's buttons: copy the section sign, list the codes."));
        step("sites_name_popup", 15, () -> { int i = unnamedRow(); mouse(hs().spot("pen" + i)); hs().press("pen" + i); away(); hs().type("\u00a76Bis\u00a7lcuit"); },
            () -> hs().naming() && hs().formatButtonsShown() == ut);
        hold("sites_name_popup");
        if (ut) {
            step("sites_name_codes", 15, () -> { mouse(hs().spot("format_help")); hs().press("format_help"); }, () -> hs().naming());
            hold("sites_name_codes");
            quiet("sites_name_codes_close", 10, () -> { hs().press("format_help"); away(); });
        }
        quiet("cap_sites_named", 1, () -> Caption.show("Formatted names", "Color and style codes show in the roster and the picker."));
        stepUntil("sites_named", 20, 5, () -> hs().enter(), () -> {
            if (hs().naming() || rowOf("Biscuit") < 0) return false;
            Component n = hs().view().rows().get(rowOf("Biscuit")).name();
            return n.getSiblings().size() == 2 && n.getSiblings().get(1).getStyle().isBold();
        });
        hold("sites_named");
        /* a name in colors opens with its codes, to change it */
        quiet("cap_sites_rename_popup", 1, () -> Caption.show("Rename", "Named drekki can be renamed the same way."));
        step("sites_rename_popup", 15, () -> { int i = rowOf("Ashford"); mouse(hs().spot("pen" + i)); hs().press("pen" + i); away(); }, () -> hs().naming());
        hold("sites_rename_popup");
        step("sites_rename_cancel", 10, () -> hs().keyPressed(org.lwjgl.glfw.GLFW.GLFW_KEY_ESCAPE, 0, 0), () -> !hs().naming() && rowOf("Ashford") >= 0);

        /* a hatchery's name, from its pencil in the picker */
        quiet("cap_sites_hatchery_popup", 1, () -> Caption.show("Rename a hatchery", "From the picker's pencil, with the same code buttons."));
        step("sites_hatchery_popup", 15, () -> { hs().press("picker"); hs().press("sitepen" + placeOf("Drekki Hatchery")); hs().type("\u00a7bFar \u00a7nPasture"); },
            () -> hs().naming() && !hs().pickerOpen());
        hold("sites_hatchery_popup");
        stepUntil("sites_hatchery_named", 20, 5, () -> hs().enter(), () -> !hs().naming() && placeOf("Far Pasture") == 1);
        step("sites_done", 15, () -> { hs().press("picker"); away(); }, () -> hs().pickerOpen() && title().equals("Home Stable"));
        hold("sites_done");
        quiet("sites_close_picker", 5, () -> hs().press("picker"));
        quiet("sites_end", 10, () -> { HatcheryScreen.testMouse = null; SelfTest.close(); });
    }
}
