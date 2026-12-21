package dev.frosthaven.ranchercompanion.compat.minecolonies.stable;

import com.minecolonies.api.blocks.ModBlocks;
import com.minecolonies.api.colony.IColony;
import com.minecolonies.api.colony.buildings.IBuilding;
import com.minecolonies.api.colony.requestsystem.requestable.Stack;
import com.minecolonies.core.colony.buildings.modules.BuildingResourcesModule;
import dev.frosthaven.ranchercompanion.compat.minecolonies.ColonyTestKit;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;

/** The colony board GameTests' MineColonies setup (Object-typed, as StableTestKit): a builder's hut with a work order's
 *  shortfall, a request that waits for a player. */
public final class StableBoardKit {
    private StableBoardKit() {}

    /** a builder's hut at this spot */
    public static Object builder(ServerLevel l, Object colony, BlockPos at) { return ColonyTestKit.hut(l, (IColony) colony, at, ModBlocks.blockHutBuilder, 1); }

    /** the builder's work order needs this many more of an item */
    public static void needs(Object builder, ItemStack item, int count) {
        for (BuildingResourcesModule m : ((IBuilding) builder).getModules(BuildingResourcesModule.class)) {
            /* MineColonies records the need, then splits it into the builder citizen's inventory buckets: a hut with no
               citizen throws there, after the need is recorded */
            try { m.addNeededResource(item, count); } catch (java.util.NoSuchElementException noCitizen) { /* recorded */ }
            return;
        }
        throw new IllegalStateException("the builder has no resources module");
    }

    /** a building asks for a stack; returns whether the request is open for a player (the player or retrying resolver
     *  holds it) */
    public static boolean request(Object building, ItemStack item) {
        IBuilding b = (IBuilding) building;
        var rm = b.getColony().getRequestManager();
        var token = rm.createAndAssignRequest(b, new Stack(item));
        return rm.getPlayerResolver().getAllAssignedRequests().contains(token) || rm.getRetryingRequestResolver().getAllAssignedRequests().contains(token);
    }
}
