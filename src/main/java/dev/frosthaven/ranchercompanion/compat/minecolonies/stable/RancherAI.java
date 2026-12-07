package dev.frosthaven.ranchercompanion.compat.minecolonies.stable;

import static com.minecolonies.api.entity.ai.statemachine.states.AIWorkerState.IDLE;
import static com.minecolonies.api.entity.ai.statemachine.states.AIWorkerState.START_WORKING;

import com.minecolonies.api.colony.requestsystem.requestable.StackList;
import com.minecolonies.api.entity.ai.statemachine.AITarget;
import com.minecolonies.api.entity.ai.statemachine.states.IAIState;
import com.minecolonies.api.util.InventoryUtils;
import com.minecolonies.core.entity.ai.workers.AbstractEntityAIInteract;
import dev.frosthaven.ranchercompanion.block.HatcheryBlockEntity;
import dev.frosthaven.ranchercompanion.block.TroughBlock;
import dev.frosthaven.ranchercompanion.entity.DrekkiEntity;
import dev.frosthaven.ranchercompanion.entity.DrekkiInteract;
import dev.frosthaven.ranchercompanion.item.DrekkiItems;
import dev.frosthaven.ranchercompanion.life.Life;
import dev.frosthaven.ranchercompanion.life.Vitals;
import dev.frosthaven.ranchercompanion.look.Diet;
import java.util.List;
import java.util.Map;
import java.util.function.Predicate;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.AABB;

/**
 * The rancher's chores at a Drekki Stable (spec, Part 2): it keeps the troughs filled through the colony's requests
 * (StableFood: the trough is the filter), carries the food from the hut to the trough, collects eggs left on the ground
 * inside the stable (and the nest's egg when a breeding waits for the nest) into the hut, feeds hungry hatchlings and
 * hurt drekki by hand (a meal heals) and pets the hatchlings. It never picks a breeding pair. Equipping drekki and
 * repairs are later work (hooks: the TEND state's choices).
 */
public class RancherAI extends AbstractEntityAIInteract<RancherJob, StableBuilding> {
    enum Chore implements IAIState {
        FILL, TEND, EGGS;
        @Override public boolean isOkayToEat() { return true; }
    }

    /** the trough or the drekki the chore in hand is for */
    private BlockPos trough;
    private DrekkiEntity patient;

    public RancherAI(RancherJob job) {
        super(job);
        super.registerTargets(
            new AITarget<IAIState>(IDLE, START_WORKING, 1),
            new AITarget<IAIState>(START_WORKING, this::decide, 20),
            new AITarget<IAIState>(Chore.FILL, this::fill, 10),
            new AITarget<IAIState>(Chore.TEND, this::tend, 10),
            new AITarget<IAIState>(Chore.EGGS, this::eggs, 10));
    }

    @Override
    public Class<StableBuilding> getExpectedBuildingClass() { return StableBuilding.class; }

    private ServerLevel level() { return (ServerLevel) world; }

    /** the last choice, logged when it changes (what the rancher does is otherwise invisible in a log) */
    private String said = "";

    private IAIState chose(IAIState s, String why) {
        if (!why.equals(said)) { said = why; StableCompat.LOG.debug("[rancher] {} at {}: {}", worker.getCitizenData().getName(), building.getPosition().toShortString(), why); }
        return s;
    }

    /** the next chore: eggs on the ground first, a trough that runs low, then a hatchling or a hurt drekki */
    private IAIState decide() {
        if (building.hatchery() == null || building.getBuildingLevel() < 1) return chose(START_WORKING, "not built");
        if (!looseEggs().isEmpty() || nestBlocksBreeding()) return chose(Chore.EGGS, "eggs");
        for (var en : StableFood.serving(level(), building).entrySet()) {
            if (StableFood.held(level(), en.getKey()) >= StableFood.LOW) continue;
            ask(en.getKey(), en.getValue());
            if (has(food(en.getKey(), en.getValue()))) { trough = en.getKey(); return chose(Chore.FILL, "fill " + en.getKey().toShortString() + " " + en.getValue()); }
        }
        patient = needsCare();
        if (patient != null) return chose(Chore.TEND, "tend " + patient.getName().getString());
        if (!walkToBuilding()) return chose(START_WORKING, "to the hut");
        setDelay(40);
        return chose(START_WORKING, "nothing to do (" + StableFood.serving(level(), building) + ")");
    }

