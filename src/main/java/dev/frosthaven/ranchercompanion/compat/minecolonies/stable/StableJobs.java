package dev.frosthaven.ranchercompanion.compat.minecolonies.stable;

import com.minecolonies.api.colony.IColony;
import com.minecolonies.api.colony.buildings.IBuilding;
import dev.frosthaven.ranchercompanion.ranch.ColonyRules;
import dev.frosthaven.ranchercompanion.ranch.Ranch;
import dev.frosthaven.ranchercompanion.ranch.Roster;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.GlobalPos;
import net.minecraft.server.MinecraftServer;

/**
 * Guard and courier jobs come from Drekki Stables (spec, Part 2; Additions): only a drekki whose home (its base
 * hatchery) is a Drekki Stable of that colony is hired, and each stable has job slots by level (2 to 6), which replace
 * the old colony limit of one per 5 buildings. The hut's own cap stays. A drekki employed before the update (its base is
 * no stable) keeps its job; it counts against no stable.
 */
public final class StableJobs {
    private StableJobs() {}

    /** the stable of this colony whose hatchery this is, or null */
    public static StableBuilding stableOf(IColony c, GlobalPos hatchery) {
        if (c == null || hatchery == null || !hatchery.dimension().equals(c.getDimension())) return null;
        for (IBuilding b : c.getServerBuildingManager().getBuildings().values())
            if (b instanceof StableBuilding s && hatchery.equals(s.hatcheryAt())) return s;
        return null;
    }

    /** the stable's drekki at colony jobs now */
    public static List<Roster.Entry> hired(MinecraftServer s, StableBuilding b) {
        GlobalPos at = b.hatcheryAt();
        return Ranch.roster(s).inColonies().stream().filter(e -> at != null && at.equals(e.base)).toList();
    }

    public static int slots(StableBuilding b) { return ColonyRules.stableSlots(b.getBuildingLevel()); }

    /** why this drekki (its record) cannot take a colony job here, by the stable rules (a message key and its
     *  arguments), or null */
    public static Object[] whyNot(MinecraftServer s, IColony c, Roster.Entry e) {
        StableBuilding b = stableOf(c, e.base);
        if (b == null || b.getBuildingLevel() < 1) return new Object[]{"colony.not_from_stable"};
        if (hired(s, b).size() >= slots(b)) return new Object[]{"colony.stable_full", slots(b)};
        return null;
    }

    /** the colony's stables: how many, their slots in all, and the drekki hired from them (the Drekki tab's counts) */
    public static int[] counts(MinecraftServer s, IColony c) {
        int n = 0, slots = 0, used = 0;
        for (IBuilding b : c.getServerBuildingManager().getBuildings().values())
            if (b instanceof StableBuilding sb && sb.getBuildingLevel() >= 1) { n++; slots += slots(sb); if (s != null) used += hired(s, sb).size(); }
        return new int[]{n, slots, used};
    }

    /** the sweep's stable verdicts: a stable's newest hires over its slots (its level went down, or it is gone) */
    public static void verdicts(MinecraftServer s, IColony c, List<Roster.Entry> holding, Map<UUID, String> verdict) {
        Map<GlobalPos, Integer> per = new HashMap<>();
        for (Roster.Entry e : holding.stream().sorted(Comparator.comparingLong((Roster.Entry x) -> x.hiredAt)).toList()) {
            if (e.base == null || !dev.frosthaven.ranchercompanion.ranch.Stables.shared.test(e.base)) continue;  /* employed before the stables: kept */
            StableBuilding b = stableOf(c, e.base);
            if (b == null || b.getBuildingLevel() < 1) { verdict.put(e.id, "colony.stable_gone"); continue; }
            if (per.merge(e.base, 1, Integer::sum) > slots(b)) verdict.put(e.id, "colony.over_stable");
        }
    }
}
