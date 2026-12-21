package dev.frosthaven.ranchercompanion.compat.minecolonies.stable;

import com.minecolonies.api.colony.IColony;
import com.minecolonies.api.colony.IColonyManager;
import com.minecolonies.api.colony.buildings.IBuilding;
import com.minecolonies.api.colony.permissions.Action;
import com.minecolonies.api.colony.requestsystem.request.IRequest;
import com.minecolonies.api.colony.requestsystem.requestable.Food;
import com.minecolonies.api.colony.requestsystem.requestable.IDeliverable;
import com.minecolonies.api.colony.requestsystem.requestable.Tool;
import com.minecolonies.core.colony.buildings.modules.BuildingResourcesModule;
import dev.frosthaven.ranchercompanion.adventure.ColonyBoards;
import dev.frosthaven.ranchercompanion.adventure.ColonyBoards.Colony;
import dev.frosthaven.ranchercompanion.adventure.ColonyBoards.Group;
import dev.frosthaven.ranchercompanion.adventure.ColonyBoards.Need;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/**
 * The MineColonies side of colony boards (spec, "Drekki Adventure Board": colony boards). A board inside a Drekki
 * Stable's footprint (IBuilding.isInBuilding) is its colony's; a player may use it with the colony's hut access
 * (IPermissions.hasPermission ACCESS_HUTS). The colony's needs, read from what the colony keeps in memory (no chunk is
 * loaded, nothing is changed): open requests nobody in the colony answers (the request manager's player and retrying
 * resolvers: stacks, tools as one plain fitting tool, food), each builder's work order shortfall (BuildingResourcesModule: needed less what is
 * there and on its way), and hungry citizens (food).
 */
public final class StableBoards implements ColonyBoards.Hook {
    /** a citizen below this saturation counts as hungry */
    static final double HUNGRY = 5;

    public static void register() { ColonyBoards.hook = new StableBoards(); }

    @Override
    public Colony at(ServerLevel level, BlockPos board) {
        IColony c = IColonyManager.getInstance().getColonyByPosFromWorld(level, board);
        if (c == null) return null;
        for (IBuilding b : c.getServerBuildingManager().getBuildings().values()) {
            if (!(b instanceof StableBuilding s) || s.hatcheryAt() == null || !b.isInBuilding(board)) continue;
            return new Colony(c.getID(), GlobalPos.of(c.getDimension(), b.getPosition()), c.getName(), s.hatcheryAt());
        }
        return null;
    }

    static IColony colony(MinecraftServer s, Colony c) {
        ServerLevel l = s.getLevel(c.stable().dimension());
        return l == null ? null : IColonyManager.getInstance().getColonyByWorld(c.id(), l);
    }

    @Override
    public boolean member(ServerPlayer p, Colony c) {
        IColony col = colony(p.server, c);
        return col != null && col.getPermissions().hasPermission(p, Action.ACCESS_HUTS);
    }

    @Override
    public List<Need> needs(MinecraftServer s, Colony c) {
        IColony col = colony(s, c);
        if (col == null) return List.of();
        List<Need> out = new ArrayList<>();
        requests(col, out);
        builders(col, out);
        hungry(col, out);
        out.sort(Comparator.comparingInt((Need n) -> -n.stack().getCount()));
        return out;
    }

    /** the requests no citizen or building can answer: held by the player resolver (they wait for a player) or by the
     *  retrying resolver (tried again later, shown to players as open) */
    static void requests(IColony col, List<Need> out) {
        var rm = col.getRequestManager();
        if (rm == null) return;
        List<com.minecolonies.api.colony.requestsystem.token.IToken<?>> tokens = new ArrayList<>();
        if (rm.getPlayerResolver() != null) tokens.addAll(rm.getPlayerResolver().getAllAssignedRequests());
        if (rm.getRetryingRequestResolver() != null) tokens.addAll(rm.getRetryingRequestResolver().getAllAssignedRequests());
        for (var token : tokens) {
            IRequest<?> req;
            try { req = rm.getRequestForToken(token); } catch (IllegalArgumentException x) { continue; }
            if (req == null || !(req.getRequest() instanceof IDeliverable d)) continue;
            ItemStack pick = ItemStack.EMPTY;
            for (ItemStack st : req.getDisplayStacks()) if (!st.isEmpty() && !st.isEnchanted() && ColonyBoards.allowed(st)) { pick = st; break; }
            if (pick.isEmpty()) continue;
            int count = d instanceof Tool ? 1 : Math.max(1, d.getCount());
            out.add(new Need(d instanceof Food ? Group.FOOD : Group.REQUESTS, pick.copyWithCount(count)));
        }
    }

    /** each builder's work order: what it still needs */
    static void builders(IColony col, List<Need> out) {
        for (IBuilding b : col.getServerBuildingManager().getBuildings().values()) {
            for (BuildingResourcesModule m : b.getModules(BuildingResourcesModule.class)) for (var res : m.getNeededResources().values()) {
                int missing = res.getAmount() - res.getAvailable() - res.getAmountInDelivery();
                if (missing > 0) out.add(new Need(Group.BUILDER, res.getItemStack().copyWithCount(missing)));
            }
        }
    }

    /** hungry citizens: food for them */
    static void hungry(IColony col, List<Need> out) {
        int n = 0;
        for (var data : col.getCitizenManager().getCitizens()) if (data.getSaturation() < HUNGRY) n++;
        if (n > 0) out.add(new Need(Group.FOOD, new ItemStack(Items.BREAD, Math.min(64, n * 8))));
    }
}
