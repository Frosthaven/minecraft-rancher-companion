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
 * <li>Never: the drekki itself, anything it may fight (CombatGoals.fair), a mob whose target is its owner or the player it
 *     is out with, a drekki or pet whose owner it may fight (PvP), armor stands.</li>
 * </ul>
 */
public final class Allies {
    private Allies() {}

    public enum Players { OWNER, ANY }

    public static final double RANGE = 10;

    /** e is one this drekki helps */
    public static boolean is(DrekkiEntity d, LivingEntity e, Players players) {
        if (e == null || e == d || !e.isAlive() || e instanceof ArmorStand || e.isSpectator()) return false;
        if (CombatGoals.fair(d, e)) return false;
        UUID owner = d.owner(), keeper = d.keeper();
        if (e instanceof Player p) return players == Players.ANY || p.getUUID().equals(owner);
        if (e instanceof Mob m && m.getTarget() != null && (m.getTarget().getUUID().equals(owner) || m.getTarget().getUUID().equals(keeper))) return false;
        int colony = ColonyRules.citizenColony.applyAsInt(e);
        if (colony >= 0) return !ColonyRules.guarding(d) && !d.atColonyWork() || colony == colonyOf(d);
        if (e instanceof DrekkiEntity o) return !o.guardian() && !o.wild() && o.owned() && !pvp(d, o.owner());
        if (e instanceof OwnableEntity o && o.getOwnerUUID() != null) return !pvp(d, o.getOwnerUUID());
        if (e instanceof AbstractHorse h && h.isTamed()) return true;
        return e instanceof AbstractVillager || e instanceof IronGolem || e instanceof SnowGolem;
    }

    /** a colony drekki's colony (the roster's), -1 for none */
    private static int colonyOf(DrekkiEntity d) {
        if (d.getServer() == null || d.drekkiId() == null) return -1;
        var e = dev.frosthaven.ranchercompanion.ranch.Ranch.roster(d.getServer()).get(d.drekkiId());
        return e == null || e.colony == 0 ? -1 : e.colony;
    }

    /** another player's drekki or pet whose owner this drekki may fight (a PvP server) */
    private static boolean pvp(DrekkiEntity d, UUID other) {
        if (other == null || other.equals(d.owner()) || d.getServer() == null) return false;
        Player p = d.getServer().getPlayerList().getPlayer(other);
        return p != null && CombatGoals.fair(d, p);
    }

    /** every ally within range of the drekki, nearest first */
    public static List<LivingEntity> near(DrekkiEntity d, double range, Players players) {
        List<LivingEntity> out = new ArrayList<>(d.level().getEntitiesOfClass(LivingEntity.class, d.getBoundingBox().inflate(range),
            e -> e.distanceToSqr(d) <= range * range && is(d, e, players)));
        out.sort(java.util.Comparator.comparingDouble(e -> e.distanceToSqr(d)));
        return out;
    }
}
