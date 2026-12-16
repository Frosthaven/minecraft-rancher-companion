package dev.frosthaven.ranchercompanion.compat.minecolonies.couriers;

import com.minecolonies.api.colony.IColony;
import com.minecolonies.api.colony.buildings.IBuilding;
import com.minecolonies.api.colony.requestsystem.manager.IRequestManager;
import com.minecolonies.api.colony.requestsystem.request.IRequest;
import com.minecolonies.api.colony.requestsystem.request.RequestState;
import com.minecolonies.api.colony.requestsystem.requestable.deliveryman.Delivery;
import com.minecolonies.api.colony.requestsystem.requestable.deliveryman.Pickup;
import com.minecolonies.api.colony.requestsystem.token.IToken;
import com.minecolonies.api.crafting.ItemStorage;
import dev.frosthaven.ranchercompanion.entity.Beds;
import dev.frosthaven.ranchercompanion.entity.DrekkiEntity;
import dev.frosthaven.ranchercompanion.ranch.ColonyRules;
import dev.frosthaven.ranchercompanion.ranch.Hatcheries;
import dev.frosthaven.ranchercompanion.ranch.Ranch;
import dev.frosthaven.ranchercompanion.ranch.Roster;
import dev.frosthaven.ranchercompanion.ranch.Roster.Entry;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.BiConsumer;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.items.IItemHandler;
import net.neoforged.neoforge.items.ItemHandlerHelper;

/**
 * A drekki courier's day (spec, MineColonies jobs: Couriers), as MineColonies' couriers do it: it takes the best request
 * of its warehouse's queue (MineColonies' priority, the nearest, the oldest), and
 * <ul>
 * <li>Delivery: fetches the stack from the rack the request names (or the warehouse's racks), brings it to the hut and
 *     puts in what fits (the rest back to the warehouse); RESOLVED, or FAILED when nothing was there to take;</li>
 * <li>Pickup: takes from the hut what the hut does not keep (MineColonies' own buildingRequiresCertainAmountOfItem),
 *     RESOLVED, and empties its load into the warehouse.</li>
 * </ul>
 * It carries in the satchel or saddlebag it wears (Shane, 2026-11-28): its load is the bag's contents, which its owner can
 * open, and which stay in the bag when it is hired or dismissed. Without a bag it takes no requests.
 * At night it finishes the task in hand, empties its load and sleeps on the nearest free Straw Bedding within 50 blocks
 * of the warehouse inside the colony and outside any hatchery's pen, else by the warehouse. A task it cannot finish in
 * 5 minutes goes back to the queue.
 */
public final class CourierWork {
    private CourierWork() {}

    static final int REACH = 4, BED_RANGE = 50;
    /** it hands over, takes or empties from this far (a walk that cannot get nearer than its slack works from there; the
     *  slack is this same number, ColonyCompat: 2026-12-09, her warehouse let a drekki no nearer than 4.1 blocks) */
    public static final int WORK = 5;
    /** MineColonies' own distance for work inside a building (EntityNavigationUtils.WOKR_IN_BUILDING_DIST) */
    static final int IN_BUILDING = 7;

    /** near enough to work there: within WORK blocks, or inside that building's walls (its corners) within
     *  MineColonies' work-in-building distance, as its citizens are (2026-12-09: her warehouse's hut block has no
     *  standing spot within 5) */
    static boolean at(DrekkiEntity d, BlockPos p, IBuilding b) {
        double ds = d.blockPosition().distSqr(p);
        if (ds <= WORK * WORK) return true;
        try { return b != null && ds <= IN_BUILDING * IN_BUILDING && b.isInBuilding(d.blockPosition()); }
        catch (RuntimeException ex) { return false; }
    }
    static final long TASK_LIMIT = 5 * 60 * 20;
    /** a drekki's task: the request, Pickup or Delivery, and which leg it is on (0 to the rack, 1 to the hut) */
    static final class Task { IToken<?> token; boolean pickup; int leg; BlockPos start, target; ItemStack want = ItemStack.EMPTY; long since; }
    public static final Map<UUID, Task> TASKS = new HashMap<>();
    /** GameTests share one level's clock: a test marks its courier as at night here */
    public static final Set<UUID> NIGHT_FOR_TESTS = new HashSet<>();
    public static final Map<UUID, BlockPos> BEDS = new HashMap<>();
    private static final Map<UUID, int[]> BED_TRIES = new HashMap<>();
    /** set by ColonyJobs: a drekki's status for the tab */
    public static BiConsumer<UUID, String> status = (id, s) -> {};
    /** set by ColonyJobs: walk there (ColonyGuards.walk) */
    public static WalkTo walk = (d, to, reach, speed) -> {};
    public interface WalkTo { void go(DrekkiEntity d, BlockPos to, int reach, double speed); }

