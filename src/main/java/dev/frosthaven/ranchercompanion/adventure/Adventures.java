package dev.frosthaven.ranchercompanion.adventure;

import dev.frosthaven.ranchercompanion.adventure.AdventureData.Book;
import dev.frosthaven.ranchercompanion.adventure.AdventureData.Party;
import dev.frosthaven.ranchercompanion.adventure.Route.Member;
import dev.frosthaven.ranchercompanion.adventure.Route.Quest;
import dev.frosthaven.ranchercompanion.adventure.Route.Timeline;
import dev.frosthaven.ranchercompanion.adventure.loot.QuestLoot;
import dev.frosthaven.ranchercompanion.entity.DrekkiEntity;
import dev.frosthaven.ranchercompanion.item.Barding;
import dev.frosthaven.ranchercompanion.item.BardingItem;
import dev.frosthaven.ranchercompanion.life.Life;
import dev.frosthaven.ranchercompanion.life.LifeTag;
import dev.frosthaven.ranchercompanion.life.Vitals;
import dev.frosthaven.ranchercompanion.ranch.Access;
import dev.frosthaven.ranchercompanion.ranch.Ranch;
import dev.frosthaven.ranchercompanion.ranch.Roster;
import dev.frosthaven.ranchercompanion.ranch.Roster.Entry;
import dev.frosthaven.ranchercompanion.ranch.Roster.Where;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.UUID;
import java.util.function.BiConsumer;
import net.minecraft.core.GlobalPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;

/**
 * Sending a party (spec, "Drekki Adventure Board"): the checks, the members taken off the world as records (a WORK
 * record with role {@link #ROLE}: no entity, so it neither ages nor loses mood, and a chunk's old copy is refused), the
 * timeline and loot decided at once from a seed. The return is in {@link Returns}.
 */
public final class Adventures {
    private Adventures() {}

    /** the roster role of a drekki away on a quest (Seats.title: "Adventuring") */
    public static final int ROLE = 7;

    /** called with (owner, hatchery) whenever a book changes: boards of that owner refresh their status and viewers */
    public static BiConsumer<MinecraftServer, UUID> onChanged = (s, o) -> {};

    public static boolean away(Entry e) { return e != null && e.where == Where.WORK && e.role == ROLE; }

    public static long now(MinecraftServer s) { return s.overworld().getGameTime(); }

    /** why a drekki cannot go from this hatchery on this owner's board, or null when it may (a translation key's end) */
    public static String ineligible(MinecraftServer s, Entry e, UUID owner, GlobalPos hatchery) {
        if (e == null || !e.owner.equals(owner)) return "adventure.not_yours";
        if (!e.livesAt(hatchery) || e.offWorld()) return away(e) ? "adventure.already_away" : "adventure.not_home";
        if (e.save.getInt("Stage") < 3) return "adventure.not_mature";
        Life l = life(e);
        if (l.ghost) return "adventure.ghost";
        long day = Roster.now(s);
        if (e.breeding(day)) return "adventure.breeding";
        if (e.restDays(day) > 0) return "adventure.resting";
        if (dev.frosthaven.ranchercompanion.ranch.Mentors.mentoring(s, e)) return "adventure.mentoring";
        return null;
    }

    public static Life life(Entry e) {
        DrekkiEntity d = Ranch.liveOf(e.id);
        if (d != null) return d.life;
        Life l = new Life();
        if (e.save.contains("Life")) LifeTag.load(l, e.save.getCompound("Life"));
        return l;
    }

    /** a drekki as a party takes it: from its live entity when there is one, else its record */
    public static Member member(MinecraftServer s, Entry e) {
        DrekkiEntity d = Ranch.liveOf(e.id);
        CompoundTag save = d != null ? Ranch.save(d) : e.save;
        Life l = life(e);
        int stage = save.getInt("Stage");
        float max = (float) Vitals.maxHealth(stage, l);
        float health = save.contains("Health") ? Math.min(max, save.getFloat("Health")) : max;
        Barding tier = null;
        int dur = 0, maxDur = 0;
        ItemStack b = save.contains("BardingItem") ? ItemStack.parseOptional(s.registryAccess(), save.getCompound("BardingItem")) : ItemStack.EMPTY;
        if (b.getItem() instanceof BardingItem bi) { tier = bi.tier; maxDur = b.getMaxDamage(); dur = maxDur > 0 ? maxDur - b.getDamageValue() : 0; }
        int[] ranks = l.ranks != null ? l.ranks.clone() : dev.frosthaven.ranchercompanion.life.Ranks.average();
        return new Member(e.id, Ranch.label(save).getString(), stage, health, max, ranks, List.copyOf(l.traits),
            save.getInt("Astral"), save.getInt("Astral2"), tier, dur, maxDur);
    }

    /** the answer to a send: null when it went, else the reason */
    public static Component send(ServerPlayer p, UUID owner, GlobalPos hatchery, int slot, int route, List<UUID> ids) { return send(p, owner, hatchery, slot, route, ids, null, null); }

