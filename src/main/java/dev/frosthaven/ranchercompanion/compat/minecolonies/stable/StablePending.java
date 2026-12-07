package dev.frosthaven.ranchercompanion.compat.minecolonies.stable;

import dev.frosthaven.ranchercompanion.block.HatcheryBlock;
import dev.frosthaven.ranchercompanion.block.TroughBlock;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.saveddata.SavedData;

/**
 * A removed stable's blocks that were not loaded at its removal (the colony deleted far away: Part 2 review, finding 12):
 * kept here and broken by the removal rule (blocks, the egg and food drop) once their chunk is loaded again, so no
 * working hatchery is left behind. Its drekki went to No hatchery at the removal itself.
 */
final class StablePending extends SavedData {
    private final List<GlobalPos> spots = new ArrayList<>();

    static StablePending get(MinecraftServer s) {
        return s.overworld().getDataStorage().computeIfAbsent(new SavedData.Factory<>(StablePending::new, StablePending::load), "rancher_companion_stable_pending");
    }

    /** a spot to break when it loads */
    static void add(MinecraftServer s, GlobalPos at) {
        StablePending p = get(s);
        if (!p.spots.contains(at)) { p.spots.add(at); p.setDirty(); }
    }

    /** once a second: each loaded spot still holding our hatchery or trough is broken */
    static void tick(MinecraftServer s) {
        StablePending p = get(s);
        if (p.spots.isEmpty()) return;
        p.spots.removeIf(at -> {
            ServerLevel l = s.getLevel(at.dimension());
            if (l == null) return true;
            if (!l.isLoaded(at.pos())) return false;
            var b = l.getBlockState(at.pos()).getBlock();
            if (b instanceof HatcheryBlock || b instanceof TroughBlock) l.destroyBlock(at.pos(), true);
            StableCompat.LOG.info("[drekki stable] a removed stable's block at {} broken now that it is loaded", at.pos().toShortString());
            return true;
        });
        p.setDirty();
    }

    private static StablePending load(CompoundTag tag, HolderLookup.Provider reg) {
        StablePending p = new StablePending();
        for (Tag t : tag.getList("Spots", Tag.TAG_COMPOUND)) GlobalPos.CODEC.parse(NbtOps.INSTANCE, t).result().ifPresent(p.spots::add);
        return p;
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider reg) {
        ListTag l = new ListTag();
        for (GlobalPos g : spots) GlobalPos.CODEC.encodeStart(NbtOps.INSTANCE, g).result().ifPresent(l::add);
        tag.put("Spots", l);
        return tag;
    }

}
