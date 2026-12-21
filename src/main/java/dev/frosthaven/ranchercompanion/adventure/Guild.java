package dev.frosthaven.ranchercompanion.adventure;

import dev.frosthaven.ranchercompanion.item.Barding;
import dev.frosthaven.ranchercompanion.item.DrekkiItems;
import dev.frosthaven.ranchercompanion.life.Breeding;
import dev.frosthaven.ranchercompanion.life.Ranks;
import dev.frosthaven.ranchercompanion.look.Astral;
import dev.frosthaven.ranchercompanion.look.Gear;
import dev.frosthaven.ranchercompanion.mail.HouseCourier;
import dev.frosthaven.ranchercompanion.mail.MailData;
import dev.frosthaven.ranchercompanion.ranch.Pairing;
import dev.frosthaven.ranchercompanion.ranch.Ranch;
import dev.frosthaven.ranchercompanion.ranch.Roster;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.GlobalPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;

/**
 * The International Drekki Adventurers Guild, "D.A.G." (spec, "Drekki Adventure Board": the guild). Only members send
 * parties; a board still opens and shows its quests to anyone with the right. The invite is a letter from the D.A.G.
 * (Catherine, its clerk), once per player ever, the first time one of their hatcheries holds {@link #MATURE} Mature
 * drekki of theirs, {@link #PURE} of them with a pure coat (Breeding.tier 3; rare lines count), and they have a mailbox.
 * It carries a Guild Invitation Certificate; using it makes the player a member (kept in the world's save: death, dimensions and
 * relogs change nothing). Its courier is Manj'o, a fixed house courier like the Benefactor's.
 */
public final class Guild {
    private Guild() {}

    /** the lore sender id of D.A.G. letters (lang: mail.rancher_companion.lore.dag, the invite's text .dag.invite, its
     *  signature .dag.sign and .dag.guild) */
    public static final String LORE = "dag";
    /** the invite rule, at one hatchery */
    public static final int MATURE = 4, PURE = 2;

    /** Manj'o: pure Clay coat (the orange line), Mature, Solar both eyes, undyed leather barding and basic saddlebag; a pure
     *  coat's ranks (budget 3, top S, one S) with Toughness and Power highest; five Solar traits (a Mature's cap) */
    public static final String COURIER_NAME = "Manj'o";
    public static final int COURIER_LINE = 5 * Breeding.TIERS + 3;
    public static final int[] COURIER_RANKS = {Ranks.A, Ranks.B, Ranks.S, Ranks.B};
    public static final List<String> COURIER_TRAITS = List.of("provoke", "marked", "stamp_out", "patchwork", "hearty");
    public static final HouseCourier COURIER = new HouseCourier(COURIER_NAME, 3, COURIER_LINE, Astral.SOLAR, Astral.SOLAR, COURIER_RANKS,
        COURIER_TRAITS, () -> new ItemStack(DrekkiItems.BARDING.get(Barding.LEATHER).get()),
        () -> new ItemStack(DrekkiItems.BAGS.get(java.util.Arrays.asList(Gear.BAGS).indexOf("saddlebag") - 1).get()), false, false);

    public static boolean member(MinecraftServer s, UUID p) { return AdventureData.get(s).member(p); }

    public static void setMember(MinecraftServer s, UUID p, boolean on) {
        AdventureData.get(s).setMember(p, on);
        ServerPlayer sp = s.getPlayerList().getPlayer(p);
        if (sp != null) BoardFacts.send(sp);  /* the key hints know at once (certificate, /drekki guild) */
    }

    /** the hatchery of theirs that meets the invite rule, or null */
    public static GlobalPos qualifies(MinecraftServer s, UUID p) {
        Map<GlobalPos, int[]> at = new HashMap<>();
        for (Roster.Entry e : Ranch.roster(s).all()) {
            if (!p.equals(e.owner) || e.base == null || e.where == Roster.Where.NONE || e.where == Roster.Where.TOMB) continue;
            if (e.save.getInt("Stage") < 3 || Pairing.ghost(e)) continue;
            int[] c = at.computeIfAbsent(e.base, k -> new int[2]);
            c[0]++;
            if (Breeding.tier(e.save.getInt("Line")) == Breeding.TIERS - 1) c[1]++;
        }
        for (var en : at.entrySet()) if (en.getValue()[0] >= MATURE && en.getValue()[1] >= PURE) return en.getKey();
        return null;
    }

    /** once a second for each player online and at login (Mail.tick, Mail.login): the invite, once ever */
    public static void check(ServerPlayer p) {
        AdventureData d = AdventureData.get(p.server);
        if (d.invited(p.getUUID()) || member(p.server, p.getUUID())) return;
        if (MailData.get(p.server).mailboxes(p.getUUID()).isEmpty() || qualifies(p.server, p.getUUID()) == null) return;
        d.setInvited(p.getUUID());
        invite(p.server, p.getUUID(), p.getGameProfile().getName());
    }

    /** the invite letter with its certificate (the admin command sends one too) */
    public static void invite(MinecraftServer s, UUID p, String name) {
        AdventureMail.invite(s, p, name, new ItemStack(DrekkiItems.GUILD_CERTIFICATE.get()));
    }
}
