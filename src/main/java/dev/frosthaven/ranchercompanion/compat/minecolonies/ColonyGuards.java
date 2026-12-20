package dev.frosthaven.ranchercompanion.compat.minecolonies;

import com.minecolonies.api.IMinecoloniesAPI;
import com.minecolonies.api.colony.IColony;
import com.minecolonies.api.colony.buildings.IBuilding;
import com.minecolonies.api.colony.buildings.IGuardBuilding;
import com.minecolonies.api.colony.buildings.modules.IEntityListModule;
import com.minecolonies.api.colony.buildings.registry.BuildingEntry;
import com.minecolonies.api.entity.citizen.AbstractEntityCitizen;
import com.minecolonies.api.research.util.ResearchConstants;
import dev.frosthaven.ranchercompanion.entity.DrekkiEntity;
import dev.frosthaven.ranchercompanion.ranch.Ranch;
import dev.frosthaven.ranchercompanion.ranch.Roster.Entry;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.OwnableEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;

/**
 * Drekki guards (spec, MineColonies jobs: Guards). The hut's own settings, read through MineColonies' API, say where it
 * goes: rally first, then the task (patrol, by the hut's manual points or around the hut; guard a spot; follow a player;
 * patrol the mine). It fights what the colony's guards fight (MineColonies' monster list less the hut's ignore list),
 * answers a citizen under attack nearby, retreats to the hut at low health when the hut says so (and the colony has the
 * research), and dozes on duty now and then as MineColonies' guards do (SLEEP_LESS lowers the chance), woken by a hit, a
 * hostile nearby or a raid. Its fight is its attack order (order): a citizen guard's target first.
 */
final class ColonyGuards {
    private ColonyGuards() {}

    static final String PATROL = "com.minecolonies.core.guard.setting.patrol", GUARD = "com.minecolonies.core.guard.setting.guard",
        FOLLOW = "com.minecolonies.core.guard.setting.follow", MINE = "com.minecolonies.core.guard.setting.patrol_mine";
    static final int SIGHT = 16, HELP = 32, DOZE_EVERY = 200;

    /** each guard's state between ticks (not saved: a restart starts it fresh at its hut) */
    static final class State {
        BlockPos goal;
        boolean retreating;
        long sleepUntil;
        int nextDoze = DOZE_EVERY;
    }
    static final Map<UUID, State> STATES = new HashMap<>();
    /** huts whose shared patrol cursor we seeded (MineColonies' getNextPatrolTarget needs a first point) */
    /** by building object (a hut picked up and placed again is a new one, its cursor unset again), not by position */
    private static final java.util.Set<IBuilding> SEEDED = java.util.Collections.newSetFromMap(new java.util.WeakHashMap<>());
    /** a citizen attacked: by whom, where, when (game time), per colony */
    record Call(int colony, LivingEntity attacker, BlockPos at, long time) {}
    private static final java.util.List<Call> CALLS = new java.util.ArrayList<>();

    static State state(UUID id) { return STATES.computeIfAbsent(id, k -> new State()); }

    // ---- targets ----------------------------------------------------------------------------------------------------

    static IColony colonyOf(DrekkiEntity d) {
        Entry e = d.drekkiId() == null ? null : Ranch.roster(d.getServer()).get(d.drekkiId());
        return e == null ? null : ColonyJobs.colonyOf(d.getServer(), e);
    }

    /** what a colony guard may fight here */
    static boolean fair(DrekkiEntity d, LivingEntity t) {
        if (t instanceof Player || t instanceof AbstractEntityCitizen || t instanceof DrekkiEntity) return false;
        State s = STATES.get(d.drekkiId());
        if (s != null && s.retreating) return false;
        IColony c = colonyOf(d);
        if (c == null) return false;
        if (t instanceof OwnableEntity o && o.getOwnerUUID() != null && member(c, o.getOwnerUUID())) return false;
        if (d.owner() != null && t instanceof OwnableEntity o && d.owner().equals(o.getOwnerUUID())) return false;
        var key = BuiltInRegistries.ENTITY_TYPE.getKey(t.getType());
        if (!IMinecoloniesAPI.getInstance().getColonyManager().getCompatibilityManager().getAllMonsters().contains(key)) return false;
        IBuilding b = hutOf(d, c);
        if (b != null) {
            var producer = BuildingEntry.getProducer("guard_entity_list");
            if (producer != null && b.hasModule(producer) && b.getModule(producer) instanceof IEntityListModule list) {
                if (t instanceof net.minecraft.world.entity.monster.EnderMan em && havenCompat()) return endermanRule(provoked(em), !list.isEntityInList(key), list.isEntityInList(ENDERMAN_UNPROVOKED), d.getTarget() == t);
                if (list.isEntityInList(key)) return false;
            }
        }
        return true;
    }

