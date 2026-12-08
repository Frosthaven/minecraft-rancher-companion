package dev.frosthaven.ranchercompanion.item;

/**
 * The seven barding tiers, in display order, with each plate's undyed color (0xRRGGBB) and durability by stage (spec,
 * Barding: it soaks up damage into its durability, as wolf armor does; iron on a Fledgling matches a wolf in wolf armor).
 */
public enum Barding {
    /* plate, durability (Fledgling, Mature), bite, ball, absorbed share */
    WOOD(0xa2834f, 24, 34, 0, 0, 0.50f), LEATHER(0x8b5a2b, 32, 45, 1, 1, 0.55f), STONE(0x8a8a8a, 48, 67, 2, 1.5f, 0.60f),
    IRON(0xd6d9dc, 74, 104, 4, 2, 0.70f), GOLD(0xf5c542, 90, 126, 5, 2.5f, 0.70f), DIAMOND(0x4fe0d8, 120, 169, 6, 3, 0.80f),
    NETHERITE(0x4a4347, 150, 211, 7, 3.5f, 0.85f);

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

    /** the share of each hit it absorbs (Shane, 2026-12-08: barding as armor); the rest reaches health. Tune here; the
     *  tooltip reads it */
    public final float absorbs;
    Barding(int plate, int fledgling, int mature, int bite, float ball, float absorbs) {
        this.plate = plate;
        this.absorbs = absorbs;
        this.fledglingDurability = fledgling;
        this.matureDurability = mature;
        this.bite = bite;
        this.ball = ball;
    }

    /** durability per point of absorbed damage, WEAR_NUM / WEAR_DEN: 1 per 4, armor's ratio (Shane, 2026-12-08, with the
     *  split of barding as armor; 5 per 8 in 0.10.1, 1 per 1 before). Kept as a fraction so a hit of 4 costs exactly 1 */
    public static final int WEAR_NUM = 1, WEAR_DEN = 4;

    /** the durability a hit costs before rounding: absorbed damage at the wear rate (1 per 4) plus extra durability (Thorns),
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

    /** the share of a hit that reaches health, and the share the barding takes (none: all of it reaches health) */
    public static float healthShare(Barding tier) { return tier == null ? 1 : 1 - tier.absorbs; }

    /** the Gear.BARDING index (0 is none) */
    public int gearIndex() { return ordinal() + 1; }
}
