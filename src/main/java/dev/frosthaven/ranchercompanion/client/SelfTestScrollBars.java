package dev.frosthaven.ranchercompanion.client;

import static dev.frosthaven.ranchercompanion.client.SelfTest.quiet;
import static dev.frosthaven.ranchercompanion.client.SelfTest.step;

import java.util.function.Consumer;
import java.util.function.Supplier;
import net.minecraft.client.gui.screens.Screen;

/**
 * The scroll bars' drag in the real game, through the screen's own mouseClicked, mouseDragged and mouseReleased (Shane,
 * 2026-12-20: "works with scroll wheel but i cant actually drag it"). A knob is read as the screen's knob() probe: its
 * middle (x, y), at, the last at, the travel's top and height. Each list starts and ends scrolled to the top.
 */
final class SelfTestScrollBars {
    private SelfTestScrollBars() {}

    /** a screen with a scroll bar: the screen, its knob probe, the test pointer it draws hovers at */
    record Bar(Supplier<? extends Screen> screen, Supplier<int[]> knob, Consumer<int[]> mouse) {
        int[] k() { return screen.get() == null ? null : knob.get(); }
        void press(double x, double y) { var s = screen.get(); if (s != null) { s.mouseClicked(x, y, 0); point(x, y); } }
        void drag(double x, double y) { var s = screen.get(); if (s != null) { s.mouseDragged(x, y, 0, x - px, y - py); point(x, y); } }
        void release() { var s = screen.get(); if (s != null) s.mouseReleased(px, py, 0); }
        void point(double x, double y) { px = x; py = y; mouse.accept(new int[]{(int) x, (int) y}); }

        /** a whole drag of the knob to the top (or the end) and let go */
        void dragTo(boolean end) {
            int[] k = k();
            if (k == null) return;
            press(k[0], k[1]);
            drag(k[0], end ? k[1] + 1000 : k[1] - 1000);
            release();
        }
    }

    /** the pointer and the knob's top at the press */
    private static double px, py, pressY;
    private static int top0, at0;

    /** the knob drawn where the pointer holds it: its top is the pointer less the grab, within half a step and a pixel */
    private static boolean follows(int[] k) {
        int travel = k[5] - 15, slack = travel / Math.max(1, k[3]) / 2 + 1;
        return Math.abs((k[1] - 7) - (py - (pressY - top0))) <= slack;
    }

    /** the knob pressed and dragged to the middle, past the end and back to the top, then a track click */
    static void steps(String name, Bar b) {
        step(name + "_drag_top", 10, () -> {
            int[] k = b.k();
            if (k == null) return;
            at0 = k[2]; top0 = k[1] - 7; pressY = k[1] + 4;  /* low on the knob: the grab offset matters */
            b.press(k[0], pressY);
        }, () -> { int[] k = b.k(); return k != null && k[2] == at0 && k[2] == 0; });
        step(name + "_drag_middle", 10, () -> {
            int[] k = b.k();
            if (k != null) b.drag(px + 1, pressY + (k[4] + (k[5] - 15) / 2 - top0));
        }, () -> {  /* a list of one step has no at between the ends: then only the knob following the pointer counts */
            int[] k = b.k();
            if (k != null) dev.frosthaven.ranchercompanion.RancherCompanion.LOG.info("[selftest] {} middle: at {} of {}, knob top {}, pointer {}, grab {}", name, k[2], k[3], k[1] - 7, py, pressY - top0);
            return k != null && (k[3] < 2 || k[2] > 0 && k[2] < k[3]) && follows(k);
        });
        step(name + "_drag_end", 10, () -> b.drag(px - 60, py + 400),  /* far below and off the bar: still held */
            () -> { int[] k = b.k(); return k != null && k[2] == k[3]; });
        step(name + "_drag_back", 10, () -> { b.drag(px + 60, py - 800); b.release(); b.drag(px, py + 800); },  /* let go: a later move does nothing */
            () -> { int[] k = b.k(); return k != null && k[2] == 0; });
        step(name + "_track_click", 10, () -> {
            int[] k = b.k();
            if (k == null) return;
            b.press(k[0], k[4] + k[5] * 3 / 4);  /* below the knob: it centers on the pointer */
        }, () -> { int[] k = b.k(); return k != null && k[2] > 0 && Math.abs(k[1] - py) <= (k[5] - 15) / Math.max(1, k[3]) / 2 + 2; });
        quiet(name + "_track_back", 5, () -> { b.release(); b.dragTo(false); b.point(2, 2); });
    }

    /** the knob dragged to the end, then a press dx px left of the knob on the first shown row (that row's last pixel)
     *  and let go: the row's own control takes it, not the bar */
    static void besides(String name, Bar b, int dx, java.util.function.BooleanSupplier check) {
        step(name + "_at_end", 10, () -> b.dragTo(true), () -> { int[] k = b.k(); return k != null && k[2] == k[3]; });
        SelfTest.stepUntil(name, 15, 3, () -> { int[] k = b.k(); if (k != null) { b.press(k[0] - 3 - dx, k[4] + 5); b.release(); } }, check);
    }
}
