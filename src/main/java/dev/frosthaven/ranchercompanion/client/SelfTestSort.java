package dev.frosthaven.ranchercompanion.client;

import static dev.frosthaven.ranchercompanion.client.SelfTest.at;
import static dev.frosthaven.ranchercompanion.client.SelfTest.cmd;
import static dev.frosthaven.ranchercompanion.client.SelfTest.mc;
import static dev.frosthaven.ranchercompanion.client.SelfTest.quiet;
import static dev.frosthaven.ranchercompanion.client.SelfTest.step;
import static dev.frosthaven.ranchercompanion.client.SelfTest.stepUntil;
import static dev.frosthaven.ranchercompanion.client.SelfTest.useOn;

import dev.frosthaven.ranchercompanion.RancherCompanion;
import dev.frosthaven.ranchercompanion.client.screen.HatcheryScreen;
import dev.frosthaven.ranchercompanion.client.screen.ListSorts;
import dev.frosthaven.ranchercompanion.entity.DrekkiEntity;
import dev.frosthaven.ranchercompanion.item.CreativeEggItem;
import dev.frosthaven.ranchercompanion.look.Astral;
import dev.frosthaven.ranchercompanion.look.Lineage;
import dev.frosthaven.ranchercompanion.look.ListSort;
import dev.frosthaven.ranchercompanion.net.HatcheryView;
import dev.frosthaven.ranchercompanion.net.HatcheryView.Row;
import dev.frosthaven.ranchercompanion.ranch.Names;
import dev.frosthaven.ranchercompanion.ranch.Ranch;
import dev.frosthaven.ranchercompanion.ranch.Roster;
import java.util.List;
import java.util.UUID;
import java.util.function.Function;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;

/**
 * The drekki lists' sort icons in the real game (-Drancher_companion.selftest.sort=true; Shane, 2026-12-20): a hatchery with
 * nine drekki (a name in formatting codes, a lower case one, an unnamed one; Here, With you, Resting, Mentoring) and a
 * second hatchery with three. Each sort by a click, the selection kept and an action on a row after a sort, the breeding
 * pick list's own sort, each hatchery's own remembered sort, the picker's other place and No hatchery. With
 * -Drancher_companion.selftest.sort.again=true (a second game on the same game folder) it checks only that both
 * hatcheries open in the sorts the first game left.
 */
final class SelfTestSort {
    private SelfTestSort() {}

    private static HatcheryScreen hs() { return mc().screen instanceof HatcheryScreen s ? s : null; }

    private static void mouse(int[] at) { HatcheryScreen.testMouse = at; }

    private static void away() { HatcheryScreen.testMouse = new int[]{2, 2}; }

    private static List<Row> rows() { return hs() == null ? List.of() : hs().view().rows(); }

    private static int rowOf(String name) {
        List<Row> rows = rows();
        for (int i = 0; i < rows.size(); i++) if (rows.get(i).name().getString().equals(name)) return i;
        return -1;
    }

    private static UUID idOf(String name) { int i = rowOf(name); return i < 0 ? null : rows().get(i).id(); }

    /** the rows' keys in order never go down (or never up) */
    private static <T> boolean ordered(List<T> rows, Function<T, String> key, boolean down) {
        for (int i = 1; i < rows.size(); i++) {
            int c = ListSort.plain(key.apply(rows.get(i - 1))).compareTo(ListSort.plain(key.apply(rows.get(i))));
            if (down ? c < 0 : c > 0) return false;
        }
        return rows.size() > 1;
    }

    private static String coat(Row r) { return Lineage.of(r.line()).name(); }

    /** the status order as the words read, A to Z: Here, Mentoring, Resting, With you (from the row's own fields) */
    private static String status(Row r) {
        return r.where() == HatcheryView.WITH_YOU ? "4" : r.rest() > 0 ? "3" : r.mentoring() ? "2" : "1";
    }

