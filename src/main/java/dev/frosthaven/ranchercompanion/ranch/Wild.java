package dev.frosthaven.ranchercompanion.ranch;

import dev.frosthaven.ranchercompanion.RancherCompanion;
import dev.frosthaven.ranchercompanion.entity.DrekkiEntity;
import dev.frosthaven.ranchercompanion.item.Barding;
import dev.frosthaven.ranchercompanion.item.DrekkiItems;
import dev.frosthaven.ranchercompanion.look.Astral;
import dev.frosthaven.ranchercompanion.look.Lineage;
import dev.frosthaven.ranchercompanion.trait.Trait;
import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.ItemStack;

/**
 * Drekki from the wild (spec, Tombstone: wild tombstones; Shane, 2026-11-28): the fallen drekki of the world's graveyards
 * and of a pillager leader's tombstone. Each has a name from the list of 1000 pet names, lived 25 to 35 years and died
 * between 1995 and 2022 (born and died dates, as a death's tombstone writes them); one of the nine base bloodlines at any
 * tier (no rare line), any horns, a lit astral, any stage, and random traits (3 to 5 for a found tombstone's drekki, 1 to 3 for a stray), rarer ones less often (weight 10
 * Uncommon, 5 Rare, 2 Epic, 1 Legendary), never a breeding-only one (it keeps
 * them all, past its stage's cap, as a bred child does). Its record has no owner: the first player to light its candle
 * claims it (TombstoneBlockEntity.claim). A graveyard's active tombstone may also hold old barding and a hat.
 */
public final class Wild {
    private Wild() {}

    public static final int FIRST_YEAR = 1995, LAST_YEAR = 2022, MIN_LIFE = 25, MAX_LIFE = 35;
    /** a graveyard's active tombstone: the chance of old barding in it, of a hat, of a lotus planted in front, of its candle
     *  lit (a decorative one's candle too) */
    public static final float BARDING = 0.25f, HAT = 0.15f, LOTUS = 0.35f, LIT = 0.5f;

    private static List<String> names;