    /** a send from a board (from: its place, for its active look) on one of the quest's routes (an index the quest does not
     *  have is refused); a colony board also offers its supply quests, whose reward is read again now and frozen */
    public static Component send(ServerPlayer p, UUID owner, GlobalPos hatchery, int slot, int route, List<UUID> ids, ColonyBoards.Colony colony, GlobalPos from) {
        MinecraftServer s = p.server;
        if (!Guild.member(s, p.getUUID())) return Component.translatable("message.rancher_companion.adventure.guild_only");
        if (!Access.may(s, p.getUUID(), owner, hatchery, Access.Group.ADVENTURE)) return denied(s, owner);
        if (ids.isEmpty() || ids.size() > Tuning.PARTY_MAX || new HashSet<>(ids).size() != ids.size())
            return Component.translatable("message.rancher_companion.adventure.party_size", Tuning.PARTY_MIN, Tuning.PARTY_MAX);
        AdventureData data = AdventureData.get(s);
        Book book = data.book(owner, hatchery);
        List<Quest> routes = QuestGen.slot(QuestGen.available(s, book), slot);
        ColonyBoards.Supply supply = null;
        if (routes == null && colony != null)
            for (QuestGen.Offer o : QuestGen.supplies(s, book, colony)) if (o.quest().slot() == slot) { routes = o.routes(); supply = o.supply(); }
        if (routes == null) return Component.translatable("message.rancher_companion.adventure.quest_gone");
        if (route < 0 || route >= routes.size()) return Component.translatable("message.rancher_companion.adventure.bad_route");
        Quest q = routes.get(route);
        Roster r = Ranch.roster(s);
        List<Entry> entries = new ArrayList<>();
        for (UUID id : ids) {
            Entry e = r.get(id);
            String why = ineligible(s, e, owner, hatchery);
            if (why != null) return Component.translatable("message.rancher_companion." + why, e == null ? "?" : Ranch.label(e.save));
            if (!Access.may(p, e, Access.Group.ADVENTURE)) return denied(s, owner);
            entries.add(e);
        }
        start(s, book, q, entries, p.getUUID(), p.getGameProfile().getName(), supply, from);
        return null;
    }

    private static Component denied(MinecraftServer s, UUID owner) {
        return Component.translatable("message.rancher_companion.access.denied", dev.frosthaven.ranchercompanion.ranch.GrantEdits.name(s, owner),
            Component.translatable("screen.rancher_companion.access.adventure"));
    }

    /** the party leaves now (the checks are done; tests call it directly) */
    public static Party start(MinecraftServer s, Book book, Quest q, List<Entry> entries, UUID sender, String senderName) {
        return start(s, book, q, entries, sender, senderName, null, null);
    }

    public static Party start(MinecraftServer s, Book book, Quest q, List<Entry> entries, UUID sender, String senderName, ColonyBoards.Supply supply, GlobalPos from) {
        Roster r = Ranch.roster(s);
        List<Member> members = new ArrayList<>();
        for (Entry e : entries) members.add(member(s, e));
        long seed = new java.util.Random().nextLong(), day = Roster.now(s), now = now(s);
        Timeline t = Sim.run(q, members, seed, day);
        ServerLevel level = s.getLevel(book.hatchery.dimension());
        if (level == null) level = s.overworld();
        List<List<ItemStack>> loot = QuestLoot.roll(level, Vec3.atCenterOf(book.hatchery.pos()), q, t, seed, supply == null ? null : supply.items());
        for (Entry e : entries) {
            DrekkiEntity d = Ranch.liveOf(e.id);
            if (d != null) {
                if (d.isPassenger()) d.stopRiding();
                r.snapshot(e, Ranch.save(d));
                Ranch.poof((ServerLevel) d.level(), d.getX(), d.getY(), d.getZ());
                d.discard();
            }
            r.move(e, Where.WORK, null);
            e.role = ROLE; e.post = book.hatchery; e.hiredAt = day;
            r.setDirty();
        }
        Party party = new Party(UUID.randomUUID(), sender, senderName, q, List.copyOf(members), now, day, seed, t, loot);
        party.supply = supply;
        party.from = from;
        book.parties.add(party);
        if (q.slot() >= QuestGen.FORCED) book.forced.removeIf(f -> f.slot() == q.slot());
        else book.taken.add(q.slot());
        AdventureData.get(s).setDirty();
        onChanged.accept(s, book.owner);
        return party;
    }

    /** the party a drekki is away with, or null */
    public static Party partyOf(MinecraftServer s, UUID drekki) {
        for (Book b : AdventureData.get(s).books()) for (Party p : b.parties) for (Member m : p.members) if (m.id().equals(drekki)) return p;
        return null;
    }

    public static Book bookOf(MinecraftServer s, Party party) {
        for (Book b : AdventureData.get(s).books()) if (b.parties.contains(party)) return b;
        return null;
    }

    /** the board's state for its owner and hatchery: 1 a party away, 0 idle */
    public static int status(MinecraftServer s, UUID owner, GlobalPos hatchery) {
        Book b = AdventureData.get(s).find(owner, hatchery);
        return b != null && !b.parties.isEmpty() ? 1 : 0;
    }
}
