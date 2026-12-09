package dev.frosthaven.ranchercompanion.ranch;

import dev.frosthaven.ranchercompanion.block.HatcheryBlockEntity;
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
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.saveddata.SavedData;

/**
 * Every hatchery the server has seen, as last seen (spec, Checkout: the hatchery picker): its owner, name, egg and
 * breeding, written each time the hatchery changes or loads. The hatchery screen's picker lists a player's hatcheries
 * from here and shows a far one's nest and breeding without loading it. A rename of an unloaded hatchery waits here
 * until the hatchery loads. Kept in the overworld's saved data, as the roster.
 */
public final class Hatcheries extends SavedData {
    public static final class Site {
        public final GlobalPos pos;
        public UUID owner;
        public Component name;
        public ItemStack egg = ItemStack.EMPTY;
        /** the egg's incubation and the game and day time it was counted at (HatcheryBlockEntity's count) */
        public long eggBase, eggSince, eggSinceDay;
        public UUID breedA, breedB;
        public long breedStart;
        public boolean twin;
        /** a rename made while the hatchery was unloaded, with its formatting codes (Names): the name it takes when it
         *  loads ("" clears it); null for none */
        public String rename;
        /** the drekki (roster id) mentoring here, or null (ranch/Mentors checks it still qualifies) */
        public UUID mentor;
        /** whom the mentor raises (Mentors.HOME, CREATE, COLONY bits; Shane, 2026-11-29): all by default */
        public int raise = Mentors.ALL;
        /** its permission mode (AccessModes: Manual, Follow colony, Follow chunk), the colony or claim team it follows,
         *  and whether a compat fixed it (a Drekki Stable) */
        public int mode;
        public String modeRef;
        public boolean modeFixed;
        /** per follow mode (AccessModes id): what each tier gets, as Access.Group bits; null for the defaults */
        public final int[][] tiers = new int[AccessModes.COUNT][];

        Site(GlobalPos pos) { this.pos = pos; }

        /** the egg's incubation now, counted as the hatchery counts it (the larger of game ticks and day time since) */
        public long incubation(MinecraftServer s) {
            if (egg.isEmpty()) return 0;
            long g = s.overworld().getGameTime(), d = s.overworld().getDayTime();
            return eggBase + Math.max(0, Math.max(g - eggSince, d - eggSinceDay));
        }
    }

    private final Map<GlobalPos, Site> sites = new LinkedHashMap<>();

    public static Hatcheries get(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(new Factory<>(Hatcheries::new, Hatcheries::load, null), "rancher_companion_hatcheries");
    }

    public Site get(GlobalPos pos) { return sites.get(pos); }

    /** the record of a hatchery, made when it has none yet (one known only from the roster, unseen since 0.9.0) */
    public Site site(GlobalPos pos) { setDirty(); return sites.computeIfAbsent(pos, Site::new); }

    public List<Site> all() { return new ArrayList<>(sites.values()); }

    /** a hatchery's state now (a change, or its load) */
    public void note(HatcheryBlockEntity be) {
        if (be.getLevel() == null || be.getLevel().isClientSide) return;
        GlobalPos at = Roster.at(be.getLevel(), be.getBlockPos());
        Site s = sites.computeIfAbsent(at, Site::new);
        s.owner = be.owner();
        s.name = be.name();
        s.egg = be.egg().copy();
        long[] t = be.eggClock();
        s.eggBase = t[0]; s.eggSince = t[1]; s.eggSinceDay = t[2];
        s.breedA = be.breedA(); s.breedB = be.breedB(); s.breedStart = be.breedStart();
        s.twin = Pairing.starlight(be.breedTonic());
        setDirty();
    }

    /** a rename for a hatchery that is not loaded: shown at once, applied when it loads */
    public void renameLater(Site s, String name) {
        s.rename = name;
        s.name = Names.parse(name);
        setDirty();
    }

