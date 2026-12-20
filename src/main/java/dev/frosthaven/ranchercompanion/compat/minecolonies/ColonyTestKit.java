package dev.frosthaven.ranchercompanion.compat.minecolonies;

import com.minecolonies.api.colony.IColony;
import com.minecolonies.api.colony.IColonyManager;
import com.minecolonies.api.colony.buildings.IBuilding;
import com.minecolonies.api.blocks.ModBlocks;
import dev.frosthaven.ranchercompanion.entity.DrekkiEntity;
import dev.frosthaven.ranchercompanion.ranch.Ranch;
import dev.frosthaven.ranchercompanion.ranch.Roster.Entry;
import dev.frosthaven.ranchercompanion.net.ColonyAct;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.Block;

/** GameTest helpers for colony jobs (MineColonies loaded): a colony made through MineColonies' API, its huts, hiring */
public final class ColonyTestKit {
    private ColonyTestKit() {}

    public static IColony colony(ServerLevel l, BlockPos townHall, ServerPlayer owner) {
        IColony c = IColonyManager.getInstance().createColony(l, townHall, owner, "Drekki Test", "Medieval Oak");
        if (c == null) throw new IllegalStateException("MineColonies made no colony at " + townHall.toShortString());
        hut(l, c, townHall, ModBlocks.blockHutTownHall, 1);
        return c;
    }

    /** a hut placed and registered with the colony at this level (no builder work: MineColonies' level only) */
    public static IBuilding hut(ServerLevel l, IColony c, BlockPos pos, Block hut, int level) {
        l.setBlockAndUpdate(pos, hut.defaultBlockState());
        /* by reflection: the hut block entity's class reaches Domum Ornamentum, which this build does not compile against */
        Object be = l.getBlockEntity(pos);
        IBuilding b;
        try {
            Class<?> type = Class.forName("com.minecolonies.api.tileentities.AbstractTileEntityColonyBuilding");
            if (!type.isInstance(be)) throw new IllegalStateException("no hut block entity at " + pos.toShortString());
            type.getMethod("setColony", IColony.class).invoke(be, c);
            b = c.getServerBuildingManager().getBuilding(pos);
            if (b == null) b = (IBuilding) c.getServerBuildingManager().getClass().getMethod("addNewBuilding", type, net.minecraft.world.level.Level.class)
                .invoke(c.getServerBuildingManager(), be, l);
        } catch (ReflectiveOperationException ex) { throw new IllegalStateException("hut at " + pos.toShortString() + ": " + ex, ex); }
        if (b == null) throw new IllegalStateException("MineColonies registered no building at " + pos.toShortString());
        b.setBuildingLevel(level);
        return b;
    }

    public static IBuilding guardTower(ServerLevel l, IColony c, BlockPos pos, int level) { return hut(l, c, pos, ModBlocks.blockHutGuardTower, level); }
    public static IBuilding warehouse(ServerLevel l, IColony c, BlockPos pos, int level) { return hut(l, c, pos, ModBlocks.blockHutWareHouse, level); }
    public static IBuilding home(ServerLevel l, IColony c, BlockPos pos, int level) { return hut(l, c, pos, ModBlocks.blockHutHome, level); }

    public static int built(IColony c) { return ColonyJobs.built(c); }
    public static int services(IBuilding b) { return dev.frosthaven.ranchercompanion.compat.minecolonies.couriers.CourierWork.servicesOf(b); }

