package dev.frosthaven.ranchercompanion.adventure;

import dev.frosthaven.ranchercompanion.adventure.AdventureData.Party;
import dev.frosthaven.ranchercompanion.mail.Mail;
import dev.frosthaven.ranchercompanion.mail.MailLook;
import dev.frosthaven.ranchercompanion.mail.MailRules;
import dev.frosthaven.ranchercompanion.ranch.Ranch;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.item.ItemStack;

/**
 * Letters of adventures (spec, "Drekki Adventure Board": rewards by mail). A quest's report goes to the player who sent
 * the party when it is home, whatever the outcome, from the party itself: signed and "Delivered by" one random member
 * still standing at the end (any member when none is), short field notes, the loot attached (MailRules.SYSTEM_ATTACH stacks
 * a letter, so one letter for the most a quest brought home; more loot, more letters, numbered in the title; nothing is lost). The guild's invite is the D.A.G.'s, signed by
 * Catherine. Every text is a translation with arguments, so each reader sees their own language.
 */
public final class AdventureMail {
    private AdventureMail() {}

    static final String DAG = "mail.rancher_companion.lore." + Guild.LORE + ".", NOTE = "mail.rancher_companion.party.";

    public enum Outcome { SUCCESS, FAILED, RECALLED }

    static String json(MinecraftServer s, Component c) { return Component.Serializer.toJson(c, s.registryAccess()); }

    /** a route's name (Route.Style), as the board shows it */
    public static String routeKey(int route) { return "adventure.rancher_companion.route." + Route.Style.of(route).name().toLowerCase(java.util.Locale.ROOT); }

    /** the invite with its certificate, run to the mailbox by Manj'o; the signature lines are their own lang entries */
    public static void invite(MinecraftServer s, UUID p, String name, ItemStack certificate) {
        Component text = Component.translatable(DAG + "invite").append("\n\n").append(Component.translatable(DAG + "sign"))
            .append("\n").append(Component.translatable(DAG + "guild"));
        Mail.report(s, p, name, Guild.LORE, null, json(s, text), List.of(certificate), null);
    }

    /**
     * The report of an ended quest: stops cleared of the route's, the members knocked out, the barding lost, the loot;
     * up: the saves of members still standing, all: every member's save (the carrier is one of up, else one of all).
     * Returns the number of letters sent (at least one).
     */
    public static int report(MinecraftServer s, Party p, Outcome outcome, int cleared, List<String> knockedOut, List<String> bardingLost,
                             List<ItemStack> loot, List<CompoundTag> up, List<CompoundTag> all) {
        Component dest = QuestGen.name(p.quest.structure() != null ? p.quest.structure() : p.quest.biome(), p.quest.structure() != null);
        MutableComponent body = Component.translatable(NOTE + "cleared", cleared, p.quest.nodes().size());
        body.append("\n").append(Component.translatable(NOTE + "route", Component.translatable(routeKey(p.quest.route()))));
        if (outcome != Outcome.SUCCESS) body.append("\n").append(Component.translatable(NOTE + (outcome == Outcome.FAILED ? "turned_back" : "called_home")));
        if (!knockedOut.isEmpty()) body.append("\n").append(Component.translatable(NOTE + "knocked_out", String.join(", ", knockedOut)));
        if (!bardingLost.isEmpty()) body.append("\n").append(Component.translatable(NOTE + "barding_lost", String.join(", ", bardingLost)));
        if (loot.isEmpty()) body.append("\n").append(Component.translatable(NOTE + "nothing"));
        if (p.supply != null) body.append("\n").append(Component.translatable(NOTE + "colony", p.supply.colonyName()));
        List<List<ItemStack>> parts = new ArrayList<>();
        for (int i = 0; i < loot.size(); i += MailRules.SYSTEM_ATTACH) parts.add(loot.subList(i, Math.min(loot.size(), i + MailRules.SYSTEM_ATTACH)));
        if (parts.isEmpty()) parts.add(List.of());
        List<CompoundTag> from = up.isEmpty() ? all : up;
        CompoundTag carrier = from.get(new java.util.SplittableRandom(p.seed).nextInt(from.size()));
        CompoundTag look = MailLook.of(s, carrier);
        String name = Ranch.label(carrier).getString();
        for (int i = 0; i < parts.size(); i++) {
            Component title = parts.size() == 1 ? Component.translatable(NOTE + "title", dest) : Component.translatable(NOTE + "title_part", dest, i + 1, parts.size());
            MutableComponent text = Component.empty().append(title).append("\n\n").append(i == 0 ? body.copy() : Component.translatable(NOTE + "more"));
            Mail.report(s, p.sender, p.senderName, Mail.PARTY, name, json(s, text), parts.get(i), look);
        }
        return parts.size();
    }
}