    /** Haven Compat's second enderman switch in the guard mob list (Haven Compat 0.52.0, `guards/GuardEndermen`): this id
     *  in the list (an ignore list) means guards also attack calm endermen; absent, calm ones are left alone */
    static final net.minecraft.resources.ResourceLocation ENDERMAN_UNPROVOKED = net.minecraft.resources.ResourceLocation.fromNamespaceAndPath("haven_compat", "enderman_unprovoked");
    /** tests: Haven Compat counted as loaded (true), not loaded (false), or the real answer (null) */
    static Boolean havenCompatForTests;

    static boolean havenCompat() { return havenCompatForTests != null ? havenCompatForTests : net.neoforged.fml.ModList.get().isLoaded("haven_compat"); }

    /** Haven Compat's provoked test: it has a target, is angry or creepy (stared at), or was hit recently */
    static boolean provoked(net.minecraft.world.entity.monster.EnderMan e) {
        return e.getTarget() != null || e.isCreepy() || e.isAngry() || e.getLastHurtByMob() != null;
    }

    /** Haven Compat's EndermanRule, the same answer for a drekki guard as for its citizen guards: a provoked enderman when
     *  "Enderman (Hostile)" is on, a calm one when "Enderman (Unprovoked)" is on; a fight it already started goes on when
     *  the enderman turns calm or provoked */
    static boolean endermanRule(boolean provoked, boolean hostile, boolean unprovoked, boolean fighting) {
        if (provoked) return hostile || (unprovoked && fighting);
        return unprovoked || (hostile && fighting);
    }

    /** a member of the colony: a rank above neutral (hostile and neutral players are listed too, and are not members) */
    static boolean member(IColony c, UUID player) {
        var perms = c.getPermissions();
        if (!perms.getPlayers().containsKey(player)) return false;
        var r = perms.getRank(player);
        return r != perms.getRankHostile() && r != perms.getRankNeutral();
    }

    /** the server stopped: nothing of this game stays for the next (a single-player world opened again) */
    static void clear() { STATES.clear(); SEEDED.clear(); CALLS.clear(); }

    static IBuilding hutOf(DrekkiEntity d, IColony c) {
        Entry e = Ranch.roster(d.getServer()).get(d.drekkiId());
        return e == null || e.post == null ? null : ColonyJobs.hut(c, e.post.pos());
    }

    /** the next target: a citizen's attacker within reach, else the nearest it may fight that it can see */
    static LivingEntity pick(DrekkiEntity d) {
        IColony c = colonyOf(d);
        if (c == null) return null;
        long now = d.level().getGameTime();
        for (Call call : CALLS)
            if (call.colony == c.getID() && now - call.time < 200 && call.attacker.isAlive() && call.attacker.level() == d.level()
                && call.at.distSqr(d.blockPosition()) <= HELP * HELP && fair(d, call.attacker)) return call.attacker;
        IBuilding b = hutOf(d, c);
        int sight = SIGHT + (b instanceof IGuardBuilding g ? g.getBonusVision() : 0);
        LivingEntity best = null;
        for (LivingEntity t : d.level().getEntitiesOfClass(LivingEntity.class, d.getBoundingBox().inflate(sight), e -> fair(d, e)))
            if (d.hasLineOfSight(t) && (best == null || t.distanceToSqr(d) < best.distanceToSqr(d))) best = t;
        return best;
    }

    /** a citizen (or a citizen guard) is hurt by something: nearby drekki guards come */
    static void onCitizenHurt(LivingIncomingDamageEvent ev) {
        if (!(ev.getEntity() instanceof AbstractEntityCitizen citizen) || !(ev.getSource().getEntity() instanceof LivingEntity by) || by instanceof Player) return;
        int colony = citizen.getCitizenColonyHandler().getColonyId();
        long now = citizen.level().getGameTime();
        CALLS.removeIf(call -> now - call.time >= 200 || !call.attacker.isAlive());
        if (CALLS.size() < 64) CALLS.add(new Call(colony, by, citizen.blockPosition(), now));
    }