    static List<DrekkiCourierResolver<?>> resolvers(IBuilding warehouse) {
        List<DrekkiCourierResolver<?>> l = new ArrayList<>();
        for (var r : warehouse.getResolvers()) if (r instanceof DrekkiCourierResolver<?> c) l.add(c);
        return l;
    }

    /** how many of our courier services this warehouse has (2 once it has them) */
    public static int servicesOf(IBuilding warehouse) { return resolvers(warehouse).size(); }

    /** drekki couriers hired at this warehouse */
    static int couriers(IColony c, BlockPos warehouse) {
        var server = net.neoforged.neoforge.server.ServerLifecycleHooks.getCurrentServer();
        if (server == null) return 0;
        int n = 0;
        for (Entry e : Ranch.roster(server).inColony(c.getID(), c.getDimension())) if (e.role == ColonyRules.COURIER && e.post.pos().equals(warehouse)) n++;
        return n;
    }

    /** couriers of this warehouse at work now: loaded, seen working within the last minute and not stuck with a load the
     *  full warehouse refuses. Only while there is one does the service take new requests (an unloaded or stuck courier
     *  leaves them to the colony's other couriers, as MineColonies fails an inactive courier's requests back) */
    static int working(IColony c, BlockPos warehouse) {
        var server = net.neoforged.neoforge.server.ServerLifecycleHooks.getCurrentServer();
        if (server == null) return 0;
        long now = server.getTickCount();
        int n = 0;
        for (Entry e : Ranch.roster(server).inColony(c.getID(), c.getDimension()))
            if (e.role == ColonyRules.COURIER && e.post.pos().equals(warehouse) && Ranch.liveOf(e.id) != null && Ranch.liveOf(e.id).bagStorage() != null
                && now - SEEN.getOrDefault(e.id, Long.MIN_VALUE / 2) < 1200 && STUCK.getOrDefault(e.id, 0) < 30) n++;
        return n;
    }

    /** the server tick each courier last worked, and how many seconds in a row its load found no room in the warehouse */
    static final Map<UUID, Long> SEEN = new HashMap<>();
    static final Map<UUID, Integer> STUCK = new HashMap<>();

    /** just hired: at work from now (its first work tick may be a second away) */
    public static void hired(UUID id, net.minecraft.server.MinecraftServer s) { SEEN.put(id, (long) s.getTickCount()); }

    /** the warehouse has citizen couriers (MineColonies' own hasCouriers: its courier module's assigned citizens) */
    public static boolean citizenCouriers(IBuilding warehouse) {
        try {
            var producer = com.minecolonies.api.colony.buildings.registry.BuildingEntry.getProducer("warehouse_couriers");
            return producer != null && warehouse.hasModule(producer)
                && warehouse.getModule(producer) instanceof com.minecolonies.api.colony.buildings.modules.IAssignsCitizen a && !a.getAssignedCitizen().isEmpty();
        } catch (RuntimeException | LinkageError ex) { return false; }
    }

    /** the service takes a request: with citizen couriers to fall back on, only while a drekki courier is at work now;
     *  with none, while any drekki courier is hired here (as MineColonies' own rule), so a request never falls through to
     *  the player resolver during a restart or an unloaded spell */
    static boolean takes(IColony c, BlockPos warehousePos, IBuilding warehouse) {
        return citizenCouriers(warehouse) ? working(c, warehousePos) > 0 : couriers(c, warehousePos) > 0;
    }

