package dev.frosthaven.ranchercompanion.client;

import static dev.frosthaven.ranchercompanion.client.SelfTest.at;
import static dev.frosthaven.ranchercompanion.client.SelfTest.cmd;
import static dev.frosthaven.ranchercompanion.client.SelfTest.hotbar;
import static dev.frosthaven.ranchercompanion.client.SelfTest.mc;
import static dev.frosthaven.ranchercompanion.client.SelfTest.quiet;
import static dev.frosthaven.ranchercompanion.client.SelfTest.select;
import static dev.frosthaven.ranchercompanion.client.SelfTest.step;
import static dev.frosthaven.ranchercompanion.client.SelfTest.stepUntil;
import static dev.frosthaven.ranchercompanion.client.SelfTest.useOn;

import dev.frosthaven.ranchercompanion.block.HatcheryBlockEntity;
import dev.frosthaven.ranchercompanion.block.TroughBlockEntity;
import dev.frosthaven.ranchercompanion.client.screen.HatcheryScreen;
import dev.frosthaven.ranchercompanion.client.screen.TroughScreen;
import dev.frosthaven.ranchercompanion.item.DrekkiData;
import dev.frosthaven.ranchercompanion.ranch.Access;
import dev.frosthaven.ranchercompanion.ranch.Grant;
import dev.frosthaven.ranchercompanion.ranch.GrantEdits;
import dev.frosthaven.ranchercompanion.ranch.Grants;
import dev.frosthaven.ranchercompanion.ranch.Names;
import dev.frosthaven.ranchercompanion.ranch.Roster;
import java.nio.charset.StandardCharsets;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.GlobalPos;

/**
 * Hatchery permissions and trough links in the real game (with -Drancher_companion.selftest.perms=true; spec,
 * Permissions: Parts 1 and 1b): the permissions window empty, then with two players and mixed ticks, a tick clicked in
 * the window reaching the server; a trough placed by hand (its chat line) and its window naming the linked hatchery;
 * troughs tuned at the hatchery, glowing in the inventory. One player only: a granted player's side is the GameTests'.
 */
final class SelfTestPerms {
    private SelfTestPerms() {}

    private static final int HOLD = Integer.getInteger("rancher_companion.selftest.hold", 40);
    /** two players who never joined: offline UUIDs, names kept on the grants */
    private static final UUID ALEX = UUID.nameUUIDFromBytes("OfflinePlayer:Alex".getBytes(StandardCharsets.UTF_8)),
        SAM = UUID.nameUUIDFromBytes("OfflinePlayer:Sam".getBytes(StandardCharsets.UTF_8));
    /** a 16-character name (the longest a player name gets) at No hatchery: the name and every scope label whole */
    static final String LONG = "Shadow_Hunter_99";
    private static final UUID LONG_ID = UUID.nameUUIDFromBytes(("OfflinePlayer:" + LONG).getBytes(StandardCharsets.UTF_8));

    private static HatcheryScreen hs() { return mc().screen instanceof HatcheryScreen s ? s : null; }

    private static void hold(String n) { quiet(n + "_hold", HOLD, () -> {}); }

    /** runs on the server thread with the player and the hatchery as the server sees them */
    private static void server(java.util.function.BiConsumer<net.minecraft.server.level.ServerPlayer, GlobalPos> act, BlockPos hatch) {
        var server = mc().getSingleplayerServer();
        UUID me = mc().player.getUUID();
        if (server != null) server.execute(() -> {
            var p = server.getPlayerList().getPlayer(me);
            if (p != null) act.accept(p, Roster.at(p.level(), hatch));
        });
    }

    /** a value read on the server thread (a server block entity reads null from the render thread) */
    private static <T> T onServer(java.util.function.Function<net.minecraft.server.MinecraftServer, T> read) {
        var s = mc().getSingleplayerServer();
        if (s == null) return null;
        try { return s.submit(() -> read.apply(s)).get(2, java.util.concurrent.TimeUnit.SECONDS); } catch (Exception e) { return null; }
    }

    private static Grant grant(UUID who) {
        UUID me = mc().player.getUUID();
        return onServer(s -> { Grant g = Grants.get(s).of(me, who); return g == null ? null : new Grant(g.who, g.name, g.scope, g.hatchery, g.groups); });
    }

