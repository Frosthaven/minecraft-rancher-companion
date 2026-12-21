package dev.frosthaven.ranchercompanion.ranch;

import dev.frosthaven.ranchercompanion.block.HatcheryBlockEntity;
import dev.frosthaven.ranchercompanion.block.HatcheryMenu;
import dev.frosthaven.ranchercompanion.net.GrantEdit;
import dev.frosthaven.ranchercompanion.net.GrantSync;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import net.minecraft.core.GlobalPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * The server's side of the permissions window (spec, Permissions: Part 1): the owner's edits, made from their own
 * hatchery's open screen (editing permissions is owner only), and the GrantSync to both players after each change.
 */
public final class GrantEdits {
    private GrantEdits() {}

    public static void apply(ServerPlayer p, GrantEdit e) {
        if (!(p.containerMenu instanceof HatcheryMenu m) || !m.pos.equals(e.pos())) return;
        if (!(p.level().getBlockEntity(e.pos()) instanceof HatcheryBlockEntity be)) return;
        Grants g = Grants.get(p.server);
        GlobalPos here = Roster.at(p.level(), e.pos());
        boolean owner_ = be.owner() == null || Access.owner(p, be.owner());
        /* the hatchery's owner edits everything; a member (drekki of their own filed here) only their own list */
        if (!owner_ && (e.op() == GrantEdit.MODE || e.op() == GrantEdit.TIER || !member(p, here))) return;
        UUID owner = p.getUUID();
        switch (e.op()) {
            case GrantEdit.ADD -> { add(p, e.text().trim(), here); return; }
            case GrantEdit.SCOPE -> { g.scope(owner, e.player(), e.value(), here); sync(p.server, e.player()); }
            case GrantEdit.GROUPS -> { g.groups(owner, e.player(), e.value()); sync(p.server, e.player()); }
            case GrantEdit.MODE -> {
                if (!AccessModes.set(p.serverLevel(), e.pos(), owner, e.value())) Ranch.say(p, "access.mode_unavailable");
                modes(p, be, dev.frosthaven.ranchercompanion.net.HatcheryView.of(p, be).rows());
                Keep.recheck(p.server);
                return;
            }
            case GrantEdit.TIER -> {
                AccessModes.setTier(p.server, here, e.value() >> 8, e.value() & 255);
                modes(p, be, dev.frosthaven.ranchercompanion.net.HatcheryView.of(p, be).rows());
                Keep.recheck(p.server);
                return;
            }
            default -> { return; }
        }
        sync(p.server, owner);
        Keep.recheck(p.server);  /* a holder whose Take out this edit ended: the drekki goes home */
    }

    /** the last Add player per owner (game time): one lookup a second at most */
    private static final java.util.Map<UUID, Long> LAST_ADD = new java.util.HashMap<>();

    /** Add player (Part 1 review): a player online at once; else the profile cache asked off the server thread (its
     *  lookup can go to Mojang and block), and the answer taken only for a player who has joined this world (their
     *  playerdata file exists), back on the server thread */
    static void add(ServerPlayer p, String name, GlobalPos here) {
        if (name.isEmpty() || name.length() > 16) { Ranch.say(p, "grants.unknown", name); return; }
        long now = p.server.getTickCount();
        Long last = LAST_ADD.get(p.getUUID());
        if (last != null && now - last < 20 && now >= last) return;
        LAST_ADD.put(p.getUUID(), now);
        ServerPlayer on = p.server.getPlayerList().getPlayerByName(name);
        if (on != null) { added(p, on.getGameProfile(), here); return; }
        var cache = p.server.getProfileCache();
        if (cache == null) { Ranch.say(p, "grants.unknown", name); return; }
        cache.getAsync(name).thenAccept(found -> p.server.execute(() -> {
            var who = found.filter(prof -> joined(p.server, prof.getId())).orElse(null);
            if (who == null) Ranch.say(p, "grants.unknown", name); else added(p, who, here);
        }));
    }

    /** this player has played in this world */
    public static boolean joined(MinecraftServer s, UUID id) {
        return java.nio.file.Files.exists(s.getWorldPath(net.minecraft.world.level.storage.LevelResource.PLAYER_DATA_DIR).resolve(id + ".dat"));
    }

    private static void added(ServerPlayer p, com.mojang.authlib.GameProfile who, GlobalPos here) {
        if (p.hasDisconnected()) return;
        if (who.getId().equals(p.getUUID())) { Ranch.say(p, "grants.self"); return; }
        Grants.get(p.server).add(p.getUUID(), who.getId(), who.getName(), here);
        Ranch.say(p, "grants.added", who.getName());
        sync(p.server, who.getId());
        sync(p.server, p.getUUID());
    }

    /** a member of this hatchery: drekki of their own live here or are based here (a shared stable's other players) */
    public static boolean member(ServerPlayer p, GlobalPos here) {
        for (Roster.Entry e : Ranch.roster(p.server).of(p.getUUID())) if (here.equals(e.home) || here.equals(e.base)) return true;
        return false;
    }

