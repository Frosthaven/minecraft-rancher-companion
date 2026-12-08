package dev.frosthaven.ranchercompanion.combat;

import dev.frosthaven.ranchercompanion.entity.DrekkiEntity;
import dev.frosthaven.ranchercompanion.ranch.ColonyRules;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.OwnableEntity;
import net.minecraft.world.entity.animal.IronGolem;
import net.minecraft.world.entity.animal.SnowGolem;
import net.minecraft.world.entity.animal.horse.AbstractHorse;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.npc.AbstractVillager;
import net.minecraft.world.entity.player.Player;

/**
 * Who a drekki's help reaches (Shane, 2026-12-08: "anything that affects players should affect nearby guards, citizens,
 * villagers, other drekki, iron golems the same way as players"; spec, Allies). The ONE place that decides; every
 * ability and helping trait asks it through {@link AllyEffects} or Traits.near/ready, so a new one covers every ally with
 * no code of its own.
 * <ul>
 * <li>Players: {@link Players#OWNER} (a trait: its owner, as traits always helped) or {@link Players#ANY} (an
 *     ability: every player it may not fight, as Steel edge and Rejuvenate always did).</li>
 * <li>Friendly mobs: villagers and wandering traders, iron and snow golems, other drekki, tame pets with an owner (wolves,
 *     cats, parrots, horses), MineColonies citizens and guards (through ColonyRules.citizenColony; a colony drekki only its
 *     own colony's).</li>
 * <li>Never: the drekki itself, a mob it may fight (CombatGoals.fair), a mob whose target is its owner or the player it is
 *     out with, a drekki or pet of a player fighting this drekki or its owner now (a hit either way within 10 s), armor
 *     stands. Players are never excluded by PvP: an ability helps every player in range, as in 0.10.1.</li>
 * </ul>
 */
public final class Allies {
    private Allies() {}

    public enum Players { OWNER, ANY }

    public static final double RANGE = 10;

    /** e is one this drekki helps */
    public static boolean is(DrekkiEntity d, LivingEntity e, Players players) {
        if (e == null || e == d || !e.isAlive() || e instanceof ArmorStand || e.isSpectator()) return false;
        UUID owner = d.owner(), keeper = d.keeper();
        /* players: an ability helps every one in range, PvP or not, as it always did; a trait its owner */
        if (e instanceof Player p) return players == Players.ANY || p.getUUID().equals(owner);
        if (CombatGoals.fair(d, e)) return false;
        if (e instanceof Mob m && m.getTarget() != null && (m.getTarget().getUUID().equals(owner) || m.getTarget().getUUID().equals(keeper))) return false;
        int colony = ColonyRules.citizenColony.applyAsInt(e);
        if (colony >= 0) return !ColonyRules.guarding(d) && !d.atColonyWork() || colony == colonyOf(d);
        if (e instanceof DrekkiEntity o) return !o.guardian() && !o.wild() && o.owned() && !fighting(d, o.owner());
        if (e instanceof OwnableEntity o && o.getOwnerUUID() != null) return !fighting(d, o.getOwnerUUID());
        if (e instanceof AbstractHorse h && h.isTamed()) return true;
        return e instanceof AbstractVillager || e instanceof IronGolem || e instanceof SnowGolem;
    }

    /** a colony drekki's colony (the roster's), -1 for none */
    private static int colonyOf(DrekkiEntity d) {
        if (d.getServer() == null || d.drekkiId() == null) return -1;
        var e = dev.frosthaven.ranchercompanion.ranch.Ranch.roster(d.getServer()).get(d.drekkiId());
        return e == null || e.colony == 0 ? -1 : e.colony;
    }

    /** FIGHT_TICKS: "currently fighting" is a hit either way within 10 s */
    static final int FIGHT_TICKS = 200;

    /** another player whose drekki or pet this is fights this drekki or its owner now: a hit either way in the last 10 s */
    private static boolean fighting(DrekkiEntity d, UUID other) {
        if (other == null || other.equals(d.owner()) || d.getServer() == null) return false;
        Player p = d.getServer().getPlayerList().getPlayer(other);
        if (p == null) return false;
        Player owner = d.getServer().getPlayerList().getPlayer(d.owner());
        boolean hitUs = p.getLastHurtMob() != null && p.tickCount - p.getLastHurtMobTimestamp() < FIGHT_TICKS && (p.getLastHurtMob() == d || p.getLastHurtMob() == owner);
        boolean hitBy = d.getLastHurtByMob() == p && d.tickCount - d.getLastHurtByMobTimestamp() < FIGHT_TICKS
            || owner != null && owner.getLastHurtByMob() == p && owner.tickCount - owner.getLastHurtByMobTimestamp() < FIGHT_TICKS
            || owner != null && owner.getLastHurtMob() == p && owner.tickCount - owner.getLastHurtMobTimestamp() < FIGHT_TICKS;
        return hitUs || hitBy;
    }

    /** every ally within range of the drekki, nearest first */
    public static List<LivingEntity> near(DrekkiEntity d, double range, Players players) {
        List<LivingEntity> out = new ArrayList<>(d.level().getEntitiesOfClass(LivingEntity.class, d.getBoundingBox().inflate(range),
            e -> e.distanceToSqr(d) <= range * range && is(d, e, players)));
        out.sort(java.util.Comparator.comparingDouble(e -> e.distanceToSqr(d)));
        return out;
    }
}