    /** a warehouse's colony tick: with citizen couriers there, drekki couriers hired and every one seen working before but
     *  not for a minute (unloaded, stuck), its queued requests go to the citizens rather than wait. A courier not seen
     *  since the start (a restart) is not judged: it may not have ticked yet */
    public static void idle(IColony c, IBuilding warehouse) {
        if (!citizenCouriers(warehouse) || couriers(c, warehouse.getPosition()) == 0 || working(c, warehouse.getPosition()) > 0) return;
        var server = net.neoforged.neoforge.server.ServerLifecycleHooks.getCurrentServer();
        for (Entry e : Ranch.roster(server).inColony(c.getID(), c.getDimension()))
            if (e.role == ColonyRules.COURIER && e.post.pos().equals(warehouse.getPosition()) && !SEEN.containsKey(e.id)) return;
        for (var r : resolvers(warehouse)) {
            List<IToken<?>> ours = List.of(r.getId());
            for (IToken<?> tok : List.copyOf(r.queue)) {
                r.queue.remove(tok);
                try { c.getRequestManager().reassignRequest(tok, ours); } catch (IllegalArgumentException ignored) {}
            }
        }
    }

    /** how many of each item the warehouse's queued drekki deliveries will fetch (a colony drekki's meal leaves those) */
    public static Map<net.minecraft.world.item.Item, Integer> promised(IColony c, IBuilding warehouse) {
        Map<net.minecraft.world.item.Item, Integer> m = new HashMap<>();
        for (var r : resolvers(warehouse)) for (IToken<?> tok : r.queue) {
            IRequest<?> q = request(c.getRequestManager(), tok);
            if (q != null && q.getRequest() instanceof Delivery dl) m.merge(dl.getStack().getItem(), dl.getStack().getCount(), Integer::sum);
        }
        return m;
    }

    /** the server stopped: nothing of this game stays for the next */
    public static void clear() { TASKS.clear(); BEDS.clear(); BED_TRIES.clear(); SEEN.clear(); STUCK.clear(); NIGHT_FOR_TESTS.clear(); }

    /** the colony cancelled a request: whoever had it drops it (its load goes back to the warehouse) */
    static void cancelled(IToken<?> token) { TASKS.values().removeIf(t -> t.token.equals(token)); }

    private static IRequest<?> request(IRequestManager m, IToken<?> t) {
        try { return m.getRequestForToken(t); } catch (IllegalArgumentException ex) { return null; }
    }

    private static IItemHandler handlerAt(ServerLevel l, BlockPos p) {
        return l.isLoaded(p) ? l.getCapability(Capabilities.ItemHandler.BLOCK, p, null) : null;
    }

    /** the old 0.9.2 load on the record (before couriers carried in their bags) */
    static List<ItemStack> cargo(DrekkiEntity d, Entry e) {
        List<ItemStack> l = new ArrayList<>();
        for (Tag t : e.cargo) ItemStack.parse(d.registryAccess(), t).ifPresent(l::add);
        return l;
    }

    static void setCargo(DrekkiEntity d, Entry e, List<ItemStack> l) {
        ListTag t = new ListTag();
        for (ItemStack s : l) if (!s.isEmpty()) t.add(s.save(d.registryAccess(), new CompoundTag()));
        e.cargo = t;
        Ranch.roster(d.getServer()).setDirty();
    }

    /** what did not fit, after putting the stacks into a handler */
    static List<ItemStack> putInto(IItemHandler h, List<ItemStack> l) {
        List<ItemStack> rest = new ArrayList<>();
        for (ItemStack s : l) {
            ItemStack left = h == null ? s : ItemHandlerHelper.insertItemStacked(h, s.copy(), false);
            if (!left.isEmpty()) rest.add(left);
        }
        return rest;
    }

    public static boolean empty(IItemHandler bag) {
        for (int i = 0; i < bag.getSlots(); i++) if (!bag.getStackInSlot(i).isEmpty()) return false;
        return true;
    }

    /** from a slot into the bag, at most this many and only what the bag takes; what was moved */
    static ItemStack intoBag(IItemHandler from, int slot, int amount, IItemHandler bag) {
        ItemStack peek = from.extractItem(slot, amount, true);
        if (peek.isEmpty()) return ItemStack.EMPTY;
        int fits = peek.getCount() - ItemHandlerHelper.insertItemStacked(bag, peek.copy(), true).getCount();
        if (fits <= 0) return ItemStack.EMPTY;
        ItemStack out = from.extractItem(slot, fits, false);
        ItemStack back = ItemHandlerHelper.insertItemStacked(bag, out.copy(), false);
        if (!back.isEmpty()) ItemHandlerHelper.insertItemStacked(from, back, false);  /* never lost */
        return out;
    }

