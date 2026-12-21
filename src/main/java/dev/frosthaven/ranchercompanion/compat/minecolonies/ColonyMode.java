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
 * Follow colony permissions (spec, Permission modes per hatchery; Owner decides how far access goes): the colony whose
 * land the hatchery stands on sorts players into tiers by rank (managers, Friend, everyone else); what each tier gets is
 * the hatchery owner's choice (AccessModes.tiers). The reference kept is the colony's id; the mode holds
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

    /** the reference kept for a colony: its id and its center, so a deleted colony's id reused by a new colony is not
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
    public int tier(MinecraftServer s, GlobalPos at, String ref, UUID player) { return tier(colony(s, at, ref), player); }

    /** a player's tier in one colony: 0 its managers (the owner, officers, any rank that manages the colony), 1 Friend,
     *  2 every other rank and anyone outside it */
    public static int tier(IColony c, UUID player) {
        if (c == null || player == null) return 2;
        var rank = c.getPermissions().getRank(player);
        if (rank == null) return 2;
        if (rank.isColonyManager() || rank.getId() == 0) return 0;
        return rank.getId() == IPermissions.FRIEND_RANK_ID ? 1 : 2;
    }

    /** a colony's land with colony protection on refuses a player whose rank may not place blocks there, as MineColonies'
     *  own block event check does (ranch/BuildRights; 0.13.3) */
    public static boolean refusesBuilding(net.minecraft.server.level.ServerPlayer p, BlockPos pos) {
        if (!com.minecolonies.api.IMinecoloniesAPI.getInstance().getConfig().getServer().enableColonyProtection.get()) return false;
        IColony c = IColonyManager.getInstance().getColonyByPosFromWorld(p.level(), pos);
        return c != null && c.isCoordInColony(p.level(), pos) && !c.getPermissions().hasPermission(p, com.minecolonies.api.colony.permissions.Action.PLACE_BLOCKS);
    }
}