    public static void hire(ServerPlayer p, BlockPos hut, DrekkiEntity d) { ColonyJobs.act(p, new ColonyAct(hut, ColonyAct.HIRE, d.getId(), ColonyAct.NONE)); }
    public static void dismiss(ServerPlayer p, BlockPos hut, java.util.UUID id) { ColonyJobs.act(p, new ColonyAct(hut, ColonyAct.DISMISS, 0, id)); }
    public static void sweepLater(net.minecraft.server.MinecraftServer s) { ColonyJobs.sweep(s, 0); ColonyJobs.sweep(s, ColonyJobs.GRACE + 1); }
    /** why a hire here would be refused, or "ok" */
    public static String why(ServerPlayer p, BlockPos hut, DrekkiEntity d) {
        IColony c = ColonyJobs.colonyAt(p.serverLevel(), hut);
        if (c == null) return "no colony with a hut there (" + IColonyManager.getInstance().getColonies(p.serverLevel()).size() + " colonies)";
        IBuilding b = ColonyJobs.hut(c, hut);
        if (!ColonyJobs.mayManage(c, p.getUUID())) return "rank " + c.getPermissions().getRank(p.getUUID()).getName();
        Object[] w = ColonyJobs.whyNot(p, c, b, d);
        return w == null ? "ok" : java.util.Arrays.toString(w);
    }

    /** jobs left by earlier test runs (the test world keeps its roster; colony ids come back): gone at once */
    /** guards doze only when a test asks (WalkTestKit.doze); a game started for a test keeps it so until it closes */
    public static void noRandomDoze() { ColonyGuards.randomDoze = false; ColonyGuards.alwaysDoze = false; }  /* a failed doze test leaves no forced doze behind */

    public static void clearStale(net.minecraft.server.MinecraftServer s) {
        noRandomDoze();
        for (var e : dev.frosthaven.ranchercompanion.ranch.Ranch.roster(s).inColonies())
            if (ColonyJobs.hut(ColonyJobs.colonyOf(s, e), e.post == null ? BlockPos.ZERO : e.post.pos()) == null)
                dev.frosthaven.ranchercompanion.ranch.Jobs.dismissFromColony(s, e, net.minecraft.network.chat.Component.literal("stale test job"));
    }

    public static String monsters(net.minecraft.world.entity.LivingEntity t) {
        var all = com.minecolonies.api.IMinecoloniesAPI.getInstance().getColonyManager().getCompatibilityManager().getAllMonsters();
        return all.size() + " monsters, " + t.getType() + (all.contains(net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.getKey(t.getType())) ? " listed" : " not listed");
    }

    public static String bedInfo(IColony c, ServerLevel l, BlockPos home, BlockPos bed) {
        var near = dev.frosthaven.ranchercompanion.trail.Trails.get(l).bedsNear(home, 50);
        return "near " + near.size() + ", has bed " + near.contains(bed) + ", in colony " + c.isCoordInColony(l, bed) + ", ticking " + l.isPositionEntityTicking(bed);
    }

    /** this bedding is in the pen of the hatchery here (any stage), the pens walked anew */
    public static boolean inStablePen(ServerLevel l, BlockPos hatchery, BlockPos bed) {
        if (!(l.getBlockEntity(hatchery) instanceof dev.frosthaven.ranchercompanion.block.HatcheryBlockEntity h)) return false;
        h.forgetPens();
        for (int stage = 1; stage <= 3; stage++) { var b = h.bedding(stage); if (b != null && b.contains(bed.asLong())) return true; }
        return false;
    }

    public static void night(DrekkiEntity d) { dev.frosthaven.ranchercompanion.compat.minecolonies.couriers.CourierWork.NIGHT_FOR_TESTS.add(d.drekkiId()); }

    public static String status(DrekkiEntity d) {
        var b = dev.frosthaven.ranchercompanion.compat.minecolonies.couriers.CourierWork.BEDS.get(d.drekkiId());
        return ColonyJobs.STATUS.get(d.drekkiId()) + ", bed " + (b == null ? "none" : b.toShortString()) + ", move " + d.move() + ", job " + d.job();
    }

