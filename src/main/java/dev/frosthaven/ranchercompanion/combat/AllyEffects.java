package dev.frosthaven.ranchercompanion.combat;

import dev.frosthaven.ranchercompanion.entity.DrekkiEntity;
import java.util.List;
import java.util.Map;
import net.minecraft.core.Holder;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.player.Player;

/**
 * What a drekki's help does to an ally (spec, Allies; Shane, 2026-12-08). An ability or trait names its effect once
 * ({@link Effect}: heal, a mob effect, a timed attribute bonus...) and when it fires ({@link Trigger}: an ally fighting,
 * hurt...), and {@link #apply} gives it to every ally {@link Allies} returns, player or mob: the player and mob plumbing
 * is in here. A new effect written against this covers every kind of ally with no code of its own.
 */
public final class AllyEffects {
    private AllyEffects() {}

    /** what the help does to one ally */
    @FunctionalInterface
    public interface Effect { void apply(DrekkiEntity by, LivingEntity ally); }

    /** an ally in the state that calls for the help */
    @FunctionalInterface
    public interface Trigger { boolean test(LivingEntity ally); }

    /** every ally in range (and the drekki itself when self) gets the effect; how many did */
    public static int apply(DrekkiEntity d, double range, Allies.Players who, boolean self, Effect e) {
        List<LivingEntity> allies = Allies.near(d, range, who);
        if (self) e.apply(d, d);
        for (LivingEntity a : allies) e.apply(d, a);
        return allies.size() + (self ? 1 : 0);
    }

    /** some ally in range (or the drekki when self) is in the trigger's state */
    public static boolean any(DrekkiEntity d, double range, Allies.Players who, boolean self, Trigger t) {
        if (self && t.test(d)) return true;
        for (LivingEntity a : Allies.near(d, range, who)) if (t.test(a)) return true;
        return false;
    }

    // ---- triggers ----

    /** in a fight: it hit or was hit by a mob in the last 5 s, or (a mob) has a target */
    public static final Trigger FIGHTING = a -> a.getLastHurtMob() != null && a.tickCount - a.getLastHurtMobTimestamp() < 100
        || a.getLastHurtByMob() != null && a.tickCount - a.getLastHurtByMobTimestamp() < 100 || a instanceof Mob m && !(a instanceof DrekkiEntity) && m.getTarget() != null && m.getTarget().isAlive();

    /** missing at least this much health */
    public static Trigger hurt(float missing) { return a -> a.getHealth() <= a.getMaxHealth() - missing; }

    /** missing this much and hurt in the last 5 s (a player: missing it, as before): a golem or villager that never heals
     *  on its own does not call for help forever */
    public static Trigger hurtLately(float missing) {
        return a -> a.getHealth() <= a.getMaxHealth() - missing && (a instanceof Player || lately(a));
    }

    private static boolean lately(LivingEntity a) {
        if (a instanceof DrekkiEntity d) return a.level().getGameTime() - d.hurtAt < 100;
        return a.getLastDamageSource() != null || a.getLastHurtByMob() != null && a.tickCount - a.getLastHurtByMobTimestamp() < 100;
    }

    /** an effect a recipient takes at most once in this many ticks, from any drekki (Rejuvenate's heal); the id names it */
    public static Effect once(ResourceLocation id, int ticks, Effect e) {
        return (by, a) -> {
            long now = a.level().getGameTime();
            var last = ONCE.computeIfAbsent(a.getUUID(), k -> new java.util.HashMap<>());
            Long at = last.get(id);
            if (at != null && now - at < ticks) return;
            last.put(id, now);
            e.apply(by, a);
        };
    }

    /** when each recipient last took each once-effect (game time), by its id; swept with the timed bonuses */
    private static final Map<java.util.UUID, Map<ResourceLocation, Long>> ONCE = new java.util.HashMap<>();
    private static final long ONCE_KEEP = 1200;

    // ---- effects ----

    /** heals it (a drekki's own heal is its own: Hearty does not learn from it) */
    public static Effect heal(float amount) {
        return (by, a) -> { if (a instanceof DrekkiEntity o) dev.frosthaven.ranchercompanion.life.Vitals.ownHeal(o, amount); else a.heal(amount); };
    }

    /** a mob effect, as a beacon gives it (ambient, its particles shown) */
    public static Effect effect(Holder<MobEffect> effect, int ticks, int amplifier) {
        return (by, a) -> a.addEffect(new MobEffectInstance(effect, ticks, amplifier, true, true), by);
    }

