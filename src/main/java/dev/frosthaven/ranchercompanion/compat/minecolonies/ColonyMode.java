package dev.frosthaven.ranchercompanion.compat.minecolonies;

import com.minecolonies.api.colony.IColony;
import com.minecolonies.api.colony.IColonyManager;
import com.minecolonies.api.colony.permissions.IPermissions;
import dev.frosthaven.ranchercompanion.ranch.Access;
import dev.frosthaven.ranchercompanion.ranch.AccessModes;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;

/**
 * Follow colony permissions (spec, Permission modes per hatchery; Part 2's rank mapping): the colony whose land the
 * hatchery stands on answers by rank. Its managers (the owner, officers, any custom rank that manages the colony) get
 * all four groups, Friend gets Care, every other rank nothing. The reference kept is the colony's id; the mode holds
 * while that colony exists and, where the hatchery's chunk is loaded, still claims it (MineColonies' claim lookup loads
 * chunks, so an unloaded spot keeps the mode).
 */
public final class ColonyMode implements AccessModes.Mode {
    @Override
    public String offer(ServerLevel level, BlockPos pos, UUID owner) {
        if (!level.isLoaded(pos)) return null;
        IColony c = IColonyManager.getInstance().getColonyByPosFromWorld(level, pos);
        return c == null ? null : ref(c);
    }

    /** the reference kept for a colony: its id and its centre, so a deleted colony's id reused by a new colony is not
     *  taken for it while the hatchery is unloaded (Part 2 review, finding 9) */
    public static String ref(IColony c) { return c.getID() + ":" + c.getCenter().asLong(); }

    static IColony colony(MinecraftServer s, GlobalPos at, String ref) {
        try {
            String[] parts = ref.split(":");
            IColony c = IColonyManager.getInstance().getColonyByDimension(Integer.parseInt(parts[0]), at.dimension());
            if (c != null && parts.length > 1 && c.getCenter().asLong() != Long.parseLong(parts[1])) return null;  /* another colony with that id */
            return c;
        } catch (RuntimeException ex) { return null; }
    }

    @Override
    public boolean holds(MinecraftServer s, GlobalPos at, UUID owner, String ref) {
        IColony c = colony(s, at, ref);
        if (c == null) return false;
        var level = s.getLevel(at.dimension());
        return level == null || !level.isLoaded(at.pos()) || c.isCoordInColony(level, at.pos());
    }

    @Override
    public boolean allows(MinecraftServer s, GlobalPos at, String ref, UUID player, Access.Group g) { return allows(colony(s, at, ref), player, g); }

    /** the mapping for one colony: managers all, Friend Care, the rest nothing */
    public static boolean allows(IColony c, UUID player, Access.Group g) {
        if (c == null || player == null) return false;
        var rank = c.getPermissions().getRank(player);
        if (rank == null) return false;
        if (rank.isColonyManager() || rank.getId() == 0) return true;
        return rank.getId() == IPermissions.FRIEND_RANK_ID && g == Access.Group.CARE;
    }
}
