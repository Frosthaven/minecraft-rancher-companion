package dev.frosthaven.ranchercompanion.test;

import dev.frosthaven.ranchercompanion.RancherCompanion;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.Tag;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * The Drekki Stable's blueprints as shipped keep the palette rule (Shane, 2026-12-07; tools/stable_checks.py enforces it
 * when they are made): only vanilla blocks, this mod's blocks, MineColonies' rack and Structurize's placeholder. Read
 * from the jar's own files, so it needs no MineColonies.
 */
@GameTestHolder(RancherCompanion.ID)
@PrefixGameTestTemplate(false)
public final class BlueprintPaletteTests {
    private BlueprintPaletteTests() {}

    @GameTest(template = "field", timeoutTicks = 20)
    public static void theStableBlueprintsUseOnlyAllowedBlocks(GameTestHelper t) {
        List<String> bad = new ArrayList<>();
        for (int level = 1; level <= 5; level++) {
            String path = "/blueprints/rancher_companion/haven_drekki_ranch/stable/drekkistable" + level + ".blueprint";
            try (var in = BlueprintPaletteTests.class.getResourceAsStream(path)) {
                if (in == null) { bad.add(path + " missing"); continue; }
                CompoundTag root = NbtIo.readCompressed(in, NbtAccounter.unlimitedHeap());
                for (Tag s : root.getList("palette", Tag.TAG_COMPOUND)) {
                    String n = ((CompoundTag) s).getString("Name");
                    if (!n.startsWith("minecraft:") && !n.startsWith(RancherCompanion.ID + ":") && !n.equals("minecolonies:blockminecoloniesrack")
                        && !n.equals("structurize:blocksubstitution")) bad.add("level " + level + ": " + n);
                }
                if (root.getList("palette", Tag.TAG_COMPOUND).isEmpty()) bad.add("level " + level + ": no palette");
            } catch (java.io.IOException ex) { bad.add(path + " " + ex); }
        }
        t.assertTrue(bad.isEmpty(), "blocks outside the palette rule: " + bad);
        t.succeed();
    }
}
