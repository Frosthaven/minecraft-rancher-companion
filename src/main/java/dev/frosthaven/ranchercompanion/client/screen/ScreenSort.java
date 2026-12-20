package dev.frosthaven.ranchercompanion.client.screen;

import dev.frosthaven.ranchercompanion.look.Lineage;
import dev.frosthaven.ranchercompanion.look.ListSort;
import dev.frosthaven.ranchercompanion.net.HatcheryView.Row;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.core.GlobalPos;

/**
 * The hatchery screen's sort icons (SortBar) for its two drekki lists, the roster and the breeding pick list: each list's
 * sort is remembered per place shown (ListSorts). The roster's sort is put on the view's rows themselves, so every row
 * index (clicks, scrolling, the self tests' spots) is the shown one; the selection is by id and stays.
 */
final class ScreenSort {
    private final HatcheryScreen s;

    ScreenSort(HatcheryScreen s) { this.s = s; }

    /** the place whose list shows: this hatchery, the picker's other one, or null for No hatchery */
    GlobalPos shownPlace() {
        if (s.remote()) return s.sites.shownPlace().at();
        var level = Minecraft.getInstance().level;
        return level == null || s.view == null ? null : GlobalPos.of(level.dimension(), s.view.pos());
    }

    /** a list's remembered sort at the place shown (kind: ListSorts.ROSTER, ListSorts.BREED) */
    ListSort.State of(String kind) { return ListSorts.get(ListSorts.key(shownPlace(), kind)); }

    /** a click on a sort icon: the new sort is remembered and the list shows in it */
    void click(String kind, ListSort.Key k) {
        ListSorts.set(ListSorts.key(shownPlace(), kind), of(kind).click(k));
        resort();
        HatcheryScreen.click();
    }

    /** rows in a sort: by name, coat (its bloodline's name, as the breeding list shows it) or status (the roster's where line) */
    List<Row> sorted(List<Row> rows, ListSort.State st) {
        return ListSort.sort(rows, st, r -> r.name().getString(), r -> Lineage.of(r.line()).name(), r -> s.roster.where(r).getString());
    }

    /** puts the view's rows in the roster's sort */
    void resort() {
        if (s.view != null) s.view = s.view.withRows(new ArrayList<>(sorted(s.view.rows(), of(ListSorts.ROSTER))));
    }

    /** the bar's left and top: over the roster, and over the breeding pick list (each 2 px in from its rows) */
    static final int ROSTER_X = HatcheryScreen.LIST_X + 2, BREED_X = BreedTab.PICK_X + 2, Y = 25;
}
