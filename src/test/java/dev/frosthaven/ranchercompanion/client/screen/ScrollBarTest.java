package dev.frosthaven.ranchercompanion.client.screen;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/** The scroll bar's pointer rules: the knob follows the pointer, clamped, nearest pixel, a track click centers it. */
class ScrollBarTest {
    /* the mail list's bar: knob at x 214, travel from y 25 over 91 px (76 px of knob travel), 7 rows shown */
    private static final int X = 214, Y = 25, H = 91, ROWS = 7;

    /** a list's state for the Grip */
    private static final class List {
        int size, at;
        List(int size, int at) { this.size = size; this.at = at; }
        ScrollBar.Bar bar() { return new ScrollBar.Bar(X, Y, H, ROWS, () -> size, () -> at, v -> at = v); }
    }

    @Test
    void topAndBottomClamp() {
        assertEquals(0, ScrollBar.atFor(Y - 40, Y, H, 17, ROWS, 4));
        assertEquals(0, ScrollBar.atFor(Y, Y, H, 17, ROWS, 4));
        assertEquals(10, ScrollBar.atFor(Y + 76, Y, H, 17, ROWS, 4));
        assertEquals(10, ScrollBar.atFor(Y + 500, Y, H, 17, ROWS, 4));
        assertEquals(Y + 76, ScrollBar.knobY(Y, H, 17, ROWS, 10));
    }

    @Test
    void middleAndRoundingBothWays() {
        /* 10 steps over 76 px: at 5 draws at offset 38, at 6 at 45 */
        assertEquals(5, ScrollBar.atFor(Y + 38, Y, H, 17, ROWS, 0));
        assertEquals(5, ScrollBar.atFor(Y + 41, Y, H, 17, ROWS, 0));  /* 3 px past 5, 4 before 6: down */
        assertEquals(6, ScrollBar.atFor(Y + 42, Y, H, 17, ROWS, 0));  /* 4 past 5, 3 before 6: up */
        assertEquals(6, ScrollBar.atFor(Y + 41.6, Y, H, 17, ROWS, 0));  /* a fraction counts */
    }

    @Test
    void everyKnobSpotMapsBackToItsOwnAt() {
        for (int size : new int[]{8, 17, 40, 76, 83, 200}) {
            int max = size - ROWS;
            for (int at = 0; at <= max; at++)
                assertEquals(at, ScrollBar.atFor(ScrollBar.knobY(Y, H, size, ROWS, at), Y, H, size, ROWS, at), "size " + size + " at " + at);
        }
        /* a long list: many at share a pixel; a fresh pointer there takes the one nearest the exact share */
        assertEquals(Math.round(38 * 193 / 76.0), ScrollBar.atFor(Y + 38, Y, H, 200, ROWS, 0));
    }

    @Test
    void aListThatFitsHasNoBar() {
        assertFalse(ScrollBar.hit(X + 2, Y + 5, X, Y, H, 7, ROWS));
        assertFalse(ScrollBar.hit(X + 2, Y + 5, X, Y, H, 3, ROWS));
        assertEquals(0, ScrollBar.atFor(Y + 50, Y, H, 7, ROWS, 0));
        List l = new List(7, 0);
        assertFalse(new ScrollBar.Grip().press(X + 2, Y + 5, l.bar()));
    }

    @Test
    void clickAreaIsTheKnobColumnAndOnePixelEachSide() {
        assertTrue(ScrollBar.hit(X - 1, Y, X, Y, H, 17, ROWS));
        assertFalse(ScrollBar.hit(X - 1.01, Y, X, Y, H, 17, ROWS));
        assertTrue(ScrollBar.hit(X + 6.9, Y + H - 0.1, X, Y, H, 17, ROWS));
        assertFalse(ScrollBar.hit(X + 7, Y, X, Y, H, 17, ROWS));
        assertFalse(ScrollBar.hit(X + 2, Y - 0.1, X, Y, H, 17, ROWS));
        assertFalse(ScrollBar.hit(X + 2, Y + H, X, Y, H, 17, ROWS));
    }

    @Test
    void dragKeepsTheGrabOffsetAndClamps() {
        List l = new List(17, 5);
        ScrollBar.Grip g = new ScrollBar.Grip();
        int top = ScrollBar.knobY(Y, H, 17, ROWS, 5);
        assertTrue(g.press(X + 3, top + 12, l.bar()));
        assertEquals(5, l.at);  /* a press on the knob does not move it */
        assertTrue(g.drag(top + 12 + 7));
        assertEquals(6, l.at);
        assertTrue(g.drag(top + 12 - 7));  /* knob top 7 px above at 5's: 1 px from at 4's */
        assertEquals(4, l.at);
        assertTrue(g.drag(top + 12));
        assertEquals(5, l.at);
        assertTrue(g.drag(1000));  /* far below the bar */
        assertEquals(10, l.at);
        assertTrue(g.drag(-1000));
        assertEquals(0, l.at);
        assertTrue(g.release());
        assertFalse(g.drag(top));
        assertEquals(0, l.at);
    }

    @Test
    void trackClickCentersTheKnobThenDrags() {
        List l = new List(17, 0);
        ScrollBar.Grip g = new ScrollBar.Grip();
        assertTrue(g.press(X + 3, Y + 38 + 7.5, l.bar()));  /* the pointer where at 5's knob has its middle */
        assertEquals(5, l.at);
        assertTrue(g.drag(Y + 45 + 7.5));
        assertEquals(6, l.at);
    }

    @Test
    void aChangedListEndsTheDrag() {
        List l = new List(17, 5);
        ScrollBar.Grip g = new ScrollBar.Grip();
        assertTrue(g.press(X + 3, ScrollBar.knobY(Y, H, 17, ROWS, 5) + 2, l.bar()));
        l.size = 16;
        assertFalse(g.drag(Y + 70));
        assertEquals(5, l.at);
        l.size = 17;
        assertFalse(g.drag(Y + 70));  /* it stays let go */
        l.size = -1;  /* a closed list */
        assertFalse(g.press(X + 3, Y + 5, l.bar()));
    }
}
