package dev.frosthaven.ranchercompanion.mail;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.Tag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.saveddata.SavedData;

/**
 * Every player's mail, one list per player on the server (spec, Mail), in the overworld's saved data
 * ("rancher_companion_mail"): the letters (each kept once, items with it), who has had the Benefactor's welcome (and the
 * repopulation intro, with their releases counted since), and
 * where each player's mailboxes stand (for their flags and the "No mailbox yet" hint). A game without the mod's mail
 * (0.10.1) never opens this file, so a rollback leaves it as it is.
 */
public final class MailData extends SavedData {
    private final Map<UUID, Letter> letters = new LinkedHashMap<>();
    private final Set<UUID> welcomed = new HashSet<>();
    /** the repopulation effort (0.11.6, Repopulation): players who had the Benefactor's intro letter, each with the
     *  releases of their own drekki counted since */
    private final Map<UUID, Integer> repop = new HashMap<>();
    /** lifetime releases (0.11.6, for stats; `/drekki releases`): each player's releases of their own living drekki since
     *  0.11.6, intro or not, and the server's total; apart from the reward count above */
    private final Map<UUID, Integer> releasedEver = new HashMap<>();
    private long releasedTotal;
    private final Map<UUID, Set<GlobalPos>> mailboxes = new HashMap<>();
    /** index: the letters each player sends or receives (every per-player query reads only these) */
    private final Map<UUID, Set<UUID>> byPlayer = new HashMap<>();
    /** couriers on a trip: courier roster id -> the letter it carries (MailCourier.away) */
    private final Map<UUID, UUID> trips = new HashMap<>();
    /** letters the once-a-second tick looks at: in flight, or delivered player mail not opened yet */
    private final Set<UUID> watch = new java.util.LinkedHashSet<>();
    /** players who joined this world, by lower-case name (Mail.resolve: never a web request) */
    private final Map<String, UUID> names = new HashMap<>();
    private final Map<UUID, String> nameOf = new HashMap<>();
    /** when each mailbox was last opened (game time): a visit goes to the most recently used one of an absent recipient */
    private final Map<GlobalPos, Long> used = new HashMap<>();

    public static MailData get(MinecraftServer s) {
        return s.overworld().getDataStorage().computeIfAbsent(new Factory<>(MailData::new, MailData::load, null), "rancher_companion_mail");
    }

    public Letter get(UUID id) { return id == null ? null : letters.get(id); }

    public java.util.Collection<Letter> all() { return letters.values(); }

    void add(Letter l) { letters.put(l.id, l); index(l); setDirty(); }

    /** tests: a letter made by hand into the data, and out of it again (nothing of it saved) */
    public void addForTest(Letter l) { add(l); }
    public void forgetForTest(Letter l) { l.inboxGone = true; l.sentGone = true; forget(l); }

    private void index(Letter l) {
        if (l.from != null) byPlayer.computeIfAbsent(l.from, k -> new java.util.LinkedHashSet<>()).add(l.id);
        if (l.to != null) byPlayer.computeIfAbsent(l.to, k -> new java.util.LinkedHashSet<>()).add(l.id);
        if (l.trip != null && l.inFlight()) trips.put(l.trip, l.id);
        if (watched(l)) watch.add(l.id);
    }

    static boolean watched(Letter l) { return l.inFlight() || l.delivered && !l.returned && !l.opened && !l.isLore() && l.from != null; }

    /** a letter nothing shows any more leaves the file (both sides deleted it) */
    void forget(Letter l) {
        if (!l.gone()) return;
        letters.remove(l.id);
        for (UUID p : new UUID[]{l.from, l.to}) if (p != null) { Set<UUID> s = byPlayer.get(p); if (s != null) { s.remove(l.id); if (s.isEmpty()) byPlayer.remove(p); } }
        trips.values().remove(l.id);
        watch.remove(l.id);
        setDirty();
    }

    /** the letters of one player, from the index */
    private List<Letter> of(UUID p) {
        Set<UUID> ids = byPlayer.get(p);
        List<Letter> out = new ArrayList<>();
        if (ids != null) for (UUID id : ids) { Letter l = letters.get(id); if (l != null) out.add(l); }
        return out;
    }

    // ---- trips ----

    void startTrip(UUID courier, Letter l) { l.trip = courier; trips.put(courier, l.id); setDirty(); }

    /** the trip this letter carried ends (arrived, recalled): the courier's id, or null */
    UUID endTrip(Letter l) {
        UUID c = l.trip;
        l.trip = null;
        if (c != null) trips.remove(c, l.id);
        return c;
    }

    /** the courier's trip ends whatever its letter does (dismissed, called home): its letter still arrives on its timer */
    void endTrips(UUID courier) {
        UUID id = trips.remove(courier);
        Letter l = get(id);
        if (l != null && courier.equals(l.trip)) l.trip = null;
        setDirty();
    }

    public boolean onTrip(UUID courier) { return trips.containsKey(courier); }

    // ---- the tick's list ----

