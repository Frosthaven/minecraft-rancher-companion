package dev.frosthaven.ranchercompanion.ranch;

import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;

/**
 * A hatchery's permission mode (spec, Permission modes per hatchery; Shane, 2026-12-06), kept on its record
 * (Hatcheries.Site): Manual (the per-player grants), Follow colony permissions (a MineColonies colony's ranks) or Follow
 * chunk permissions (the FTB Chunks claim's team). The follow modes come from optional compats, which register a
 * {@link Mode} here in common setup; without the mod a saved follow mode reads as Manual.
 *
 * <p>A follow mode is offered only where it makes sense (the hatchery inside a colony; its chunk claimed by its owner's
 * team) and holds only while that stays true: when the colony is deleted or the chunk unclaimed, the hatchery falls back
 * to Manual the next time its rules are asked (only judged where its chunk is loaded; an unloaded one keeps its mode).
 * A Drekki Stable's hatchery is fixed to Follow colony permissions.
 */
public final class AccessModes {
    private AccessModes() {}

    public static final int MANUAL = 0, COLONY = 1, CHUNK = 2, COUNT = 3;

    /** one follow mode, from a compat */
    public interface Mode {
        /** offered at this hatchery to its owner now (the place is loaded): the reference to keep (the colony, the
         *  claim's team), or null when not offered */
        String offer(ServerLevel level, BlockPos pos, UUID owner);

        /** the kept reference still answers for this place: false ends the mode. Never loads a chunk: a place that is
         *  not loaded is judged by what is known without it */
        boolean holds(MinecraftServer s, GlobalPos at, UUID owner, String ref);

        /** the player's tier here: 0 managers (colony) or team members (chunk), 1 Friend or allies, 2 everyone else */
        int tier(MinecraftServer s, GlobalPos at, String ref, UUID player);
    }

    /** the tiers of a follow mode, top first (the tier editor's rows) */
    public static final int TIERS = 3;

    /** the safe default (spec, Part 2 review finding 6; Shane's main use, two friends raising drekki from one stable): the
     *  first and second tiers Care and Manage (a Friend checks in their own drekki and eggs), the rest nothing */
    public static final int[] DEFAULT_TIERS = {Access.Group.CARE.bit | Access.Group.MANAGE.bit, Access.Group.CARE.bit | Access.Group.MANAGE.bit, 0};

    /** the open tier (everyone else, a stranger) never gets Take out or Owner rights: they would let anyone take or release
     *  the owner's drekki; nor Mail: anyone would read the owner's letters and take their items (spec, Mail) */
    public static final int OPEN_TIER = 2, OPEN_FORBIDDEN = Access.Group.TAKE_OUT.bit | Access.Group.OWNER.bit | Access.Group.MAIL.bit;

    /** the groups a tier may hold */
    public static int allowed(int tier) { return tier == OPEN_TIER ? Access.Group.ALL_BITS & ~OPEN_FORBIDDEN : Access.Group.ALL_BITS; }

    /** what each tier gets at this hatchery in its mode (the hatchery owner's edits, else the defaults) */
    public static int[] tiers(Hatcheries.Site site, int mode) {
        int[] t = site == null || mode <= MANUAL || mode >= COUNT ? null : site.tiers[mode];
        int[] out = t != null ? t.clone() : DEFAULT_TIERS.clone();
        if (out.length > OPEN_TIER) out[OPEN_TIER] &= allowed(OPEN_TIER);  /* a saved open tier from before: never more than allowed */
        return out;
    }

    private static final Mode[] MODES = new Mode[COUNT];

    public static synchronized void register(int id, Mode m) { MODES[id] = m; }

    public static boolean available(int id) { return id == MANUAL || id > 0 && id < COUNT && MODES[id] != null; }

    /** the mode this place answers by now (MANUAL for No hatchery, an unknown place, or a mode whose condition ended) */
    public static int mode(MinecraftServer s, GlobalPos place) {
        Hatcheries.Site site = place == null || s == null ? null : Hatcheries.get(s).get(place);
        if (site == null || site.mode == MANUAL) return MANUAL;
        Mode m = site.mode < COUNT ? MODES[site.mode] : null;
        if (m == null || !m.holds(s, place, site.owner, site.modeRef)) { fallBack(s, site); return MANUAL; }
        return site.mode;
    }

    /** the record's fixed mode (a Drekki Stable) */
    public static boolean fixed(MinecraftServer s, GlobalPos place) {
        Hatcheries.Site site = place == null ? null : Hatcheries.get(s).get(place);
        return site != null && site.modeFixed && site.mode != MANUAL;
    }

    /** the groups the player's tier gets at this place in its follow mode (bits), or -1 when the place answers by its
     *  grants (Manual) */
    public static int tierGroups(MinecraftServer s, UUID player, GlobalPos place) { return tierGroups(s, place, player); }

    static int tierGroups(MinecraftServer s, GlobalPos place, UUID player) {
        int id = mode(s, place);
        if (id == MANUAL) return -1;
        Hatcheries.Site site = Hatcheries.get(s).get(place);
        int t = MODES[id].tier(s, place, site.modeRef, player);
        return t < 0 || t >= TIERS ? 0 : tiers(site, id)[t];
    }

    /** the hatchery owner sets what one tier gets in the hatchery's current follow mode; false in Manual */
    public static boolean setTier(MinecraftServer s, GlobalPos at, int tier, int bits) {
        int id = mode(s, at);
        if (id == MANUAL || tier < 0 || tier >= TIERS) return false;
        Hatcheries h = Hatcheries.get(s);
        Hatcheries.Site site = h.site(at);
        int[] t = tiers(site, id);
        t[tier] = bits & allowed(tier);
        site.tiers[id] = t;
        h.setDirty();
        Stables.tiersChanged.accept(s, at);
        return true;
    }

    /** the modes offered at this hatchery to its owner now, as bits (1 << id; Manual always) */
    public static int offered(ServerLevel level, BlockPos pos, UUID owner) {
        int bits = 1 << MANUAL;
        if (owner == null) return bits;
        for (int id = 1; id < COUNT; id++) if (MODES[id] != null && MODES[id].offer(level, pos, owner) != null) bits |= 1 << id;
        return bits;
    }

    /** the owner's choice; false when that mode is not offered here now or the hatchery's mode is fixed */
    public static boolean set(ServerLevel level, BlockPos pos, UUID owner, int id) {
        GlobalPos at = Roster.at(level, pos);
        Hatcheries h = Hatcheries.get(level.getServer());
        Hatcheries.Site site = h.site(at);
        if (site.modeFixed && site.mode != MANUAL) return false;
        if (id == MANUAL) { site.mode = MANUAL; site.modeRef = null; h.setDirty(); return true; }
        String ref = id > 0 && id < COUNT && MODES[id] != null ? MODES[id].offer(level, pos, owner) : null;
        if (ref == null) return false;
        site.mode = id; site.modeRef = ref; h.setDirty();
        return true;
    }

    /** a compat fixes a hatchery to a mode (a Drekki Stable's: its colony) */
    public static void fix(MinecraftServer s, GlobalPos at, int id, String ref) {
        Hatcheries h = Hatcheries.get(s);
        Hatcheries.Site site = h.site(at);
        if (site.mode == id && site.modeFixed && java.util.Objects.equals(site.modeRef, ref)) return;
        site.mode = id; site.modeRef = ref; site.modeFixed = true;
        h.setDirty();
    }

    private static void fallBack(MinecraftServer s, Hatcheries.Site site) {
        site.mode = MANUAL; site.modeRef = null; site.modeFixed = false;
        Hatcheries.get(s).setDirty();
    }
}
