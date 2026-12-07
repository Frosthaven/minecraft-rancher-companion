package dev.frosthaven.ranchercompanion.compat.minecolonies;

import com.minecolonies.api.colony.IColony;
import com.minecolonies.api.colony.IColonyManager;
import com.minecolonies.api.entity.ai.statemachine.states.CitizenAIState;
import com.minecolonies.api.entity.ai.statemachine.states.IState;
import com.minecolonies.api.entity.ai.statemachine.tickratestatemachine.TickingTransition;
import com.minecolonies.api.entity.citizen.happiness.ExpirationBasedHappinessModifier;
import com.minecolonies.api.entity.citizen.happiness.StaticHappinessSupplier;
import com.minecolonies.core.entity.citizen.EntityCitizen;
import com.minecolonies.core.entity.pathfinding.navigation.EntityNavigationUtils;
import dev.frosthaven.ranchercompanion.entity.DrekkiEntity;
import dev.frosthaven.ranchercompanion.entity.DrekkiInteract;
import dev.frosthaven.ranchercompanion.ranch.ColonyRules;
import dev.frosthaven.ranchercompanion.ranch.Ranch;
import dev.frosthaven.ranchercompanion.ranch.Roster;
import dev.frosthaven.ranchercompanion.ranch.Stables;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.InteractionHand;

/**
 * Colonists pet drekki (spec, Part 3): a citizen with nothing to do (MineColonies' IDLE state: no work now, not eating,
 * sleeping or sick) that has a drekki of a Drekki Stable (at home there) or a drekki at a colony job within 16 blocks
 * now and then walks to it and pets it: it swings and looks at it, the drekki gets its hearts, sound, lean-in and
 * Recently pet, as from a player's pet. The citizen gets "Petted a drekki" in its happiness for 2 days (value 1.5 at
 * weight 1; MineColonies' own security weighs 4), kept over a restart and shown in its window by
 * mixin/CitizenHappinessReadMixin. Rate: a citizen looks for a drekki every 0.25 to 0.75 of a day after a pet (30 s
 * after finding none); a drekki takes one citizen's pet per 2 minutes. MineColonies' own decision (work, food, sleep)
 * takes the citizen off a pet at once: the pet never keeps anyone from work.
 */
public final class CitizenPets {
    private CitizenPets() {}

    public static final String HAPPINESS = "drekki_pet";
    static final double VALUE = 1.5;
    static final int DAYS = 2, RANGE = 16, GIVE_UP = 600, DREKKI_REST = 2400;

    enum Pet implements IState { PET }

    /** a citizen's pet in hand: its target and when it set out */
    static final class Task {
        final EntityCitizen citizen;
        DrekkiEntity target;
        long started, due;
        Task(EntityCitizen c) { citizen = c; }
    }

    /** by the entity itself (EntityCitizen's equals is colony and citizen id: a respawned citizen, or another colony's
     *  citizen of the same ids, would pass for one already seen) */
    private static final Map<EntityCitizen, Task> TASKS = new java.util.IdentityHashMap<>();
    /** the last pet: the drekki's entity id (the self test's camera) */
    public static volatile int lastPetDrekki = -1;
    /** when each drekki may be pet by a citizen again (game time) */
    static final Map<UUID, Long> DREKKI_NEXT = new HashMap<>();

    /** once a second: our two transitions on each citizen entity not yet seen (its AI is built on its first tick) */
    static void attach(MinecraftServer s) {
        TASKS.keySet().removeIf(e -> e.isRemoved());  /* an entity gone (died, unloaded): its transitions went with it */
        for (IColony c : IColonyManager.getInstance().getAllColonies())
            for (var data : c.getCitizenManager().getCitizens())
                data.getEntity().ifPresent(e -> {
                    if (!(e instanceof EntityCitizen ec) || TASKS.containsKey(ec) || ec.getCitizenAI() == null) return;
                    Task t = new Task(ec);
                    t.due = ec.level().getGameTime() + 200 + ec.getRandom().nextInt(1200);
                    TASKS.put(ec, t);
                    ec.getCitizenAI().addTransition(new TickingTransition<>(CitizenAIState.IDLE, () -> wants(t), () -> Pet.PET, 40));
                    ec.getCitizenAI().addTransition(new TickingTransition<>(Pet.PET, () -> true, () -> pet(t), 10));
                });
    }

