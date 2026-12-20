package dev.frosthaven.ranchercompanion.trait;

import dev.frosthaven.ranchercompanion.RancherCompanion;
import dev.frosthaven.ranchercompanion.entity.DrekkiEntity;
import dev.frosthaven.ranchercompanion.life.Vitals;
import dev.frosthaven.ranchercompanion.ranch.Ranch;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.stats.Stats;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Creeper;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.monster.hoglin.Hoglin;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.entity.projectile.ShulkerBullet;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.LightBlock;
import net.minecraft.world.level.block.TorchBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.NeoForgeMod;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.EntityLeaveLevelEvent;
import net.neoforged.neoforge.event.entity.ProjectileImpactEvent;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.player.PlayerWakeUpEvent;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.event.level.block.CropGrowEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/**
 * The fifteen traits that were the biome traits, learned from activities since 2026-11-23 (spec, Traits; the sheet's
 * Activity Traits tab, rows 31 to 45): how each is learned, and what the nine that need no rider do. Four Winds,
 * Predator's Eye, Ocean Walker, Lava Walker, Leap of Faith and Wings of Hope are learned here and act when riding exists.
 */
public final class RoamTraits {
    private RoamTraits() {}

    /** one player's counts toward the distance and look traits */
    private static final class Trail {
        final Map<ResourceLocation, Integer> stat = new HashMap<>();
        final Map<Trait, Double> owed = new HashMap<>();
        final Set<UUID> spotted = new HashSet<>();
        Vec3 at;
        float peakFall;
        long landedAt = Long.MIN_VALUE, fallHurtAt = Long.MIN_VALUE;
    }
    private static final Map<UUID, Trail> TRAILS = new HashMap<>();

    /** distance by the game's own statistics, in centimetres: the stat, the trait, the centimetres one count takes */
    private record Road(ResourceLocation stat, Trait trait, int step) {}
    private static final Road[] ROADS = {
        new Road(Stats.SPRINT_ONE_CM, Trait.OPEN_ROAD, 10000),      /* 20 counts: 2,000 blocks */
        new Road(Stats.SWIM_ONE_CM, Trait.DOWNSTREAM, 5000),        /* 10 counts: 500 blocks */
        new Road(Stats.BOAT_ONE_CM, Trait.OCEAN_WALKER, 10000),     /* 10 counts: 1,000 blocks */
        new Road(Stats.HORSE_ONE_CM, Trait.FOUR_WINDS, 10000),      /* horse, donkey, mule or camel: 1,000 blocks */
        new Road(Stats.STRIDER_ONE_CM, Trait.LAVA_WALKER, 3000),    /* 300 blocks */
    };
    /** travel counts while the drekki follows: a runner, a boat or a horse leaves it more than 10 blocks behind between its catch-ups */
    public static final double ROAD_RANGE = 48;
    static final double SNOW_STEP = 30;  /* Frost Strider: 10 counts, 300 blocks on snow or ice */

    private static final ResourceLocation SPEED = OpenRoad.AURA, SWIM = Downstream.AURA_SWIM, AIR = Downstream.AURA_AIR,
        ROAD_SWIM = OpenRoad.AURA_SWIM;
    /** Inverse Luminance: where each drekki's light stands */
    private record Lamp(ServerLevel level, BlockPos pos) {}
    private static final Map<UUID, Lamp> LAMPS = new HashMap<>();
    /** Draconic Vampirism: the game time a healer's second began, and what it has healed in it */
    private static final Map<UUID, long[]> FED = new HashMap<>();
    public static final float VAMPIRISM = 0.10f, VAMPIRISM_CAP = 2, VAMPIRISM_HIT = 1;

    private static ResourceLocation id(String path) { return ResourceLocation.fromNamespaceAndPath(RancherCompanion.ID, path); }

