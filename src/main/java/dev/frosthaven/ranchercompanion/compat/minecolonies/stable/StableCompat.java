package dev.frosthaven.ranchercompanion.compat.minecolonies.stable;

import com.minecolonies.api.colony.buildings.registry.BuildingEntry;
import com.minecolonies.api.colony.jobs.ModJobs;
import com.minecolonies.api.colony.jobs.registry.JobEntry;
import com.minecolonies.api.entity.citizen.Skill;
import com.minecolonies.api.items.ItemBlockHut;
import com.minecolonies.apiimp.CommonMinecoloniesAPIImpl;
import com.minecolonies.core.colony.buildings.modules.SettingsModule;
import com.minecolonies.core.colony.buildings.modules.WorkerBuildingModule;
import com.minecolonies.core.colony.buildings.moduleviews.SettingsModuleView;
import com.minecolonies.core.colony.buildings.moduleviews.WorkerBuildingModuleView;
import com.minecolonies.core.colony.buildings.views.EmptyView;
import com.minecolonies.core.colony.jobs.views.DefaultJobView;
import dev.frosthaven.ranchercompanion.RancherCompanion;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * The Drekki Stable's registration (spec, Part 2): the hut block and its item, the building with its modules (the
 * rancher's worker slot, our Stable tab, the Settings tab with the color), the rancher job. Registered on the mod bus at
 * construction, only when MineColonies is loaded (ColonyCompat.init). The module producers are made inside the building
 * entry's supplier, which both sides run during registration in the same order, so their runtime ids agree.
 */
public final class StableCompat {
    private StableCompat() {}

    static final Logger LOG = LoggerFactory.getLogger("rancher_companion/stable");
    public static final String SCHEMATIC = "drekkistable", HUT_NAME = "blockhutdrekkistable";
    /** the blueprint pack of our own (tools/stable_blueprints.py) and its level files' folder */
    public static final String PACK = "Drekki Rancher", PATH = "stable/" + SCHEMATIC;
    /** the pack's name before 0.11.3 (Shane, 2026-12-09: the pack is "Drekki Rancher"); a stable saved with it is moved over on load */
    public static final String OLD_PACK = "Haven Drekki Ranch";

    static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks(RancherCompanion.ID);
    static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(RancherCompanion.ID);
    static final DeferredRegister<BuildingEntry> BUILDINGS = DeferredRegister.create(CommonMinecoloniesAPIImpl.BUILDINGS, RancherCompanion.ID);
    static final DeferredRegister<JobEntry> JOBS = DeferredRegister.create(CommonMinecoloniesAPIImpl.JOBS, RancherCompanion.ID);

    public static final DeferredHolder<net.minecraft.world.level.block.Block, StableBlock> HUT = BLOCKS.register(HUT_NAME, StableBlock::new);
    public static final DeferredHolder<Item, ItemBlockHut> HUT_ITEM = ITEMS.register(HUT_NAME, () -> new ItemBlockHut(HUT.get(), new Item.Properties()));
    public static final DeferredHolder<JobEntry, JobEntry> RANCHER = JOBS.register("rancher", () -> new JobEntry.Builder()
        .setJobProducer(RancherJob::new)
        .setJobViewProducer(() -> DefaultJobView::new)
        .setRegistryName(ResourceLocation.fromNamespaceAndPath(RancherCompanion.ID, "rancher"))
        .createJobEntry());

    /** the stable's modules, made with the building entry (see the class note) */
    public static BuildingEntry.ModuleProducer<WorkerBuildingModule, WorkerBuildingModuleView> WORK;
    public static BuildingEntry.ModuleProducer<StableModule, StableModuleView> STABLE;
    public static BuildingEntry.ModuleProducer<SettingsModule, SettingsModuleView> SETTINGS;

