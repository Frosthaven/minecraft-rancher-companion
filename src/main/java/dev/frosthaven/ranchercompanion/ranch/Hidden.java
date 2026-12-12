package dev.frosthaven.ranchercompanion.ranch;

import dev.frosthaven.ranchercompanion.entity.DrekkiEntity;
import dev.frosthaven.ranchercompanion.life.Feeding;
import dev.frosthaven.ranchercompanion.life.Vitals;
import dev.frosthaven.ranchercompanion.ranch.Roster.Entry;
import dev.frosthaven.ranchercompanion.ranch.Roster.Where;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;

/**
 * The roster's eye (spec, Hidden at the hatchery; Shane, 2026-12-08): a drekki living at its hatchery can be kept off the
 * world. It stays checked in there with all its state and counts toward the cap, but it has no entity: no collision, no
 * sound, nothing to target. Its life goes on exactly as a visible one's at home, and only while its hatchery ticks (the
 * hatchery's block entity calls {@link #tick} once a second): the same Vitals.update (hunger, mood, mentor growth and
 * astral, Training Day), and a meal when it wants one from its bag (feeding upgrade) or its hatchery's linked troughs
 * (Feeding.fromPack, Feeding.fromHome: the employed drekki's path). A copy of the entity is made from its record for that
 * second, never added to the level, and its save goes back to the record. A gap (the hatchery unloaded) costs nothing,
 * as for a visible drekki (Vitals.resume).
 *
 * <p>Why (Shane, 2026-12-08): to save rendering for drekki that only wander the stable. Player text never says so; it
 * speaks of showing or hiding the drekki at its hatchery.
 *
 * <p>Only at home: a drekki out with a player, lent, carried, employed (Create, MineColonies, a mail courier) or at No
 * hatchery is always in the world. Its flag stays as set while it is away and applies again when it comes home (checked
 * in, called back, its job or loan over): the arrival's entity leaves on the hatchery's next second ({@link #live}).
 * The eye toggles for every drekki that belongs to the hatchery (its roster base), whatever it does and wherever it is
 * (Shane, 2026-12-11: "the eye icon shouldnt ever NOT work to toggle"; before 0.11.8 it took clicks only at home): the
 * record's flag changes at once, with no entity needed, and away its hover says it is always visible while away.
 *
 * <p>Who: the owner, or Handle on the drekki (Handle is "command it": stay, follow, stance). Not a ghost. A mentor or a
 * breeding drekki may hide: both run on the roster's records, not on the entity. Show puts it back at the hatchery as a
 * missing drekki is put back.
 */
public final class Hidden {
    private Hidden() {}

    /** the mentor fraction carried between seconds (DrekkiEntity.mentorCarry on a visible drekki; not saved there either) */
    private static final Map<UUID, Double> CARRY = new HashMap<>();

    /** the eye may be toggled: a drekki that belongs to a hatchery (at home there, or away with it as its base: out, lent,
     *  carried, employed, as Repopulation counts them), not a ghost. Nothing here needs its entity */
    public static boolean hideable(Entry e) {
        if (e == null || Pairing.ghost(e)) return false;
        return e.where == Where.HOME ? e.home != null : e.base != null && e.where != Where.NONE && e.where != Where.TOMB;
    }

    /** the roster row's eye bits (HatcheryModes.Extra): EYE for every hideable drekki, HIDDEN its flag, AWAY_EYE while it is
     *  away now (in the world whatever the flag); none at No hatchery or for a ghost */
    public static int flags(Entry e) {
        if (!hideable(e)) return 0;
        return dev.frosthaven.ranchercompanion.net.HatcheryModes.Extra.EYE | (e.hidden ? dev.frosthaven.ranchercompanion.net.HatcheryModes.Extra.HIDDEN : 0)
            | (e.where != Where.HOME ? dev.frosthaven.ranchercompanion.net.HatcheryModes.Extra.AWAY_EYE : 0);
    }

    /** the eye's click: hide (true) or show; the server's check of Handle */
    public static boolean set(ServerPlayer p, UUID id, boolean hide) {
        Roster r = Ranch.roster(p.server);
        Entry e = id == null ? null : r.get(id);
        if (e == null) return false;
        if (!Access.may(p, e, Access.Group.HANDLE)) { Ranch.denied(p, e.owner, Access.Group.HANDLE); return false; }
        if (!hideable(e)) return false;  /* no hatchery, or a ghost: the row has no eye */
        if (e.hidden == hide) return true;
        if (e.where != Where.HOME) {  /* away: only the record's flag; it applies when it is home (live) */
            e.hidden = hide;
            r.setDirty();
            Ranch.say(p, hide ? "hidden.hid_away" : "hidden.shown_away", Ranch.label(e.save));
            return true;
        }
        ServerLevel level = p.server.getLevel(e.home.dimension());
        if (hide) {
            dev.frosthaven.ranchercompanion.trail.TrailWalks.get(p.server).end(e.id);  /* off a trail: it is home */
            DrekkiEntity d = Ranch.live(e.id);
            if (d != null) {
                if (d.isPassenger()) d.stopRiding();
                d.ejectPassengers();
                r.snapshot(e, Ranch.save(d));
                Ranch.poofAt(d);
                d.discard();
            }
            Feeding.forget(e.id);
            e.hidden = true;
        } else {
            e.hidden = false;
            CARRY.remove(e.id);
            if (level != null && level.isLoaded(e.home.pos())) Ranch.syncHatchery(level, e.home.pos());  /* back now, as a check-in */
        }
        r.setDirty();
        Ranch.say(p, hide ? "hidden.hid" : "hidden.shown", Ranch.label(e.save));
        return true;
    }

    /** once a second from a ticking hatchery: each hidden drekki living there lives its second */
    public static void tick(ServerLevel level, BlockPos pos) {
        Roster r = Ranch.roster(level.getServer());
        for (Entry e : r.at(Roster.at(level, pos))) if (e.offWorld()) live(level, pos, r, e);
    }

    /** one second of a hidden drekki's life on a copy of its entity (never added to the level); the copy's save is the record */
    static void live(ServerLevel level, BlockPos pos, Roster r, Entry e) {
        DrekkiEntity back = Ranch.live(e.id);
        if (back != null) {  /* just home (checked in, called back, off a job or loan): it leaves the world as hiding does */
            back.ejectPassengers();
            r.snapshot(e, Ranch.save(back));
            Ranch.poofAt(back);
            back.discard();
            Feeding.forget(e.id);
        }
        DrekkiEntity d = Ranch.spawn(level, e, pos.above(), pos);
        if (d == null) return;
        d.setSilent(true);  /* a growth chime, an eating sound: none from a drekki not in the world */
        d.offstage = true;  /* nor particles */
        d.mentorCarry = CARRY.getOrDefault(e.id, 0.0);
        Vitals.update(d);
        if (!d.life.ghost && d.life.wantsFood()) {
            ItemStack food = Feeding.fromPack(d);
            if (food.isEmpty()) food = Feeding.fromHome(d);
            if (!food.isEmpty()) Vitals.eat(d, food, true);
        }
        CARRY.put(e.id, d.mentorCarry);
        d.setSilent(false);
        if (r.get(e.id) == e && e.offWorld()) r.snapshot(e, Ranch.save(d));
    }

    /** tests: forget the carried fractions */
    public static void clearForTest() { CARRY.clear(); }
}