    /** its attack order at work, so the traits of an order work on duty and steer the guards (Shane, 2026-12-20). In
     *  order: the mob its Provoke holds; the mob a citizen guard of its hut fights; with Provoke ready, a mob that is
     *  after a citizen or another drekki (it pulls that mob onto itself); the mob a guard drekki with Marked fights (the
     *  marked mob: the guards go for it together); else the mob it fights itself. No fight: no order */
    static void order(DrekkiEntity d, Entry e, IColony c, IBuilding b) {
        LivingEntity t = dev.frosthaven.ranchercompanion.trait.FightTraits.held(d);
        if (t != null && !(t.isAlive() && fair(d, t))) t = null;
        if (t == null) t = guardsTarget(d, b);
        if (t == null && dev.frosthaven.ranchercompanion.trait.FightTraits.provokeReady(d)) t = afterOthers(d);
        if (t == null) t = marked(d, e, c);
        if (t != null) { d.ordered = t; if (d.getTarget() != t) d.setTarget(t); }
        else d.ordered = d.getTarget() != null && fair(d, d.getTarget()) ? d.getTarget() : null;
    }

    /** the nearest mob it may fight and can see that is after a citizen or another owned drekki */
    static LivingEntity afterOthers(DrekkiEntity d) {
        LivingEntity best = null;
        for (net.minecraft.world.entity.Mob m : d.level().getEntitiesOfClass(net.minecraft.world.entity.Mob.class, d.getBoundingBox().inflate(SIGHT),
                m -> (m.getTarget() instanceof AbstractEntityCitizen || m.getTarget() instanceof DrekkiEntity o && o != d && o.owned()) && fair(d, m)))
            if (d.hasLineOfSight(m) && (best == null || m.distanceToSqr(d) < best.distanceToSqr(d))) best = m;
        return best;
    }

    /** the marked mob: what a guard drekki of this colony with Marked fights, within HELP. Of several markers, the one
     *  with the lowest id leads; a marker follows only a marker below it (else two would swap targets for good) */
    static LivingEntity marked(DrekkiEntity d, Entry e, IColony c) {
        boolean marker = dev.frosthaven.ranchercompanion.trait.FightTraits.marks(d);
        DrekkiEntity lead = null;
        for (Entry o : Ranch.roster(d.getServer()).inColony(c.getID(), d.level().dimension())) {
            if (o.id.equals(e.id) || o.role != dev.frosthaven.ranchercompanion.ranch.ColonyRules.GUARD) continue;
            DrekkiEntity m = Ranch.liveOf(o.id);
            if (m == null || !m.isAlive() || m.level() != d.level() || !dev.frosthaven.ranchercompanion.trait.FightTraits.marks(m)) continue;
            if (marker && o.id.compareTo(e.id) > 0) continue;
            LivingEntity t = m.ordered;
            if (t == null || !t.isAlive() || t.distanceToSqr(d) > HELP * HELP || !fair(d, t)) continue;
            if (lead == null || m.drekkiId().compareTo(lead.drekkiId()) < 0) lead = m;
        }
        return lead == null ? null : lead.ordered;
    }

    /** the mob a citizen guard of this hut fights now (MineColonies' threat table), fair for the drekki and within HELP */
    static LivingEntity guardsTarget(DrekkiEntity d, IBuilding b) {
        for (var citizen : b.getAllAssignedCitizen()) {
            LivingEntity t = targetOf(d, citizen.getEntity().orElse(null));
            if (t != null) return t;
        }
        return null;
    }

    /** the mob this citizen fights now, when the drekki may fight it too */
    static LivingEntity targetOf(DrekkiEntity d, net.minecraft.world.entity.Entity citizen) {
        if (!(citizen instanceof com.minecolonies.api.entity.ai.combat.threat.IThreatTableEntity guard) || !citizen.isAlive() || citizen.level() != d.level()) return null;
        LivingEntity t = guard.getThreatTable().getTargetMob();
        return t != null && t.isAlive() && t.level() == d.level() && t.distanceToSqr(d) <= HELP * HELP && fair(d, t) ? t : null;
    }

    // ---- once a second at work --------------------------------------------------------------------------------------

