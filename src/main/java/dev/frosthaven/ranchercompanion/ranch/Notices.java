package dev.frosthaven.ranchercompanion.ranch;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentSerialization;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.saveddata.SavedData;

/**
 * Chat lines for a drekki's owner about things that happened without them (a colony job ended while they were away):
 * sent at once when they are online, else kept and sent at their next login (saved with the world).
 */
public final class Notices extends SavedData {
    private final Map<UUID, List<Tag>> lines = new HashMap<>();
    /** items owed to owners who were away (a colony courier's load when its job ended), given at their next login */
    private final Map<UUID, List<Tag>> parcels = new HashMap<>();

    /** these items to the owner now (inventory, or dropped at their feet when full), else at their next login */
    public static void parcel(MinecraftServer s, UUID owner, net.minecraft.nbt.ListTag items) {
        ServerPlayer p = s.getPlayerList().getPlayer(owner);
        if (p != null && p.isAlive() && !(p instanceof net.neoforged.neoforge.common.util.FakePlayer)) { give(p, items); return; }  /* a dead owner's inventory would be lost on respawn: kept */
        Notices n = get(s);
        for (Tag t : items) n.parcels.computeIfAbsent(owner, k -> new ArrayList<>()).add(t.copy());
        n.setDirty();
    }

    private static void give(ServerPlayer p, List<Tag> items) {
        for (Tag t : items) net.minecraft.world.item.ItemStack.parse(p.registryAccess(), t).ifPresent(st -> { if (!p.getInventory().add(st)) p.drop(st, false); });
    }

    /** items kept for this owner, given now that they are alive and here (login, respawn) */
    public static void handOver(ServerPlayer p) {
        if (!p.isAlive()) return;
        Notices n = get(p.server);
        List<Tag> owed = n.parcels.remove(p.getUUID());
        if (owed != null) { give(p, owed); n.setDirty(); }
    }

    /** items kept for an owner who is away (for the tests) */
    public static int parcelsFor(MinecraftServer s, UUID owner) { return get(s).parcels.getOrDefault(owner, List.of()).size(); }

    /** tells the owner now, or at their next login */
    public static void tell(MinecraftServer s, UUID owner, Component line) {
        ServerPlayer p = s.getPlayerList().getPlayer(owner);
        if (p != null) { p.sendSystemMessage(line); return; }
        Notices n = get(s);
        ComponentSerialization.CODEC.encodeStart(s.registryAccess().createSerializationContext(NbtOps.INSTANCE), line).result()
            .ifPresent(t -> { n.lines.computeIfAbsent(owner, k -> new ArrayList<>()).add(t); n.setDirty(); });
    }

    public static void onLogin(ServerPlayer p) {
        Notices n = get(p.server);
        handOver(p);
        List<Tag> l = n.lines.remove(p.getUUID());
        if (l == null) return;
        n.setDirty();
        var ops = p.server.registryAccess().createSerializationContext(NbtOps.INSTANCE);
        for (Tag t : l) ComponentSerialization.CODEC.parse(ops, t).result().ifPresent(p::sendSystemMessage);
    }

    /** lines kept for an owner who is away (for the tests) */
    public static int waiting(MinecraftServer s, UUID owner) { return get(s).lines.getOrDefault(owner, List.of()).size(); }

    private static Notices get(MinecraftServer s) {
        return s.overworld().getDataStorage().computeIfAbsent(new SavedData.Factory<>(Notices::new, Notices::load), "rancher_companion_notices");
    }

    static Notices load(CompoundTag tag, HolderLookup.Provider reg) {
        Notices n = new Notices();
        for (Tag t : tag.getList("Lines", Tag.TAG_COMPOUND)) {
            CompoundTag c = (CompoundTag) t;
            if (c.hasUUID("Owner") && c.contains("Line")) n.lines.computeIfAbsent(c.getUUID("Owner"), k -> new ArrayList<>()).add(c.get("Line"));
        }
        for (Tag t : tag.getList("Parcels", Tag.TAG_COMPOUND)) {
            CompoundTag c = (CompoundTag) t;
            if (c.hasUUID("Owner") && c.contains("Item")) n.parcels.computeIfAbsent(c.getUUID("Owner"), k -> new ArrayList<>()).add(c.get("Item"));
        }
        return n;
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider reg) {
        ListTag list = new ListTag();
        lines.forEach((owner, l) -> l.forEach(line -> { CompoundTag c = new CompoundTag(); c.putUUID("Owner", owner); c.put("Line", line); list.add(c); }));
        tag.put("Lines", list);
        ListTag ps = new ListTag();
        parcels.forEach((owner, l) -> l.forEach(item -> { CompoundTag c = new CompoundTag(); c.putUUID("Owner", owner); c.put("Item", item); ps.add(c); }));
        tag.put("Parcels", ps);
        return tag;
    }
}
