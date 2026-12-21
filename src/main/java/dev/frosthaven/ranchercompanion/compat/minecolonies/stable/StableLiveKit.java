package dev.frosthaven.ranchercompanion.compat.minecolonies.stable;

import com.minecolonies.api.blocks.ModBlocks;
import com.minecolonies.api.colony.IColony;
import com.minecolonies.api.colony.buildings.IBuilding;
import com.minecolonies.api.colony.buildings.modules.IAssignsJob;
import dev.frosthaven.ranchercompanion.block.TroughBlockEntity;
import dev.frosthaven.ranchercompanion.compat.minecolonies.ColonyTestKit;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/**
 * The live colony of the real-game stable scene (client/SelfTestStableLive): a town hall, a builder's hut with a builder
 * citizen and racks of each level's materials, a warehouse holding food, a courier's hut with a courier, and the stable's
 * hut at level 0 that the real builder builds and upgrades through work orders. Everything crosses as Object or plain
 * types so the scene names no MineColonies type.
 */
public final class StableLiveKit {
    private StableLiveKit() {}

    public record Live(Object colony, Object stable, Object builder, Object warehouse, Object courierHut) {}

    private static Live live;

    public static Live live() { return live; }

    /** the colony and its huts around c (the stable's hut at c) */
    public static void setup(ServerLevel l, ServerPlayer p, BlockPos c) {
        /* the pup the self test's first steps left with the player goes: a pup eats any food, the stable's seeds too */
        var r = dev.frosthaven.ranchercompanion.ranch.Ranch.roster(l.getServer());
        for (var e : java.util.List.copyOf(r.of(p.getUUID()))) {
            var d = dev.frosthaven.ranchercompanion.ranch.Ranch.liveOf(e.id);
            if (d != null) d.discard();
            r.remove(e.id);
        }
        Object colony = StableSelfKit.colony(l, c.offset(-6, 0, 40), p);
        IColony ic = (IColony) colony;
        Object builder = StableBuilderKit.builder(l, colony, c.offset(30, 0, 30));
        IBuilding wh = ColonyTestKit.warehouse(l, ic, c.offset(-30, 0, 10), 1);
        IBuilding dm = ColonyTestKit.hut(l, ic, c.offset(-30, 0, 22), ModBlocks.blockHutDeliveryman, 1);
        var courier = ic.getCitizenManager().createAndRegisterCivilianData();
        for (IAssignsJob m : dm.getModulesByType(IAssignsJob.class)) { m.assignCitizen(courier); break; }
        ic.getCitizenManager().spawnOrCreateCitizen(courier, l, c.offset(-28, 0, 22));
        /* the courier to the warehouse, as its window's assign button does (the colony's auto hiring is off by default) */
        for (var m : wh.getModulesByType(com.minecolonies.core.colony.buildings.modules.CourierAssignmentModule.class)) { m.assignCitizen(courier); break; }
        Object stable = StableTestKit.hut(l, colony, c);
        live = new Live(colony, stable, builder, wh, dm);
    }

    /** the materials of this level on racks by the builder's hut, then the upgrade asked for at the hut's window */
    public static void requestLevel(ServerLevel l, ServerPlayer p, BlockPos racks, int level) {
        StableBuilderKit.stock(l, live.builder(), racks, level);
        StableBuilderKit.requestUpgrade(live.stable(), p, live.builder());
    }

    /** every citizen fed (the scene has no restaurant; hunger would send them off to look for one) */
    public static void feed() {
        for (var d : ((IColony) live.colony()).getCitizenManager().getCitizens()) {
            if (d.getSaturation() < 15) d.setSaturation(20);
            /* nor a hospital: MineColonies' random sickness held the level 5 builder off its work for minutes (2026-12-07) */
            if (d.getCitizenDiseaseHandler().isSick()) {
                d.getCitizenDiseaseHandler().cure();
                StableCompat.LOG.info("[selftest] cured {} (MineColonies' random sickness; the scene has no hospital)", d.getName());
            }
        }
    }

    public static int level() { return ((IBuilding) live.stable()).getBuildingLevel(); }

    public static String progress() { return StableBuilderKit.progress(live.stable(), live.builder()); }

    /** the builder's hut */
    public static BlockPos builderHut() { return ((IBuilding) live.builder()).getPosition(); }

    /** the builder's needed resources now (the server's copy): count, stage and the first few, for the log */
    public static String builderNeeds() {
        StringBuilder sb = new StringBuilder();
        for (var m : ((IBuilding) live.builder()).getModules(com.minecolonies.core.colony.buildings.modules.BuildingResourcesModule.class))
            sb.append(m.getNeededResources().size()).append(" needed: ").append(m.getNeededResources().values().stream().limit(6).map(r -> r.getItemStack().getItem() + " x" + r.getAmount()).toList());
        return sb.toString();
    }

