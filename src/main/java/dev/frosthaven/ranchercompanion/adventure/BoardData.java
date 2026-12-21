package dev.frosthaven.ranchercompanion.adventure;

import dev.frosthaven.ranchercompanion.adventure.Route.Member;
import dev.frosthaven.ranchercompanion.adventure.Route.Quest;
import dev.frosthaven.ranchercompanion.adventure.Route.Timeline;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;

/**
 * What a board's window shows (spec, "Drekki Adventure Board": the synced view), as plain records, and their NBT form for
 * the BoardView packet. Built on the server (BoardViews), read on the client. The quests carry their routes and rewards;
 * the risk preview is the client's own Risk.of(quest, chosen members, dayTime), the same function the tests use. A party
 * away shows only its revealed steps (Timeline.steps up to now) and each member's health and barding now.
 */
public record BoardData(UUID owner, String ownerName, GlobalPos hatchery, Component hatcheryName, List<Site> hatcheries, boolean mayLink,
                        boolean member, boolean may, int status, long dayTime, long gameTime, List<QuestView> quests, List<PartyView> parties,
                        List<DrekkiView> drekki, String colony) {

    /** a colony board (its colony's name), else "" */
    public boolean colonyBoard() { return !colony.isEmpty(); }

    /** a hatchery the link can move to (the owner's own) */
    public record Site(GlobalPos pos, Component name) {}

    /** a quest offered: its routes (by route index, the same destination), its shown name and the reward preview; a colony
     *  supply quest's supply (its colony, what it is for, its fixed reward, which is also the preview), else null */
    public record QuestView(List<Quest> routes, Component name, List<ItemStack> reward, ColonyBoards.Supply supply) {
        /** the first route: what every route shares (slot, place, tier, destination) */
        public Quest quest() { return routes.get(0); }

        /** a route by index, the first for one it does not have */
        public Quest route(int i) { return i >= 0 && i < routes.size() ? routes.get(i) : routes.get(0); }
    }

    /**
     * A party away: its quest and name, the members as they left, the start and return (overworld game time), the steps
     * revealed so far as a timeline (health, durability, broke, knocked out: each member now; success false until it is
     * back), and the finds of each of those steps (a preview of what the report letter will carry). Its quest is the
     * chosen route.
     */
    public record PartyView(UUID id, Quest quest, Component name, List<Member> members, long start, long back, Timeline revealed, List<List<ItemStack>> found,
                            ColonyBoards.Supply supply) {
        public long left(long gameTime) { return Math.max(0, back - gameTime); }

        /** every find so far, in step order */
        public List<ItemStack> loot() { List<ItemStack> l = new ArrayList<>(); for (List<ItemStack> f : found) l.addAll(f); return l; }

        /** the finds of one revealed step (none for a step not revealed) */
        public List<ItemStack> found(int step) { return step >= 0 && step < found.size() ? found.get(step) : List.of(); }
    }

    /** a drekki of the hatchery: as a party would take it, why it cannot go (a message key's end) or null, and its look
     *  (MailLook's keys, its own hat: the board's mini models; empty from an older server) */
    public record DrekkiView(Member member, String ineligible, CompoundTag look) {
        public boolean eligible() { return ineligible == null; }
    }

    // ---- NBT ----

    static String json(Component c, HolderLookup.Provider reg) { return Component.Serializer.toJson(c, reg); }

    static Component text(String s, HolderLookup.Provider reg) { Component c = Component.Serializer.fromJson(s, reg); return c != null ? c : Component.empty(); }

    public CompoundTag save(HolderLookup.Provider reg) {
        CompoundTag t = new CompoundTag();
        t.putUUID("owner", owner); t.putString("ownerName", ownerName);
        if (hatchery != null) t.put("hatchery", AdventureData.pos(hatchery));
        t.putString("hatcheryName", json(hatcheryName, reg));
        ListTag sites = new ListTag();
        for (Site s : hatcheries) { CompoundTag c = AdventureData.pos(s.pos); c.putString("name", json(s.name, reg)); sites.add(c); }
        t.put("sites", sites);
        t.putBoolean("mayLink", mayLink); t.putBoolean("member", member); t.putBoolean("may", may); t.putInt("status", status);
        t.putLong("dayTime", dayTime); t.putLong("gameTime", gameTime);
        ListTag qs = new ListTag();
        for (QuestView q : quests) {
            CompoundTag c = new CompoundTag();
            ListTag rs = new ListTag(); for (Quest r : q.routes) rs.add(AdventureNbt.quest(r)); c.put("routes", rs);
            c.putString("name", json(q.name, reg)); c.put("reward", AdventureNbt.items(q.reward, reg));
            if (q.supply != null) c.put("supply", q.supply.save(reg));
            qs.add(c);
        }
        t.put("quests", qs);
        ListTag ps = new ListTag();
        for (PartyView p : parties) {
            CompoundTag c = new CompoundTag();
            c.putUUID("id", p.id); c.put("quest", AdventureNbt.quest(p.quest)); c.putString("name", json(p.name, reg));
            ListTag ms = new ListTag(); for (Member m : p.members) ms.add(AdventureNbt.member(m)); c.put("members", ms);
            c.putLong("start", p.start); c.putLong("back", p.back); c.put("revealed", AdventureNbt.timeline(p.revealed));
            ListTag found = new ListTag(); for (List<ItemStack> f : p.found) found.add(AdventureNbt.items(f, reg)); c.put("found", found);
            if (p.supply != null) c.put("supply", p.supply.save(reg));
            ps.add(c);
        }
        t.put("parties", ps);
        ListTag ds = new ListTag();
        for (DrekkiView d : drekki) {
            CompoundTag c = AdventureNbt.member(d.member);
            if (d.ineligible != null) c.putString("why", d.ineligible);
            if (d.look != null && !d.look.isEmpty()) c.put("look", d.look);
            ds.add(c);
        }
        t.put("drekki", ds);
        t.putString("colony", colony);
        return t;
    }

    public static BoardData load(CompoundTag t, HolderLookup.Provider reg) {
        List<Site> sites = new ArrayList<>();
        for (Tag x : t.getList("sites", Tag.TAG_COMPOUND)) sites.add(new Site(AdventureData.pos((CompoundTag) x), text(((CompoundTag) x).getString("name"), reg)));
        List<QuestView> qs = new ArrayList<>();
        for (Tag x : t.getList("quests", Tag.TAG_COMPOUND)) {
            CompoundTag c = (CompoundTag) x;
            List<Quest> rs = new ArrayList<>();
            for (Tag r : c.getList("routes", Tag.TAG_COMPOUND)) rs.add(AdventureNbt.quest((CompoundTag) r));
            if (rs.isEmpty()) continue;
            qs.add(new QuestView(List.copyOf(rs), text(c.getString("name"), reg), AdventureNbt.items(c.getList("reward", Tag.TAG_COMPOUND), reg), supply(c, reg)));
        }
        List<PartyView> ps = new ArrayList<>();
        for (Tag x : t.getList("parties", Tag.TAG_COMPOUND)) {
            CompoundTag c = (CompoundTag) x;
            List<Member> ms = new ArrayList<>();
            for (Tag m : c.getList("members", Tag.TAG_COMPOUND)) ms.add(AdventureNbt.member((CompoundTag) m));
            ps.add(new PartyView(c.getUUID("id"), AdventureNbt.quest(c.getCompound("quest")), text(c.getString("name"), reg), List.copyOf(ms), c.getLong("start"),
                c.getLong("back"), AdventureNbt.timeline(c.getCompound("revealed")), found(c.getList("found", Tag.TAG_LIST), reg), supply(c, reg)));
        }
        List<DrekkiView> ds = new ArrayList<>();
        for (Tag x : t.getList("drekki", Tag.TAG_COMPOUND)) {
            CompoundTag c = (CompoundTag) x;
            ds.add(new DrekkiView(AdventureNbt.member(c), c.contains("why") ? c.getString("why") : null, c.getCompound("look")));
        }
        return new BoardData(t.getUUID("owner"), t.getString("ownerName"), t.contains("hatchery") ? AdventureData.pos(t.getCompound("hatchery")) : null,
            text(t.getString("hatcheryName"), reg), List.copyOf(sites), t.getBoolean("mayLink"), t.getBoolean("member"), t.getBoolean("may"), t.getInt("status"),
            t.getLong("dayTime"), t.getLong("gameTime"), List.copyOf(qs), List.copyOf(ps), List.copyOf(ds), t.getString("colony"));
    }

    static List<List<ItemStack>> found(ListTag t, HolderLookup.Provider reg) {
        List<List<ItemStack>> out = new ArrayList<>();
        for (Tag f : t) out.add(AdventureNbt.items((ListTag) f, reg));
        return out;
    }

    static ColonyBoards.Supply supply(CompoundTag c, HolderLookup.Provider reg) { return c.contains("supply") ? ColonyBoards.Supply.load(c.getCompound("supply"), reg) : null; }
}
