package dev.frosthaven.ranchercompanion.item;

/**
 * The seven barding tiers, in display order, with each plate's undyed color (0xRRGGBB) and durability by stage (spec,
 * Barding: it soaks up damage into its durability, as wolf armor does; iron on a Fledgling matches a wolf in wolf armor).
 */
public enum Barding {
    WOOD(0xa2834f, 24, 34, 0, 0), LEATHER(0x8b5a2b, 32, 45, 1, 1), STONE(0x8a8a8a, 48, 67, 2, 1.5f), IRON(0xd6d9dc, 74, 104, 4, 2),
    GOLD(0xf5c542, 90, 126, 5, 2.5f), DIAMOND(0x4fe0d8, 120, 169, 6, 3), NETHERITE(0x4a4347, 150, 211, 7, 3.5f);

    /** The plate color when the barding has no dye. */
    public final int plate;
    public final int fledglingDurability, matureDurability;
    /** damage its wearer's melee bite and Pounce add (Shane, 2026-12-07: bite 4 + this; a Mature's bites a second, 20/18,
     *  stay under the same tier's player sword at 1.6 swings: diamond 11.1 against 11.2, netherite 12.2 against 12.8).
     *  Tune here; the tooltip reads it. */
    public final int bite;
    /** damage its wearer's Elemental ball adds (Cooked and Root; base 3 magic; Shane, 2026-12-07). Not the breath, whose
     *  4 is its own number. Tune here; the tooltip reads it. */
    public final float ball;

    Barding(int plate, int fledgling, int mature, int bite, float ball) {
        this.plate = plate;
        this.fledglingDurability = fledgling;
        this.matureDurability = mature;
        this.bite = bite;
        this.ball = ball;
    }

    /** durability per point of absorbed damage, WEAR_NUM / WEAR_DEN: 5 per 8, 1 per 1.6 (Shane, 2026-12-07: barding 60%
     *  more durable; 1 per 1 before 0.10.1). Kept as a fraction so a hit of 8 costs exactly 5 */
    public static final int WEAR_NUM = 5, WEAR_DEN = 8;

    /** the durability a hit costs before rounding: absorbed damage at the wear rate plus extra durability (Thorns),
     *  times the stage's wearScale. The caller rounds at random, so no fraction is lost on average */
    public float wear(float absorbed, int extra, int stage) { return (absorbed * WEAR_NUM / WEAR_DEN + extra) * wearScale(stage); }

    /** one barding per tier for both stages (Shane, 2026-11-25), on the Mature's original id */
    public String id() { return name().toLowerCase(java.util.Locale.ROOT) + "_barding"; }

    /** the Fledgling barding id of 0.4.0 to 0.5.x, still registered (DrekkiItems.LEGACY_FLEDGLING_BARDING) */
    public String fledglingId() { return "fledgling_" + id(); }

    /** durability points a point of wear costs on this stage: the item holds the Mature's durability, so on a Fledgling
     *  each point costs Mature/Fledgling and the barding lasts as many hits as Fledgling barding did (iron: 104/74) */
    public float wearScale(int stage) { return stage == 2 ? (float) matureDurability / fledglingDurability : 1f; }

    public int durability(int stage) { return stage == 2 ? fledglingDurability : matureDurability; }

    /** Armor points while worn, as wolf armor has beside its soak (Shane, 2026-11-24: "if wolves get armor points drekki
     *  should too"): by durability against wolf armor's (64 durability, 11 armor), rounded, 3 at least, 20 at most; no
     *  toughness. Fledgling 4, 6, 8, 13, 15, 20, 20; Mature 6, 8, 12, 18, 20, 20, 20. */
    public static int armor(int durability) { return Math.max(3, Math.min(20, Math.round(durability * 11f / 64))); }

    /** the Gear.BARDING index (0 is none) */
    public int gearIndex() { return ordinal() + 1; }
}
