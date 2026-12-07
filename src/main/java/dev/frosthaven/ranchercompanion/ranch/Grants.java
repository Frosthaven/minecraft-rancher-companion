package dev.frosthaven.ranchercompanion.ranch;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.saveddata.SavedData;

/**
 * Every owner's grants (spec, Permissions: Part 1): per owner, one {@link Grant} per player they added, with its scope
 * and action groups. Stored per owner, not on a hatchery, so one list covers all of an owner's hatcheries. Kept in the
 * overworld's saved data, as the roster.
 */
public final class Grants extends SavedData {
    private final Map<UUID, Map<UUID, Grant>> byOwner = new LinkedHashMap<>();

    public static Grants get(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(new Factory<>(Grants::new, Grants::load, null), "rancher_companion_grants");
    }

    /** the grant this owner gave this player, or null */
    public Grant of(UUID owner, UUID player) {
        Map<UUID, Grant> m = byOwner.get(owner);
        return m == null ? null : m.get(player);
    }

    /** an owner's grants, in the order the players were added */
    public List<Grant> given(UUID owner) {
        Map<UUID, Grant> m = byOwner.get(owner);
        return m == null ? List.of() : new ArrayList<>(m.values());
    }

    /** every grant this player holds, by owner */
    public Map<UUID, Grant> held(UUID player) {
        Map<UUID, Grant> out = new LinkedHashMap<>();
        for (var en : byOwner.entrySet()) { Grant g = en.getValue().get(player); if (g != null) out.put(en.getKey(), g); }
        return out;
    }

    /** a player on the owner's list (kept as it is when there already); new ones start at This hatchery, nothing ticked */
    public Grant add(UUID owner, UUID player, String name, GlobalPos here) {
        Map<UUID, Grant> m = byOwner.computeIfAbsent(owner, k -> new LinkedHashMap<>());
        Grant g = m.get(player);
        if (g == null) { g = new Grant(player, name, here == null ? Grant.ALL : Grant.THIS, here, 0); m.put(player, g); setDirty(); }
        else if (name != null && !name.equals(g.name)) { g.name = name; setDirty(); }
        return g;
    }

    /** a player's scope; This takes the hatchery it is set at */
    public void scope(UUID owner, UUID player, int scope, GlobalPos here) {
        Grant g = of(owner, player);
        if (g == null || scope < Grant.ALL || scope > Grant.NONE || scope == Grant.THIS && here == null) return;
        g.scope = scope;
        g.hatchery = scope == Grant.THIS ? here : null;
        setDirty();
    }

    public void groups(UUID owner, UUID player, int bits) {
        Grant g = of(owner, player);
        if (g == null) return;
        g.groups = bits & Access.Group.ALL_BITS;
        setDirty();
    }

    /** players left with nothing ticked leave the list (when the owner next opens the window) */
    public boolean prune(UUID owner) {
        Map<UUID, Grant> m = byOwner.get(owner);
        if (m == null || !m.values().removeIf(g -> g.groups == 0)) return false;
        if (m.isEmpty()) byOwner.remove(owner);
        setDirty();
        return true;
    }

    public static Grants load(CompoundTag tag, HolderLookup.Provider reg) {
        Grants out = new Grants();
        for (Tag t : tag.getList("owners", Tag.TAG_COMPOUND)) {
            CompoundTag o = (CompoundTag) t;
            if (!o.hasUUID("owner")) continue;
            Map<UUID, Grant> m = new LinkedHashMap<>();
            for (Tag gt : o.getList("grants", Tag.TAG_COMPOUND)) {
                CompoundTag c = (CompoundTag) gt;
                if (!c.hasUUID("player")) continue;
                GlobalPos at = c.contains("hatchery") ? GlobalPos.CODEC.parse(NbtOps.INSTANCE, c.get("hatchery")).result().orElse(null) : null;
                int scope = c.getInt("scope");
                if (scope == Grant.THIS && at == null) scope = Grant.ALL;  /* a This scope whose hatchery could not be read: never wider than All */
                m.put(c.getUUID("player"), new Grant(c.getUUID("player"), c.getString("name"), scope, at, c.getInt("groups") & Access.Group.ALL_BITS));
            }
            if (!m.isEmpty()) out.byOwner.put(o.getUUID("owner"), m);
        }
        return out;
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider reg) {
        ListTag owners = new ListTag();
        for (var en : byOwner.entrySet()) {
            CompoundTag o = new CompoundTag();
            o.putUUID("owner", en.getKey());
            ListTag list = new ListTag();
            for (Grant g : en.getValue().values()) {
                CompoundTag c = new CompoundTag();
                c.putUUID("player", g.who);
                c.putString("name", g.name);
                c.putInt("scope", g.scope);
                c.putInt("groups", g.groups);
                if (g.hatchery != null) GlobalPos.CODEC.encodeStart(NbtOps.INSTANCE, g.hatchery).result().ifPresent(p -> c.put("hatchery", p));
                list.add(c);
            }
            o.put("grants", list);
            owners.add(o);
        }
        tag.put("owners", owners);
        return tag;
    }
}
