package dev.frosthaven.ranchercompanion.adventure;

import java.util.List;
import java.util.Locale;

/**
 * The hazards of an adventure's route (spec, "Drekki Adventure Board"), each with its damage weight and the traits that
 * counter it: one active member with any of them cancels the hazard for the whole party. This enum is the one table of
 * hazard to trait; each trait is here for what it really does in the game (trait/, the lang file's descriptions).
 * Pure: no Minecraft types (unit tested).
 */
public enum Hazard {
    /** lava fields and lava lakes: Lava Walker walks on lava */
    LAVA(1.5f, "lava_walker"),
    /** burning ground, fire mobs: Stamp Out puts fire out */
    FIRE(1.2f, "stamp_out"),
    /** oceans, rivers, deep water: Downstream swims and holds breath, Ocean Walker walks on water, Undertow lifts the drowning */
    DEEP_WATER(1.0f, "downstream", "ocean_walker", "undertow"),
    /** snow, ice, powder snow: Frost Strider stays on powder snow, Huddle Up treats freezing */
    COLD(1.0f, "frost_strider", "huddle_up"),
    /** cliffs and peaks: Soft Landing, Cloud Stompers' second jump, Wings of Hope's flight, Leap of Faith's slow fall */
    FALLS(1.2f, "soft_landing", "cloud_stompers", "wings_of_hope", "leap_of_faith"),
    /** the End's void: Rewind returns from the void, Wings of Hope flies */
    VOID(2.0f, "rewind", "wings_of_hope"),
    /** caves and the dark: Inverse Luminance gives light, Night Watch keeps phantoms away */
    DARKNESS(0.8f, "inverse_luminance", "night_watch"),
    /** forests and jungles: Duck and Cover bounces arrows, Predator's Eye shows mobs through walls, Fade turns attackers
     *  away, Spirit Veil hides its rider */
    AMBUSH(1.0f, "duck_cover", "predators_eye", "fade", "spirit_veil"),
    /** cobwebs (spiders, mineshafts): Web Cutter */
    WEBS(0.8f, "web_cutter"),
    /** a long route (tier 2 and up): the Open Road and Four Winds move faster, Hibernation Plan eats less */
    LONG_ROAD(0.6f, "open_road", "four_winds", "hibernation_plan"),
    /** wounds and poison after a fight: Balm Salve treats harmful effects, Draconic Vampirism heals from damage dealt */
    WOUNDS(1.0f, "balm_salve", "draconic_vampirism"),
    /** hoglins: Hoglin Ward keeps them away */
    HOGLINS(1.2f, "hoglin_ward"),
    /** piglins: Fallen Emperor makes them treat the party as wearing gold */
    PIGLINS(1.0f, "fallen_emperor"),
    /** ghasts: Hide and Seek makes them ignore the party */
    GHASTS(1.2f, "hide_seek"),
    /** creepers: Natural Repellant keeps them away */
    CREEPERS(1.3f, "natural_repellant"),
    /** endermen: Staring Contest stops their anger */
    ENDERMEN(1.0f, "staring_contest");

    /** damage of this hazard against the tier's base (Tuning.HAZARD_DAMAGE) */
    public final float weight;
    /** the trait ids that counter it, in the order a counter is credited */
    public final List<String> counters;

    Hazard(float weight, String... counters) { this.weight = weight; this.counters = List.of(counters); }

    public String id() { return name().toLowerCase(Locale.ROOT); }

    /** the first trait of these that counters it, or null */
    public String counterIn(List<String> traits) {
        for (String c : counters) if (traits.contains(c)) return c;
        return null;
    }

    /** by id, either case; null for an unknown one (a datapack's typo is skipped) */
    public static Hazard byId(String id) {
        if (id == null) return null;
        for (Hazard h : values()) if (h.name().equalsIgnoreCase(id)) return h;
        return null;
    }
}
