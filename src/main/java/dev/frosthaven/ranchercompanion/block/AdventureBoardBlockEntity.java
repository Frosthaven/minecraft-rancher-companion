package dev.frosthaven.ranchercompanion.block;

import dev.frosthaven.ranchercompanion.adventure.Adventures;
import java.util.Collections;
import java.util.Set;
import java.util.UUID;
import java.util.WeakHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

/**
 * A Drekki Adventure Board's own data, on its master part only (spec, "Drekki Adventure Board"): its owner (who placed it)
 * and its hatchery link. Quests, parties and loot are never here: they live in AdventureData by owner and hatchery, so a
 * broken board loses nothing and a new one shows the same. Loaded boards are known so a change to a book updates their
 * status at once.
 */
public final class AdventureBoardBlockEntity extends BlockEntity implements Linked {
    private UUID owner;
    private GlobalPos link;

    /** the loaded boards on the server */
    private static final Set<AdventureBoardBlockEntity> LOADED = Collections.newSetFromMap(new WeakHashMap<>());

    public AdventureBoardBlockEntity(BlockPos pos, BlockState state) { super(DrekkiBlocks.ADVENTURE_BOARD_ENTITY.get(), pos, state); }

    @Override public UUID owner() { return owner; }
    public void claim(UUID p) { if (owner == null) { owner = p; changed(); } }
    @Override public GlobalPos link() { return link; }
    @Override public void setLink(GlobalPos at) { link = at; changed(); refreshStatus(); }

    @Override
    public void onLoad() {
        super.onLoad();
        if (level instanceof ServerLevel sl) {
            synchronized (LOADED) { LOADED.add(this); }
            sl.getServer().execute(() -> { if (!isRemoved()) { TroughLinks.refresh(this); refreshStatus(); } });
        }
    }

    /** in the loaded set from the moment it stands in a chunk (onLoad runs a tick later) */
    @Override
    public void clearRemoved() {
        super.clearRemoved();
        if (level instanceof ServerLevel) synchronized (LOADED) { LOADED.add(this); }
    }

    @Override
    public void setRemoved() {
        synchronized (LOADED) { LOADED.remove(this); }
        super.setRemoved();
    }

    /** every loaded board of this owner, and every unowned one (a colony board serves many), shows its state
     *  (Adventures.onChanged) */
    public static void refresh(net.minecraft.server.MinecraftServer s, UUID owner) {
        java.util.List<AdventureBoardBlockEntity> l;
        synchronized (LOADED) { l = new java.util.ArrayList<>(LOADED); }
        for (AdventureBoardBlockEntity be : l) if (!be.isRemoved() && (be.owner == null || owner.equals(be.owner))) be.refreshStatus();
    }

    /** the loaded boards in this level within this distance (BoardFacts) */
    public static java.util.List<AdventureBoardBlockEntity> near(Level level, net.minecraft.world.phys.Vec3 at, double dist) {
        java.util.List<AdventureBoardBlockEntity> out = new java.util.ArrayList<>();
        synchronized (LOADED) {
            for (AdventureBoardBlockEntity be : LOADED)
                if (!be.isRemoved() && be.level == level && be.worldPosition.getCenter().distanceToSqr(at) <= dist * dist) out.add(be);
        }
        return out;
    }

    /** its parts' STATUS: active while its owner's book for its link has a party away, or a party sent from it is */
    public void refreshStatus() {
        if (!(level instanceof ServerLevel sl)) return;
        int st = owner == null || link == null ? 0 : Adventures.status(sl.getServer(), owner, link);
        if (st == 0 && dev.frosthaven.ranchercompanion.adventure.AdventureData.get(sl.getServer()).anyFrom(at())) st = 1;
        AdventureBoardBlock.setStatus(level, worldPosition, getBlockState(), AdventureBoardBlock.Status.values()[st]);
    }

    /** a colony board's links: each player's own pick (the stable's hatchery when none) */
    private final java.util.Map<UUID, GlobalPos> links = new java.util.HashMap<>();

    public GlobalPos linkFor(UUID p, GlobalPos fallback) { return links.getOrDefault(p, fallback); }

    public void setLinkFor(UUID p, GlobalPos at) { links.put(p, at); setChanged(); }

    /** no owner and no link: a board from a blueprint or a schematic (its saved owner was the author's) */
    public void disown() { owner = null; link = null; links.clear(); changed(); }

    private void changed() {
        setChanged();
        if (level != null) level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_ALL);
    }

    public GlobalPos at() { return GlobalPos.of(level.dimension(), worldPosition); }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider reg) {
        super.saveAdditional(tag, reg);
        if (owner != null) tag.putUUID("Owner", owner);
        if (link != null) { tag.putString("LinkDim", link.dimension().location().toString()); tag.putLong("Link", link.pos().asLong()); }
        net.minecraft.nbt.ListTag ls = new net.minecraft.nbt.ListTag();
        for (var e : links.entrySet()) {
            CompoundTag c = new CompoundTag();
            c.putUUID("Player", e.getKey()); c.putString("Dim", e.getValue().dimension().location().toString()); c.putLong("Pos", e.getValue().pos().asLong());
            ls.add(c);
        }
        if (!ls.isEmpty()) tag.put("Links", ls);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider reg) {
        super.loadAdditional(tag, reg);
        owner = tag.hasUUID("Owner") ? tag.getUUID("Owner") : null;
        link = tag.contains("Link") ? GlobalPos.of(net.minecraft.resources.ResourceKey.create(net.minecraft.core.registries.Registries.DIMENSION,
            net.minecraft.resources.ResourceLocation.parse(tag.getString("LinkDim"))), BlockPos.of(tag.getLong("Link"))) : null;
        links.clear();
        for (net.minecraft.nbt.Tag x : tag.getList("Links", net.minecraft.nbt.Tag.TAG_COMPOUND)) {
            CompoundTag c = (CompoundTag) x;
            links.put(c.getUUID("Player"), GlobalPos.of(net.minecraft.resources.ResourceKey.create(net.minecraft.core.registries.Registries.DIMENSION,
                net.minecraft.resources.ResourceLocation.parse(c.getString("Dim"))), BlockPos.of(c.getLong("Pos"))));
        }
    }

    /** the client's copy: the owner only (the break and dye rules) */
    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider reg) {
        CompoundTag tag = new CompoundTag();
        if (owner != null) tag.putUUID("Owner", owner);
        return tag;
    }

    @Override
    public Packet<ClientGamePacketListener> getUpdatePacket() { return ClientboundBlockEntityDataPacket.create(this); }

    @Override public Level getLevel() { return level; }
}
