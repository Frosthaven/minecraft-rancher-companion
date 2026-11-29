package dev.frosthaven.ranchercompanion.compat.minecolonies;

import com.ldtteam.blockui.views.BOWindow;
import com.minecolonies.api.colony.buildings.modules.AbstractBuildingModuleView;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import net.minecraft.core.UUIDUtil;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentSerialization;
import net.minecraft.resources.ResourceLocation;

/** Client: what the hut's Drekki tab shows (DrekkiModule sends it) */
public class DrekkiModuleView extends AbstractBuildingModuleView {
    public record Hired(UUID id, Component name, UUID owner, String ownerName, String status) {}

    public int role, built, used, limit, cap;
    public final List<Hired> hired = new ArrayList<>();

    @Override
    public void deserialize(RegistryFriendlyByteBuf buf) {
        role = buf.readVarInt(); built = buf.readVarInt(); used = buf.readVarInt(); limit = buf.readVarInt(); cap = buf.readVarInt();
        hired.clear();
        for (int i = buf.readVarInt(); i > 0; i--)
            hired.add(new Hired(UUIDUtil.STREAM_CODEC.decode(buf), ComponentSerialization.TRUSTED_STREAM_CODEC.decode(buf),
                UUIDUtil.STREAM_CODEC.decode(buf), buf.readUtf(64), buf.readUtf(128)));
    }

    @Override
    public BOWindow getWindow() { return new dev.frosthaven.ranchercompanion.compat.minecolonies.client.DrekkiWindow(this); }

    @Override
    public Component getDesc() { return Component.translatable("screen.rancher_companion.colony.tab"); }

    @Override
    public ResourceLocation getIconResourceLocation() { return ResourceLocation.fromNamespaceAndPath("rancher_companion", "textures/item/intriguing_egg.png"); }
}
