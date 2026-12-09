package dev.frosthaven.ranchercompanion.ranch;

import dev.frosthaven.ranchercompanion.ranch.Roster.Entry;
import dev.frosthaven.ranchercompanion.ranch.Roster.Where;
import java.util.UUID;
import net.minecraft.core.GlobalPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

/**
 * A hatchery's mentor (spec, Mentoring; Shane, 2026-11-28): one Mature drekki living at the hatchery, set in the roster's
 * mentor panel. While a hatchery has one, its drekki checked in there (the mentor too) and away at a job from there have
 * time pass as it does when out: they age and their astral counts. A mentor cannot be checked out or transferred; the panel's Cancel or
 * Return home on its own screen ends it.
 *
 * <p>Its settings (the mentor panel's gear; Shane, 2026-11-29) pick whom it raises: drekki at the hatchery (the mentor
 * too), drekki at a Create job, drekki at a MineColonies job; any of them, all by default. Kept on the hatchery's record,
 * so they stay when the mentor changes.
 *
 * <p>The mentor is kept on the hatchery's record (Hatcheries.Site.mentor, saved). It counts only while it still lives
 * there, at home, Mature and alive: anything else (released, a ghost, moved, the hatchery gone) clears it the next time
 * it is asked, so no path can leave a stale mentor behind.
 *
 * <p>At a Drekki Stable the mentor is its rancher colonist (Stables.rancherMentors, rancherName; 0.11.2): no drekki is set
 * or cancelled there, and a drekki mentor saved at a stable before is cleared the first time it is asked. No rancher at
 * work: no mentor. The settings (whom it raises) work as at any hatchery.
 */
public final class Mentors {
    private Mentors() {}

    /** whom a mentor raises (Hatcheries.Site.raise): its drekki at the hatchery, at a Create job, at a MineColonies job */
    public static final int HOME = 1, CREATE = 2, COLONY = 4, ALL = HOME | CREATE | COLONY;

    /** the hatchery's settings, ALL for one with no record */
    public static int raises(MinecraftServer server, GlobalPos hatchery) {
        Hatcheries.Site site = hatchery == null ? null : Hatcheries.get(server).get(hatchery);
        return site == null ? ALL : site.raise;
    }

    /** the group this drekki falls in for its base's settings (0: none, it is not home or at a job) */
    public static int group(Entry e) {
        if (e.where == Where.HOME) return HOME;
        if (e.where == Where.WORK) return ColonyRules.colonyRole(e.role) ? COLONY : CREATE;
        return 0;
    }

    /** the hatchery's mentor's roster entry, or null; clears a mentor that no longer qualifies */
    public static Entry of(MinecraftServer server, GlobalPos hatchery) {
        if (server == null || hatchery == null) return null;
        Hatcheries h = Hatcheries.get(server);
        Hatcheries.Site site = h.get(hatchery);
        if (site == null || site.mentor == null) return null;
        Entry e = Ranch.roster(server).get(site.mentor);
        if (e == null || e.where != Where.HOME || !e.livesAt(hatchery) || Pairing.stage(e) < 3 || Pairing.ghost(e) || Stables.shared.test(hatchery)) {
            site.mentor = null;
            h.setDirty();
            return null;
        }
        return e;
    }

    /** this drekki is its hatchery's mentor */
    public static boolean mentoring(MinecraftServer server, Entry e) {
        if (e == null || e.where != Where.HOME || e.home == null) return false;
        Entry m = of(server, e.home);
        return m != null && m.id.equals(e.id);
    }

    /** time passes for this drekki under a mentor: checked in (or the mentor) at a hatchery that has one, or away at a
     *  job (Create, MineColonies) from that hatchery, its base; each only while the hatchery's settings raise its group */
    public static boolean timePasses(MinecraftServer server, Entry e) {
        if (e == null) return false;
        GlobalPos at = e.where == Where.HOME ? e.home : e.where == Where.WORK ? e.base : null;
        /* a Drekki Stable's rancher at work mentors it (Part 2): no drekki is locked as mentor there */
        return at != null && (of(server, at) != null || Stables.rancherMentors.test(server, at)) && (raises(server, at) & group(e)) != 0;
    }

