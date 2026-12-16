package dev.frosthaven.ranchercompanion.compat.minecolonies.stable;

import static com.minecolonies.api.entity.ai.statemachine.states.AIWorkerState.IDLE;
import static com.minecolonies.api.entity.ai.statemachine.states.AIWorkerState.START_WORKING;

import com.minecolonies.api.colony.requestsystem.requestable.StackList;
import com.minecolonies.api.entity.ai.statemachine.AITarget;
import com.minecolonies.api.entity.ai.statemachine.states.IAIState;
import com.minecolonies.api.util.InventoryUtils;
import com.minecolonies.core.entity.ai.workers.AbstractEntityAIInteract;
import com.minecolonies.core.entity.pathfinding.navigation.EntityNavigationUtils;
import dev.frosthaven.ranchercompanion.block.HatcheryBlockEntity;
import dev.frosthaven.ranchercompanion.block.TroughBlock;
import dev.frosthaven.ranchercompanion.compat.minecolonies.CitizenPets;
import dev.frosthaven.ranchercompanion.entity.DrekkiEntity;
import dev.frosthaven.ranchercompanion.entity.DrekkiInteract;
import dev.frosthaven.ranchercompanion.life.Life;
import dev.frosthaven.ranchercompanion.life.Vitals;
import dev.frosthaven.ranchercompanion.look.Diet;
import dev.frosthaven.ranchercompanion.ranch.Ranch;
import dev.frosthaven.ranchercompanion.ranch.Roster;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Predicate;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

/**
 * The rancher's chores at a Drekki Stable (spec, Parts 2 and 3): it keeps the troughs filled through the colony's requests
 * (StableFood: the trough is the filter), hands the nest's egg to its owner when a breeding waits for the nest, feeds
 * hungry hatchlings and hurt drekki by hand (a meal heals), pets the hatchlings, puts gear on the stable's employed drekki
 * and, at every level, repairs worn barding (RancherGear). It never picks a breeding pair. Every chore is done standing by
 * its target (a trough, a drekki): a target it cannot reach in 30 s is left for a minute.
 *
 * <p>With none of those to do it pets a drekki (0.11.13, Shane: "as long as it doesn't break their jobs"), its lowest
 * chore: the stable's own drekki at home first, else one of its employed drekki within 16 blocks of the hatchery. The walk
 * and the pet are a citizen's (CitizenPets: the reach, the drekki's 2 minute rest shared with every citizen, the 10 s hold
 * of a working drekki, "Petted a drekki", the [drekki pets] lines), never to a sleeping drekki, one in a fight or a
 * courier on a delivery round. Every other chore is checked again at each step of the walk (10 ticks) and takes over at
 * once. Rate: it lives with them, so it looks again 1 to 2 minutes after a pet (a citizen 0.25 to 0.75 of a day), 30 s
 * after finding none: with a few drekki about one pet a minute or two, each drekki at most every 2 minutes. Mentoring
 * needs only a rancher assigned (StableHooks.rancher), not where it stands, so a pet takes nothing from it.
 */
public class RancherAI extends AbstractEntityAIInteract<RancherJob, StableBuilding> {
    enum Chore implements IAIState {
        FILL, TEND, EGGS, EQUIP, REPAIR, PET;
        @Override public boolean isOkayToEat() { return true; }
    }

    /** how close the rancher stands to a trough or drekki to use it */
    static final double REACH = 2.5;
    /** 60 tries at the chore's 10-tick rate: 30 s */
    private static final int PATIENCE = 60;

    /** the trough or the drekki the chore in hand is for */
    private BlockPos trough;
    private DrekkiEntity patient;
    private int tries;
    /** when it may look for a drekki to pet again (game time) */
    private long nextPet;
    /** after a pet (or a walk given up): 1 to 2 minutes; after finding none: 30 s; after a drekki fell asleep, started a
     *  fight or took a delivery on the way: 10 s */
    static final int PET_REST = 1200, PET_REST_SPREAD = 1200, PET_NONE = 600, PET_ENDED = 200;
    /** targets it could not reach, by position key or drekki id hash, until this game time */
    private final Map<Object, Long> unreachable = new HashMap<>();

