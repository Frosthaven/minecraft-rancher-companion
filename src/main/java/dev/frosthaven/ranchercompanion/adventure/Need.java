package dev.frosthaven.ranchercompanion.adventure;

import dev.frosthaven.ranchercompanion.adventure.Route.Quest;
import dev.frosthaven.ranchercompanion.item.Barding;

/**
 * What a route calls for (spec, "Drekki Adventure Board": the requirement; Shane, 2026-12-21: "As long as healthy drekki
 * can reach the end by meeting at least half of the req should succeed."). Pure.
 *
 * <p>Strength is effective health: the health a drekki brings over the share of a hit that reaches it. A plain Mature
 * (average ranks, no barding, no traits) has 50; the same in iron barding 50 / 0.3 = 167. On a route it is measured
 * against the plain Mature: health times the plain Mature's expected loss over the drekki's own expected loss there
 * ({@link Risk}), so barding and its wear, Toughness, Power, Stamina, home ground and the party's counters all count.
 * Every member walks the whole route and the party arrives when one of them does, so the party's strength is its
 * strongest member's.
 *
 * <p>A route's requirement comes from its tier and route: tier 1 calls for a plain Mature in wood barding, tier 2 in iron,
 * tier 3 in netherite (100, 167, 333), the shortcut all of it, the foraging trail 0.9, the safe road 0.7. A route never
 * takes more from a plain Mature than its requirement over {@link #MARGIN}: a route whose own hazards and fights add up
 * to more has all its damage scaled down to that ({@link #scale}). So a full-health party at half its requirement is
 * expected to lose at most 0.8 of its strongest member's health and arrives; at the full requirement at most 0.4.
 */
public final class Need {
    private Need() {}

    /** the plain Mature's health (Vitals: stage 3 at rank B) */
    static final float MATURE = 50;
    /** the barding a plain Mature wears to meet each tier's requirement */
    static final Barding[] TIER_BARDING = {Barding.WOOD, Barding.IRON, Barding.NETHERITE};
    /** each route's share of its tier's requirement (Route.Style order: shortcut, safe road, foraging trail) */
    public static final float[] ROUTE = {1.0f, 0.7f, 0.9f};
    /** a route takes at most requirement / MARGIN from a plain Mature */
    public static final float MARGIN = 2.5f;
    /** the share of the requirement that always arrives */
    public static final float HALF = 0.5f;

    /** a route's requirement, in effective health */
    public static float requirement(Quest q) {
        return MATURE / Barding.healthShare(TIER_BARDING[Tuning.tierIndex(q.tier())]) * ROUTE[q.style().ordinal()];
    }

    /** the factor on every hit of this route: 1, or less when its plain Mature would lose more than requirement / MARGIN */
    public static float scale(Quest q) {
        float raw = Risk.plainRaw(q), cap = requirement(q) / MARGIN;
        return raw <= cap ? 1f : cap / raw;
    }

    /** a party's strength over the route's requirement (Risk.Report.ratio): 1 meets it, HALF arrives */
    public static float ratio(Quest q, float strength) { return strength / requirement(q); }
}
