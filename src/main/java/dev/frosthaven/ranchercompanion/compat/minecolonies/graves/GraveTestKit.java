package dev.frosthaven.ranchercompanion.compat.minecolonies.graves;

import com.minecolonies.api.blocks.ModBlocks;
import com.minecolonies.api.colony.ICitizenData;
import com.minecolonies.api.colony.IColony;
import com.minecolonies.api.colony.buildings.IBuilding;
import com.minecolonies.api.colony.buildings.modules.IAssignsJob;
import dev.frosthaven.ranchercompanion.compat.minecolonies.ColonyTestKit;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;

/** GameTest helpers for the decorative graves (MineColonies loaded); MineColonies types stay here, out of the test class */
public final class GraveTestKit {
    private GraveTestKit() {}

    /** a colony with a level 1 graveyard and its gravedigger (an undertaker citizen, spawned beside it) */
    public static Object colonyWithGravedigger(ServerLevel l, BlockPos hall, BlockPos yard, ServerPlayer owner) {
        IColony c = ColonyTestKit.colony(l, hall, owner);
        IBuilding g = ColonyTestKit.hut(l, c, yard, ModBlocks.blockHutGraveyard, 1);
        ICitizenData data = c.getCitizenManager().createAndRegisterCivilianData();
        boolean hired = false;
        for (IAssignsJob m : g.getModulesByType(IAssignsJob.class)) { hired = m.assignCitizen(data); break; }
        if (!hired) throw new IllegalStateException("the graveyard took no undertaker");
        c.getCitizenManager().spawnOrCreateCitizen(data, l, yard.east(2));
        return c;
    }

    /** a citizen dies here, as one does: MineColonies makes its grave; returns where, or null */
    public static BlockPos citizenDies(ServerLevel l, Object colony, BlockPos at) { return dies(l, colony, citizen(l, colony, at)); }

    /** a citizen of the colony carrying bread, spawned here; its citizen data */
    public static Object citizen(ServerLevel l, Object colony, BlockPos at) {
        IColony c = (IColony) colony;
        ICitizenData data = c.getCitizenManager().createAndRegisterCivilianData();
        data.getInventory().insertItem(0, new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.BREAD, 3), false);
        c.getCitizenManager().spawnOrCreateCitizen(data, l, at);
        return data;
    }

    /** that citizen dies, as one does: MineColonies makes its grave; returns where, or null */
    public static BlockPos dies(ServerLevel l, Object colony, Object citizen) {
        var e = ((ICitizenData) citizen).getEntity().orElseThrow(() -> new IllegalStateException("the citizen did not spawn"));
        var before = new java.util.HashSet<>(listed(colony));
        org.slf4j.LoggerFactory.getLogger("grave tests").info("[grave test] citizen dies at {}, in its colony: {}, invisible: {}",
            e.blockPosition().toShortString(), ((IColony) colony).isCoordInColony(l, e.blockPosition()), e.isInvisible());
        /* a lethal hit's end, as the game runs it (MineColonies' damage handling keeps a test's single hit from killing) */
        e.setHealth(0);
        e.die(l.damageSources().genericKill());
        if (e.isAlive() && !e.isRemoved()) throw new IllegalStateException("the citizen did not die");
        for (BlockPos p : listed(colony)) if (!before.contains(p)) return p;
        return null;
    }

    /** MineColonies' own grave tick (its colony runs it every 500 ticks while a member is near; a GameTest server has
     *  none, so the colony stays inactive): decay of every listed grave */
    public static void graveTick(Object colony) { IColony c = (IColony) colony; c.getGraveManager().onColonyTick(c); }

    /** a real MineColonies grave stands here */
    public static boolean realGrave(ServerLevel l, BlockPos p) { return l.getBlockState(p).is(ModBlocks.blockGrave); }

    /** the graves the colony keeps (decay and the gravedigger's work go by this list only) */
    public static java.util.Set<BlockPos> listed(Object colony) { return ((IColony) colony).getGraveManager().getGraves().keySet(); }

    /** named graves in the graveyard: a gravedigger buried someone */
    public static int buried(ServerLevel l, BlockPos yard) {
        int n = 0;
        for (BlockPos p : BlockPos.betweenClosed(yard.offset(-16, -4, -16), yard.offset(16, 6, 16))) if (l.getBlockState(p).is(ModBlocks.blockNamedGrave)) n++;
        return n;
    }

    /** a colony of this owner, no huts but its town hall (the permission test) */
    public static Object colony(ServerLevel l, BlockPos hall, ServerPlayer owner) { return dev.frosthaven.ranchercompanion.compat.minecolonies.ColonyTestKit.colony(l, hall, owner); }

    /** the player becomes an officer of the colony (may build there) */
    public static void officer(Object colony, ServerPlayer p) {
        IColony c = (IColony) colony;
        c.getPermissions().addPlayer(p.getUUID(), p.getGameProfile().getName(), c.getPermissions().getRankOfficer());
    }
}