    public RancherAI(RancherJob job) {
        super(job);
        super.registerTargets(
            new AITarget<IAIState>(IDLE, START_WORKING, 1),
            new AITarget<IAIState>(START_WORKING, this::decide, 20),
            new AITarget<IAIState>(Chore.FILL, this::fill, 10),
            new AITarget<IAIState>(Chore.TEND, this::tend, 10),
            new AITarget<IAIState>(Chore.EGGS, this::eggs, 10),
            new AITarget<IAIState>(Chore.EQUIP, this::equip, 10),
            new AITarget<IAIState>(Chore.REPAIR, this::repair, 10),
            new AITarget<IAIState>(Chore.PET, this::pet, 10));
    }

    @Override
    public Class<StableBuilding> getExpectedBuildingClass() { return StableBuilding.class; }

    private ServerLevel level() { return (ServerLevel) world; }

    /** the last choice, logged when it changes (what the rancher does is otherwise invisible in a log) */
    private String said = "";

    /** the self test's log: the last choice and what is left alone for now (a target it could not reach) */
    String said() { return said + ", left alone " + unreachable.keySet(); }

    private IAIState chose(IAIState s, String why) {
        if (!why.equals(said)) { said = why; StableCompat.LOG.debug("[rancher] {} at {}: {}", worker.getCitizenData().getName(), building.getPosition().toShortString(), why); }
        tries = 0;
        return s;
    }

    private boolean blocked(Object key) { Long until = unreachable.get(key); return until != null && until > world.getGameTime(); }

    /** the next chore, else a pet now and then, else to the hut */
    private IAIState decide() {
        CitizenPets.Task walk = petWalk();
        if (CitizenPets.walking(walk)) CitizenPets.stop(walk, "MineColonies took it off the walk");  /* off its pet chore by food, sleep or a restart */
        IAIState c = chore();
        if (c != null) return c;
        long now = world.getGameTime();
        if (CitizenPets.rancherDue) { CitizenPets.rancherDue = false; nextPet = now; }
        if (now >= nextPet && CitizenPets.rancherPetsForTests) {
            DrekkiEntity d = petTarget(now);
            if (d != null) { CitizenPets.setOut(walk, d); return chose(Chore.PET, "pet " + d.getName().getString()); }
            nextPet = now + PET_NONE;
        }
        if (!walkToBuilding()) return chose(START_WORKING, "to the hut");
        setDelay(40);
        return chose(START_WORKING, "nothing to do");
    }

    /** a chore to do now: the nest's egg when a breeding waits for it, a trough that runs low, a hatchling or a hurt drekki,
     *  gear for an employed drekki, worn barding; START_WORKING while the stable is not built; null for none */
    private IAIState chore() {
        if (building.hatchery() == null || building.getBuildingLevel() < 1) return chose(START_WORKING, "not built");
        if (StableTick.at(building.hatcheryAt()) != building) return chose(START_WORKING, "the hatchery on its spot is not the stable's");
        if (nestBlocksBreeding()) return chose(Chore.EGGS, "the nest's egg");
        for (var en : StableFood.serving(level(), building).entrySet()) {
            if (StableFood.held(level(), en.getKey()) >= StableFood.LOW || blocked(en.getKey())) continue;
            Predicate<ItemStack> p = food(en.getKey(), en.getValue());
            if (has(p)) { trough = en.getKey(); return chose(Chore.FILL, "fill " + en.getKey().toShortString() + " " + en.getValue()); }
            ask(en.getKey(), en.getValue());  /* only when the hut and the rancher hold none (Part 2 review, finding 11) */
        }
        patient = needsCare();
        if (patient != null) return chose(Chore.TEND, "tend " + patient.getName().getString());
        patient = needsGear();
        if (patient != null) return chose(Chore.EQUIP, "gear for " + patient.getName().getString());
        patient = needsRepair();
        if (patient != null) return chose(Chore.REPAIR, "repair " + patient.getName().getString());
        return null;
    }

    // ---- petting (0.11.13): the lowest chore ----