    private static boolean shows(boolean hatchA, int count) {
        return hs() != null && hs().view().title().getString().equals(hatchA ? "Home Stable" : "North Barn") && rows().size() == count;
    }

    /** goes to a hatchery (its own step: the server moves the player before the click) */
    private static void go(String n, BlockPos h) {
        quiet(n + "_go", 15, () -> { SelfTest.close(); away(); cmd("tp @s " + (h.getX() - 2.5) + " " + h.getY() + " " + (h.getZ() + 0.5) + " -90 30"); });
    }

    /** the first game's two hatcheries, for the second game (the player spawns at a random spot) */
    private static java.nio.file.Path sitesFile() { return mc().gameDirectory.toPath().resolve("rancher_companion").resolve("sort_test_sites.txt"); }

    static void steps(BlockPos o, BlockPos baseHatch) {
        boolean again = Boolean.getBoolean("rancher_companion.selftest.sort.again");
        BlockPos hatch = baseHatch, barn = o.offset(-6, 0, -6);
        if (again) {
            try {
                String[] v = java.nio.file.Files.readString(sitesFile()).trim().split(",");
                hatch = new BlockPos(Integer.parseInt(v[0]), Integer.parseInt(v[1]), Integer.parseInt(v[2]));
                barn = new BlockPos(Integer.parseInt(v[3]), Integer.parseInt(v[4]), Integer.parseInt(v[5]));
            } catch (Exception e) { RancherCompanion.LOG.error("[selftest] no first game's sites", e); }
        }
        build(again, hatch, barn);
    }

