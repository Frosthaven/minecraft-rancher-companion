package dev.frosthaven.ranchercompanion.ranch;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.saveddata.SavedData;

/**
 * Every owner's drekki, the source of truth (spec, Checkout): one record per drekki with its whole entity save, where it
 * is and its hatchery. Kept in the overworld's saved data, so it outlives chunks, logouts and broken hatcheries.
 */
public final class Roster extends SavedData {
    /** HOME: lives at its hatchery; OUT: checked out, with its owner; CARRIED: checked out, in a carrier; NONE: no hatchery,
     *  data only; WORK: employed in a Create role (a conductor, a stock keeper), on its seat and no longer with its owner
     *  (spec, Go here: Employed); TOMB: a ghost summoned at its tombstone (home: the tombstone), within 3 blocks of it */
    public enum Where { HOME, OUT, CARRIED, NONE, WORK, TOMB }

    public static final long DAY = 24000, REST = 4 * DAY;  /* 4 days (Shane, 2026-11-28; was 3): a day apart from the egg's 3 */

    /** the clock rest is counted on: the overworld's day time, which a night slept through or /time add moves on */
    public static long now(MinecraftServer server) { return server.overworld().getDayTime(); }

    public void rest(Entry e, long now) { e.restUntil = now + REST; setDirty(); }

    /** a pairing starts: a day of breeding, then the 3-day rest, both on the clock so they hold while the hatchery is unloaded */
    public void startBreeding(Entry e, long now) { e.breedUntil = now + DAY; e.restUntil = now + DAY + REST; setDirty(); }

    /** a breeding ends: laid (the rest stays) or cancelled (no rest) */
    public void endBreeding(Entry e, boolean cancelled) { e.breedUntil = 0; if (cancelled) e.restUntil = 0; setDirty(); }

    public static final class Entry {
        public final UUID id;
        /** its owner; changes only by Take ownership (Keep.takeOwnership, through Roster.setOwner) */
        public UUID owner;
        public CompoundTag save;
        /** OUT or CARRIED with a player who is not its owner (spec, Owner decides how far access goes): a grantee with Take
         *  out, or a borrower (lent); null while it is with its owner or not out */
        public UUID holder;
        /** out on a Lend to holder (Lends): Care and Handle for the borrower, nothing else */
        public boolean lent;
        /** a loan started by a player with Manage, not its owner (Lends): that player may end it too; null otherwise */
        public UUID lender;

        /** the player it is out with: its holder, else its owner */
        public UUID keeper() { return holder != null ? holder : owner; }
        public Where where;
        public GlobalPos home;
        /** CARRIED: the code the carrier holding it carries (DrekkiData.CARRY_TOKEN); null before 0.3.2's carries */
        public UUID carry;
        /** the hatchery it last lived at, kept while it is out: its kin are the drekki of the same one (spec, Mood: Kinship) */
        public GlobalPos base;
        /** its base was taken by that hatchery's removal (orphan) and none came since: saved as "baseCleared", so the
         *  0.7 load migration (a drekki with no base gets its owner's main hatchery) passes it by (review finding 3) */
        boolean baseCleared;
        /** OUT and told to stay: where it stays; null while it follows (spec, Stay and follow). WORK: where it last was */
        public GlobalPos stay;
        /** WORK: its job (Seats.CONDUCTOR, STOCK_KEEPER, or EMPLOYED when not known); 0 otherwise */
        public int role;
        /** WORK on a train: the train (Create's id), so a recall gives its owner the train's schedule back even when the
         *  drekki is not loaded (Seats.returnTools); null otherwise */
        public UUID workplace;
        /** WORK in a colony job (role ColonyRules.COURIER or GUARD): the MineColonies colony's id and its hut's position
         *  (the guard tower, barracks tower or warehouse); 0 and null otherwise */
        public int colony;
        public GlobalPos post;
        /** WORK in a colony job: the overworld day time it was hired (the newest go first when a colony shrinks) */
        public long hiredAt;
        /** a colony courier's load (items it carries), kept here and never on the entity, so a stale copy of the entity
         *  cannot duplicate it; an empty list when it carries nothing. Survives the job ending until it is handed back */
        public net.minecraft.nbt.ListTag cargo = new net.minecraft.nbt.ListTag();
        /** after a pairing: the overworld day time its 3-day rest ends (spec, Pairing); 0 when not resting */
        public long restUntil;
        /** pairing at its hatchery until this overworld day time (a day; spec, Breeding: Pairing): it stays home and cannot
         *  pair again; 0 when not breeding */
        public long breedUntil;