    /** its walk to pet (CitizenPets), on its way while this AI is in the pet chore and the citizen at work */
    private CitizenPets.Task petWalk() {
        var c = (com.minecolonies.core.entity.citizen.EntityCitizen) worker;
        return CitizenPets.rancher(c, () -> getState() == Chore.PET && !c.isRemoved() && c.getCitizenAI() != null
            && (c.getCitizenAI().getState() == com.minecolonies.api.entity.ai.statemachine.states.CitizenAIState.WORK
                || c.getCitizenAI().getState() == com.minecolonies.api.entity.ai.statemachine.states.CitizenAIState.WORKING));
    }

    /** a drekki to pet: the stable's own at home first, then its employed drekki within 16 blocks of the hatchery; each
     *  awake, not fighting, rested and not a courier on a round (CitizenPets.rancherPettable) */
    private DrekkiEntity petTarget(long now) {
        Predicate<DrekkiEntity> ok = d -> CitizenPets.rancherPettable(d, now) && !blocked(d.getUUID());
        List<DrekkiEntity> home = StableTick.live(level(), building.hatcheryAt()).stream().filter(ok).toList();
        if (!home.isEmpty()) return home.get(worker.getRandom().nextInt(home.size()));
        BlockPos h = building.hatchery();
        List<DrekkiEntity> work = employed().stream().filter(d -> d.blockPosition().closerThan(h, 16) && ok.test(d)).toList();
        return work.isEmpty() ? null : work.get(worker.getRandom().nextInt(work.size()));
    }

    /** a step of the walk; any other chore takes over at once (checked at the chores' 10-tick rate) */
    private IAIState pet() {
        CitizenPets.Task walk = petWalk();
        long now = world.getGameTime();
        IAIState c = chore();
        if (c != null) { CitizenPets.stop(walk, "a chore came up (" + said + ")"); return c; }
        if (!CitizenPets.walking(walk)) return START_WORKING;
        DrekkiEntity d = walk.target();
        switch (CitizenPets.step(walk)) {
            case WALKING: return getState();
            case PETTED: nextPet = now + rest(PET_REST + worker.getRandom().nextInt(PET_REST_SPREAD)); break;
            case GAVE_UP:
                if (d != null) unreachable.put(d.getUUID(), now + 1200);
                nextPet = now + rest(PET_REST + worker.getRandom().nextInt(PET_REST_SPREAD));
                break;
            default: nextPet = now + rest(PET_ENDED);
        }
        return chose(START_WORKING, "petted or done with the walk");
    }

    /** the real rest, or the GameTests' (CitizenPets.restForTests) */
    private static int rest(int real) { return CitizenPets.restForTests >= 0 ? CitizenPets.restForTests : real; }

    /** a food this trough takes now: its diet's, and its filter's first while it holds any */
    private Predicate<ItemStack> food(BlockPos at, Diet d) {
        List<Item> f = building.lastFoods.getOrDefault(at, List.of());
        return s -> !s.isEmpty() && dev.frosthaven.ranchercompanion.FoodDiets.of(s) == d && TroughBlock.accepts(level(), at, s)
            && (f.isEmpty() || f.contains(s.getItem()) || !has(it -> f.contains(it.getItem())));
    }

    /** in the rancher's inventory or in the hut */
    private boolean has(Predicate<ItemStack> p) {
        return InventoryUtils.hasItemInItemHandler(worker.getInventoryCitizen(), p) || InventoryUtils.hasItemInProvider(building, p);
    }

    /** one open request of the rancher's with this description key whose items match */
    private boolean asked(String key, Predicate<Item> item) {
        return building.hasWorkerOpenRequestsFiltered(worker.getCitizenData().getId(), r -> r.getRequest() instanceof StackList l && key.equals(l.getDescription())
            && l.getStacks().stream().anyMatch(s -> item.test(s.getItem())));
    }

    private void request(String key, List<Item> items, int count) {
        if (items.isEmpty() || asked(key, items::contains)) return;
        worker.getCitizenData().createRequestAsync(new StackList(items.stream().map(i -> new ItemStack(i, Math.min(64, Math.max(count, 1)))).toList(), key, count, 1));
    }

