package dev.frosthaven.ranchercompanion.client.screen;

import dev.frosthaven.ranchercompanion.life.DietPick;
import static dev.frosthaven.ranchercompanion.client.screen.HatcheryScreen.BAR_Y;
import static dev.frosthaven.ranchercompanion.client.screen.HatcheryScreen.BW;
import static dev.frosthaven.ranchercompanion.client.screen.HatcheryScreen.HATCH_W;
import static dev.frosthaven.ranchercompanion.client.screen.HatcheryScreen.HATCH_X;
import static dev.frosthaven.ranchercompanion.client.screen.HatcheryScreen.HATCH_Y;
import static dev.frosthaven.ranchercompanion.client.screen.HatcheryScreen.IN_X;
import static dev.frosthaven.ranchercompanion.client.screen.HatcheryScreen.LIST_W;
import static dev.frosthaven.ranchercompanion.client.screen.HatcheryScreen.LIST_X;
import static dev.frosthaven.ranchercompanion.client.screen.HatcheryScreen.LIST_Y;
import static dev.frosthaven.ranchercompanion.client.screen.HatcheryScreen.OUT_X;
import static dev.frosthaven.ranchercompanion.client.screen.HatcheryScreen.REL_X;
import static dev.frosthaven.ranchercompanion.client.screen.HatcheryScreen.ROWS;
import static dev.frosthaven.ranchercompanion.client.screen.HatcheryScreen.ROW_H;

import dev.frosthaven.ranchercompanion.look.Lineage;
import dev.frosthaven.ranchercompanion.net.HatcheryEdit;
import dev.frosthaven.ranchercompanion.net.HatcheryView;
import dev.frosthaven.ranchercompanion.net.HatcheryView.Row;
import dev.frosthaven.ranchercompanion.ranch.Ranch;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;

/**
 * The hatchery's Roster tab (spec, Checkout: Roster on the hatchery screen; the hatchery picker): the nest (the egg slot:
 * in and out until Ready; its incubation on hover, Hatch once Ready), the drekki filed under the place shown with a model
 * portrait, the name and where each is (or how long it rests), a pencil on each row to name it (bright on an unnamed
 * one), then Check out, Check in and Release (with a confirm step). Another place (the picker): its nest is shown, not
 * used, and one Transfer here button takes Check out's and Check in's place.
 */
final class RosterTab {
    private final HatcheryScreen s;
    int scroll;

    RosterTab(HatcheryScreen s) { this.s = s; }

    private HatcheryView view() { return s.view; }

    private static final dev.frosthaven.ranchercompanion.ranch.Access.Group MANAGE = dev.frosthaven.ranchercompanion.ranch.Access.Group.MANAGE, HANDLE = dev.frosthaven.ranchercompanion.ranch.Access.Group.HANDLE,
        TAKE_OUT = dev.frosthaven.ranchercompanion.ranch.Access.Group.TAKE_OUT, OWNER = dev.frosthaven.ranchercompanion.ranch.Access.Group.OWNER;

    /** an unnamed drekki's row shows its bloodline */
    static boolean unnamed(Row r) { return r.name().getString().equals(Lineage.of(r.line()).name()); }

    // ---- what each button may do now, and why not ----

    Component checkOutWhy(Row r) {
        if (r == null) return Component.translatable("screen.rancher_companion.pick");
        if (s.access.need(TAKE_OUT, r) != null) return s.access.need(TAKE_OUT, r);
        if (r.rest() > 0) return Component.translatable("screen.rancher_companion.resting_why", r.rest());
        if (r.breeding()) return Component.translatable("screen.rancher_companion.breeding_why");
        if (r.mentoring()) return Component.translatable("screen.rancher_companion.mentoring_why");
        return switch (r.where()) {
            case HatcheryView.WITH_YOU, HatcheryView.CARRIED -> Component.translatable("screen.rancher_companion.already_out");
            case HatcheryView.ELSEWHERE -> Component.translatable("screen.rancher_companion.lives_at", r.place());
            case HatcheryView.TOMB -> Component.translatable("screen.rancher_companion.ghost_stays");
            default -> null;
        };
    }

    /** a drekki is out: one in this list, or (the picker's list) any of the viewer's */
    private boolean anyOut() {
        if (s.sites != null) return s.sites.anyOut();
        for (Row r : view().rows()) if (r.where() == HatcheryView.WITH_YOU || r.where() == HatcheryView.CARRIED) return true;
        return false;
    }