    /** what our code still holds for this drekki (empty when nothing is left) */
    public static String leftovers(DrekkiEntity d) {
        var id = d.drekkiId();
        java.util.List<String> l = new java.util.ArrayList<>();
        if (ColonyJobs.STATUS.containsKey(id)) l.add("status");
        if (ColonyGuards.STATES.containsKey(id)) l.add("guard state");
        if (dev.frosthaven.ranchercompanion.compat.minecolonies.couriers.CourierWork.TASKS.containsKey(id)) l.add("task");
        if (dev.frosthaven.ranchercompanion.compat.minecolonies.couriers.CourierWork.BEDS.containsKey(id)) l.add("bed");
        if (d.atColonyWork() || d.job() != 0) l.add("move " + d.move() + " job " + d.job());
        if (d.isSleepingLoop()) l.add("asleep");
        return String.join(", ", l);
    }

    /** every building of the colony: its type and level, and how many count as built */
    public static String describe(IColony c) {
        StringBuilder sb = new StringBuilder();
        for (IBuilding b : c.getServerBuildingManager().getBuildings().values())
            sb.append(b.getBuildingType().getRegistryName().getPath()).append(" L").append(b.getBuildingLevel()).append(" at ").append(b.getPosition().toShortString()).append("; ");
        return sb + "built " + built(c);
    }

    /** the bag its stage needs as a courier: a satchel on a Fledgling, a saddlebag on a Mature */
    public static void courierBag(DrekkiEntity d) { d.setAccessory(new net.minecraft.world.item.ItemStack(dev.frosthaven.ranchercompanion.item.DrekkiItems.BAGS.get(d.stage() >= 3 ? 1 : 0).get())); }

    /** a satchel on it (a Fledgling courier's bag) */
    public static void satchel(DrekkiEntity d) { d.setAccessory(new net.minecraft.world.item.ItemStack(dev.frosthaven.ranchercompanion.item.DrekkiItems.BAGS.get(0).get())); }

    /** items in its bag (as a load it fetched, or a player's) */
    public static void load(DrekkiEntity d, net.minecraft.world.item.ItemStack s) {
        net.neoforged.neoforge.items.ItemHandlerHelper.insertItemStacked(d.bagStorage(), s, false);
    }

    /** how many of an item its bag holds */
    public static int inBag(DrekkiEntity d, net.minecraft.world.item.Item item) {
        var b = d.bagStorage();
        int n = 0;
        if (b != null) for (int i = 0; i < b.getSlots(); i++) if (b.getStackInSlot(i).is(item)) n += b.getStackInSlot(i).getCount();
        return n;
    }

    /** a warehouse as one built before this mod: our services taken off it */
    public static void stripServices(IColony c, Object warehouse) {
        var b = (IBuilding) warehouse;
        var srm = (com.minecolonies.core.colony.requestsystem.management.IStandardRequestManager) c.getRequestManager();
        var store = srm.getProviderResolverAssignmentDataStore().getAssignments();
        var id = ((com.minecolonies.api.colony.requestsystem.resolver.IRequestResolverProvider) b).getId();
        java.util.List<com.minecolonies.api.colony.requestsystem.token.IToken<?>> keep = new java.util.ArrayList<>();
        for (var r : b.getResolvers())
            if (r instanceof dev.frosthaven.ranchercompanion.compat.minecolonies.couriers.DrekkiCourierResolver<?>) srm.getResolverHandler().removeResolver(r);
            else keep.add(r.getId());
        store.put(id, keep);
    }

    public static int allServices(Object warehouse) { return ((IBuilding) warehouse).getResolvers().size(); }

    /** n automatic patrol spots of this guard tower (a drekki's, MineColonies' settings): any that is not dry ground in
     *  the colony, as text; empty when all are */
    public static String badPatrolSpots(DrekkiEntity d, IColony c, Object tower, int n) {
        var b = (IBuilding) tower;
        var g = b instanceof com.minecolonies.api.colony.buildings.IGuardBuilding gb ? gb : null;
        var l = (ServerLevel) d.level();
        StringBuilder bad = new StringBuilder();
        var s = new ColonyGuards.State();
        for (int i = 0; i < n; i++) {
            GuardPatrol.pick(d, s, g, b, l);
            BlockPos p = s.goal;
            if (p.equals(b.getPosition())) continue;
            boolean building = c.getServerBuildingManager().getBuildings().containsKey(p);
            if (!building && (!c.isCoordInColony(l, p) || !ColonyGuards.dryGround(l, p))) bad.append(p.toShortString()).append(c.isCoordInColony(l, p) ? " wet; " : " outside; ");
        }
        return bad.toString();
    }

