package dev.frosthaven.ranchercompanion.client;

import static dev.frosthaven.ranchercompanion.client.SelfTest.cmd;
import static dev.frosthaven.ranchercompanion.client.SelfTest.mc;
import static dev.frosthaven.ranchercompanion.client.SelfTest.quiet;
import static dev.frosthaven.ranchercompanion.client.SelfTest.step;

import com.ldtteam.blockui.Pane;
import com.ldtteam.blockui.controls.Button;
import com.ldtteam.blockui.views.View;
import com.ldtteam.structurize.client.gui.WindowExtendedBuildTool;
import com.ldtteam.structurize.storage.StructurePacks;
import com.ldtteam.structurize.storage.rendering.RenderingCache;
import dev.frosthaven.ranchercompanion.RancherCompanion;
import net.minecraft.core.BlockPos;

/**
 * The Build Tool as a player uses it, in a fresh session (Structurize keeps its pack and preview state per game): open
 * it, switch to a style pack, open its folders, pick a blueprint FIRST, then its level 2 and level 1 again. A screenshot
 * after each pick shows whether the preview is drawn. Spec "pack|folder/sub|key": key is part of the blueprint
 * button's id (a hut's id ends with its block's description id). Players reported no stable preview on the first pick.
 */
final class SelfTestBuildTool {
    private SelfTestBuildTool() {}

    private static WindowExtendedBuildTool win;

    private static WindowExtendedBuildTool open(BlockPos pos) {
        WindowExtendedBuildTool w = new WindowExtendedBuildTool(pos, 1, null, WindowExtendedBuildTool.BLOCK_BLUEPRINT_REQUIREMENT, mc().level.registryAccess());
        w.open();
        return w;
    }

    /** the first button in the window whose id matches */
    private static Button find(Pane p, java.util.function.Predicate<String> id) {
        if (p instanceof Button b && b.getID() != null && id.test(b.getID())) return b;
        if (p instanceof View v) for (Pane c : v.getChildren()) { Button b = find(c, id); if (b != null) return b; }
        return null;
    }

    /** a level row's button: its id is the row's hidden "id" text (Structurize's levels list) */
    private static Button levelButton(Pane p, String suffix) {
        if (p instanceof View v) {
            Pane t = null, b = null;
            for (Pane c : v.getChildren()) {
                if ("id".equals(c.getID())) t = c;
                if ("level".equals(c.getID())) b = c;
            }
            if (t instanceof com.ldtteam.blockui.controls.Text text && b instanceof Button button && b.isVisible()
                && text.getText() != null && text.getText().getString().endsWith(suffix)) return button;
            for (Pane c : v.getChildren()) { Button f = levelButton(c, suffix); if (f != null) return f; }
        }
        return null;
    }

    private static boolean clickLevel(int index) {
        Button b = win == null ? null : levelButton(win, ":" + index);
        RancherCompanion.LOG.info("[selftest] build tool click level {}: {}", index + 1, b == null ? "NOT FOUND" : "found");
        if (b == null) return false;
        win.onButtonClicked(b);
        return true;
    }

    private static boolean click(java.util.function.Predicate<String> id, String what) {
        Button b = win == null ? null : find(win, id);
        RancherCompanion.LOG.info("[selftest] build tool click {}: {}", what, b == null ? "NOT FOUND" : b.getID());
        if (b == null) return false;
        win.onButtonClicked(b);
        return true;
    }

    private static boolean previewSet() {
        var d = RenderingCache.getOrCreateBlueprintPreviewData("blueprint");
        var bp = d.getBlueprint();
        String renderer = "none";
        try {  /* Structurize turns a renderer off for good after a fatal exception (its crashingObjects set goes null) */
            var f = com.ldtteam.structurize.client.BlueprintHandler.class.getDeclaredField("rendererCache");
            f.setAccessible(true);
            var r = ((com.google.common.cache.Cache<?, ?>) f.get(com.ldtteam.structurize.client.BlueprintHandler.getInstance())).getIfPresent(d.getRenderKey());
            if (r != null) {
                var c = r.getClass().getDeclaredField("crashingObjects");
                c.setAccessible(true);
                renderer = c.get(r) == null ? "DEAD" : "alive";
            }
        } catch (ReflectiveOperationException | RuntimeException x) { renderer = "unknown " + x; }
        RancherCompanion.LOG.info("[selftest] build tool preview: blueprint {}, pos {}, renderer {}, render key {}", bp == null ? null : bp.getFileName(), d.getPos(), renderer, d.getRenderKey());
        return bp != null && "alive".equals(renderer);
    }

    static void steps(BlockPos o, String spec) {
        String[] s = spec.split("\\|");
        String pack = s[0], key = s[2];
        String[] folders = s[1].split("/");
        quiet("bt_face", 20, () -> { cmd("gamemode creative"); cmd("tp @s " + (o.getX() + 0.5) + " " + o.getY() + " " + (o.getZ() + 0.5) + " -90 25"); });
        quiet("bt_open", 40, () -> { SelfTest.close(); win = open(null); });
        step("bt_switch_pack", 60, () -> {
            /* the pack window's select button: StructurePacks.switchSelectedPack, then the build tool again at the preview's spot */
            StructurePacks.switchSelectedPack(pack);
            win = open(RenderingCache.getOrCreateBlueprintPreviewData("blueprint").getPos());
        }, () -> StructurePacks.getSelectedPack() != null && pack.equals(StructurePacks.getSelectedPack().getName()));
        String path = "";
        for (String f : folders) {
            String id = path.isEmpty() ? f : path + "/" + f;
            path = id;
            step("bt_folder_" + f, 60, () -> click(id::equals, "folder " + id), () -> find(win, b -> b.startsWith(id + ":")) != null || find(win, b -> b.startsWith(id + "/")) != null);
        }
        String depth = path;
        step("bt_first_pick", 100, () -> click(b -> b.startsWith(depth + ":") && b.contains(key), "blueprint " + key), SelfTestBuildTool::previewSet);
        /* from above and behind: the whole preview with its border box (the footprint the stable grows into) */
        step("bt_first_pick_wide", 40, () -> cmd("tp @s " + (o.getX() - 6.5) + " " + (o.getY() + 12) + " " + (o.getZ() + 0.5) + " -90 35"), SelfTestBuildTool::previewSet);
        step("bt_level2", 100, () -> clickLevel(1), SelfTestBuildTool::previewSet);
        step("bt_level1_again", 100, () -> clickLevel(0), SelfTestBuildTool::previewSet);
        quiet("bt_end", 10, SelfTest::close);
    }
}