    /** a drekki a citizen may pet: of a Drekki Stable (at home there) or at a colony job, awake, not fighting, rested */
    static boolean pettable(DrekkiEntity d, long now) {
        if (!d.isAlive() || d.isRemoved() || d.ghost() || d.isSleepingLoop() || d.getTarget() != null || d.drekkiId() == null) return false;
        if (DREKKI_NEXT.getOrDefault(d.drekkiId(), 0L) > now) return false;
        Roster.Entry e = Ranch.roster(d.getServer()).get(d.drekkiId());
        if (e == null) return false;
        return e.where == Roster.Where.HOME && e.home != null && Stables.shared.test(e.home) || e.where == Roster.Where.WORK && ColonyRules.colonyRole(e.role);
    }

    private static boolean wants(Task t) {
        long now = t.citizen.level().getGameTime();
        if (now < t.due || t.citizen.isSleeping()) return false;
        var near = t.citizen.level().getEntitiesOfClass(DrekkiEntity.class, t.citizen.getBoundingBox().inflate(RANGE), d -> pettable(d, now));
        if (near.isEmpty()) { t.due = now + 600; return false; }
        t.target = near.get(t.citizen.getRandom().nextInt(near.size()));
        t.started = now;
        DREKKI_NEXT.put(t.target.drekkiId(), now + GIVE_UP);  /* one citizen on its way at a time */
        return true;
    }

    private static IState pet(Task t) {
        long now = t.citizen.level().getGameTime();
        DrekkiEntity d = t.target;
        if (d == null || !d.isAlive() || d.isRemoved() || now - t.started > GIVE_UP) return done(t, now, false);
        if (t.citizen.distanceTo(d) > 2.2) { EntityNavigationUtils.walkToPos(t.citizen, d.blockPosition(), 1, false); return Pet.PET; }
        t.citizen.getNavigation().stop();
        t.citizen.getLookControl().setLookAt(d, 30, 30);
        t.citizen.swing(InteractionHand.MAIN_HAND);
        DrekkiInteract.pet(d);
        lastPetDrekki = d.getId();
        var data = t.citizen.getCitizenData();
        if (data != null) {
            data.getCitizenHappinessHandler().addModifier(new ExpirationBasedHappinessModifier(HAPPINESS, 1.0, new StaticHappinessSupplier(VALUE), DAYS));
            data.markDirty(20);
        }
        return done(t, now, true);
    }

    private static IState done(Task t, long now, boolean petted) {
        t.due = now + 6000 + t.citizen.getRandom().nextInt(12000);
        if (t.target != null && t.target.drekkiId() != null) DREKKI_NEXT.put(t.target.drekkiId(), petted ? now + DREKKI_REST : now);
        t.target = null;
        return CitizenAIState.IDLE;
    }

    /** the GameTests: every citizen near this drekki looks for a drekki now, and the drekki takes a pet now */
    static void dueNow(DrekkiEntity d) {
        DREKKI_NEXT.remove(d.drekkiId());
        long now = d.level().getGameTime();
        for (Task t : TASKS.values()) if (t.citizen.distanceTo(d) <= RANGE) t.due = now;
    }

    /** why a citizen does not pet this drekki now, for a failure message */
    public static String why(DrekkiEntity d) {
        long now = d.level().getGameTime();
        Roster.Entry e = d.drekkiId() == null ? null : Ranch.roster(d.getServer()).get(d.drekkiId());
        return "pettable " + pettable(d, now) + " (sleeping " + d.isSleepingLoop() + ", target " + d.getTarget() + ", ghost " + d.ghost() + ", where " + (e == null ? "-" : e.where)
            + ", shared " + (e != null && e.home != null && Stables.shared.test(e.home)) + "), tasks " + TASKS.size() + " "
            + TASKS.values().stream().map(t -> t.citizen.getCitizenAI().getState() + " due " + (t.due - now) + " target " + (t.target != null)).toList();
    }

    static void clear() { TASKS.clear(); DREKKI_NEXT.clear(); }
}
