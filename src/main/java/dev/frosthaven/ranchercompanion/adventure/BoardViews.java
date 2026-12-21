package dev.frosthaven.ranchercompanion.adventure;

import dev.frosthaven.ranchercompanion.adventure.AdventureData.Book;
import dev.frosthaven.ranchercompanion.adventure.AdventureData.Party;
import dev.frosthaven.ranchercompanion.adventure.Route.Event;
import dev.frosthaven.ranchercompanion.adventure.Route.Kind;
import dev.frosthaven.ranchercompanion.adventure.Route.Quest;
import dev.frosthaven.ranchercompanion.adventure.Route.Step;
import dev.frosthaven.ranchercompanion.adventure.Route.Timeline;
import dev.frosthaven.ranchercompanion.adventure.loot.QuestLoot;
import dev.frosthaven.ranchercompanion.block.AdventureBoardBlock;
import dev.frosthaven.ranchercompanion.block.AdventureBoardBlockEntity;
import dev.frosthaven.ranchercompanion.block.TroughLinks;
import dev.frosthaven.ranchercompanion.net.BoardNet.BoardAct;
import dev.frosthaven.ranchercompanion.net.BoardNet.BoardView;
import dev.frosthaven.ranchercompanion.ranch.Access;
import dev.frosthaven.ranchercompanion.ranch.GrantEdits;
import dev.frosthaven.ranchercompanion.ranch.Hatcheries;
import dev.frosthaven.ranchercompanion.ranch.Ranch;
import dev.frosthaven.ranchercompanion.ranch.Roster;
import dev.frosthaven.ranchercompanion.ranch.Sites;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;

/**
 * The server side of a board's window (spec, "Drekki Adventure Board"): who may open it (the Adventure right on its
 * hatchery; its owner always), the view (BoardData) and every action, each checked here on the server. Open windows are
 * refreshed when their book changes.
 */
public final class BoardViews {
    private BoardViews() {}

    /** reward preview size per quest */
    public static final int PREVIEW = 12;
    /** a player acts on a board within this many blocks */
    static final double REACH = 8;

    /** the client's receiver (set by the client side); tests read the last view a mock player got */
    public static Consumer<BoardView> onView = v -> {};
    public static final Map<UUID, BoardView> LAST = new ConcurrentHashMap<>();
    /** the board each player has open */
    static final Map<UUID, BlockPos> OPEN = new ConcurrentHashMap<>();

    /** a board as one player uses it: whose book (the board's owner; on a colony board the player's own), its hatchery,
     *  and the colony when it stands in a stable */
    public record Ctx(UUID owner, GlobalPos link, ColonyBoards.Colony colony) {}

    public static Ctx ctx(ServerPlayer p, AdventureBoardBlockEntity be) {
        ColonyBoards.Colony c = be.getLevel() instanceof ServerLevel l ? ColonyBoards.at(l, be.getBlockPos()) : null;
        if (c == null) return new Ctx(be.owner(), be.link(), null);
        return new Ctx(p.getUUID(), be.linkFor(p.getUUID(), c.hatchery()), c);
    }

    /** may this player use the board (open, send, recall): a colony board by the colony's hut access; else its owner, or
     *  the Adventure right on its hatchery */
    public static boolean may(ServerPlayer p, AdventureBoardBlockEntity be) { return may(p, be, ctx(p, be)); }

    static boolean may(ServerPlayer p, AdventureBoardBlockEntity be, Ctx x) {
        if (x.colony() != null) return ColonyBoards.hook.member(p, x.colony());
        if (be.owner() == null || Access.owner(p, be.owner())) return true;
        return be.link() != null && Access.may(p.server, p.getUUID(), be.owner(), be.link(), Access.Group.ADVENTURE);
    }

    public static void open(ServerPlayer p, AdventureBoardBlockEntity be) {
        Ctx x = ctx(p, be);
        if (x.colony() == null && be.owner() == null) { be.claim(p.getUUID()); x = ctx(p, be); }  /* an unowned board outside a stable is its first user's */
        if (!may(p, be, x)) {
            if (x.colony() != null) say(p, Component.translatable("message.rancher_companion.adventure.not_member", x.colony().name()));
            else Ranch.denied(p, be.owner(), Access.Group.ADVENTURE);
            return;
        }
        OPEN.put(p.getUUID(), be.getBlockPos());
        send(p, be, true);
    }