    /** the permission modes (spec, Permission modes per hatchery): with MineColonies loaded the hatchery's spot becomes a
     *  colony's land and Follow colony permissions shows its mapping; with FTB Chunks the player claims the chunk and
     *  Follow chunk permissions shows its own; back to Manual at the end */
    static void modes(BlockPos o, BlockPos hatch) {
        boolean colonies = net.neoforged.fml.ModList.get().isLoaded("minecolonies"), ftb = net.neoforged.fml.ModList.get().isLoaded("ftbchunks");
        step("perms_mode_manual", 10, () -> HatcheryScreen.testMouse = hs().spot("perm_mode"), () -> hs() != null && hs().permissionMode() == 0);
        hold("perms_mode_manual");
        stepUntil("perms_head_adventure", 20, 5, () -> HatcheryScreen.testMouse = hs().spot("perm_head" + Access.Group.ADVENTURE.ordinal()),
            () -> hs() != null && hs().shownTip() != null && hs().shownTip().stream().anyMatch(c -> c.getString().contains("Adventure board")));
        if (!colonies && !ftb) return;
        quiet("perms_mode_land", 40, () -> { HatcheryScreen.testMouse = null; SelfTest.close(); server((p, here) -> {
            if (colonies) dev.frosthaven.ranchercompanion.compat.minecolonies.stable.StableSelfKit.colony(p.serverLevel(), hatch.offset(-6, 0, -6), p);
            if (ftb) dev.frosthaven.ranchercompanion.compat.ftb.FtbTestKit.claim(p, hatch);
        }, hatch); });
        step("perms_mode_reopen", 30, () -> { useOn(hatch, Direction.NORTH); }, () -> hs() != null && hs().sites() != null);
        step("perms_mode_window", 20, () -> hs().press("perms"), () -> hs() != null && hs().permissionsOpen());
        if (colonies) {
            stepUntil("perms_mode_colony", 20, 5, () -> hs().press("perm_mode"), () -> hs() != null && hs().permissionMode() == 1);
            hold("perms_mode_colony");
            tierEdit("perms_tier_colony", hatch, dev.frosthaven.ranchercompanion.ranch.AccessModes.COLONY);
        }
        if (ftb) {
            stepUntil("perms_mode_chunk", 20, 5, () -> hs().press("perm_mode"), () -> hs() != null && hs().permissionMode() == 2);
            hold("perms_mode_chunk");
            tierEdit("perms_tier_chunk", hatch, dev.frosthaven.ranchercompanion.ranch.AccessModes.CHUNK);
        }
        stepUntil("perms_mode_back_manual", 20, 5, () -> hs().press("perm_mode"), () -> hs() != null && hs().permissionMode() == 0);
        quiet("perms_mode_close", 10, SelfTest::close);
    }

    /** the tier editor: a click on the second tier's Take out tick reaches the server's tiers */
    private static void tierEdit(String name, BlockPos hatch, int mode) {
        stepUntil(name, 20, 5, () -> hs().press("perm_tick1_4"), () -> {
            Integer bits = onServer(s -> dev.frosthaven.ranchercompanion.ranch.AccessModes.tiers(
                dev.frosthaven.ranchercompanion.ranch.Hatcheries.get(s).get(GlobalPos.of(mc().level.dimension(), hatch)), mode)[1]);
            return bits != null && (bits & Access.Group.TAKE_OUT.bit) != 0;
        });
        hold(name);
        /* the open tier's Adventure tick: locked (dim), a click changes nothing */
        stepUntil(name + "_open_adventure", 20, 5, () -> { hs().press("perm_tick2_" + Access.Group.ADVENTURE.ordinal()); HatcheryScreen.testMouse = hs().spot("perm_tick2_" + Access.Group.ADVENTURE.ordinal()); }, () -> {
            Integer bits = onServer(s -> dev.frosthaven.ranchercompanion.ranch.AccessModes.tiers(
                dev.frosthaven.ranchercompanion.ranch.Hatcheries.get(s).get(GlobalPos.of(mc().level.dimension(), hatch)), mode)[2]);
            return bits != null && (bits & Access.Group.ADVENTURE.bit) == 0;
        });
        quiet(name + "_pointer_off", 2, () -> HatcheryScreen.testMouse = null);
    }

    private static net.minecraft.network.chat.Component longWas;