    /** the selected row when it is employed: Check in recalls that one (spec, Go here: Employed) */
    Row employed() {
        Row sel = s.row(s.selected);
        return sel != null && sel.where() == HatcheryView.EMPLOYED ? sel : null;
    }

    Component checkInWhy() {
        if (!s.access.isOwner() && s.access.need(TAKE_OUT) != null && employed() != null && !employed().mine()) return s.access.need(TAKE_OUT);  /* calling one back: Take out */
        if (!anyOut() && employed() == null) return Component.translatable("screen.rancher_companion.none_out");
        if (view().here() >= 20) return Component.translatable("screen.rancher_companion.full");
        return null;
    }

    Component releaseWhy(Row r) {
        if (r == null) return Component.translatable("screen.rancher_companion.pick");
        if (s.access.need(OWNER, r) != null) return s.access.need(OWNER, r);
        if (r.where() == HatcheryView.ELSEWHERE) return Component.translatable("screen.rancher_companion.lives_at", r.place());
        if (s.remote() && r.where() == HatcheryView.HERE) return Component.translatable("screen.rancher_companion.release_there", s.view.title());
        return null;
    }

    /** Transfer here, on another place's drekki: to this hatchery, while it has room */
    Component transferWhy(Row r) {
        if (s.access.need(MANAGE) != null) return s.access.need(MANAGE);
        if (r == null) return Component.translatable("screen.rancher_companion.pick");
        /* one out, carried or employed comes here only when its owner calls it back */
        if (s.access.need(TAKE_OUT, r) != null && (r.where() == HatcheryView.WITH_YOU || r.where() == HatcheryView.CARRIED || r.where() == HatcheryView.EMPLOYED)) return s.access.need(TAKE_OUT, r);
        if (r.breeding()) return Component.translatable("screen.rancher_companion.transfer_breeding");
        if (r.mentoring()) return Component.translatable("screen.rancher_companion.mentoring_why");
        if (r.where() == HatcheryView.TOMB) return Component.translatable("screen.rancher_companion.ghost_stays");
        if (s.sites.hereCount() >= 20) return Component.translatable("screen.rancher_companion.full");
        return null;
    }

    // ---- the mentor (spec, Mentoring; Shane, 2026-11-28) ----

    /** the left well's rows (tools/screen_textures.py hatchery): the nest's one row under the straw (its text, or Hatch
     *  at HATCH_Y), then the mentor panel (Shane, 2026-11-29: no rule, moved up) */
    static final int EGG_TEXT_Y = 54, MENTOR_TITLE_Y = 71, MENTOR_NAME_Y = 82, MENTOR_BTN_Y = 92;
    /** the settings gear's x from the screen's left: "Mentor" and the gear centered together in the well (its 8 x 8
     *  glyph; a 10 x 10 hit spot around it) */
    static int gearX() {
        int w = Minecraft.getInstance().font.width(Component.translatable("screen.rancher_companion.mentor"));
        return 40 - (w + 11) / 2 + w + 3;
    }

    /** the shown place's mentor row, or null */
    Row mentorRow() { return view().rows().stream().filter(Row::mentoring).findFirst().orElse(null); }

    /** why the selected drekki cannot become this hatchery's mentor, or null */
    Component mentorWhy(Row r) {
        if (s.access.need(MANAGE) != null) return s.access.need(MANAGE);
        if (r == null) return Component.translatable("screen.rancher_companion.mentor.pick");
        if (r.where() != HatcheryView.HERE) return Component.translatable("screen.rancher_companion.mentor.here");
        if (r.ghost()) return Component.translatable("screen.rancher_companion.ghost_stays");
        if (r.stage() < 3) return Component.translatable("screen.rancher_companion.mentor.mature");
        return null;
    }