    /** the request for this trough's diet, made once and left open (StableFood.pick picks the foods) */
    private void ask(BlockPos at, Diet d) {
        String key = StableFood.key(d);
        if (asked(key, i -> true)) return;
        List<Item> foods = StableFood.pick(building.lastFoods.getOrDefault(at, List.of()), StableFood.foods(d), i -> StableFood.inColony(building.getColony(), i));
        if (foods.isEmpty()) return;
        worker.getCitizenData().createRequestAsync(new StackList(foods.stream().map(i -> new ItemStack(i, 64)).toList(), key, StableFood.ASK, 1));
    }

    /** the items it needs in its own inventory: taken from the hut on the way */
    private boolean fetch(Predicate<ItemStack> p, int n) {
        if (InventoryUtils.hasItemInItemHandler(worker.getInventoryCitizen(), p)) return true;
        if (!walkToBuilding()) return false;
        return InventoryUtils.transferXOfFirstSlotInProviderWithIntoNextFreeSlotInItemHandler(building, p, n, worker.getInventoryCitizen())
            || InventoryUtils.hasItemInItemHandler(worker.getInventoryCitizen(), p);
    }

    /**
     * Walks to stand within reach of a spot: true once there. A spot it does not reach in 30 s is given up for a minute
     * (giveUp), so the other chores go on (Part 2 review, finding 7: it once "filled" through a wall from 5 blocks away).
     */
    private boolean near(BlockPos at, Object key) {
        if (worker.position().distanceTo(net.minecraft.world.phys.Vec3.atBottomCenterOf(at)) <= REACH) { worker.getNavigation().stop(); return true; }
        EntityNavigationUtils.walkToPos(worker, at, 1, true);
        if (++tries > PATIENCE) { unreachable.put(key, world.getGameTime() + 1200); StableCompat.LOG.debug("[rancher] cannot reach {}", at.toShortString()); }
        return false;
    }

    private boolean gaveUp() { return tries > PATIENCE; }

    /** to the hut for the food, then to the trough, and in it goes */
    private IAIState fill() {
        if (trough == null) return START_WORKING;
        Diet d = StableFood.serving(level(), building).get(trough);
        if (d == null) return START_WORKING;
        Predicate<ItemStack> p = food(trough, d);
        if (!InventoryUtils.hasItemInItemHandler(worker.getInventoryCitizen(), p)) {
            if (!walkToBuilding()) return getState();
            if (!InventoryUtils.transferXOfFirstSlotInProviderWithIntoNextFreeSlotInItemHandler(building, p, 64, worker.getInventoryCitizen())) return START_WORKING;
        }
        if (!near(front(trough), trough)) return gaveUp() ? START_WORKING : getState();
        int slot = InventoryUtils.findFirstSlotInItemHandlerWith(worker.getInventoryCitizen(), p);
        if (slot < 0) return START_WORKING;
        worker.getLookControl().setLookAt(trough.getX() + 0.5, trough.getY() + 0.5, trough.getZ() + 0.5);
        worker.swing(InteractionHand.MAIN_HAND);
        int put = TroughBlock.fill(level(), trough, worker.getInventoryCitizen().getStackInSlot(slot));
        if (put > 0) worker.getInventoryCitizen().extractItem(slot, put, false);
        incrementActionsDoneAndDecSaturation();
        trough = null;
        return START_WORKING;
    }

    /** where to stand to use a trough or the hatchery: on its open side (the block itself cannot be walked to) */
    private BlockPos front(BlockPos p) {
        var st = world.getBlockState(p);
        return st.hasProperty(net.minecraft.world.level.block.HorizontalDirectionalBlock.FACING) ? p.relative(st.getValue(net.minecraft.world.level.block.HorizontalDirectionalBlock.FACING)) : p.above();
    }

    /** a hungry hatchling or a hurt drekki at home there, that the hut has food for */
    private DrekkiEntity needsCare() {
        for (DrekkiEntity d : StableTick.live(level(), building.hatcheryAt())) {
            boolean hungry = d.stage() == 1 && d.food() < Life.FOOD_MAX / 2, hurt = d.getHealth() < d.getMaxHealth() - 1;
            if ((hungry || hurt) && !d.ghost() && !blocked(d.getUUID()) && has(s -> Vitals.eats(d, s))) return d;
        }
        return null;
    }

