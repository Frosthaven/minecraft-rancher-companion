package dev.frosthaven.ranchercompanion.test;

import dev.frosthaven.ranchercompanion.compat.minecolonies.ColonyTestKit;
import dev.frosthaven.ranchercompanion.compat.minecolonies.stable.StableTestKit;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * The Drekki Stable's upgrades (spec, "The stable's lighting" and "Upgrades drop nothing"; colony run): levels 1 to 5
 * built one after the other through Structurize's placer, as upgrades, leave no walkable cell under a roof, nor in the
 * fenced yard, at block light 0 (a monster spawns there at night), and no item lying in the building (a lantern or
 * footprints whose support an upgrade changed dropped as an item: level 3's front eave lanterns lay in the level 4
 * barn). The game's own light engine is the authority; tools/stable_checks.py's models are the generator's early guard.
 * Each level's reading is logged ("stable light", hut-relative x,y,z=light) to compare with the model.
 */
@GameTestHolder("rancher_colonies")
@PrefixGameTestTemplate(false)
public final class StableLightTests {
    private StableLightTests() {}

    /** each level's half width, stall depth and yard depth (tools/stable_blueprints.py level_plan) */
    static final int[] HALF = {0, 5, 6, 6, 6, 6}, DEPTH = {0, 3, 4, 4, 6, 7}, YARD = {0, 4, 5, 6, 7, 9};
    /** ticks the light engine gets after a level is placed */
    static final int SETTLE = 40;

    @GameTest(template = "field", timeoutTicks = 5 * SETTLE + 200, batch = "stable_light")
    public static void upgradesLeaveNoDarkCellAndNoItem(GameTestHelper t) {
        if (ColonyJobTests.skip(t)) return;
        /* the ground a real world has: the field is air, so the blueprint's kept ground (placeholders) would sit a block low */
        for (int x = 0; x < 33; x++) for (int z = 0; z < 33; z++) t.setBlock(new BlockPos(x, 0, z), net.minecraft.world.level.block.Blocks.GRASS_BLOCK);
        Object c = StableTests.colony(t, StableTests.player(t, "Lamplighter"));
        Object b = StableTestKit.hut(t.getLevel(), c, t.absolutePos(StableTests.BUILT_HUT));
        level(t, c, b, 1, new ArrayList<>());
    }

    static void level(GameTestHelper t, Object c, Object b, int level, List<String> bad) {
        String err = StableTestKit.build(b, level);
        if (err != null) { ColonyTestKit.delete((com.minecolonies.api.colony.IColony) c); t.fail("level " + level + " built: " + err); }
        t.runAfterDelay(SETTLE, () -> {
            String dark = scan(t.getLevel(), b, level);
            if (dark != null) bad.add(dark);
            String loose = items(t.getLevel(), b, level);
            if (loose != null) bad.add(loose);
            if (level < 5) { level(t, c, b, level + 1, bad); return; }
            ColonyTestKit.delete((com.minecolonies.api.colony.IColony) c);
            t.assertTrue(bad.isEmpty(), "dark walkable cells or dropped items: " + bad);
            t.succeed();
        });
    }

    /** the items lying inside the building's corners (one block round them) after this level's build, named with their
     *  hut-relative cells; removed so the next level counts its own; null when there are none */
    static String items(ServerLevel l, Object b, int level) {
        BlockPos[] k = StableTestKit.corners(b);
        BlockPos hut = StableTestKit.hut(b);
        var box = new net.minecraft.world.phys.AABB(k[0].getX() - 1, k[0].getY() - 1, k[0].getZ() - 1, k[1].getX() + 2, k[1].getY() + 2, k[1].getZ() + 2);
        List<String> found = new ArrayList<>();
        for (var e : l.getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class, box)) {
            BlockPos r = e.blockPosition().subtract(hut);
            found.add(e.getItem().getCount() + " " + net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(e.getItem().getItem()) + " at " + r.toShortString());
            e.discard();
        }
        org.slf4j.LoggerFactory.getLogger("stable light").info("level {}: {} items in the building {}", level, found.size(), found);
        return found.isEmpty() ? null : "level " + level + ": " + found.size() + " items " + found;
    }

    /** a cell an entity stands in: no collision above a carpet's height here and above, a sturdy top below */
    static boolean open(ServerLevel l, BlockPos q) {
        VoxelShape s = l.getBlockState(q).getCollisionShape(l, q);
        return s.isEmpty() || s.max(Direction.Axis.Y) <= 0.2;
    }

    /** reads every walkable cell inside the building's corners that is roofed (any block above up to the corners' top)
     *  or in the yard; logs them all; returns the dark ones' summary, or null */
    static String scan(ServerLevel l, Object b, int level) {
        BlockPos[] k = StableTestKit.corners(b);
        BlockPos hut = StableTestKit.hut(b), h = StableTestKit.hatchery(b);
        int x0 = h.getX() - HALF[level], x1 = h.getX() + HALF[level], z0 = h.getZ() + DEPTH[level] + 2, z1 = z0 + YARD[level] - 1;
        StringBuilder all = new StringBuilder();
        List<String> dark = new ArrayList<>();
        int cells = 0, low = 15;
        for (BlockPos q : BlockPos.betweenClosed(k[0], k[1])) {
            if (!open(l, q) || !open(l, q.above()) || !l.getBlockState(q.below()).isFaceSturdy(l, q.below(), Direction.UP)) continue;
            boolean roof = false;
            for (int y = q.getY() + 1; y <= k[1].getY() && !roof; y++) roof = !l.getBlockState(new BlockPos(q.getX(), y, q.getZ())).isAir();
            boolean yard = q.getY() == h.getY() && q.getX() >= x0 && q.getX() <= x1 && q.getZ() >= z0 && q.getZ() <= z1;
            if (!roof && !yard) continue;
            int v = l.getBrightness(LightLayer.BLOCK, q);
            BlockPos r = q.subtract(hut);
            cells++;
            low = Math.min(low, v);
            all.append(r.getX()).append(',').append(r.getY()).append(',').append(r.getZ()).append('=').append(v).append(';');
            if (v == 0) dark.add(r.toShortString());
        }
        var log = org.slf4j.LoggerFactory.getLogger("stable light");
        log.info("level {}: {} roofed or yard cells, {} dark, lowest {}; dark at {}", level, cells, dark.size(), low, dark);
        log.info("level {} cells {}", level, all);
        return dark.isEmpty() ? null : "level " + level + ": " + dark.size() + " at " + dark;
    }
}
