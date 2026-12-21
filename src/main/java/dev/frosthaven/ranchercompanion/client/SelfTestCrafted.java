package dev.frosthaven.ranchercompanion.client;

import static dev.frosthaven.ranchercompanion.client.SelfTest.at;
import static dev.frosthaven.ranchercompanion.client.SelfTest.close;
import static dev.frosthaven.ranchercompanion.client.SelfTest.cmd;
import static dev.frosthaven.ranchercompanion.client.SelfTest.hotbar;
import static dev.frosthaven.ranchercompanion.client.SelfTest.mc;
import static dev.frosthaven.ranchercompanion.client.SelfTest.quiet;
import static dev.frosthaven.ranchercompanion.client.SelfTest.select;
import static dev.frosthaven.ranchercompanion.client.SelfTest.step;
import static dev.frosthaven.ranchercompanion.client.SelfTest.stepUntil;
import static dev.frosthaven.ranchercompanion.client.SelfTest.useOn;

import dev.frosthaven.ranchercompanion.RancherCompanion;
import dev.frosthaven.ranchercompanion.block.DrekkiBlocks;
import dev.frosthaven.ranchercompanion.block.TombstoneBlock;
import dev.frosthaven.ranchercompanion.item.DrekkiItems;
import dev.frosthaven.ranchercompanion.item.LookSwapRecipe;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BooleanProperty;

/**
 * The crafted tombstone and the decorative MineColonies graves in the real game (Shane, 2026-12-21;
 * -Drancher_companion.selftest.crafted=true, JEI in run/mods; with MineColonies and its libraries too for the graves):
 * JEI's recipe views, both looks placed, and the graves in a live colony (a player near, so it ticks) with a graveyard
 * and its gravedigger, beside a real grave, through three days of sprinted game ticks.
 */
final class SelfTestCrafted {
    private SelfTestCrafted() {}

    private static <T> T on(java.util.function.Supplier<T> f) {
        var s = mc().getSingleplayerServer();
        if (s == null) return null;
        return s.isSameThread() ? f.get() : s.submit(f).join();
    }

    private static ServerPlayer sp() { var s = mc().getSingleplayerServer(); return s == null ? null : s.getPlayerList().getPlayer(mc().player.getUUID()); }

    private static boolean jei() { return net.neoforged.fml.ModList.get().isLoaded("jei"); }

    private static boolean colonies() { return net.neoforged.fml.ModList.get().isLoaded("minecolonies"); }

    private static boolean recipesShown() { return mc().screen != null && mc().screen.getClass().getName().contains("RecipesGui"); }

    private static ItemStack stack(String id) { return new ItemStack(BuiltInRegistries.ITEM.get(ResourceLocation.parse(id))); }

    private static boolean look(BlockPos p, BooleanProperty prop, boolean want) {
        BlockState s = mc().level.getBlockState(p);
        return s.hasProperty(prop) && s.getValue(prop) == want;
    }

    static void cam(double x, double y, double z, float yaw, float pitch) { cmd("tp @s " + x + " " + y + " " + z + " " + yaw + " " + pitch); }

    static Object colony;
    static BlockPos realGrave;