    /** the well's lower half: "Mentor" with its settings gear, its name (or None) and Set mentor or Cancel; another
     *  hatchery's is shown, not set */
    private void mentor(GuiGraphics g, int mx, int my) {
        Font font = Minecraft.getInstance().font;
        int L = s.getGuiLeft(), T = s.getGuiTop();
        if (s.remote() && s.sites.shownPlace().none()) return;  /* No hatchery has no mentor */
        Component title = Component.translatable("screen.rancher_companion.mentor");
        g.drawString(font, title, L + (s.remote() ? 40 - font.width(title) / 2 : gearX() - 3 - font.width(title)), T + MENTOR_TITLE_Y, Art.THREAD, false);
        Component rancher = s.stableRancher();
        if (rancher != null) { stableMentor(g, font, rancher, L, T, mx, my); return; }
        Row m = mentorRow();
        Component name = m != null ? m.name() : Component.translatable("screen.rancher_companion.mentor.none");
        String shown = font.plainSubstrByWidth(name.getString(), 56);
        if (m != null) Art.name(g, font, name, L + 40 - Math.min(56, font.width(name)) / 2, T + MENTOR_NAME_Y, 56, Art.THREAD);
        else g.drawString(font, shown, L + 40 - font.width(shown) / 2, T + MENTOR_NAME_Y, Art.DIM, false);
        if (s.remote()) return;
        boolean gear = Art.in(mx, my, L + gearX() - 1, T + MENTOR_TITLE_Y - 1, 10, 10);
        Art.gear(g, L + gearX(), T + MENTOR_TITLE_Y, gear ? Art.THREAD : Art.DIM);
        if (gear) s.tip = List.of(s.access.need(MANAGE) != null ? s.access.need(MANAGE) : Component.translatable("screen.rancher_companion.mentor.gear"));
        Row sel = s.row(s.selected);
        Component why = m != null ? s.access.need(MANAGE) : mentorWhy(sel);
        boolean hover = Art.in(mx, my, L + HATCH_X, T + MENTOR_BTN_Y, HATCH_W, Art.BTN_H);
        Art.button(g, HatcheryScreen.SPR, font, L + HATCH_X, T + MENTOR_BTN_Y, HATCH_W, why != null ? Art.Btn.DISABLED : hover ? Art.Btn.HOVER : Art.Btn.NORMAL,
            Component.translatable(m != null ? "screen.rancher_companion.mentor.cancel" : "screen.rancher_companion.mentor.set"));
        if (hover) s.tip = List.of(why != null ? why : Component.translatable(m != null ? "screen.rancher_companion.mentor.cancel_tip" : "screen.rancher_companion.mentor.set_tip"));
    }

    /** a Drekki Stable's panel (0.11.2): its rancher colonist is the mentor (a person mark and the name; None without one),
     *  no Set mentor or Cancel; the settings gear as at any hatchery */
    private void stableMentor(GuiGraphics g, Font font, Component rancher, int L, int T, int mx, int my) {
        boolean none = rancher.getString().isEmpty();
        Component name = none ? Component.translatable("screen.rancher_companion.mentor.none") : rancher;
        int w = Math.min(46, font.width(name)), nx = L + 40 - (w + 11) / 2 + 11;
        Art.people(g, nx - 11, T + MENTOR_NAME_Y + 1, none ? Art.DIM : Art.THREAD);
        Art.name(g, font, name, nx, T + MENTOR_NAME_Y, 46, none ? Art.DIM : Art.THREAD);
        if (Art.in(mx, my, nx - 11, T + MENTOR_NAME_Y - 1, w + 11, 10))
            s.tip = List.of(Component.translatable(none ? "screen.rancher_companion.mentor.rancher_none" : "screen.rancher_companion.mentor.rancher", rancher));
        if (s.remote()) return;
        boolean gear = Art.in(mx, my, L + gearX() - 1, T + MENTOR_TITLE_Y - 1, 10, 10);
        Art.gear(g, L + gearX(), T + MENTOR_TITLE_Y, gear ? Art.THREAD : Art.DIM);
        if (gear) s.tip = List.of(s.access.need(MANAGE) != null ? s.access.need(MANAGE) : Component.translatable("screen.rancher_companion.mentor.gear"));
    }

    // ---- drawing ----

    void render(GuiGraphics g, int mx, int my) {
        nest(g, mx, my);
        roster(g, mx, my);
        Row sel = s.row(s.selected);
        if (s.remote()) s.bar(g, mx, my, OUT_X, IN_X + BW - OUT_X, Component.translatable("screen.rancher_companion.transfer"), transferWhy(sel), false);
        else {
            s.bar(g, mx, my, OUT_X, Component.translatable("screen.rancher_companion.check_out"), checkOutWhy(sel), false);
            s.bar(g, mx, my, IN_X, Component.translatable("screen.rancher_companion.check_in"), checkInWhy(), false);
        }
        s.bar(g, mx, my, REL_X, Component.translatable("screen.rancher_companion.release"), releaseWhy(sel), true);
    }

