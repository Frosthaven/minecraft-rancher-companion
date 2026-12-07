package dev.frosthaven.ranchercompanion.compat.minecolonies.stable;

import dev.frosthaven.ranchercompanion.ranch.ColonyRules;
import dev.frosthaven.ranchercompanion.ranch.Ranch;
import dev.frosthaven.ranchercompanion.ranch.Roster;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;

/**
 * A Drekki Stable removed (spec, Part 2: Removal): the hut broken, picked up or moved, the colony deleted, or the
 * building deconstructed by a builder. No working hatchery is left behind: the hatchery and the troughs are broken (their
 * blocks drop, as the egg in the nest and the troughs' food do), its drekki go to No hatchery (as a hatchery taken by
 * Carry On), and the colony jobs of drekki based there end (they go to No hatchery too: their base is gone).
 */
final class StableRemoval {
    private StableRemoval() {}

    static void remove(StableBuilding b, String why) {
        GlobalPos at = b.hatcheryAt();
        ServerLevel l = StableSite.level(b);
        /* only the stable's own blocks are broken and orphaned, never another player's (Phase 3 review, finding 1) */
        boolean ours = !StableSite.foreign(b);
        java.util.Set<java.util.UUID> owners = new java.util.HashSet<>(java.util.Arrays.asList(StableSite.realOwner(b), b.claimedFor));
        owners.remove(null);
        StableTick.BY_HATCHERY.remove(at);
        if (at != null) StableTick.RAIDED.remove(at);
        if (l == null || at == null) return;
        List<Roster.Entry> employed = ours ? employedFrom(l.getServer(), at) : List.of();
        /* blocks not loaded now are broken when they load (StablePending: Part 2 review, finding 12) */
        for (BlockPos p : b.troughs) {
            if (!l.isLoaded(p)) StablePending.add(l.getServer(), GlobalPos.of(l.dimension(), p), owners);
            else if (l.getBlockEntity(p) instanceof dev.frosthaven.ranchercompanion.block.TroughBlockEntity t && StableSite.stables(b, t.owner())) l.destroyBlock(p, true);
        }
        if (!ours) StableCompat.LOG.info("[drekki stable] {} at {} {}: the hatchery there is another player's and stays", b.getColony().getName(), at.pos().toShortString(), why);
        else if (l.isLoaded(at.pos()) && l.getBlockState(at.pos()).getBlock() instanceof dev.frosthaven.ranchercompanion.block.HatcheryBlock) l.destroyBlock(at.pos(), true);
        else {
            if (!l.isLoaded(at.pos())) StablePending.add(l.getServer(), at, owners);
            Ranch.hatcheryBroken(l, at.pos());  /* not loaded, or gone already: its drekki to No hatchery all the same */
        }
        end(l.getServer(), employed, why);
        b.drekki.clear();  /* nothing to bring back on a later build */
        b.egg = net.minecraft.world.item.ItemStack.EMPTY;
        b.food.clear();
        b.markDirty();
        if (ours) StableCompat.LOG.info("[drekki stable] {} at {} {}: its drekki went to No hatchery", b.getColony().getName(), at.pos().toShortString(), why);
    }

    /** a builder deconstructing the stable breaks its hatchery: the colony jobs of drekki based there end first */
    static void hatcheryLeaving(Level world, BlockPos pos) {
        if (!(world instanceof ServerLevel l)) return;
        GlobalPos at = GlobalPos.of(l.dimension(), pos.immutable());
        StableBuilding b = StableTick.at(at);
        if (b == null) return;  /* not a stable's own hatchery (another player's on the spot: Phase 3 review, finding 1) */
        List<Roster.Entry> employed = employedFrom(l.getServer(), at);
        StableTick.BY_HATCHERY.remove(at);
        Ranch.hatcheryBroken(l, pos);
        end(l.getServer(), employed, "deconstructed");
    }

    static List<Roster.Entry> employedFrom(MinecraftServer s, GlobalPos at) {
        List<Roster.Entry> out = new ArrayList<>();
        for (Roster.Entry e : Ranch.roster(s).inColonies()) if (at.equals(e.base)) out.add(e);
        return out;
    }

    private static void end(MinecraftServer s, List<Roster.Entry> employed, String why) {
        for (Roster.Entry e : employed)
            dev.frosthaven.ranchercompanion.ranch.Jobs.dismissFromColony(s, e, Component.translatable("message.rancher_companion.stable." + why, Ranch.label(e.save)));
    }

    /** the colony rules' counterpart: a colony job of a drekki whose base is a stable */
    static boolean fromStable(Roster.Entry e) { return e.base != null && StableTick.at(e.base) != null && ColonyRules.colonyRole(e.role); }
}