    /** a citizen of the colony, spawned at this spot */
    public static Object citizen(IColony c, ServerLevel l, BlockPos at) {
        var data = c.getCitizenManager().createAndRegisterCivilianData();
        return c.getCitizenManager().spawnOrCreateCitizen(data, l, at);
    }

    /** a spawned citizen's entity, or null */
    /** tests: this player is an officer of the colony (may hire) */
    public static void officer(IColony c, ServerPlayer p) {
        var perms = c.getPermissions();
        perms.addPlayer(p.getUUID(), p.getGameProfile().getName(), perms.getRankOfficer());
    }

    /** tests: what the steering rules give this guard now, and why */
    public static String orderInfo(DrekkiEntity d) {
        Entry e = Ranch.roster(d.getServer()).get(d.drekkiId());
        IColony c = ColonyGuards.colonyOf(d);
        if (e == null || c == null) return "no entry or colony";
        StringBuilder sb = new StringBuilder("where " + e.where + " role " + e.role + " colony " + e.colony + " post " + e.post + " asleep " + d.isSleepingLoop() + " target " + d.getTarget() + " ordered " + d.ordered);
        sb.append(" | marked() ").append(ColonyGuards.marked(d, e, c)).append(" | guards:");
        for (Entry o : Ranch.roster(d.getServer()).inColony(c.getID(), d.level().dimension())) {
            DrekkiEntity m = Ranch.liveOf(o.id);
            sb.append(" [role ").append(o.role).append(" live ").append(m != null).append(" marks ").append(m != null && dev.frosthaven.ranchercompanion.trait.FightTraits.marks(m)).append(" ordered ").append(m == null ? null : m.ordered)
              .append(" fair ").append(m != null && m.ordered != null && ColonyGuards.fair(d, m.ordered)).append("]");
        }
        return sb.toString();
    }

    /** tests: this citizen fights the mob (its threat table), and what a guard drekki reads as that citizen's target */
    public static net.minecraft.world.entity.LivingEntity threatenAndRead(DrekkiEntity d, Object citizen, net.minecraft.world.entity.LivingEntity mob) {
        var e = citizenEntity(citizen);
        if (e instanceof com.minecolonies.api.entity.ai.combat.threat.IThreatTableEntity g) g.getThreatTable().addThreat(mob, 50);
        return ColonyGuards.targetOf(d, e);
    }

    public static net.minecraft.world.entity.LivingEntity citizenEntity(Object citizen) {
        return ((com.minecolonies.api.colony.ICitizenData) citizen).getEntity().map(e -> (net.minecraft.world.entity.LivingEntity) e).orElse(null);
    }

    /** the Drekki Companions value on a citizen's happiness, or -1 */
    public static double drekkiHappiness(Object citizen) {
        var data = (com.minecolonies.api.colony.ICitizenData) citizen;
        var m = data.getCitizenHappinessHandler().getModifier(ColonyJobs.HAPPINESS);
        return m == null ? -1 : m.getFactor(data);
    }

    public static double expectedHappiness(int drekki) { return ColonyJobs.happinessValue(drekki); }

    /** its citizen pet due now */
    public static void petDue(DrekkiEntity d) { CitizenPets.dueNow(d); }

    public static String petWhy(DrekkiEntity d) { return CitizenPets.why(d); }

