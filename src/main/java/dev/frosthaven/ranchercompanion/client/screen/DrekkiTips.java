package dev.frosthaven.ranchercompanion.client.screen;

import dev.frosthaven.ranchercompanion.entity.DrekkiEntity;
import dev.frosthaven.ranchercompanion.life.Life;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;

/** The drekki screen's hover texts and its small drawn buttons, kept out of DrekkiScreen (its size). */
final class DrekkiTips {
    private DrekkiTips() {}

    /** the band's name, effects and reasons (spec, Mood: the hover tooltip) */
    static List<Component> mood(DrekkiEntity d, Life.Band band, int color) {
        List<Component> t = new ArrayList<>();
        t.add(Component.translatable("mood.rancher_companion." + band.name().toLowerCase()).withStyle(s -> s.withColor(color)));
        t.add(Component.translatable("mood.rancher_companion." + band.name().toLowerCase() + ".desc").withStyle(ChatFormatting.GRAY));
        if (d.food() <= 0) t.add(Component.translatable("screen.rancher_companion.drekki.reason.hungry").withStyle(ChatFormatting.RED));
        var owner = d.leader();
        if (owner != null && owner.distanceToSqr(d) > 30 * 30) t.add(Component.translatable("screen.rancher_companion.drekki.reason.far").withStyle(ChatFormatting.RED));
        if (d.petLeft() > 0) t.add(Component.translatable("screen.rancher_companion.drekki.reason.pet").withStyle(ChatFormatting.GREEN));
        if (d.homeLift()) t.add(Component.translatable("screen.rancher_companion.drekki.reason.home").withStyle(ChatFormatting.GREEN));
        if (d.soulflameLeft() > 0) t.add(Component.translatable("screen.rancher_companion.drekki.reason.soulflame").withStyle(ChatFormatting.RED));
        if (d.kin() > 0) t.add(Component.translatable("screen.rancher_companion.drekki.reason.kin", Math.round(Life.kinBonus(d.kin()))).withStyle(ChatFormatting.GREEN));
        return t;
    }

    /** Return home, Check out or Stop mentoring: what the button does, by where the drekki is */
    static List<Component> home(DrekkiEntity d, boolean away, boolean mentor, boolean owns) {
        if (mentor) return List.of(Component.translatable("move.rancher_companion.stop_mentoring").withStyle(ChatFormatting.WHITE),
            Component.translatable("move.rancher_companion.stop_mentoring.desc").withStyle(ChatFormatting.GRAY));
        if (!away) return List.of(Component.translatable("move.rancher_companion.check_out").withStyle(ChatFormatting.WHITE),
            Component.translatable("move.rancher_companion.check_out.desc").withStyle(ChatFormatting.GRAY));
        /* at a job: Employed, its job in cyan, then what the button does (Shane, 2026-11-28) */
        if (d.job() > 0) return List.of(Component.translatable("screen.rancher_companion.where.employed").withStyle(ChatFormatting.WHITE),
            dev.frosthaven.ranchercompanion.ranch.Seats.title(d.job()).copy().withStyle(ChatFormatting.AQUA),
            Component.translatable("move.rancher_companion.recall.desc").withStyle(ChatFormatting.GRAY));
        if (d.lent() && !owns) return List.of(Component.translatable("screen.rancher_companion.drekki.send_back").withStyle(ChatFormatting.WHITE),
            Component.translatable("screen.rancher_companion.drekki.send_back.desc").withStyle(ChatFormatting.GRAY));  /* the borrower's Send back */
        return List.of(Component.translatable("move.rancher_companion.recall").withStyle(ChatFormatting.WHITE),
            Component.translatable("move.rancher_companion.home.desc").withStyle(ChatFormatting.GRAY));
    }

    /** gear slots no gear comes off for this viewer */
    /** a mail courier's bag slot: why the bag stays on */
    static List<Component> courierBag() {
        return List.of(Component.translatable("screen.rancher_companion.drekki.courier_bag"),
            Component.translatable("screen.rancher_companion.drekki.courier_bag.why").withStyle(ChatFormatting.GRAY));
    }

    static List<Component> gearLocked(boolean lent) {
        return List.of(Component.translatable("screen.rancher_companion.drekki.gear_locked"),
            Component.translatable(lent ? "screen.rancher_companion.drekki.gear_locked.lent" : "screen.rancher_companion.drekki.gear_locked.owner").withStyle(ChatFormatting.GRAY));
    }

    /** a size x size button: a check on green (learn) or a cross on red (pass), lighter on hover */
    static void answer(GuiGraphics g, int x, int y, int size, boolean yes, boolean hover) {
        int edge = yes ? 0xFF2F5A30 : 0xFF6A2630, face = yes ? (hover ? 0xFF5FA85C : 0xFF467F44) : (hover ? 0xFFC0505A : 0xFF8E3A44), mark = 0xFFF4F0E0;
        g.fill(x, y, x + size, y + size, edge);
        g.fill(x + 1, y + 1, x + size - 1, y + size - 1, face);
        if (yes) {  /* a check: down-right two, then up-right four */
            for (int i = 0; i < 2; i++) g.fill(x + 2 + i, y + 4 + i, x + 3 + i, y + 5 + i, mark);
            for (int i = 0; i < 4; i++) g.fill(x + 4 + i, y + 5 - i, x + 5 + i, y + 6 - i, mark);
        } else for (int i = 0; i < 5; i++) {  /* a cross */
            g.fill(x + 2 + i, y + 2 + i, x + 3 + i, y + 3 + i, mark);
            g.fill(x + 6 - i, y + 2 + i, x + 7 - i, y + 3 + i, mark);
        }
    }

    static List<Component> answerTip(boolean yes) {
        return List.of(Component.translatable("screen.rancher_companion.drekki.offer_" + (yes ? "yes" : "no")).withStyle(yes ? ChatFormatting.GREEN : ChatFormatting.RED),
            Component.translatable("screen.rancher_companion.drekki.offer_" + (yes ? "yes" : "no") + ".desc").withStyle(ChatFormatting.GRAY));
    }
}