        /** the roster's eye is shut (spec, Hidden at the hatchery): while it lives at its hatchery (HOME) it has no entity
         *  and its life goes on as data (ranch/Hidden). Away (out, lent, carried, employed) it is always in the world; the
         *  flag stays as set and applies again when it comes home. Saved as "hidden", absent (visible) by default */
        public boolean hidden;

        /** kept off the world now: the eye shut and at home */
        public boolean offWorld() { return hidden && where == Where.HOME; }

        public boolean breeding(long now) { return breedUntil != 0 && now < breedUntil; }

        /** whole days of rest left, rounded up (0: not resting). Never more than a full rest: a clock set back adds nothing */
        public int restDays(long now) {
            long left = Math.min(restUntil - now, REST);
            return left <= 0 ? 0 : (int) ((left + DAY - 1) / DAY);
        }

        Entry(UUID id, UUID owner, CompoundTag save, Where where, GlobalPos home) {
            this.id = id; this.owner = owner; this.save = save; this.where = where; this.home = home; this.base = home;
        }

        public boolean livesAt(GlobalPos pos) { return where == Where.HOME && pos.equals(home); }
    }

    private final Map<UUID, Entry> byId = new LinkedHashMap<>();
    /** every coat (fur line, a bit per Lineage index) each owner has ever had, kept after a release (spec, Breeding:
     *  the child's preview shows only coats its owner has had, and the muted ones) */
    private final Map<UUID, Long> coats = new java.util.HashMap<>();

    private void coat(Entry e) {
        int line = e.save.getInt("Line");
        if (line < 0 || line >= 64) return;
        long had = coats.getOrDefault(e.owner, 0L), now = had | 1L << line;
        if (now != had) { coats.put(e.owner, now); setDirty(); }
    }

    /** the coats this owner has had: recorded ones and those of the drekki they own now */
    public long coats(UUID owner) {
        long c = coats.getOrDefault(owner, 0L);
        for (Entry e : byId.values()) if (e.owner.equals(owner)) { int l = e.save.getInt("Line"); if (l >= 0 && l < 64) c |= 1L << l; }
        return c;
    }
    /** the drekki out with each player (OUT or CARRIED; one at most), by keeper (its holder, else its owner), kept in step
     *  by add, remove, move, hold and setOwner */
    private final Map<UUID, Entry> outByOwner = new java.util.HashMap<>();

    /** how many drekki have each hatchery as their base, kept in step with every change of base (kinship) */
    private final Map<GlobalPos, Integer> bases = new java.util.HashMap<>();

    private void base(Entry e, GlobalPos to) {
        if (java.util.Objects.equals(e.base, to)) return;
        if (e.base != null) bases.merge(e.base, -1, (a, b) -> a + b <= 0 ? null : a + b);
        e.base = to;
        if (to != null) { bases.merge(to, 1, Integer::sum); e.baseCleared = false; }
    }

    private void index(Entry e) {
        outByOwner.values().removeIf(v -> v == e);
        if (e.where != Where.OUT && e.where != Where.CARRIED) return;
        /* move(OUT) runs before hold(holder) sets who it is out with: in that step its keeper is its owner, and the owner's
           own drekki out stays indexed (a partner's Take out or a Lend wiped the owner's entry before) */
        Entry prev = outByOwner.get(e.keeper());
        if (prev == null || prev.where != Where.OUT && prev.where != Where.CARRIED || !e.keeper().equals(prev.keeper())) outByOwner.put(e.keeper(), e);
    }

    /** out with this player (a grantee's Take out or a Lend), or back with its owner (null); OUT or CARRIED only */
    public void hold(Entry e, UUID holder, boolean lent) {
        e.holder = holder != null && !holder.equals(e.owner) ? holder : null;
        e.lent = e.holder != null && lent;
        e.lender = null;  /* Lends names it after the hold */
        index(e); setDirty();
    }

