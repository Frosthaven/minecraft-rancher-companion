package dev.frosthaven.ranchercompanion.client.screen;

import dev.frosthaven.ranchercompanion.adventure.Hazard;
import dev.frosthaven.ranchercompanion.adventure.Route.NodeType;
import dev.frosthaven.ranchercompanion.adventure.Route.Quest;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/**
 * The adventure board's small pictures (spec, "Drekki Adventure Board": the board screen): the game's own item icons at
 * 10 px for places, node types and hazards (each reads as what it is: a lava bucket, a cobweb, a creeper head), and pixel
 * glyphs in the mod's thread colors for what has no item: the tier's pips, the hazard sign, the timeline's events, the
 * lock and an empty party slot. Names and explanations are hover text, never drawn.
 */
final class BoardIcons {
    private BoardIcons() {}

    static final int TIER1 = 0xFF6AA83E, TIER2 = 0xFFE0A84A, TIER3 = 0xFFE07A6A;

    /** a tier's color: green, gold, red */
    static int tierColor(int tier) { return tier <= 1 ? TIER1 : tier == 2 ? TIER2 : TIER3; }

    /** an item at a size (16 is the game's own), its top left at x, y */
    static void item(GuiGraphics g, ItemStack s, int x, int y, int size) {
        g.pose().pushPose();
        g.pose().translate(x, y, 0);
        g.pose().scale(size / 16f, size / 16f, 1);
        g.renderItem(s, 0, 0);
        g.pose().popPose();
    }

    private static ItemStack of(Item i) { return new ItemStack(i); }

    /** a hazard's picture */
    static ItemStack hazard(Hazard h) {
        return of(switch (h) {
            case LAVA -> Items.LAVA_BUCKET;
            case FIRE -> Items.FIRE_CHARGE;
            case DEEP_WATER -> Items.WATER_BUCKET;
            case COLD -> Items.SNOWBALL;
            case FALLS -> Items.FEATHER;
            case VOID -> Items.END_PORTAL_FRAME;
            case DARKNESS -> Items.INK_SAC;
            case AMBUSH -> Items.ARROW;
            case WEBS -> Items.COBWEB;
            case LONG_ROAD -> Items.COMPASS;
            case WOUNDS -> Items.SPIDER_EYE;
            case HOGLINS -> Items.HOGLIN_SPAWN_EGG;
            case PIGLINS -> Items.PIGLIN_HEAD;
            case GHASTS -> Items.GHAST_TEAR;
            case CREEPERS -> Items.CREEPER_HEAD;
            case ENDERMEN -> Items.ENDER_PEARL;
        });
    }

    /** a node type's picture; the destination's is its place's (null: the hazard sign, drawn as a glyph) */
    static ItemStack node(NodeType t, Quest q) {
        return switch (t) {
            case TRAVEL -> new ItemStack(dev.frosthaven.ranchercompanion.block.DrekkiBlocks.FOOTPRINT.get());
            case HAZARD -> null;
            case FIGHT -> of(Items.IRON_SWORD);
            case GATHER -> of(Items.WHEAT);
            case DESTINATION -> place(q);
        };
    }

    /** a quest's place: its structure's look (vanilla's by name, a modded one a map), else its dimension's ground */
    static ItemStack place(Quest q) {
        String s = q.structure();
        if (s == null) return of(q.dimension().endsWith("the_nether") ? Items.NETHERRACK : q.dimension().endsWith("the_end") ? Items.END_STONE : Items.GRASS_BLOCK);
        String p = s.substring(s.indexOf(':') + 1);
        Item i;
        if (p.contains("village")) i = Items.BELL;
        else if (p.contains("desert_pyramid")) i = Items.CHISELED_SANDSTONE;
        else if (p.contains("jungle")) i = Items.MOSSY_COBBLESTONE;
        else if (p.contains("shipwreck")) i = Items.OAK_BOAT;
        else if (p.contains("ocean_ruin")) i = Items.SUSPICIOUS_SAND;
        else if (p.contains("buried_treasure")) i = Items.CHEST;
        else if (p.contains("mineshaft")) i = Items.RAIL;
        else if (p.contains("igloo")) i = Items.SNOW_BLOCK;
        else if (p.contains("pillager")) i = Items.CROSSBOW;
        else if (p.contains("trail_ruins")) i = Items.BRUSH;
        else if (p.contains("ruined_portal")) i = Items.CRYING_OBSIDIAN;
        else if (p.contains("monument")) i = Items.PRISMARINE;
        else if (p.contains("mansion")) i = Items.TOTEM_OF_UNDYING;
        else if (p.contains("ancient_city")) i = Items.ECHO_SHARD;
        else if (p.contains("trial")) i = Items.TRIAL_KEY;
        else if (p.contains("stronghold")) i = Items.ENDER_EYE;
        else if (p.contains("fortress")) i = Items.NETHER_BRICKS;
        else if (p.contains("bastion")) i = Items.GILDED_BLACKSTONE;
        else if (p.contains("end_city")) i = Items.SHULKER_SHELL;
        else if (p.contains("swamp_hut") || p.contains("witch")) i = Items.CAULDRON;
        else i = Items.FILLED_MAP;
        return of(i);
    }