    /** pets done and walks given up so far, the last give-up's distances, the tests' short rest after a pet (-1: off) */
    public static int pets() { return CitizenPets.pets; }
    public static int giveUps() { return CitizenPets.giveUps; }
    public static String lastGiveUp() { return CitizenPets.lastGiveUp; }
    public static void petRest(int ticks) { CitizenPets.restForTests = ticks; }
    /** a citizen is on its way to pet it; its walk waits for that citizen now */
    public static boolean petComing(DrekkiEntity d) { return CitizenPets.comingFor(d); }
    public static boolean petAwaited(DrekkiEntity d) { return CitizenPets.awaited(d); }
    /** this citizen looks for a drekki to pet now (its look, not a walk) */
    public static boolean petLook(Object citizen) { var e = citizenEntity(citizen); return e != null && CitizenPets.lookForTests(e); }
    /** the [drekki pets] log lines from now on (a new list), or off */
    public static java.util.List<String> petLines(boolean on) { CitizenPets.linesForTests = on ? new java.util.concurrent.CopyOnWriteArrayList<>() : null; return CitizenPets.linesForTests; }

    /** the stable's rancher is on its way to pet this drekki */
    public static boolean rancherComing(DrekkiEntity d) { return CitizenPets.rancherComingFor(d); }
    /** one step of this citizen's walk to pet this drekki (WALKING, PETTED, GAVE_UP, ENDED), as its PET state steps */
    public static String petStep(Object citizen, DrekkiEntity d) { var e = citizenEntity(citizen); return e == null ? "no entity" : CitizenPets.stepForTests(e, d); }
    /** the rancher's walk would hold this working drekki now */
    public static boolean rancherHolds(DrekkiEntity d) { return CitizenPets.rancherHolds(d); }
    /** the rancher pets (true, the game's rule) or never does (the same scene without petting) */
    public static void rancherPets(boolean on) { CitizenPets.rancherPetsForTests = on; }
    /** the rancher may set out to pet this drekki now */
    public static boolean rancherMayPet(DrekkiEntity d) { return CitizenPets.rancherPettable(d, d.level().getGameTime()); }
    /** a courier with a request in hand or a load to bring back */
    public static boolean onRound(DrekkiEntity d) { return dev.frosthaven.ranchercompanion.compat.minecolonies.couriers.CourierWork.onRound(d); }

    /** a citizen fed (a hungry one looks for food, not for drekki) */
    public static void fed(Object citizen) { ((com.minecolonies.api.colony.ICitizenData) citizen).setSaturation(20); }

    /** a citizen kept idle for a pet test: fed and kept from MineColonies' leisure walk (EntityAICitizenWander: on 5 % of an idle citizen's checks, every 5 s, it walks to a leisure site and
     *  stays there until a 1 in 300 roll every second, about 5 minutes; a pet walk starts only from IDLE, so a test whose
     *  citizen went first ran out of time with no pet line at all) */
    public static void idle(Object citizen) {
        fed(citizen);
        var data = (com.minecolonies.api.colony.ICitizenData) citizen;
        data.getEntity().ifPresent(e -> {
            if (e instanceof com.minecolonies.core.entity.citizen.EntityCitizen ec && ec.getCitizenAI() != null
                && ec.getCitizenAI().getState() instanceof com.minecolonies.core.entity.ai.minimal.EntityAICitizenWander.WanderState) {
                ec.getCitizenAI().reset();
            }
        });
    }

    /** the citizen's AI state, for a failure message */
    public static String aiState(Object citizen) {
        var data = (com.minecolonies.api.colony.ICitizenData) citizen;
        return data.getEntity().map(e -> e instanceof com.minecolonies.core.entity.citizen.EntityCitizen ec ? String.valueOf(ec.getCitizenAI().getState()) : "?").orElse("no entity")
            + " saturation " + data.getSaturation();
    }

