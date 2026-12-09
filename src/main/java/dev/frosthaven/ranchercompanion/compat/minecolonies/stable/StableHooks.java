package dev.frosthaven.ranchercompanion.compat.minecolonies.stable;

import com.minecolonies.api.colony.IColony;
import dev.frosthaven.ranchercompanion.entity.DrekkiEntity;
import dev.frosthaven.ranchercompanion.ranch.Stables;
import net.minecraft.core.GlobalPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.neoforged.neoforge.common.NeoForge;

/**
 * The stable's answers to the plain ranch's hooks (ranch/Stables), and once a second its drekki kept to its rules
 * (spec, Part 2): a stable with a rancher at work mentors its hatchery; its pen (bedding and wandering) keeps to the
 * building's corners; its drekki wander only inside the colony's border (a drekki found outside it, a trail walk too, is brought home); while the colony is raided, its unemployed
 * drekki at home stay by the hatchery and out of fights (raiders target only what hits them).
 */
final class StableHooks {
    private StableHooks() {}

    static void register() {
        Stables.rancherMentors = (s, at) -> rancher(at) != null;
        Stables.rancherName = (s, at) -> { var c = rancher(at); return c == null ? null : net.minecraft.network.chat.Component.literal(c.getName()); };
        Stables.mayRoam = (hatchery, spot) -> {
            StableBuilding b = StableTick.at(hatchery);
            if (b == null) return true;  /* not known yet (no colony tick since the start): the plain hatchery's pen */
            return inColony(b.getColony(), spot);
        };
        Stables.penBox = at -> { StableBuilding b = StableTick.at(at); return b == null ? null : area(b); };
        Stables.inStable = StableHooks::hatcherySpot;
        Stables.tiersChanged = (s, at) -> { StableBuilding b = StableTick.at(at); if (b != null) StableTick.tiersChanged(b, s); };
        Stables.holdHome = d -> !d.isOut() && d.home() != null && d.job() == 0 && StableTick.RAIDED.contains(GlobalPos.of(d.level().dimension(), d.home()));
        dev.frosthaven.ranchercompanion.net.DrekkiNet.onStableRowsAsk = StableModule::ask;
        IssuedGear.register();
        NeoForge.EVENT_BUS.addListener(StableHooks::onServerTick);
        NeoForge.EVENT_BUS.addListener((net.neoforged.neoforge.event.server.ServerStoppedEvent e) -> StableTick.clear());
        NeoForge.EVENT_BUS.addListener((net.neoforged.neoforge.event.TagsUpdatedEvent e) -> RancherGear.forgetMaterials());
    }

    /** the stable's rancher at work (the first assigned citizen of a built stable), its mentor; null for none */
    static com.minecolonies.api.colony.ICitizenData rancher(GlobalPos at) {
        StableBuilding b = StableTick.at(at);
        if (b == null || b.getBuildingLevel() < 1 || StableCompat.WORK == null) return null;
        var m = b.getModule(StableCompat.WORK);
        return m == null || m.getAssignedCitizen().isEmpty() ? null : m.getAssignedCitizen().get(0);
    }

    /** the building's corners as MineColonies keeps them (its blueprint's footprint, read from the building: a blueprint
     *  of another size moves them); null while it has none (MineColonies answers the hut's own spot twice then) */
    static net.minecraft.world.level.levelgen.structure.BoundingBox area(StableBuilding b) {
        var c = b.getCorners();
        if (c.getA().equals(c.getB())) return null;
        return net.minecraft.world.level.levelgen.structure.BoundingBox.fromCorners(c.getA(), c.getB());
    }

    /** this spot is a Drekki Stable's hatchery spot (its blueprint's "hatchery" tag), settled or not */
    static boolean hatcherySpot(net.minecraft.world.level.Level world, net.minecraft.core.BlockPos pos) {
        if (world.isClientSide || !world.isLoaded(pos)) return false;
        var c = com.minecolonies.api.colony.IColonyManager.getInstance().getColonyByPosFromWorld(world, pos);
        if (c == null) return false;
        for (var b : c.getServerBuildingManager().getBuildings().values())
            if (b instanceof StableBuilding sb && (pos.equals(sb.hatchery) || sb.getLocationsFromTag("hatchery").contains(pos))) return true;
        return false;
    }

    /** inside the colony's border, asked only for a loaded spot (the claim lookup loads chunks) */
    static boolean inColony(IColony c, GlobalPos spot) {
        if (!(c.getWorld() instanceof ServerLevel l) || !spot.dimension().equals(l.dimension())) return false;
        return !l.isLoaded(spot.pos()) || c.isCoordInColony(l, spot.pos());
    }

    static void onServerTick(net.neoforged.neoforge.event.tick.ServerTickEvent.Post e) {
        MinecraftServer s = e.getServer();
        if (s.getTickCount() % 20 != 7) return;
        StablePending.tick(s);
        for (var en : StableTick.BY_HATCHERY.entrySet()) {
            GlobalPos at = en.getKey();
            ServerLevel l = s.getLevel(at.dimension());
            if (l == null || !l.isLoaded(at.pos())) continue;
            BuilderUnstick.tick(en.getValue());  /* a builder jumping under a work spot it cannot walk to */
            keep(l, en.getValue(), at);
        }
    }

    /** once a second: each drekki at home there stays inside the border, and by the hatchery in a raid */
    static void keep(ServerLevel l, StableBuilding b, GlobalPos at) {
        boolean raid = StableTick.RAIDED.contains(at);
        for (DrekkiEntity d : StableTick.live(l, at)) {
            if (d.isOut() || d.job() != 0) continue;
            if (!inColony(b.getColony(), GlobalPos.of(l.dimension(), d.blockPosition()))) {
                dev.frosthaven.ranchercompanion.trail.TrailWalks.get(l.getServer()).end(d.drekkiId());
                d.goHome();
                continue;
            }
            if (!raid) continue;
            if (d.getTarget() != null) d.setTarget(null);
            if (d.blockPosition().distSqr(at.pos()) > 5 * 5 && d.getNavigation().isDone())
                d.getNavigation().moveTo(at.pos().getX() + 0.5, at.pos().getY(), at.pos().getZ() + 0.5, 1.1);
        }
    }
}
