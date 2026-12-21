package dev.frosthaven.ranchercompanion.compat.minecolonies;

import com.minecolonies.api.colony.IColony;

import com.minecolonies.api.colony.buildings.ModBuildings;
import com.minecolonies.api.colony.buildings.registry.BuildingEntry;
import dev.frosthaven.ranchercompanion.net.DrekkiNet;
import dev.frosthaven.ranchercompanion.ranch.ColonyRules;
import java.util.List;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.event.lifecycle.FMLCommonSetupEvent;
import net.neoforged.neoforge.common.NeoForge;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * MineColonies jobs for drekki (spec, MineColonies jobs; Shane, 2026-11-28): a Drekki tab on guard towers, barracks
 * towers and warehouses, through MineColonies' own module list (no mixin). Loaded only when MineColonies is.
 *
 * <p>The tab keeps nothing in the building: the roster is the record (its colony and hut), so removing this mod or the
 * tab leaves MineColonies' saves as they were. A MineColonies change that breaks the hook logs one warning and turns the
 * jobs off; the game goes on.
 */
public final class ColonyCompat {
    private ColonyCompat() {}

    static final Logger LOG = LoggerFactory.getLogger("rancher_companion/colonies");
    /** our module's producer; null when the hook failed (the jobs are off) */
    public static BuildingEntry.ModuleProducer<DrekkiModule, DrekkiModuleView> DREKKI;

    public static void init(IEventBus modBus) {
        try { dev.frosthaven.ranchercompanion.compat.minecolonies.stable.StableCompat.init(modBus); }
        catch (LinkageError | RuntimeException e) { LOG.warn("[drekki stable] off: this MineColonies does not take the Drekki Stable ({})", e.toString()); }
        dev.frosthaven.ranchercompanion.compat.minecolonies.graves.ColonyGraves.init(modBus);  /* decorative graves: MineColonies' models only, no MineColonies classes */
        modBus.addListener(FMLCommonSetupEvent.class, e -> e.enqueueWork(ColonyCompat::register));
    }

    /** on the main thread after every mod's own setup started, so both sides make the producer in the same order */
    private static void register() {
        try {
            var producer = new BuildingEntry.ModuleProducer<DrekkiModule, DrekkiModuleView>("rancher_companion:drekki",
                DrekkiModule::new, () -> DrekkiModuleView::new);
            dev.frosthaven.ranchercompanion.compat.minecolonies.couriers.CourierFactories.register(com.minecolonies.api.colony.requestsystem.StandardFactoryController.getInstance());
            for (var b : List.of(ModBuildings.guardTower, ModBuildings.barracksTower, ModBuildings.wareHouse)) b.get().getModuleProducers().add(producer);
            DREKKI = producer;
            dev.frosthaven.ranchercompanion.ranch.AccessModes.register(dev.frosthaven.ranchercompanion.ranch.AccessModes.COLONY, new ColonyMode());
            dev.frosthaven.ranchercompanion.ranch.BuildRights.refuse(ColonyMode::refusesBuilding);  /* the named grave's text (0.13.3) */
            dev.frosthaven.ranchercompanion.compat.minecolonies.stable.StableCompat.setup();
            ColonyRules.onChanged = ColonyJobs::changed;
            ColonyRules.onWork = ColonyJobs::work;
            ColonyRules.onRelease = ColonyJobs::release;
            ColonyRules.guardPick = ColonyGuards::pick;
            ColonyRules.colonyFood = ColonyJobs::food;
            ColonyRules.guardFair = ColonyGuards::fair;
            ColonyRules.citizenColony = e -> e instanceof com.minecolonies.api.entity.citizen.AbstractEntityCitizen c ? c.getCitizenColonyHandler().getColonyId() : -1;
            ColonyRules.guardArea = ColonyGuards::area;
            NeoForge.EVENT_BUS.addListener(ColonyGuards::onCitizenHurt);
            dev.frosthaven.ranchercompanion.compat.minecolonies.couriers.CourierWork.status = ColonyJobs.STATUS::put;
            dev.frosthaven.ranchercompanion.compat.minecolonies.couriers.CourierWork.walk = (d, to, reach, speed) -> ColonyWalk.go(d, to, reach, speed, dev.frosthaven.ranchercompanion.compat.minecolonies.couriers.CourierWork.WORK);  /* its slack is its work range: it works wherever the walk stops it */
            dev.frosthaven.ranchercompanion.entity.DrekkiEntity.colonyNavigation = ColonyNavigation::new;  /* MineColonies' path finder for colony jobs */
            dev.frosthaven.ranchercompanion.entity.JobWalker.mayOpen = (d, p) -> { IColony c = ColonyGuards.colonyOf(d); return c != null && c.isCoordInColony(d.level(), p); };  /* doors and gates of its colony's land only */
            DrekkiNet.onColonyAct = ColonyJobs::act;
            DrekkiNet.onColonyRosterAsk = ColonyJobs::roster;
            NeoForge.EVENT_BUS.addListener(ColonyJobs::onServerTick);
            NeoForge.EVENT_BUS.addListener(ColonyJobs::onStopped);
            LOG.info("[colony jobs] Drekki tab on guard towers, barracks towers and warehouses (module id {})", producer.getRuntimeID());
        } catch (LinkageError | RuntimeException e) {
            DREKKI = null;
            LOG.warn("[colony jobs] off: this MineColonies does not take the Drekki tab ({})", e.toString());
        }
    }
}