    /** Take ownership: the drekki is the new owner's in every respect; it stays where it is */
    public void setOwner(Entry e, UUID owner) {
        e.owner = owner;
        if (owner.equals(e.holder)) { e.holder = null; e.lent = false; }
        if (owner.equals(e.lender)) e.lender = null;
        index(e); coat(e); setDirty();
    }

    public static Roster get(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(new Factory<>(Roster::new, Roster::load, null), "rancher_companion_roster");
    }

    public Entry get(UUID id) { return byId.get(id); }

    /** every record */
    public java.util.Collection<Entry> all() { return java.util.Collections.unmodifiableCollection(byId.values()); }

    public List<Entry> of(UUID owner) {
        List<Entry> out = new ArrayList<>();
        for (Entry e : byId.values()) if (e.owner.equals(owner)) out.add(e);
        return out;
    }

    public List<Entry> at(GlobalPos home) {
        List<Entry> out = new ArrayList<>();
        for (Entry e : byId.values()) if (e.livesAt(home)) out.add(e);
        return out;
    }

    /** every drekki out with a player who is not its owner (Keep.recheck) */
    public List<Entry> held() {
        List<Entry> l = new ArrayList<>();
        for (Entry e : outByOwner.values()) if (e.holder != null) l.add(e);
        return l;
    }

    /** the drekki out with this player (their own, a grantee's Take out or a borrowed one; with them or in a carrier), or null */
    public Entry out(UUID player) { return outByOwner.get(player); }

    /** the drekki in this colony's jobs (MineColonies: its id and dimension), at any hut */
    public List<Entry> inColony(int colony, net.minecraft.resources.ResourceKey<net.minecraft.world.level.Level> dim) {
        List<Entry> l = new java.util.ArrayList<>();
        for (Entry e : byId.values())
            if (e.where == Where.WORK && e.colony == colony && e.post != null && e.post.dimension().equals(dim)) l.add(e);
        return l;
    }

    /** every drekki in a colony job (the start-up sweep, the town hall) */
    public List<Entry> inColonies() {
        List<Entry> l = new java.util.ArrayList<>();
        for (Entry e : byId.values()) if (e.where == Where.WORK && ColonyRules.colonyRole(e.role)) l.add(e);
        return l;
    }

    public Entry add(UUID id, UUID owner, CompoundTag save, Where where, GlobalPos home) {
        Entry e = new Entry(id, owner, save, where, null);
        e.home = home;
        base(e, home);
        byId.put(id, e);
        index(e);
        coat(e);
        setDirty();
        return e;
    }

    public void remove(UUID id) {
        Entry gone = byId.get(id);
        if (gone != null) leaveColony(gone);  /* released, dead: off its colony job first */
        Entry e = byId.remove(id);
        if (e != null) { outByOwner.values().removeIf(v -> v == e); base(e, null); setDirty(); }
    }

    /** a drekki leaves a colony job, by any way (dismissed, recalled, sent home, checked in or out, released, dead):
     *  the compat hands its requests and load back (ColonyRules.onRelease), the hut's tab is told, and whatever load is
     *  left goes to its owner (ColonyRules.handBack). Called before the record changes, while it still says where it worked */
    private void leaveColony(Entry e) {
        if (e.where != Where.WORK || !ColonyRules.colonyRole(e.role)) return;
        ColonyRules.onRelease.accept(e);
        ColonyRules.onChanged.accept(e);
        ColonyRules.handBack(e);
    }

    public void move(Entry e, Where where, GlobalPos home) {
        if (where != Where.WORK || e.where != Where.WORK) leaveColony(e);
        e.where = where; e.home = home;
        if (home != null) base(e, home);
        if (where != Where.CARRIED) e.carry = null;
        if (where != Where.OUT && where != Where.CARRIED) { e.holder = null; e.lent = false; e.lender = null; }  /* home, employed or no hatchery: no one holds it */
        e.stay = null;  /* checked in, carried or checked out again: it follows */
        if (where != Where.WORK) { e.role = 0; e.workplace = null; e.colony = 0; e.post = null; e.hiredAt = 0; }
        index(e); setDirty();
    }

    /** the other drekki whose base is this one's hatchery, checked out or not */
    public int kin(Entry e) { return e.base == null ? 0 : Math.max(0, bases.getOrDefault(e.base, 0) - 1); }

