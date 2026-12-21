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
 * to its colony, each trough links to it, and the color is applied. Drekki the building last saw checked in there that
 * a broken hatchery sent to No hatchery come back (the placement rule keeps the hatchery, so this is only a net).
 */
final class StableSite {
    private StableSite() {}

    /** stables already told about a foreign hatchery on their spot (once per server run) */
    private static final java.util.Set<net.minecraft.core.GlobalPos> warned = java.util.concurrent.ConcurrentHashMap.newKeySet();

    /** the colony's owner; an abandoned colony (MineColonies gives it a random owner id) keeps the stable's last real one
     *  (Part 2 review, finding 13) */
    static UUID realOwner(StableBuilding b) {
        var perms = b.getColony().getPermissions();
        if ("[abandoned]".equals(perms.getOwnerName())) return b.claimedFor;
        return perms.getOwner();
    }

    /** a block owned by this owner is the stable's: unowned (a blueprint block not claimed yet), the colony owner's, or
     *  the owner it was claimed for before (Phase 3 review, finding 1: never another player's) */
    static boolean stables(StableBuilding b, UUID owner) { return owner == null || owner.equals(realOwner(b)) || owner.equals(b.claimedFor); }

    /** the hatchery on the stable's spot is the stable's own (its last-seen record when not loaded; false when none) */
    static boolean ours(StableBuilding b) { return seen(b) && !foreign(b); }

    /** a hatchery stands on the spot (or is recorded there while not loaded) */
    private static boolean seen(StableBuilding b) {
        ServerLevel l = level(b);
        if (l == null || b.hatchery == null) return false;
        return l.isLoaded(b.hatchery) ? l.getBlockEntity(b.hatchery) instanceof HatcheryBlockEntity : dev.frosthaven.ranchercompanion.ranch.Hatcheries.get(l.getServer()).get(b.hatcheryAt()) != null;
    }

    /** another player's hatchery stands on the spot (or is recorded there while not loaded) */
    static boolean foreign(StableBuilding b) {
        ServerLevel l = level(b);
        if (l == null || b.hatchery == null) return false;
        if (l.isLoaded(b.hatchery)) return l.getBlockEntity(b.hatchery) instanceof HatcheryBlockEntity be && !stables(b, be.owner());
        var site = dev.frosthaven.ranchercompanion.ranch.Hatcheries.get(l.getServer()).get(b.hatcheryAt());
        return site != null && !stables(b, site.owner);
    }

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
        blueprintBlocks(b);
        StableColor.apply(b);
        b.markDirty();
        StableCompat.LOG.info("[drekki stable] {} level {}: hatchery {}, {} troughs", b.getColony().getName(), b.getBuildingLevel(),
            b.hatchery == null ? "none" : b.hatchery.toShortString(), b.troughs.size());
    }

    /**
     * A blueprint's board and mailbox (tags "adventure_board" on the board's master, "mailbox"): placed by a builder, so
     * no player placed them and the saved owner is the blueprint author's. The board is made ownerless (a colony board
     * serves each member); the mailbox becomes the colony owner's, as the hatchery and troughs are, unless the server
     * recorded another owner placing a mailbox on that spot.
     */
    static void blueprintBlocks(StableBuilding b) {
        ServerLevel l = level(b);
        UUID owner = realOwner(b);
        if (l == null) return;
        for (BlockPos p : b.getLocationsFromTag("adventure_board"))
            if (l.isLoaded(p) && l.getBlockEntity(p) instanceof dev.frosthaven.ranchercompanion.block.AdventureBoardBlockEntity be && be.owner() != null) be.disown();
        if (owner == null) return;
        for (BlockPos p : b.getLocationsFromTag("mailbox")) {
            if (!l.isLoaded(p) || !(l.getBlockEntity(p) instanceof dev.frosthaven.ranchercompanion.block.MailboxBlockEntity mb)) continue;
            UUID cur = mb.owner();
            if (owner.equals(cur)) continue;
            if (cur != null && dev.frosthaven.ranchercompanion.mail.MailData.get(l.getServer()).mailboxes(cur).contains(mb.at())) continue;  /* a real player's */
            mb.disown();
            mb.claim(owner);
            dev.frosthaven.ranchercompanion.mail.Mail.loaded(mb);
        }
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
        UUID owner = realOwner(b);
        if (!(l.getBlockEntity(b.hatchery) instanceof HatcheryBlockEntity be)) return;
        /* never another player's hatchery on the tagged spot (Part 2 review, finding 5): only an unowned one, the colony
           owner's, or the one this stable claimed before */
        UUID cur = be.owner();
        if (cur != null && !cur.equals(owner) && !cur.equals(b.claimedFor)) {
            if (warned.add(b.hatcheryAt())) {
                StableCompat.LOG.warn("[drekki stable] {}: the hatchery at {} is another player's; the stable leaves it alone", b.getColony().getName(), b.hatchery.toShortString());
                if (owner != null) dev.frosthaven.ranchercompanion.ranch.Notices.tell(l.getServer(), owner, net.minecraft.network.chat.Component.translatable("message.rancher_companion.stable.foreign_hatchery", b.hatchery.toShortString()));
            }
            return;
        }
        if (owner == null) return;
        if (!owner.equals(cur)) be.claim(owner);
        if (!owner.equals(b.claimedFor)) { b.claimedFor = owner; b.markDirty(); }
        GlobalPos at = b.hatcheryAt();
        AccessModes.fix(l.getServer(), at, AccessModes.COLONY, dev.frosthaven.ranchercompanion.compat.minecolonies.ColonyMode.ref(b.getColony()));
        for (BlockPos p : b.troughs) {
            if (!l.isLoaded(p) || !(l.getBlockEntity(p) instanceof TroughBlockEntity tb)) continue;
            UUID tOwner = tb.owner();
            if (tOwner != null && !tOwner.equals(owner) && !tOwner.equals(cur)) continue;  /* another player's trough: left alone */
            tb.reown(owner);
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
