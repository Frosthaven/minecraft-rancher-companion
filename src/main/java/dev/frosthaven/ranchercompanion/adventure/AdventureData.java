package dev.frosthaven.ranchercompanion.adventure;

import dev.frosthaven.ranchercompanion.adventure.Route.Member;
import dev.frosthaven.ranchercompanion.adventure.Route.Quest;
import dev.frosthaven.ranchercompanion.adventure.Route.Timeline;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.saveddata.SavedData;

/**
 * Every adventure, in the world's save (spec, "Drekki Adventure Board": persistence), never in a board: a book per owner
 * and hatchery holds that day's taken quests, forced quests, and the parties away (their loot comes by mail: AdventureMail); plus the Drekki
 * Adventurers Guild's invites and members. A board is only a window onto its owner's book for its linked hatchery, so
 * breaking one changes nothing.
 */
public final class AdventureData extends SavedData {
    public static final String NAME = "rancher_companion_adventures";

    /** a party away: who sent it (the report letter goes to them), its quest, members as they left, start (overworld game
     *  time), the day time it left, its seed and the decided timeline, and the loot of each step (revealed with it) */
    public static final class Party {
        public final UUID id, sender;
        public final String senderName;
        public final Quest quest;
        public final List<Member> members;
        public long start;
        public final long startDay, seed;
        public final Timeline timeline;
        public final List<List<ItemStack>> loot;
        /** the board it was sent from (a colony board's active look), or null; a colony supply quest's reward, or null */
        public GlobalPos from;
        public ColonyBoards.Supply supply;

        public Party(UUID id, UUID sender, String senderName, Quest quest, List<Member> members, long start, long startDay, long seed, Timeline timeline, List<List<ItemStack>> loot) {
            this.id = id; this.sender = sender; this.senderName = senderName; this.quest = quest; this.members = members; this.start = start; this.startDay = startDay; this.seed = seed;
            this.timeline = timeline; this.loot = loot;
        }

        public long back() { return start + timeline.returnAt(); }
    }

    public static final class Book {
        public final UUID owner;
        public final GlobalPos hatchery;
        public long day = -1;
        public final Set<Integer> taken = new HashSet<>();
        public final List<Quest> forced = new ArrayList<>();
        public final List<Party> parties = new ArrayList<>();

        Book(UUID owner, GlobalPos hatchery) { this.owner = owner; this.hatchery = hatchery; }
    }

    private final Map<String, Book> books = new LinkedHashMap<>();
    private final Set<UUID> invited = new HashSet<>(), members = new HashSet<>();

    public static AdventureData get(MinecraftServer s) {
        return s.overworld().getDataStorage().computeIfAbsent(new Factory<>(AdventureData::new, AdventureData::load, null), NAME);
    }

    static String key(UUID owner, GlobalPos h) { return owner + "|" + h.dimension().location() + "|" + h.pos().asLong(); }

    /** the book of this owner and hatchery, made when there is none */
    public Book book(UUID owner, GlobalPos hatchery) {
        return books.computeIfAbsent(key(owner, hatchery), k -> { setDirty(); return new Book(owner, hatchery); });
    }

    /** the book, or null */
    public Book find(UUID owner, GlobalPos hatchery) { return hatchery == null ? null : books.get(key(owner, hatchery)); }

    public java.util.Collection<Book> books() { return books.values(); }

    /** a party sent from this board is away */
    public boolean anyFrom(GlobalPos board) {
        for (Book b : books.values()) for (Party p : b.parties) if (board.equals(p.from)) return true;
        return false;
    }

    public List<Book> of(UUID owner) { return books.values().stream().filter(b -> b.owner.equals(owner)).toList(); }

    // ---- the guild ----

    public boolean member(UUID p) { return members.contains(p); }

    public void setMember(UUID p, boolean on) { if (on ? members.add(p) : members.remove(p)) setDirty(); }

    public boolean invited(UUID p) { return invited.contains(p); }

    public void setInvited(UUID p) { if (invited.add(p)) setDirty(); }

    // ---- save ----

    static CompoundTag pos(GlobalPos g) { CompoundTag t = new CompoundTag(); t.putString("dim", g.dimension().location().toString()); t.putLong("pos", g.pos().asLong()); return t; }