    private void nest(GuiGraphics g, int mx, int my) {
        Font font = Minecraft.getInstance().font;
        int L = s.getGuiLeft(), T = s.getGuiTop(), ex = L + dev.frosthaven.ranchercompanion.block.HatcheryMenu.NEST_X, ey = T + dev.frosthaven.ranchercompanion.block.HatcheryMenu.NEST_Y;
        mentor(g, mx, my);  /* the well's lower half (Shane, 2026-11-28: the egg up top, the mentor below) */
        boolean none = s.remote() && s.sites.shownPlace().none();
        if (view().egg().isEmpty()) {
            rowText(g, font, Component.translatable(none ? "screen.rancher_companion.no_nest" : "screen.rancher_companion.empty_nest"), L, T, Art.DIM);  /* "Empty Nest" only (Shane, 2026-11-26) */
            return;
        }
        /* here the egg itself is the nest slot's item (HatcheryMenu): drawn with the slots; in and out by click. Another
           hatchery's egg is drawn, not a slot: it cannot be touched from here */
        if (s.remote()) g.renderItem(view().egg(), ex, ey);
        /* ready: one row in Empty Nest's place (Shane, 2026-11-29): Hatch, or why it cannot hatch (the first reason; every
           reason on hover), or, at another hatchery, "Hatch it there" */
        if (view().ready()) {
            if (s.remote()) {
                rowText(g, font, Component.translatable("screen.rancher_companion.hatch_there"), L, T, Art.DIM);
            } else if (view().problems().isEmpty()) {
                boolean hover = Art.in(mx, my, L + HATCH_X, T + HATCH_Y, HATCH_W, Art.BTN_H);
                Component why = s.access.need(MANAGE);
                Art.button(g, HatcheryScreen.SPR, font, L + HATCH_X, T + HATCH_Y, HATCH_W, why != null ? Art.Btn.DISABLED : hover ? Art.Btn.HOVER : Art.Btn.NORMAL,
                    Component.translatable("screen.rancher_companion.hatch"));
                if (hover && why != null) s.tip = List.of(why);
            } else {
                rowText(g, font, Component.translatable("message.rancher_companion.hatch." + (HatcheryScreen.reasonForTest != null ? HatcheryScreen.reasonForTest : view().problems().get(0))), L, T, Art.WARN);
                if (Art.in(mx, my, L + HATCH_X, T + HATCH_Y, HATCH_W, Art.BTN_H))
                    s.tip = view().problems().stream().map(p -> (Component) Component.translatable("message.rancher_companion.hatch." + p)).toList();
            }
        }
        if (Art.in(mx, my, ex, ey, 16, 16)) s.tip = s.tooltipOf(view().egg());
    }

    /** the nest's row (HATCH_Y, a button's height): the text at full size when it fits the well, else in two lines at
     *  three quarters size in the same row (Shane, 2026-11-29: a reason never takes a new line or is cut) */
    static final int ROW_W = HATCH_W + 2;

    private static void rowText(GuiGraphics g, Font font, Component t, int L, int T, int color) {
        if (font.width(t) <= ROW_W) { g.drawString(font, t, L + 40 - font.width(t) / 2, T + EGG_TEXT_Y, color, false); return; }
        float k = 0.75f;
        var lines = font.split(t, (int) (ROW_W / k));
        int n = Math.min(2, lines.size());
        g.pose().pushPose();
        g.pose().translate(L + 40, T + HATCH_Y + (Art.BTN_H - n * 9 * k) / 2f + 0.5f, 0);
        g.pose().scale(k, k, 1);
        for (int i = 0; i < n; i++) g.drawString(font, lines.get(i), -font.width(lines.get(i)) / 2, i * 9, color, false);
        g.pose().popPose();
    }

