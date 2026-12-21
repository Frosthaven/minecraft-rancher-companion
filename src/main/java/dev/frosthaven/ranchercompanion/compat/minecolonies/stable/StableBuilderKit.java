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
            if (StablePlacement.boardPart(st)) continue;  /* one board item for its six parts */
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

    /** the worker AI's own walk targets (MineColonies keeps them in fields: workFrom, walkTo, gotoPos, currentWorkingLocation)
     *  and the blocks at and under each, for a builder that stands still */
    static String spots(Object ai, net.minecraft.world.level.Level l) {
        java.util.List<String> out = new java.util.ArrayList<>();
        for (Class<?> c = ai.getClass(); c != null && c != Object.class; c = c.getSuperclass())
            for (var f : c.getDeclaredFields()) {
                if (f.getType() != BlockPos.class || !java.util.Set.of("workFrom", "walkTo", "gotoPos", "currentWorkingLocation").contains(f.getName())) continue;
                try {
                    f.setAccessible(true);
                    BlockPos q = (BlockPos) f.get(ai);
                    out.add(f.getName() + " " + (q == null ? "-" : q.toShortString() + " on " + l.getBlockState(q.below()).getBlock() + " in " + l.getBlockState(q).getBlock()));
                } catch (ReflectiveOperationException | RuntimeException ex) { out.add(f.getName() + " ?"); }
            }
        return out.toString();
    }

    /** the colony's work orders and the builder's state, for a failure message */
    public static String progress(Object stable, Object builder) {
        IBuilding s = (IBuilding) stable, b = (IBuilding) builder;
        var orders = s.getColony().getWorkManager().getWorkOrders().values().stream().map(o -> o.getClass().getSimpleName() + " L" + o.getTargetLevel() + " claimed " + o.isClaimed()).toList();
        var citizen = b.getAllAssignedCitizen().stream().findFirst().orElse(null);
        String ai = citizen == null ? "no builder" : citizen.getEntity().map(e -> e.blockPosition().toShortString()).orElse("no entity") + " "
            + (citizen.getJob() == null || citizen.getJob().getWorkerAI() == null ? "no ai" : citizen.getJob().getWorkerAI().getState());
        String asks = citizen == null ? "" : ((com.minecolonies.core.colony.buildings.AbstractBuilding) b).getOpenRequests(citizen.getId()).stream()
            .map(r -> r.getShortDisplayString().getString() + " " + r.getState()).toList().toString();
        String at = "";
        if (b instanceof com.minecolonies.core.colony.buildings.AbstractBuildingStructureBuilder sb && sb.getProgress() != null)
        {
            BlockPos lp = sb.getProgress().getA();
            at = ", progress " + lp.toShortString() + " " + sb.getProgress().getB();  /* the placer's spot in the blueprint and its stage */
            /* the same spot in the world (the test builds unrotated: hut + local - anchor) and what stands there */
            var lvl = (net.minecraft.server.level.ServerLevel) s.getColony().getWorld();
            /* the level being built (none past the top level: a removal at level 5) */
            Blueprint bp = s.getBuildingLevel() >= s.getMaxBuildingLevel() ? null
                : StructurePacks.getBlueprint(StableCompat.PACK, StableCompat.PATH + (s.getBuildingLevel() + 1) + ".blueprint", lvl.registryAccess());
            if (bp != null) {
                BlockPos wp = s.getPosition().offset(lp.subtract(bp.getPrimaryBlockOffset()));
                var want = bp.getBlockState(lp);
                at += " world " + wp.toShortString() + " has " + lvl.getBlockState(wp) + " wants " + want + " (matches " + (want != null && StablePlacement.matches(lvl.getBlockState(wp), want))
                    + ", entities " + lvl.getEntities((net.minecraft.world.entity.Entity) null, new net.minecraft.world.phys.AABB(wp).inflate(1)).stream().map(e -> e.getType().toShortString() + "@" + e.blockPosition().toShortString()).toList()
                    + ", players " + lvl.players().stream().map(e -> e.blockPosition().toShortString()).toList() + ")";
                java.util.List<String> off = new java.util.ArrayList<>();  /* the layer's blocks the world does not hold yet */
                for (int x = 0; x < bp.getSizeX() && off.size() < 10; x++) for (int z = 0; z < bp.getSizeZ() && off.size() < 10; z++) {
                    BlockPos q = new BlockPos(x, lp.getY(), z);
                    var b2 = bp.getBlockState(q);
                    if (b2 == null || BuiltInRegistries.BLOCK.getKey(b2.getBlock()).getNamespace().equals("structurize")) continue;
                    var w2 = lvl.getBlockState(s.getPosition().offset(q.subtract(bp.getPrimaryBlockOffset())));
                    if (!w2.equals(b2)) off.add(q.toShortString() + " " + w2.getBlock() + "!=" + b2);
                }
                at += ", layer off " + off;
            }
            if (citizen != null) at += ", nav " + citizen.getEntity().map(e -> e.getNavigation().isDone() + " to " + (e.getNavigation().getTargetPos() == null ? "none" : e.getNavigation().getTargetPos().toShortString())
                + " hand " + e.getMainHandItem()).orElse("-");
        }
        String held = "";
        if (citizen != null) {
            var inv = citizen.getInventory();
            java.util.List<String> items = new java.util.ArrayList<>();
            for (int i = 0; i < inv.getSlots(); i++) if (!inv.getStackInSlot(i).isEmpty()) items.add(inv.getStackInSlot(i).getCount() + " " + net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(inv.getStackInSlot(i).getItem()).getPath());
            held = ", carries " + items;
        }
        String why = "";  /* why a citizen idles: its own AI's state, food, sleep, sickness, the time and the weather */
        if (citizen != null) {
            var lvl = s.getColony().getWorld();
            why = ", citizen ai " + citizen.getEntity().map(e -> e instanceof com.minecolonies.core.entity.citizen.EntityCitizen ec ? String.valueOf(ec.getCitizenAI().getState()) : "?").orElse("-")
                + " sat " + Math.round(citizen.getSaturation() * 10) / 10.0 + " asleep " + citizen.isAsleep() + " idleAtJob " + citizen.isIdleAtJob() + " job " + citizen.getJobStatus()
                + " status " + (citizen.getStatus() == null ? "-" : citizen.getStatus().getTranslationKey()) + " hp " + citizen.getEntity().map(e -> Math.round(e.getHealth())).orElse(-1)
                + "; time " + (lvl.getDayTime() % 24000) + " rain " + lvl.isRaining() + " tickrate " + lvl.getServer().tickRateManager().tickrate();
        }
        if (citizen != null && citizen.getJob() != null && citizen.getJob().getWorkerAI() != null) why += "; spots " + spots(citizen.getJob().getWorkerAI(), s.getColony().getWorld());
        return "stable L" + s.getBuildingLevel() + ", orders " + orders + ", builder " + ai + " asks " + asks + at + held + why;
    }
}
