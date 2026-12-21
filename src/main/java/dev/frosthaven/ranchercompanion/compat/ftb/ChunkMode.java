package dev.frosthaven.ranchercompanion.compat.ftb;

import dev.ftb.mods.ftbchunks.api.ClaimedChunk;
import dev.ftb.mods.ftbchunks.api.FTBChunksAPI;
import dev.ftb.mods.ftblibrary.math.ChunkDimPos;
import dev.frosthaven.ranchercompanion.ranch.Access;
import dev.frosthaven.ranchercompanion.ranch.AccessModes;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import org.slf4j.LoggerFactory;

/**
 * Follow chunk permissions (spec, Permission modes per hatchery; Claude's mapping for Shane to confirm): offered while
 * the hatchery's chunk is claimed in FTB Chunks by a team its owner belongs to. Its tiers: members of that team, the
 * team's allies, everyone else; what each gets is the hatchery owner's choice (AccessModes.tiers). The reference kept is the team's id; the mode holds while the chunk is
 * still claimed by that team with the owner in it (FTB Chunks keeps claims in its own data: no chunk loads). Loaded only
 * with FTB Chunks; a FTB Chunks update that breaks it logs one line and the mode is not offered.
 */
public final class ChunkMode implements AccessModes.Mode {
    private ChunkMode() {}

    public static void init() {
        try {
            AccessModes.register(AccessModes.CHUNK, new ChunkMode());
            /* who may build in a claimed chunk (0.13.3, the named grave's text): FTB Chunks' own block-edit answer */
            dev.frosthaven.ranchercompanion.ranch.BuildRights.refuse((p, pos) -> {
                var api = FTBChunksAPI.api();
                return api != null && api.isManagerLoaded() && api.getManager().shouldPreventInteraction(p, net.minecraft.world.InteractionHand.MAIN_HAND, pos, dev.ftb.mods.ftbchunks.api.Protection.EDIT_BLOCK, null);
            });
            LoggerFactory.getLogger("rancher_companion/ftb").info("[permission modes] Follow chunk permissions on (FTB Chunks)");
        } catch (LinkageError | RuntimeException e) {
            LoggerFactory.getLogger("rancher_companion/ftb").warn("[permission modes] Follow chunk permissions off: this FTB Chunks does not fit ({})", e.toString());
        }
    }

    static ClaimedChunk claim(net.minecraft.resources.ResourceKey<net.minecraft.world.level.Level> dim, BlockPos pos) {
        try {
            var api = FTBChunksAPI.api();
            if (api == null || !api.isManagerLoaded()) return null;
            return api.getManager().getChunk(new ChunkDimPos(dim, new ChunkPos(pos)));
        } catch (LinkageError | RuntimeException e) { return null; }
    }

    @Override
    public String offer(ServerLevel level, BlockPos pos, UUID owner) {
        ClaimedChunk c = claim(level.dimension(), pos);
        return c != null && c.getTeamData().isTeamMember(owner) ? c.getTeamData().getTeam().getId().toString() : null;
    }

    @Override
    public boolean holds(MinecraftServer s, GlobalPos at, UUID owner, String ref) {
        ClaimedChunk c = claim(at.dimension(), at.pos());
        return c != null && c.getTeamData().getTeam().getId().toString().equals(ref) && c.getTeamData().isTeamMember(owner);
    }

    /** 0 members of the claim's team, 1 its allies, 2 everyone else */
    @Override
    public int tier(MinecraftServer s, GlobalPos at, String ref, UUID player) {
        ClaimedChunk c = claim(at.dimension(), at.pos());
        if (c == null || player == null) return 2;
        var team = c.getTeamData();
        return team.isTeamMember(player) ? 0 : team.isAlly(player) ? 1 : 2;
    }
}
