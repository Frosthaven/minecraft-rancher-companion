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

    /** a stable hut registered at this level with a hatchery and troughs placed by hand (no blueprint; its corners 3
     *  blocks round them) */
    public static Object stable(ServerLevel l, Object colony, BlockPos hut, int level, BlockPos hatchery, List<BlockPos> troughs) {
        IColony c = (IColony) colony;
        IBuilding b = ColonyTestKit.hut(l, c, hut, StableCompat.HUT.get(), level);
        if (!(l.getBlockState(hatchery).getBlock() instanceof dev.frosthaven.ranchercompanion.block.HatcheryBlock))
            l.setBlockAndUpdate(hatchery, dev.frosthaven.ranchercompanion.block.DrekkiBlocks.HATCHERY.get().defaultBlockState());
        for (BlockPos p : troughs)
            if (!(l.getBlockState(p).getBlock() instanceof dev.frosthaven.ranchercompanion.block.TroughBlock))
                l.setBlockAndUpdate(p, dev.frosthaven.ranchercompanion.block.DrekkiBlocks.TROUGH.get().defaultBlockState());
        /* a footprint as a blueprint gives one (MineColonies' corners): the hut, hatchery and troughs and 3 blocks round */
        BlockPos lo = hut, hi = hut;
        for (BlockPos p : java.util.stream.Stream.concat(java.util.stream.Stream.of(hatchery), troughs.stream()).toList()) { lo = BlockPos.min(lo, p); hi = BlockPos.max(hi, p); }
        b.setCorners(lo.offset(-3, -1, -3), hi.offset(3, 5, 3));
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
    public static String build(Object building, int level) { return build(building, level, false); }

    /** the same, the blueprint mirrored (as the Build Tool's mirror button places it) */
    public static String build(Object building, int level, boolean mirrored) {
        StableBuilding b = (StableBuilding) building;
        String err = place(b, level, mirrored ? RotationMirror.MIR_NONE : RotationMirror.NONE);
        if (err != null) return err;
        b.setBlueprintPath(StableCompat.PATH + level + ".blueprint");
        b.setBuildingLevel(level);
        b.onUpgradeComplete(StructurePacks.getBlueprint(StableCompat.PACK, StableCompat.PATH + level + ".blueprint", b.getColony().getWorld().registryAccess()), level);
        StableTick.colonyTick(b);
        return null;
    }

    /** the level's blueprint placed at the hut through Structurize's placer (fancy, as a builder places: placeholders keep
     *  the world); null when done */
    static String place(StableBuilding b, int level, RotationMirror rm) {
        ServerLevel l = (ServerLevel) b.getColony().getWorld();
        Blueprint bp = StructurePacks.getBlueprint(StableCompat.PACK, StableCompat.PATH + level + ".blueprint", l.registryAccess());
        if (bp == null) return "no blueprint " + StableCompat.PATH + level;
        b.setRotationMirror(rm);
        bp.setRotationMirror(rm, l);  /* the handler places the blueprint as it is turned (a fetched one may still be turned from before) */
        var handler = new CreativeBuildingStructureHandler(l, b.getPosition(), bp, rm, true);
        var op = new PlaceStructureOperation(new StructurePlacer(handler), null);
        int steps = 0;
        while (!op.apply(l)) if (++steps > 100_000) return "the placer did not finish";
        return null;
    }

    /** a repair as a builder's REPAIR work order does it: the current level's blueprint placed again (missing blocks
     *  come back), then MineColonies' construction event (no onUpgradeComplete: the level does not change) */
    public static String repair(Object building) {
        StableBuilding b = (StableBuilding) building;
        String err = place(b, b.getBuildingLevel(), b.getRotationMirror());
        if (err != null) return err;
        var order = com.minecolonies.core.colony.workorders.WorkOrderBuilding.create(com.minecolonies.api.colony.workorders.WorkOrderType.REPAIR, b);
        com.minecolonies.api.IMinecoloniesAPI.getInstance().getEventBus().post(new com.minecolonies.api.eventbus.events.colony.buildings.BuildingConstructionModEvent(b, order));
        return null;
    }

    /** the world positions of a tag of the stable's blueprint (its hut's tag map) */
    public static List<BlockPos> tagged(Object b, String tag) { return ((StableBuilding) b).getLocationsFromTag(tag); }

    public static BlockPos hatchery(Object b) { return ((StableBuilding) b).hatchery(); }
    public static BlockPos hut(Object b) { return ((StableBuilding) b).getPosition(); }
    /** the building's corners, low then high */
    public static BlockPos[] corners(Object b) { var c = ((StableBuilding) b).getCorners(); return new BlockPos[] {BlockPos.min(c.getA(), c.getB()), BlockPos.max(c.getA(), c.getB())}; }
    public static List<BlockPos> troughs(Object b) { return ((StableBuilding) b).troughs(); }
    public static GlobalPos at(Object b) { return ((StableBuilding) b).hatcheryAt(); }
    public static int level(Object b) { return ((StableBuilding) b).getBuildingLevel(); }
    public static void tick(Object b) { StableTick.colonyTick((StableBuilding) b); }
    /** the building's view waits to be sent (dirty); clear it */
    public static boolean dirty(Object b) { return ((IBuilding) b).isDirty(); }
    public static void clearDirty(Object b) { ((IBuilding) b).clearDirty(); }
    /** the Stable tab's view as every colony member gets it: {total drekki, bytes left after the fields} */
    public static int[] view(Object b) {
        StableBuilding s = (StableBuilding) b;
        var buf = new net.minecraft.network.RegistryFriendlyByteBuf(io.netty.buffer.Unpooled.buffer(), s.getColony().getWorld().registryAccess());
        s.getModule(StableCompat.STABLE).serializeToView(buf, true);
        buf.readBoolean(); buf.readVarInt(); buf.readVarInt(); buf.readBoolean();
        int total = buf.readVarInt();
        buf.readVarIntArray(8);  /* the colony tiers (the tab's grid): the same for every viewer */
        return new int[] {total, buf.readableBytes()};
    }

    /** the rows one viewer's own packet carries */
    public static int rows(Object b, java.util.UUID player) { return StableModule.rows(((StableBuilding) b).getColony().getWorld().getServer(), (StableBuilding) b, player).size(); }

    /** the corners of the stable whose hatchery stands here (a footprint of the test's own size) */
    public static void corners(ServerLevel l, BlockPos hatchery, BlockPos a, BlockPos b) { StableTick.at(GlobalPos.of(l.dimension(), hatchery)).setCorners(a, b); }

    /** the stable is known by its hatchery (its border, raid hold and rancher apply there) */
    public static boolean registered(Object b) { return StableTick.at(at(b)) == b; }

    /** the Settings tab's color (0 undyed, 1..16 the dyes) */
    public static void color(Object b, int index) {
        var s = ((StableBuilding) b).getSetting(StableColor.SETTING);
        s.set(s.getSettings().get(index));
    }

    /** the colony raided now or not (our record of it; MineColonies' raid is not started in a test) */
    public static void raided(Object b, boolean on) {
        GlobalPos at = at(b);
        if (on) StableTick.RAIDED.add(at); else StableTick.RAIDED.remove(at);
        StableHooks.keep((ServerLevel) ((StableBuilding) b).getColony().getWorld(), (StableBuilding) b, at);
    }

    public static void destroy(Object b) { ((IBuilding) b).destroy(); }

    /** a survival builder taking the hatchery down: it mines the block (Structurize's BREAK_BLOCK, no removal handler) */
    public static void deconstructHatchery(Object b) {
        StableBuilding s = (StableBuilding) b;
        s.getColony().getWorld().destroyBlock(s.hatchery(), true);
    }

    /** the request the rancher would make for this trough now: the foods asked for */
    public static List<net.minecraft.world.item.Item> asks(Object b, BlockPos trough, dev.frosthaven.ranchercompanion.look.Diet d) {
        StableBuilding s = (StableBuilding) b;
        return StableFood.pick(s.lastFoods.getOrDefault(trough, List.of()), StableFood.foods(d), i -> StableFood.inColony(s.getColony(), i));
    }

    /** the diets the stable needs now and the diet each trough serves (Pup diet pick) */
    public static java.util.Set<dev.frosthaven.ranchercompanion.look.Diet> needed(Object b) { StableBuilding s = (StableBuilding) b; return StableFood.needed((ServerLevel) s.getColony().getWorld(), s); }
    public static java.util.Map<BlockPos, dev.frosthaven.ranchercompanion.look.Diet> serving(Object b) { StableBuilding s = (StableBuilding) b; return StableFood.serving((ServerLevel) s.getColony().getWorld(), s); }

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

    /** a rancher hired at the stable (a citizen of the colony, no entity needed for its record); returns its name */
    public static String rancher(Object b) {
        StableBuilding s = (StableBuilding) b;
        var data = s.getColony().getCitizenManager().createAndRegisterCivilianData();
        s.getModule(StableCompat.WORK).assignCitizen(data);
        return data.getName();
    }

    /** the stable's rancher's citizen record (for its happiness), or null */
    public static Object rancherCitizen(Object b) {
        var m = ((StableBuilding) b).getModule(StableCompat.WORK);
        return m == null || m.getAssignedCitizen().isEmpty() ? null : m.getAssignedCitizen().get(0);
    }

    /** the rancher's job AI state (FILL, TEND, PET, START_WORKING, ...), or "none" */
    public static String rancherState(Object b) {
        var c = (com.minecolonies.api.colony.ICitizenData) rancherCitizen(b);
        return c == null || c.getJob() == null || c.getJob().getWorkerAI() == null ? "none" : String.valueOf(c.getJob().getWorkerAI().getState());
    }

    /** the Drekki Stable whose hatchery is here, or null */
    public static Object stableAt(ServerLevel l, BlockPos hatchery) { return StableTick.at(GlobalPos.of(l.dimension(), hatchery)); }

    /** every rancher of the stable fired (the hut has no worker) */
    public static void fireRanchers(Object b) {
        var m = ((StableBuilding) b).getModule(StableCompat.WORK);
        for (var c : List.copyOf(m.getAssignedCitizen())) m.removeCitizen(c);
    }

    /** the outputs MineColonies loaded for a crafter from data (crafterrecipes) */
    public static List<String> crafterOutputs(String crafter) {
        return com.minecolonies.core.colony.crafting.CustomRecipeManager.getInstance().getRecipes(crafter).stream()
            .map(r -> net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(r.getPrimaryOutput().getItem()).toString()).toList();
    }

    /** every crafter recipe of ours (Blacksmith, Fletcher) checked against the game's recipe for the same item: the
     *  inputs, counted, must be what a player puts in the grid (a smithing recipe: the template, base and addition, and
     *  the template's own copy recipe, as MineColonies' netherite armor pays for the returned template). Returns the
     *  recipes that differ, and how; empty when all match */
    public static List<String> crafterMismatches(net.minecraft.server.MinecraftServer s) {
        List<String> bad = new java.util.ArrayList<>();
        var rm = s.getRecipeManager();
        for (String crafter : List.of("blacksmith_crafting", "fletcher_crafting"))
            for (var r : com.minecolonies.core.colony.crafting.CustomRecipeManager.getInstance().getRecipes(crafter)) {
                if (!r.getRecipeId().getNamespace().equals(dev.frosthaven.ranchercompanion.RancherCompanion.ID)) continue;
                java.util.Map<net.minecraft.world.item.Item, Integer> have = new java.util.HashMap<>();
                for (var in : r.getInputs()) have.merge(in.getItem(), in.getAmount(), Integer::sum);
                var out = r.getPrimaryOutput().getItem();
                List<java.util.function.Predicate<net.minecraft.world.item.ItemStack>> want = new java.util.ArrayList<>();
                for (var h : rm.getRecipes()) {
                    var gr = h.value();
                    if (gr.getResultItem(s.registryAccess()).getItem() != out) continue;
                    if (gr instanceof net.minecraft.world.item.crafting.SmithingTransformRecipe st) {
                        want.add(st::isTemplateIngredient); want.add(st::isBaseIngredient); want.add(st::isAdditionIngredient);
                        /* the template's copy recipe, less the template it eats (the crafter gives that one back) */
                        var dup = rm.byKey(net.minecraft.resources.ResourceLocation.withDefaultNamespace("netherite_upgrade_smithing_template")).orElseThrow().value();
                        for (var ing : dup.getIngredients()) if (!ing.isEmpty() && !ing.test(new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.NETHERITE_UPGRADE_SMITHING_TEMPLATE))) want.add(ing);
                    } else if (gr instanceof net.minecraft.world.item.crafting.CraftingRecipe) { for (var ing : gr.getIngredients()) if (!ing.isEmpty()) want.add(ing); }
                    else continue;
                    break;
                }
                if (want.isEmpty()) { bad.add(r.getRecipeId() + ": no game recipe makes " + out); continue; }
                java.util.Map<net.minecraft.world.item.Item, Integer> left = new java.util.HashMap<>(have);
                for (var ing : want) {
                    var hit = left.entrySet().stream().filter(en -> en.getValue() > 0 && ing.test(new net.minecraft.world.item.ItemStack(en.getKey()))).findFirst();
                    if (hit.isEmpty()) { bad.add(r.getRecipeId() + ": misses an input of the game's recipe (has " + have + ")"); left = null; break; }
                    hit.get().setValue(hit.get().getValue() - 1);
                }
                if (left != null && left.values().stream().anyMatch(v -> v != 0)) bad.add(r.getRecipeId() + ": extra inputs " + left);
            }
        return bad;
    }

    public static String rank(Object colony, java.util.UUID player) { return ((IColony) colony).getPermissions().getRank(player).getName(); }

    /** BuilderUnstick's landing spot for this entity near this spot (the spot itself when its hitbox fits with ground) */
    public static BlockPos unstickSpot(net.minecraft.world.entity.Entity e, BlockPos spot) { return BuilderUnstick.clear(e, spot); }

    /** BuilderUnstick's stall rule over a run of checks: each check (a position, the progress spot, the game time);
     *  true when the last check finds it stalled */
    public static boolean unstickStalled(java.util.List<Object[]> checks) {
        BuilderUnstick.Seen s = null;
        long last = 0;
        for (Object[] c : checks) { s = BuilderUnstick.seen(s, (BlockPos) c[0], (BlockPos) c[1], (Long) c[2]); last = (Long) c[2]; }
        return s != null && BuilderUnstick.stalled(s, last);
    }
}
