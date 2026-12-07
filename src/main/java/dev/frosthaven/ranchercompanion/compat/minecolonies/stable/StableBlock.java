package dev.frosthaven.ranchercompanion.compat.minecolonies.stable;

import com.minecolonies.api.blocks.AbstractBlockHut;
import com.minecolonies.api.colony.buildings.registry.BuildingEntry;
import dev.frosthaven.ranchercompanion.RancherCompanion;
import net.minecraft.resources.ResourceLocation;

/** The Drekki Stable's hut block (spec, Part 2). Its name is ours, never MineColonies' horse "Stable" */
public class StableBlock extends AbstractBlockHut<StableBlock> {
    @Override
    public String getHutName() { return StableCompat.HUT_NAME; }

    @Override
    public BuildingEntry getBuildingEntry() { return StableCompat.BUILDING.get(); }

    @Override
    public ResourceLocation getRegistryName() { return ResourceLocation.fromNamespaceAndPath(RancherCompanion.ID, StableCompat.HUT_NAME); }
}
