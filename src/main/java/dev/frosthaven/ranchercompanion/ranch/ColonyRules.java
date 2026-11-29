package dev.frosthaven.ranchercompanion.ranch;

import dev.frosthaven.ranchercompanion.look.Astral;

/**
 * Colony job rules that need no MineColonies code (spec, MineColonies jobs; Shane, 2026-11-28). The MineColonies
 * compat reads these, so the GameTests check them without MineColonies loaded.
 *
 * <ul>
 * <li>Courier: Fledgling or Mature, with a daytime eye (Solar, Aero, End) or Dormant, by any eye.</li>
 * <li>Guard: Mature, with a nighttime eye (Lunar, Underworld, Deep), by any eye.</li>
 * <li>Pups and ghosts take no colony job.</li>
 * <li>Colony limit: one drekki per 5 built buildings (postboxes and stashes not counted).</li>
 * <li>Building caps: half of the building's own capacity, rounded up: a guard tower 1, a barracks tower
 *     ceil(level / 2), a warehouse its level (MineColonies gives it 2 couriers per level).</li>
 * </ul>
 */
public final class ColonyRules {
    private ColonyRules() {}

    /** roster roles of colony jobs (Entry.role), after the Create roles of Seats */
    public static final int COURIER = 4, GUARD = 5;
    public static final int PER_BUILDINGS = 5;
    /** a colony drekki keeps within this many blocks of its hut (MineColonies' widest patrol, a level 5 tower's 200,
     *  and a little); a saved copy farther away is stale */
    public static final int REACH = 224;
    /** hiring: the drekki within this many blocks of the hut block, travelling with the player (Shane, 2026-11-28) */
    public static final int HIRE_REACH = 5;

    public static boolean colonyRole(int role) { return role == COURIER || role == GUARD; }

    /** set by the MineColonies compat: a drekki leaves its colony job (dismissed, recalled, sent home, the job gone).
     *  It hands back its requests and its load; called before the roster moves it (spec, MineColonies jobs: Release) */
    public static java.util.function.Consumer<Roster.Entry> onRelease = e -> {};
    /** set by the compat: once a second for a drekki at a colony job (its job's work, rechecks) */
    public static java.util.function.Consumer<dev.frosthaven.ranchercompanion.entity.DrekkiEntity> onWork = d -> {};
    /** the load a colony courier still holds after leaving its job (the compat put what it could into the warehouse): to
     *  its owner now, or kept for their next login (Notices); never lost */
    public static void handBack(Roster.Entry e) {
        if (e.cargo.isEmpty()) return;
        var server = net.neoforged.neoforge.server.ServerLifecycleHooks.getCurrentServer();
        if (server == null) return;
        Notices.parcel(server, e.owner, e.cargo);
        e.cargo = new net.minecraft.nbt.ListTag();
        Ranch.roster(server).setDirty();
    }

    /** set by the compat: a guard at work picks its target by the colony's rules (null: none) */
    public static java.util.function.Function<dev.frosthaven.ranchercompanion.entity.DrekkiEntity, net.minecraft.world.entity.LivingEntity> guardPick = d -> null;
    /** set by the compat: a guard at work may fight this one (MineColonies' monster list less the hut's ignore list; never
     *  a player, a citizen or a colony member's pet or summon) */
    public static java.util.function.BiPredicate<dev.frosthaven.ranchercompanion.entity.DrekkiEntity, net.minecraft.world.entity.LivingEntity> guardFair = (d, t) -> false;

    /** at a colony guard job now (both sides read the synced job and move state) */
    public static boolean guarding(dev.frosthaven.ranchercompanion.entity.DrekkiEntity d) { return d.atColonyWork() && d.job() == GUARD; }

    /** set by the compat: a colony drekki's meal, one item of its diet from its colony's warehouses (none: EMPTY) */
    public static java.util.function.Function<dev.frosthaven.ranchercompanion.entity.DrekkiEntity, net.minecraft.world.item.ItemStack> colonyFood = d -> net.minecraft.world.item.ItemStack.EMPTY;

    /** set by the compat: the hut it works at changed its hired list (the tab's view) */
    public static java.util.function.Consumer<Roster.Entry> onChanged = e -> {};

    /** an eye it can be awake by day with: Dormant (no eye kindled yet), Solar, Aero or End */
    public static boolean dayEye(int a) { return !Astral.nocturnal(a); }

    /** any of its eyes is a daytime one; a second eye of 0 is none */
    public static boolean anyDay(int a1, int a2) { return dayEye(a1) || a2 != Astral.DORMANT && dayEye(a2); }

    /** any of its eyes is a nighttime one */
    public static boolean anyNight(int a1, int a2) { return Astral.nocturnal(a1) || Astral.nocturnal(a2); }

    /** why this drekki cannot take this colony job (a message key under message.rancher_companion.), or null */
    public static String why(int role, int stage, int a1, int a2, boolean ghost) {
        if (ghost) return "colony.ghost";
        if (role == GUARD) {
            if (stage < 3) return "colony.guard_mature";
            if (!anyNight(a1, a2)) return "colony.guard_night";
            return null;
        }
        if (role == COURIER) {
            if (stage < 2) return "colony.courier_stage";
            if (!anyDay(a1, a2)) return "colony.courier_day";
            return null;
        }
        return "colony.no_job";
    }

    /** how many drekki the colony may have hired, from its built buildings */
    public static int colonyLimit(int built) { return Math.max(0, built) / PER_BUILDINGS; }

    /** built buildings still to go before the colony may hire one more */
    public static int buildMore(int built) { return PER_BUILDINGS - Math.floorMod(Math.max(0, built), PER_BUILDINGS); }

    public enum Hut { GUARD_TOWER, BARRACKS_TOWER, WAREHOUSE }

    /** drekki one building of this kind and level may hold: half its own capacity, rounded up; none before level 1 */
    public static int buildingCap(Hut hut, int level) {
        if (level < 1) return 0;
        return switch (hut) {
            case GUARD_TOWER -> 1;
            case BARRACKS_TOWER -> (level + 1) / 2;
            case WAREHOUSE -> level;
        };
    }

    /** the job a hut gives */
    public static int role(Hut hut) { return hut == Hut.WAREHOUSE ? COURIER : GUARD; }
}