    /** the letters to look at this second; ones no longer pending leave the list */
    List<Letter> pending() {
        List<Letter> out = new ArrayList<>();
        for (var it = watch.iterator(); it.hasNext(); ) {
            Letter l = letters.get(it.next());
            if (l == null || !watched(l)) it.remove(); else out.add(l);
        }
        return out;
    }

    void watch(Letter l) { if (watched(l)) watch.add(l.id); }

    // ---- names ----

    /** a player who joined this world (login, or the server start's seed) */
    public void known(UUID id, String name) {
        if (id == null || name == null || name.isEmpty()) return;
        String old = nameOf.put(id, name);
        if (old != null && !old.equalsIgnoreCase(name)) names.remove(old.toLowerCase(java.util.Locale.ROOT), id);
        if (!id.equals(names.put(name.toLowerCase(java.util.Locale.ROOT), id))) setDirty();
    }

    /** a joined player's id by name, or null */
    public UUID idOf(String name) { return name == null ? null : names.get(name.toLowerCase(java.util.Locale.ROOT)); }

    public String nameOf(UUID id) { return nameOf.get(id); }

    /** every known player's name (the To field's suggestions, PlayerNames) */
    public java.util.Collection<String> names() { return java.util.Collections.unmodifiableCollection(nameOf.values()); }

    void used(GlobalPos at, long when) { used.put(at, when); }

    long usedAt(GlobalPos at) { return used.getOrDefault(at, 0L); }

    public void changed() { setDirty(); }

    /** newest first */
    private static final Comparator<Letter> NEWEST = Comparator.comparingLong((Letter l) -> l.returned ? Math.max(l.arriveTick, l.sentTick) : l.delivered ? l.arriveTick : l.sentTick).reversed();

    private static boolean inInbox(UUID p, Letter l) { return p.equals(l.box()) && !l.archived; }
    private static boolean inSent(UUID p, Letter l) { return p.equals(l.from) && l.inSent(); }
    private static boolean inQuest(UUID p, Letter l) { return l.isLore() && p.equals(l.to) && !l.inboxGone; }

    /** one of the player's three views (Inbox, Sent, Quest) shows this letter */
    public static boolean shows(UUID p, Letter l) { return p != null && l != null && (inInbox(p, l) || inSent(p, l) || inQuest(p, l)); }

    /** the Inbox: delivered to the player, or returned to them; archived lore is not here (it stays in Quest) */
    public List<Letter> inbox(UUID p) {
        List<Letter> out = new ArrayList<>();
        for (Letter l : of(p)) if (inInbox(p, l)) out.add(l);
        java.util.Collections.reverse(out);  /* newest first also among letters of one tick (the sort is stable) */
        out.sort(NEWEST);
        return out;
    }

    /** Sent: the player's own mail that has not come back, in flight or delivered */
    public List<Letter> sent(UUID p) {
        List<Letter> out = new ArrayList<>();
        for (Letter l : of(p)) if (inSent(p, l)) out.add(l);
        java.util.Collections.reverse(out);
        out.sort(NEWEST);
        return out;
    }

    /** Quest: the player's lore mail, archived or not */
    public List<Letter> quest(UUID p) {
        List<Letter> out = new ArrayList<>();
        for (Letter l : of(p)) if (inQuest(p, l)) out.add(l);
        java.util.Collections.reverse(out);
        out.sort(NEWEST);
        return out;
    }

    /** how much of the player's Inbox cap is taken: their Inbox and the mail in flight to them */
    public int held(UUID p) {
        int n = 0;
        for (Letter l : of(p)) if (p.equals(l.box()) && !l.archived || p.equals(l.to) && l.inFlight()) n++;
        return n;
    }

    /** letters from this sender to this recipient that the recipient has not opened yet (in flight too): the spam cap */
    public int unopenedFrom(UUID from, UUID to) {
        int n = 0;
        for (Letter l : of(to)) if (from.equals(l.from) && to.equals(l.to) && !l.returned && !l.opened && !l.inboxGone) n++;
        return n;
    }

    /** letters in the player's Inbox they have not opened */
    public int unread(UUID p) {
        int n = 0;
        for (Letter l : inbox(p)) if (!l.opened) n++;
        return n;
    }

    /** the first mailbox ever placed by this player: true once, then false (the Benefactor's welcome) */
    boolean welcome(UUID p) { if (!welcomed.add(p)) return false; setDirty(); return true; }

    public boolean welcomed(UUID p) { return welcomed.contains(p); }

    /** the player had the repopulation intro letter */
    public boolean repopStarted(UUID p) { return repop.containsKey(p); }

    /** the intro letter's moment: true once, then false */
    boolean startRepop(UUID p) { if (repop.putIfAbsent(p, 0) != null) return false; setDirty(); return true; }

    /** one more release counted for a player who had the intro: the new count (0: not counted, no intro yet) */
    int repopRelease(UUID p) {
        Integer n = repop.get(p);
        if (n == null) return 0;
        repop.put(p, n + 1);
        setDirty();
        return n + 1;
    }

    /** one more lifetime release of this owner's drekki, and of the server's total */
    void countRelease(UUID p) { releasedEver.merge(p, 1, Integer::sum); releasedTotal++; setDirty(); }

