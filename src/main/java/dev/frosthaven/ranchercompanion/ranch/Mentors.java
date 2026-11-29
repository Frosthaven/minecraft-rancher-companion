package dev.frosthaven.ranchercompanion.ranch;

import dev.frosthaven.ranchercompanion.ranch.Roster.Entry;
import dev.frosthaven.ranchercompanion.ranch.Roster.Where;
import java.util.UUID;
import net.minecraft.core.GlobalPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

/**
 * A hatchery's mentor (spec, Mentoring; Shane, 2026-11-28): one Mature drekki living at the hatchery, set in the roster's
 * mentor panel. While a hatchery has one, every drekki checked in there (the mentor too, not an employed one) has time pass
 * as it does when out: it ages and its astral counts. A mentor cannot be checked out or transferred; the panel's Cancel or
 * Return home on its own screen ends it.
 *
 * <p>The mentor is kept on the hatchery's record (Hatcheries.Site.mentor, saved). It counts only while it still lives
 * there, at home, Mature and alive: anything else (released, a ghost, moved, the hatchery gone) clears it the next time
 * it is asked, so no path can leave a stale mentor behind.
 */
public final class Mentors {
    private Mentors() {}

    /** the hatchery's mentor's roster entry, or null; clears a mentor that no longer qualifies */
    public static Entry of(MinecraftServer server, GlobalPos hatchery) {
        if (server == null || hatchery == null) return null;
        Hatcheries h = Hatcheries.get(server);
        Hatcheries.Site site = h.get(hatchery);
        if (site == null || site.mentor == null) return null;
        Entry e = Ranch.roster(server).get(site.mentor);
        if (e == null || e.where != Where.HOME || !e.livesAt(hatchery) || Pairing.stage(e) < 3 || Pairing.ghost(e)) {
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
     *  job (Create, MineColonies) from that hatchery, its base (Shane, 2026-11-28: a player who wants a working drekki
     *  left out keeps it at another hatchery) */
    public static boolean timePasses(MinecraftServer server, Entry e) {
        if (e == null) return false;
        if (e.where == Where.HOME) return e.home != null && of(server, e.home) != null;
        return e.where == Where.WORK && e.base != null && of(server, e.base) != null;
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
        if (e == null || !e.owner.equals(p.getUUID())) return false;
        String why = why(p.server, e, hatchery);
        if (why != null) { Ranch.say(p, why, Ranch.label(e.save)); return false; }
        Hatcheries h = Hatcheries.get(p.server);
        h.site(hatchery).mentor = e.id;
        h.setDirty();
        Ranch.say(p, "mentor.set", Ranch.label(e.save));
        return true;
    }

    /** the hatchery has no mentor any more (the panel's Cancel, or Return home on the mentor's screen) */
    public static void clear(ServerPlayer p, GlobalPos hatchery) {
        Hatcheries h = Hatcheries.get(p.server);
        Hatcheries.Site site = h.get(hatchery);
        if (site == null || site.mentor == null) return;
        Entry e = Ranch.roster(p.server).get(site.mentor);
        if (e != null && !e.owner.equals(p.getUUID())) return;
        site.mentor = null;
        h.setDirty();
        if (e != null) Ranch.say(p, "mentor.cleared", Ranch.label(e.save));
    }
}