    private void roster(GuiGraphics g, int mx, int my) {
        Font font = Minecraft.getInstance().font;
        int L = s.getGuiLeft(), T = s.getGuiTop();
        /* the sort icons in the old "Your drekki" header's place (Shane, 2026-12-20) */
        var sortTip = SortBar.draw(g, L + ScreenSort.ROSTER_X, T + ScreenSort.Y, s.sort.of(ListSorts.ROSTER), mx, my);
        if (sortTip != null) s.tip = sortTip;
        boolean none = s.remote() && s.sites.shownPlace().none();
        if (!none) {
            Component here = Component.translatable(s.remote() ? "screen.rancher_companion.there_count" : "screen.rancher_companion.here_count", view().here(), 20);
            g.drawString(font, here, L + 214 - font.width(here), T + 25, Art.DIM, false);
        }
        List<Row> rows = view().rows();
        if (rows.isEmpty()) {
            g.drawString(font, Component.translatable("screen.rancher_companion.no_drekki"), L + 84, T + LIST_Y + 6, Art.DIM, false);
            return;
        }
        for (int i = 0; i < ROWS && i + scroll < rows.size(); i++) {
            Row r = rows.get(i + scroll);
            int x = L + LIST_X, y = T + LIST_Y + i * ROW_H;
            s.rowBox(g, x, y, LIST_W, r.id().equals(s.selected), Art.in(mx, my, x, y, LIST_W, ROW_H - 1));
            s.portrait(g, r, x + 1, y);
            Art.name(g, font, r.name(), x + 22, y + 2, LIST_W - 22 - 26 - 12 * icons(r), Art.THREAD);
            /* its stat ranks (Drekki stats, 0.11.0): four small letters at the line's right end, the stat named on hover; the
               where line gives up that width (cut, whole on hover) */
            int[] ranks = StatArt.rowRanks(view().pos(), r.id());
            int star = ranks == null ? BloodStar.NONE : BloodStar.of(StatArt.rowBlood(view().pos(), r.id()), r.line());
            int whereW = LIST_W - 22 - (ranks == null ? 2 : StatArt.STRIP_W + 6 + (star != BloodStar.NONE ? BloodStar.width(font) + 2 : 0));
            Component at = where(r);
            boolean cut = Art.nameFit(g, font, at, x + 22, y + 11, whereW, r.breeding() ? HatcheryScreen.BREEDING : r.rest() > 0 ? HatcheryScreen.REST : r.where() == HatcheryView.HERE ? Art.GLOW : Art.DIM);
            if (Art.in(mx, my, x + 22, y + 10, whereW, 10)) {
                Component lent = lentTip(at);  /* "@Sam" on the row, "Lent to Sam" on hover (Shane, 2026-12-08) */
                if (lent != null) s.tip = List.of(lent); else if (cut) s.tip = List.of(at);
            }
            var starTip = BloodStar.draw(g, font, star, x + LIST_W - StatArt.STRIP_W - 5 - BloodStar.width(font), y + 11, mx, my);  /* rare blood: the small star before the letters */
            if (starTip != null) s.tip = starTip;
            if (ranks != null) {
                int over = StatArt.strip(g, font, ranks, x + LIST_W - StatArt.STRIP_W - 3, y + 11, mx, my);
                if (over >= 0) s.tip = StatArt.cellTip(dev.frosthaven.ranchercompanion.life.Ranks.Stat.values()[over], ranks[over]);
            }
            /* one that cannot be checked out (at a job, breeding, resting, mentoring): dimmed, its selection too, so it does not
               read as a valid pick (Shane, 2026-11-28); its pencil and i stay bright and work */
            if (held(r)) g.fill(x, y, x + LIST_W, y + ROW_H - 1, 0x99170e1b);
            if (s.sites != null && s.access.need(HANDLE) == null) pen(g, r, x + LIST_W - 24, y + 2, mx, my);  /* renaming: Handle */
            infoButton(g, x + LIST_W - 12, y + 2, mx, my);
            int ix = x + LIST_W - 36;
            if (eyeShown(r)) { eye(g, r, ix, y + 2, mx, my); ix -= 12; }  /* the eye first, beside the pencil (Hidden; Shane, 2026-12-08) */
            if (callShown(r)) { rowIcon(g, true, ix, y + 2, mx, my); ix -= 12; }
            if (takeShown(r)) { rowIcon(g, false, ix, y + 2, mx, my); ix -= 12; }
            int pick = DietIcons.rosterPick(view().pos(), r.id());  /* a pup's picked diet (Pup diet pick): its food; Random shows nothing (Shane, 2026-12-08) */
            if (r.stage() == 1 && pick > DietPick.RANDOM && DietIcons.mark(g, ix, y + 2, pick, mx, my)) s.tip = DietIcons.tip(pick, null);
        }
        Art.scrollKnob(g, bar());
    }