    public static final DeferredHolder<BuildingEntry, BuildingEntry> BUILDING = BUILDINGS.register(SCHEMATIC, () -> {
        WORK = new BuildingEntry.ModuleProducer<>("rancher_companion:rancher_work",
            () -> new WorkerBuildingModule(RANCHER.get(), Skill.Dexterity, Skill.Adaptability, true, b -> 1), () -> WorkerBuildingModuleView::new);
        STABLE = new BuildingEntry.ModuleProducer<>("rancher_companion:stable", StableModule::new, () -> StableModuleView::new);
        SETTINGS = new BuildingEntry.ModuleProducer<>("rancher_companion:stable_settings",
            () -> new SettingsModule().with(StableColor.SETTING, StableColor.setting()), () -> SettingsModuleView::new);
        return new BuildingEntry.Builder()
            .setBuildingBlock(HUT.get())
            .setBuildingProducer(StableBuilding::new)
            .setBuildingViewProducer(() -> EmptyView::new)
            .setRegistryName(ResourceLocation.fromNamespaceAndPath(RancherCompanion.ID, SCHEMATIC))
            .addBuildingModuleProducer(WORK)
            .addBuildingModuleProducer(STABLE)
            .addBuildingModuleProducer(SETTINGS)
            .createBuildingEntry();
    });

    public static void init(IEventBus modBus) {
        BLOCKS.register(modBus);
        ITEMS.register(modBus);
        BUILDINGS.register(modBus);
        JOBS.register(modBus);
        ModJobs.jobs.add(ResourceLocation.fromNamespaceAndPath(RancherCompanion.ID, "rancher"));
        /* MineColonies' hut block entity type takes only its own huts: ours is added to it (a placed hut threw before) */
        modBus.addListener(net.neoforged.neoforge.event.BlockEntityTypeAddBlocksEvent.class, e -> StableHut.addToBlockEntityType(e, HUT.get()));
        modBus.addListener(net.neoforged.neoforge.event.BuildCreativeModeTabContentsEvent.class, e -> {
            if (e.getTabKey().equals(dev.frosthaven.ranchercompanion.item.DrekkiItems.TAB.getKey())) e.accept(HUT_ITEM.get());
        });
    }

    /** common setup, after MineColonies' own: the placement rule for our blocks, the stable's hooks, its events */
    public static void setup() {
        StablePlacement.register();
        StableBoards.register();
        StableHooks.register();
        /* MineColonies picks a citizen's voice by its job's path and built that table before our job existed: a rancher's
           random sound threw a NullPointerException on every try. The rancher speaks with the farmer's voices. */
        var voices = com.minecolonies.api.sounds.ModSoundEvents.CITIZEN_SOUND_EVENTS;
        if (!voices.containsKey("rancher") && voices.containsKey("farmer")) voices.put("rancher", voices.get("farmer"));
        /* a builder's deconstruction mines our blocks in survival (Structurize's BREAK_BLOCK, no removal handler): when its
           work order ends, the stable's state goes with its blocks (Part 2 review, finding 3) */
        com.minecolonies.api.IMinecoloniesAPI.getInstance().getEventBus().subscribe(com.minecolonies.api.eventbus.events.colony.buildings.BuildingConstructionModEvent.class, e -> {
            if (e.getBuilding() instanceof StableBuilding b && e.getWorkOrder().getWorkOrderType() == com.minecolonies.api.colony.workorders.WorkOrderType.REMOVE)
                StableRemoval.remove(b, "deconstructed");
            /* a repair places the level's missing blocks (a level 3 stable built before its blueprint had a mailbox gets it) but MineColonies
               calls onUpgradeComplete only for a higher level: the same settle (owners, links, color) */
            if (e.getBuilding() instanceof StableBuilding b && e.getWorkOrder().getWorkOrderType() == com.minecolonies.api.colony.workorders.WorkOrderType.REPAIR)
                StableSite.settle(b);
        });
        LOG.info("[drekki stable] registered (modules {}, {}, {})", WORK.getRuntimeID(), STABLE.getRuntimeID(), SETTINGS.getRuntimeID());
    }
}