    /** the citizen's "Petted a drekki" happiness value, or -1 */
    public static double petHappiness(Object citizen) {
        var data = (com.minecolonies.api.colony.ICitizenData) citizen;
        var m = data.getCitizenHappinessHandler().getModifier(CitizenPets.HAPPINESS);
        return m == null ? -1 : m.getFactor(data);
    }

    /** the citizen's happiness handler written and read back as MineColonies saves and loads it (a restart) */
    public static double petHappinessAfterReload(Object citizen, net.minecraft.core.HolderLookup.Provider reg) {
        var data = (com.minecolonies.api.colony.ICitizenData) citizen;
        var tag = new net.minecraft.nbt.CompoundTag();
        data.getCitizenHappinessHandler().write(reg, tag, true);
        var fresh = new com.minecolonies.core.entity.citizen.citizenhandlers.CitizenHappinessHandler();
        fresh.read(reg, tag, true);
        var m = fresh.getModifier(CitizenPets.HAPPINESS);
        return m == null ? -1 : m.getFactor(data);
    }

    public static void sweepNow(net.minecraft.server.MinecraftServer s) { ColonyJobs.sweep(s, 0); }
    public static boolean on() { return ColonyCompat.DREKKI != null; }

    /** the colony whose claim covers this spot, for a failure message */
    public static String colonyAt(ServerLevel l, BlockPos pos) {
        IColony c = IColonyManager.getInstance().getColonyByPosFromWorld(l, pos);
        return c == null ? "none" : c.getID() + " " + c.getName() + " center " + c.getCenter().toShortString() + " buildings " + c.getServerBuildingManager().getBuildings().size()
            + " " + c.getServerBuildingManager().getBuildings().values().stream().map(b -> b.getSchematicName() + b.getBuildingLevel() + "@" + b.getPosition().toShortString()).toList();
    }

    public static void delete(IColony c) { IColonyManager.getInstance().deleteColonyByDimension(c.getID(), false, c.getDimension()); }

    /** a failed test's leftovers: every colony whose town hall is in this box goes, and the global test switches go back
     *  to the game's rules (a live colony next to the following tests' plots claims their land and fails them) */
    public static int deleteIn(ServerLevel l, net.minecraft.world.phys.AABB box) {
        int n = 0;
        for (IColony c : java.util.List.copyOf(IColonyManager.getInstance().getAllColonies()))
            if (c.getDimension() == l.dimension() && box.contains(c.getCenter().getCenter())) { delete(c); n++; }
        petRest(-1); rancherPets(true); petLines(false); havenCompat(null); noRandomDoze();
        return n;
    }

    public static void rank(IColony c, ServerPlayer p, String rank) {
        var perms = c.getPermissions();
        var r = switch (rank) { case "officer" -> perms.getRankOfficer(); case "friend" -> perms.getRankFriend(); default -> perms.getRankNeutral(); };
        if (!perms.getPlayers().containsKey(p.getUUID())) perms.addPlayer(p.getGameProfile(), r);
        else perms.setPlayerRank(p.getUUID(), r, p.level());
    }

    public static void removeHut(IColony c, IBuilding b) { c.getServerBuildingManager().removeBuilding(b, java.util.Set.of()); }

    public static net.neoforged.neoforge.items.IItemHandler items(Object b) { return ((IBuilding) b).getItemHandlerCap(); }

    /** a building of the colony at this spot, typed loosely for the tests' lambdas (NeoForge reads every test method's
     *  parameters, a lambda's too, and must not meet a MineColonies type when MineColonies is absent) */
    public static Object building(IColony c, BlockPos pos) { return c.getServerBuildingManager().getBuilding(pos); }

    public static int count(Object building, net.minecraft.world.item.Item item) {
        var h = ((IBuilding) building).getItemHandlerCap();
        int n = 0;
        if (h != null) for (int i = 0; i < h.getSlots(); i++) if (h.getStackInSlot(i).is(item)) n += h.getStackInSlot(i).getCount();
        return n;
    }