    /** the mentor panel's settings: whom the hatchery's mentor raises. Manage at the hatchery (its owner, or a player
     *  granted Manage there) may change them; they take effect with the next mentor when there is none */
    public static void setRaise(ServerPlayer p, GlobalPos hatchery, int raise) {
        Hatcheries h = Hatcheries.get(p.server);
        Hatcheries.Site site = h.site(hatchery);
        Entry m = site.mentor == null ? null : Ranch.roster(p.server).get(site.mentor);
        java.util.UUID owner = m != null ? m.owner : site.owner;
        if (owner != null && !Access.may(p, owner, hatchery, Access.Group.MANAGE)) { Ranch.denied(p, owner, Access.Group.MANAGE); return; }
        site.raise = raise & ALL;
        h.setDirty();
    }

    /** why this drekki cannot mentor at this hatchery (a message key), or null */
    public static String why(MinecraftServer server, Entry e, GlobalPos hatchery) {
        if (e == null) return "mentor.pick";
        if (e.where != Where.HOME || !e.livesAt(hatchery)) return "mentor.not_here";
        if (Pairing.ghost(e)) return "mentor.ghost";
        if (Pairing.stage(e) < 3) return "mentor.mature";
        return null;
    }

    /** sets the hatchery's mentor (the owner's own drekki living there, Mature); a mentor there before steps down */
    public static boolean set(ServerPlayer p, GlobalPos hatchery, UUID id) {
        Entry e = id == null ? null : Ranch.roster(p.server).get(id);
        if (e == null) return false;
        if (!Access.may(p, e, Access.Group.MANAGE)) { Ranch.denied(p, e.owner, Access.Group.MANAGE); return false; }
        String why = Stables.shared.test(hatchery) ? "mentor.stable" : why(p.server, e, hatchery);  /* at a stable the rancher mentors */
        if (why != null) { Ranch.say(p, why, Ranch.label(e.save)); return false; }
        Hatcheries h = Hatcheries.get(p.server);
        h.site(hatchery).mentor = e.id;
        h.setDirty();
        Ranch.say(p, "mentor.set", Ranch.label(e.save));
        return true;
    }

    /** the hatchery has no mentor any more (the panel's Cancel, or Return home on the mentor's screen); never a stable's
     *  rancher: false then */
    public static boolean clear(ServerPlayer p, GlobalPos hatchery) {
        if (Stables.shared.test(hatchery)) { Ranch.say(p, "mentor.stable"); return false; }
        Hatcheries h = Hatcheries.get(p.server);
        Hatcheries.Site site = h.get(hatchery);
        if (site == null || site.mentor == null) return false;
        Entry e = Ranch.roster(p.server).get(site.mentor);
        if (e != null && !Access.may(p, e, Access.Group.MANAGE)) { Ranch.denied(p, e.owner, Access.Group.MANAGE); return false; }
        site.mentor = null;
        h.setDirty();
        if (e != null) Ranch.say(p, "mentor.cleared", Ranch.label(e.save));
        return true;
    }

    /** the mentor panel at the place a hatchery screen shows: a stable's rancher (StableMentor), to a game that takes it */
    public static void sendPanel(ServerPlayer p, net.minecraft.core.BlockPos pos, GlobalPos shown) {
        if (!Ranch.takes(p, dev.frosthaven.ranchercompanion.net.StableMentor.TYPE)) return;
        boolean stable = shown != null && Stables.shared.test(shown);
        net.minecraft.network.chat.Component name = stable ? Stables.rancherName.apply(p.server, shown) : null;
        net.neoforged.neoforge.network.PacketDistributor.sendToPlayer(p, new dev.frosthaven.ranchercompanion.net.StableMentor(pos, stable,
            name == null ? net.minecraft.network.chat.Component.empty() : name));
    }
}
