package dev.frosthaven.ranchercompanion.compat.minecolonies.stable;

import dev.frosthaven.ranchercompanion.block.HatcheryBlock;
import dev.frosthaven.ranchercompanion.block.HatcheryBlockEntity;
import dev.frosthaven.ranchercompanion.block.TroughBlock;
import dev.frosthaven.ranchercompanion.block.TroughBlockEntity;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.Tag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.saveddata.SavedData;

/**
 * A removed stable's blocks that were not loaded at its removal (the colony deleted far away: Part 2 review, finding 12):
 * kept here and broken by the removal rule (blocks, the egg and food drop) once their chunk is loaded again, so no
 * working hatchery is left behind; only the stable's own blocks, never another player's. Its drekki went to No hatchery at the removal itself.
 */
final class StablePending extends SavedData {
    /** a spot and the owners whose blocks there are the stable's (an unowned block is too; another player's never is:
     *  Phase 3 review, finding 1) */
    record Spot(GlobalPos at, java.util.Set<UUID> owners) {}

    private final List<Spot> spots = new ArrayList<>();

    static StablePending get(MinecraftServer s) {
        return s.overworld().getDataStorage().computeIfAbsent(new SavedData.Factory<>(StablePending::new, StablePending::load), "rancher_companion_stable_pending");
    }

    /** a spot to break when it loads, if its block is unowned or one of these owners' */
    static void add(MinecraftServer s, GlobalPos at, java.util.Set<UUID> owners) {
        StablePending p = get(s);
        if (p.spots.stream().noneMatch(x -> x.at().equals(at))) { p.spots.add(new Spot(at, java.util.Set.copyOf(owners))); p.setDirty(); }
    }

    /** once a second: each loaded spot still holding the stable's hatchery or trough is broken */
    static void tick(MinecraftServer s) {
        StablePending p = get(s);
        if (p.spots.isEmpty()) return;
        boolean gone = p.spots.removeIf(x -> {
            ServerLevel l = s.getLevel(x.at().dimension());
            if (l == null) return true;
            BlockPos at = x.at().pos();
            if (!l.isLoaded(at)) return false;
            UUID owner = l.getBlockEntity(at) instanceof HatcheryBlockEntity h ? h.owner() : l.getBlockEntity(at) instanceof TroughBlockEntity t ? t.owner() : null;
            var b = l.getBlockState(at).getBlock();
            if ((b instanceof HatcheryBlock || b instanceof TroughBlock) && (owner == null || x.owners().contains(owner))) {
                l.destroyBlock(at, true);
                StableCompat.LOG.info("[drekki stable] a removed stable's block at {} broken now that it is loaded", at.toShortString());
            }
            return true;
        });
        if (gone) p.setDirty();  /* only when a spot went (Phase 3 review, finding 11) */
    }

    private static StablePending load(CompoundTag tag, HolderLookup.Provider reg) {
        StablePending p = new StablePending();
        for (Tag t : tag.getList("Pending", Tag.TAG_COMPOUND)) {
            CompoundTag c = (CompoundTag) t;
            java.util.Set<UUID> owners = new java.util.HashSet<>();
            for (Tag o : c.getList("Owners", Tag.TAG_INT_ARRAY)) owners.add(NbtUtils.loadUUID(o));
            GlobalPos.CODEC.parse(NbtOps.INSTANCE, c.get("At")).result().ifPresent(at -> p.spots.add(new Spot(at, owners)));
        }
        return p;
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider reg) {
        ListTag l = new ListTag();
        for (Spot x : spots) GlobalPos.CODEC.encodeStart(NbtOps.INSTANCE, x.at()).result().ifPresent(at -> {
            CompoundTag c = new CompoundTag();
            c.put("At", at);
            ListTag owners = new ListTag();
            for (UUID o : x.owners()) owners.add(NbtUtils.createUUID(o));
            c.put("Owners", owners);
            l.add(c);
        });
        tag.put("Pending", l);
        return tag;
    }
}