    /** sets a drekki's base hatchery (tests, and moves that keep the record) */
    public void setBase(Entry e, GlobalPos to) { base(e, to); setDirty(); }

    /** the record's save from the entity now; ranks the record has and the save lacks (a copy that never ticked) are kept */
    public void snapshot(Entry e, CompoundTag save) {
        int[] kept = dev.frosthaven.ranchercompanion.life.Ranks.valid(e.save.getCompound("Life").getIntArray("ranks"));
        if (kept != null && save.contains("Life") && dev.frosthaven.ranchercompanion.life.Ranks.valid(save.getCompound("Life").getIntArray("ranks")) == null)
            save.getCompound("Life").putIntArray("ranks", kept);
        e.save = save; coat(e); setDirty();
    }

    public void stay(Entry e, GlobalPos at) { e.stay = at; setDirty(); }

    /** a broken hatchery: its drekki go to No hatchery, kept as data */
    public void orphan(GlobalPos home) {
        for (Entry e : byId.values()) { if (e.livesAt(home)) { e.where = Where.NONE; e.home = null; setDirty(); } if (home.equals(e.base)) { base(e, null); e.baseCleared = true; setDirty(); } }
    }

    public static Roster load(CompoundTag tag, HolderLookup.Provider reg) {
        Roster r = new Roster();
        for (Tag t : tag.getList("drekki", Tag.TAG_COMPOUND)) {
            CompoundTag c = (CompoundTag) t;
            GlobalPos home = c.contains("home") ? GlobalPos.CODEC.parse(NbtOps.INSTANCE, c.get("home")).result().orElse(null) : null;
            Where where = Where.valueOf(c.getString("where"));
            Entry e = new Entry(c.getUUID("id"), c.getUUID("owner"), c.getCompound("save"), where, home);
            if (c.hasUUID("carry")) e.carry = c.getUUID("carry");
            e.cargo = c.getList("cargo", net.minecraft.nbt.Tag.TAG_COMPOUND);
            /* "phoenix" (a Phoenix egg owed or out) went with Phoenix Heart in 0.7: that drekki is back, as data at No hatchery */
            e.role = where == Where.WORK ? Math.max(1, c.getInt("role")) : 0;  /* employed before 0.4.13 kept no role */
            if (where == Where.WORK && c.hasUUID("workplace")) e.workplace = c.getUUID("workplace");
            if (where == Where.WORK) {
                e.colony = c.getInt("colony");
                e.hiredAt = c.getLong("hired");
                if (c.contains("post")) e.post = GlobalPos.CODEC.parse(NbtOps.INSTANCE, c.get("post")).result().orElse(null);
            }
            if ((where == Where.OUT || where == Where.CARRIED) && c.hasUUID("holder")) { e.holder = c.getUUID("holder"); e.lent = c.getBoolean("lent"); if (e.lent && c.hasUUID("lender")) e.lender = c.getUUID("lender"); }
            e.hidden = c.getBoolean("hidden");
            e.restUntil = c.getLong("restUntil");
            e.breedUntil = c.getLong("breedUntil");
            if (c.contains("stay")) e.stay = GlobalPos.CODEC.parse(NbtOps.INSTANCE, c.get("stay")).result().orElse(null);
            GlobalPos base = c.contains("base") ? GlobalPos.CODEC.parse(NbtOps.INSTANCE, c.get("base")).result().orElse(home) : home;
            e.base = null;
            r.base(e, base);
            e.baseCleared = base == null && c.getBoolean("baseCleared");
            r.byId.put(e.id, e);
            r.index(e);
        }
        /* a drekki employed or checked out before kinship (0.7.0) kept no base: its owner's hatchery, the one most of
           their checked-in drekki live at (a train driver had no kin at all, Shane, 2026-11-27). Not one whose base a
           hatchery's removal took (saved "baseCleared" since 0.10.0): it stays without one (review finding 3). A save
           from 0.9.7 or before has no such flag, so its drekki load exactly as they did there */
        for (Entry e : r.byId.values()) {
            if (e.base != null || e.baseCleared || e.where == Where.HOME || e.where == Where.TOMB) continue;
            Map<GlobalPos, Integer> homes = new java.util.HashMap<>();
            for (Entry o : r.byId.values()) if (o.owner.equals(e.owner) && o.where == Where.HOME && o.home != null) homes.merge(o.home, 1, Integer::sum);
            homes.entrySet().stream().max(Map.Entry.comparingByValue()).ifPresent(h -> r.base(e, h.getKey()));
            if (e.base != null) r.setDirty();
        }
        if (r.rollRanks()) r.setDirty();
        CompoundTag c = tag.getCompound("coats");
        for (String k : c.getAllKeys()) try { r.coats.put(UUID.fromString(k), c.getLong(k)); } catch (IllegalArgumentException ignored) {}
        return r;
    }