    /** from the bag into a handler: these stacks, as much as it takes, at most {@code max} items; how many moved */
    static int outOfBag(IItemHandler bag, IItemHandler to, java.util.function.Predicate<ItemStack> which, int max) {
        int moved = 0;
        for (int i = 0; i < bag.getSlots() && moved < max; i++) {
            ItemStack in = bag.getStackInSlot(i);
            if (in.isEmpty() || !which.test(in)) continue;
            ItemStack peek = bag.extractItem(i, Math.min(in.getCount(), max - moved), true);
            int fits = peek.getCount() - ItemHandlerHelper.insertItemStacked(to, peek.copy(), true).getCount();
            if (fits <= 0) continue;
            ItemStack out = bag.extractItem(i, fits, false);
            ItemStack back = ItemHandlerHelper.insertItemStacked(to, out, false);
            if (!back.isEmpty()) ItemHandlerHelper.insertItemStacked(bag, back, false);
            moved += fits - back.getCount();
        }
        return moved;
    }

    private static void finish(IColony c, IBuilding warehouse, Task t, RequestState state) {
        for (var r : resolvers(warehouse)) r.queue.remove(t.token);
        try { c.getRequestManager().updateRequestState(t.token, state); } catch (IllegalArgumentException ignored) {}
    }

    // ---- once a second at work ----------------------------------------------------------------------------------------

    public static void work(DrekkiEntity d, Entry e, IColony c, IBuilding warehouse) {
        ServerLevel l = (ServerLevel) d.level();
        BlockPos home = warehouse.getPosition();
        IItemHandler bag = d.bagStorage();
        /* a load from 0.9.2 (on the record): into the warehouse first */
        if (!e.cargo.isEmpty()) { emptyCargo(d, e, warehouse); return; }
        /* it carries in its bag (Shane, 2026-11-28): without one it waits by the warehouse and takes no requests */
        if (bag == null) { TASKS.remove(e.id); status.accept(e.id, "colony.status.no_bag"); walk.go(d, home, 6, 1.0); return; }
        SEEN.put(e.id, (long) l.getServer().getTickCount());
        Task t = TASKS.get(e.id);
        if (t != null && l.getGameTime() - t.since > TASK_LIMIT) { TASKS.remove(e.id); t = null; }  /* stays in the queue for another try */
        boolean night = l.isNight() || NIGHT_FOR_TESTS.contains(e.id);
        if (t == null && !empty(bag)) { emptyAt(d, e, warehouse, bag); return; }
        if (t == null && night) { sleep(d, e, c, home, l); return; }
        if (d.isSleepingLoop()) { d.setSleepingLoop(false); Beds.release(d); BEDS.remove(e.id); }
        if (t == null) t = pick(d, e, c, warehouse, l);
        if (t == null) { status.accept(e.id, "colony.status.waiting"); walk.go(d, home, 6, 1.0); return; }
        IRequest<?> r = request(c.getRequestManager(), t.token);
        if (r == null || r.getState() != RequestState.IN_PROGRESS && r.getState() != RequestState.ASSIGNED) { TASKS.remove(e.id); return; }
        if (t.pickup) pickup(d, e, c, warehouse, t, l, bag);
        else deliver(d, e, c, warehouse, t, l, bag);
    }
    /** the queue's best request no other drekki has: MineColonies' priority first, then nearer, then older */
    private static Task pick(DrekkiEntity d, Entry e, IColony c, IBuilding warehouse, ServerLevel l) {
        /* a claim counts only while its drekki is loaded: one that unloaded mid-task (its chunk, a restart) leaves the request
           to the others, as MineColonies fails an inactive courier's requests back to the colony */
        TASKS.entrySet().removeIf(en -> Ranch.liveOf(en.getKey()) == null);
        Set<IToken<?>> busy = new HashSet<>();
        for (Task o : TASKS.values()) busy.add(o.token);
        Task best = null;
        double bestScore = -Double.MAX_VALUE;
        for (var res : resolvers(warehouse)) {
            int age = 0;
            for (IToken<?> tok : List.copyOf(res.queue)) {
                age++;
                if (busy.contains(tok)) continue;
                IRequest<?> r = request(c.getRequestManager(), tok);
                /* gone, or no longer open (resolved, cancelled, overruled elsewhere): out of the queue, never picked again */
                if (r == null || r.getState() != RequestState.IN_PROGRESS && r.getState() != RequestState.ASSIGNED) { res.queue.remove(tok); continue; }
                Task t = new Task();
                t.token = tok;
                if (r.getRequest() instanceof Delivery dl) {
                    t.start = dl.getStart().getInDimensionLocation(); t.target = dl.getTarget().getInDimensionLocation(); t.want = dl.getStack().copy();
                } else if (r.getRequest() instanceof Pickup) {
                    t.pickup = true; t.leg = 1; t.target = r.getRequester().getLocation().getInDimensionLocation();
                } else continue;
                if (!l.isPositionEntityTicking(t.target) || t.start != null && !l.isPositionEntityTicking(t.start)) continue;
                double score = DrekkiCourierResolver.priority(r) * 10 - Math.sqrt(t.target.distSqr(d.blockPosition())) - age;
                if (score > bestScore) { bestScore = score; best = t; }
            }
        }
        if (best != null) { best.since = l.getGameTime(); TASKS.put(e.id, best); }
        return best;
    }

