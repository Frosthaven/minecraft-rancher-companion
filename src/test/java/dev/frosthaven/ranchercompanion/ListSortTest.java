package dev.frosthaven.ranchercompanion;

import static org.junit.jupiter.api.Assertions.assertEquals;

import dev.frosthaven.ranchercompanion.look.ListSort;
import dev.frosthaven.ranchercompanion.look.ListSort.Key;
import dev.frosthaven.ranchercompanion.look.ListSort.State;
import java.util.List;
import org.junit.jupiter.api.Test;

/** The drekki lists' sort icons: name without formatting codes or case, coat and status then name, stable ties. */
class ListSortTest {
    record R(String id, String name, String coat, String status) {}

    private static List<String> ids(List<R> rows, State st) {
        return ListSort.sort(rows, st, R::name, R::coat, R::status).stream().map(R::id).toList();
    }

    /* in the server's order (name A to Z, then id), as the screen gets them */
    private static final List<R> ROWS = List.of(
        new R("1", "§6§lAshford", "Moss", "Here"),
        new R("2", "bramble", "Ember", "With you"),
        new R("3", "Cinder", "Moss", "Here"),
        new R("4", "Moss", "Moss", "Resting"),
        new R("5", "Moss", "Moss", "Here"));

    @Test
    void nameIgnoresFormattingCodesAndCase() {
        assertEquals(List.of("1", "2", "3", "4", "5"), ids(ROWS, new State(Key.NAME, false)));
        assertEquals("ashford", ListSort.plain("§6§lAshford"));
    }

    @Test
    void descendingTurnsTheKeyButEqualRowsKeepTheirOrder() {
        /* the two unnamed "Moss" rows tie: 4 before 5 both ways */
        assertEquals(List.of("4", "5", "3", "2", "1"), ids(ROWS, new State(Key.NAME, true)));
    }

    @Test
    void coatAndStatusThenName() {
        assertEquals(List.of("2", "1", "3", "4", "5"), ids(ROWS, new State(Key.COAT, false)));
        assertEquals(List.of("1", "3", "4", "5", "2"), ids(ROWS, new State(Key.COAT, true)));
        assertEquals(List.of("1", "3", "5", "4", "2"), ids(ROWS, new State(Key.STATUS, false)));
        assertEquals(List.of("2", "4", "1", "3", "5"), ids(ROWS, new State(Key.STATUS, true)));
    }

    @Test
    void clicksAndStoredValues() {
        State s = State.DEFAULT.click(Key.COAT);
        assertEquals(new State(Key.COAT, false), s);
        assertEquals(new State(Key.COAT, true), s.click(Key.COAT));
        assertEquals(new State(Key.COAT, false), s.click(Key.COAT).click(Key.COAT));
        assertEquals(new State(Key.NAME, false), s.click(Key.NAME));
        assertEquals(new State(Key.STATUS, true), State.read(new State(Key.STATUS, true).write()));
        assertEquals(State.DEFAULT, State.read("junk"));
        assertEquals(State.DEFAULT, State.read("speed:asc"));
    }
}