    /** a meal by hand (it heals), and a pet for a hatchling */
    private IAIState tend() {
        DrekkiEntity d = patient;
        if (d == null || !d.isAlive() || d.isRemoved()) return START_WORKING;
        Predicate<ItemStack> p = s -> Vitals.eats(d, s);
        if (!InventoryUtils.hasItemInItemHandler(worker.getInventoryCitizen(), p)) {
            if (!walkToBuilding()) return getState();
            if (!InventoryUtils.transferXOfFirstSlotInProviderWithIntoNextFreeSlotInItemHandler(building, p, 8, worker.getInventoryCitizen())) return START_WORKING;
        }
        if (!near(d.blockPosition(), d.getUUID())) return gaveUp() ? START_WORKING : getState();
        int slot = InventoryUtils.findFirstSlotInItemHandlerWith(worker.getInventoryCitizen(), p);
        if (slot < 0) return START_WORKING;
        worker.getLookControl().setLookAt(d, 30, 30);
        worker.swing(InteractionHand.MAIN_HAND);
        DrekkiInteract.handFeed(d, worker.getInventoryCitizen().extractItem(slot, 1, false));
        if (d.stage() == 1) DrekkiInteract.pet(d);
        incrementActionsDoneAndDecSaturation();
        patient = null;
        return START_WORKING;
    }

    // ---- gear (spec, Part 3) ----

    /** the stable's employed drekki in the world (based here, at a colony job) */
    private List<DrekkiEntity> employed() {
        return StableJobs.hired(level().getServer(), building).stream().map(e -> Ranch.liveOf(e.id)).filter(d -> d != null && d.level() == world && d.isAlive()).toList();
    }

    /** an employed drekki with an empty slot whose gear is in the hut or with the rancher; the gear is asked for when not */
    private DrekkiEntity needsGear() {
        java.util.Set<Item> wanted = new java.util.HashSet<>();
        DrekkiEntity found = null;
        for (DrekkiEntity d : employed()) {
            Item want = want(d);
            if (want == null) continue;
            wanted.add(want);
            if (found != null || blocked(d.getUUID())) continue;
            if (has(s -> s.is(want))) found = d;
            else request(GEAR, List.of(want), 1);
        }
        dropStaleGear(wanted);
        return found;
    }

    /** the rancher's open gear requests for items no employed drekki wants now are cancelled: a ladder change (a level 4
     *  stable's gold barding request from before 0.10.1, now diamond) or a drekki that got its gear elsewhere */
    private void dropStaleGear(java.util.Set<Item> wanted) {
        for (var r : List.copyOf(building.getOpenRequests(worker.getCitizenData().getId()))) {
            if (!(r.getRequest() instanceof StackList l) || !GEAR.equals(l.getDescription())) continue;
            if (l.getStacks().stream().anyMatch(x -> wanted.contains(x.getItem()))) continue;
            try { building.getColony().getRequestManager().updateRequestState(r.getId(), com.minecolonies.api.colony.requestsystem.request.RequestState.CANCELLED); }
            catch (IllegalArgumentException ignored) {}
        }
    }

    /** the gear this employed drekki should get now; none after its owner took colony gear off at this hire */
    private Item want(DrekkiEntity d) {
        Roster.Entry e = Ranch.roster(level().getServer()).get(d.drekkiId());
        return IssuedGear.optedOut(building, e) ? null : RancherGear.wanted(d, e, building.getBuildingLevel());
    }

    static final String GEAR = "com.rancher_companion.request.gear", REPAIR = "com.rancher_companion.request.repair";

