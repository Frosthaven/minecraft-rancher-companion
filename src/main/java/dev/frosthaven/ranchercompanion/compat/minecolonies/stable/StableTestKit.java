package dev.frosthaven.ranchercompanion.compat.minecolonies.stable;

import com.ldtteam.structurize.blueprints.v1.Blueprint;
import com.ldtteam.structurize.operations.PlaceStructureOperation;
import com.ldtteam.structurize.placement.StructurePlacer;
import com.ldtteam.structurize.storage.StructurePacks;
import com.ldtteam.structurize.api.RotationMirror;
import com.minecolonies.api.colony.IColony;
import com.minecolonies.api.colony.buildings.IBuilding;
import com.minecolonies.api.util.CreativeBuildingStructureHandler;
import dev.frosthaven.ranchercompanion.compat.minecolonies.ColonyTestKit;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.server.level.ServerLevel;

/**
 * GameTest helpers for the Drekki Stable (MineColonies loaded). Tests hold buildings and colonies as Object (NeoForge
 * reads every test method's parameters, a lambda's too, and must not meet a MineColonies type without MineColonies).
 */
public final class StableTestKit {
    private StableTestKit() {}

    /** a stable hut registered at this level with a hatchery and troughs placed by hand (no blueprint) */
    public static Object stable(ServerLevel l, Object colony, BlockPos hut, int level, BlockPos hatchery, List<BlockPos> troughs) {
        IColony c = (IColony) colony;
        IBuilding b = ColonyTestKit.hut(l, c, hut, StableCompat.HUT.get(), level);
        if (!(l.getBlockState(hatchery).getBlock() instanceof dev.frosthaven.ranchercompanion.block.HatcheryBlock))
            l.setBlockAndUpdate(hatchery, dev.frosthaven.ranchercompanion.block.DrekkiBlocks.HATCHERY.get().defaultBlockState());
        for (BlockPos p : troughs)
            if (!(l.getBlockState(p).getBlock() instanceof dev.frosthaven.ranchercompanion.block.TroughBlock))
                l.setBlockAndUpdate(p, dev.frosthaven.ranchercompanion.block.DrekkiBlocks.TROUGH.get().defaultBlockState());
        StableSite.place((StableBuilding) b, hatchery, troughs);
        StableTick.colonyTick((StableBuilding) b);
        return b;
    }

    /** a stable hut at level 0, on our blueprint pack, ready for its level 1 build */
    public static Object hut(ServerLevel l, Object colony, BlockPos hut) {
        IBuilding b = ColonyTestKit.hut(l, (IColony) colony, hut, StableCompat.HUT.get(), 0);
        b.setStructurePack(StableCompat.PACK);
        b.setBlueprintPath(StableCompat.PATH + "1.blueprint");
        return b;
    }

    /** builds this level of the stable's blueprint at the hut through Structurize's placer (the placement rules a
     *  builder's placement goes through), then finishes it as a builder's work order does */
    public static String build(Object building, int level) {
        StableBuilding b = (StableBuilding) building;
        ServerLevel l = (ServerLevel) b.getColony().getWorld();
        Blueprint bp = StructurePacks.getBlueprint(StableCompat.PACK, StableCompat.PATH + level + ".blueprint", l.registryAccess());
        if (bp == null) return "no blueprint " + StableCompat.PATH + level;
        var handler = new CreativeBuildingStructureHandler(l, b.getPosition(), bp, RotationMirror.NONE, false);
        var op = new PlaceStructureOperation(new StructurePlacer(handler), null);
        int steps = 0;
        while (!op.apply(l)) if (++steps > 100_000) return "the placer did not finish";
        b.setBlueprintPath(StableCompat.PATH + level + ".blueprint");
        b.setBuildingLevel(level);
        b.onUpgradeComplete(bp, level);
        StableTick.colonyTick(b);
        return null;
    }

    public static BlockPos hatchery(Object b) { return ((StableBuilding) b).hatchery(); }
    public static List<BlockPos> troughs(Object b) { return ((StableBuilding) b).troughs(); }
    public static GlobalPos at(Object b) { return ((StableBuilding) b).hatcheryAt(); }
    public static int level(Object b) { return ((StableBuilding) b).getBuildingLevel(); }
    public static void tick(Object b) { StableTick.colonyTick((StableBuilding) b); }

    /** the Settings tab's colour (0 undyed, 1..16 the dyes) */
    public static void colour(Object b, int index) {
        var s = ((StableBuilding) b).getSetting(StableColour.SETTING);
        s.set(s.getSettings().get(index));
    }

    /** the colony raided now or not (our record of it; MineColonies' raid is not started in a test) */
    public static void raided(Object b, boolean on) {
        GlobalPos at = at(b);
        if (on) StableTick.RAIDED.add(at); else StableTick.RAIDED.remove(at);
        StableHooks.keep((ServerLevel) ((StableBuilding) b).getColony().getWorld(), (StableBuilding) b, at);
    }

    public static void destroy(Object b) { ((IBuilding) b).destroy(); }

    /** a builder taking the hatchery down (its removal rule) */
    public static void deconstructHatchery(Object b) {
        StableBuilding s = (StableBuilding) b;
        StableRemoval.hatcheryLeaving(s.getColony().getWorld(), s.hatchery());
        s.getColony().getWorld().removeBlock(s.hatchery(), false);
    }

    /** the request the rancher would make for this trough now: the foods asked for */
    public static List<net.minecraft.world.item.Item> asks(Object b, BlockPos trough, dev.frosthaven.ranchercompanion.look.Diet d) {
        StableBuilding s = (StableBuilding) b;
        return StableFood.pick(s.lastFoods.getOrDefault(trough, List.of()), StableFood.foods(d), i -> StableFood.inColony(s.getColony(), i));
    }

    /** the filter the building keeps for a trough, and whether the colony has each of its foods */
    public static String filterInfo(Object b, BlockPos trough) {
        StableBuilding s = (StableBuilding) b;
        var f = s.lastFoods.getOrDefault(trough, List.of());
        return "filter " + f + ", in colony " + f.stream().map(i -> StableFood.inColony(s.getColony(), i)).toList()
            + ", warehouses " + s.getColony().getServerBuildingManager().getBuildings().values().stream().filter(x -> x instanceof com.minecolonies.api.colony.buildings.workerbuildings.IWareHouse).count();
    }

    public static Object warehouse(ServerLevel l, Object colony, BlockPos at) { return ColonyTestKit.warehouse(l, (IColony) colony, at, 1); }

    /** an item into a building's own inventory (a warehouse's stock, the hut's delivery) */
    public static void stock(Object building, net.minecraft.world.item.ItemStack s) {
        net.neoforged.neoforge.items.ItemHandlerHelper.insertItemStacked(((IBuilding) building).getItemHandlerCap(), s, false);
    }

    /** a rancher hired at the stable (a citizen of the colony, no entity needed for its record) */
    public static void rancher(Object b) {
        StableBuilding s = (StableBuilding) b;
        var data = s.getColony().getCitizenManager().createAndRegisterCivilianData();
        s.getModule(StableCompat.WORK).assignCitizen(data);
    }

    /** the outputs MineColonies loaded for a crafter from data (crafterrecipes) */
    public static List<String> crafterOutputs(String crafter) {
        return com.minecolonies.core.colony.crafting.CustomRecipeManager.getInstance().getRecipes(crafter).stream()
            .map(r -> net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(r.getPrimaryOutput().getItem()).toString()).toList();
    }

    public static String rank(Object colony, java.util.UUID player) { return ((IColony) colony).getPermissions().getRank(player).getName(); }
}
