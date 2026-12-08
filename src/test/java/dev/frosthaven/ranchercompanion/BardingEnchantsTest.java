package dev.frosthaven.ranchercompanion;

import static org.junit.jupiter.api.Assertions.assertEquals;

import dev.frosthaven.ranchercompanion.item.Barding;
import dev.frosthaven.ranchercompanion.look.EnchantMath;
import org.junit.jupiter.api.Test;

/** The numbers of barding's enchantments, which follow the game's own. */
class BardingEnchantsTest {
    @Test
    void protectionsAddUpByDamageKindAndStopAtEightyPercent() {
        assertEquals(0.16f, EnchantMath.guard(4, 0, 0, 0, false, false, false), 1e-6);
        assertEquals(0.32f, EnchantMath.guard(0, 0, 4, 0, false, true, false), 1e-6, "Blast Protection IV against a blast");
        assertEquals(0f, EnchantMath.guard(0, 0, 4, 0, false, false, false), 1e-6, "and against nothing else");
        assertEquals(0.48f, EnchantMath.guard(4, 4, 0, 0, true, false, false), 1e-6);
        assertEquals(0.8f, EnchantMath.guard(4, 4, 4, 4, true, true, true), 1e-6);
    }

    @Test
    void sharpnessSmiteAndBaneAddTheGamesDamage() {
        assertEquals(3f, EnchantMath.bonus(5, 0, 0, false, false), 1e-6);
        assertEquals(1f, EnchantMath.bonus(1, 0, 0, false, false), 1e-6);
        assertEquals(12.5f, EnchantMath.bonus(0, 5, 0, true, false), 1e-6);
        assertEquals(0f, EnchantMath.bonus(0, 5, 5, false, false), 1e-6, "Smite and Bane only on their own kind");
        assertEquals(0.75f, EnchantMath.sweep(3), 1e-6);
        assertEquals(0f, EnchantMath.sweep(0), 1e-6);
    }

    /** 1 durability per 4 damage absorbed (Shane, 2026-12-08, with the split; 5 per 8 in 0.10.1) */
    @Test
    void bardingWearsOneDurabilityPerFourAbsorbed() {
        assertEquals(2f, Barding.IRON.wear(8, 0, 3), 0f, "a Mature: 8 absorbed costs exactly 2");
        assertEquals(8f, Barding.IRON.wear(32, 0, 3), 0f);
        assertEquals(0.25f, Barding.IRON.wear(1, 0, 3), 1e-6, "a fraction is kept for the random rounding");
        assertEquals(4f, Barding.IRON.wear(8, 2, 3), 0f, "Thorns' 2 durability on top, not scaled by the rate");
        assertEquals(2f * 104 / 74, Barding.IRON.wear(8, 0, 2), 1e-5, "a Fledgling: times Mature/Fledgling durability");
    }
}