    /** the list's scroll bar (ScrollBar), shown on the Roster tab */
    ScrollBar.Bar bar() {
        return new ScrollBar.Bar(s.getGuiLeft() + 217, s.getGuiTop() + LIST_Y, ROWS * ROW_H, ROWS, () -> s.breeding() ? -1 : view().rows().size(), () -> scroll, v -> scroll = v);
    }

    /** a row's Return home: one out with someone else, called home by its owner (or Take out when it is not lent, or the
     *  Manage player who lent it) */
    boolean callShown(Row r) {
        int f = s.flagsOn(r.id());
        if ((f & dev.frosthaven.ranchercompanion.net.HatcheryModes.Extra.AWAY) == 0) return false;
        if ((f & dev.frosthaven.ranchercompanion.net.HatcheryModes.Extra.LENDER) != 0) return true;
        return r.mine() || (f & dev.frosthaven.ranchercompanion.net.HatcheryModes.Extra.LENT) == 0 && (s.groupsOn(r.id()) & TAKE_OUT.bit) != 0;
    }

    /** a row's Take ownership: another owner's drekki the viewer has Owner rights on (a grant or a tier) */
    boolean takeShown(Row r) {
        return !r.mine() && (s.groupsOn(r.id()) & OWNER.bit) != 0 && !r.ghost() && r.where() != HatcheryView.EMPLOYED && r.where() != HatcheryView.TOMB;
    }

    /** a row's eye (spec, Hidden at the hatchery): the server offers it on a drekki at home, not a ghost */
    boolean eyeShown(Row r) { return (s.flagsOn(r.id()) & dev.frosthaven.ranchercompanion.net.HatcheryModes.Extra.EYE) != 0; }

    boolean hidden(Row r) { return (s.flagsOn(r.id()) & dev.frosthaven.ranchercompanion.net.HatcheryModes.Extra.HIDDEN) != 0; }

    /** away (out, lent, carried, employed): in the world whatever the eye says; the eye still toggles (it applies at home) */
    boolean eyeAway(Row r) { return (s.flagsOn(r.id()) & dev.frosthaven.ranchercompanion.net.HatcheryModes.Extra.AWAY_EYE) != 0; }

    /** why the viewer may not toggle this row's eye, or null: Handle on the drekki (its owner has every group) */
    Component eyeWhy(Row r) {
        if ((s.groupsOn(r.id()) & HANDLE.bit) != 0) return null;
        Component need = s.access.need(HANDLE);
        return need != null ? need : Component.translatable("screen.rancher_companion.need", s.access.ownerName(),
            Component.translatable("screen.rancher_companion.access.handle"));
    }

    /** the eye: open while it is in the world, shut while hidden; dim when the viewer may not toggle it */
    private void eye(GuiGraphics g, Row r, int x, int y, int mx, int my) {
        boolean hover = Art.in(mx, my, x - 1, y - 1, 11, 10), shut = hidden(r);
        Component why = eyeWhy(r);
        Art.seen(g, x, y + 1, !shut, why != null ? Art.DIM : hover ? Art.GLOW : shut ? Art.DIM : Art.THREAD);
        if (!hover) return;
        List<Component> tip = new java.util.ArrayList<>();
        tip.add(Component.translatable(shut ? "screen.rancher_companion.row.hidden" : "screen.rancher_companion.row.visible"));
        tip.add((why != null ? why : Component.translatable(shut ? "screen.rancher_companion.row.show.tip" : "screen.rancher_companion.row.hide.tip")).copy().withStyle(net.minecraft.ChatFormatting.GRAY));
        if (eyeAway(r)) tip.add(Component.translatable("screen.rancher_companion.row.away").withStyle(net.minecraft.ChatFormatting.GRAY));
        s.tip = tip;
    }

    /** the row's extra icons, right to left before the pencil: the eye, Return home, Take ownership, a pup's diet pick */
    private int icons(Row r) { return (eyeShown(r) ? 1 : 0) + (callShown(r) ? 1 : 0) + (takeShown(r) ? 1 : 0) + (r.stage() == 1 && DietIcons.rosterPick(view().pos(), r.id()) > DietPick.RANDOM ? 1 : 0); }

    /** a drekki that cannot be checked out from here now */
    static boolean held(Row r) { return r.where() == HatcheryView.EMPLOYED || r.breeding() || r.rest() > 0 || r.mentoring(); }

