package dev.frosthaven.ranchercompanion.compat.minecolonies;

import com.minecolonies.api.colony.IColony;
import com.minecolonies.api.colony.IColonyManager;
import com.minecolonies.api.colony.buildings.IBuilding;
import com.minecolonies.api.colony.buildings.ModBuildings;
import com.minecolonies.api.colony.permissions.Action;
import dev.frosthaven.ranchercompanion.entity.DrekkiEntity;
import dev.frosthaven.ranchercompanion.net.ColonyAct;
import dev.frosthaven.ranchercompanion.ranch.ColonyRules;
import dev.frosthaven.ranchercompanion.ranch.ColonyRules.Hut;
import dev.frosthaven.ranchercompanion.ranch.Pairing;
import dev.frosthaven.ranchercompanion.ranch.Ranch;
import dev.frosthaven.ranchercompanion.ranch.Roster;
import dev.frosthaven.ranchercompanion.ranch.Roster.Entry;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;

/**
 * The colony jobs' server side (spec, MineColonies jobs): hiring and dismissing from a hut's Drekki tab, and a sweep
 * that keeps every hired drekki's job valid. Rules (ColonyRules): the job by the hut, the stage and any eye, a home at
 * one of the colony's Drekki Stables with a free job slot (stable/StableJobs), the hut's own cap; any player whose rank may manage huts hires their own drekki and dismisses
 * anyone's (Shane, 2026-11-28).
 */
public final class ColonyJobs {
    private ColonyJobs() {}

    /** a job that stops being valid ends after this long (a hut picked up and placed again, a rank changed back) */
    static final long GRACE = 60 * 20;
    /** the sweep runs this often (ticks) */
    static final int SWEEP = 100;
    private static final Map<UUID, Long> failing = new HashMap<>();
    /** what each one is doing, for the tab (a message key); set by its job's goals */
    static final Map<UUID, String> STATUS = new HashMap<>();

    // ---- MineColonies lookups -------------------------------------------------------------------------------------

    /** the colony whose hut stands at exactly this block (not the colony whose claim covers it: claims can overlap) */
    static IColony colonyAt(ServerLevel level, BlockPos pos) {
        for (IColony c : IColonyManager.getInstance().getColonies(level)) if (hut(c, pos) != null) return c;
        return null;
    }

    /** the Stable tab's Permissions button: the stable's hatchery, or null */
    static BlockPos perms(ServerPlayer p, BlockPos hut) {
        return dev.frosthaven.ranchercompanion.compat.minecolonies.stable.StablePerms.open(p, colonyOfBuilding(p.serverLevel(), hut), hut);
    }

    /** the colony with any building at this spot (a Drekki Stable has no Drekki tab, so colonyAt misses it) */
    static IColony colonyOfBuilding(ServerLevel level, BlockPos pos) {
        for (IColony c : IColonyManager.getInstance().getColonies(level)) if (c.getServerBuildingManager().getBuilding(pos) != null) return c;
        return null;
    }

    static IColony colonyOf(MinecraftServer s, Entry e) {
        return e.post == null ? null : IColonyManager.getInstance().getColonyByDimension(e.colony, e.post.dimension());
    }

    /** the hut at this position with our tab, or null */
    static IBuilding hut(IColony c, BlockPos pos) {
        IBuilding b = c == null ? null : c.getServerBuildingManager().getBuilding(pos);
        return b != null && ColonyCompat.DREKKI != null && b.hasModule(ColonyCompat.DREKKI) && kind(b) != null ? b : null;
    }

    static Hut kind(IBuilding b) {
        var t = b.getBuildingType();
        if (t == ModBuildings.guardTower.get()) return Hut.GUARD_TOWER;
        if (t == ModBuildings.barracksTower.get()) return Hut.BARRACKS_TOWER;
        if (t == ModBuildings.wareHouse.get()) return Hut.WAREHOUSE;
        return null;
    }