    static GlobalPos pos(CompoundTag t) {
        return GlobalPos.of(ResourceKey.create(Registries.DIMENSION, ResourceLocation.parse(t.getString("dim"))), BlockPos.of(t.getLong("pos")));
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider reg) {
        ListTag bl = new ListTag();
        for (Book b : books.values()) {
            CompoundTag t = new CompoundTag();
            t.putUUID("owner", b.owner); t.put("hatchery", pos(b.hatchery)); t.putLong("day", b.day);
            t.putIntArray("taken", b.taken.stream().mapToInt(Integer::intValue).toArray());
            ListTag forced = new ListTag(); for (Quest q : b.forced) forced.add(AdventureNbt.quest(q)); t.put("forced", forced);
            ListTag parties = new ListTag();
            for (Party p : b.parties) {
                CompoundTag c = new CompoundTag();
                c.putUUID("id", p.id); c.putUUID("sender", p.sender); c.putString("senderName", p.senderName); c.put("quest", AdventureNbt.quest(p.quest));
                ListTag ms = new ListTag(); for (Member m : p.members) ms.add(AdventureNbt.member(m)); c.put("members", ms);
                c.putLong("start", p.start); c.putLong("startDay", p.startDay); c.putLong("seed", p.seed);
                c.put("timeline", AdventureNbt.timeline(p.timeline));
                ListTag loot = new ListTag(); for (List<ItemStack> l : p.loot) loot.add(AdventureNbt.items(l, reg)); c.put("loot", loot);
                if (p.from != null) c.put("from", pos(p.from));
                if (p.supply != null) c.put("supply", p.supply.save(reg));
                parties.add(c);
            }
            t.put("parties", parties);
            bl.add(t);
        }
        tag.put("books", bl);
        ListTag inv = new ListTag(), mem = new ListTag();
        for (UUID u : invited) inv.add(net.minecraft.nbt.NbtUtils.createUUID(u));
        for (UUID u : members) mem.add(net.minecraft.nbt.NbtUtils.createUUID(u));
        tag.put("invited", inv); tag.put("members", mem);
        return tag;
    }

    public static AdventureData load(CompoundTag tag, HolderLookup.Provider reg) {
        AdventureData d = new AdventureData();
        for (Tag x : tag.getList("books", Tag.TAG_COMPOUND)) {
            CompoundTag t = (CompoundTag) x;
            Book b = new Book(t.getUUID("owner"), pos(t.getCompound("hatchery")));
            b.day = t.getLong("day");
            for (int i : t.getIntArray("taken")) b.taken.add(i);
            for (Tag q : t.getList("forced", Tag.TAG_COMPOUND)) b.forced.add(AdventureNbt.quest((CompoundTag) q));
            for (Tag y : t.getList("parties", Tag.TAG_COMPOUND)) {
                CompoundTag c = (CompoundTag) y;
                List<Member> ms = new ArrayList<>();
                for (Tag m : c.getList("members", Tag.TAG_COMPOUND)) ms.add(AdventureNbt.member((CompoundTag) m));
                List<List<ItemStack>> loot = new ArrayList<>();
                for (Tag l : c.getList("loot", Tag.TAG_LIST)) loot.add(AdventureNbt.items((ListTag) l, reg));
                Party p = new Party(c.getUUID("id"), c.getUUID("sender"), c.getString("senderName"), AdventureNbt.quest(c.getCompound("quest")), List.copyOf(ms), c.getLong("start"),
                    c.getLong("startDay"), c.getLong("seed"), AdventureNbt.timeline(c.getCompound("timeline")), loot);
                if (c.contains("from")) p.from = pos(c.getCompound("from"));
                if (c.contains("supply")) p.supply = ColonyBoards.Supply.load(c.getCompound("supply"), reg);
                b.parties.add(p);
            }
            d.books.put(key(b.owner, b.hatchery), b);
        }
        for (Tag u : tag.getList("invited", Tag.TAG_INT_ARRAY)) d.invited.add(net.minecraft.nbt.NbtUtils.loadUUID(u));
        for (Tag u : tag.getList("members", Tag.TAG_INT_ARRAY)) d.members.add(net.minecraft.nbt.NbtUtils.loadUUID(u));
        return d;
    }
}