    static void work(DrekkiEntity d, Entry e, IColony c, IBuilding b) {
        State s = state(e.id);
        ServerLevel l = (ServerLevel) d.level();
        long now = l.getGameTime();
        BlockPos hut = b.getPosition();
        IGuardBuilding g = b instanceof IGuardBuilding gb ? gb : null;
        /* asleep on duty: a hit, a hostile near, a raid or the time up wakes it */
        if (d.isSleepingLoop()) {
            boolean hostile = !l.getEntitiesOfClass(LivingEntity.class, d.getBoundingBox().inflate(16), x -> fair(d, x)).isEmpty();
            boolean hit = d.getLastHurtByMob() != null && d.tickCount - d.getLastHurtByMobTimestamp() < 40;
            if (now >= s.sleepUntil || hostile || hit || c.getRaiderManager().isRaided()) {
                d.setSleepingLoop(false);
                ColonyJobs.STATUS.put(e.id, "colony.status.on_duty");
            } else return;
        }
        /* retreat at low health, as the hut says (with the colony's research, as for its citizens) */
        boolean mayRetreat = g != null && g.shallRetrieveOnLowHealth() && c.getResearchManager().getResearchEffects().getEffectStrength(ResearchConstants.RETREAT) > 0;
        if (mayRetreat && d.getHealth() < d.getMaxHealth() * 0.2f) s.retreating = true;
        if (s.retreating && d.getHealth() >= d.getMaxHealth() * 0.5f) s.retreating = false;
        if (s.retreating) {
            d.setTarget(null);
            ColonyWalk.goUrgent(d, hut, 2, 1.2, SLACK);  /* no pause for a pet on a retreat */
            ColonyJobs.STATUS.put(e.id, "colony.status.retreating");
            return;
        }
        order(d, e, c, b);
        if (d.getTarget() != null) { ColonyJobs.STATUS.put(e.id, "colony.status.fighting"); return; }
        /* dozing on duty: every 10 s with nothing to fight, 1 in 20, less with SLEEP_LESS. Never in a door or gate, nor
           while it holds one open (review finding 4: a doze stops its walk where it is, and a gate stayed open for the
           whole doze) */
        if ((randomDoze || alwaysDoze) && (s.nextDoze -= 20) <= 0) {
            s.nextDoze = DOZE_EVERY;
            double less = c.getResearchManager().getResearchEffects().getEffectStrength(ResearchConstants.SLEEP_LESS);
            boolean hurt = d.getHealth() < d.getMaxHealth();
            if (!hurt && !d.atJobDoor() && (alwaysDoze || d.getRandom().nextInt(20) == 0 && d.getRandom().nextDouble() < 1 / (1 + less))) {
                d.getNavigation().stop();
                d.setSleepingLoop(true);
                s.sleepUntil = now + 2500 + d.getRandom().nextInt(500);
                ColonyJobs.STATUS.put(e.id, "colony.status.dozing");
                return;
            }
        }
        /* where its task sends it: a rally banner first */
        var rally = g == null ? null : g.getRallyLocation();
        if (rally != null && rally.getDimension().equals(l.dimension())) {
            ColonyWalk.goUrgent(d, clamp(hut, g, rally.getInDimensionLocation()), 3, 1.1, SLACK);  /* nor on a rally */
            ColonyJobs.STATUS.put(e.id, "colony.status.rallying");
            return;
        }
        String task = g == null ? GUARD : g.getTask();
        if (FOLLOW.equals(task)) {
            BlockPos follow = g.getPositionToFollow();
            walk(d, clamp(hut, g, follow), g.isTightGrouping() ? 6 : 15, 1.1);
            ColonyJobs.STATUS.put(e.id, "colony.status.following");
        } else if (GUARD.equals(task)) {
            BlockPos spot = g == null ? null : g.getGuardPos(null);
            walk(d, spot != null ? spot : hut, 3, 1.0);
            ColonyJobs.STATUS.put(e.id, "colony.status.guarding");
        } else if (MINE.equals(task) && g.getMinePos() != null) {
            if (s.goal == null || d.blockPosition().distSqr(s.goal) < 9 || d.getNavigation().isDone() && d.getRandom().nextInt(8) == 0)
                s.goal = g.getMinePos().offset(d.getRandom().nextInt(17) - 8, 0, d.getRandom().nextInt(17) - 8);
            if (walk(d, clamp(hut, g, s.goal), 2, 1.0) == ColonyWalk.Go.NO_PATH) s.goal = null;  /* no way there: another spot next second */
            ColonyJobs.STATUS.put(e.id, "colony.status.patrolling_mine");
        } else {
            if (s.goal == null || d.blockPosition().distSqr(s.goal) < 9 || d.getNavigation().isDone() && d.getRandom().nextInt(6) == 0) s.goal = nextPatrol(d, g, b, l);
            var go = walk(d, s.goal, 2, 1.0);
            if (go == ColonyWalk.Go.NO_PATH || go == ColonyWalk.Go.NEAREST) s.goal = null;  /* a point it cannot reach: on to the next one */
            ColonyJobs.STATUS.put(e.id, "colony.status.patrolling");
        }
    }

