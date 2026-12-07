package dev.frosthaven.ranchercompanion.compat.minecolonies.stable;

import com.minecolonies.api.colony.buildings.modules.AbstractBuildingModule;
import dev.frosthaven.ranchercompanion.ranch.ColonyRules;
import dev.frosthaven.ranchercompanion.ranch.Ranch;
import dev.frosthaven.ranchercompanion.ranch.Roster;
import dev.frosthaven.ranchercompanion.ranch.Seats;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentSerialization;
import net.minecraft.server.MinecraftServer;

/**
 * Server: the hut's Stable tab (spec, Part 2): the stable's drekki (checked in there, and those at colony jobs from
 * there) with their owner's id and where each is (the window shows a viewer their own and a count of the rest), A to Z; its job slots used and in all; whether a rancher works there.
 * The rank mapping is the same for every stable, so the tab writes it from its lang.
 */
public class StableModule extends AbstractBuildingModule {
    @Override
    public void serializeToView(RegistryFriendlyByteBuf buf, boolean fullSync) {
        MinecraftServer s = net.neoforged.neoforge.server.ServerLifecycleHooks.getCurrentServer();
        StableBuilding b = (StableBuilding) building;
        var at = b.hatcheryAt();
        List<Roster.Entry> rows = new ArrayList<>();
        if (s != null && at != null) {
            rows.addAll(Ranch.roster(s).at(at));
            rows.addAll(StableJobs.hired(s, b));
        }
        rows.sort(java.util.Comparator.comparing((Roster.Entry e) -> Ranch.label(e.save).getString().toLowerCase(Locale.ROOT)).thenComparing(e -> e.id));
        buf.writeBoolean(at != null);
        buf.writeVarInt(s == null ? 0 : StableJobs.hired(s, b).size());
        buf.writeVarInt(StableJobs.slots(b));
        var work = StableCompat.WORK == null ? null : b.getModule(StableCompat.WORK);
        buf.writeBoolean(work != null && !work.getAssignedCitizen().isEmpty());
        buf.writeVarInt(rows.size());
        for (Roster.Entry e : rows) {  /* by owner id, no names: each viewer's window lists only their own (Part 2 review, finding 16) */
            ComponentSerialization.TRUSTED_STREAM_CODEC.encode(buf, Ranch.label(e.save));
            buf.writeUUID(e.owner);
            ComponentSerialization.TRUSTED_STREAM_CODEC.encode(buf, where(e));
        }
        StablePerms.write(s, b, buf);  /* the hatchery's tiers: the tab's read-only grid */
    }

    /** where the drekki is, as the tab says it */
    static Component where(Roster.Entry e) {
        if (e.where == Roster.Where.WORK && ColonyRules.colonyRole(e.role)) return Seats.title(e.role);
        return Component.translatable("screen.rancher_companion.stable.where." + e.where.name().toLowerCase(Locale.ROOT));
    }
}