    public static void register(IEventBus bus) {
        bus.addListener(PlayerTickEvent.Post.class, e -> { if (e.getEntity() instanceof ServerPlayer p) tick(p); });
        bus.addListener(ServerTickEvent.Post.class, e -> { if (e.getServer().getTickCount() % 5 == 0) lamps(); if (e.getServer().getTickCount() % 20 == 0) auras(); });
        bus.addListener(LivingDeathEvent.class, RoamTraits::kill);
        bus.addListener(LivingDamageEvent.Post.class, RoamTraits::hurt);
        bus.addListener(BlockEvent.BreakEvent.class, e -> {
            if (e.getPlayer() instanceof ServerPlayer p && e.getState().getBlock() instanceof CropBlock c && c.isMaxAge(e.getState())) Traits.activity(p, Trait.HOMES_GARDENS);
        });
        bus.addListener(BlockEvent.EntityPlaceEvent.class, e -> {
            if (e.getEntity() instanceof ServerPlayer p && e.getPlacedBlock().getBlock() instanceof TorchBlock) Traits.activity(p, Trait.INVERSE_LUMINANCE);
        });
        bus.addListener(PlayerWakeUpEvent.class, e -> {  /* the night slept through: the game wakes everyone, no one left the bed */
            if (e.getEntity() instanceof ServerPlayer p && !e.wakeImmediately() && !e.updateLevel()) Traits.activity(p, Trait.HIBERNATION);
        });
        bus.addListener(ProjectileImpactEvent.class, e -> {  /* counted at the hit: Balm & Salve may stop the Levitation */
            if (e.getProjectile() instanceof ShulkerBullet && e.getRayTraceResult() instanceof EntityHitResult hit && hit.getEntity() instanceof ServerPlayer p) Traits.activity(p, Trait.WINGS_OF_HOPE);
        });
        bus.addListener(CropGrowEvent.Post.class, RoamTraits::grown);
        bus.addListener(EntityJoinLevelEvent.class, e -> { if (!e.getLevel().isClientSide && e.getEntity() instanceof Creeper c) repel(c); });
        bus.addListener(EntityLeaveLevelEvent.class, e -> { if (e.getEntity() instanceof DrekkiEntity d && !e.getLevel().isClientSide) dark(d.getUUID()); });
    }

    public static void clear() {
        for (UUID id : new java.util.ArrayList<>(LAMPS.keySet())) dark(id);
        TRAILS.clear(); FED.clear(); OWN.clear();
    }

    public static void forget(UUID player) { TRAILS.remove(player); }

    // ---- learning ----

    public static void tick(ServerPlayer p) {
        Trail t = TRAILS.computeIfAbsent(p.getUUID(), k -> new Trail());
        boolean watched = Traits.learner(p) != null, followed = Traits.learner(p, ROAD_RANGE) != null;
        if (p.tickCount % 20 == 0) {
            for (Road r : ROADS) {
                int now = p.getStats().getValue(Stats.CUSTOM.get(r.stat));
                Integer was = t.stat.put(r.stat, now);
                if (was != null && followed && now > was) owe(p, t, r.trait, now - was, r.step);
            }
            modifiers(p);
        }
        /* Frost Strider: on foot over snow or ice */
        Vec3 at = p.position();
        if (t.at != null && followed && p.onGround() && !p.isPassenger() && snowy(p)) owe(p, t, Trait.FROST_STRIDER, Math.hypot(at.x - t.at.x, at.z - t.at.z), SNOW_STEP);
        t.at = at;
        /* Predator's Eye: a different hostile mob in the spyglass each time */
        if (watched && p.isScoping() && p.tickCount % 5 == 0) {
            Vec3 eye = p.getEyePosition(), to = eye.add(p.getViewVector(1).scale(64));
            var hit = ProjectileUtil.getEntityHitResult(p, eye, to, p.getBoundingBox().expandTowards(p.getViewVector(1).scale(64)).inflate(1), en -> en instanceof Enemy && en.isAlive(), 64 * 64);
            if (hit != null && p.hasLineOfSight(hit.getEntity()) && t.spotted.add(hit.getEntity().getUUID())) Traits.activity(p, Trait.PREDATORS_EYE);
        }
        /* Leap of Faith: a fall of 30 blocks or more that ended without fall damage (water, hay, slime) */
        if (p.fallDistance > t.peakFall) t.peakFall = p.fallDistance;
        else if (p.fallDistance == 0 && t.peakFall > 0) {
            if (t.peakFall >= 30) t.landedAt = p.level().getGameTime();
            t.peakFall = 0;
        }
        if (t.landedAt != Long.MIN_VALUE && p.level().getGameTime() >= t.landedAt + 2) {
            if (p.isAlive() && t.fallHurtAt < t.landedAt - 2) Traits.activity(p, Trait.LEAP_OF_FAITH);
            t.landedAt = Long.MIN_VALUE;
        }
    }

