package dev.frosthaven.ranchercompanion.compat.minecolonies;

import com.minecolonies.api.colony.IColony;
import com.minecolonies.api.colony.buildings.modules.AbstractBuildingModule;
import dev.frosthaven.ranchercompanion.ranch.ColonyRules;
import dev.frosthaven.ranchercompanion.ranch.ColonyRules.Hut;
import dev.frosthaven.ranchercompanion.ranch.Ranch;
import dev.frosthaven.ranchercompanion.ranch.Roster.Entry;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import net.minecraft.core.UUIDUtil;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.ComponentSerialization;
import net.minecraft.server.MinecraftServer;

/**
 * Server: the Drekki tab of a guard tower, barracks tower or warehouse. It keeps nothing of its own (the roster holds
 * who works where); it sends the tab what it shows: the job, the colony's and the hut's counts and the hired drekki,
 * A to Z by name.
 */
public class DrekkiModule extends AbstractBuildingModule implements com.minecolonies.api.colony.buildings.modules.ICreatesResolversModule,
    com.minecolonies.api.colony.buildings.modules.ITickingModule {
    /** the counts last sent to the tab: a change (a building built anywhere in the colony, a hire elsewhere) sends anew */
    private int sentBuilt = -1, sentUsed = -1;

    @Override
    public void onColonyTick(IColony colony) {
        MinecraftServer s = net.neoforged.neoforge.server.ServerLifecycleHooks.getCurrentServer();
        if (s == null) return;
        int[] k = dev.frosthaven.ranchercompanion.compat.minecolonies.stable.StableJobs.counts(s, colony);
        int built = k[0] * 100 + k[1], used = k[2];  /* a change in stables, their slots or their hires sends anew */
        if (built != sentBuilt || used != sentUsed) { markDirty(); building.markDirty(); }
        if (ColonyJobs.kind(building) == Hut.WAREHOUSE) dev.frosthaven.ranchercompanion.compat.minecolonies.couriers.CourierWork.idle(colony, building);
    }

    /** a warehouse's drekki courier services (deliveries and pickups), made with the warehouse's own: MineColonies saves them */
    @Override
    public List<com.minecolonies.api.colony.requestsystem.resolver.IRequestResolver<?>> createResolvers() {
        if (ColonyJobs.kind(building) != Hut.WAREHOUSE) return List.of();
        var f = com.minecolonies.api.colony.requestsystem.StandardFactoryController.getInstance();
        var at = building.getRequester().getLocation();
        return List.of(f.getNewInstance(com.google.common.reflect.TypeToken.of(dev.frosthaven.ranchercompanion.compat.minecolonies.couriers.DrekkiCourierResolver.Deliveries.class), at),
            f.getNewInstance(com.google.common.reflect.TypeToken.of(dev.frosthaven.ranchercompanion.compat.minecolonies.couriers.DrekkiCourierResolver.Pickups.class), at));
    }

    static final Comparator<Entry> BY_NAME = Comparator.comparing((Entry e) -> Ranch.label(e.save).getString().toLowerCase(Locale.ROOT)).thenComparing(e -> e.id);

    @Override
    public void serializeToView(RegistryFriendlyByteBuf buf, boolean fullSync) {
        MinecraftServer s = net.neoforged.neoforge.server.ServerLifecycleHooks.getCurrentServer();
        IColony c = building.getColony();
        Hut kind = ColonyJobs.kind(building);
        int[] k = dev.frosthaven.ranchercompanion.compat.minecolonies.stable.StableJobs.counts(s, c);
        List<Entry> here = s == null ? List.of() : new java.util.ArrayList<>(ColonyJobs.atHut(s, c, building.getPosition()));
        here.sort(BY_NAME);
        buf.writeVarInt(kind == null ? 0 : ColonyRules.role(kind));
        /* the same fields as before the stables: built is now the colony's Drekki Stables, limit their job slots, used
           the drekki hired from them */
        buf.writeVarInt(k[0]);
        sentBuilt = k[0] * 100 + k[1];
        sentUsed = k[2];
        buf.writeVarInt(k[2]);
        buf.writeVarInt(k[1]);
        buf.writeVarInt(kind == null ? 0 : ColonyRules.buildingCap(kind, building.getBuildingLevel()));
        buf.writeVarInt(here.size());
        for (Entry e : here) {
            UUIDUtil.STREAM_CODEC.encode(buf, e.id);
            ComponentSerialization.TRUSTED_STREAM_CODEC.encode(buf, Ranch.label(e.save));
            UUIDUtil.STREAM_CODEC.encode(buf, e.owner);
            buf.writeUtf(s == null ? "" : s.getProfileCache() == null ? "" : s.getProfileCache().get(e.owner).map(com.mojang.authlib.GameProfile::getName).orElse(""), 64);
            buf.writeUtf(ColonyWalk.noPath(e.id) ? "colony.status.no_path" : ColonyJobs.STATUS.getOrDefault(e.id, "colony.status.on_duty"), 128);
        }
    }
}
