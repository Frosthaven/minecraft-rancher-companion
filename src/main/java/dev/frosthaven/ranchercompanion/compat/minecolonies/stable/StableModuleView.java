package dev.frosthaven.ranchercompanion.compat.minecolonies.stable;

import com.ldtteam.blockui.views.BOWindow;
import com.minecolonies.api.colony.buildings.modules.AbstractBuildingModuleView;
import dev.frosthaven.ranchercompanion.net.StableRows;
import java.util.List;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;

/** Client: what the hut's Stable tab shows (StableModule sends the counts; the viewer's own rows come by StableRows) */
public class StableModuleView extends AbstractBuildingModuleView {
    /** the viewer's own drekki per stable hut, as the server last answered */
    private static final Map<BlockPos, List<StableRows.Row>> MINE = new java.util.concurrent.ConcurrentHashMap<>();

    public boolean hasHatchery, rancher;
    public int used, slots, total;
    /** counts each view update, so an open window asks for its rows again */
    public int version;
    /** what each colony tier gets at the stable's hatchery (AccessModes.tiers): the tab's grid */
    public int[] tiers = dev.frosthaven.ranchercompanion.ranch.AccessModes.DEFAULT_TIERS;

    /** the client side's answer handler (registered with the client's other compat hooks) */
    public static void register() {
        dev.frosthaven.ranchercompanion.net.DrekkiNet.onStableRows = r -> MINE.put(r.hut(), r.rows());
    }

    @Override
    public void deserialize(RegistryFriendlyByteBuf buf) {
        hasHatchery = buf.readBoolean();
        used = buf.readVarInt();
        slots = buf.readVarInt();
        rancher = buf.readBoolean();
        total = buf.readVarInt();
        tiers = buf.readVarIntArray(8);
        version++;
    }

    /** asks the server for the viewer's own rows here (the window does it when it opens and after each view update) */
    public void ask() {
        if (net.minecraft.client.Minecraft.getInstance().getConnection() != null && net.minecraft.client.Minecraft.getInstance().getConnection().hasChannel(StableRows.Ask.TYPE))
            net.neoforged.neoforge.network.PacketDistributor.sendToServer(new StableRows.Ask(buildingView.getID()));
    }

    /** the viewer's own drekki here */
    public List<StableRows.Row> mine() { return MINE.getOrDefault(buildingView.getID(), List.of()); }

    @Override
    public BOWindow getWindow() { return new dev.frosthaven.ranchercompanion.compat.minecolonies.stable.client.StableWindow(this); }

    @Override
    public Component getDesc() { return Component.translatable("screen.rancher_companion.stable.tab"); }

    @Override
    public ResourceLocation getIconResourceLocation() { return ResourceLocation.fromNamespaceAndPath("rancher_companion", "textures/item/intriguing_egg.png"); }
}
