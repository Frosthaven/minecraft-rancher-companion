package dev.frosthaven.ranchercompanion.compat.minecolonies.stable;

import com.ldtteam.blockui.views.BOWindow;
import com.minecolonies.api.colony.buildings.modules.AbstractBuildingModuleView;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentSerialization;
import net.minecraft.resources.ResourceLocation;

/** Client: what the hut's Stable tab shows (StableModule sends it) */
public class StableModuleView extends AbstractBuildingModuleView {
    public record Row(Component name, java.util.UUID owner, Component where) {}

    public boolean hasHatchery, rancher;
    public int used, slots;
    public final List<Row> rows = new ArrayList<>();
    /** what each colony tier gets at the stable's hatchery (AccessModes.tiers): the tab's grid */
    public int[] tiers = dev.frosthaven.ranchercompanion.ranch.AccessModes.DEFAULT_TIERS;

    @Override
    public void deserialize(RegistryFriendlyByteBuf buf) {
        hasHatchery = buf.readBoolean();
        used = buf.readVarInt();
        slots = buf.readVarInt();
        rancher = buf.readBoolean();
        rows.clear();
        for (int i = buf.readVarInt(); i > 0; i--)
            rows.add(new Row(ComponentSerialization.TRUSTED_STREAM_CODEC.decode(buf), buf.readUUID(), ComponentSerialization.TRUSTED_STREAM_CODEC.decode(buf)));
        tiers = buf.readVarIntArray(8);
    }

    /** the viewer's own drekki here */
    public List<Row> mine() {
        var p = net.minecraft.client.Minecraft.getInstance().player;
        return p == null ? List.of() : rows.stream().filter(r -> r.owner().equals(p.getUUID())).toList();
    }

    @Override
    public BOWindow getWindow() { return new dev.frosthaven.ranchercompanion.compat.minecolonies.stable.client.StableWindow(this); }

    @Override
    public Component getDesc() { return Component.translatable("screen.rancher_companion.stable.tab"); }

    @Override
    public ResourceLocation getIconResourceLocation() { return ResourceLocation.fromNamespaceAndPath("rancher_companion", "textures/item/intriguing_egg.png"); }
}
