package dev.frosthaven.ranchercompanion.compat.minecolonies.stable;

import com.minecolonies.api.colony.IColony;
import com.minecolonies.api.colony.buildings.IBuilding;
import com.minecolonies.api.colony.requestsystem.requestable.StackList;
import dev.frosthaven.ranchercompanion.entity.DrekkiEntity;
import dev.frosthaven.ranchercompanion.ranch.Ranch;
import java.util.UUID;
import net.minecraft.core.HolderLookup;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

/**
 * GameTest helpers for the Phase 3 review fixes (MineColonies loaded): colony-issued gear, the rancher's requests, a
 * builder's REMOVE work order and a whole citizen's reload. Buildings and colonies pass as Object (see StableTestKit).
 */
public final class StableReviewKit {
    private StableReviewKit() {}

    /** this gear put on the drekki as the rancher puts it: marked as the stable's, at its present hire */
    public static void issue(Object b, DrekkiEntity d, ItemStack s) {
        ItemStack one = s.copyWithCount(1);
        IssuedGear.mark(one, (StableBuilding) b, Ranch.roster(d.getServer()).get(d.drekkiId()));
        RancherGear.put(d, one);
    }

    public static boolean issued(ItemStack s) { return IssuedGear.issued(s); }

    /** issued gear of this item in the stable's hut, in stock (no drekki on its mark) */
    public static int inHut(Object b, Item item) {
        var h = ((IBuilding) b).getItemHandlerCap();
        int n = 0;
        for (int i = 0; i < h.getSlots(); i++) {
            ItemStack s = h.getStackInSlot(i);
            var m = s.get(dev.frosthaven.ranchercompanion.item.DrekkiData.COLONY_ISSUED.get());
            if (s.is(item) && m != null && dev.frosthaven.ranchercompanion.item.DrekkiData.ColonyIssued.NONE.equals(m.drekki())) n += s.getCount();
        }
        return n;
    }

    /** the first stack of this item in the hut, taken out (a player at the hut's inventory) */
    public static ItemStack takeFromHut(Object b, Item item) {
        var h = ((IBuilding) b).getItemHandlerCap();
        for (int i = 0; i < h.getSlots(); i++) if (h.getStackInSlot(i).is(item)) return h.extractItem(i, 1, false);
        return ItemStack.EMPTY;
    }

    /** the player's inventory and cursor checked now (fake players do not tick) */
    public static void sweep(ServerPlayer p) { IssuedGear.sweep(p); }

    public static boolean optedOut(Object b, UUID drekki) {
        var e = Ranch.roster(((StableBuilding) b).getColony().getWorld().getServer()).get(drekki);
        return IssuedGear.optedOut((StableBuilding) b, e);
    }

    /** the stable's rancher has an open request of this description key (RancherAI.GEAR or REPAIR) naming this item */
    public static boolean asked(Object b, String key, Item item) {
        StableBuilding s = (StableBuilding) b;
        var m = s.getModule(StableCompat.WORK);
        if (m == null || m.getAssignedCitizen().isEmpty()) return false;
        return s.hasWorkerOpenRequestsFiltered(m.getAssignedCitizen().get(0).getId(), r -> r.getRequest() instanceof StackList l && key.equals(l.getDescription())
            && l.getStacks().stream().anyMatch(x -> x.is(item)));
    }

    public static String gearKey() { return RancherAI.GEAR; }

    /** a gear request of the stable's rancher for this item, as one made before an update */
    public static void askGear(Object b, Item item) {
        StableBuilding s = (StableBuilding) b;
        var m = s.getModule(StableCompat.WORK);
        if (m == null || m.getAssignedCitizen().isEmpty()) return;
        m.getAssignedCitizen().get(0).createRequestAsync(new StackList(java.util.List.of(new ItemStack(item)), RancherAI.GEAR, 1, 1));
    }

    /** a builder's deconstruction finished: MineColonies' construction event with a REMOVE work order */
    public static void removeOrderDone(Object b) {
        IBuilding s = (IBuilding) b;
        if (s.getBlueprintPath() == null || s.getBlueprintPath().isEmpty()) {  /* a stable placed by hand: the path a builder's order names */
            s.setStructurePack(StableCompat.PACK);
            s.setBlueprintPath(StableCompat.PATH + Math.max(1, s.getBuildingLevel()) + ".blueprint");
        }
        var order = com.minecolonies.core.colony.workorders.WorkOrderBuilding.create(com.minecolonies.api.colony.workorders.WorkOrderType.REMOVE, s);
        com.minecolonies.api.IMinecoloniesAPI.getInstance().getEventBus().post(new com.minecolonies.api.eventbus.events.colony.buildings.BuildingConstructionModEvent(s, order));
    }

    /** a citizen with both drekki happiness lines (Drekki Companions at one drekki, Petted a drekki) */
    public static Object happyCitizen(Object colony) {
        var data = ((IColony) colony).getCitizenManager().createAndRegisterCivilianData();
        var h = data.getCitizenHappinessHandler();
        h.addModifier(new com.minecolonies.api.entity.citizen.happiness.StaticHappinessModifier(dev.frosthaven.ranchercompanion.compat.minecolonies.ColonyJobs.HAPPINESS, 1.0,
            new com.minecolonies.api.entity.citizen.happiness.StaticHappinessSupplier(dev.frosthaven.ranchercompanion.compat.minecolonies.ColonyJobs.happinessValue(1))));
        h.addModifier(new com.minecolonies.api.entity.citizen.happiness.ExpirationBasedHappinessModifier(dev.frosthaven.ranchercompanion.compat.minecolonies.CitizenPets.HAPPINESS, 1.0,
            new com.minecolonies.api.entity.citizen.happiness.StaticHappinessSupplier(1.5), 2));
        return data;
    }

    /** {Drekki Companions, Petted a drekki} of the citizen after its whole record is saved and loaded again (CitizenData's
     *  own read, as a server start does); -1 for a line lost */
    public static double[] afterCitizenReload(Object citizen, HolderLookup.Provider reg) {
        var data = (com.minecolonies.core.colony.CitizenData) citizen;
        var tag = data.serializeNBT(reg);
        var fresh = new com.minecolonies.core.colony.CitizenData(data.getId(), data.getColony());
        fresh.deserializeNBT(reg, tag);
        var h = fresh.getCitizenHappinessHandler();
        var a = h.getModifier(dev.frosthaven.ranchercompanion.compat.minecolonies.ColonyJobs.HAPPINESS);
        var p = h.getModifier(dev.frosthaven.ranchercompanion.compat.minecolonies.CitizenPets.HAPPINESS);
        return new double[] {a == null ? -1 : a.getFactor(fresh), p == null ? -1 : p.getFactor(fresh)};
    }
}
