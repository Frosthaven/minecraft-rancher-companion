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
    /** a pet from where a citizen's walk stalled, within this */
    static final double REACH_STALLED = 3.5;

    enum Pet implements IState { PET }

    /** a citizen's pet in hand: its target and when it set out */
    static final class Task {
        final EntityCitizen citizen;
        DrekkiEntity target;
        long started, due;
        /** the nearest it came to its drekki on this walk (a give-up's line), and when it last came nearer */
        double nearest;
        long nearerAt;
        /** when the drekki began to wait for this citizen (game time), or -1 */
        long holdFrom = -1;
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

    /** alive, awake and not fighting (no attack target) */
    static boolean willing(DrekkiEntity d) {
        return d.isAlive() && !d.isRemoved() && !d.ghost() && !d.isSleepingLoop() && d.getTarget() == null && d.drekkiId() != null;
    }

    /** a drekki a citizen may pet: of a Drekki Stable (at home there) or at a colony job, awake, not fighting, rested */
    static boolean pettable(DrekkiEntity d, long now) {
        if (!willing(d)) return false;
        if (DREKKI_NEXT.getOrDefault(d.drekkiId(), 0L) > now) return false;
        Roster.Entry e = Ranch.roster(d.getServer()).get(d.drekkiId());
        if (e == null) return false;
        return e.where == Roster.Where.HOME && e.home != null && Stables.shared.test(e.home) || e.where == Roster.Where.WORK && ColonyRules.colonyRole(e.role);
    }

    private static boolean wants(Task t) {
        long now = t.citizen.level().getGameTime();
        if (t.target != null) {  /* MineColonies took it off its walk (work, food, sleep, a raid) */
            say("[drekki pets] {} stopped walking to {}: MineColonies took it ({}), {} s in", citizen(t), drekki(t.target), t.citizen.getCitizenAI().getState(), (now - t.started) / 20);
            if (t.target.drekkiId() != null) DREKKI_NEXT.put(t.target.drekkiId(), now);
            t.target = null;
        }
        if (now < t.due || t.citizen.isSleeping()) return false;
        var near = t.citizen.level().getEntitiesOfClass(DrekkiEntity.class, t.citizen.getBoundingBox().inflate(RANGE), d -> pettable(d, now));
        if (near.isEmpty()) { t.due = now + 600; notPettable(t, now); return false; }
        t.target = near.get(t.citizen.getRandom().nextInt(near.size()));
        t.started = now; t.holdFrom = -1; t.nearest = Double.MAX_VALUE; t.nearerAt = now;
        DREKKI_NEXT.put(t.target.drekkiId(), now + GIVE_UP);  /* one citizen on its way at a time */
        say("[drekki pets] {} sets out to pet {} ({} blocks)", citizen(t), drekki(t.target), String.format("%.1f", t.citizen.distanceTo(t.target)));
        return true;
    }

    // ---- the live measure (0.11.7): one line when a citizen sets out, one when it ends, and why a near one is not pettable

    /** when each drekki's "not pettable" line may come again (game time): once per drekki per 5 minutes */
    static final Map<UUID, Long> WHY_NEXT = new HashMap<>();
    static final int WHY_EVERY = 6000;

    /** tests: every [drekki pets] line, as logged (null: not kept) */
    public static java.util.List<String> linesForTests;

    static void say(String format, Object... args) {
        ColonyCompat.LOG.info(format, args);
        if (linesForTests != null) linesForTests.add(org.slf4j.helpers.MessageFormatter.arrayFormat(format, args).getMessage());
    }

    static String citizen(Task t) {
        var data = t.citizen.getCitizenData();
        return "citizen " + (data == null ? "?" : data.getName() + " #" + data.getId()) + " (colony " + (data == null ? "?" : data.getColony().getID()) + ")";
    }

    static String drekki(DrekkiEntity d) {
        Roster.Entry e = d.drekkiId() == null ? null : Ranch.roster(d.getServer()).get(d.drekkiId());
        String role = e == null ? "?" : e.where == Roster.Where.WORK ? (e.role == ColonyRules.COURIER ? "courier" : e.role == ColonyRules.GUARD ? "guard" : "job " + e.role) : e.where == Roster.Where.HOME ? "stable" : e.where.name().toLowerCase();
        return d.getName().getString() + " [" + (d.drekkiId() == null ? "?" : d.drekkiId().toString().substring(0, 8)) + ", " + role + "]";
    }

    /** why a drekki is not pettable now, or null when it is not one citizens pet at all (wild, out, at a plain hatchery) */
    static String reason(DrekkiEntity d, long now) {
        if (d.drekkiId() == null) return null;
        Roster.Entry e = Ranch.roster(d.getServer()).get(d.drekkiId());
        if (e == null || !(e.where == Roster.Where.HOME && e.home != null && Stables.shared.test(e.home) || e.where == Roster.Where.WORK && ColonyRules.colonyRole(e.role))) return null;
        if (d.ghost()) return "a ghost";
        if (d.getTarget() != null) return "in a fight (target " + d.getTarget().getName().getString() + ")";
        if (d.isSleepingLoop()) return "asleep or dozing";
        long next = DREKKI_NEXT.getOrDefault(d.drekkiId(), 0L);
        if (next > now) return "resting or another citizen on its way (" + (next - now) / 20 + " s)";
        return null;
    }

    static void notPettable(Task t, long now) {
        for (DrekkiEntity d : t.citizen.level().getEntitiesOfClass(DrekkiEntity.class, t.citizen.getBoundingBox().inflate(RANGE))) {
            if (d.drekkiId() == null || WHY_NEXT.getOrDefault(d.drekkiId(), 0L) > now) continue;
            String why = reason(d, now);
            if (why == null) continue;
            WHY_NEXT.put(d.drekkiId(), now + WHY_EVERY);
            say("[drekki pets] {} looked; {} is near ({} blocks) but not pettable: {}", citizen(t), drekki(d), String.format("%.1f", t.citizen.distanceTo(d)), why);
        }
    }

    static String path(EntityCitizen c) {
        return c.getNavigation() instanceof com.minecolonies.core.entity.pathfinding.navigation.MinecoloniesAdvancedPathNavigate n && n.getPathResult() != null ? String.valueOf(n.getPathResult().getStatus()) : "none";
    }

    private static IState pet(Task t) {
        long now = t.citizen.level().getGameTime();
        DrekkiEntity d = t.target;
        if (d == null || !willing(d)) {  /* gone, asleep, or in a fight now: not petted */
            say("[drekki pets] {} stopped walking to {}: {}", citizen(t), d == null ? "?" : drekki(d), d == null || !d.isAlive() || d.isRemoved() ? "it is gone" : reason(d, now));
            return done(t, now, false);
        }
        double dist = t.citizen.distanceTo(d);
        if (dist < t.nearest - 0.1) { t.nearest = dist; t.nearerAt = now; }
        if (now - t.started > GIVE_UP) {
            giveUps++;
            lastGiveUp = String.format("%.1f blocks away (nearest %.1f), the drekki %s", t.citizen.distanceTo(d), t.nearest, d.getDeltaMovement().horizontalDistanceSqr() > 1e-4 ? "walking" : "standing");
            say("[drekki pets] {} gave up on {} after {} s: {}, citizen {}, its path {}", citizen(t), drekki(d), GIVE_UP / 20, lastGiveUp, t.citizen.getCitizenAI().getState(), path(t.citizen));
            return done(t, now, false);
        }
        /* close enough: within 2.2, or as near as its walk gets it (no nearer for 2 s) within 3.5 and in sight. A drekki
           standing where a citizen cannot stand beside it (in a hut's corner, on a step; 2026-12-11: her courier inside
           its warehouse, the citizen stuck at 2.5 for the whole 30 s) is petted from there */
        boolean close = dist <= 2.2 || dist <= REACH_STALLED && now - t.nearerAt >= 40 && t.citizen.hasLineOfSight(d);
        if (!close) { EntityNavigationUtils.walkToPos(t.citizen, d.blockPosition(), 1, false); return Pet.PET; }
        pets++;
        say("[drekki pets] {} petted {} after {} s", citizen(t), drekki(d), (now - t.started) / 20);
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
        t.due = restForTests >= 0 ? now + restForTests : now + 6000 + t.citizen.getRandom().nextInt(12000);
        if (t.target != null && t.target.drekkiId() != null) DREKKI_NEXT.put(t.target.drekkiId(), petted ? now + (restForTests >= 0 ? restForTests : DREKKI_REST) : now);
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

    /** pets done and walks given up since the server started (tests), and the last give-up's distances */
    public static int pets, giveUps;
    public static String lastGiveUp = "";
    /** tests: a citizen looks again, and a drekki takes the next pet, this many ticks after a pet (-1: the real rates) */
    public static int restForTests = -1;

    /** a working drekki waits for a citizen coming to pet it within this (the citizen's search range, so from the moment it
     *  sets out; 6 blocks let a courier on a long round walk away from a citizen 12 blocks behind), at most this long per
     *  pet (0.11.7) */
    static final double HOLD_NEAR = RANGE + 2;
    static final int HOLD = 200;

    /**
     * A citizen is on its way to pet this drekki (within 18 blocks): the drekki's job walk waits (ColonyWalk.go), at most
     * 10 s per pet, and it looks at the citizen. 0.11.6's guards walked their patrol without a pause (MineColonies'
     * navigation; the old walk's pauses were gone) and a citizen walking to a guard that never stood still gave up 6
     * times in 16 in her colony (0.11.5: 0 in 23).
     */
    public static boolean awaited(DrekkiEntity d) {
        if (TASKS.isEmpty() || !willing(d)) return false;
        long now = d.level().getGameTime();
        for (Task t : TASKS.values()) {
            if (t.target != d || t.citizen.isRemoved() || t.citizen.getCitizenAI() == null || t.citizen.getCitizenAI().getState() != Pet.PET) continue;
            if (now - t.started > GIVE_UP || t.citizen.distanceTo(d) > HOLD_NEAR) continue;
            if (t.holdFrom < 0) t.holdFrom = now;
            if (now - t.holdFrom > HOLD) continue;
            d.getLookControl().setLookAt(t.citizen, 30, 30);
            return true;
        }
        return false;
    }

    /** tests: this citizen looks for a drekki now, as its IDLE transition does (a citizen in a leisure state looks only when
     *  it is IDLE again); true when it would set out */
    static boolean lookForTests(net.minecraft.world.entity.Entity citizen) {
        Task t = citizen instanceof EntityCitizen ec ? TASKS.get(ec) : null;
        if (t == null || t.target != null) return false;
        t.due = citizen.level().getGameTime();
        boolean out = wants(t);
        if (out) done(t, citizen.level().getGameTime(), false);  /* only a look: no walk without the AI's own transition */
        return out;
    }

    /** tests: a citizen is on its way to pet this drekki */
    static boolean comingFor(DrekkiEntity d) {
        for (Task t : TASKS.values()) if (t.target == d && t.citizen.getCitizenAI() != null && t.citizen.getCitizenAI().getState() == Pet.PET) return true;
        return false;
    }

    static void clear() { TASKS.clear(); DREKKI_NEXT.clear(); WHY_NEXT.clear(); }
}