    /** the 1000 pet names (rancher_companion/pet_names.txt) */
    public static List<String> names() {
        if (names == null) {
            List<String> out = new ArrayList<>();
            try (var in = Wild.class.getResourceAsStream("/rancher_companion/pet_names.txt")) {
                if (in != null) new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8)).lines().map(String::strip).filter(s -> !s.isEmpty()).forEach(out::add);
            } catch (java.io.IOException e) {
                RancherCompanion.LOG.error("[wild] the pet names could not be read", e);
            }
            if (out.isEmpty()) out.add("Pip");
            names = List.copyOf(out);
        }
        return names;
    }

    public static String name(RandomSource r) { List<String> n = names(); return n.get(r.nextInt(n.size())); }

    /** born and died dates (MM-dd-yyyy, as Tombs.DATE): died 1995 to 2022, lived 25 to 35 years */
    public static String[] dates(RandomSource r) {
        LocalDate first = LocalDate.of(FIRST_YEAR, 1, 1), last = LocalDate.of(LAST_YEAR, 12, 31);
        LocalDate died = first.plusDays(r.nextInt((int) (last.toEpochDay() - first.toEpochDay()) + 1));
        LocalDate oldest = died.minusYears(MAX_LIFE + 1).plusDays(1), youngest = died.minusYears(MIN_LIFE);
        LocalDate born = oldest.plusDays(r.nextInt((int) (youngest.toEpochDay() - oldest.toEpochDay()) + 1));
        return new String[]{born.format(Tombs.DATE), died.format(Tombs.DATE)};
    }

    /** the traits a wild drekki may hold: every trait but the breeding-only ones (a rare line's) */
    public static List<Trait> traitPool() {
        List<Trait> out = new ArrayList<>();
        for (Trait t : Trait.values()) if (t.learn != Trait.Learn.BRED) out.add(t);
        return out;
    }

    /** a trait's weight in a wild drekki's roll, by its rarity (Shane, 2026-11-28: rarer traits turn up less) */
    public static int weight(Trait t) {
        return switch (t.rarity) { case UNCOMMON -> 10; case RARE -> 5; case EPIC -> 2; case LEGENDARY -> 1; };
    }

    /** adds traits to the list until it holds `to`, each new one by its rarity's weight, never a breed-only one nor one it holds */
    public static void fill(List<String> traits, int to, RandomSource r) {
        List<Trait> pool = new ArrayList<>(traitPool());
        pool.removeIf(t -> traits.contains(t.id));
        while (traits.size() < to && !pool.isEmpty()) traits.add(pool.remove(pick(pool, r)).id);
    }

    /** an index into the pool, each trait as likely as its weight */
    private static int pick(List<Trait> pool, RandomSource r) {
        int total = 0;
        for (Trait t : pool) total += weight(t);
        int roll = r.nextInt(total);
        for (int i = 0; i < pool.size(); i++) { roll -= weight(pool.get(i)); if (roll < 0) return i; }
        return pool.size() - 1;
    }

    /** an abandoned stable's drekki (spec, Abandoned stables; Shane, 2026-11-28): one, or two a fifth of the time, each a
     *  base bloodline of any color, tier and age, named from the list, wandering near the stable's trough (its anchor). No
     *  owner: fed its diet it becomes the feeder's (Ranch.tameWild) */
    public static void wanderers(ServerLevel level, BlockPos anchor) {
        RandomSource r = level.random;
        int n = r.nextFloat() < 0.2f ? 2 : 1;
        for (int i = 0; i < n; i++) {
            DrekkiEntity d = make(level, r, name(r), 1, 3, OVERWORLD_EYES);  /* a stray: 1 to 3 traits, overworld eyes */
            if (d == null) continue;
            BlockPos at = new Ground(level).place(anchor, d.stage());
            if (at == null) at = anchor.above();
            d.moveTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5, r.nextFloat() * 360, 0);
            d.setWildHome(anchor);
            d.setPersistenceRequired();
            level.addFreshEntity(d);
        }
    }

    /** a wild drekki's record, named: no owner (claimed at its candle), a fresh drekki id */
    public static CompoundTag record(ServerLevel level, RandomSource r, String name) {
        DrekkiEntity d = make(level, r, name, 3, 5, ANY_EYES);  /* a found tombstone's drekki, revived: 3 to 5 traits, any eyes */
        if (d == null) return new CompoundTag();
        CompoundTag t = new CompoundTag();
        d.saveWithoutId(t);
        t.remove("Owner");
        t.putUUID("DrekkiId", UUID.randomUUID());
        d.discard();
        return t;
    }

    /** the eyes a found drekki may have (Shane, 2026-11-28): a stray in the overworld only the overworld's ground astrals
     *  (never Aero, Underworld or End); a tombstone's drekki any lit astral */
    static final int[] OVERWORLD_EYES = {Astral.SOLAR, Astral.LUNAR, Astral.DEEP};
    static final int[] ANY_EYES = {Astral.SOLAR, Astral.LUNAR, Astral.AERO, Astral.UNDERWORLD, Astral.DEEP, Astral.END};
    /** a found drekki's chance of two different eyes (each from its allowed astrals) */
    public static final float TWO_EYES = 0.15f;

    /** a wild drekki, not in the world yet: a base bloodline, any stage, lit eyes from the allowed astrals (two different
     *  ones at {@link #TWO_EYES}), traits by rarity that its eyes can learn, named */
    static DrekkiEntity make(ServerLevel level, RandomSource r, String name, int fewest, int most, int[] eyes) {
        DrekkiEntity d = RancherCompanion.DREKKI.get().create(level);
        if (d == null) return null;
        int stage = 1 + r.nextInt(3);
        int line = r.nextInt(Lineage.BLOODLINES);  /* the nine base bloodlines at their four tiers, no rare line */
        int astral = eyes[r.nextInt(eyes.length)];  /* lit: never Dormant */
        int astral2 = 0;
        if (r.nextFloat() < TWO_EYES) { do astral2 = eyes[r.nextInt(eyes.length)]; while (astral2 == astral); }
        d.setLook(stage, line, r.nextInt(4), astral, r.nextInt(5));
        d.setAstral2(astral2);
        d.setBirth(r.nextInt(dev.frosthaven.ranchercompanion.life.Places.CATEGORIES.size()));
        d.applyStageHealth(true);
        d.setCustomName(Component.literal(name));
        int a2 = astral2;
        List<Trait> pool = new ArrayList<>(traitPool());
        pool.removeIf(t -> !t.learnedBy(astral) && (a2 == 0 || !t.learnedBy(a2)));  /* only what its eyes can learn */
        int n = fewest + r.nextInt(most - fewest + 1);  /* Shane, 2026-11-28: a found tombstone's drekki 3 to 5, a stray 1 to 3 */
        d.life.traits.clear();
        for (int i = 0; i < n && !pool.isEmpty(); i++) d.life.traits.add(pool.remove(pick(pool, r)).id);
        return d;
    }

    /** a graveyard tombstone's old barding, wood to gold, the lower tiers likelier (the hazardous graveyard's guardian
     *  drops the higher ones: guardianBarding); worn and dyed */
    public static ItemStack barding(RandomSource r) { return barding(r, new int[]{30, 30, 22, 13, 5, 0, 0}); }

    /** the guardian Bakeneko's barding: iron to netherite */
    public static ItemStack guardianBarding(RandomSource r) { return barding(r, new int[]{0, 0, 0, 30, 35, 25, 10}); }

    private static ItemStack barding(RandomSource r, int[] weights) {  /* wood, leather, stone, iron, gold, diamond, netherite */
        int total = 0;
        for (int w : weights) total += w;
        int roll = r.nextInt(total), i = 0;
        while (roll >= weights[i]) roll -= weights[i++];
        ItemStack s = new ItemStack(DrekkiItems.BARDING.get(Barding.values()[i]).get());
        if (s.isDamageableItem()) s.setDamageValue((int) (s.getMaxDamage() * (0.2 + 0.6 * r.nextDouble())));
        return dye(s, r);
    }

    /** a tombstone's bag, or none: a satchel (20%), a saddlebag of some tier (15%), else empty */
    public static ItemStack bag(RandomSource r) {
        float f = r.nextFloat();
        if (f < 0.20f) return dye(new ItemStack(DrekkiItems.BAGS.get(0).get()), r);
        if (f >= 0.35f) return ItemStack.EMPTY;
        int[] weights = {45, 25, 15, 10, 5};  /* saddlebag, iron, gold, diamond, netherite */
        int roll = r.nextInt(100), i = 0;
        while (roll >= weights[i]) roll -= weights[i++];
        return dye(new ItemStack(DrekkiItems.BAGS.get(1 + i).get()), r);
    }

    /** a dye a player can make (one of the 16) on the main part and on the trim, each most of the time */
    public static ItemStack dye(ItemStack s, RandomSource r) {
        net.minecraft.world.item.DyeColor[] all = net.minecraft.world.item.DyeColor.values();
        int main = r.nextFloat() < 0.8f ? all[r.nextInt(all.length)].getTextureDiffuseColor() & 0xFFFFFF : -1;
        int trim = r.nextFloat() < 0.8f ? all[r.nextInt(all.length)].getTextureDiffuseColor() & 0xFFFFFF : -1;
        dev.frosthaven.ranchercompanion.item.Dyeing.set(s, main, trim);
        return s;
    }

    /** one of the drekki hats (Create's job hats only with Create, as the trader sells them) */
    public static ItemStack hat(RandomSource r) {
        boolean create = net.neoforged.fml.ModList.get().isLoaded("create");
        int i;
        do i = 1 + r.nextInt(19); while (!create && (i == 16 || i == 17));
        return DrekkiItems.hatStack(i);
    }
}
