package dev.frosthaven.ranchercompanion.combat;

import dev.frosthaven.ranchercompanion.entity.DrekkiEntity;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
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
            TIMED.computeIfAbsent(a, k -> new java.util.HashMap<>()).put(new Timed(id, attribute), a.level().getGameTime() + ticks);
        };
    }

    /** a timed bonus: its id and attribute */
    private record Timed(ResourceLocation id, Holder<Attribute> attribute) {}

    /** the timed bonuses on each ally and when each ends (game time); weak, so an unloaded ally is not kept */
    private static final Map<LivingEntity, Map<Timed, Long>> TIMED = new WeakHashMap<>();

    /** the timed bonuses wear off (5 times a second) */
    public static void serverTick(MinecraftServer server) {
        if (TIMED.isEmpty() || server.getTickCount() % 4 != 0) return;
        TIMED.entrySet().removeIf(en -> {
            LivingEntity a = en.getKey();
            long now = a.level().getGameTime();
            en.getValue().entrySet().removeIf(t -> {
                if (t.getValue() > now && a.isAlive()) return false;
                var inst = a.getAttribute(t.getKey().attribute());
                if (inst != null) inst.removeModifier(t.getKey().id());
                return true;
            });
            return en.getValue().isEmpty();
        });
    }

    /** it carries this timed bonus now */
    public static boolean has(LivingEntity a, ResourceLocation id, Holder<Attribute> attribute) {
        var inst = a.getAttribute(attribute);
        return inst != null && inst.hasModifier(id);
    }
}