    private static void deliver(DrekkiEntity d, Entry e, IColony c, IBuilding warehouse, Task t, ServerLevel l, IItemHandler bag) {
        if (t.leg == 0) {
            status.accept(e.id, "colony.status.fetching");
            if (!at(d, t.start, warehouse)) { walk.go(d, t.start, REACH - 1, 1.0); return; }
            int want = t.want.getCount(), got = 0;
            for (IItemHandler h : new IItemHandler[]{handlerAt(l, t.start), warehouse.getItemHandlerCap()}) {
                if (h == null) continue;
                for (int i = 0; i < h.getSlots() && got < want; i++)
                    if (ItemStack.isSameItemSameComponents(h.getStackInSlot(i), t.want)) got += intoBag(h, i, want - got, bag).getCount();
            }
            if (got == 0) {  /* nothing there, or no room in its bag: as MineColonies' courier, the request fails back */
                finish(c, warehouse, t, RequestState.FAILED); TASKS.remove(e.id); return;
            }
            Ranch.touch(d);
            t.leg = 1;
            return;
        }
        status.accept(e.id, "colony.status.delivering");
        IBuilding hut = c.getServerBuildingManager().getBuilding(t.target);
        if (!at(d, t.target, hut)) { walk.go(d, t.target, REACH - 1, 1.0); return; }
        IItemHandler h = hut != null ? hut.getItemHandlerCap() : handlerAt(l, t.target);
        if (h != null) outOfBag(bag, h, s -> ItemStack.isSameItemSameComponents(s, t.want), t.want.getCount());
        Ranch.touch(d);
        finish(c, warehouse, t, RequestState.RESOLVED);  /* as MineColonies' couriers: resolved; a full hut's rest goes back */
        TASKS.remove(e.id);
    }

    private static void pickup(DrekkiEntity d, Entry e, IColony c, IBuilding warehouse, Task t, ServerLevel l, IItemHandler bag) {
        status.accept(e.id, "colony.status.picking_up");
        IBuilding hut = c.getServerBuildingManager().getBuilding(t.target);
        if (hut == null) { finish(c, warehouse, t, RequestState.FAILED); TASKS.remove(e.id); return; }
        if (!at(d, t.target, hut)) { walk.go(d, t.target, REACH - 1, 1.0); return; }
        IItemHandler h = hut.getItemHandlerCap();
        List<ItemStorage> kept = new ArrayList<>();
        if (h != null) for (int i = 0; i < h.getSlots(); i++) {
            ItemStack in = h.getStackInSlot(i);
            if (in.isEmpty()) continue;
            int take = hut.buildingRequiresCertainAmountOfItem(in, kept, false);
            if (take > 0) intoBag(h, i, take, bag);  /* as much as its bag takes */
        }
        hut.markDirty();
        Ranch.touch(d);
        finish(c, warehouse, t, RequestState.RESOLVED);
        TASKS.remove(e.id);
    }

