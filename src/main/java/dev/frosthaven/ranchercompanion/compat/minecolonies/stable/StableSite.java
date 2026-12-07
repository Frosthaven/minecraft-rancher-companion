package dev.frosthaven.ranchercompanion.compat.minecolonies.stable;

import dev.frosthaven.ranchercompanion.block.HatcheryBlockEntity;
import dev.frosthaven.ranchercompanion.block.TroughBlockEntity;
import dev.frosthaven.ranchercompanion.ranch.AccessModes;
import dev.frosthaven.ranchercompanion.ranch.Ranch;
import dev.frosthaven.ranchercompanion.ranch.Roster;
import java.util.List;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.server.level.ServerLevel;

/**
 * The stable's hatchery and troughs kept in line with the building (spec, Part 2). After a build or upgrade the tags
 * say where they stand; the hatchery and troughs belong to the colony's owner, the hatchery's permission mode is fixed
 * to its colony, each trough links to it, and the colour is applied. Drekki the building last saw checked in there that
 * a broken hatchery sent to No hatchery come back (the placement rule keeps the hatchery, so this is only a net).
 */
final class StableSite {
    private StableSite() {}

    static ServerLevel level(StableBuilding b) { return b.getColony().getWorld() instanceof ServerLevel l ? l : null; }

    /** after a build or an upgrade */
    static void settle(StableBuilding b) {
        List<BlockPos> h = b.getLocationsFromTag("hatchery"), t = b.getLocationsFromTag("trough");
        if (!h.isEmpty()) b.hatchery = h.get(0).immutable();
        if (!t.isEmpty()) {
            b.troughs.clear();
            for (BlockPos p : t) b.troughs.add(p.immutable());
            b.troughs.sort(java.util.Comparator.comparingInt((BlockPos q) -> q.getX()).thenComparingInt(BlockPos::getZ));
        }
        claim(b, true);
        StableColour.apply(b);
        b.markDirty();
        StableCompat.LOG.info("[drekki stable] {} level {}: hatchery {}, {} troughs", b.getColony().getName(), b.getBuildingLevel(),
            b.hatchery == null ? "none" : b.hatchery.toShortString(), b.troughs.size());
    }

    /** the test kit's stand-in for a blueprint's tags (a hut placed without a build) */
    static void place(StableBuilding b, BlockPos hatchery, List<BlockPos> troughs) {
        b.hatchery = hatchery.immutable();
        b.troughs.clear();
        b.troughs.addAll(troughs);
        claim(b, true);
        b.markDirty();
    }

    /** the hatchery and troughs are the colony owner's, the mode fixed, the links set; restore: bring back drekki the
     *  building saw there that are now at No hatchery */
    static void claim(StableBuilding b, boolean restore) {
        ServerLevel l = level(b);
        if (l == null || b.hatchery == null || !l.isLoaded(b.hatchery)) return;
        UUID owner = b.getColony().getPermissions().getOwner();
        if (!(l.getBlockEntity(b.hatchery) instanceof HatcheryBlockEntity be)) return;
        if (owner != null && !owner.equals(be.owner())) be.claim(owner);
        GlobalPos at = b.hatcheryAt();
        AccessModes.fix(l.getServer(), at, AccessModes.COLONY, Integer.toString(b.getColony().getID()));
        for (BlockPos p : b.troughs) {
            if (!l.isLoaded(p) || !(l.getBlockEntity(p) instanceof TroughBlockEntity tb)) continue;
            if (owner != null) tb.reown(owner);
            if (!at.equals(tb.link())) tb.setLink(at);
        }
        if (!restore) return;
        Roster r = Ranch.roster(l.getServer());
        for (UUID id : List.copyOf(b.drekki)) {
            Roster.Entry e = r.get(id);
            if (e == null || e.where != Roster.Where.NONE) continue;
            if (r.at(at).size() >= dev.frosthaven.ranchercompanion.block.HatcheryBlockEntity.CAP) break;  /* never past the hatchery's cap */
            r.move(e, Roster.Where.HOME, at);
            StableCompat.LOG.info("[drekki stable] {} is back at its stable at {} after a rebuild", id, b.hatchery.toShortString());
        }
    }
}