    /** the builder's work order lists this item among its needed resources now (the server's copy) */
    public static boolean builderNeeds(net.minecraft.world.item.Item item) {
        for (var m : ((IBuilding) live.builder()).getModules(com.minecolonies.core.colony.buildings.modules.BuildingResourcesModule.class))
            if (m.getNeededResources().values().stream().anyMatch(r -> r.getItemStack().is(item))) return true;
        return false;
    }

    /** blocks the builder has placed in the stable's area (its yard and stall at level 1) */
    public static int placed(ServerLevel l, BlockPos c) {
        int n = 0;
        for (BlockPos q : BlockPos.betweenClosed(c.offset(-2, 0, -6), c.offset(12, 3, 14))) if (!l.getBlockState(q).isAir()) n++;
        return n;
    }

    /** food into the warehouse (the colony's stock the rancher asks for) */
    public static void stockWarehouse(ItemStack s) { StableTestKit.stock(live.warehouse(), s); }

    public static int inWarehouse(net.minecraft.world.item.Item item) { return ColonyTestKit.count(live.warehouse(), item); }

    public static int inStableHut(net.minecraft.world.item.Item item) { return ColonyTestKit.count(live.stable(), item); }

    /** the troughs that hold carrots */
    public static List<BlockPos> carrotTroughs(ServerLevel l) {
        List<BlockPos> out = new ArrayList<>();
        for (BlockPos q : StableTestKit.troughs(live.stable())) if (l.getBlockEntity(q) instanceof TroughBlockEntity t && t.items().get(0).is(Items.CARROT)) out.add(q);
        return out;
    }

    /** every trough emptied (the level 5 round starts from empty troughs) */
    public static void emptyTroughs(ServerLevel l) {
        for (BlockPos q : StableTestKit.troughs(live.stable())) if (l.getBlockEntity(q) instanceof TroughBlockEntity t) { t.items().set(0, ItemStack.EMPTY); t.setChanged(); }
    }

    /** the courier: where it is and its AI state */
    public static String courier() {
        IBuilding dm = (IBuilding) live.courierHut();
        var cd = dm.getAllAssignedCitizen().stream().findFirst().orElse(null);
        if (cd == null) return "no courier";
        return cd.getEntity().map(e -> e.blockPosition().toShortString()).orElse("no entity") + " " + (cd.getJob() == null || cd.getJob().getWorkerAI() == null ? "no ai" : cd.getJob().getWorkerAI().getState())
;
    }

    /** where the builder is, for the camera */
    public static BlockPos builderAt() {
        var cd = ((IBuilding) live.builder()).getAllAssignedCitizen().stream().findFirst().orElse(null);
        return cd == null ? null : cd.getEntity().map(e -> e.blockPosition()).orElse(null);
    }

    /** the first round's food gone from the rancher and the hut, so the next fill must come through the colony again */
    public static void clearRancherFood() {
        StableBuilding b = (StableBuilding) live.stable();
        var h = b.getItemHandlerCap();
        for (int i = 0; h != null && i < h.getSlots(); i++) if (h.getStackInSlot(i).is(Items.CARROT)) h.extractItem(i, 64, false);
        /* and the courier's: carrots left from the first round's delivery would fill the trough without the warehouse */
        for (var cd : ((IBuilding) live.courierHut()).getAllAssignedCitizen()) {
            var ci = cd.getInventory();
            for (int i = 0; i < ci.getSlots(); i++) if (ci.getStackInSlot(i).is(Items.CARROT)) ci.extractItem(i, 64, false);
        }
        var m = b.getModule(StableCompat.WORK);
        if (m == null || m.getAssignedCitizen().isEmpty()) return;
        var inv = m.getAssignedCitizen().get(0).getInventory();
        for (int i = 0; i < inv.getSlots(); i++) if (inv.getStackInSlot(i).is(Items.CARROT)) inv.extractItem(i, 64, false);
    }