    private static void owe(ServerPlayer p, Trail t, Trait trait, double amount, double step) {
        double owed = t.owed.merge(trait, amount, Double::sum);
        while (owed >= step) { owed -= step; Traits.activity(p, trait, ROAD_RANGE); }
        t.owed.put(trait, owed);
    }

    private static boolean snowy(Player p) {
        BlockState feet = p.level().getBlockState(p.blockPosition()), under = p.level().getBlockState(p.getOnPos());
        return feet.is(BlockTags.SNOW) || under.is(BlockTags.SNOW) || under.is(BlockTags.ICE);
    }

    private static void kill(LivingDeathEvent e) {
        if (e.getEntity().level().isClientSide || !(e.getSource().getEntity() instanceof ServerPlayer p)) return;
        if (e.getEntity() instanceof Creeper) Traits.activity(p, Trait.NATURAL_REPELLANT);
        if (e.getEntity() instanceof Hoglin) Traits.activity(p, Trait.HOGLIN_WARD);
        if (e.getEntity() instanceof Enemy && p.getHealth() <= 6) Traits.activity(p, Trait.DRACONIC_VAMPIRISM);  /* at 3 hearts or less */
    }

    // ---- effects ----

    /** a drekki with the trait helps this entity here: the server asks the trait index, the client the drekki it sees
     *  (their traits and owner are synched). For rules the game checks on both sides: movement, powder snow. */
    public static boolean near(Entity e, Trait t) {
        /* the server: any ally (combat/Allies), except a mount a player steers: its rider's game moves it and answers only
           for its own player, so the server gives the same answer (no "moved wrongly" snap-backs on powder snow) */
        if (!e.level().isClientSide) return !(e instanceof Player) && e.getControllingPassenger() instanceof Player ? false : Traits.near(e, t) != null;
        if (!(e instanceof Player p)) return false;  /* a game moves only its player */
        for (DrekkiEntity d : e.level().getEntitiesOfClass(DrekkiEntity.class, e.getBoundingBox().inflate(Traits.RANGE), x -> p.getUUID().equals(x.owner())))
            if (holds(d, t) && d.distanceToSqr(e) <= Traits.RANGE * Traits.RANGE) return true;
        return false;
    }

    static boolean holds(DrekkiEntity d, Trait t) {
        if (d.ghost()) return false;
        for (Tag tag : d.traitView().getList("traits", Tag.TAG_STRING)) if (tag.getAsString().equals(t.id)) return true;
        return false;
    }

    /** The Open Road and Downstream: the owner's speed, swim speed and breath while a holder is within 10 blocks (the
     *  holder's own Open Road bonus is OpenRoad's) */
    private static void modifiers(ServerPlayer p) {
        set(p, Attributes.MOVEMENT_SPEED, SPEED, 0.10, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL, Traits.near(p, Trait.OPEN_ROAD) != null);
        boolean stream = Traits.near(p, Trait.DOWNSTREAM) != null;
        set(p, NeoForgeMod.SWIM_SPEED, SWIM, Downstream.STROKE - 1, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL, stream);
        set(p, Attributes.OXYGEN_BONUS, AIR, Downstream.AIR, AttributeModifier.Operation.ADD_VALUE, stream);  /* air lasts 1.25 times as long */
    }

    /** The Open Road and Downstream for the friendly mobs near a holder (combat/Allies; a player's are set each tick above):
     *  the same bonuses, renewed each second, kept 1.5 s (AllyEffects.timed) */
    /** Open Road on a mob ally: +10% in blocks a second. A mob's pace grows with the square of its speed value (a player's
     *  does not: its input is its keys), so the root of 1.1 (was +0.10, a 21% faster walk) */
    public static final double ROAD_MOB = OpenRoad.ROOT;