    /** the hatchery's permission mode to a viewer of its screen whose game takes it */
    public static void modes(ServerPlayer p, HatcheryBlockEntity be, java.util.List<dev.frosthaven.ranchercompanion.net.HatcheryView.Row> shown) {
        dev.frosthaven.ranchercompanion.net.PupDiets.send(p, be.getBlockPos(), shown);  /* the roster's pup diet marks go with every view */
        dev.frosthaven.ranchercompanion.net.RowRanks.send(p, be.getBlockPos(), shown);  /* and its stat ranks */
        GlobalPos place = Roster.at(p.level(), be.getBlockPos());
        if (p.containerMenu instanceof dev.frosthaven.ranchercompanion.block.HatcheryMenu hm && hm.pos.equals(be.getBlockPos()))
            place = hm.viewingNone ? null : hm.viewing != null ? hm.viewing : place;
        Mentors.sendPanel(p, be.getBlockPos(), place);  /* and the mentor panel at a Drekki Stable (its rancher) */
        dev.frosthaven.ranchercompanion.net.AdventureNotes.send(p, be.getBlockPos(), shown);  /* and the parties of adventuring rows */
        if (!Ranch.takes(p, dev.frosthaven.ranchercompanion.net.HatcheryModes.TYPE)) return;
        GlobalPos at = Roster.at(p.level(), be.getBlockPos());
        int mode = AccessModes.mode(p.server, at);
        boolean owner = be.owner() == null || Access.owner(p, be.owner());
        int offered = owner ? AccessModes.offered(p.serverLevel(), be.getBlockPos(), be.owner() != null ? be.owner() : p.getUUID()) | 1 << mode : 1 << mode;
        PacketDistributor.sendToPlayer(p, new dev.frosthaven.ranchercompanion.net.HatcheryModes(be.getBlockPos(), mode, AccessModes.fixed(p.server, at), offered,
            be.owner() == null ? Access.Group.ALL_BITS : Access.groups(p, be.owner(), at), AccessModes.tiers(Hatcheries.get(p.server).get(at), mode),
            !owner && member(p, at), extras(p, shown)));
    }

    /** each shown row's note, owner flag and the viewer's groups on its drekki */
    static java.util.List<dev.frosthaven.ranchercompanion.net.HatcheryModes.Extra> extras(ServerPlayer p, java.util.List<dev.frosthaven.ranchercompanion.net.HatcheryView.Row> shown) {
        java.util.List<dev.frosthaven.ranchercompanion.net.HatcheryModes.Extra> out = new java.util.ArrayList<>();
        Roster r = Ranch.roster(p.server);
        for (var row : shown) {
            if (out.size() == dev.frosthaven.ranchercompanion.net.HatcheryModes.MAX_EXTRAS) break;  /* the codec's list cap: past it the encode throws */
            Roster.Entry e = r.get(row.id());
            if (e == null) continue;
            boolean away = e.holder != null && !p.getUUID().equals(e.holder) && (e.where == Roster.Where.OUT || e.where == Roster.Where.CARRIED);
            int flags = (away ? dev.frosthaven.ranchercompanion.net.HatcheryModes.Extra.AWAY : 0) | (e.lent ? dev.frosthaven.ranchercompanion.net.HatcheryModes.Extra.LENT : 0)
                | (e.lent && Keep.mayEndLoan(p, e) ? dev.frosthaven.ranchercompanion.net.HatcheryModes.Extra.LENDER : 0)
                | Hidden.flags(e)
                | (dev.frosthaven.ranchercompanion.adventure.Adventures.away(e) ? dev.frosthaven.ranchercompanion.net.HatcheryModes.Extra.ADVENTURING
                    : e.where == Roster.Where.WORK ? dev.frosthaven.ranchercompanion.net.HatcheryModes.Extra.JOB : 0);
            out.add(new dev.frosthaven.ranchercompanion.net.HatcheryModes.Extra(row.id(), row.note(), row.mine(), groupsOn(p, e), flags));
        }
        return out;
    }

    /** the viewer's groups on one drekki (Access.Group bits; its owner all of them) */
    public static int groupsOn(ServerPlayer p, Roster.Entry e) {
        if (Access.owner(p, e.owner)) return Access.Group.ALL_BITS;
        int bits = 0;
        for (Access.Group g : Access.Group.values()) if (Access.may(p, e, g)) bits |= g.bit;
        return bits;
    }

    /** the owner opens their hatchery: players left with nothing ticked leave the list */
    public static void prune(ServerPlayer owner) {
        if (Grants.get(owner.server).prune(owner.getUUID())) sync(owner.server, owner.getUUID());
    }

    /** this player's grants, both ways, to their game when online and it takes the packet */
    public static void sync(MinecraftServer s, UUID player) {
        ServerPlayer p = player == null ? null : s.getPlayerList().getPlayer(player);
        if (p == null || !Ranch.takes(p, GrantSync.TYPE)) return;
        Grants g = Grants.get(s);
        List<Grant> given = new ArrayList<>(), held = new ArrayList<>();
        for (Grant gr : g.given(player)) given.add(copy(s, gr, gr.who, gr.name));
        for (var en : g.held(player).entrySet()) held.add(copy(s, en.getValue(), en.getKey(), name(s, en.getKey())));
        PacketDistributor.sendToPlayer(p, new GrantSync(given, held));
    }

    /** a row as sent: who is the other player; a This scope carries its hatchery's name */
    private static Grant copy(MinecraftServer s, Grant gr, UUID who, String name) {
        Grant out = new Grant(who, name, gr.scope, gr.hatchery, gr.groups);
        if (gr.hatchery != null) out.hatcheryName = Sites.hatcheryName(s, gr.hatchery);
        return out;
    }

    public static String name(MinecraftServer s, UUID id) {
        ServerPlayer on = s.getPlayerList().getPlayer(id);
        if (on != null) return on.getGameProfile().getName();
        return s.getProfileCache() == null ? "?" : s.getProfileCache().get(id).map(com.mojang.authlib.GameProfile::getName).orElse("?");
    }

    public static void onLogin(net.neoforged.neoforge.event.entity.player.PlayerEvent.PlayerLoggedInEvent ev) {
        if (ev.getEntity() instanceof ServerPlayer p) sync(p.server, p.getUUID());
    }
}