    static void steps(BlockPos o, BlockPos hatch) {
        quiet("perms_setup", 30, () -> {
            SelfTest.close();
            cmd("tp @s " + (hatch.getX() - 2.5) + " " + hatch.getY() + " " + (hatch.getZ() + 0.5) + " -90 30");  /* within reach of the hatchery */
            server((p, here) -> {
                if (p.level().getBlockEntity(hatch) instanceof HatcheryBlockEntity be) be.setName(Names.parse("§6Home Stable"));
                Grants g = Grants.get(p.server);
                for (Grant gr : g.given(p.getUUID())) g.groups(p.getUUID(), gr.who, 0);  /* an earlier run's list: emptied, pruned on open */
                g.prune(p.getUUID());
                GrantEdits.sync(p.server, p.getUUID());
            }, hatch);
        });
        /* the window with nobody on it yet */
        step("perms_hatchery", 30, () -> useOn(hatch, Direction.NORTH), () -> hs() != null && hs().sites() != null);
        step("perms_empty", 20, () -> { HatcheryScreen.testMouse = new int[]{2, 2}; hs().press("perms"); },
            () -> hs() != null && hs().permissionsOpen());
        hold("perms_empty");
        /* three players, mixed ticks: Alex at All my hatcheries with Care and Handle, Sam at This hatchery with Care, Manage,
           Breed, a 16-character name at No hatchery with Care */
        quiet("perms_grant", 30, () -> server((p, here) -> {
            Grants g = Grants.get(p.server);
            g.add(p.getUUID(), ALEX, "Alex", here);
            g.scope(p.getUUID(), ALEX, Grant.ALL, here);
            g.groups(p.getUUID(), ALEX, Access.Group.CARE.bit | Access.Group.HANDLE.bit);
            g.add(p.getUUID(), SAM, "Sam", here);
            g.groups(p.getUUID(), SAM, Access.Group.CARE.bit | Access.Group.MANAGE.bit | Access.Group.BREED.bit);
            g.add(p.getUUID(), LONG_ID, LONG, here);
            g.scope(p.getUUID(), LONG_ID, Grant.NONE, here);
            g.groups(p.getUUID(), LONG_ID, Access.Group.CARE.bit);
            GrantEdits.sync(p.server, p.getUUID());
        }, hatch));
        step("perms_three_players", 20, () -> {}, () -> hs() != null && hs().permissionsOpen() && hs().permissionRows() == 3);
        hold("perms_three_players");
        /* a tick clicked in the window: Sam's Handle, sent to the server and back */
        stepUntil("perms_tick_handle", 20, 5, () -> hs().press("perm_tick1_1"), () -> {
            Grant sam = grant(SAM);
            return sam != null && (sam.groups & Access.Group.HANDLE.bit) != 0;
        });
        step("perms_scope_tip", 10, () -> HatcheryScreen.testMouse = hs().spot("perm_scope0"), () -> hs().shownTip() != null);
        hold("perms_scope_tip");
        /* a column's All and None are words, as a row's are: All under Manage ticks Manage for both players */
        step("perms_column_word_tip", 10, () -> HatcheryScreen.testMouse = hs().spot("perm_col_all2"), () -> hs().shownTip() != null);
        hold("perms_column_word_tip");
        stepUntil("perms_column_all_manage", 20, 5, () -> { HatcheryScreen.testMouse = null; hs().press("perm_col_all2"); }, () -> {
            Grant a = grant(ALEX), b = grant(SAM);
            return a != null && b != null && (a.groups & Access.Group.MANAGE.bit) != 0 && (b.groups & Access.Group.MANAGE.bit) != 0;
        });
        hold("perms_column_all_manage");
        modes(o, hatch);
        SelfTestDeals.steps(hatch);
        quiet("perms_close", 10, () -> { HatcheryScreen.testMouse = null; SelfTest.close(); });

        /* a trough placed by hand: its chat line names the hatchery, and so does its window */
        BlockPos spot = hatch.offset(0, 0, 3);
        quiet("trough_clear", 10, () -> { cmd("setblock " + at(spot) + " air"); hotbar(0, "rancher_companion:trough"); select(0);
            cmd("tp @s " + (spot.getX() + 0.5) + " " + spot.getY() + " " + (spot.getZ() + 3.5) + " facing " + (spot.getX() + 0.5) + " " + spot.getY() + " " + (spot.getZ() + 0.5));
            onServer(s -> { for (var d : s.overworld().getEntitiesOfClass(dev.frosthaven.ranchercompanion.entity.DrekkiEntity.class, new net.minecraft.world.phys.AABB(spot).inflate(1.5)))
                d.teleportTo(hatch.getX() + 2.5, hatch.getY(), hatch.getZ() + 1.5); return null; }); });  /* a pen walker on the spot blocks the placing */
        step("trough_placed_linked", 20, () -> useOn(spot.below(), Direction.UP),
            () -> Boolean.TRUE.equals(onServer(s -> s.overworld().getBlockEntity(spot) instanceof TroughBlockEntity be && be.link() != null && be.link().pos().equals(hatch))));
        quiet("trough_hand_empty", 5, () -> { hotbar(0, "air"); select(0); });
        step("trough_window_linked", 20, () -> useOn(spot, Direction.UP),
            () -> mc().screen instanceof TroughScreen ts && ts.getMenu().link != null && ts.getMenu().link.getString().contains("Home Stable"));
        hold("trough_window_linked");
        quiet("trough_window_close", 10, SelfTest::close);
        /* a long hatchery name: cut with an ellipsis inside the strip, the whole name on hover */
        quiet("trough_long_name", 10, () -> onServer(s -> { if (s.overworld().getBlockEntity(hatch) instanceof HatcheryBlockEntity be) {
            longWas = be.name(); be.setName(net.minecraft.network.chat.Component.literal("The Great Northern Drekki Hatchery of the Silver Hills")); } return null; }));
        step("trough_window_long_name", 20, () -> useOn(spot, Direction.UP),
            () -> mc().screen instanceof TroughScreen ts && ts.getMenu().link != null && ts.getMenu().link.getString().contains("Silver Hills"));
        step("trough_window_long_name_hover", 10, () -> TroughScreen.testMouse = ((TroughScreen) mc().screen).linkSpot(), () -> mc().screen instanceof TroughScreen);
        hold("trough_window_long_name_hover");
        quiet("trough_long_name_end", 10, () -> { TroughScreen.testMouse = null; SelfTest.close(); onServer(s -> { if (s.overworld().getBlockEntity(hatch) instanceof HatcheryBlockEntity be) be.setName(longWas); return null; }); });

        /* troughs tuned at the hatchery: they glow, in the hotbar and the inventory */
        quiet("trough_tune_give", 10, () -> { hotbar(1, "rancher_companion:trough 4"); select(1); });
        step("trough_tuned", 20, () -> useOn(hatch, Direction.NORTH), () -> {
            var s = mc().player.getInventory().getItem(1);
            return s.has(DrekkiData.TROUGH_TUNE.get()) && Boolean.TRUE.equals(s.get(net.minecraft.core.component.DataComponents.ENCHANTMENT_GLINT_OVERRIDE));
        });
        quiet("trough_survival", 10, () -> cmd("gamemode survival"));  /* the plain inventory screen (creative opens its own) */
        step("trough_tuned_inventory", 20, () -> {
            mc().setScreen(new net.minecraft.client.gui.screens.inventory.InventoryScreen(mc().player));
            var sc = (net.minecraft.client.gui.screens.inventory.InventoryScreen) mc().screen;
            /* the cursor over hotbar slot 1 (its tooltip names the hatchery) */
            SelfTest.hover(new int[]{sc.getGuiLeft() + 8 + 18 + 8, sc.getGuiTop() + 142 + 8});
        }, () -> mc().screen instanceof net.minecraft.client.gui.screens.inventory.InventoryScreen);
        hold("trough_tuned_inventory");
        quiet("perms_inventory_close", 10, () -> { SelfTest.close(); cmd("gamemode creative"); });
        /* the trough's links scene (its fourth), only with Ponder loaded (-PwithPonder): the nearest rule, the tuning, a tuned link */
        if (net.neoforged.fml.ModList.get().isLoaded("ponder")) {
            step("ponder_trough", 40, () -> dev.frosthaven.ranchercompanion.compat.ponder.DrekkiPonder.open(dev.frosthaven.ranchercompanion.block.DrekkiBlocks.TROUGH.getId()),
                () -> mc().screen != null && mc().screen.getClass().getSimpleName().equals("PonderUI"));
            for (int i = 0; i < 3; i++) quiet("ponder_next" + i, 15, dev.frosthaven.ranchercompanion.compat.ponder.DrekkiPonder::next);
            quiet("ponder_wait_nearest", 150, () -> {});
            step("ponder_links_nearest", 10, () -> {}, () -> mc().screen != null);
            quiet("ponder_wait_tune", 110, () -> {});
            step("ponder_links_tune", 10, () -> {}, () -> mc().screen != null);
            quiet("ponder_wait_tuned", 100, () -> {});
            step("ponder_links_tuned", 10, () -> {}, () -> mc().screen != null);
            quiet("ponder_wait_line", 100, () -> {});
            step("ponder_links_line", 10, () -> {}, () -> mc().screen != null);
            quiet("ponder_close", 10, () -> mc().setScreen(null));
        }
        quiet("perms_end", 10, () -> cmd("setblock " + at(spot) + " air"));
    }
}