    static void send(ServerPlayer p, AdventureBoardBlockEntity be, boolean open) {
        BoardView v = new BoardView(be.getBlockPos(), open, of(p, be).save(p.registryAccess()));
        LAST.put(p.getUUID(), v);
        if (Ranch.takes(p, BoardView.TYPE)) net.neoforged.neoforge.network.PacketDistributor.sendToPlayer(p, v);
    }

    /** the view for this player */
    public static BoardData of(ServerPlayer p, AdventureBoardBlockEntity be) {
        MinecraftServer s = p.server;
        Ctx x = ctx(p, be);
        UUID owner = x.owner();
        var link = x.link();
        ServerLevel level = link == null ? null : s.getLevel(link.dimension());
        List<BoardData.Site> sites = new ArrayList<>();
        boolean isOwner = x.colony() != null || Access.owner(p, owner);
        if (x.colony() != null) sites.add(new BoardData.Site(x.colony().hatchery(), Sites.hatcheryName(s, x.colony().hatchery())));
        if (isOwner) for (Hatcheries.Site site : Hatcheries.get(s).all())
            if (owner.equals(site.owner) && (x.colony() == null || !site.pos.equals(x.colony().hatchery()))) sites.add(new BoardData.Site(site.pos, Sites.hatcheryName(s, site.pos)));
        List<BoardData.QuestView> quests = new ArrayList<>();
        List<BoardData.PartyView> parties = new ArrayList<>();
        List<BoardData.DrekkiView> drekki = new ArrayList<>();
        long now = Adventures.now(s);
        if (link != null && level != null) {
            Book book = AdventureData.get(s).book(owner, link);
            for (List<Quest> q : QuestGen.available(s, book)) quests.add(new BoardData.QuestView(q, name(q.get(0)), QuestLoot.preview(level, q.get(0), PREVIEW), null));
            if (x.colony() != null)
                for (QuestGen.Offer o : QuestGen.supplies(s, book, x.colony())) quests.add(new BoardData.QuestView(o.routes(), name(o.supply()), o.supply().items(), o.supply()));
            for (Party party : book.parties) parties.add(party(party, now));
            for (Roster.Entry e : Ranch.roster(s).at(link)) {
                if (!owner.equals(e.owner) || e.save.getInt("Stage") < 3) continue;
                String why = Adventures.ineligible(s, e, owner, link);
                if (why == null && !Access.may(p, e, Access.Group.ADVENTURE)) why = "adventure.no_right";
                drekki.add(new BoardData.DrekkiView(Adventures.member(s, e), why, look(s, e)));
            }
            /* the parties' members away: their looks for the party slots, dimmed in the picker as on a quest */
            java.util.Set<UUID> listed = new java.util.HashSet<>();
            for (BoardData.DrekkiView d : drekki) listed.add(d.member().id());
            for (Party party : book.parties) for (var m : party.members) {
                Roster.Entry e = Ranch.roster(s).get(m.id());
                if (e != null && listed.add(m.id())) drekki.add(new BoardData.DrekkiView(m, "adventure.already_away", look(s, e)));
            }
        }
        return new BoardData(owner, GrantEdits.name(s, owner), link, link == null ? Component.empty() : Sites.hatcheryName(s, link), sites, isOwner,
            Guild.member(s, p.getUUID()), may(p, be, x), link == null ? 0 : Adventures.status(s, owner, link), Roster.now(s), now, quests, parties, drekki,
            x.colony() == null ? "" : x.colony().name());
    }

    /** a drekki's look for the board's mini models: MailLook's keys with its own hat (no courier cap) */
    static net.minecraft.nbt.CompoundTag look(MinecraftServer s, Roster.Entry e) {
        net.minecraft.nbt.CompoundTag t = dev.frosthaven.ranchercompanion.mail.MailLook.of(s, e.save);
        t.putInt("Hat", e.save.getInt("Hat"));
        return t;
    }

    /** a supply quest's name: what it fetches */
    public static Component name(ColonyBoards.Supply sup) { return Component.translatable("adventure.rancher_companion.supply." + sup.group()); }

    public static Component name(Quest q) { return QuestGen.name(q.structure() != null ? q.structure() : q.biome(), q.structure() != null); }

