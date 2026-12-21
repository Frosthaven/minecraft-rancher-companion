package dev.frosthaven.ranchercompanion.client.screen;

import static dev.frosthaven.ranchercompanion.client.screen.MailViews.CELL_X;
import static dev.frosthaven.ranchercompanion.client.screen.MailViews.CELL_Y;

import dev.frosthaven.ranchercompanion.block.MailMenu;
import dev.frosthaven.ranchercompanion.mail.MailRules;
import dev.frosthaven.ranchercompanion.net.MailAct;
import dev.frosthaven.ranchercompanion.net.MailSync;
import dev.frosthaven.ranchercompanion.net.MailTakeAll;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;

/**
 * An open letter's attachment cells (spec, Mail; 0.13.1). Up to MailRules.ATTACH: one row 20 apart, as before 0.13.1. A
 * bigger letter (six from a player, up to MailRules.SYSTEM_ATTACH from a quest): rows of COLS cells 18 apart (an
 * inventory's), GRID_ROWS of them shown and the rest by the cells' own scroll bar right beside them (ScrollBar, drag and
 * wheel); "Delivered by" stays on the bottom row's right. A click takes one stack in the Inbox, a shift-click all of them.
 */
final class MailCells {
    static final int COLS = 6, PITCH = 18, GRID_ROWS = 2;

    private final MailScreen s;
    int scroll;

    MailCells(MailScreen s) { this.s = s; }

    static boolean grid(MailSync.Mail m) { return m.items().size() > MailRules.ATTACH; }

    static int count(MailSync.Mail m) { return grid(m) ? m.items().size() : MailRules.ATTACH; }

    static int rows(MailSync.Mail m) { return grid(m) ? (m.items().size() + COLS - 1) / COLS : 1; }

    static int shownRows(MailSync.Mail m) { return Math.min(GRID_ROWS, rows(m)); }

    /** the cells' right edge (window x): after the cells and their scroll bar */
    static int right(MailSync.Mail m) {
        if (!grid(m)) return CELL_X + MailRules.ATTACH * 20;
        return CELL_X + COLS * PITCH + (rows(m) > GRID_ROWS ? ScrollBar.KNOB_W + 2 : 0);
    }

    /** slot i's cell (left, top) on screen, or null while it is scrolled out */
    int[] cell(MailSync.Mail m, int i) {
        int l = s.getGuiLeft(), t = s.getGuiTop();
        if (!grid(m)) return i < MailRules.ATTACH ? new int[]{l + CELL_X + i * 20, t + CELL_Y} : null;
        int r = i / COLS - scroll, shown = shownRows(m);
        if (i >= m.items().size() || r < 0 || r >= shown) return null;
        return new int[]{l + CELL_X + i % COLS * PITCH, t + CELL_Y - (shown - 1 - r) * PITCH};
    }

    /** the cells' scroll bar (shown while more rows than GRID_ROWS); null for a letter without rows of cells */
    ScrollBar.Bar knob(MailSync.Mail m) {
        if (m == null || !grid(m)) return null;
        int shown = shownRows(m);
        return new ScrollBar.Bar(s.getGuiLeft() + CELL_X + COLS * PITCH + 1, s.getGuiTop() + CELL_Y - (shown - 1) * PITCH - 1, shown * PITCH, shown, () -> {
            MailSync.Mail now = s.composing ? null : s.letter(s.open);
            return now == null || !now.id().equals(m.id()) ? -1 : rows(now);
        }, () -> scroll, v -> scroll = v);
    }

    /** the server takes a letter's items at once (MailTakeAll; a server before 0.13.1 does not) */
    static boolean takesAll() {
        var c = Minecraft.getInstance().getConnection();
        return c != null && c.hasChannel(MailTakeAll.TYPE);
    }

    void draw(GuiGraphics g, MailSync.Mail m, boolean takeable, int mx, int my) {
        var font = Minecraft.getInstance().font;
        scroll = Math.max(0, Math.min(scroll, rows(m) - shownRows(m)));
        for (int i = 0; i < count(m); i++) {
            int[] c = cell(m, i);
            if (c == null) continue;
            int cx = c[0], cy = c[1];
            g.blit(MailScreen.TEX, cx - 1, cy - 1, MailMenu.INV_X - 1, MailMenu.INV_Y - 1, 18, 18);
            ItemStack it = i < m.items().size() ? m.items().get(i) : ItemStack.EMPTY;
            if (it.isEmpty()) continue;
            g.renderItem(it, cx, cy);
            g.renderItemDecorations(font, it, cx, cy);
            if (Art.in(mx, my, cx, cy, 16, 16)) {
                g.fill(cx, cy, cx + 16, cy + 16, 0x80FFFFFF);
                List<Component> tp = new java.util.ArrayList<>(Screen.getTooltipFromItem(Minecraft.getInstance(), it));
                tp.add(Component.translatable(takeable ? "screen.rancher_companion.mail.take.tip" : "screen.rancher_companion.mail.attached.tip").withStyle(ChatFormatting.GRAY));
                if (takeable && MailViews.itemCount(m) > 1 && takesAll()) tp.add(Component.translatable("screen.rancher_companion.mail.take_all.tip").withStyle(ChatFormatting.GRAY));
                s.tip = tp;
            }
        }
        ScrollBar.Bar b = knob(m);
        if (b != null && rows(m) > shownRows(m)) {
            Art.scrollTrack(g, b.x(), b.y(), b.y() + b.h());
            Art.scrollKnob(g, b);
        }
    }

    /** a press on the cells or their bar: true when it took the click */
    boolean click(MailSync.Mail m, boolean takeable, double mx, double my) {
        for (int i = 0; i < count(m); i++) {
            int[] c = cell(m, i);
            if (c == null || !Art.in(mx, my, c[0], c[1], 16, 16)) continue;
            if (takeable && i < m.items().size() && !m.items().get(i).isEmpty()) {
                if ((Screen.hasShiftDown() || MailScreen.testShift) && takesAll()) s.act(new MailTakeAll(s.getMenu().pos, m.id()));
                else s.act(MailAct.TAKE, m.id(), i);
            }
            return true;
        }
        ScrollBar.Bar b = knob(m);
        return b != null && s.grip.press(mx, my, b);
    }

    /** the wheel over the shown cells of a letter with more rows: one row a notch (true), else false (the text scrolls) */
    boolean scroll(MailSync.Mail m, double dy, double mx, double my) {
        int l = s.getGuiLeft(), t = s.getGuiTop(), top = t + CELL_Y - (shownRows(m) - 1) * PITCH;
        if (rows(m) <= GRID_ROWS || mx < l + CELL_X || mx >= l + right(m) || my < top || my >= t + CELL_Y + 16) return false;
        scroll = Math.max(0, Math.min(rows(m) - GRID_ROWS, scroll - (int) Math.signum(dy)));
        return true;
    }
}
