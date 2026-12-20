package dev.frosthaven.ranchercompanion.compat.minecolonies.stable;

import com.minecolonies.api.colony.buildings.modules.AbstractBuildingModule;
import dev.frosthaven.ranchercompanion.net.StableRows;
import dev.frosthaven.ranchercompanion.ranch.ColonyRules;
import dev.frosthaven.ranchercompanion.ranch.Ranch;
import dev.frosthaven.ranchercompanion.ranch.Roster;
import dev.frosthaven.ranchercompanion.ranch.Seats;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

/**
 * Server: the hut's Stable tab (spec, Part 2): how many drekki the stable has (checked in there, and those at colony jobs
 * from there), its job slots used and in all, whether a rancher works there. MineColonies sends one building view to
 * every colony member, so it carries only the count; each viewer's own drekki and where each is come by a StableRows
 * packet to that viewer alone, A to Z (Phase 3 review, finding 6). The rank mapping is the same for every stable, so the
 * tab writes it from its lang.
 */
public class StableModule extends AbstractBuildingModule {
    @Override
    public void serializeToView(RegistryFriendlyByteBuf buf, boolean fullSync) {
        MinecraftServer s = net.neoforged.neoforge.server.ServerLifecycleHooks.getCurrentServer();
        StableBuilding b = (StableBuilding) building;
        buf.writeBoolean(b.hatcheryAt() != null && StableSite.ours(b));  /* none built yet, or none on its spot now (carried away, broken) */
        buf.writeVarInt(s == null ? 0 : StableJobs.hired(s, b).size());
        buf.writeVarInt(StableJobs.slots(b));
        var work = StableCompat.WORK == null ? null : b.getModule(StableCompat.WORK);
        buf.writeBoolean(work != null && !work.getAssignedCitizen().isEmpty());
        buf.writeVarInt(s == null ? 0 : all(s, b).size());
        StablePerms.write(s, b, buf);  /* the hatchery's tiers: the tab's read-only grid */
    }

    /** the stable's drekki: checked in there, and at colony jobs from there */
    static List<Roster.Entry> all(MinecraftServer s, StableBuilding b) {
        List<Roster.Entry> rows = new ArrayList<>();
        var at = b.hatcheryAt();
        if (at == null) return rows;
        rows.addAll(Ranch.roster(s).at(at));
        rows.addAll(StableJobs.hired(s, b));
        return rows;
    }

    /** this player's own drekki at the stable, A to Z */
    static List<StableRows.Row> rows(MinecraftServer s, StableBuilding b, java.util.UUID player) {
        return mine(s, b, player).stream().map(e -> new StableRows.Row(Ranch.label(e.save), where(e))).toList();
    }

    /** the viewer's own drekki here, in the tab's order */
    static List<Roster.Entry> mine(MinecraftServer s, StableBuilding b, java.util.UUID player) {
        List<Roster.Entry> mine = new ArrayList<>(all(s, b).stream().filter(e -> player.equals(e.owner)).toList());
        mine.sort(java.util.Comparator.comparing((Roster.Entry e) -> Ranch.label(e.save).getString().toLowerCase(Locale.ROOT)).thenComparing(e -> e.id));
        return mine;
    }

    /** the Stable tab's ask: answered to the asking player only */
    static void ask(ServerPlayer p, StableRows.Ask a) {
        if (!(com.minecolonies.api.colony.IColonyManager.getInstance().getBuilding(p.level(), a.hut()) instanceof StableBuilding b)) return;
        net.neoforged.neoforge.network.PacketDistributor.sendToPlayer(p, new StableRows(a.hut(), rows(p.server, b, p.getUUID())));
        /* their ranks in the same order (optional; the tab matches row i to the i-th id) */
        dev.frosthaven.ranchercompanion.net.RowRanks.sendIds(p, a.hut(), mine(p.server, b, p.getUUID()).stream().map(e -> e.id).toList());
        dev.frosthaven.ranchercompanion.net.RowCoats.send(p, mine(p.server, b, p.getUUID()).stream().map(e -> e.id).toList());  /* coats, for the Coat sort (optional) */
    }

    /** where the drekki is, as the tab says it */
    static Component where(Roster.Entry e) {
        if (e.where == Roster.Where.WORK && ColonyRules.colonyRole(e.role)) return Seats.title(e.role);
        return Component.translatable("screen.rancher_companion.stable.where." + e.where.name().toLowerCase(Locale.ROOT));
    }
}
