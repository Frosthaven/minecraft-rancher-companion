package dev.frosthaven.ranchercompanion.compat.journeymap;

import com.mojang.blaze3d.platform.NativeImage;
import dev.frosthaven.ranchercompanion.entity.DrekkiEntity;
import dev.frosthaven.ranchercompanion.look.Astral;
import dev.frosthaven.ranchercompanion.look.Lineage;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.ResourceLocation;

/**
 * Client: a drekki's map icon on JourneyMap (Shane, 2026-11-28: the skin's crop was too small to see): a 16 x 16 face
 * painted from one template in its bloodline's fur (a darker outline, a lighter snout, horns in its trim, eyes in its
 * astral's color), made once per bloodline and eye and kept as a texture.
 */
public final class DrekkiIcons {
    private DrekkiIcons() {}

    /** O outline, F fur, S snout, H horn, E eye, N nostril, . clear */
    private static final String[] FACE = {
        "................",
        "..H..........H..",
        "..HH........HH..",
        "...HH.OOOO.HH...",
        "....HOFFFFOH....",
        "...OFFFFFFFFO...",
        "..OFFFFFFFFFFO..",
        "..OFEEFFFFEEFO..",
        "..OFEEFFFFEEFO..",
        "..OFFFFFFFFFFO..",
        "..OFFSSSSSSFFO..",
        "...OSSSSSSSSO...",
        "...OSSNSSNSSO...",
        "....OSSSSSSO....",
        ".....OOOOOO.....",
        "................"};
    private static final Map<Integer, ResourceLocation> MADE = new HashMap<>();

    public static ResourceLocation of(DrekkiEntity d) {
        int key = d.line() * 16 + Math.floorMod(d.astral(), 16);
        return MADE.computeIfAbsent(key, k -> paint(Lineage.of(d.line()), d.astral(), k));
    }

    private static ResourceLocation paint(Lineage line, int astral, int key) {
        int fur = line.fur(), trim = line.trim() >= 0 ? line.trim() : shade(fur, 1.35f);
        NativeImage img = new NativeImage(16, 16, true);
        for (int y = 0; y < 16; y++) for (int x = 0; x < 16; x++) {
            char c = FACE[y].charAt(x);
            int rgb = switch (c) {
                case 'O' -> dark(fur) ? 0x8a8f9e : shade(fur, 0.45f);  /* a dark coat: a light edge, else it vanishes */
                case 'F' -> fur;
                case 'S' -> shade(fur, 1.25f);
                case 'H' -> trim;
                case 'E' -> Astral.glows(astral) ? Astral.iris(astral) : 0x2a2018;
                case 'N' -> shade(fur, 0.35f);
                default -> -1;
            };
            img.setPixelRGBA(x, y, rgb < 0 ? 0 : abgr(rgb));
        }
        ResourceLocation id = ResourceLocation.fromNamespaceAndPath("rancher_companion", "map_icon/" + key);
        Minecraft.getInstance().getTextureManager().register(id, new DynamicTexture(img));
        return id;
    }

    private static boolean dark(int rgb) { return (rgb >> 16 & 0xFF) * 0.3 + (rgb >> 8 & 0xFF) * 0.59 + (rgb & 0xFF) * 0.11 < 50; }

    private static int abgr(int rgb) { return 0xFF000000 | (rgb & 0xFF) << 16 | (rgb & 0xFF00) | (rgb >> 16 & 0xFF); }

    private static int shade(int rgb, float k) {
        int r = Math.min(255, (int) ((rgb >> 16 & 0xFF) * k)), g = Math.min(255, (int) ((rgb >> 8 & 0xFF) * k)), b = Math.min(255, (int) ((rgb & 0xFF) * k));
        return r << 16 | g << 8 | b;
    }
}