    /** a party as the board shows it: only the steps whose time has come, each member's health and barding now */
    static BoardData.PartyView party(Party p, long now) {
        Timeline t = p.timeline;
        int shown = t.revealed(now - p.start), n = p.members.size();
        float[] health = new float[n];
        int[] dur = new int[n];
        boolean[] broke = new boolean[n], ko = new boolean[n];
        for (int i = 0; i < n; i++) { health[i] = p.members.get(i).health(); dur[i] = p.members.get(i).wears() ? p.members.get(i).durability() : 0; }
        List<Step> steps = t.steps().subList(0, shown);
        List<List<ItemStack>> loot = new ArrayList<>();
        for (int k = 0; k < shown; k++) {
            Step st = steps.get(k);
            for (int i = 0; i < n; i++) { health[i] -= st.damage()[i]; dur[i] -= st.wear()[i]; }
            for (Event e : st.events()) { if (e.kind() == Kind.KNOCKED_OUT) ko[e.member()] = true; if (e.kind() == Kind.BARDING_BROKE) broke[e.member()] = true; }
            List<ItemStack> found = new ArrayList<>();
            if (k < p.loot.size()) for (ItemStack it : p.loot.get(k)) found.add(it.copy());
            loot.add(found);
        }
        return new BoardData.PartyView(p.id, p.quest, p.supply != null ? name(p.supply) : name(p.quest), p.members, p.start, p.back(),
            new Timeline(List.copyOf(steps), false, t.returnAt(), health, dur, broke, ko), loot, p.supply);
    }

    /** every open window of this owner's boards, again */
    public static void refresh(MinecraftServer s, UUID owner) {
        for (var en : OPEN.entrySet()) {
            ServerPlayer p = s.getPlayerList().getPlayer(en.getKey());
            if (p == null) { OPEN.remove(en.getKey()); continue; }
            AdventureBoardBlockEntity be = board(p, en.getValue());
            if (be == null) { OPEN.remove(en.getKey()); continue; }
            if (owner.equals(be.owner()) || owner.equals(p.getUUID())) send(p, be, false);
        }
    }

    /** the board at a part's position near the player, or null */
    static AdventureBoardBlockEntity board(ServerPlayer p, BlockPos pos) {
        if (pos == null || p.distanceToSqr(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5) > REACH * REACH * 4) return null;
        return AdventureBoardBlock.entity(p.level(), pos, p.level().getBlockState(pos));
    }

    /** a BoardAct from a client (and the tests): every check on the server */
    public static void act(ServerPlayer p, BoardAct a) {
        AdventureBoardBlockEntity be = board(p, a.pos());
        if (a.action() == BoardAct.CLOSE) { OPEN.remove(p.getUUID()); return; }
        if (be == null) return;
        Ctx x = ctx(p, be);
        if (!may(p, be, x)) { Ranch.denied(p, be.owner(), Access.Group.ADVENTURE); return; }
        switch (a.action()) {
            case BoardAct.SEND -> {
                if (x.link() == null) { say(p, Component.translatable("message.rancher_companion.adventure.no_link")); break; }
                Component why = Adventures.send(p, x.owner(), x.link(), a.slot(), a.route(), a.ids(), x.colony(), be.at());
                say(p, why != null ? why : Component.translatable("message.rancher_companion.adventure.sent"));
            }
            case BoardAct.LINK -> {
                if (a.link() == null) break;
                if (x.colony() != null) {
                    if (!a.link().equals(x.colony().hatchery()) && !TroughLinks.valid(p.server, p.getUUID(), a.link())) break;
                    be.setLinkFor(p.getUUID(), a.link());
                } else {
                    if (!Access.owner(p, be.owner()) || !TroughLinks.valid(p.server, be.owner(), a.link())) break;
                    be.setLink(a.link());
                }
                say(p, Component.translatable("message.rancher_companion.adventure.linked", Sites.hatcheryName(p.server, a.link())));
            }
            case BoardAct.RECALL -> {
                if (x.link() == null || a.ids().isEmpty()) break;
                Book book = AdventureData.get(p.server).find(x.owner(), x.link());
                Party party = book == null ? null : book.parties.stream().filter(q -> q.id.equals(a.ids().get(0))).findFirst().orElse(null);
                if (party != null) { Returns.finish(p.server, book, party, Math.max(0, Adventures.now(p.server) - party.start)); say(p, Component.translatable("message.rancher_companion.adventure.recalled_party")); }
            }
            default -> {}
        }
        OPEN.put(p.getUUID(), be.getBlockPos());
        send(p, be, false);
    }

    static void say(ServerPlayer p, Component c) { p.displayClientMessage(c, true); }
}