    private IAIState equip() {
        DrekkiEntity d = patient;
        if (d == null || !d.isAlive() || d.isRemoved()) return START_WORKING;
        Item want = want(d);
        if (want == null) { patient = null; return START_WORKING; }  /* filled meanwhile, or off the job: the rancher keeps it for the next */
        if (!fetch(s -> s.is(want), 1)) return InventoryUtils.hasItemInProvider(building, s -> s.is(want)) ? getState() : START_WORKING;
        if (!near(d.blockPosition(), d.getUUID())) return gaveUp() ? START_WORKING : getState();
        int slot = InventoryUtils.findFirstSlotInItemHandlerWith(worker.getInventoryCitizen(), s -> s.is(want));
        if (slot < 0) return START_WORKING;
        worker.getLookControl().setLookAt(d, 30, 30);
        worker.swing(InteractionHand.MAIN_HAND);
        ItemStack one = worker.getInventoryCitizen().getStackInSlot(slot).copyWithCount(1);
        IssuedGear.mark(one, building, Ranch.roster(level().getServer()).get(d.drekkiId()));  /* the colony's: back to the hut when it leaves the drekki */
        if (RancherGear.put(d, one)) worker.getInventoryCitizen().extractItem(slot, 1, false);
        incrementActionsDoneAndDecSaturation();
        patient = null;
        return START_WORKING;
    }

    /** at every level (from level 1 since 0.10.1): a drekki of the stable (at home or employed from it) with worn barding;
     *  its material is asked for */
    private DrekkiEntity needsRepair() {
        List<DrekkiEntity> all = new java.util.ArrayList<>(StableTick.live(level(), building.hatcheryAt()));
        all.addAll(employed());
        for (DrekkiEntity d : all) {
            ItemStack b = d.bardingItem();
            if (!RancherGear.worn(b) || blocked(d.getUUID())) continue;
            if (has(s -> RancherGear.repairs(b, s))) return d;
            request(REPAIR, RancherGear.materials(b), RancherGear.needed(b));
        }
        return null;
    }

    private IAIState repair() {
        DrekkiEntity d = patient;
        if (d == null || !d.isAlive() || d.isRemoved() || !RancherGear.worn(d.bardingItem())) { patient = null; return START_WORKING; }
        ItemStack b = d.bardingItem();
        Predicate<ItemStack> mat = s -> RancherGear.repairs(b, s);
        if (!fetch(mat, RancherGear.needed(b))) return InventoryUtils.hasItemInProvider(building, mat) ? getState() : START_WORKING;
        if (!near(d.blockPosition(), d.getUUID())) return gaveUp() ? START_WORKING : getState();
        int need = RancherGear.needed(b), used = 0;
        for (int i = 0; i < worker.getInventoryCitizen().getSlots() && used < need; i++)
            if (mat.test(worker.getInventoryCitizen().getStackInSlot(i))) used += worker.getInventoryCitizen().extractItem(i, need - used, false).getCount();
        if (used > 0) {
            worker.getLookControl().setLookAt(d, 30, 30);
            worker.swing(InteractionHand.MAIN_HAND);
            RancherGear.repair(d, used);
        }
        incrementActionsDoneAndDecSaturation();
        patient = null;
        return START_WORKING;
    }

    // ---- the nest ----

    /** a breeding whose day is out waits for the nest, which holds an egg */
    private boolean nestBlocksBreeding() {
        return level().getBlockEntity(building.hatchery()) instanceof HatcheryBlockEntity be && be.breeding() && be.hasEgg()
            && Roster.now(level().getServer()) >= be.breedStart() + Roster.DAY && !blocked(building.hatchery());
    }

    /** the nest's egg to its owner (now, or at their next login), so the breeding can lay; loose eggs are left alone
     *  (Part 2 review, finding 4: the hut is open to every Friend, and its eggs went to the warehouse) */
    private IAIState eggs() {
        if (!nestBlocksBreeding()) return START_WORKING;
        if (!near(front(building.hatchery()), building.hatchery())) return gaveUp() ? START_WORKING : getState();
        if (level().getBlockEntity(building.hatchery()) instanceof HatcheryBlockEntity be && be.hasEgg()) {
            java.util.UUID owner = be.eggOwner();
            ItemStack egg = be.takeEgg();
            net.minecraft.nbt.ListTag l = new net.minecraft.nbt.ListTag();
            l.add(egg.save(level().registryAccess()));
            if (owner != null) dev.frosthaven.ranchercompanion.ranch.Notices.parcel(level().getServer(), owner, l);
            else net.minecraft.world.Containers.dropItemStack(world, worker.getX(), worker.getY(), worker.getZ(), egg);
            worker.swing(InteractionHand.MAIN_HAND);
        }
        return START_WORKING;
    }
}
