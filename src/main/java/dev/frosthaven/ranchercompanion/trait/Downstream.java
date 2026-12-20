package dev.frosthaven.ranchercompanion.trait;

import dev.frosthaven.ranchercompanion.RancherCompanion;
import dev.frosthaven.ranchercompanion.entity.DrekkiEntity;
import dev.frosthaven.ranchercompanion.entity.Riding;
import dev.frosthaven.ranchercompanion.life.Vitals;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.neoforged.neoforge.common.NeoForgeMod;

/**
 * Downstream on its holder (Shane, 2026-12-20): the drekki that holds it swims 25% faster in blocks a second, unridden and
 * ridden. The stroke is linear in the swim speed attribute either way (unridden its input is the speed value, ridden the
 * rider's keys), so the holder's modifier is the whole quarter, set with the Speed rank ({@link Vitals#speedRank}). With
 * the Open Road the two multiply (1.25 x 1.1 = 1.375). No breath part: a drekki never runs out of air
 * (DrekkiEntity.decreaseAirSupply). Ghosts get nothing (Riding.holds). The owner's bonus and the friendly-unit aura are
 * RoamTraits', at the same {@link #STROKE}; the aura passes holders by.
 */
public final class Downstream {
    private Downstream() {}

    /** its swim pace with the trait, against without */
    public static final double STROKE = 1.25;
    /** the air part for its owner and allies: air lasts 1.25 times as long */
    public static final double AIR = 0.25;

    static final ResourceLocation SELF = id("downstream_self");
    /** the owner's and the aura's ids (RoamTraits): a holder keeps only its own bonus */
    static final ResourceLocation AURA_SWIM = id("downstream_swim"), AURA_AIR = id("downstream_air");

    private static ResourceLocation id(String path) { return ResourceLocation.fromNamespaceAndPath(RancherCompanion.ID, path); }

    /** it holds the trait, as both games see it (not a ghost) */
    public static boolean holds(DrekkiEntity d) { return Riding.holds(d, Trait.DOWNSTREAM); }

    /** its own bonus on its swim speed, set or taken off */
    public static void apply(DrekkiEntity d) {
        var swim = d.getAttribute(NeoForgeMod.SWIM_SPEED);
        if (swim == null) return;
        boolean on = holds(d);
        Vitals.set(swim, SELF, on ? STROKE - 1 : 0, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL);
        if (on) {  /* another holder's aura from before it learned: one bonus, not two */
            swim.removeModifier(AURA_SWIM);
            var air = d.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.OXYGEN_BONUS);
            if (air != null) air.removeModifier(AURA_AIR);
        }
    }
}