    static void steps(BlockPos o) {
        ItemStack whole = new ItemStack(DrekkiItems.TOMBSTONE.get()), cracked = LookSwapRecipe.other(whole, TombstoneBlock.CRACKED);
        quiet("cr_setup", 40, () -> { close(); cmd("time set 6000"); cmd("gamerule doDaylightCycle true"); cmd("gamerule doMobSpawning false"); cmd("weather clear"); });
        if (jei()) {
            step("cr_jei_tombstone_recipe", 40, () -> dev.frosthaven.ranchercompanion.compat.jei.DrekkiJei.show(whole, true),
                () -> recipesShown() && dev.frosthaven.ranchercompanion.compat.jei.DrekkiJei.recipesFor(whole) == 2);
            step("cr_jei_tombstone_swap", 40, () -> { close(); dev.frosthaven.ranchercompanion.compat.jei.DrekkiJei.show(cracked, true); },
                () -> recipesShown() && dev.frosthaven.ranchercompanion.compat.jei.DrekkiJei.recipesFor(cracked) == 1);
            step("cr_jei_tombstone_swap_back", 40, () -> { close(); dev.frosthaven.ranchercompanion.compat.jei.DrekkiJei.show(cracked, false); }, SelfTestCrafted::recipesShown);
        }
        /* both looks placed by the player, then a look at them (no HUD) */
        BlockPos a = o.offset(-3, 0, -6), b = o.offset(-1, 0, -6);
        quiet("cr_stand", 20, () -> { close(); cam(o.getX() - 1.5, o.getY(), o.getZ() - 3.5, 180, 45); });
        step("cr_place_whole", 20, () -> { hotbar(0, "rancher_companion:tombstone"); select(0); useOn(a.below(), Direction.UP); },
            () -> mc().level.getBlockState(a).is(DrekkiBlocks.TOMBSTONE.get()) && look(a, TombstoneBlock.CRACKED, false));
        step("cr_place_cracked", 20, () -> { hotbar(0, "rancher_companion:tombstone[minecraft:block_state={cracked:\"true\"}]"); select(0); useOn(b.below(), Direction.UP); },
            () -> mc().level.getBlockState(b).is(DrekkiBlocks.TOMBSTONE.get()) && look(b, TombstoneBlock.CRACKED, true));
        step("cr_hand_cracked", 20, () -> {}, () -> LookSwapRecipe.swapped(mc().player.getMainHandItem(), TombstoneBlock.CRACKED) || mc().player.getMainHandItem().isEmpty());
        step("cr_tombstones_placed", 30, () -> { SelfTestMail.gui(false); cam(o.getX() - 1.5, o.getY() + 0.4, o.getZ() - 3.6, 180, 22); }, () -> true);
        quiet("cr_hud_back", 5, () -> SelfTestMail.gui(true));
        if (!colonies()) return;
        ItemStack fresh = stack("rancher_companion:colony_grave");
        ItemStack decayed = LookSwapRecipe.other(fresh, dev.frosthaven.ranchercompanion.compat.minecolonies.graves.DecayGraveBlock.DECAYED);
        if (jei()) {
            step("cr_jei_grave_recipe", 40, () -> dev.frosthaven.ranchercompanion.compat.jei.DrekkiJei.show(fresh, true),
                () -> recipesShown() && dev.frosthaven.ranchercompanion.compat.jei.DrekkiJei.recipesFor(fresh) == 2);
            step("cr_jei_grave_swap", 40, () -> { close(); dev.frosthaven.ranchercompanion.compat.jei.DrekkiJei.show(decayed, true); },
                () -> recipesShown() && dev.frosthaven.ranchercompanion.compat.jei.DrekkiJei.recipesFor(decayed) == 1);
            step("cr_jei_named_grave_recipe", 40, () -> { close(); dev.frosthaven.ranchercompanion.compat.jei.DrekkiJei.show(stack("rancher_companion:colony_named_grave"), true); },
                () -> recipesShown() && dev.frosthaven.ranchercompanion.compat.jei.DrekkiJei.recipesFor(stack("rancher_companion:colony_named_grave")) == 1);
        }
        /* a colony far off with a graveyard and its gravedigger; a citizen dies in it (a real grave) */
        BlockPos c = o.offset(300, 0, 300), yard = c.offset(10, 0, 10);  /* away from colonies earlier runs left in this world */
        BlockPos[] ours = {c.offset(3, 0, 4), c.offset(5, 0, 4), c.offset(7, 0, 4)};
        quiet("cr_go", 80, () -> { close(); cam(c.getX() + 5.5, c.getY(), c.getZ() + 1.5, 0, 45); });  /* its chunks loaded first */
        quiet("cr_colony", 60, () -> {
            cmd("fill " + at(c.offset(-6, -1, -6)) + " " + at(c.offset(20, -1, 20)) + " stone");
            cmd("fill " + at(c.offset(-6, 0, -6)) + " " + at(c.offset(20, 8, 20)) + " air");
            cam(c.getX() + 5.5, c.getY(), c.getZ() + 1.5, 0, 45);
            on(() -> { colony = dev.frosthaven.ranchercompanion.compat.minecolonies.graves.GraveTestKit.colonyWithGravedigger(sp().serverLevel(), c, yard, sp()); return null; });
        });
        Object[] citizen = {null};
        quiet("cr_citizen", 60, () -> on(() -> { citizen[0] = dev.frosthaven.ranchercompanion.compat.minecolonies.graves.GraveTestKit.citizen(sp().serverLevel(), colony, c.offset(1, 0, 7)); return null; }));
        step("cr_citizen_dies", 40, () -> on(() -> { realGrave = dev.frosthaven.ranchercompanion.compat.minecolonies.graves.GraveTestKit.dies(sp().serverLevel(), colony, citizen[0]); return null; }),
            () -> realGrave != null && on(() -> dev.frosthaven.ranchercompanion.compat.minecolonies.graves.GraveTestKit.listed(colony).contains(realGrave)));
        BooleanProperty dec = dev.frosthaven.ranchercompanion.compat.minecolonies.graves.DecayGraveBlock.DECAYED;
        step("cr_place_grave", 20, () -> { hotbar(0, "rancher_companion:colony_grave"); select(0); useOn(ours[0].below(), Direction.UP); }, () -> look(ours[0], dec, false));
        step("cr_place_grave_decayed", 20, () -> { hotbar(0, "rancher_companion:colony_grave[minecraft:block_state={decayed:\"true\"}]"); select(0); useOn(ours[1].below(), Direction.UP); },
            () -> look(ours[1], dec, true));
        step("cr_place_named_grave", 20, () -> { hotbar(0, "rancher_companion:colony_named_grave"); select(0); useOn(ours[2].below(), Direction.UP); },
            () -> mc().level.getBlockState(ours[2]).getBlock().getDescriptionId().contains("colony_named_grave"));
        step("cr_graves_placed", 30, () -> { hotbar(0, "air"); SelfTestMail.gui(false); cam(c.getX() + 5.5, c.getY() + 1.2, c.getZ() + 1.0, 0, 28); }, () -> true);
        quiet("cr_hud_back2", 5, () -> SelfTestMail.gui(true));
        plaque(c, ours[2]);
        /* three days of game ticks at sprint speed, the player in the colony (so it is active and its gravedigger works) */
        long[] day0 = {0};
        quiet("cr_sprint", 20, () -> { day0[0] = mc().level.getDayTime() / 24000; cmd("tick sprint 72000"); });
        stepUntil("cr_three_days", 40, 1200, () -> {}, () -> Boolean.FALSE.equals(on(() -> sp().server.tickRateManager().isSprinting())));
        step("cr_graves_stay", 20, () -> {
            long days = mc().level.getDayTime() / 24000 - day0[0];
            boolean realThere = realGrave != null && Boolean.TRUE.equals(on(() -> dev.frosthaven.ranchercompanion.compat.minecolonies.graves.GraveTestKit.realGrave(sp().serverLevel(), realGrave)));
            int buried = on(() -> dev.frosthaven.ranchercompanion.compat.minecolonies.graves.GraveTestKit.buried(sp().serverLevel(), yard));
            RancherCompanion.LOG.info("[selftest] crafted graves: {} days passed; real grave at {} still there: {}; named graves in the graveyard (burials): {}", days, realGrave, realThere, buried);
        }, () -> look(ours[0], dec, false) && look(ours[1], dec, true) && mc().level.getBlockState(ours[2]).getBlock().getDescriptionId().contains("colony_named_grave")
            && Boolean.FALSE.equals(on(() -> { var l = dev.frosthaven.ranchercompanion.compat.minecolonies.graves.GraveTestKit.listed(colony);
                for (BlockPos p : ours) if (l.contains(p)) return true; return false; })));
        step("cr_graves_after_three_days", 30, () -> { SelfTestMail.gui(false); cam(c.getX() + 5.5, c.getY() + 1.2, c.getZ() + 1.0, 0, 28); }, () -> true);
        quiet("cr_end", 5, () -> SelfTestMail.gui(true));
    }

