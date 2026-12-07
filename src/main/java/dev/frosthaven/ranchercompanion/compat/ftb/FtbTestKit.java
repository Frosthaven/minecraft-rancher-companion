package dev.frosthaven.ranchercompanion.compat.ftb;

import dev.ftb.mods.ftbchunks.api.FTBChunksAPI;
import dev.ftb.mods.ftblibrary.icon.Color4I;
import dev.ftb.mods.ftblibrary.math.ChunkDimPos;
import dev.ftb.mods.ftbteams.api.FTBTeamsAPI;
import dev.ftb.mods.ftbteams.data.PartyTeam;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.ChunkPos;

/** GameTest helpers for Follow chunk permissions (FTB Chunks and Teams loaded; tests hold teams as Object) */
public final class FtbTestKit {
    private FtbTestKit() {}

    public static boolean on() {
        return net.neoforged.fml.ModList.get().isLoaded("ftbchunks") && FTBChunksAPI.api().isManagerLoaded() && FTBTeamsAPI.api().isManagerLoaded();
    }

    /** a player FTB Teams knows (a fake player: its connection sends nothing, where a mock player's refuses FTB's
     *  packets), with its own player team as at a login */
    public static ServerPlayer player(net.minecraft.server.level.ServerLevel l, String name) {
        var p = net.neoforged.neoforge.common.util.FakePlayerFactory.get(l, new com.mojang.authlib.GameProfile(java.util.UUID.randomUUID(), name));
        quiet(() -> ((dev.ftb.mods.ftbteams.data.TeamManagerImpl) FTBTeamsAPI.api().getManager()).playerLoggedIn(p, p.getUUID(), name));
        return p;
    }

    interface Step { void run() throws Exception; }

    /** FTB's own step; the packets it sends after its change fail on a fake player's connection (no channel): the
     *  change stands, the send is dropped (the test then checks FTB's state itself) */
    static void quiet(Step s) {
        try { s.run(); }
        catch (Exception | Error e) {
            if (!String.valueOf(e.getMessage()).contains("channel")) throw new IllegalStateException(e);
        }
    }

    /** a party of this owner's, with a member and an ally (through FTB Teams' own invite, join and ally) */
    public static String party(ServerPlayer owner, ServerPlayer member, ServerPlayer ally) {
        try {
            var m = FTBTeamsAPI.api().getManager();
            quiet(() -> m.createPartyTeam(owner, "Ranchers" + owner.getUUID().toString().substring(0, 4), "", Color4I.WHITE));
            var team = (PartyTeam) m.getTeamForPlayerID(owner.getUUID()).orElseThrow();
            quiet(() -> team.invite(owner, List.of(member.getGameProfile())));
            quiet(() -> team.join(member));
            quiet(() -> team.addAlly(owner.createCommandSourceStack(), List.of(ally.getGameProfile())));
            return team.getMembers().contains(member.getUUID()) ? null : "the member did not join: " + team.getMembers();
        } catch (RuntimeException e) { return e.toString(); }
    }

    /** the owner's team claims the chunk at this spot; null on success, else FTB Chunks' reason */
    public static String claim(ServerPlayer owner, BlockPos pos) {
        String[] out = {"no result"};
        /* a test team's claim allowance: FTB Chunks fills it at a login, which a fake player's connection cuts short */
        quiet(() -> {
            var team = FTBTeamsAPI.api().getManager().getTeamForPlayerID(owner.getUUID()).orElseThrow();
            var data = FTBChunksAPI.api().getManager().getOrCreateData(team);
            var f = data.getClass().getDeclaredField("maxClaimChunks");
            f.setAccessible(true);
            f.setInt(data, 64);
        });
        quiet(() -> { var r = FTBChunksAPI.api().claimAsPlayer(owner, owner.level().dimension(), new ChunkPos(pos), false); out[0] = r.isSuccess() ? null : r.getResultId(); });
        var c = FTBChunksAPI.api().getManager().getChunk(new ChunkDimPos(owner.level().dimension(), new ChunkPos(pos)));
        return c != null && c.getTeamData().isTeamMember(owner.getUUID()) ? null : out[0];
    }

    public static void unclaim(ServerPlayer owner, BlockPos pos) {
        var c = FTBChunksAPI.api().getManager().getChunk(new ChunkDimPos(owner.level().dimension(), new ChunkPos(pos)));
        if (c != null) quiet(() -> c.unclaim(owner.createCommandSourceStack(), false));
    }
}
