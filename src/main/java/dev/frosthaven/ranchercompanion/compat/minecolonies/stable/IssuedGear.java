package dev.frosthaven.ranchercompanion.compat.minecolonies.stable;

import com.minecolonies.api.colony.IColony;
import com.minecolonies.api.colony.IColonyManager;
import dev.frosthaven.ranchercompanion.entity.DrekkiEntity;
import dev.frosthaven.ranchercompanion.item.DrekkiData;
import dev.frosthaven.ranchercompanion.item.DrekkiData.ColonyIssued;
import dev.frosthaven.ranchercompanion.ranch.Ranch;
import dev.frosthaven.ranchercompanion.ranch.Roster;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.common.NeoForge;

/**
 * Colony-issued gear (Phase 3 review, finding 2; Shane's decision): barding or a bag the rancher puts on carries the
 * colony_issued mark (its stable, the drekki and the hire). It belongs to the stable, so it can never leave the colony:
 *
 * <ul>
 * <li>the job ends (dismissed, checked out or sent home from the job, transferred, released, dead, the stable removed):
 *     it goes off the drekki into the stable's hut (ColonyRules.onRelease, through ColonyJobs.release);</li>
 * <li>a player gets it by any path (the drekki screen, a tombstone, the hut's own inventory, the ground): it turns back
 *     into the hut at once (checked each tick in their inventory and on the cursor; picked up or dropped items too);</li>
 * <li>a player took it off a drekki at that hire: the rancher does not equip that drekki again until it is hired anew
 *     (the owner's opt-out, kept on the building by hire time).</li>
 * </ul>
 * A bag's contents go to the drekki's owner (now, or at their next login), never to the hut. With no room in the hut the
 * gear lies at the hut, where no player can pick it up, until there is room. When its stable is gone (the hut broken or
 * the colony deleted) the mark is cleared and it is plain gear wherever it is.
 */
public final class IssuedGear {
    private IssuedGear() {}

    static void register() {
        NeoForge.EVENT_BUS.addListener(IssuedGear::onPlayerTick);
        NeoForge.EVENT_BUS.addListener(IssuedGear::onJoin);
        NeoForge.EVENT_BUS.addListener(IssuedGear::onPickup);
        dev.frosthaven.ranchercompanion.ranch.Stables.issuedBack = (srv, g) -> back(srv, g, true);
    }

    static boolean issued(ItemStack s) { return !s.isEmpty() && s.has(DrekkiData.COLONY_ISSUED.get()); }

    /** the mark for gear put on this drekki at its present hire */
    static void mark(ItemStack s, StableBuilding b, Roster.Entry e) {
        s.set(DrekkiData.COLONY_ISSUED.get(), new ColonyIssued(net.minecraft.core.GlobalPos.of(b.getColony().getDimension(), b.getPosition()), b.getColony().getID(), e.id, e.hiredAt));
    }

    /** the stable the mark names, or null when it is gone */
    static StableBuilding stable(ColonyIssued m) {
        IColony c = IColonyManager.getInstance().getColonyByDimension(m.colony(), m.hut().dimension());
        return c != null && c.getServerBuildingManager().getBuilding(m.hut().pos()) instanceof StableBuilding b ? b : null;
    }

    /** the owner took the gear off at this hire: no colony gear for it until it is hired again */
    static boolean optedOut(StableBuilding b, Roster.Entry e) {
        Long at = e == null ? null : b.gearOptOut.get(e.id);
        return at != null && at == e.hiredAt;
    }

    /** a player holds this drekki's gear while it is still at that hire and no longer wears it: its opt-out */
    private static void optOut(MinecraftServer s, StableBuilding b, ColonyIssued m) {
        if (ColonyIssued.NONE.equals(m.drekki())) return;
        Roster.Entry e = Ranch.roster(s).get(m.drekki());
        if (e == null || e.where != Roster.Where.WORK || e.hiredAt != m.hiredAt()) return;
        DrekkiEntity d = Ranch.liveOf(e.id);
        if (d != null && (m.equals(d.bardingItem().get(DrekkiData.COLONY_ISSUED.get())) || m.equals(d.accessory().get(DrekkiData.COLONY_ISSUED.get())))) return;
        b.gearOptOut.put(e.id, e.hiredAt);
        b.getColony().markDirty();
        StableCompat.LOG.info("[drekki stable] {} took colony gear off {}: no colony gear for it until it is hired again", m.drekki(), b.getColony().getName());
    }

