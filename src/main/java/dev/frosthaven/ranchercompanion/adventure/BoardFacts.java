package dev.frosthaven.ranchercompanion.adventure;

import dev.frosthaven.ranchercompanion.block.AdventureBoardBlockEntity;
import dev.frosthaven.ranchercompanion.net.AdventureFacts;
import dev.frosthaven.ranchercompanion.ranch.Ranch;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * The client's display facts for the board's key hints (AdventureFacts): guild membership and the nearby boards that
 * refuse the player. Each player is asked once a second, the boards within {@link #RANGE}, with BoardViews.may (every
 * permission mode, colony boards too), so grants, modes, links, ranks and teams need no hook of their own. Sent only on a
 * change, and at login.
 */
public final class BoardFacts {
    private BoardFacts() {}

    public static final double RANGE = 24;
    static final int EVERY = 20;
    private static final Map<UUID, AdventureFacts> SENT = new HashMap<>();

    /** the player's facts now */
    public static AdventureFacts of(ServerPlayer p) {
        List<BlockPos> refused = new ArrayList<>();
        for (AdventureBoardBlockEntity be : AdventureBoardBlockEntity.near(p.level(), p.position(), RANGE)) {
            BoardViews.Ctx x = BoardViews.ctx(p, be);
            if ((x.colony() != null || be.owner() != null) && !BoardViews.may(p, be, x)) refused.add(be.getBlockPos());  /* an unowned board is the first user's */
        }
        if (refused.size() > AdventureFacts.MAX_REFUSED) {  /* the codec's list cap (another player's boards could pass it): the nearest */
            refused.sort(java.util.Comparator.comparingDouble(b -> b.distToCenterSqr(p.position())));
            refused = new ArrayList<>(refused.subList(0, AdventureFacts.MAX_REFUSED));
        }
        refused.sort(null);
        return new AdventureFacts(Guild.member(p.server, p.getUUID()), refused);
    }

    /** the facts to send, or null when the player already has them */
    public static AdventureFacts next(ServerPlayer p) {
        AdventureFacts f = of(p);
        return f.equals(SENT.put(p.getUUID(), f)) ? null : f;
    }

    public static void send(ServerPlayer p) {
        if (!Ranch.takes(p, AdventureFacts.TYPE)) return;
        AdventureFacts f = next(p);
        if (f != null) PacketDistributor.sendToPlayer(p, f);
    }

    public static void serverTick(MinecraftServer s) {
        if (s.getTickCount() % EVERY != 0) return;
        for (ServerPlayer p : s.getPlayerList().getPlayers()) send(p);
    }

    /** at login a fresh copy (the client forgot it at logout) */
    public static void onLogin(net.neoforged.neoforge.event.entity.player.PlayerEvent.PlayerLoggedInEvent e) {
        if (e.getEntity() instanceof ServerPlayer p) { SENT.remove(p.getUUID()); send(p); }
    }

    public static void onLogout(net.neoforged.neoforge.event.entity.player.PlayerEvent.PlayerLoggedOutEvent e) { SENT.remove(e.getEntity().getUUID()); }
}
