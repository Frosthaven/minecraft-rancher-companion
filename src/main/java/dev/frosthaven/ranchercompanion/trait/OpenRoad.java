package dev.frosthaven.ranchercompanion.trait;

import dev.frosthaven.ranchercompanion.RancherCompanion;
import dev.frosthaven.ranchercompanion.entity.DrekkiEntity;
import dev.frosthaven.ranchercompanion.entity.Riding;
import dev.frosthaven.ranchercompanion.life.Vitals;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.neoforged.neoforge.common.NeoForgeMod;

/**
 * The Open Road on its holder (Shane, 2026-12-20): the drekki that holds it moves 10% faster in blocks a second, every
 * way it moves. The one factor for every mover:
 * <ul>
 *   <li>a walk by navigation (follow, pen, Go here, fights, eating, beds, trails, colony jobs, MineColonies' navigation):
 *   the speed attribute. A mob's pace grows with the square of that value, so the attribute takes the root
 *   ({@link #ROOT}), set with the Speed rank ({@link Vitals#speedRank});</li>
 *   <li>a swim: its stroke grows with the square of the speed value as its walk does (entity/Swim), so the root
 *   covers it; ridden, the rider's keys are the input, so the swim speed takes the whole tenth;</li>
 *   <li>ridden on land and in a glide: {@link #PACE} in getRiddenSpeed (the attribute is not read there);</li>
 *   <li>a timed or counted move with no entity (a mail trip, a trail walk's record): {@link #PACE} on its time or step.</li>
 * </ul>
 * Ghosts get nothing (Riding.holds). Its owner's bonus and the friendly-unit aura are RoamTraits' (the aura gives a mob
 * ally the root on both its speed and its swim speed). Downstream's quarter on the swim multiplies with this (trait/Downstream).
 */
public final class OpenRoad {
    private OpenRoad() {}

    /** its pace in blocks a second with the trait, against without */
    public static final double PACE = 1.1;
    /** the speed attribute's share for PACE (a walk's pace is the value squared) */
    public static final double ROOT = Math.sqrt(PACE) - 1;

    static final ResourceLocation SPEED = id("open_road_self"), SWIM = id("open_road_swim");
    /** the friendly-unit aura's id (RoamTraits): a holder keeps only its own bonus */
    static final ResourceLocation AURA = id("open_road"), AURA_SWIM = id("open_road_swim_aura");

    private static ResourceLocation id(String path) { return ResourceLocation.fromNamespaceAndPath(RancherCompanion.ID, path); }

    /** it holds the trait, as both games see it (not a ghost) */
    public static boolean holds(DrekkiEntity d) { return Riding.holds(d, Trait.OPEN_ROAD); }

    /** its pace factor: PACE or 1 */
    public static double pace(DrekkiEntity d) { return holds(d) ? PACE : 1; }

    /** the same from a saved Life (a roster record: a mail courier on its trip, a trail walk's record) */
    public static double pace(CompoundTag life) { return !life.getBoolean("ghost") && has(life.getList("traits", Tag.TAG_STRING)) ? PACE : 1; }

    /** the same from a courier's look (MailLook: its "Traits"), for the mail window */
    public static double paceOfLook(CompoundTag look) { return has(look.getList("Traits", Tag.TAG_STRING)) ? PACE : 1; }

    private static boolean has(ListTag traits) {
        for (int i = 0; i < traits.size(); i++) if (traits.getString(i).equals(Trait.OPEN_ROAD.id)) return true;
        return false;
    }

    /** its own bonus on its speed and swim attributes, set or taken off (with the Speed rank, and each ridden tick) */
    public static void apply(DrekkiEntity d) {
        var speed = d.getAttribute(Attributes.MOVEMENT_SPEED);
        var swim = d.getAttribute(NeoForgeMod.SWIM_SPEED);
        boolean on = holds(d), ridden = d.getControllingPassenger() instanceof Player;
        if (speed != null) {
            Vitals.set(speed, SPEED, on ? ROOT : 0, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL);
            if (on) speed.removeModifier(AURA);  /* another holder's aura from before it learned: one bonus, not two */
            if (on && swim != null) swim.removeModifier(AURA_SWIM);
        }
        if (swim != null) Vitals.set(swim, SWIM, on && ridden ? PACE - 1 : 0, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL);
    }
}
