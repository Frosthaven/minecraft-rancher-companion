package dev.frosthaven.ranchercompanion.mail;

import dev.frosthaven.ranchercompanion.item.DrekkiItems;
import dev.frosthaven.ranchercompanion.item.DrekkiPotions;
import dev.frosthaven.ranchercompanion.ranch.GrantEdits;
import dev.frosthaven.ranchercompanion.ranch.Pairing;
import dev.frosthaven.ranchercompanion.ranch.Ranch;
import dev.frosthaven.ranchercompanion.ranch.Roster;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.GlobalPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.ItemStack;

/**
 * The Benefactor's repopulation effort (Shane, 2026-12-09; 0.11.6; spec, Mail: the repopulation letters). The first time
 * a player has {@link #INTRO_AT} of their own living drekki at one hatchery, the Benefactor sends one intro letter (a
 * quest letter) with a random reward. From then on every {@link #PER} releases of that player's drekki bring an ordinary
 * thank-you letter (deletable, not in Quest) with another. The state is in MailData ("Repop"), once per player.
 */
public final class Repopulation {
    private Repopulation() {}

    public static final int INTRO_AT = 12, PER = 5;
    public static final String INTRO = "repop_intro", THANKS = "repop_thanks_";
    /** thank-you texts, in turn (1 to 5, then 1 again): two letters in a row never read the same */
    public static final int THANKS_VARIANTS = 5;

    /** the reward pool, one pick uniform: every built breeding tonic (the six with a recipe and an effect, the eight stat
     *  tonics) and the Drekki Potion of Horizons. Bloodline, Clean Slate, Purity and Rarity have no effect yet: not in it */
    public static List<ItemStack> pool() {
        List<ItemStack> out = new ArrayList<>();
        for (String id : List.of("starlight_tonic", "heirloom_tonic", "potential_tonic", "visions_tonic", "minds_eye_tonic", "unstable_knowledge_tonic"))
            for (var t : DrekkiItems.TONICS) if (t.getId().getPath().equals(id)) out.add(new ItemStack(t.get()));
        for (var t : DrekkiItems.STAT_TONICS) out.add(new ItemStack(t.get()));
        out.add(DrekkiPotions.stack(DrekkiPotions.HORIZONS));
        return out;
    }

    // ---- /drekki releases (operators) ----

    /** the server's total and the top players, one line each */
    public static List<String> totalLines(MinecraftServer s, int top) {
        MailData d = MailData.get(s);
        List<String> out = new ArrayList<>();
        out.add("Drekki released to the wild since 0.11.6: " + d.releasedTotal() + " in all");
        int i = 1;
        for (var e : d.releasedTop(top)) out.add(i++ + ". " + nameOf(d, e.getKey()) + ": " + e.getValue());
        return out;
    }

    /** one player's lifetime releases and where they stand with the Benefactor; null for a name that never joined */
    public static String playerLine(MinecraftServer s, String name) {
        var prof = Mail.profile(s, name);
        if (prof == null) return null;
        MailData d = MailData.get(s);
        UUID id = prof.getId();
        String benefactor = d.repopStarted(id)
            ? "intro letter sent, " + d.repopReleases(id) + " counted since (next letter at " + (d.repopReleases(id) / PER + 1) * PER + ")"
            : "no intro letter yet";
        return nameOf(d, id) + ": " + d.releasedEver(id) + " released since 0.11.6; Benefactor: " + benefactor;
    }

    private static String nameOf(MailData d, UUID id) { String n = d.nameOf(id); return n != null ? n : id.toString(); }

    static ItemStack reward(RandomSource r) {
        List<ItemStack> p = pool();
        return p.get(r.nextInt(p.size()));
    }

    /** the most of the player's own living drekki that belong to one hatchery (their base), whatever each is doing: at
     *  home (hidden ones too), out with the player, carried, lent, at a Create job, a mail courier, a MineColonies job,
     *  mentoring (Shane, 2026-12-11: a drekki at a hatchery always counts, employed or not). A ghost, an egg, a drekki
     *  in a tombstone or at No hatchery, and another player's drekki do not count */
    public static int mostAtOneHatchery(MinecraftServer s, UUID p) {
        Map<GlobalPos, Integer> at = new HashMap<>();
        int most = 0;
        for (Roster.Entry e : Ranch.roster(s).all())
            if (p.equals(e.owner) && e.base != null && e.where != Roster.Where.NONE && e.where != Roster.Where.TOMB && !Pairing.ghost(e))
                most = Math.max(most, at.merge(e.base, 1, Integer::sum));
        return most;
    }

    /** once a second for each player online and at login (Mail.tick, Mail.login): the intro letter, once ever */
    public static void check(ServerPlayer p) {
        MailData d = MailData.get(p.server);
        if (d.repopStarted(p.getUUID()) || mostAtOneHatchery(p.server, p.getUUID()) < INTRO_AT) return;
        if (d.startRepop(p.getUUID())) Mail.fromBenefactor(p.server, p.getUUID(), p.getGameProfile().getName(), INTRO, reward(p.getRandom()), false);
    }

    /** a drekki released to the wild (Checkout.release, after its record is gone): counted for its owner, whoever pressed
     *  Release (an Owner rights partner acts for the owner), once the owner had the intro letter; a ghost is not counted.
     *  Every PER counted sends one thank-you letter. Every one also counts toward the owner's and the server's lifetime
     *  releases (stats, `/drekki releases`) */
    public static void released(MinecraftServer s, UUID owner, boolean ghost) {
        if (ghost || owner == null) return;
        MailData.get(s).countRelease(owner);  /* the lifetime count, intro or not */
        int n = MailData.get(s).repopRelease(owner);
        if (n == 0 || n % PER != 0) return;
        int k = (n / PER - 1) % THANKS_VARIANTS + 1;
        Mail.fromBenefactor(s, owner, GrantEdits.name(s, owner), THANKS + k, reward(s.overworld().getRandom()), true);
    }
}
