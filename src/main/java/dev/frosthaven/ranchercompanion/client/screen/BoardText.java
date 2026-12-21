package dev.frosthaven.ranchercompanion.client.screen;

import dev.frosthaven.ranchercompanion.adventure.BoardData.DrekkiView;
import dev.frosthaven.ranchercompanion.adventure.BoardData.QuestView;
import dev.frosthaven.ranchercompanion.adventure.Hazard;
import dev.frosthaven.ranchercompanion.adventure.Route.Member;
import dev.frosthaven.ranchercompanion.adventure.Route.Quest;
import dev.frosthaven.ranchercompanion.look.Astral;
import dev.frosthaven.ranchercompanion.trait.Trait;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;

/** The adventure board's short texts and hover lines (labels on screen, explanations on hover), and its health bars. */
final class BoardText {
    private BoardText() {}

    static final String K = "screen.rancher_companion.board.";

    /** a time as the board shows it: "1h 17m", "35m", "40s" */
    static Component time(long ticks) {
        long sec = Math.max(0, (ticks + 19) / 20);
        if (sec < 60) return Component.translatable(K + "seconds", sec);
        long min = (sec + 59) / 60;
        return min < 60 ? Component.translatable(K + "minutes", min) : Component.translatable(K + "hours", min / 60, min % 60);
    }

    static List<Component> tierTip(int tier) {
        return List.of(Component.translatable(K + "tier", tier).withColor(BoardIcons.tierColor(tier) & 0xFFFFFF),
            Component.translatable(K + "tier." + Math.max(1, Math.min(3, tier))).withStyle(ChatFormatting.GRAY));
    }

    static List<Component> timeTip(Quest q) {
        return List.of(Component.translatable(K + "duration", time(q.ticks())),
            Component.translatable(K + "duration.tip", time(q.travel()), time(q.ticks() - q.travel())).withStyle(ChatFormatting.GRAY),
            Component.translatable(K + "duration.speed").withStyle(ChatFormatting.GRAY));
    }

    static List<Component> reachTip(boolean near) {
        return List.of(Component.translatable(K + (near ? "near" : "far")), Component.translatable(K + (near ? "near.tip" : "far.tip")).withStyle(ChatFormatting.GRAY));
    }

    /** a biome by id, in the reader's language */
    static Component biome(String id) {
        int c = id.indexOf(':');
        return Component.translatable("biome." + (c < 0 ? "minecraft." + id : id.substring(0, c) + "." + id.substring(c + 1)));
    }

    static List<Component> placeTip(QuestView q) {
        List<Component> t = new ArrayList<>();
        t.add(q.name());
        t.add(biome(q.quest().biome()).copy().withStyle(ChatFormatting.GRAY));
        if (q.supply() != null) t.add(Component.translatable(K + "colony_badge", q.supply().colonyName()).withStyle(ChatFormatting.GOLD));
        return t;
    }

    static Component hazard(Hazard h) { return Component.translatable("adventure.rancher_companion.hazard." + h.id()); }

    static MutableComponent trait(String id) { return Component.translatable("trait.rancher_companion." + id).withColor(Trait.color(id)); }

    /** the traits that counter a hazard, in their colors, as one line */
    static Component counters(Hazard h) {
        MutableComponent c = Component.empty();
        for (int i = 0; i < h.counters.size(); i++) { if (i > 0) c.append(Component.literal(", ").withStyle(ChatFormatting.GRAY)); c.append(trait(h.counters.get(i))); }
        return Component.translatable(K + "countered_by", c).withStyle(ChatFormatting.GRAY);
    }

    static Component astral(int a) {
        String n = Astral.NAMES[Math.floorMod(a, Astral.NAMES.length)];
        return Component.literal(n).withColor(Astral.iris(a));
    }

    static String names(List<Member> party, boolean[] which) {
        List<String> n = new ArrayList<>();
        for (int i = 0; i < party.size() && i < which.length; i++) if (which[i]) n.add(party.get(i).name());
        return String.join(", ", n);
    }

    static int healthColor(float share) { return share > 0.5f ? 0xFF6AA83E : share > 0.25f ? 0xFFE0A84A : 0xFFE07A6A; }

    /** a health bar: a dark track, the share in green, gold or red */
    static void healthBar(GuiGraphics g, int x, int y, int w, int h, float share) {
        g.fill(x, y, x + w, y + h, Art.SUNK);
        int f = Math.round(w * Math.max(0, Math.min(1, share)));
        if (f > 0) g.fill(x, y, x + f, y + h, healthColor(share));
    }

    /** a drekki's hover in the party slots and the picker: name, eyes, health, barding, stats, traits */
    /** a drekki's hover on the board, the mod's standard one (the mail courier's, the roster's): its name as tooltips show it
     *  elsewhere (MailLook's, from Ranch.label), the board's own short lines (health, barding; a barding that broke on the
     *  way shows no wear line), and "Click to view" when its look opens the details popup. Eyes, ranks and traits are in
     *  the popup */
    static List<Component> member(DrekkiView d, Member m, float health, boolean broke) {
        List<Component> t = new ArrayList<>();
        t.add(name(d, m));
        t.add(Component.translatable(K + "health", Math.round(health), Math.round(m.maxHealth())).withStyle(ChatFormatting.GRAY));
        if (!broke) t.add(m.barding() == null ? Component.translatable(K + "no_barding").withStyle(ChatFormatting.GRAY)
            : Component.translatable(K + "barding", Component.translatable("item.rancher_companion." + m.barding().id()), m.durability(), m.maxDurability()).withStyle(ChatFormatting.GRAY));
        if (viewable(d)) t.add(DrekkiInfo.clickToView());
        return t;
    }

    /** the name as tooltips show it elsewhere (its look's), else the plain name */
    static Component name(DrekkiView d, Member m) {
        if (d != null && d.look() != null && d.look().contains("Name")) {
            Component c = dev.frosthaven.ranchercompanion.mail.MailLook.name(d.look(), net.minecraft.client.Minecraft.getInstance().level.registryAccess());
            if (!c.getString().isEmpty()) return c;
        }
        return Component.literal(m.name());
    }

    /** a click on its mini model opens the details popup */
    static boolean viewable(DrekkiView d) { return d != null && d.look() != null && !d.look().isEmpty();
    }
}