    public int releasedEver(UUID p) { return releasedEver.getOrDefault(p, 0); }

    public long releasedTotal() { return releasedTotal; }

    /** the players with the most lifetime releases, most first (ties by id, so the list is stable) */
    public List<Map.Entry<UUID, Integer>> releasedTop(int n) {
        return releasedEver.entrySet().stream()
            .sorted(Map.Entry.<UUID, Integer>comparingByValue().reversed().thenComparing(Map.Entry.comparingByKey()))
            .limit(n).toList();
    }

    /** releases counted since the intro letter (0 before it) */
    public int repopReleases(UUID p) { return repop.getOrDefault(p, 0); }

    /** spots whose chunk is loaded and holds no mailbox any more leave the lists (a block entity lifted away) */
    void dropStale(MinecraftServer s) {
        for (var it = mailboxes.entrySet().iterator(); it.hasNext(); ) {
            var en = it.next();
            boolean changed = en.getValue().removeIf(at -> {
                var level = s.getLevel(at.dimension());
                return level != null && level.isLoaded(at.pos()) && !(level.getBlockEntity(at.pos()) instanceof dev.frosthaven.ranchercompanion.block.MailboxBlockEntity);
            });
            if (en.getValue().isEmpty()) it.remove();
            if (changed) setDirty();
        }
    }

    public Set<GlobalPos> mailboxes(UUID p) { return mailboxes.getOrDefault(p, Set.of()); }

    void addMailbox(UUID p, GlobalPos at) { if (mailboxes.computeIfAbsent(p, k -> new HashSet<>()).add(at)) setDirty(); }

    void removeMailbox(UUID p, GlobalPos at) {
        Set<GlobalPos> s = mailboxes.get(p);
        if (s != null && s.remove(at)) { if (s.isEmpty()) mailboxes.remove(p); setDirty(); }
    }

    // ---- saving ----

    private static Tag pos(GlobalPos p) { return GlobalPos.CODEC.encodeStart(NbtOps.INSTANCE, p).result().orElse(new CompoundTag()); }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider reg) {
        ListTag ls = new ListTag();
        for (Letter l : letters.values()) ls.add(l.save(reg));
        tag.put("Letters", ls);
        ListTag w = new ListTag();
        for (UUID u : welcomed) w.add(NbtUtils.createUUID(u));
        tag.put("Welcomed", w);
        ListTag rp = new ListTag();
        for (var e : repop.entrySet()) { CompoundTag c = new CompoundTag(); c.putUUID("Id", e.getKey()); c.putInt("Released", e.getValue()); rp.add(c); }
        tag.put("Repop", rp);
        ListTag ever = new ListTag();
        for (var e : releasedEver.entrySet()) { CompoundTag c = new CompoundTag(); c.putUUID("Id", e.getKey()); c.putInt("Released", e.getValue()); ever.add(c); }
        tag.put("ReleasedEver", ever);
        tag.putLong("ReleasedTotal", releasedTotal);
        ListTag boxes = new ListTag();
        for (var e : mailboxes.entrySet()) for (GlobalPos p : e.getValue()) {
            CompoundTag c = new CompoundTag();
            c.putUUID("Owner", e.getKey());
            c.put("At", pos(p));
            boxes.add(c);
        }
        tag.put("Mailboxes", boxes);
        ListTag known = new ListTag();
        for (var e : nameOf.entrySet()) { CompoundTag c = new CompoundTag(); c.putUUID("Id", e.getKey()); c.putString("Name", e.getValue()); known.add(c); }
        tag.put("Names", known);
        return tag;
    }

    public static MailData load(CompoundTag tag, HolderLookup.Provider reg) {
        MailData d = new MailData();
        for (Tag t : tag.getList("Letters", Tag.TAG_COMPOUND)) { Letter l = Letter.load((CompoundTag) t, reg); d.letters.put(l.id, l); d.index(l); }
        for (Tag t : tag.getList("Names", Tag.TAG_COMPOUND)) { CompoundTag c = (CompoundTag) t; d.known(c.getUUID("Id"), c.getString("Name")); }
        for (Tag t : tag.getList("Welcomed", Tag.TAG_INT_ARRAY)) d.welcomed.add(NbtUtils.loadUUID(t));
        for (Tag t : tag.getList("Repop", Tag.TAG_COMPOUND)) { CompoundTag c = (CompoundTag) t; d.repop.put(c.getUUID("Id"), c.getInt("Released")); }
        for (Tag t : tag.getList("ReleasedEver", Tag.TAG_COMPOUND)) { CompoundTag c = (CompoundTag) t; d.releasedEver.put(c.getUUID("Id"), c.getInt("Released")); }
        d.releasedTotal = tag.getLong("ReleasedTotal");
        for (Tag t : tag.getList("Mailboxes", Tag.TAG_COMPOUND)) {
            CompoundTag c = (CompoundTag) t;
            GlobalPos.CODEC.parse(NbtOps.INSTANCE, c.get("At")).result().ifPresent(p -> d.mailboxes.computeIfAbsent(c.getUUID("Owner"), k -> new HashSet<>()).add(p));
        }
        return d;
    }
}