    /** Open Road given to a mob ally by a holder (the test measures it) */
    public static void roadOn(DrekkiEntity by, net.minecraft.world.entity.LivingEntity ally) { ROAD.apply(by, ally); }

    /** the auras on a mob ally. Open Road: the root of 1.1 on its speed (its walk) and on its swim speed (its stroke is
     *  linear in each, so both roots make 1.1 in water too; before 2026-12-20 its swim was the root alone, about +4.9%).
     *  A drekki ally takes only the speed root: its stroke grows with the square of that value (entity/Swim).
     *  Downstream: a quarter on its swim speed (linear) and its air */
    private static final dev.frosthaven.ranchercompanion.combat.AllyEffects.Effect
        ROAD_WALK = dev.frosthaven.ranchercompanion.combat.AllyEffects.timed(SPEED, Attributes.MOVEMENT_SPEED, 0.10, ROAD_MOB, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL, 30),
        ROAD_STROKE = dev.frosthaven.ranchercompanion.combat.AllyEffects.timed(ROAD_SWIM, NeoForgeMod.SWIM_SPEED, ROAD_MOB, ROAD_MOB, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL, 30),
        STREAM_STROKE = dev.frosthaven.ranchercompanion.combat.AllyEffects.timed(SWIM, NeoForgeMod.SWIM_SPEED, Downstream.STROKE - 1, Downstream.STROKE - 1, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL, 30),
        STREAM_AIR = dev.frosthaven.ranchercompanion.combat.AllyEffects.timed(AIR, Attributes.OXYGEN_BONUS, Downstream.AIR, Downstream.AIR, AttributeModifier.Operation.ADD_VALUE, 30);
    /** a holder has its own bonus (OpenRoad, Downstream): another holder's aura passes it by, so it is never given twice */
    private static final dev.frosthaven.ranchercompanion.combat.AllyEffects.Effect ROAD = mobOnly((by, a) -> { if (!(a instanceof DrekkiEntity o && OpenRoad.holds(o))) { ROAD_WALK.apply(by, a); if (!(a instanceof DrekkiEntity)) ROAD_STROKE.apply(by, a); } }),
        STREAM = mobOnly((by, a) -> { if (!(a instanceof DrekkiEntity o && Downstream.holds(o))) { STREAM_STROKE.apply(by, a); STREAM_AIR.apply(by, a); } });

    /** Downstream given to a mob ally by a holder (the test measures it) */
    public static void streamOn(DrekkiEntity by, net.minecraft.world.entity.LivingEntity ally) { STREAM.apply(by, ally); }

    private static dev.frosthaven.ranchercompanion.combat.AllyEffects.Effect mobOnly(dev.frosthaven.ranchercompanion.combat.AllyEffects.Effect e) {
        return (by, a) -> { if (!(a instanceof Player)) e.apply(by, a); };
    }

    private static void auras() {
        for (DrekkiEntity d : Traits.holders(Trait.OPEN_ROAD)) if (d.isAlive()) dev.frosthaven.ranchercompanion.combat.AllyEffects.apply(d, Traits.RANGE, dev.frosthaven.ranchercompanion.combat.Allies.Players.OWNER, false, ROAD);
        for (DrekkiEntity d : Traits.holders(Trait.DOWNSTREAM)) if (d.isAlive()) dev.frosthaven.ranchercompanion.combat.AllyEffects.apply(d, Traits.RANGE, dev.frosthaven.ranchercompanion.combat.Allies.Players.OWNER, false, STREAM);
    }

    private static void set(LivingEntity e, Holder<Attribute> attribute, ResourceLocation id, double amount, AttributeModifier.Operation op, boolean on) {
        var a = e.getAttribute(attribute);
        if (a == null || a.hasModifier(id) == on) return;
        if (on) a.addTransientModifier(new AttributeModifier(id, amount, op)); else a.removeModifier(id);
    }