    /** built buildings: level 1 or more, any kind but postboxes and stashes (placed, they count at once with no build) */
    static int built(IColony c) {
        int n = 0;
        for (IBuilding b : c.getServerBuildingManager().getBuildings().values()) {
            var t = b.getBuildingType();
            if (b.getBuildingLevel() >= 1 && t != ModBuildings.postBox.get() && t != ModBuildings.stash.get()) n++;
        }
        return n;
    }

    /** the player's rank (never an operator's bypass) may manage huts: hire and assign workers */
    static boolean mayManage(IColony c, UUID player) {
        var perms = c.getPermissions();
        return perms.hasPermission(perms.getRank(player), Action.MANAGE_HUTS);
    }

    static List<Entry> atHut(MinecraftServer s, IColony c, BlockPos pos) {
        List<Entry> l = new ArrayList<>();
        for (Entry e : Ranch.roster(s).inColony(c.getID(), c.getDimension())) if (e.post.pos().equals(pos)) l.add(e);
        return l;
    }

    static int astral(Entry e, boolean second) {
        DrekkiEntity d = Ranch.liveOf(e.id);
        if (d != null) return second ? d.astral2() : d.astral();
        return e.save.getInt(second ? "Astral2" : "Astral");
    }

    // ---- the tab's buttons ------------------------------------------------------------------------------------------

    static void act(ServerPlayer p, ColonyAct a) {
        if (ColonyCompat.DREKKI == null) return;
        if (a.op() == ColonyAct.PERMS) { perms(p, a.hut()); return; }
        IColony c = colonyAt(p.serverLevel(), a.hut());
        IBuilding b = hut(c, a.hut());
        if (b == null) { Ranch.say(p, "colony.no_job"); return; }
        /* the tab opened: its counts sent anew (MineColonies resends a hut's view only when that hut changes) */
        if (a.op() == ColonyAct.REFRESH) {
            DrekkiModule m = b.getModule(ColonyCompat.DREKKI); if (m != null) m.markDirty(); b.markDirty();
            dev.frosthaven.ranchercompanion.net.RowRanks.sendIds(p, a.hut(), atHut(p.server, c, a.hut()).stream().map(e -> e.id).toList());  /* the rows' ranks (optional) */
            dev.frosthaven.ranchercompanion.net.RowCoats.send(p, atHut(p.server, c, a.hut()).stream().map(e -> e.id).toList());  /* and coats, for the Coat sort (optional) */
            return;
        }
        if (a.op() == ColonyAct.RECALL) { recall(p, c, b, a.id()); return; }
        if (!mayManage(c, p.getUUID())) { Ranch.say(p, "colony.no_permission"); return; }
        if (a.op() == ColonyAct.HIRE) hire(p, c, b, a.entity());
        else if (a.op() == ColonyAct.DISMISS) dismiss(p, c, b, a.id());
    }

    /** our two courier services added to a warehouse that has none (built before this mod's couriers): registered with
     *  the colony's request system and put on the warehouse's own list of services (saved with the colony), leaving its
     *  other services and their requests as they are. A MineColonies whose request system differs falls back to
     *  registering the warehouse anew (its open requests handed out again once) */
    static void addServices(IColony c, IBuilding b) {
        String how;
        try {
            /* everything that can fail before anything is registered, so a failure leaves no orphan services */
            var srm = (com.minecolonies.core.colony.requestsystem.management.IStandardRequestManager) c.getRequestManager();
            DrekkiModule m = b.getModule(ColonyCompat.DREKKI);
            var store = srm.getProviderResolverAssignmentDataStore().getAssignments();
            var id = ((com.minecolonies.api.colony.requestsystem.resolver.IRequestResolverProvider) b).getId();
            java.util.List<com.minecolonies.api.colony.requestsystem.token.IToken<?>> all = new java.util.ArrayList<>(store.getOrDefault(id, java.util.List.of()));
            var made = m.createResolvers();
            var tokens = srm.getResolverHandler().registerResolvers(made);
            try {
                all.addAll(tokens);
                store.put(id, all);
            } catch (RuntimeException ex) { for (var r : made) srm.getResolverHandler().removeResolver(r); throw ex; }
            how = "added";
        } catch (RuntimeException | LinkageError ex) {
            c.getRequestManager().onProviderRemovedFromColony(b);
            c.getRequestManager().onProviderAddedToColony(b);
            how = "registered the warehouse anew (" + ex + ")";
        }
        ColonyCompat.LOG.info("[colony jobs] the warehouse at {} of {} took the drekki courier services: {} ({} now)", b.getPosition().toShortString(), c.getName(),
            how, dev.frosthaven.ranchercompanion.compat.minecolonies.couriers.CourierWork.servicesOf(b));
    }