    /** a delivery from one hut to another, through the colony's request system (it picks the courier service) */
    public static Object deliver(IColony c, IBuilding from, Object toBuilding, net.minecraft.world.item.ItemStack stack) {
        IBuilding to = (IBuilding) toBuilding;
        var d = new com.minecolonies.api.colony.requestsystem.requestable.deliveryman.Delivery(from.getRequester().getLocation(), to.getRequester().getLocation(), stack,
            com.minecolonies.api.colony.requestsystem.requestable.deliveryman.AbstractDeliverymanRequestable.getDefaultDeliveryPriority(false));
        return c.getRequestManager().createAndAssignRequest(to.getRequester(), d);
    }

    public static boolean pickup(Object b) { return ((IBuilding) b).createPickupRequest(com.minecolonies.api.colony.requestsystem.requestable.deliveryman.AbstractDeliverymanRequestable.getMaxBuildingPriority(false), true); }

    /** the request's state, or "gone" */
    public static String state(IColony c, Object token) {
        try {
            var r = c.getRequestManager().getRequestForToken((com.minecolonies.api.colony.requestsystem.token.IToken<?>) token);
            return r == null ? "gone" : r.getState().name();
        } catch (IllegalArgumentException ex) { return "gone"; }
    }

    /** the request is with one of our drekki courier services */
    public static boolean ours(IColony c, Object token) {
        try { return c.getRequestManager().getResolverForRequest((com.minecolonies.api.colony.requestsystem.token.IToken<?>) token)
            instanceof dev.frosthaven.ranchercompanion.compat.minecolonies.couriers.DrekkiCourierResolver<?>; }
        catch (IllegalArgumentException ex) { return false; }
    }

    public static int queued(IBuilding warehouse) {
        int n = 0;
        for (var r : warehouse.getResolvers()) if (r instanceof dev.frosthaven.ranchercompanion.compat.minecolonies.couriers.DrekkiCourierResolver<?> q) n += q.queue.size();
        return n;
    }

    /** a courier service saved and loaded as MineColonies does at a restart: its queue is kept */
    public static int queueAfterReload(IBuilding warehouse, net.minecraft.core.HolderLookup.Provider reg) {
        var f = com.minecolonies.api.colony.requestsystem.StandardFactoryController.getInstance();
        int n = 0;
        for (var r : warehouse.getResolvers()) if (r instanceof dev.frosthaven.ranchercompanion.compat.minecolonies.couriers.DrekkiCourierResolver<?> q) {
            Object back = f.deserializeTag(reg, f.serializeTag(reg, q));
            n += ((dev.frosthaven.ranchercompanion.compat.minecolonies.couriers.DrekkiCourierResolver<?>) back).queue.size();
        }
        return n;
    }

    public static boolean guardFair(DrekkiEntity d, net.minecraft.world.entity.LivingEntity t) { return ColonyGuards.fair(d, t); }

    /** Haven Compat counted as loaded or not (null: the real answer) */
    public static void havenCompat(Boolean on) { ColonyGuards.havenCompatForTests = on; }

    /** the guard tower's mob list (an ignore list): this entity id in it, or not */
    public static void guardIgnores(Object tower, net.minecraft.resources.ResourceLocation id, boolean in) {
        var producer = com.minecolonies.api.colony.buildings.registry.BuildingEntry.getProducer("guard_entity_list");
        if (((IBuilding) tower).getModule(producer) instanceof com.minecolonies.api.colony.buildings.modules.IEntityListModule list) {
            if (in) list.addEntity(id); else list.removeEntity(id);
        }
    }

    /** the Stable tab's Permissions button as its packet arrives: the hatchery whose screen it opens (a mock player
     *  takes no screen packets, so the open itself is the self test's) */
    public static BlockPos stablePerms(net.minecraft.server.level.ServerPlayer p, BlockPos hut) { return ColonyJobs.perms(p, hut); }
}