    /** a bag's contents to the drekki's owner (now or at their next login); the bag stays as it is when no owner is known */
    private static void contentsToOwner(MinecraftServer s, ItemStack bag, UUID drekki) {
        if (dev.frosthaven.ranchercompanion.item.DrekkiBag.kindOf(bag) == 0) return;
        Roster.Entry e = Ranch.roster(s).get(drekki);
        if (e == null) return;
        var store = dev.frosthaven.ranchercompanion.item.Dyeing.storage(bag);
        if (store == null) return;
        ListTag out = new ListTag();
        for (int i = 0; i < store.getSlots(); i++) {
            ItemStack x = store.extractItem(i, Integer.MAX_VALUE, false);
            if (!x.isEmpty()) out.add(x.save(s.registryAccess()));
        }
        if (!out.isEmpty()) dev.frosthaven.ranchercompanion.ranch.Notices.parcel(s, e.owner, out);
    }

    /**
     * Back to its stable: the bag emptied to its owner, then into the hut. False when the stable is gone: the mark is
     * cleared on the stack (plain gear now) and it stays where it is. A player's hold (byPlayer) is the drekki's opt-out.
     */
    static boolean back(MinecraftServer s, ItemStack stack, boolean byPlayer) {
        ColonyIssued m = stack.get(DrekkiData.COLONY_ISSUED.get());
        StableBuilding b = m == null ? null : stable(m);
        if (b == null) { stack.remove(DrekkiData.COLONY_ISSUED.get()); return false; }
        if (byPlayer) optOut(s, b, m);
        contentsToOwner(s, stack, m.drekki());
        ItemStack home = stack.copy();
        home.set(DrekkiData.COLONY_ISSUED.get(), m.stocked());
        store(b, home);
        return true;
    }

    /** into the hut's inventory; with no room, at the hut (no player picks it up there). The hut block gone: plain gear
     *  where it stood */
    private static void store(StableBuilding b, ItemStack s) {
        if (!(b.getColony().getWorld() instanceof ServerLevel l)) return;
        BlockPos at = b.getPosition();
        l.getChunkAt(at);  /* the hut's chunk loaded, so its inventory is there (a rare event: a take-off far away) */
        if (b.getTileEntity() == null) { s.remove(DrekkiData.COLONY_ISSUED.get()); drop(l, at, s, false); return; }
        ItemStack left = net.neoforged.neoforge.items.ItemHandlerHelper.insertItemStacked(b.getItemHandlerCap(), s, false);
        if (!left.isEmpty()) drop(l, at, left, true);
    }

    private static void drop(ServerLevel l, BlockPos at, ItemStack s, boolean keep) {
        ItemEntity ie = new ItemEntity(l, at.getX() + 0.5, at.getY() + 1, at.getZ() + 0.5, s);
        if (keep) ie.setUnlimitedLifetime();
        l.addFreshEntity(ie);
    }

    /** within the stable's hut spot (its own drops: ours with no room, MineColonies' when the hut breaks) */
    private static boolean atHut(ColonyIssued m, ItemEntity ie) {
        return ie.level().dimension().equals(m.hut().dimension()) && ie.blockPosition().closerThan(m.hut().pos(), 3);
    }

    // ---- the job ends ----------------------------------------------------------------------------------------------

    /** off a colony job by any way (ColonyJobs.release, before the roster moves it): its issued gear into the hut */
    public static void jobEnded(Roster.Entry e) {
        MinecraftServer s = net.neoforged.neoforge.server.ServerLifecycleHooks.getCurrentServer();
        if (s == null) return;
        DrekkiEntity d = Ranch.liveOf(e.id);
        if (d != null) {
            boolean changed = false;
            if (issued(d.bardingItem())) { changed = true; if (back(s, d.bardingItem(), false)) d.setBardingItem(ItemStack.EMPTY); }
            if (issued(d.accessory())) { changed = true; if (back(s, d.accessory(), false)) d.setAccessory(ItemStack.EMPTY); }
            if (changed) Ranch.touch(d);
            return;
        }
        boolean changed = false;
        for (String key : new String[] {"BardingItem", "Accessory"}) {  /* not loaded: its saved record, the source of truth */
            if (!e.save.contains(key)) continue;
            ItemStack g = ItemStack.parseOptional(s.registryAccess(), e.save.getCompound(key));
            if (!issued(g)) continue;
            changed = true;
            if (back(s, g, false)) { e.save.remove(key); if (key.equals("BardingItem")) e.save.putInt("Barding", 0); }
            else e.save.put(key, g.save(s.registryAccess()));
        }
        if (changed) Ranch.roster(s).setDirty();
    }

