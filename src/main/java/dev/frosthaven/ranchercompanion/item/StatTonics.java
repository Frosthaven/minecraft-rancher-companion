package dev.frosthaven.ranchercompanion.item;

import dev.frosthaven.ranchercompanion.life.Ranks;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/**
 * The eight stat tonics (Shane, 2026-12-08; spec, Drekki stats: tonics): "Tonic of Greater X" and "Tonic of Lesser X" for
 * each stat, in the hatchery's tonic slot like any breeding tonic. Greater X: the pup favors X; Lesser X: it neglects X
 * (Ranks.inherit with a Favor). Greater X is brewed from an Awkward Potion and X's ingredient, Lesser X from Greater X
 * and a fermented spider eye, at a brewing stand or (with Create) in a heated Basin.
 */
public final class StatTonics {
    private StatTonics() {}

    /** a stat's Greater ingredient: none a vanilla potion brews from an Awkward Potion (a blaze powder would have taken
     *  Strength's place, sugar Swiftness's, a golden carrot Night Vision's) */
    public static Item ingredient(Ranks.Stat s) {
        return switch (s) { case POWER -> Items.BLAZE_ROD; case SPEED -> Items.FEATHER; case TOUGHNESS -> Items.ARMADILLO_SCUTE; case STAMINA -> Items.HONEY_BOTTLE; };
    }

    public static String id(Ranks.Stat s, boolean greater) { return "tonic_" + (greater ? "greater_" : "lesser_") + s.name().toLowerCase(java.util.Locale.ROOT); }

    /** the tonic's favor, or null for any other stack */
    public static Ranks.Favor favor(ItemStack stack) {
        for (Ranks.Stat s : Ranks.Stat.values()) for (boolean g : new boolean[]{true, false})
            if (stack.is(DrekkiItems.statTonic(s, g))) return new Ranks.Favor(s, g);
        return null;
    }

    /** a favor's index on a bred egg (0 none), and back */
    public static int pack(Ranks.Favor f) { return f == null ? 0 : 1 + f.stat().ordinal() * 2 + (f.greater() ? 0 : 1); }

    public static Ranks.Favor unpack(int p) {
        if (p <= 0 || p > Ranks.COUNT * 2) return null;
        return new Ranks.Favor(Ranks.Stat.values()[(p - 1) / 2], (p - 1) % 2 == 0);
    }
}