    /** a food this trough takes now: its diet's, and its filter's first while it holds any */
    private Predicate<ItemStack> food(BlockPos at, Diet d) {
        List<Item> f = building.lastFoods.getOrDefault(at, List.of());
        return s -> !s.isEmpty() && dev.frosthaven.ranchercompanion.FoodDiets.of(s) == d && TroughBlock.accepts(level(), at, s)
            && (f.isEmpty() || f.contains(s.getItem()) || !hasAny(it -> f.contains(it.getItem())));
    }

    private boolean hasAny(Predicate<ItemStack> p) {
        return InventoryUtils.hasItemInItemHandler(worker.getInventoryCitizen(), p) || InventoryUtils.hasItemInProvider(building, p);
    }

    /** in the rancher's inventory, else taken from the hut */
    private boolean has(Predicate<ItemStack> p) {
        if (InventoryUtils.hasItemInItemHandler(worker.getInventoryCitizen(), p)) return true;
        return InventoryUtils.hasItemInProvider(building, p);
    }

    /** the request for this trough's diet, made once and left open (StableFood.pick picks the foods) */
    private void ask(BlockPos at, Diet d) {
        String key = StableFood.key(d);
        var data = worker.getCitizenData();
        if (building.hasWorkerOpenRequestsFiltered(data.getId(), r -> r.getRequest() instanceof StackList l && key.equals(l.getDescription()))) return;
        List<Item> foods = StableFood.pick(building.lastFoods.getOrDefault(at, List.of()), StableFood.foods(d), i -> StableFood.inColony(building.getColony(), i));
        if (foods.isEmpty()) return;
        List<ItemStack> stacks = foods.stream().map(i -> new ItemStack(i, 64)).toList();
        data.createRequestAsync(new StackList(stacks, key, StableFood.ASK, 1));
    }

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
        if (!walkToWorkPos(front(trough))) return getState();
        int slot = InventoryUtils.findFirstSlotInItemHandlerWith(worker.getInventoryCitizen(), p);
        if (slot < 0) return START_WORKING;
        ItemStack s = worker.getInventoryCitizen().getStackInSlot(slot);
        worker.swing(InteractionHand.MAIN_HAND);
        int put = TroughBlock.fill(level(), trough, s);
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
            if ((hungry || hurt) && !d.ghost() && has(s -> Vitals.eats(d, s))) return d;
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
        if (!walkToWorkPos(d.blockPosition())) return getState();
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

    /** eggs on the ground inside the stable */
    private List<ItemEntity> looseEggs() {
        var c = building.getCorners();
        return world.getEntitiesOfClass(ItemEntity.class, AABB.encapsulatingFullBlocks(c.getA(), c.getB()), e -> e.getItem().is(DrekkiItems.INTRIGUING_EGG.get()));
    }

    /** a breeding whose day is out waits for the nest, which holds an egg */
    private boolean nestBlocksBreeding() {
        return level().getBlockEntity(building.hatchery()) instanceof HatcheryBlockEntity be && be.breeding() && be.hasEgg()
            && dev.frosthaven.ranchercompanion.ranch.Roster.now(level().getServer()) >= be.breedStart() + dev.frosthaven.ranchercompanion.ranch.Roster.DAY;
    }

    /** eggs into the hut: the loose ones, and the nest's when a breeding is due to lay */
    private IAIState eggs() {
        List<ItemEntity> loose = looseEggs();
        if (!loose.isEmpty()) {
            ItemEntity e = loose.get(0);
            if (!walkToWorkPos(e.blockPosition())) return getState();
            if (InventoryUtils.addItemStackToItemHandler(building.getItemHandlerCap(), e.getItem().copy())) e.discard();  /* a full hut leaves it */
            else setDelay(200);
            return START_WORKING;
        }
        if (nestBlocksBreeding()) {
            if (!walkToWorkPos(front(building.hatchery()))) return getState();
            if (level().getBlockEntity(building.hatchery()) instanceof HatcheryBlockEntity be && be.hasEgg()
                && InventoryUtils.addItemStackToItemHandler(building.getItemHandlerCap(), be.eggWithProgress())) be.takeEgg();
        }
        return START_WORKING;
    }
}