    /** why this player cannot hire this drekki here (a message key and its arguments), or null */
    static Object[] whyNot(ServerPlayer p, IColony c, IBuilding b, DrekkiEntity d) {
        MinecraftServer s = p.server;
        Entry e = d == null || d.drekkiId() == null ? null : Ranch.roster(s).get(d.drekkiId());
        if (e == null || !p.getUUID().equals(d.owner()) || e.holder != null || e.where != Roster.Where.OUT || d.move() != 1) return new Object[]{"colony.not_with_you"};  /* hiring: its owner, with them (not out with someone else) */
        if (d.position().distanceTo(net.minecraft.world.phys.Vec3.atCenterOf(b.getPosition())) > ColonyRules.HIRE_REACH + 0.5) return new Object[]{"colony.too_far"};
        Hut kind = kind(b);
        String why = ColonyRules.why(ColonyRules.role(kind), d.stage(), d.astral(), d.astral2(), d.ghost());
        if (why != null) return new Object[]{why};
        /* a courier carries in its bag (Shane, 2026-11-28): a satchel on a Fledgling, a saddlebag on a Mature (2026-12-07),
           and starts with it empty: it empties its bag into the warehouse */
        String bag = kind == Hut.WAREHOUSE ? ColonyRules.courierBag(d.stage(), d.bagStorage() == null ? 0 : d.bag()) : null;
        if (bag != null) return new Object[]{bag};
        if (kind == Hut.WAREHOUSE && !dev.frosthaven.ranchercompanion.compat.minecolonies.couriers.CourierWork.empty(d.bagStorage())) return new Object[]{"colony.courier_bag_empty"};
        Object[] stable = dev.frosthaven.ranchercompanion.compat.minecolonies.stable.StableJobs.whyNot(s, c, e);  /* its home a stable of this colony, a slot free */
        if (stable != null) return stable;
        if (atHut(s, c, b.getPosition()).size() >= ColonyRules.buildingCap(kind, b.getBuildingLevel())) return new Object[]{"colony.hut_full"};
        return null;
    }

    static void hire(ServerPlayer p, IColony c, IBuilding b, int entity) {
        DrekkiEntity d = p.level().getEntity(entity) instanceof DrekkiEntity x ? x : null;
        Object[] why = whyNot(p, c, b, d);
        if (why != null) { Ranch.say(p, (String) why[0], java.util.Arrays.copyOfRange(why, 1, why.length)); return; }
        int role = ColonyRules.role(kind(b));
        /* a warehouse built before this mod's couriers has none of our services: they are added to it */
        if (role == ColonyRules.COURIER && dev.frosthaven.ranchercompanion.compat.minecolonies.couriers.CourierWork.servicesOf(b) == 0) addServices(c, b);
        dev.frosthaven.ranchercompanion.ranch.Jobs.employColony(d, role, c.getID(), GlobalPos.of(c.getDimension(), b.getPosition().immutable()));
        if (role == ColonyRules.COURIER) dev.frosthaven.ranchercompanion.compat.minecolonies.couriers.CourierWork.hired(d.drekkiId(), p.server);
        Ranch.say(p, role == ColonyRules.GUARD ? "colony.hired_guard" : "colony.hired_courier", Ranch.label(Ranch.roster(p.server).get(d.drekkiId()).save));
    }