    /** the next patrol point: the hut's manual points in order (MineColonies' own cycle; drekki move it only in a hut
     *  with no citizen guard, so they never pull citizens along), else a building of the colony or a spot of loaded ground
     *  inside the colony's land, within the hut's patrol range */
    static BlockPos nextPatrol(DrekkiEntity d, IGuardBuilding g, IBuilding b, ServerLevel l) {
        BlockPos hut = b.getPosition();
        if (g != null && g.shallPatrolManually() && !g.requiresManualTarget()) {
            if (SEEDED.add(b)) g.setTempNextPatrolPoint(hut);  /* its first call would read a citizen that may not be there */
            BlockPos p;
            try { p = g.getNextPatrolTarget(b.getAllAssignedCitizen().isEmpty()); }
            catch (java.util.NoSuchElementException ex) { g.setTempNextPatrolPoint(hut); p = hut; }  /* unseeded after all: seeded now */
            if (p != null && l.isPositionEntityTicking(p)) return p;
        }
        int range = g == null ? 32 : g.getPatrolDistance();
        /* as a citizen guard's automatic patrol: now and then one of the colony's buildings in range, else open ground */
        if (d.getRandom().nextBoolean()) {
            var all = new java.util.ArrayList<>(b.getColony().getServerBuildingManager().getBuildings().keySet());
            java.util.Collections.shuffle(all, new java.util.Random(d.getRandom().nextLong()));
            for (BlockPos p : all) if (p.distSqr(hut) <= (double) range * range && l.isPositionEntityTicking(p)) return p;
        }
        /* open ground only inside the colony's claimed land: the patrol range reaches past the border, and a guard out
           there walked into a neighbor's base (Pom Pom, 2026-11-28) */
        for (int i = 0; i < 24; i++) {
            int x = hut.getX() + d.getRandom().nextInt(range * 2 + 1) - range, z = hut.getZ() + d.getRandom().nextInt(range * 2 + 1) - range;
            BlockPos p = new BlockPos(x, 0, z);
            if (!l.isPositionEntityTicking(p) || !b.getColony().isCoordInColony(l, p)) continue;
            BlockPos top = l.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, p);
            if (dryGround(l, top)) return top;
        }
        return hut;
    }

    /** dry ground to stand on, as MineColonies' own random patrol spots are (its path job wants walkable land): a solid
     *  top underfoot, no water or lava at the spot or under it, and room above. A column's height over a lake is the
     *  water's surface: a guard was sent swimming (Pom Pom, 2026-11-28) */
    static boolean dryGround(ServerLevel l, BlockPos at) {
        BlockPos below = at.below();
        if (!l.getFluidState(at).isEmpty() || !l.getFluidState(below).isEmpty()) return false;
        if (!l.getBlockState(below).isFaceSturdy(l, below, net.minecraft.core.Direction.UP)) return false;
        return l.getBlockState(at).getCollisionShape(l, at).isEmpty() && l.getBlockState(at.above()).getCollisionShape(l, at.above()).isEmpty();
    }

    /** where a guard may stand in a fight (a ranged one backing off): within its hut's patrol range, on its colony's
     *  land, as its patrol spots are; the hut and colony looked up once */
    static java.util.function.Predicate<BlockPos> area(DrekkiEntity d) {
        IColony c = colonyOf(d);
        IBuilding b = c == null ? null : hutOf(d, c);
        if (b == null) return p -> false;
        int range = b instanceof IGuardBuilding g ? g.getPatrolDistance() : 32;
        BlockPos hut = b.getPosition();
        var l = d.level();
        return p -> p.distSqr(hut) <= (double) range * range && c.isCoordInColony(l, p);
    }

    /** a spot no farther from the hut than its patrol range, in loaded ground (else the hut) */
    static BlockPos clamp(BlockPos hut, IGuardBuilding g, BlockPos to) {
        if (to == null) return hut;
        int range = g == null ? 64 : g.getPatrolDistance();
        return to.distSqr(hut) <= (double) range * range ? to : hut;
    }

    /** a guard sees and fights from here: a spot it cannot reach is good enough within this many blocks */
    static final int SLACK = 8;
    /** off in the GameTests (ColonyTestKit.clearStale): a random doze stopped a walk test about one run in four; the doze
     *  tests doze on purpose (WalkTestKit.doze) */
    static boolean randomDoze = true;
    /** tests: every doze roll dozes (each 10 s, where a doze may happen) */
    static boolean alwaysDoze;

    /** walks there unless within reach (the run speed when far; ColonyWalk) */
    static ColonyWalk.Go walk(DrekkiEntity d, BlockPos to, int reach, double speed) { return ColonyWalk.go(d, to, reach, speed, SLACK); }
}