    /** what an upgrade must keep: the drekki at home there, the nest's egg, the fourth trough's 40 seeds, the color;
     *  null when all is there, else what is missing */
    public static String kept(ServerLevel l, java.util.UUID drekki, int color) {
        StableBuilding b = (StableBuilding) live.stable();
        var at = b.hatcheryAt();
        var e = dev.frosthaven.ranchercompanion.ranch.Ranch.roster(l.getServer()).get(drekki);
        if (e == null || !e.livesAt(at)) return "its drekki left (" + (e == null ? "gone" : e.where) + ")";
        if (!(l.getBlockEntity(b.hatchery()) instanceof dev.frosthaven.ranchercompanion.block.HatcheryBlockEntity be) || !be.hasEgg()) return "the egg is gone";
        BlockPos seeds = b.troughs().get(3);
        if (!(l.getBlockEntity(seeds) instanceof TroughBlockEntity t) || t.items().get(0).getCount() != 40)
            return "the seed trough's food changed (" + (l.getBlockEntity(seeds) instanceof TroughBlockEntity t2 ? t2.items().get(0) : "no trough") + ")";
        if (l.getBlockState(b.hatchery()).getValue(dev.frosthaven.ranchercompanion.block.TroughBlock.COLOR) != color) return "the hatchery's color changed";
        for (BlockPos q : b.troughs()) if (l.getBlockState(q).getValue(dev.frosthaven.ranchercompanion.block.TroughBlock.COLOR) != color) return "a trough's color changed";
        return null;
    }