    static void dismiss(ServerPlayer p, IColony c, IBuilding b, UUID id) {
        Entry e = Ranch.roster(p.server).get(id);
        if (e == null || e.where != Roster.Where.WORK || e.colony != c.getID() || e.post == null || !e.post.pos().equals(b.getPosition())) return;
        Component name = Ranch.label(e.save);
        dev.frosthaven.ranchercompanion.ranch.Jobs.dismissFromColony(p.server, e, Component.translatable("message.rancher_companion.colony.dismissed_by", name, p.getName(), c.getName()));
        if (!e.owner.equals(p.getUUID())) Ranch.say(p, "colony.dismissed", name);
    }

    /** Recall: a player who may dismiss here (MANAGE_HUTS), or the drekki's owner, brings it to the hut at once and
     *  starts its job's second over (spec, Employed drekki walking, the stuck net and Recall) */
    static void recall(ServerPlayer p, IColony c, IBuilding b, UUID id) {
        Entry e = Ranch.roster(p.server).get(id);
        if (e == null || e.where != Roster.Where.WORK || e.colony != c.getID() || e.post == null || !e.post.pos().equals(b.getPosition())) return;
        if (!mayManage(c, p.getUUID()) && !e.owner.equals(p.getUUID())) { Ranch.say(p, "colony.no_permission"); return; }
        DrekkiEntity d = Ranch.liveOf(id);
        Component name = Ranch.label(e.save);
        if (d == null || d.level() != p.level() || !ColonyWalk.recall(d, e, c, b)) { Ranch.say(p, "colony.recall_failed", name); return; }
        Ranch.say(p, "colony.recalled", name);
    }

    /** the town hall's Drekki list: every drekki at work in the colony, A to Z by name; for its members only */
    static void roster(ServerPlayer p, dev.frosthaven.ranchercompanion.net.ColonyRoster.Ask a) {
        IColony c = IColonyManager.getInstance().getColonyByDimension(a.colony(), p.level().dimension());
        if (c == null || !c.getPermissions().isColonyMember(p)) return;
        List<Entry> all = new ArrayList<>(Ranch.roster(p.server).inColony(c.getID(), c.getDimension()));
        all.sort(DrekkiModule.BY_NAME);
        List<dev.frosthaven.ranchercompanion.net.ColonyRoster.Row> rows = new ArrayList<>();
        for (Entry e : all) {
            IBuilding b = hut(c, e.post.pos());
            String hut = b == null ? "" : kind(b).name().toLowerCase(java.util.Locale.ROOT);
            String owner = p.server.getProfileCache() == null ? "" : p.server.getProfileCache().get(e.owner).map(com.mojang.authlib.GameProfile::getName).orElse("");
            /* health, food and mood as the town hall shows a citizen's: from the live drekki, else its saved record */
            DrekkiEntity d = Ranch.liveOf(e.id);
            var life = d != null ? d.life : new dev.frosthaven.ranchercompanion.life.Life();
            if (d == null && e.save.contains("Life")) dev.frosthaven.ranchercompanion.life.LifeTag.load(life, e.save.getCompound("Life"));
            float health = d != null ? d.getHealth() : e.save.getFloat("Health");
            float max = d != null ? d.getMaxHealth() : (float) dev.frosthaven.ranchercompanion.life.Vitals.maxHealth(Pairing.stage(e), life);
            rows.add(new dev.frosthaven.ranchercompanion.net.ColonyRoster.Row(e.id, Ranch.label(e.save), owner, e.role, hut, e.post.pos(),
                STATUS.getOrDefault(e.id, "colony.status.on_duty"), health, max, (float) life.food, (int) Math.round(life.mood)));
        }
        int[] k = dev.frosthaven.ranchercompanion.compat.minecolonies.stable.StableJobs.counts(p.server, c);  /* stables, their slots, hired from them */
        if (Ranch.takes(p, dev.frosthaven.ranchercompanion.net.ColonyRoster.TYPE))
            net.neoforged.neoforge.network.PacketDistributor.sendToPlayer(p, new dev.frosthaven.ranchercompanion.net.ColonyRoster(c.getName(), k[0],
                k[2], k[1], rows));
        dev.frosthaven.ranchercompanion.net.RowCoats.send(p, all.stream().map(e -> e.id).toList());  /* coats, for the Coat sort (optional) */
    }