    /** the one-time roll of stat ranks (Drekki stats, 0.11.0) for each record saved before them: within its coat's budget,
     *  as a parentless egg's, seeded from its id (Ranks.oneTime: any later roll of it gives the same ranks). Every copy of a drekki reads its ranks from here (DrekkiEntity.settleRanks),
     *  so a record off the world (No hatchery, carried, at work, a ghost) and the entity agree. True when any was rolled */
    public boolean rollRanks() {
        boolean any = false;
        for (Entry e : byId.values()) {
            if (!e.save.contains("Life")) continue;  /* a save from before 0.4.0: its entity rolls at its first tick */
            CompoundTag life = e.save.getCompound("Life");
            int line = e.save.getInt("Line");
            if (dev.frosthaven.ranchercompanion.look.Lineage.of(line).rare() && !life.getBoolean("rareBlood")) { life.putBoolean("rareBlood", true); any = true; }  /* a rare line carries */
            if (dev.frosthaven.ranchercompanion.life.Ranks.valid(life.getIntArray("ranks")) != null) continue;
            life.putIntArray("ranks", dev.frosthaven.ranchercompanion.life.Ranks.oneTime(e.id, dev.frosthaven.ranchercompanion.life.Ranks.coat(line, life.getBoolean("rareBlood"))));
            any = true;
        }
        return any;
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider reg) {
        ListTag list = new ListTag();
        for (Entry e : byId.values()) {
            CompoundTag c = new CompoundTag();
            c.putUUID("id", e.id); c.putUUID("owner", e.owner); c.put("save", e.save); c.putString("where", e.where.name());
            if (e.carry != null) c.putUUID("carry", e.carry);
            if (e.role != 0) c.putInt("role", e.role);
            if (e.workplace != null) c.putUUID("workplace", e.workplace);
            if (e.colony != 0) c.putInt("colony", e.colony);
            if (e.hiredAt != 0) c.putLong("hired", e.hiredAt);
            if (!e.cargo.isEmpty()) c.put("cargo", e.cargo);
            if (e.post != null) GlobalPos.CODEC.encodeStart(NbtOps.INSTANCE, e.post).result().ifPresent(h -> c.put("post", h));
            if (e.holder != null) { c.putUUID("holder", e.holder); if (e.lent) c.putBoolean("lent", true); if (e.lent && e.lender != null) c.putUUID("lender", e.lender); }
            if (e.hidden) c.putBoolean("hidden", true);
            if (e.restUntil != 0) c.putLong("restUntil", e.restUntil);
            if (e.breedUntil != 0) c.putLong("breedUntil", e.breedUntil);
            if (e.home != null) GlobalPos.CODEC.encodeStart(NbtOps.INSTANCE, e.home).result().ifPresent(h -> c.put("home", h));
            if (e.stay != null) GlobalPos.CODEC.encodeStart(NbtOps.INSTANCE, e.stay).result().ifPresent(h -> c.put("stay", h));
            if (e.base != null) GlobalPos.CODEC.encodeStart(NbtOps.INSTANCE, e.base).result().ifPresent(h -> c.put("base", h));
            else if (e.baseCleared) c.putBoolean("baseCleared", true);
            list.add(c);
        }
        tag.put("drekki", list);
        CompoundTag c = new CompoundTag();
        coats.forEach((owner, bits) -> c.putLong(owner.toString(), bits));
        tag.put("coats", c);
        return tag;
    }

    public static GlobalPos at(net.minecraft.world.level.Level level, BlockPos pos) { return GlobalPos.of(level.dimension(), pos.immutable()); }
}