    /** the named grave's plaque on the client (0.13.3), or an empty list */
    private static java.util.List<String> lines(BlockPos p) {
        return mc().level.getBlockEntity(p) instanceof dev.frosthaven.ranchercompanion.compat.minecolonies.graves.NamedGraveBlockEntity be ? be.lines() : java.util.List.of();
    }

    private static dev.frosthaven.ranchercompanion.client.screen.GraveScreen graveScreen() {
        return mc().screen instanceof dev.frosthaven.ranchercompanion.client.screen.GraveScreen g ? g : null;
    }

    /** the named grave's text (0.13.3): an anvil-named one places with its name; facing the placed one, the hotbar mod's
     *  hint says Edit name; a click opens the window, typed lines are kept on Done; one placed from its west side (facing
     *  west) shows its text on its own plaque */
    private static void plaque(BlockPos c, BlockPos grave) {
        BlockPos named = c.offset(9, 0, 4), east = c.offset(11, 0, 4);
        step("cr_grave_anvil_named", 20, () -> { hotbar(0, "rancher_companion:colony_named_grave[minecraft:custom_name='\"Here lies Old Brindle\"']"); select(0); useOn(named.below(), Direction.UP); },
            () -> lines(named).equals(java.util.List.of("Here lies Old", "Brindle")));
        quiet("cr_grave_turn", 10, () -> cam(east.getX() - 1.5, east.getY(), east.getZ() + 0.5, -90, 45));
        step("cr_grave_east", 20, () -> { hotbar(0, "rancher_companion:colony_named_grave[minecraft:custom_name='\"Wisp\"']"); select(0); useOn(east.below(), Direction.UP); },
            () -> lines(east).equals(java.util.List.of("Wisp")));
        step("cr_grave_hint", 30, () -> {
            hotbar(0, "air"); select(0);
            cam(grave.getX() + 0.5, grave.getY(), grave.getZ() - 1.5, 0, 35);
        }, () -> !net.neoforged.fml.ModList.get().isLoaded("haven_create_ui_ux") || SelfTestFixes.hintRows().contains("Edit name[key.use]"));
        step("cr_grave_window", 20, () -> useOn(grave, Direction.NORTH), () -> graveScreen() != null);
        step("cr_grave_typed", 20, () -> { graveScreen().set(0, "Old Brindle"); graveScreen().set(1, "Rest well"); }, () -> graveScreen() != null);
        step("cr_grave_kept", 20, () -> graveScreen().keep(), () -> graveScreen() == null && lines(grave).equals(java.util.List.of("Old Brindle", "Rest well")));
        step("cr_grave_plaques", 30, () -> { SelfTestMail.gui(false); cam(c.getX() + 7.5, c.getY() + 0.6, c.getZ() + 1.6, -20, 12); }, () -> true);
        step("cr_grave_plaque_east", 30, () -> cam(east.getX() - 1.7, east.getY() + 0.6, east.getZ() + 0.5, -90, 12), () -> true);
        quiet("cr_hud_back3", 5, () -> SelfTestMail.gui(true));
    }
}