    /** walks to the warehouse and empties its bag into it; what does not fit stays in the bag */
    static void emptyAt(DrekkiEntity d, Entry e, IBuilding warehouse, IItemHandler bag) {
        status.accept(e.id, "colony.status.returning");
        BlockPos home = warehouse.getPosition();
        if (!at(d, home, warehouse)) { walk.go(d, home, REACH - 1, 1.0); return; }
        IItemHandler w = warehouse.getItemHandlerCap();
        if (w != null) outOfBag(bag, w, s -> true, Integer.MAX_VALUE);
        Ranch.touch(d);
        if (empty(bag)) STUCK.remove(e.id);
        else { STUCK.merge(e.id, 1, Integer::sum); status.accept(e.id, "colony.status.warehouse_full"); }
    }

    /** a 0.9.2 load on the record: walked to the warehouse and put in */
    static void emptyCargo(DrekkiEntity d, Entry e, IBuilding warehouse) {
        status.accept(e.id, "colony.status.returning");
        BlockPos home = warehouse.getPosition();
        if (!at(d, home, warehouse)) { walk.go(d, home, REACH - 1, 1.0); return; }
        setCargo(d, e, putInto(warehouse.getItemHandlerCap(), cargo(d, e)));
    }

    /** a bed for the night by the warehouse: free Straw Bedding within 50 blocks, inside the colony, not in a pen */
    private static void sleep(DrekkiEntity d, Entry e, IColony c, BlockPos home, ServerLevel l) {
        status.accept(e.id, "colony.status.sleeping");
        BlockPos bed = BEDS.get(e.id);
        if (bed != null && !bed.equals(home) && Beds.reservedOther(d, bed)) {  /* a mail courier was hired onto it: another one */
            Beds.release(d); BEDS.remove(e.id); d.setSleepingLoop(false); bed = null;
        }
        if (bed == null) {
            List<BlockPos> beds = new ArrayList<>();
            Set<Long> pens = penBeds(l, home);
            for (BlockPos b : dev.frosthaven.ranchercompanion.trail.Trails.get(l).bedsNear(home, BED_RANGE))
                if (c.isCoordInColony(l, b) && !pens.contains(b.asLong()) && l.isPositionEntityTicking(b)) beds.add(b);
            bed = beds.isEmpty() ? null : Beds.pick(d, beds, List.of());
            BEDS.put(e.id, bed == null ? home : bed);
            BED_TRIES.put(e.id, new int[1]);
            if (bed == null) bed = home;
        }
        if (bed.equals(home)) {  /* no bed: by the warehouse */
            if (d.blockPosition().distSqr(home) > 9) walk.go(d, home, 2, 1.0);
            else if (!d.isSleepingLoop()) { d.getNavigation().stop(); d.setSleepingLoop(true); }
            return;
        }
        /* once a second: walk to it, settle onto it within 2.5 blocks (as the pen's sleepers do at the end), and after a
           minute without getting there, sleep by the warehouse instead */
        if (d.isSleepingLoop()) return;
        double dx = bed.getX() + 0.5 - d.getX(), dz = bed.getZ() + 0.5 - d.getZ();
        if (dx * dx + dz * dz < 2.5 * 2.5 && Math.abs(bed.getY() - d.getY()) < 1.5) {  /* as Beds.approach: a Mature stops short of a bed center */
            d.getNavigation().stop();
            d.moveTo(bed.getX() + 0.5, bed.getY(), bed.getZ() + 0.5, d.getYRot(), d.getXRot());
            d.setSleepingLoop(true);
            return;
        }
        int[] tries = BED_TRIES.get(e.id);
        if (++tries[0] > 60) { BEDS.put(e.id, home); Beds.release(d); return; }
        if (d.getNavigation().isDone() || tries[0] % 5 == 0) d.getNavigation().moveTo(bed.getX() + 0.5, bed.getY(), bed.getZ() + 0.5, 0.8);
    }