    private static void build(boolean again, BlockPos hatch, BlockPos barn) {
        quiet("sort_build", 40, () -> {
            SelfTest.close();
            for (BlockPos h : again ? new BlockPos[]{hatch, barn} : new BlockPos[]{barn}) {
                cmd("fill " + at(h.offset(-4, -1, -4)) + " " + at(h.offset(4, -1, 4)) + " stone");
                if (again) cmd("fill " + at(h.offset(-4, 0, -4)) + " " + at(h.offset(4, 5, 4)) + " air");
                cmd("setblock " + at(h) + " rancher_companion:hatchery[facing=south]");
                cmd("fill " + at(h.offset(-1, 4, -1)) + " " + at(h.offset(1, 4, 1)) + " oak_planks");
                cmd("setblock " + at(h.offset(-2, 0, 2)) + " torch");
            }
            cmd("time set 1000");
            if (!again) {
                ListSorts.forgetWorld();  /* a fresh start: both hatcheries never sorted */
                try {
                    java.nio.file.Files.createDirectories(sitesFile().getParent());
                    java.nio.file.Files.writeString(sitesFile(), hatch.getX() + "," + hatch.getY() + "," + hatch.getZ() + "," + barn.getX() + "," + barn.getY() + "," + barn.getZ());
                } catch (java.io.IOException e) { RancherCompanion.LOG.error("[selftest] sites file", e); }
            }
        });
        quiet("sort_drekki", 60, () -> {
            var server = mc().getSingleplayerServer();
            UUID me = mc().player.getUUID();
            if (server == null) return;
            server.execute(() -> {
                var p = server.getPlayerList().getPlayer(me);
                var level = p.serverLevel();
                Roster r = Ranch.roster(server);
                var known = dev.frosthaven.ranchercompanion.ranch.Hatcheries.get(server);
                for (var site : known.all()) if (!site.pos.pos().equals(hatch) && !site.pos.pos().equals(barn)) known.remove(site.pos);
                if (level.getBlockEntity(hatch) instanceof dev.frosthaven.ranchercompanion.block.HatcheryBlockEntity be) be.setName(Names.parse("Home Stable"));
                if (level.getBlockEntity(barn) instanceof dev.frosthaven.ranchercompanion.block.HatcheryBlockEntity be) be.setName(Names.parse("North Barn"));
                /* name (null: unnamed), hatchery, stage, line, state: 0 here, 1 resting, 2 mentoring, 3 No hatchery */
                Object[][] who = {{"§cAsh§6ford", hatch, 3, 9, 0}, {"bramble", hatch, 3, 12, 0}, {null, hatch, 3, 16, 0},
                    {"§9§nCinder", hatch, 3, 35, 1}, {"Dune", hatch, 3, 10, 2}, {"§4Ember", hatch, 2, 8, 0},
                    {"Fern", hatch, 3, 24, 0}, {"§b§oGale", hatch, 3, 20, 0},
                    {"Moss", barn, 3, 1, 0}, {"Ivy", barn, 3, 3, 0}, {"Juniper", barn, 3, 5, 0}, {"Wren", barn, 3, 7, 3}};
                long now = Roster.now(server);
                for (Object[] w : who) {
                    BlockPos h = (BlockPos) w[1];
                    dev.frosthaven.ranchercompanion.ranch.Nest.putEgg(p, h, CreativeEggItem.egg(4));
                    dev.frosthaven.ranchercompanion.ranch.Nest.hatch(p, h);
                    var mine = r.of(me);
                    Roster.Entry e = mine.get(mine.size() - 1);
                    DrekkiEntity d = Ranch.liveOf(e.id);
                    if (d == null) { RancherCompanion.LOG.warn("[selftest] no live drekki for {}", w[0]); continue; }
                    if (w[0] != null) d.setCustomName(Names.parse((String) w[0]));
                    d.setLook((Integer) w[2], (Integer) w[3], 1, Astral.SOLAR, 1);
                    d.applyStageHealth(true);
                    Ranch.touch(d);
                    switch ((Integer) w[4]) {
                        case 1 -> r.rest(e, now);
                        case 2 -> dev.frosthaven.ranchercompanion.ranch.Mentors.set(p, Roster.at(level, h), e.id);
                        case 3 -> { d.discard(); r.move(e, Roster.Where.NONE, null); }
                        default -> {}
                    }
                }
                p.closeContainer();
            });
        });

        if (again) {
            /* a new game on the same folder: each hatchery opens in the sort the first game left */
            go("sort_restart_a_status", hatch);
            step("sort_restart_a_status", 30, () -> useOn(hatch, Direction.NORTH),
                () -> shows(true, 8) && ordered(rows(), SelfTestSort::status, false) && !ordered(rows(), r -> r.name().getString(), false));
            go("sort_restart_b_coat_desc", barn);
            step("sort_restart_b_coat_desc", 30, () -> useOn(barn, Direction.NORTH),
                () -> shows(false, 3) && ordered(rows(), SelfTestSort::coat, true));
            quiet("sort_restart_end", 5, SelfTest::close);
            return;
        }

        /* the default: the server's order, name A to Z (Name shows active, its caret up) */
        go("sort_default", hatch);
        step("sort_default", 30, () -> useOn(hatch, Direction.NORTH),
            () -> shows(true, 9) && ordered(rows(), r -> r.name().getString(), false));
        quiet("sort_select_cinder", 5, () -> hs().select(idOf("Cinder")));
        step("sort_name_desc", 15, () -> hs().press("sort_name"),
            () -> ordered(rows(), r -> r.name().getString(), true) && idOf("Cinder").equals(hs().selectedId()));
        step("sort_name_asc", 15, () -> hs().press("sort_name"), () -> ordered(rows(), r -> r.name().getString(), false));
        step("sort_coat_asc", 15, () -> hs().press("sort_coat"), () -> ordered(rows(), SelfTestSort::coat, false) && idOf("Cinder").equals(hs().selectedId()));
        step("sort_status_asc", 15, () -> hs().press("sort_status"), () -> ordered(rows(), SelfTestSort::status, false));
        step("sort_hover_status", 10, () -> mouse(hs().spot("sort_status")),
            () -> hs().shownTip() != null && hs().shownTip().get(0).getString().equals("Sort by status") && hs().shownTip().get(1).getString().equals("A to Z"));
        step("sort_hover_coat", 10, () -> mouse(hs().spot("sort_coat")),
            () -> hs().shownTip() != null && hs().shownTip().size() == 1 && hs().shownTip().get(0).getString().equals("Sort by coat"));
        /* scrolled and acted on after a sort: the row index is the shown one (Fern, by its shown row) */
        step("sort_scroll", 10, () -> { away(); hs().mouseScrolled(hs().spot("row0")[0], hs().spot("row0")[1], 0, -3); }, () -> rows().size() == 9);
        stepUntil("sort_act_check_in", 20, 5, () -> hs().press("in"), () -> rows().stream().noneMatch(r -> r.where() == HatcheryView.WITH_YOU));
        stepUntil("sort_act_check_out_fern", 20, 5, () -> { hs().showRow(rowOf("Fern")); hs().press("row" + hs().showRow(rowOf("Fern"))); hs().press("out"); },
            () -> rows().stream().anyMatch(r -> r.where() == HatcheryView.WITH_YOU && r.name().getString().equals("Fern")));

        /* the breeding pick list: its own sort (name by default), coat on a click; a pick after the sort is the shown row */
        step("sort_breed_default", 20, () -> { hs().press("tab_breeding"); hs().press("parent0"); },
            () -> hs().pickerNames().size() >= 4 && ordered(hs().pickerNames(), n -> n, false));
        step("sort_breed_coat", 15, () -> hs().press("sort_coat"), () -> {
            var names = hs().pickerNames();
            return ordered(names.stream().map(n -> rows().get(rowOf(n))).toList(), SelfTestSort::coat, false) && ordered(rows(), SelfTestSort::status, false);
        });
        step("sort_breed_pick", 15, () -> { String first = hs().pickerNames().get(0); hs().press("pick0"); RancherCompanion.LOG.info("[selftest] first by coat {}", first); },
            () -> !hs().parentName(0).isEmpty() && hs().pickerNames().isEmpty());
        quiet("sort_breed_back", 10, () -> hs().press("tab_roster"));

        /* the second hatchery: never sorted (name A to Z), then coat Z to A; the first keeps its own */
        go("sort_b_default", barn);
        step("sort_b_default", 30, () -> useOn(barn, Direction.NORTH),
            () -> shows(false, 3) && ordered(rows(), r -> r.name().getString(), false));
        quiet("sort_b_coat", 10, () -> hs().press("sort_coat"));
        step("sort_b_coat_desc", 15, () -> hs().press("sort_coat"), () -> ordered(rows(), SelfTestSort::coat, true));
        go("sort_a_still_status", hatch);
        step("sort_a_still_status", 30, () -> useOn(hatch, Direction.NORTH),
            () -> shows(true, 9) && ordered(rows(), SelfTestSort::status, false));
        /* the file read again, as a new game reads it */
        quiet("sort_reload", 2, ListSorts::reloadForTest);
        go("sort_a_after_reload", hatch);
        step("sort_a_after_reload", 30, () -> useOn(hatch, Direction.NORTH),
            () -> shows(true, 9) && ordered(rows(), SelfTestSort::status, false));

        /* the picker: another place shows that hatchery's own sort; No hatchery has its own */
        step("sort_picker_barn", 20, () -> { hs().press("picker"); hs().press("site" + placeOf("North Barn")); },
            () -> hs().sites() != null && hs().sites().remote() && rows().size() == 3 && ordered(rows(), SelfTestSort::coat, true));
        step("sort_picker_none", 20, () -> { hs().press("picker"); hs().press("site" + placeOf("No hatchery")); },
            () -> hs().sites() != null && hs().sites().remote() && rows().size() == 1);
        quiet("sort_end", 5, SelfTest::close);
    }

    private static int placeOf(String name) {
        var ps = hs().sites().places();
        for (int i = 0; i < ps.size(); i++) if (ps.get(i).name().getString().equals(name)) return i;
        return -1;
    }
}