    /** a row's Return home (a house) or Take ownership (a key), its label on hover */
    private void rowIcon(GuiGraphics g, boolean call, int x, int y, int mx, int my) {
        boolean hover = Art.in(mx, my, x - 1, y - 1, 11, 10);
        int c = hover ? Art.GLOW : Art.THREAD;
        if (call) Art.house(g, x, y, c); else Art.key(g, x, y + 2, c);
        if (hover) s.tip = List.of(Component.translatable(call ? "screen.rancher_companion.row.call_back" : "screen.rancher_companion.drekki.take"),
            Component.translatable(call ? "screen.rancher_companion.row.call_back.tip" : "screen.rancher_companion.row.take.tip").withStyle(net.minecraft.ChatFormatting.GRAY));
    }

    /** a row's pencil: bright on an unnamed drekki, so naming one needs no name tag (Shane, 2026-11-28) */
    private void pen(GuiGraphics g, Row r, int x, int y, int mx, int my) {
        boolean hover = Art.in(mx, my, x - 1, y - 1, 10, 10), bare = unnamed(r);
        Art.pencil(g, x, y, hover ? Art.GLOW : bare ? Art.THREAD : Art.DIM);
        if (hover) s.tip = List.of(Component.translatable(bare ? "screen.rancher_companion.name_drekki" : "screen.rancher_companion.rename_drekki"));
    }

    /** a row's "i": its info popup (traits, astral, a close model) */
    private void infoButton(GuiGraphics g, int x, int y, int mx, int my) {
        boolean hover = Art.in(mx, my, x - 1, y - 1, 10, 10);
        Art.info(g, x, y, hover ? Art.GLOW : Art.DIM);
        if (hover) s.tip = List.of(Component.translatable("screen.rancher_companion.info.tip"));
    }

    /** the hover of a row's short loan line "@<player>": "Lent to <player>"; null for any other line */
    static Component lentTip(Component at) {
        if (!(at.getContents() instanceof net.minecraft.network.chat.contents.TranslatableContents tc)
            || !"screen.rancher_companion.where.lent_to".equals(tc.getKey())) return null;
        return Component.translatable("screen.rancher_companion.where.lent_to.tip", tc.getArgs());
    }

    /** the roster column: breeding, or how long it rests after a pairing, else where it is */
    Component where(Row r) {
        if (r.breeding()) return Component.translatable("screen.rancher_companion.where.breeding");
        if (r.rest() > 0) return Component.translatable("screen.rancher_companion.where.resting", r.rest());
        if (r.mentoring()) return Component.translatable("screen.rancher_companion.where.mentoring");
        if (!r.note().getString().isEmpty()) return r.note();  /* out with someone else, or another owner's */
        return switch (r.where()) {
            case HatcheryView.HERE -> Component.translatable(s.remote() ? "screen.rancher_companion.where.there" : "screen.rancher_companion.where.here");
            case HatcheryView.WITH_YOU -> Component.translatable("screen.rancher_companion.where.with_you");
            case HatcheryView.CARRIED -> Component.translatable("screen.rancher_companion.where.carried");
            case HatcheryView.EMPLOYED -> r.place().getString().isEmpty() ? Component.translatable("screen.rancher_companion.where.employed") : r.place();  /* its job's title */
            case HatcheryView.ELSEWHERE -> Component.translatable("screen.rancher_companion.where.at", r.place());
            case HatcheryView.TOMB -> Component.translatable("screen.rancher_companion.where.tomb");
            default -> Component.translatable("screen.rancher_companion.where.none");
        };
    }

    // ---- input ----