    /** an attribute bonus for a time: one modifier id per bonus, so two drekki never stack it; renewed while it lasts.
     *  A player gets forPlayer, any other ally forMob (MineColonies' guards read the attribute once a hit: the size for them) */
    public static Effect timed(ResourceLocation id, Holder<Attribute> attribute, double forPlayer, double forMob, AttributeModifier.Operation op, int ticks) {
        return timed(id, attribute, forPlayer, op, forMob, op, ticks);
    }

    /** the same with its own operation for a mob ally (a share of its damage where a player's is a flat bonus) */
    public static Effect timed(ResourceLocation id, Holder<Attribute> attribute, double forPlayer, AttributeModifier.Operation opPlayer,
                               double forMob, AttributeModifier.Operation opMob, int ticks) {
        return (by, a) -> {
            var inst = a.getAttribute(attribute);
            if (inst == null) return;
            if (!inst.hasModifier(id)) inst.addTransientModifier(new AttributeModifier(id, a instanceof Player ? forPlayer : forMob, a instanceof Player ? opPlayer : opMob));
            Timed t = new Timed(id, attribute);
            KNOWN.add(t);
            TIMED.computeIfAbsent(a.getUUID(), k -> new java.util.HashMap<>()).put(t, a.level().getGameTime() + ticks);
        };
    }

    /** every timed bonus ever given: a player's are stripped when the player is made anew (the End's exit, a respawn) or
     *  logs in, since a copied modifier would outlive its timer */
    private static final java.util.Set<Timed> KNOWN = java.util.concurrent.ConcurrentHashMap.newKeySet();

    public static void strip(Player p) {
        for (Timed t : KNOWN) { var inst = p.getAttribute(t.attribute()); if (inst != null) inst.removeModifier(t.id()); }
        TIMED.remove(p.getUUID());
    }

    public static void register(net.neoforged.bus.api.IEventBus bus) {
        bus.addListener(net.neoforged.neoforge.event.tick.ServerTickEvent.Post.class, e -> serverTick(e.getServer()));
        bus.addListener(net.neoforged.neoforge.event.entity.player.PlayerEvent.Clone.class, e -> strip(e.getEntity()));
        bus.addListener(net.neoforged.neoforge.event.entity.player.PlayerEvent.PlayerRespawnEvent.class, e -> strip(e.getEntity()));
        bus.addListener(net.neoforged.neoforge.event.entity.player.PlayerEvent.PlayerLoggedInEvent.class, e -> strip(e.getEntity()));
    }

    /** a timed bonus: its id and attribute */
    private record Timed(ResourceLocation id, Holder<Attribute> attribute) {}

    /** the timed bonuses on each ally by its id and when each ends (game time) */
    private static final Map<java.util.UUID, Map<Timed, Long>> TIMED = new java.util.HashMap<>();

    /** the timed bonuses wear off (5 times a second): taken off the ally found by its id in any level (a player by the
     *  player list, so the copy after the End's exit loses it too); one not found is forgotten when its time is up */
    public static void serverTick(MinecraftServer server) {
        long now = server.overworld().getGameTime();
        if (server.getTickCount() % 200 == 0) ONCE.values().removeIf(m -> { m.values().removeIf(at -> now - at > ONCE_KEEP); return m.isEmpty(); });
        if (TIMED.isEmpty() || server.getTickCount() % 4 != 0) return;
        TIMED.entrySet().removeIf(en -> {
            LivingEntity a = find(server, en.getKey());
            en.getValue().entrySet().removeIf(t -> {
                if (t.getValue() > now && (a == null || a.isAlive())) return false;
                if (a != null) { var inst = a.getAttribute(t.getKey().attribute()); if (inst != null) inst.removeModifier(t.getKey().id()); }
                return true;
            });
            return en.getValue().isEmpty();
        });
    }

    private static LivingEntity find(MinecraftServer server, java.util.UUID id) {
        Player p = server.getPlayerList().getPlayer(id);
        if (p != null) return p;
        for (var l : server.getAllLevels()) if (l.getEntity(id) instanceof LivingEntity e) return e;
        return null;
    }

    /** it carries this timed bonus now */
    public static boolean has(LivingEntity a, ResourceLocation id, Holder<Attribute> attribute) {
        var inst = a.getAttribute(attribute);
        return inst != null && inst.hasModifier(id);
    }
}
