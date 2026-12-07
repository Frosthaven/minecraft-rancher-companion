package dev.frosthaven.ranchercompanion.compat.minecolonies.stable;

import com.ldtteam.structurize.blueprints.v1.Blueprint;
import com.ldtteam.structurize.storage.StructurePacks;
import com.minecolonies.api.blocks.ModBlocks;
import com.minecolonies.api.colony.IColony;
import com.minecolonies.api.colony.buildings.IBuilding;
import com.minecolonies.api.colony.buildings.modules.IAssignsJob;
import dev.frosthaven.ranchercompanion.compat.minecolonies.ColonyTestKit;
import java.util.LinkedHashMap;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/**
 * A real MineColonies builder for the stable's GameTest: a level 5 builder's hut, a builder citizen, racks stocked with
 * a level's materials (counted from our blueprint), and the work order the hut's window would make.
 */
public final class StableBuilderKit {
    private StableBuilderKit() {}

    /** the builder's hut with its citizen; returns the building */
    public static Object builder(ServerLevel l, Object colony, BlockPos hut) {
        IColony c = (IColony) colony;
        IBuilding b = ColonyTestKit.hut(l, c, hut, ModBlocks.blockHutBuilder, 5);
        var data = c.getCitizenManager().createAndRegisterCivilianData();
        for (IAssignsJob m : b.getModulesByType(IAssignsJob.class)) { m.assignCitizen(data); break; }
        c.getCitizenManager().spawnOrCreateCitizen(data, l, hut.offset(1, 1, 1));
        return b;
    }

    /** the items a level's blueprint needs, by its blocks */
    public static Map<Item, Integer> materials(ServerLevel l, int level) {
        Blueprint bp = StructurePacks.getBlueprint(StableCompat.PACK, StableCompat.PATH + level + ".blueprint", l.registryAccess());
        Map<Item, Integer> out = new LinkedHashMap<>();
        for (var info : bp.getBlockInfoAsList()) {
            var st = info.getState();
            if (st.isAir() || st.getBlock() == StableCompat.HUT.get() || BuiltInRegistries.BLOCK.getKey(st.getBlock()).getNamespace().equals("structurize")) continue;  /* the ground placeholder */
            Item i = st.getBlock().asItem();
            if (i != Items.AIR) out.merge(i, 1, Integer::sum);
        }
        return out;
    }

    /** racks beside the builder's hut, registered as its containers, holding a level's materials, tools and food */
    public static void stock(ServerLevel l, Object builder, BlockPos first, int level) {
        IBuilding b = (IBuilding) builder;
        Map<Item, Integer> need = materials(l, level);
        need.merge(Items.BREAD, 64, Integer::sum);
        need.merge(Items.DIAMOND_PICKAXE, 1, Integer::sum);
        need.merge(Items.DIAMOND_SHOVEL, 1, Integer::sum);
        need.merge(Items.DIAMOND_AXE, 1, Integer::sum);
        need.merge(Items.DIAMOND_HOE, 1, Integer::sum);  /* straw bedding is a hoe block to MineColonies (a deconstruction asks for one) */
        int rack = 0;
        net.neoforged.neoforge.items.IItemHandler h = null;
        for (var en : need.entrySet()) {
            int left = en.getValue();
            while (left > 0) {
                ItemStack s = new ItemStack(en.getKey(), Math.min(left, en.getKey().getDefaultMaxStackSize()));
                if (h == null || !net.neoforged.neoforge.items.ItemHandlerHelper.insertItemStacked(h, s, true).isEmpty()) {
                    BlockPos p = first.offset(rack++, 0, 0);
                    l.setBlockAndUpdate(p, com.minecolonies.api.blocks.ModBlocks.blockRack.defaultBlockState());
                    b.addContainerPosition(p);
                    h = l.getCapability(net.neoforged.neoforge.capabilities.Capabilities.ItemHandler.BLOCK, p, null);
                    if (h == null) return;
                }
                net.neoforged.neoforge.items.ItemHandlerHelper.insertItemStacked(h, s, false);
                left -= s.getCount();
            }
        }
    }

    /** the upgrade asked for, as the hut window's button: a work order for the builder */
    public static void requestUpgrade(Object stable, ServerPlayer p, Object builder) { ((IBuilding) stable).requestUpgrade(p, ((IBuilding) builder).getPosition()); }

    /** the colony's work orders and the builder's state, for a failure message */
    public static String progress(Object stable, Object builder) {
        IBuilding s = (IBuilding) stable, b = (IBuilding) builder;
        var orders = s.getColony().getWorkManager().getWorkOrders().values().stream().map(o -> o.getClass().getSimpleName() + " L" + o.getTargetLevel() + " claimed " + o.isClaimed()).toList();
        var citizen = b.getAllAssignedCitizen().stream().findFirst().orElse(null);
        String ai = citizen == null ? "no builder" : citizen.getEntity().map(e -> e.blockPosition().toShortString()).orElse("no entity") + " "
            + (citizen.getJob() == null || citizen.getJob().getWorkerAI() == null ? "no ai" : citizen.getJob().getWorkerAI().getState());
        String asks = citizen == null ? "" : ((com.minecolonies.core.colony.buildings.AbstractBuilding) b).getOpenRequests(citizen.getId()).stream()
            .map(r -> r.getShortDisplayString().getString() + " " + r.getState()).toList().toString();
        return "stable L" + s.getBuildingLevel() + ", orders " + orders + ", builder " + ai + " asks " + asks;
    }
}
