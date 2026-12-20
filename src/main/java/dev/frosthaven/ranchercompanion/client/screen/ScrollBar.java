package dev.frosthaven.ranchercompanion.client.screen;

import java.util.function.IntConsumer;
import java.util.function.IntSupplier;

/**
 * The scroll bar of every list and long text (Art draws it): where its knob sits, which pointer spots it takes, and the drag.
 * No Minecraft types, so ScrollBarTest covers the mapping. A list of size rows shows rows of them from at; its knob
 * (KNOB_W x KNOB_H) moves over h px from y. The wheel stays with each list.
 */
final class ScrollBar {
    private ScrollBar() {}

    static final int KNOB_W = 6, KNOB_H = 15;
    /** the click area's extra px on each side of the knob; the caller tests its rows and buttons first, so they keep theirs */
    static final int PAD = 1;

    /** the knob's top for at (the drawn spot, rounded down) */
    static int knobY(int y, int h, int size, int rows, int at) { return y + (h - KNOB_H) * at / (size - rows); }

    /** the pointer is on the bar: the knob's column (with PAD) over the knob's whole travel; never when all rows show */
    static boolean hit(double mx, double my, int x, int y, int h, int size, int rows) {
        return size > rows && mx >= x - PAD && mx < x + KNOB_W + PAD && my >= y && my < y + h;
    }

    /** the at whose knob top is nearest to top (clamped to the travel); on a tie, current, else the at nearest the exact share */
    static int atFor(double top, int y, int h, int size, int rows, int current) {
        int max = size - rows, travel = h - KNOB_H;
        if (max <= 0) return 0;
        if (travel <= 0) return Math.max(0, Math.min(current, max));
        double t = Math.max(0, Math.min(travel, top - y)), exact = t * max / travel;
        int best = -1;
        double bestD = 0, bestE = 0;
        int lo = Math.max(0, (int) Math.floor((t - 1) * max / travel) - 1), hi = Math.min(max, (int) Math.ceil((t + 1) * max / travel) + 1);
        for (int a = lo; a <= hi; a++) {  /* every at drawn within a pixel of t, and the two around it */
            double d = Math.abs(knobY(0, h, size, rows, a) - t), e = Math.abs(a - exact);
            boolean better = best < 0 || d < bestD || d == bestD && (a == current || best != current && e < bestE);
            if (better) { best = a; bestD = d; bestE = e; }
        }
        return best;
    }

    /** where the pointer holds the knob, from its top: the press point on the knob, else its middle (a track click centers it) */
    static double grab(double my, int y, int h, int size, int rows, int at) {
        int top = knobY(y, h, size, rows, at);
        return my >= top && my < top + KNOB_H ? my - top : KNOB_H / 2.0;
    }

    /** one list's bar: the knob's left x, its travel (y, h), the rows shown, the list's size now (-1 when the list is not
     *  shown), its scroll now and how to set it */
    record Bar(int x, int y, int h, int rows, IntSupplier size, IntSupplier at, IntConsumer set) {
        /** for the self tests: the knob's middle (x, y), at, the last at, the travel's top and height */
        int[] probe() {
            int n = size.getAsInt(), a = at.getAsInt();
            return n <= rows ? null : new int[]{x + KNOB_W / 2, knobY(y, h, n, rows, a) + KNOB_H / 2, a, n - rows, y, h};
        }
    }

    /** a screen's drag: the bar the left button holds, until it is let go, the list's size changes or the list closes */
    static final class Grip {
        private Bar bar;
        private int size;
        private double grab;

        /** a press: on the bar it takes the click (true), sets the scroll (a track click centers the knob on the pointer) and holds */
        boolean press(double mx, double my, Bar b) {
            bar = null;
            int n = b.size().getAsInt(), at = b.at().getAsInt();
            if (!hit(mx, my, b.x(), b.y(), b.h(), n, b.rows())) return false;
            grab = ScrollBar.grab(my, b.y(), b.h(), n, b.rows(), at);
            bar = b;
            size = n;
            b.set().accept(atFor(my - grab, b.y(), b.h(), n, b.rows(), at));
            return true;
        }

        /** a move with the button down: the held knob follows the pointer (true), wherever the pointer is */
        boolean drag(double my) {
            if (bar == null) return false;
            if (bar.size().getAsInt() != size) { bar = null; return false; }
            bar.set().accept(atFor(my - grab, bar.y(), bar.h(), size, bar.rows(), bar.at().getAsInt()));
            return true;
        }

        /** the button let go: true when it held a bar */
        boolean release() { boolean held = bar != null; bar = null; return held; }
    }
}