    /** every hatchery pen's bedding near the warehouse: never a courier's */
    private static Set<Long> penBeds(ServerLevel l, BlockPos at) {
        Set<Long> out = new HashSet<>();
        for (Hatcheries.Site s : Hatcheries.get(l.getServer()).all()) {
            if (!s.pos.dimension().equals(l.dimension()) || s.pos.pos().distSqr(at) > 128 * 128 || !l.isLoaded(s.pos.pos())) continue;
            if (l.getBlockEntity(s.pos.pos()) instanceof dev.frosthaven.ranchercompanion.block.HatcheryBlockEntity h)
                for (int stage = 1; stage <= 3; stage++) { var b = h.bedding(stage); if (b != null) out.addAll(b); }
        }
        return out;
    }

    /** where its task sends it now (the rack, then the hut), or null without a task */
    public static BlockPos target(UUID id) {
        Task t = TASKS.get(id);
        return t == null ? null : t.leg == 0 ? t.start : t.target;
    }

    /** a drekki courier has this request in hand */
    public static boolean holds(Object token) { return TASKS.values().stream().anyMatch(t -> t.token.equals(token)); }

    /** on a delivery round: a request in hand, or a load in its bag or on its record still to go into the warehouse
     *  (the rancher never walks to pet such a courier, CitizenPets.rancherMay) */
    public static boolean onRound(DrekkiEntity d) {
        UUID id = d.drekkiId();
        if (id == null || d.getServer() == null) return false;
        if (TASKS.containsKey(id)) return true;
        Entry e = Ranch.roster(d.getServer()).get(id);
        if (e == null || e.where != Roster.Where.WORK || e.role != ColonyRules.COURIER) return false;
        IItemHandler bag = d.bagStorage();
        return !e.cargo.isEmpty() || bag != null && !empty(bag);
    }

    /** the stuck net or Recall: its task dropped. Moved for being stuck, it stays in the queue for another try; with no
     *  way to its target it goes to the colony's other couriers (not back to a drekki that cannot walk there) */
    public static boolean giveUp(Entry e, IColony c, IBuilding warehouse, boolean handBack) {
        Task t = TASKS.remove(e.id);
        if (t == null || !handBack || warehouse == null) return false;
        List<IToken<?>> ours = new ArrayList<>();
        for (var r : resolvers(warehouse)) { r.queue.remove(t.token); ours.add(r.getId()); }
        try { c.getRequestManager().reassignRequest(t.token, ours); } catch (IllegalArgumentException ignored) {}
        return true;
    }

    // ---- leaving the job -------------------------------------------------------------------------------------------

    /** off the job: its task goes back to its warehouse's queue (or, with no drekki courier left there, to the colony's
     *  other couriers); its load goes into the warehouse (the rest: ColonyRules.handBack, to its owner or their next login) */
    public static void release(Entry e, IColony c, IBuilding warehouse) {
        TASKS.remove(e.id);
        SEEN.remove(e.id); STUCK.remove(e.id); NIGHT_FOR_TESTS.remove(e.id);
        BEDS.remove(e.id); BED_TRIES.remove(e.id);
        Beds.release(e.id);  /* by id: its entity is often gone by now */
        if (warehouse != null && couriers(c, warehouse.getPosition()) <= 1) {  /* it is the last: the colony's couriers take over */
            for (var r : resolvers(warehouse)) {
                List<IToken<?>> ours = List.of(r.getId());
                for (IToken<?> tok : List.copyOf(r.queue)) {
                    r.queue.remove(tok);
                    try { c.getRequestManager().reassignRequest(tok, ours); } catch (IllegalArgumentException ignored) {}
                }
            }
        }
        /* its load into the warehouse; what does not fit stays on its record for ColonyRules.handBack (owner or parcel) */
        if (e.cargo.isEmpty() || warehouse == null) return;
        var server = net.neoforged.neoforge.server.ServerLifecycleHooks.getCurrentServer();
        var reg = server.registryAccess();
        List<ItemStack> load = new ArrayList<>();
        for (Tag t : e.cargo) ItemStack.parse(reg, t).ifPresent(load::add);
        ListTag rest = new ListTag();
        for (ItemStack s : putInto(warehouse.getItemHandlerCap(), load)) rest.add(s.save(reg, new CompoundTag()));
        e.cargo = rest;
        Ranch.roster(server).setDirty();
    }

}
