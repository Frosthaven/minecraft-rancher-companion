package dev.frosthaven.ranchercompanion.compat.minecolonies.stable;

import com.minecolonies.api.colony.IColony;
import dev.frosthaven.ranchercompanion.ranch.AccessModes;
import dev.frosthaven.ranchercompanion.ranch.Hatcheries;
import dev.frosthaven.ranchercompanion.ranch.Ranch;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

/**
 * The Drekki Stable tab's permissions (spec, Owner decides how far access goes): the tiers its hatchery gives (sent with
 * the tab's view, shown as the read-only grid) and its Permissions button, which opens the stable's hatchery screen (the
 * client then opens the permissions window: the owner's tier editor, or a member's own list).
 */
public final class StablePerms {
    private StablePerms() {}

    /** the tiers at the stable's hatchery, after the tab's other data */
    static void write(MinecraftServer s, StableBuilding b, RegistryFriendlyByteBuf buf) { buf.writeVarIntArray(tiers(s, b)); }

    /** what each colony tier gets at the stable's hatchery now */
    static int[] tiers(MinecraftServer s, StableBuilding b) {
        GlobalPos at = b.hatcheryAt();
        Hatcheries.Site site = s == null || at == null ? null : Hatcheries.get(s).get(at);
        return AccessModes.tiers(site, AccessModes.COLONY);
    }

    /** the tab's Permissions button: the stable's hatchery screen opens for the player (its own rules decide what they
     *  see). Returns the hatchery it went to, or null when there is none */
    public static BlockPos open(ServerPlayer p, IColony c, BlockPos hut) {
        if (c == null || !(c.getServerBuildingManager().getBuilding(hut) instanceof StableBuilding b)) return null;
        GlobalPos at = b.hatcheryAt();
        if (at == null || !at.dimension().equals(p.level().dimension())) { Ranch.say(p, "colony.no_job"); return null; }
        /* the hatchery screen closes beyond 8 blocks (HatcheryMenu): say so instead of a window that shuts at once */
        if (!p.blockPosition().closerThan(at.pos(), 8)) { Ranch.say(p, "stable.perms_far"); return null; }
        Ranch.openHatchery(p, at.pos());
        return at.pos();
    }
}