    /** Homes & Gardens: a crop that grew within 20 blocks of a holder grows one more step one time in four */
    private static void grown(CropGrowEvent.Post e) {
        if (!(e.getLevel() instanceof ServerLevel level) || !(e.getState().getBlock() instanceof CropBlock crop)) return;
        BlockPos pos = e.getPos();
        for (DrekkiEntity d : Traits.holders(Trait.HOMES_GARDENS)) {
            if (d.level() != level || !d.isAlive() || d.distanceToSqr(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5) > 20 * 20) continue;
            BlockState now = level.getBlockState(pos);
            if (now.getBlock() == crop && !crop.isMaxAge(now) && level.random.nextInt(4) == 0) level.setBlock(pos, crop.getStateForAge(crop.getAge(now) + 1), 2);
            return;
        }
    }

    /** Natural Repellant: a creeper keeps away from a holder as it does from a cat (6 blocks). Its own goal: the game's
     *  avoid goal asks whether the creeper could attack what it avoids, and a drekki is often not attackable. */
    private static void repel(Creeper c) {
        c.goalSelector.addGoal(3, new net.minecraft.world.entity.ai.goal.Goal() {
            private net.minecraft.world.level.pathfinder.Path path;
            { setFlags(java.util.EnumSet.of(Flag.MOVE)); }
            @Override public boolean canUse() {
                DrekkiEntity from = null;
                for (DrekkiEntity d : Traits.holders(Trait.NATURAL_REPELLANT))
                    if (d.level() == c.level() && d.isAlive() && d.distanceToSqr(c) <= 6 * 6 && (from == null || d.distanceToSqr(c) < from.distanceToSqr(c))) from = d;
                if (from == null) return false;
                Vec3 to = net.minecraft.world.entity.ai.util.DefaultRandomPos.getPosAway(c, 16, 7, from.position());
                if (to == null || from.distanceToSqr(to) < from.distanceToSqr(c)) return false;
                path = c.getNavigation().createPath(to.x, to.y, to.z, 0);
                return path != null;
            }
            @Override public boolean canContinueToUse() { return !c.getNavigation().isDone(); }
            @Override public void start() { c.getNavigation().moveTo(path, 1.2); }
        });
    }

    /** Hoglin Ward, from the hoglin sensor's mixin: with no warped fungus near, a holder within 8 blocks is what it avoids */
    public static Optional<BlockPos> ward(ServerLevel level, Hoglin h) {
        for (DrekkiEntity d : Traits.holders(Trait.HOGLIN_WARD))
            if (d.level() == level && d.isAlive() && d.distanceToSqr(h) <= 8 * 8) return Optional.of(d.blockPosition());
        return Optional.empty();
    }

    /** Hibernation Plan, from the player's exhaustion mixin: a third less while a holder is within 10 blocks */
    public static float exhaustion(Player p, float amount) {
        return !p.level().isClientSide && Traits.near(p, Trait.HIBERNATION) != null ? amount * 0.67f : amount;
    }

    /** Draconic Vampirism (Shane, 2026-12-08: it reaches every ally): a tenth of the damage the drekki's owner or any
     *  friendly unit near it (combat/Allies, Traits' 10 blocks) deals comes back to that unit as health, from ONE
     *  allowance per drekki of 2 health a second shared by all of them (first come, first served within the second). A
     *  unit near two holders takes its tenth from the first with room, the rest from the next. A unit at full health takes
     *  nothing. The drekki's own share from its own hits stays apart: at most 1 a hit, 2 a second, its own window */
    private static void hurt(LivingDamageEvent.Post e) {
        LivingEntity victim = e.getEntity();
        if (victim.level().isClientSide || e.getNewDamage() <= 0) return;
        if (victim instanceof ServerPlayer p && e.getSource().is(DamageTypeTags.IS_FALL)) TRAILS.computeIfAbsent(p.getUUID(), k -> new Trail()).fallHurtAt = p.level().getGameTime();
        Entity by = e.getSource().getEntity();
        if (by == victim || !(by instanceof LivingEntity hitter) || !hitter.isAlive()) return;
        if (by instanceof DrekkiEntity d && !d.life.ghost && d.life.traits.contains(Trait.DRACONIC_VAMPIRISM.id)) {
            float h = feed(OWN, d.getUUID(), d.level().getGameTime(), Math.min(e.getNewDamage(), VAMPIRISM_HIT / VAMPIRISM) * VAMPIRISM);
            if (h > 0) Vitals.ownHeal(d, h);
            return;
        }
        float want = Math.min(e.getNewDamage() * VAMPIRISM, hitter.getMaxHealth() - hitter.getHealth());
        for (DrekkiEntity d : Traits.holders(Trait.DRACONIC_VAMPIRISM)) {
            if (want <= 0) return;
            if (d.level() != hitter.level() || !d.isAlive() || d.life.ghost || d.distanceToSqr(hitter) > Traits.RANGE * Traits.RANGE
                || !dev.frosthaven.ranchercompanion.combat.Allies.is(d, hitter, dev.frosthaven.ranchercompanion.combat.Allies.Players.OWNER)) continue;
            float h = feed(SHARED, d.getUUID(), d.level().getGameTime(), want);
            if (h <= 0) continue;
            dev.frosthaven.ranchercompanion.combat.AllyEffects.heal(h).apply(d, hitter);
            want -= h;
        }
    }