    /** a supply run's picture (the colony's bell) */
    static ItemStack supply() { return of(Items.BELL); }

    // ---- glyphs ----

    private static void glyph(GuiGraphics g, String[] rows, int x, int y, int color) {
        for (int r = 0; r < rows.length; r++)
            for (int c = 0; c < rows[r].length(); c++) if (rows[r].charAt(c) == 'X') g.fill(x + c, y + r, x + c + 1, y + r + 1, color);
    }

    /** a tier's pips: three small diamonds, the first tier ones filled in the tier's color, the rest dim; 13 x 3 */
    static void tier(GuiGraphics g, int x, int y, int tier) {
        for (int i = 0; i < 3; i++) {
            int c = i < tier ? tierColor(tier) : 0xFF4A3A4E, px = x + i * 5;
            g.fill(px + 1, y, px + 2, y + 3, c);
            g.fill(px, y + 1, px + 3, y + 2, c);
        }
    }

    /** the hazard node's sign: a yellow triangle with its mark, 10 x 9 */
    private static final String[] SIGN = {"....XX....", "....XX....", "...X..X...", "...XXXX...", "..XX..XX..", "..XX..XX..", ".XXXXXXXX.", ".XXX..XXX.", "XXXXXXXXXX"};

    static void sign(GuiGraphics g, int x, int y) { glyph(g, SIGN, x, y, 0xFFE0B040); }

    /** a tick, 7 x 6 (a countered hazard, a cleared node) */
    private static final String[] TICK = {"......X", ".....XX", "X...XX.", "XX.XX..", ".XXX...", "..X...."};

    static void tick(GuiGraphics g, int x, int y, int color) { glyph(g, TICK, x, y, color); }

    /** a cross, 6 x 6 (knocked out) */
    private static final String[] CROSS = {"XX..XX", ".XXXX.", "..XX..", "..XX..", ".XXXX.", "XX..XX"};

    static void cross(GuiGraphics g, int x, int y, int color) { glyph(g, CROSS, x, y, color); }

    /** a barding plate, 7 x 6: whole, or cracked (broken: a red crack across it) */
    private static final String[] PLATE = {"XX...XX", "XXXXXXX", "XXXXXXX", ".XXXXX.", ".XXXXX.", "..XXX.."};
    private static final String[] CRACK = {"...X...", "...XX..", "..XX...", "...XX..", "..XX...", "...X..."};

    static void plate(GuiGraphics g, int x, int y, boolean broken) {
        glyph(g, PLATE, x, y, broken ? 0xFF8D939E : 0xFF6AA83E);
        if (broken) glyph(g, CRACK, x, y, 0xFFE07A6A);
    }

    /** turned back: an arrow bending back, 7 x 6 */
    private static final String[] BACK = {"..X....", ".XXXXX.", "XXX...X", ".X....X", "......X", "..XXXX."};

    static void back(GuiGraphics g, int x, int y, int color) { glyph(g, BACK, x, y, color); }

    /** tired: two small z's, 7 x 6 */
    private static final String[] TIRED = {"XXX....", "..X....", ".X.XXXX", "XXX...X", ".....X.", "....XXX"};

    static void tired(GuiGraphics g, int x, int y, int color) { glyph(g, TIRED, x, y, color); }

    /** a padlock, 7 x 8 (Send for a non-member) */
    private static final String[] LOCK = {"..XXX..", ".X...X.", ".X...X.", "XXXXXXX", "XXX.XXX", "XXX.XXX", "XXXXXXX", "XXXXXXX"};

    static void lock(GuiGraphics g, int x, int y, int color) { glyph(g, LOCK, x, y, color); }

    /** a plus, 7 x 7 (an empty party slot) */
    private static final String[] PLUS = {"...X...", "...X...", "...X...", "XXXXXXX", "...X...", "...X...", "...X..."};

    static void plus(GuiGraphics g, int x, int y, int color) { glyph(g, PLUS, x, y, color); }

    /** finds: a small sack, 6 x 6 */
    private static final String[] SACK = {".XXXX.", "..XX..", ".XXXX.", "XXXXXX", "XXXXXX", ".XXXX."};

    static void sack(GuiGraphics g, int x, int y, int color) { glyph(g, SACK, x, y, color); }

    /** the party's place on the route: a small pointer, 4 x 7 */
    private static final String[] HERE = {"X...", "XX..", "XXX.", "XXXX", "XXX.", "XX..", "X..."};

    static void here(GuiGraphics g, int x, int y, int color) { glyph(g, HERE, x, y, color); }
}