    /** the items lying in the stable (its corners, one block round them) after a real upgrade, each with its cell
     *  relative to the hut: {all of them, the lanterns and footprints among them} (an upgrade that takes a lantern's or
     *  footprints' support away drops it there) */
    public static String[] loose(ServerLevel l) {
        StableBuilding b = (StableBuilding) live.stable();
        BlockPos[] k = StableTestKit.corners(b);
        var box = new net.minecraft.world.phys.AABB(k[0].getX() - 1, k[0].getY() - 1, k[0].getZ() - 1, k[1].getX() + 2, k[1].getY() + 2, k[1].getZ() + 2);
        List<String> all = new java.util.ArrayList<>(), blueprint = new java.util.ArrayList<>();
        for (var e : l.getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class, box)) {
            String s = e.getItem().getCount() + " " + net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(e.getItem().getItem()) + " at " + e.blockPosition().subtract(b.getPosition()).toShortString();
            all.add(s);
            if (e.getItem().is(Items.LANTERN) || e.getItem().is(dev.frosthaven.ranchercompanion.block.DrekkiBlocks.FOOTPRINT.get().asItem())) blueprint.add(s);
        }
        return new String[] {all.toString(), blueprint.isEmpty() ? null : blueprint.toString()};
    }

    // ---- Part 3 in the real game: crafters, gear, repair, petting ----

    public static BlockPos tower, smith, fletcher;
    public static Object petter;

    /** a guard tower, a Blacksmith and a Fletcher (level 4, pre-taught recipes come on their colony tick) */
    public static void extrasSetup(ServerLevel l, BlockPos c) {
        IColony ic = (IColony) live.colony();
        tower = c.offset(18, 0, 24); smith = c.offset(-22, 0, -12); fletcher = c.offset(-12, 0, -16);
        ColonyTestKit.guardTower(l, ic, tower, 1);
        ColonyTestKit.hut(l, ic, smith, ModBlocks.blockHutBlacksmith, 4);
        ColonyTestKit.hut(l, ic, fletcher, ModBlocks.blockHutFletcher, 4);
    }

    /** the stable's level 5 drekki: a Mature guard, a Mature courier (with the satchel its hire needs, taken off after),
     *  a Mature at home in worn iron barding; their gear and the ingots only in the warehouse */
    public static java.util.UUID[] extrasDrekki(ServerLevel l, ServerPlayer p) {
        StableBuilding b = (StableBuilding) live.stable();
        BlockPos h = b.hatchery();
        java.util.UUID[] ids = new java.util.UUID[3];
        if (l.getBlockEntity(h) instanceof dev.frosthaven.ranchercompanion.block.HatcheryBlockEntity be && be.hasEgg()) p.getInventory().add(be.takeEgg());  /* the nest free for the hatches */
        for (int i = 0; i < 3; i++) {
            var r = dev.frosthaven.ranchercompanion.ranch.Ranch.roster(l.getServer());
            java.util.Set<java.util.UUID> before = new java.util.HashSet<>();
            for (var x : r.of(p.getUUID())) before.add(x.id);
            dev.frosthaven.ranchercompanion.ranch.Nest.putEgg(p, h, dev.frosthaven.ranchercompanion.item.CreativeEggItem.egg(4));
            dev.frosthaven.ranchercompanion.ranch.Nest.hatch(p, h);
            var e = r.of(p.getUUID()).stream().filter(x -> !before.contains(x.id)).findFirst().orElseThrow();  /* the one just hatched */
            var d = dev.frosthaven.ranchercompanion.ranch.Ranch.liveOf(e.id);
            d.setLook(3, d.line(), d.diet(), i == 1 ? dev.frosthaven.ranchercompanion.look.Astral.SOLAR : dev.frosthaven.ranchercompanion.look.Astral.LUNAR, d.horn());
            d.applyStageHealth(true);
            dev.frosthaven.ranchercompanion.ranch.Ranch.touch(d);
            ids[i] = e.id;
        }
        hireAt(l, p, ids[0], tower, null);
        hireAt(l, p, ids[1], ((IBuilding) live.warehouse()).getPosition(), new ItemStack(dev.frosthaven.ranchercompanion.item.DrekkiItems.BAGS.get(1).get()));  /* a Mature courier: a saddlebag */
        var courier = dev.frosthaven.ranchercompanion.ranch.Ranch.liveOf(ids[1]);
        if (courier != null) { courier.setAccessory(ItemStack.EMPTY); dev.frosthaven.ranchercompanion.ranch.Ranch.touch(courier); }  /* its bag taken off by its owner */
        var home = dev.frosthaven.ranchercompanion.ranch.Ranch.liveOf(ids[2]);
        ItemStack iron = new ItemStack(dev.frosthaven.ranchercompanion.item.DrekkiItems.BARDING.get(dev.frosthaven.ranchercompanion.item.Barding.IRON).get());
        iron.setDamageValue(iron.getMaxDamage() * 3 / 4);
        home.setBardingItem(iron);
        dev.frosthaven.ranchercompanion.ranch.Ranch.touch(home);
        stockWarehouse(new ItemStack(dev.frosthaven.ranchercompanion.item.DrekkiItems.BARDING.get(RancherGear.bardingFor(5)).get()));
        stockWarehouse(new ItemStack(dev.frosthaven.ranchercompanion.item.DrekkiItems.BAGS.get(RancherGear.bagFor(5, 3) - 1).get()));
        stockWarehouse(new ItemStack(Items.IRON_INGOT, 8));
        return ids;
    }

    /** checked out, brought to the hut and hired there through the hut window's own path */
    private static void hireAt(ServerLevel l, ServerPlayer p, java.util.UUID id, BlockPos hut, ItemStack bag) {
        StableBuilding b = (StableBuilding) live.stable();
        dev.frosthaven.ranchercompanion.ranch.Ranch.act(p, b.hatchery(), dev.frosthaven.ranchercompanion.ranch.Ranch.Action.CHECK_OUT, id);
        var d = dev.frosthaven.ranchercompanion.ranch.Ranch.liveOf(id);
        if (d == null) return;
        if (bag != null) d.setAccessory(bag);
        d.teleportTo(hut.getX() + 1.5, hut.getY(), hut.getZ() + 1.5);
        ColonyTestKit.hire(p, hut, d);
    }

    /** an unemployed citizen by the stable's yard */
    public static void petterAt(ServerLevel l, BlockPos at) { petter = ColonyTestKit.citizen((IColony) live.colony(), l, at); }

    public static double petterHappiness() { return petter == null ? -1 : ColonyTestKit.petHappiness(petter); }

    public static int petterId() { return petter == null ? -1 : ((com.minecolonies.api.colony.ICitizenData) petter).getId(); }

    public static BlockPos petterPos() { return petter == null ? null : ((com.minecolonies.api.colony.ICitizenData) petter).getEntity().map(e -> e.blockPosition()).orElse(null); }

    public static int petterEntityId() { return petter == null ? -1 : ((com.minecolonies.api.colony.ICitizenData) petter).getEntity().map(e -> e.getId()).orElse(-1); }

    public static int colonyId() { return ((IColony) live.colony()).getID(); }

    /** the hut window's deconstruct button: a REMOVE work order for the builder */
    public static void requestRemoval(ServerPlayer p) {
        for (var tool : new net.minecraft.world.item.Item[]{Items.DIAMOND_PICKAXE, Items.DIAMOND_SHOVEL, Items.DIAMOND_AXE, Items.DIAMOND_HOE})
            StableTestKit.stock(live.builder(), new ItemStack(tool));  /* its tools in its hut (straw bedding wants a hoe) */
        ((IBuilding) live.stable()).requestRemoval(p, ((IBuilding) live.builder()).getPosition());
    }

    /** after the builder's deconstruction: null when no hatchery is left, the building forgot its drekki and the guard's
     *  colony job ended; else what is still there */
    public static String removed(ServerLevel l, java.util.UUID guard) {
        StableBuilding b = (StableBuilding) live.stable();
        BlockPos h = b.hatchery();
        if (h != null && l.getBlockState(h).getBlock() instanceof dev.frosthaven.ranchercompanion.block.HatcheryBlock) return "the hatchery stands";
        var e = dev.frosthaven.ranchercompanion.ranch.Ranch.roster(l.getServer()).get(guard);
        if (e != null && e.where == dev.frosthaven.ranchercompanion.ranch.Roster.Where.WORK) return "the guard still works";
        if (!b.drekki.isEmpty()) return "the building still lists " + b.drekki.size() + " drekki";
        return null;
    }
}