    // ---- hooks from the roster --------------------------------------------------------------------------------------

    /** the hut's tab shows its hired list anew */
    static void changed(Entry e) {
        if (e == null || e.post == null) return;
        var server = net.neoforged.neoforge.server.ServerLifecycleHooks.getCurrentServer();
        if (server == null) return;
        IBuilding b = hut(colonyOf(server, e), e.post.pos());
        if (b != null) { DrekkiModule m = b.getModule(ColonyCompat.DREKKI); if (m != null) m.markDirty(); b.markDirty(); }
    }

    /** a drekki leaves its colony job: its requests and its load go back (couriers; nothing for guards yet) */
    static void release(Entry e) {
        dev.frosthaven.ranchercompanion.compat.minecolonies.stable.IssuedGear.jobEnded(e);  /* colony gear back into its stable (Phase 3 review, finding 2) */
        if (e.role == ColonyRules.COURIER) {
            var server = net.neoforged.neoforge.server.ServerLifecycleHooks.getCurrentServer();
            IColony c = server == null ? null : colonyOf(server, e);
            dev.frosthaven.ranchercompanion.compat.minecolonies.couriers.CourierWork.release(e, c, c == null || e.post == null ? null : hut(c, e.post.pos()));
        }
        STATUS.remove(e.id);
        ColonyGuards.STATES.remove(e.id);
        ColonyWalk.forget(e.id);
        DrekkiEntity d = Ranch.liveOf(e.id);
        if (d != null) { d.setSleepingLoop(false); d.setTarget(null); d.closeJobDoors(); d.getNavigation().stop(); }
        failing.remove(e.id);
    }

