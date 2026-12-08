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
 * ("rancher_companion_mail"): the letters (each kept once, items with it), who has had the Benefactor's welcome, and
 * where each player's mailboxes stand (for their flags and the "No mailbox yet" hint). A game without the mod's mail
 * (0.10.1) never opens this file, so a rollback leaves it as it is.
 */
public final class MailData extends SavedData {
    private final Map<UUID, Letter> letters = new LinkedHashMap<>();
    private final Set<UUID> welcomed = new HashSet<>();
    private final Map<UUID, Set<GlobalPos>> mailboxes = new HashMap<>();

    public static MailData get(MinecraftServer s) {
        return s.overworld().getDataStorage().computeIfAbsent(new Factory<>(MailData::new, MailData::load, null), "rancher_companion_mail");
    }

    public Letter get(UUID id) { return id == null ? null : letters.get(id); }

    public java.util.Collection<Letter> all() { return letters.values(); }

    void add(Letter l) { letters.put(l.id, l); setDirty(); }

    void forget(Letter l) { if (l.gone()) { letters.remove(l.id); setDirty(); } }

    public void changed() { setDirty(); }

    /** newest first */
    private static final Comparator<Letter> NEWEST = Comparator.comparingLong((Letter l) -> l.returned ? Math.max(l.arriveTick, l.sentTick) : l.delivered ? l.arriveTick : l.sentTick).reversed();

    /** the Inbox: delivered to the player, or returned to them; archived lore is not here (it stays in Quest) */
    public List<Letter> inbox(UUID p) {
        List<Letter> out = new ArrayList<>();
        for (Letter l : letters.values()) if (p.equals(l.box()) && !l.archived) out.add(l);
        out.sort(NEWEST);
        return out;
    }

    /** Sent: the player's own mail that has not come back, in flight or delivered */
    public List<Letter> sent(UUID p) {
        List<Letter> out = new ArrayList<>();
        for (Letter l : letters.values()) if (p.equals(l.from) && l.inSent()) out.add(l);
        out.sort(NEWEST);
        return out;
    }

    /** Quest: the player's lore mail, archived or not */
    public List<Letter> quest(UUID p) {
        List<Letter> out = new ArrayList<>();
        for (Letter l : letters.values()) if (l.isLore() && p.equals(l.to) && !l.inboxGone) out.add(l);
        out.sort(NEWEST);
        return out;
    }

    /** how much of the player's Inbox cap is taken: their Inbox and the mail in flight to them */
    public int held(UUID p) {
        int n = 0;
        for (Letter l : letters.values()) if (p.equals(l.box()) && !l.archived || p.equals(l.to) && l.inFlight()) n++;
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
        ListTag boxes = new ListTag();
        for (var e : mailboxes.entrySet()) for (GlobalPos p : e.getValue()) {
            CompoundTag c = new CompoundTag();
            c.putUUID("Owner", e.getKey());
            c.put("At", pos(p));
            boxes.add(c);
        }
        tag.put("Mailboxes", boxes);
        return tag;
    }

    public static MailData load(CompoundTag tag, HolderLookup.Provider reg) {
        MailData d = new MailData();
        for (Tag t : tag.getList("Letters", Tag.TAG_COMPOUND)) { Letter l = Letter.load((CompoundTag) t, reg); d.letters.put(l.id, l); }
        for (Tag t : tag.getList("Welcomed", Tag.TAG_INT_ARRAY)) d.welcomed.add(NbtUtils.loadUUID(t));
        for (Tag t : tag.getList("Mailboxes", Tag.TAG_COMPOUND)) {
            CompoundTag c = (CompoundTag) t;
            GlobalPos.CODEC.parse(NbtOps.INSTANCE, c.get("At")).result().ifPresent(p -> d.mailboxes.computeIfAbsent(c.getUUID("Owner"), k -> new HashSet<>()).add(p));
        }
        return d;
    }
}