    /** the allowances: each drekki's shared one (owner and allies) and its own, by drekki id: {window start, milli-health given} */
    private static final Map<UUID, long[]> SHARED = FED, OWN = new HashMap<>();

    /** up to `want` health from this drekki's allowance in its current second; what it gives */
    private static float feed(Map<UUID, long[]> m, UUID drekki, long now, float want) {
        long[] f = m.computeIfAbsent(drekki, k -> new long[]{now, 0});
        if (now - f[0] >= 20) { f[0] = now; f[1] = 0; }
        float heal = Math.min(VAMPIRISM_CAP - f[1] / 1000f, want);
        if (heal <= 0) return 0;
        f[1] += Math.round(heal * 1000);
        return heal;
    }

    /** the GameTests: a fresh second for this drekki's allowances */
    public static void resetAllowance(UUID drekki) { SHARED.remove(drekki); OWN.remove(drekki); }

    // ---- Inverse Luminance ----

    /** the light a holder gives where it stands: 14 less the daylight that reaches it, so full in a cave or at night */
    static int glow(ServerLevel level, BlockPos pos) {
        int sky = Math.max(0, level.getBrightness(LightLayer.SKY, pos) - level.getSkyDarken());
        return Math.max(0, Math.min(14, 14 - sky));
    }

    /** a light block of the game's travels with each holder, in the air at its head, and goes out when it leaves */
    private static void lamps() {
        Set<UUID> lit = new HashSet<>();
        for (DrekkiEntity d : Traits.holders(Trait.INVERSE_LUMINANCE)) {
            if (!(d.level() instanceof ServerLevel level) || !d.isAlive()) continue;
            BlockPos pos = BlockPos.containing(d.getX(), d.getY() + d.getBbHeight() * 0.6, d.getZ());
            int glow = glow(level, pos);
            Lamp was = LAMPS.get(d.getUUID());
            BlockState there = level.getBlockState(pos);
            boolean ours = was != null && was.level == level && was.pos.equals(pos);
            if (glow <= 0 || !(there.isAir() || ours && there.is(Blocks.LIGHT))) continue;  /* nothing to give, or no air to stand it in: the old one goes out below */
            lit.add(d.getUUID());
            if (ours && there.is(Blocks.LIGHT) && there.getValue(LightBlock.LEVEL) == glow) continue;
            if (was != null && !ours) put(was, Blocks.AIR.defaultBlockState());
            level.setBlock(pos, Blocks.LIGHT.defaultBlockState().setValue(LightBlock.LEVEL, glow), 3);
            LAMPS.put(d.getUUID(), new Lamp(level, pos));
        }
        for (UUID id : new java.util.ArrayList<>(LAMPS.keySet())) if (!lit.contains(id)) dark(id);
    }

    private static void dark(UUID drekki) {
        Lamp l = LAMPS.remove(drekki);
        if (l != null) put(l, Blocks.AIR.defaultBlockState());
    }

    private static void put(Lamp l, BlockState state) {
        if (l.level.isLoaded(l.pos) && l.level.getBlockState(l.pos).is(Blocks.LIGHT)) l.level.setBlock(l.pos, state, 3);
    }

    public static int lamps(ServerLevel level) { int n = 0; for (Lamp l : LAMPS.values()) if (l.level == level) n++; return n; }
}
