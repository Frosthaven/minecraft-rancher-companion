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
        if (!(p.level().getBlockEntity(e.pos()) instanceof HatcheryBlockEntity be) || !Access.owner(p, be.owner())) return;
        Grants g = Grants.get(p.server);
        GlobalPos here = Roster.at(p.level(), e.pos());
        UUID owner = p.getUUID();
        switch (e.op()) {
            case GrantEdit.ADD -> {
                var who = find(p.server, e.text().trim());
                if (who == null) { Ranch.say(p, "grants.unknown", e.text().trim()); return; }
                if (who.getId().equals(owner)) { Ranch.say(p, "grants.self"); return; }
                g.add(owner, who.getId(), who.getName(), here);
                Ranch.say(p, "grants.added", who.getName());
                sync(p.server, who.getId());
            }
            case GrantEdit.SCOPE -> { g.scope(owner, e.player(), e.value(), here); sync(p.server, e.player()); }
            case GrantEdit.GROUPS -> { g.groups(owner, e.player(), e.value()); sync(p.server, e.player()); }
            default -> { return; }
        }
        sync(p.server, owner);
    }

    /** a player by name: online, else the server's profile cache (anyone who has joined) */
    private static com.mojang.authlib.GameProfile find(MinecraftServer s, String name) {
        if (name.isEmpty()) return null;
        ServerPlayer on = s.getPlayerList().getPlayerByName(name);
        if (on != null) return on.getGameProfile();
        return s.getProfileCache() == null ? null : s.getProfileCache().get(name).orElse(null);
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

    static String name(MinecraftServer s, UUID id) {
        ServerPlayer on = s.getPlayerList().getPlayer(id);
        if (on != null) return on.getGameProfile().getName();
        return s.getProfileCache() == null ? "?" : s.getProfileCache().get(id).map(com.mojang.authlib.GameProfile::getName).orElse("?");
    }

    public static void onLogin(net.neoforged.neoforge.event.entity.player.PlayerEvent.PlayerLoggedInEvent ev) {
        if (ev.getEntity() instanceof ServerPlayer p) sync(p.server, p.getUUID());
    }
}