    /** each colony tick: opt-outs of drekki no longer at that hire are forgotten */
    static void tick(StableBuilding b, MinecraftServer s) {
        if (b.gearOptOut.isEmpty()) return;
        Roster r = Ranch.roster(s);
        if (b.gearOptOut.entrySet().removeIf(en -> { Roster.Entry e = r.get(en.getKey()); return e == null || e.where != Roster.Where.WORK || e.hiredAt != en.getValue(); }))
            b.getColony().markDirty();
    }

    // ---- a player holds it -----------------------------------------------------------------------------------------

    private static void onPlayerTick(net.neoforged.neoforge.event.tick.PlayerTickEvent.Post ev) {
        if (ev.getEntity() instanceof ServerPlayer p) sweep(p);
    }

    /** every issued item in the player's inventory and on their cursor turns back (also the tests' step: fake players
     *  do not tick) */
    public static void sweep(ServerPlayer p) {
        var inv = p.getInventory();
        boolean any = false;
        for (int i = 0; i < inv.getContainerSize(); i++) {
            ItemStack s = inv.getItem(i);
            if (issued(s) && back(p.server, s, true)) { inv.setItem(i, ItemStack.EMPTY); any = true; }
        }
        /* inside a container item in the inventory (a backpack): moved there in the same tick it was taken */
        for (int i = 0; i < inv.getContainerSize(); i++) {
            var h = inv.getItem(i).getCapability(net.neoforged.neoforge.capabilities.Capabilities.ItemHandler.ITEM);
            if (h == null) continue;
            for (int k = 0; k < h.getSlots(); k++) {
                ItemStack x = h.getStackInSlot(k);
                if (!issued(x)) continue;
                ItemStack got = h.extractItem(k, x.getCount(), false);
                if (got.isEmpty()) continue;
                if (back(p.server, got, true)) any = true; else h.insertItem(k, got, false);  /* the stable is gone: plain gear, kept */
            }
        }
        ItemStack c = p.containerMenu.getCarried();
        if (issued(c) && back(p.server, c, true)) { p.containerMenu.setCarried(ItemStack.EMPTY); any = true; }
        if (any) { p.containerMenu.broadcastChanges(); Ranch.say(p, "stable.gear_returned"); }
    }

    /** dropped or thrown anywhere but at its hut: back into the hut (a player's throw is a take-off) */
    private static void onJoin(net.neoforged.neoforge.event.entity.EntityJoinLevelEvent ev) {
        if (ev.getLevel().isClientSide() || ev.loadedFromDisk() || !(ev.getEntity() instanceof ItemEntity ie) || !issued(ie.getItem())) return;
        ColonyIssued m = ie.getItem().get(DrekkiData.COLONY_ISSUED.get());
        if (stable(m) != null && atHut(m, ie)) return;
        ItemStack s = ie.getItem().copy();
        if (back(ev.getLevel().getServer(), s, ie.getOwner() instanceof Player)) ev.setCanceled(true);
        else ie.setItem(s);  /* the stable is gone: plain gear */
    }

    /** a player walking over it: into the hut when there is room, else it stays (a stable that is gone: plain gear) */
    private static void onPickup(net.neoforged.neoforge.event.entity.player.ItemEntityPickupEvent.Pre ev) {
        ItemEntity ie = ev.getItemEntity();
        if (!issued(ie.getItem()) || !(ev.getPlayer() instanceof ServerPlayer p)) return;
        ColonyIssued m = ie.getItem().get(DrekkiData.COLONY_ISSUED.get());
        StableBuilding b = stable(m);
        if (b == null) { ItemStack s = ie.getItem().copy(); s.remove(DrekkiData.COLONY_ISSUED.get()); ie.setItem(s); return; }
        ev.setCanPickup(net.neoforged.neoforge.common.util.TriState.FALSE);
        if (b.getTileEntity() == null) return;
        ItemStack s = ie.getItem().copy();
        if (net.neoforged.neoforge.items.ItemHandlerHelper.insertItemStacked(b.getItemHandlerCap(), s, true).isEmpty()) {
            back(p.server, s, !atHut(m, ie));
            ie.discard();
        }
    }
}