    /** the rename a hatchery takes as it loads, or null; cleared */
    public String takeRename(GlobalPos at) {
        Site s = sites.get(at);
        if (s == null || s.rename == null) return null;
        String n = s.rename;
        s.rename = null;
        setDirty();
        return n;
    }

    public void remove(GlobalPos pos) { if (sites.remove(pos) != null) setDirty(); }

    public static Hatcheries load(CompoundTag tag, HolderLookup.Provider reg) {
        Hatcheries h = new Hatcheries();
        for (Tag t : tag.getList("sites", Tag.TAG_COMPOUND)) {
            CompoundTag c = (CompoundTag) t;
            GlobalPos pos = GlobalPos.CODEC.parse(NbtOps.INSTANCE, c.get("pos")).result().orElse(null);
            if (pos == null) continue;
            Site s = new Site(pos);
            if (c.hasUUID("owner")) s.owner = c.getUUID("owner");
            if (c.contains("name")) s.name = Component.Serializer.fromJson(c.getString("name"), reg);
            if (c.contains("egg")) s.egg = ItemStack.parseOptional(reg, c.getCompound("egg"));
            s.eggBase = c.getLong("eggBase"); s.eggSince = c.getLong("eggSince"); s.eggSinceDay = c.getLong("eggSinceDay");
            if (c.hasUUID("breedA") && c.hasUUID("breedB")) { s.breedA = c.getUUID("breedA"); s.breedB = c.getUUID("breedB"); }
            s.breedStart = c.getLong("breedStart");
            s.twin = c.getBoolean("twin");
            if (c.contains("rename")) s.rename = c.getString("rename");
            if (c.hasUUID("mentor")) s.mentor = c.getUUID("mentor");
            if (c.contains("raise")) s.raise = c.getInt("raise") & Mentors.ALL;
            s.mode = c.getInt("mode");
            if (c.contains("modeRef")) s.modeRef = c.getString("modeRef");
            s.modeFixed = c.getBoolean("modeFixed");
            for (int m = 1; m < AccessModes.COUNT; m++) {
                int[] tt = c.getIntArray("tiers" + m);
                if (tt.length != AccessModes.TIERS) continue;
                for (int i = 0; i < tt.length; i++) tt[i] &= AccessModes.allowed(i);  /* the old Mail bit (0.11.0 to 0.11.2) is ignored */
                s.tiers[m] = tt;
            }
            h.sites.put(pos, s);
        }
        return h;
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider reg) {
        ListTag list = new ListTag();
        for (Site s : sites.values()) {
            CompoundTag c = new CompoundTag();
            GlobalPos.CODEC.encodeStart(NbtOps.INSTANCE, s.pos).result().ifPresent(p -> c.put("pos", p));
            if (s.owner != null) c.putUUID("owner", s.owner);
            if (s.name != null) c.putString("name", Component.Serializer.toJson(s.name, reg));
            if (!s.egg.isEmpty()) c.put("egg", s.egg.save(reg));
            c.putLong("eggBase", s.eggBase); c.putLong("eggSince", s.eggSince); c.putLong("eggSinceDay", s.eggSinceDay);
            if (s.breedA != null && s.breedB != null) { c.putUUID("breedA", s.breedA); c.putUUID("breedB", s.breedB); c.putLong("breedStart", s.breedStart); }
            if (s.twin) c.putBoolean("twin", true);
            if (s.rename != null) c.putString("rename", s.rename);
            if (s.mentor != null) c.putUUID("mentor", s.mentor);
            if (s.raise != Mentors.ALL) c.putInt("raise", s.raise);
            if (s.mode != 0) c.putInt("mode", s.mode);
            if (s.modeRef != null) c.putString("modeRef", s.modeRef);
            if (s.modeFixed) c.putBoolean("modeFixed", true);
            for (int m = 1; m < AccessModes.COUNT; m++) if (s.tiers[m] != null) c.putIntArray("tiers" + m, s.tiers[m]);
            list.add(c);
        }
        tag.put("sites", list);
        return tag;
    }
}