    /** once a second at work: its job's work (guards: ColonyGuards); without its colony or hut it waits by the hut
     *  spot until the sweep ends the job */
    static void work(DrekkiEntity d) {
        Entry e = Ranch.roster(d.getServer()).get(d.drekkiId());
        if (e == null || e.post == null || !e.post.dimension().equals(d.level().dimension())) return;
        IColony c = colonyOf(d.getServer(), e);
        IBuilding b = hut(c, e.post.pos());
        if (b != null && (e.role == ColonyRules.GUARD || e.role == ColonyRules.COURIER)) {
            ColonyWalk.begin(d);
            if (e.role == ColonyRules.GUARD) ColonyGuards.work(d, e, c, b);
            else dev.frosthaven.ranchercompanion.compat.minecolonies.couriers.CourierWork.work(d, e, c, b);
            if (d.isAlive() && Ranch.liveOf(e.id) == d) ColonyWalk.check(d, e, c, b);  /* the stuck net */
            return;
        }
        BlockPos at = e.post.pos();
        if (d.blockPosition().distSqr(at) > 12 * 12 && d.getNavigation().isDone()) d.getNavigation().moveTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5, 1.0);
        STATUS.putIfAbsent(e.id, "colony.status.on_duty");
    }

    /** a colony drekki's meal from the hut it works at, as a citizen takes food from its work hut: a courier from its
     *  warehouse, a guard from its tower, and a barracks tower's guard from the barracks too (Shane, 2026-12-04). One item
     *  of its diet, never one the hut holds for a request in progress (MineColonies' own reservedStacksExcluding, the
     *  list its warehouse hands out by) or for a queued delivery */
    static net.minecraft.world.item.ItemStack food(DrekkiEntity d) {
        Entry e = d.drekkiId() == null ? null : Ranch.roster(d.getServer()).get(d.drekkiId());
        IColony c = e == null ? null : colonyOf(d.getServer(), e);
        IBuilding post = c == null ? null : c.getServerBuildingManager().getBuilding(e.post.pos());
        if (post == null) return net.minecraft.world.item.ItemStack.EMPTY;
        java.util.List<IBuilding> huts = new java.util.ArrayList<>(java.util.List.of(post));
        IBuilding parent = post.hasParent() ? c.getServerBuildingManager().getBuilding(post.getParent()) : null;
        if (parent != null) huts.add(parent);
        for (IBuilding b : huts) {
            if (b.getBuildingLevel() < 1) continue;
            var h = b.getItemHandlerCap();
            if (h == null) continue;
            java.util.Map<com.minecolonies.api.crafting.ItemStorage, Integer> reserved;
            try { reserved = b.reservedStacksExcluding(null); } catch (RuntimeException ex) { reserved = java.util.Map.of(); }
            var promised = dev.frosthaven.ranchercompanion.compat.minecolonies.couriers.CourierWork.promised(c, b);
            citizenPromised(c, b).forEach((item, n) -> promised.merge(item, n, Integer::sum));
            for (int i = 0; i < h.getSlots(); i++) {
                var in = h.getStackInSlot(i);
                if (in.isEmpty() || !dev.frosthaven.ranchercompanion.life.Vitals.eats(d, in)) continue;
                int held = reserved.getOrDefault(new com.minecolonies.api.crafting.ItemStorage(in), 0) + promised.getOrDefault(in.getItem(), 0);
                if (held > 0 && total(h, in) <= held) continue;  /* all of it promised: to the building's own needs or a queued delivery */
                var one = h.extractItem(i, 1, false);
                if (!one.isEmpty()) { b.markDirty(); return one; }
            }
        }
        return net.minecraft.world.item.ItemStack.EMPTY;
    }

    /** what the warehouse's citizen couriers' queued deliveries will fetch (MineColonies' warehouse request queue; read
     *  only, and nothing when a MineColonies update moves it) */
    static java.util.Map<net.minecraft.world.item.Item, Integer> citizenPromised(IColony c, IBuilding warehouse) {
        java.util.Map<net.minecraft.world.item.Item, Integer> m = new java.util.HashMap<>();
        try {
            var producer = com.minecolonies.api.colony.buildings.registry.BuildingEntry.getProducer("warehouse_request_queue");
            if (producer == null || !warehouse.hasModule(producer)) return m;
            if (!(warehouse.getModule(producer) instanceof com.minecolonies.core.colony.buildings.modules.WarehouseRequestQueueModule q)) return m;
            for (var tok : q.getMutableRequestList()) {
                var r = c.getRequestManager().getRequestForToken(tok);
                if (r != null && r.getRequest() instanceof com.minecolonies.api.colony.requestsystem.requestable.deliveryman.Delivery dl)
                    m.merge(dl.getStack().getItem(), dl.getStack().getCount(), Integer::sum);
            }
        } catch (RuntimeException | LinkageError ex) { /* moved in an update: our own queue still counts */ }
        return m;
    }

    private static int total(net.neoforged.neoforge.items.IItemHandler h, net.minecraft.world.item.ItemStack like) {
        int n = 0;
        for (int i = 0; i < h.getSlots(); i++) if (net.minecraft.world.item.ItemStack.isSameItemSameComponents(h.getStackInSlot(i), like)) n += h.getStackInSlot(i).getCount();
        return n;
    }

    // ---- the sweep: every hired drekki's job still holds --------------------------------------------------------------

    /** the server stopped: nothing of this game stays for the next (a single-player world opened again) */
    static void onStopped(net.neoforged.neoforge.event.server.ServerStoppedEvent ev) {
        failing.clear(); STATUS.clear(); ColonyWalk.clear();
        CitizenPets.clear();
        ColonyGuards.clear();
        dev.frosthaven.ranchercompanion.compat.minecolonies.couriers.CourierWork.clear();
    }

    static void onServerTick(net.neoforged.neoforge.event.tick.ServerTickEvent.Post ev) {
        MinecraftServer s = ev.getServer();
        if (s.getTickCount() % 20 == 11) CitizenPets.attach(s);
        if (s.getTickCount() % SWEEP != 0) return;
        sweep(s, s.getTickCount());
    }

    /** checks each hired drekki: its colony, its hut, its hirer's... owner's rank, its stage and eyes, the colony's limit
     *  and the hut's cap (the newest hires over a limit). One that fails for GRACE in a row is dismissed home */
    static void sweep(MinecraftServer s, long now) {
        Roster r = Ranch.roster(s);
        Map<IColony, List<Entry>> byColony = new HashMap<>();
        Map<UUID, String> verdict = new HashMap<>();
        for (Entry e : r.inColonies()) {
            String why = null;
            IColony c = colonyOf(s, e);
            IBuilding b = hut(c, e.post == null ? BlockPos.ZERO : e.post.pos());
            if (c == null) why = "colony.gone";
            else if (b == null) why = "colony.hut_gone";
            else if (!mayManage(c, e.owner)) why = "colony.rank_lost";
            else why = ColonyRules.why(e.role, Pairing.stage(e), astral(e, false), astral(e, true), Pairing.ghost(e));
            if (why == null) byColony.computeIfAbsent(c, k -> new ArrayList<>()).add(e);
            verdict.put(e.id, why);
        }
        /* over a limit: the newest go (one verdict per drekki, so a failing one's grace runs from its first failing sweep) */
        for (var en : byColony.entrySet()) {
            IColony c = en.getKey();
            List<Entry> l = en.getValue();
            l.sort(Comparator.comparingLong((Entry e) -> e.hiredAt));
            Map<BlockPos, Integer> perHut = new HashMap<>();
            for (Entry e : l) {
                IBuilding b = hut(c, e.post.pos());
                int n = perHut.merge(e.post.pos(), 1, Integer::sum);
                if (n > ColonyRules.buildingCap(kind(b), b.getBuildingLevel())) verdict.put(e.id, "colony.over_hut");
            }
            dev.frosthaven.ranchercompanion.compat.minecolonies.stable.StableJobs.verdicts(s, c, l, verdict);  /* a stable's slots */
        }
        for (Entry e : List.copyOf(r.inColonies())) judge(s, e, verdict.get(e.id), now);
        for (IColony c : IColonyManager.getInstance().getAllColonies()) happiness(r, c);
        failing.keySet().removeIf(id -> { Entry e = r.get(id); return e == null || e.where != Roster.Where.WORK; });
    }

    /** the "Drekki Companions" line of every citizen's happiness (Shane, 2026-11-28): neutral (1) with no drekki at
     *  work in the colony, up by 0.1 per drekki to 1.3, at weight 1 (security's is 4, food's 3): at most about +0.2 of
     *  the colony's happiness. A plain value MineColonies saves with the citizen, set again here when it changes, so a
     *  world without this mod keeps only a number */
    public static final String HAPPINESS = "drekki";

    public static double happinessValue(int drekki) { return 1 + Math.min(0.3, 0.1 * drekki); }

    static void happiness(Roster r, IColony c) {
        int n = r.inColony(c.getID(), c.getDimension()).size();
        double v = happinessValue(n);
        for (var data : c.getCitizenManager().getCitizens()) {
            var h = data.getCitizenHappinessHandler();
            var m = h.getModifier(HAPPINESS);
            if (m == null && n == 0) continue;
            if (m != null && Math.abs(m.getFactor(data) - v) < 1e-6) continue;
            h.addModifier(new com.minecolonies.api.entity.citizen.happiness.StaticHappinessModifier(HAPPINESS, 1.0,
                new com.minecolonies.api.entity.citizen.happiness.StaticHappinessSupplier(v)));
            data.markDirty(20);
        }
    }

    private static void judge(MinecraftServer s, Entry e, String why, long now) {
        if (why == null) { failing.remove(e.id); return; }
        long since = failing.computeIfAbsent(e.id, k -> now);
        if (now - since < GRACE) return;
        failing.remove(e.id);
        dev.frosthaven.ranchercompanion.ranch.Jobs.dismissFromColony(s, e, Component.translatable("message.rancher_companion." + why + ".ended", Ranch.label(e.save)));
    }
}