    boolean click(double mx, double my) {
        int L = s.getGuiLeft(), T = s.getGuiTop();
        var key = SortBar.hit(mx, my, L + ScreenSort.ROSTER_X, T + ScreenSort.Y);
        if (key != null) { s.sort.click(ListSorts.ROSTER, key); return true; }
        List<Row> rows = view().rows();
        for (int i = 0; i < ROWS && i + scroll < rows.size(); i++) {
            int x = L + LIST_X, y = T + LIST_Y + i * ROW_H;
            if (!Art.in(mx, my, x, y, LIST_W, ROW_H - 1)) continue;
            Row r = rows.get(i + scroll);
            if (Art.in(mx, my, x + LIST_W - 13, y, 13, 12)) { s.info = new DrekkiInfo(s, r); HatcheryScreen.click(); return true; }
            if (s.sites != null && s.access.need(HANDLE) == null && Art.in(mx, my, x + LIST_W - 25, y, 12, 12)) { name(r, x, y); return true; }
            int ix = x + LIST_W - 37;
            if (eyeShown(r)) {
                if (Art.in(mx, my, ix, y, 12, 12)) { s.selected = r.id(); if (eyeWhy(r) == null) s.edit(HatcheryEdit.VISIBILITY, null, r.id(), hidden(r) ? "show" : "hide"); return true; }
                ix -= 12;
            }
            if (callShown(r)) { if (Art.in(mx, my, ix, y, 12, 12)) { s.selected = r.id(); s.edit(HatcheryEdit.CALL_BACK, null, r.id(), ""); return true; } ix -= 12; }
            if (takeShown(r) && Art.in(mx, my, ix, y, 12, 12)) { s.selected = r.id(); s.edit(HatcheryEdit.TAKE_OWNERSHIP, null, r.id(), ""); return true; }
            s.selected = r.id();
            return true;
        }
        if (s.grip.press(mx, my, bar())) return true;
        Row sel = s.row(s.selected);
        int by = T + BAR_Y;
        if (s.remote()) {
            if (Art.in(mx, my, L + OUT_X, by, IN_X + BW - OUT_X, Art.BTN_H) && transferWhy(sel) == null) { s.edit(HatcheryEdit.TRANSFER, null, sel.id(), ""); return true; }
        } else {
            if (Art.in(mx, my, L + OUT_X, by, BW, Art.BTN_H) && checkOutWhy(sel) == null) { s.send(Ranch.Action.CHECK_OUT, sel.id(), null); return true; }
            if (Art.in(mx, my, L + IN_X, by, BW, Art.BTN_H) && checkInWhy() == null) {
                Row job = employed();
                Runnable in = () -> s.send(Ranch.Action.CHECK_IN, job == null ? null : job.id(), null);
                ConfirmBox ask = job == null ? null : RecallAsk.of(s, job, in);  /* a recall from a job or a quest asks first */
                if (ask != null) s.ask(ask); else in.run();
                return true;
            }
            boolean manage = s.access.need(MANAGE) == null;
            if (manage && view().ready() && view().problems().isEmpty() && Art.in(mx, my, L + HATCH_X, T + HATCH_Y, HATCH_W, Art.BTN_H)) { s.send(Ranch.Action.HATCH, null, null); return true; }
            if (manage && Art.in(mx, my, L + gearX() - 1, T + MENTOR_TITLE_Y - 1, 10, 10)) { s.mentorSettings = new MentorSettings(s); HatcheryScreen.click(); return true; }
            if (s.stableRancher() == null && Art.in(mx, my, L + HATCH_X, T + MENTOR_BTN_Y, HATCH_W, Art.BTN_H)) {  /* the mentor panel's button (none at a stable) */
                Row m = mentorRow();
                if (m != null && manage) { s.edit(HatcheryEdit.UNMENTOR, null, m.id(), ""); return true; }
                if (mentorWhy(sel) == null) { s.edit(HatcheryEdit.MENTOR, null, sel.id(), ""); return true; }
            }
        }
        if (Art.in(mx, my, L + REL_X, by, BW, Art.BTN_H) && releaseWhy(sel) == null) {
            s.ask(ConfirmBox.of(Component.translatable("screen.rancher_companion.release_confirm", sel.name()), List.of(),
                Component.translatable("screen.rancher_companion.release"), () -> s.send(Ranch.Action.RELEASE, sel.id(), null)));
            return true;
        }
        return false;
    }

    /** the name popup for a row's drekki: an unnamed one starts empty */
    void name(Row r, int x, int y) {
        s.selected = r.id();
        Component title = unnamed(r) ? Component.translatable("screen.rancher_companion.name.drekki_new", r.name()) : Component.translatable("screen.rancher_companion.name.drekki", r.name());
        s.name(r.id(), title, r.name(), !unnamed(r), t -> s.edit(HatcheryEdit.NAME_DREKKI, null, r.id(), t));
    }

    boolean scroll(double mx, double my, double dy) {
        if (!Art.in(mx, my, s.getGuiLeft() + LIST_X, s.getGuiTop() + LIST_Y, LIST_W, ROWS * ROW_H)) return false;
        scroll = Math.max(0, Math.min(scroll - (int) Math.signum(dy), Math.max(0, view().rows().size() - ROWS)));
        return true;
    }
}
