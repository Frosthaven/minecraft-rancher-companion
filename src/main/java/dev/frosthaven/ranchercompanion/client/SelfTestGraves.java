package dev.frosthaven.ranchercompanion.client;

import static dev.frosthaven.ranchercompanion.client.SelfTest.cmd;
import static dev.frosthaven.ranchercompanion.client.SelfTest.mc;
import static dev.frosthaven.ranchercompanion.client.SelfTest.quiet;
import static dev.frosthaven.ranchercompanion.client.SelfTest.step;
import static dev.frosthaven.ranchercompanion.client.SelfTest.stepUntil;

import dev.frosthaven.ranchercompanion.RancherCompanion;
import dev.frosthaven.ranchercompanion.block.TombstoneBlock;
import dev.frosthaven.ranchercompanion.block.TombstoneBlockEntity;
import dev.frosthaven.ranchercompanion.client.screen.TombstoneScreen;
import dev.frosthaven.ranchercompanion.entity.DrekkiEntity;
import dev.frosthaven.ranchercompanion.item.DrekkiItems;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.world.item.ItemStack;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.Heightmap;

/**
 * The graveyards in the real game (-Drancher_companion.selftest.graves=true; spec, Tombstone: graveyards): every graveyard
 * placed by the game's own structure placement (/place structure), the plain ones three times over so the random gear,
 * lotus and candles show; a look at each; an active tombstone's screen (its gear, born and died) and a decorative one's;
 * a pillager leader's tombstone; then, in survival, a dig in a hazardous graveyard wakes its guardian, which fights; slain,
 * it drops its loot and the graveyard wakes no other; in a second hazardous graveyard the guardian leaves when nobody is
 * left to fight, and the next dig wakes it again. Each view holds for the watcher (-Drancher_companion.selftest.hold).
 */
final class SelfTestGraves {
    private SelfTestGraves() {}

    private static final int HOLD = Integer.getInteger("rancher_companion.selftest.hold", 40);
    /** the layouts to show: the Drekki Graveyard's six, then the plain ones twice more (their random gear, lotus, candles) */
    private static final String[] KINDS = {"lone_grave", "lone_grave_hazard", "drekki_plot", "drekki_plot_hazard", "ranchers_rest", "ranchers_rest_hazard",
        "lone_grave", "drekki_plot", "ranchers_rest", "lone_grave", "drekki_plot", "ranchers_rest"};
    /** per graveyard: hazardous (a "_hazard" layout) */
    private static final List<Boolean> HAZARD = new ArrayList<>();
    static { for (String k : KINDS) HAZARD.add(k.endsWith("_hazard")); }

    /** where each graveyard was placed (its chunk's corner); its ground and tombstones are read back from the world */
    private static final List<int[]> AT = new ArrayList<>();
    private static final List<List<BlockPos>> TOMBS = new ArrayList<>();
    private static int groundY;

    /** the layout a start was built from (its piece names its template: Single[Left[rancher_companion:graveyard/<layout>]]) */
    private static String layout(net.minecraft.world.level.levelgen.structure.StructureStart start) {
        for (var piece : start.getPieces())
            if (piece instanceof net.minecraft.world.level.levelgen.structure.PoolElementStructurePiece pe) {
                String t = pe.getElement().toString();
                int i = t.indexOf("graveyard/");
                if (i >= 0) return t.substring(i + 10, t.indexOf(']', i));
            }
        return "";
    }

    /** places a Drekki Graveyard as world generation does, at the first chunk from (cx, cz) eastward where generation picks
     *  this layout: the structure's own start (its pieces, a random turn), built in every chunk it covers and recorded in its
     *  chunks (start and references), as a generated one is (/place structure builds it without recording it, so nothing
     *  could tell its ground belongs to a graveyard). Returns its chunk's corner, or null */
    private static int[] generate(ServerLevel level, String wanted, int cx, int cz) { return generate(level, "drekki_graveyard", wanted, cx, cz); }

    private static int[] generate(ServerLevel level, String id, String wanted, int cx, int cz) {
        var structure = level.registryAccess().registryOrThrow(net.minecraft.core.registries.Registries.STRUCTURE)
            .get(net.minecraft.resources.ResourceLocation.fromNamespaceAndPath(RancherCompanion.ID, id));
        if (structure == null) { RancherCompanion.LOG.warn("[selftest] no {} structure", id); return null; }
        var gen = level.getChunkSource().getGenerator();
        for (int k = 0; k < 400; k++) {
            var cp = new net.minecraft.world.level.ChunkPos(cx + k * 2, cz);
            var start = structure.generate(level.registryAccess(), gen, gen.getBiomeSource(), level.getChunkSource().randomState(), level.getStructureManager(),
                level.getSeed(), cp, 0, level, b -> true);
            if (!start.isValid() || wanted != null && !layout(start).equals(wanted)) continue;
            var bb = start.getBoundingBox();
            var a = new net.minecraft.world.level.ChunkPos(bb.minX() >> 4, bb.minZ() >> 4);
            var b = new net.minecraft.world.level.ChunkPos(bb.maxX() >> 4, bb.maxZ() >> 4);
            net.minecraft.world.level.ChunkPos.rangeClosed(a, b).forEach(c -> start.placeInChunk(level, level.structureManager(), gen, level.getRandom(),
                new net.minecraft.world.level.levelgen.structure.BoundingBox(c.getMinBlockX(), level.getMinBuildHeight(), c.getMinBlockZ(), c.getMaxBlockX(), level.getMaxBuildHeight(), c.getMaxBlockZ()), c));
            level.getChunk(cp.x, cp.z).setStartForStructure(structure, start);
            net.minecraft.world.level.ChunkPos.rangeClosed(a, b).forEach(c -> level.getChunk(c.x, c.z).addReferenceForStructure(structure, cp.toLong()));
            return new int[]{cp.getMinBlockX(), cp.getMinBlockZ()};
        }
        RancherCompanion.LOG.warn("[selftest] generation never picked {}", wanted);
        return null;
    }

    /** a centered caption for the watcher: what this scene shows */
    static void caption(String title, String sub) { Caption.show(title, sub); }

    private static void hold(String n) { quiet(n + "_hold", HOLD, () -> {}); }

    private static ServerLevel server() { var s = mc().getSingleplayerServer(); return s == null ? null : s.overworld(); }

    /** runs on the server's thread and waits for it: the level gives block entities only there */
    private static <T> T on(java.util.function.Supplier<T> f) {
        var s = mc().getSingleplayerServer();
        if (s == null) return null;
        return s.isSameThread() ? f.get() : s.submit(f).join();  /* nested (an on() inside an on()): already there */
    }

    /** the tombstones within a graveyard's reach, read on the server */
    private static List<BlockPos> tombsAt(int[] xz) {
        List<BlockPos> out = new ArrayList<>();
        ServerLevel l = server();
        if (l == null) return out;
        for (BlockPos p : BlockPos.betweenClosed(xz[0] - 14, groundY - 4, xz[1] - 14, xz[0] + 14, groundY + 6, xz[1] + 14))
            if (l.getBlockEntity(p) instanceof TombstoneBlockEntity) out.add(p.immutable());
        return out;
    }

    private static TombstoneBlockEntity be(BlockPos p) { return on(() -> { ServerLevel l = server(); return l != null && l.getBlockEntity(p) instanceof TombstoneBlockEntity b ? b : null; }); }

    /** the middle of a graveyard: its tombstones' */
    private static double[] middle(int i) {
        List<BlockPos> ts = TOMBS.get(i);
        if (ts.isEmpty()) return new double[]{AT.get(i)[0] + 0.5, AT.get(i)[1] + 0.5};
        double x = 0, z = 0;
        for (BlockPos p : ts) { x += p.getX() + 0.5; z += p.getZ() + 0.5; }
        return new double[]{x / ts.size(), z / ts.size()};
    }

    /** the camera south of a graveyard, a little up, looking at it */
    private static void view(int i, int back, int up) {
        double[] m = middle(i);
        cmd("tp @s " + m[0] + " " + (groundY + up) + " " + (m[1] + back) + " facing " + m[0] + " " + groundY + " " + m[1]);
    }

    private static void fly() {
        var p = mc().player;
        if (p != null && p.getAbilities().mayfly) { p.getAbilities().flying = true; p.onUpdateAbilities(); }
    }

    /** where a guardian was last seen: its loot falls where it dies (it may chase a player's drekki off the graveyard) */
    private static net.minecraft.world.phys.Vec3 lastGuardian;

    private static int guardians() {
        var at = mc().player.position();
        return on(() -> {
            ServerLevel l = server();
            if (l == null) return 0;
            var g = l.getEntitiesOfClass(DrekkiEntity.class, new net.minecraft.world.phys.AABB(BlockPos.containing(at)).inflate(64), DrekkiEntity::guardian);
            if (!g.isEmpty()) lastGuardian = g.get(0).position();
            return g.size();
        });
    }

    /** a dig as the player's own (the server player's), so the game's break event runs */
    private static void dig(BlockPos p) {
        var s = mc().getSingleplayerServer();
        RancherCompanion.LOG.info("[selftest] dig {}: {}", p.toShortString(), on(() -> server().getBlockState(p).toString()));
        java.util.UUID me = mc().player.getUUID();
        if (s != null) s.execute(() -> { var sp = s.getPlayerList().getPlayer(me); if (sp != null) sp.gameMode.destroyBlock(p); });
    }

    private static BlockPos shown;

    /** a tombstone's front (its facing, as the graveyard was turned) */
    private static Direction front(BlockPos t) {
        return on(() -> { ServerLevel l = server(); return l != null && l.getBlockState(t).hasProperty(TombstoneBlock.FACING) ? l.getBlockState(t).getValue(TombstoneBlock.FACING) : Direction.SOUTH; });
    }

    /** the player two blocks in front of a tombstone, facing it */
    private static void stand(BlockPos t) {
        BlockPos p = t.relative(front(t), 2);
        cmd("tp @s " + (p.getX() + 0.5) + " " + p.getY() + " " + (p.getZ() + 0.5) + " facing " + (t.getX() + 0.5) + " " + (t.getY() + 0.5) + " " + (t.getZ() + 0.5));
    }

    /** the first placed graveyard of this kind, plain or hazardous, or -1 */
    private static int first(String kind, boolean hazard) {
        for (int i = 0; i < KINDS.length; i++) if (KINDS[i].equals(hazard ? kind + "_hazard" : kind)) return i;
        return -1;
    }

    /** the n-th hazardous graveyard (0, 1), or -1 */
    private static int hazardous(int n) {
        for (int i = 0; i < HAZARD.size(); i++) if (HAZARD.get(i) && n-- == 0) return i;
        return -1;
    }

    /** a soul soil block of a graveyard (under its first tombstone's front) */
    private static BlockPos soil(int i) { return soil(i, 0); }

    /** the soul soil in front of graveyard i's stone k */
    private static BlockPos soil(int i, int k) {
        BlockPos t = TOMBS.get(i).get(Math.min(k, TOMBS.get(i).size() - 1));
        Direction front = on(() -> { ServerLevel l = server(); return l != null && l.getBlockState(t).hasProperty(TombstoneBlock.FACING) ? l.getBlockState(t).getValue(TombstoneBlock.FACING) : Direction.SOUTH; });
        return t.relative(front).below();  /* a turned graveyard's stones face its own way */
    }

    static void steps(BlockPos o) {
        /* fresh ground each run: the test world keeps the graveyards of earlier runs */
        int run = (int) (System.currentTimeMillis() / 1000 % 997);
        int cx0 = (o.getX() + 400) >> 4, cz0 = ((o.getZ() + 400) >> 4) + 64 + run * 48;
        quiet("graves_tp", 60, () -> { SelfTest.close(); cmd("gamemode creative"); cmd("time set 6000"); cmd("difficulty easy");  /* the test world is Peaceful: no pillager could stand there */ cmd("tp @s " + (cx0 * 16) + " 0 " + (cz0 * 16)); });
        quiet("graves_place", 80, () -> {
            on(() -> {  /* each layout on its own row, two chunks apart */
                AT.clear();
                for (int i = 0; i < KINDS.length; i++) { int[] at = generate(server(), KINDS[i], cx0, cz0 + i * 3); AT.add(at != null ? at : new int[]{cx0 * 16, (cz0 + i * 3) * 16}); }
                return true;
            });
            cmd("kill @e[type=item]");
        });
        quiet("graves_read", 60, () -> on(() -> { read(); return true; }));
        quiet("graves_read_done", 5, () -> {});
        graveSteps(o);
    }

    private static void read() {
        {
            ServerLevel l = server();
            if (l != null) groundY = l.getHeight(Heightmap.Types.WORLD_SURFACE, AT.get(0)[0] + 2, AT.get(0)[1] + 1) - 1;
            /* every tombstone in the field, each given to the nearest graveyard asked for */
            for (int i = 0; i < AT.size(); i++) TOMBS.add(new ArrayList<>());
            if (l != null) {
                int minX = AT.stream().mapToInt(x -> x[0]).min().orElse(0) - 20, maxX = AT.stream().mapToInt(x -> x[0]).max().orElse(0) + 36;
                int minZ = AT.stream().mapToInt(x -> x[1]).min().orElse(0) - 20, maxZ = AT.stream().mapToInt(x -> x[1]).max().orElse(0) + 36;
                for (BlockPos p : BlockPos.betweenClosed(minX, l.getMinBuildHeight(), minZ, maxX, Math.max(groundY + 8, l.getSeaLevel() + 40), maxZ)) {
                    if (!(l.getBlockEntity(p) instanceof TombstoneBlockEntity)) continue;
                    int best = 0;
                    for (int i = 1; i < AT.size(); i++)
                        if (Math.hypot(p.getX() - AT.get(i)[0], p.getZ() - AT.get(i)[1]) < Math.hypot(p.getX() - AT.get(best)[0], p.getZ() - AT.get(best)[1])) best = i;
                    if (Math.hypot(p.getX() - AT.get(best)[0] - 8, p.getZ() - AT.get(best)[1] - 8) <= 20) TOMBS.get(best).add(p.immutable());  /* its own graveyard's, not an older run's */
                }
            }
            /* the ground from a placed stone (it stands one above it): the heightmap of a chunk not ready yet reads the world's floor */
            for (List<BlockPos> ts : TOMBS) if (!ts.isEmpty()) { groundY = ts.get(0).getY() - 1; break; }
            RancherCompanion.LOG.info("[selftest] graves ground y {}", groundY);
            for (int i = 0; i < KINDS.length; i++) {
                boolean pumpkin = false;
                for (BlockPos p : TOMBS.get(i).isEmpty() ? List.<BlockPos>of() : BlockPos.betweenClosed(TOMBS.get(i).get(0).offset(-8, -1, -8), TOMBS.get(i).get(0).offset(8, 2, 8)))
                    if (l != null && l.getBlockState(p).is(Blocks.PUMPKIN)) pumpkin = true;
                if (pumpkin != HAZARD.get(i)) RancherCompanion.LOG.warn("[selftest] {}: pumpkin {} but hazardous {}", KINDS[i], pumpkin, HAZARD.get(i));
                RancherCompanion.LOG.info("[selftest] graveyard {}{} at {} {}: tombstones {}", KINDS[i], pumpkin ? " (hazardous)" : "", AT.get(i)[0], AT.get(i)[1], TOMBS.get(i));
            }
            if (l != null && !TOMBS.get(0).isEmpty()) {  /* how it sits: its floor (under a tombstone) against the grass beside it */
                BlockPos t = TOMBS.get(0).get(0);
                RancherCompanion.LOG.info("[selftest] lone grave floor y {}, grass beside it y {}, surface heightmap {}", t.getY() - 1,
                    l.getHeight(Heightmap.Types.WORLD_SURFACE, t.getX() + 12, t.getZ() + 12) - 1, l.getHeight(Heightmap.Types.WORLD_SURFACE, t.getX(), t.getZ()));
            }
        }
    }

    private static void graveSteps(BlockPos o) {
        /* a visit to each: a tombstone fills itself on its first tick, and only ground near a player ticks */
        for (int i = 0; i < KINDS.length; i++) {
            int k = i;
            quiet("graves_visit_" + k, 30, () -> { double[] m = middle(k); cmd("tp @s " + m[0] + " " + (groundY + 8) + " " + m[1]); fly(); });
        }
        quiet("cap_graves_placed", 1, () -> Caption.show("Drekki Graveyards", "World structures in forests, plains, taiga, savanna, meadows, swamps, cherry groves and snowy plains. Six layouts."));
        stepUntil("graves_placed", 10, 3, () -> {}, () -> {
            for (int i = 0; i < KINDS.length; i++) {
                boolean hazard = HAZARD.get(i);
                int want = hazard ? 4 : KINDS[i].startsWith("ranchers") ? 3 : 2, drekki = 0;
                for (BlockPos p : TOMBS.get(i)) { TombstoneBlockEntity b = be(p); if (b != null && b.hasRecord()) drekki++; }
                RancherCompanion.LOG.info("[selftest] {}: {} stones, {} with a drekki", KINDS[i], TOMBS.get(i).size(), drekki);
                if (TOMBS.get(i).size() != want || (hazard ? drekki < 3 || drekki > 4 : drekki < 1 || drekki > 2)) return false;
            }
            return true;
        });
        /* every tombstone filled itself on its first tick: named and dated exactly when a drekki is inside (the counts are checked with the placing) */
        step("graves_filled", 10, () -> {}, () -> {
            for (List<BlockPos> ts : TOMBS) {
                boolean active = false;
                for (BlockPos p : ts) { TombstoneBlockEntity b = be(p); if (b == null || b.name().isEmpty() == b.hasRecord() || b.born().isEmpty() == b.hasRecord()) return false; active |= b.hasRecord(); }
                if (!active) return false;
            }
            return true;
        });
        /* Drekki Footprints in the hazardous graveyards only (Shane, 2026-11-28) */
        step("graves_footprints_only_hazard", 5, () -> {}, () -> on(() -> {
            for (int i = 0; i < TOMBS.size(); i++) if ((prints(TOMBS.get(i).get(0), 8) > 0) != HAZARD.get(i)) return false;
            return true;
        }));
        /* one loot chest at every graveyard (a Lootr chest when Lootr is loaded) */
        step("graves_loot_chests", 5, () -> {}, () -> on(() -> {
            for (List<BlockPos> ts : TOMBS) { BlockPos t = ts.get(0); if (lootChests(t.getX() - 8, t.getY() - 2, t.getZ() - 8, t.getX() + 8, t.getY() + 2, t.getZ() + 8) != 1) return false; }
            return true;
        }));
        step("graves_pumpkin_only_hazard", 5, () -> {}, () -> on(() -> {
            ServerLevel l = server();
            for (int i = 0; i < KINDS.length; i++) {
                if (TOMBS.get(i).isEmpty()) return false;
                int n = 0;
                for (BlockPos p : BlockPos.betweenClosed(TOMBS.get(i).get(0).offset(-8, -1, -8), TOMBS.get(i).get(0).offset(8, 2, 8))) if (l.getBlockState(p).is(Blocks.PUMPKIN)) n++;
                if (n != (HAZARD.get(i) ? 1 : 0)) return false;
            }
            return true;
        }));
        /* a look at each graveyard: the plain and hazardous kinds side by side, then the extra plain ones */
        for (String kind : new String[]{"lone_grave", "drekki_plot", "ranchers_rest"})
            for (boolean hz : new boolean[]{false, true}) {
                int back = kind.startsWith("lone") ? 7 : 10, up = kind.startsWith("lone") ? 4 : 6;
                String n = kind + (hz ? "_hazard" : "");
                String shown = (kind.equals("lone_grave") ? "Lone Grave" : kind.equals("drekki_plot") ? "Drekki Plot" : "Old Rancher's Rest") + (hz ? " (hazardous)" : "");
                quiet("graves_view_" + n, 15, () -> {
                    Caption.show(shown, hz ? "3-4 drekki tombs, a single pumpkin and a drekki's footprints: the hints that a guardian sleeps here." : "1-2 drekki tombs; candles lit or unlit as found.");
                    int k = first(kind, hz); if (k >= 0) { view(k, back, up); fly(); } });
                step("graves_" + n, 5, () -> {}, () -> first(kind, hz) >= 0);
                hold("graves_" + n);
            }
        /* an active tombstone's screen with the most gear, and a decorative one's */
        quiet("graves_find_active", 5, () -> {});
        quiet("graves_to_active", 10, () -> {
            BlockPos best = null; int most = -1;
            for (List<BlockPos> ts : TOMBS) for (BlockPos p : ts) { TombstoneBlockEntity b = be(p); if (b != null && b.hasRecord()) { int n = 0; for (int s2 = 0; s2 < 4; s2++) if (!b.items().getItem(s2).isEmpty()) n++; if (n > most) { most = n; best = p; } } }
            shown = best;
            if (best != null) stand(best);
        });
        quiet("cap_graves_active_screen", 1, () -> Caption.show("A drekki's tombstone", "Its name and dates show a drekki is inside: one of 1000 pet names, a wild drekki, sometimes dyed gear and a lotus."));
        step("graves_active_screen", 25, () -> { if (shown != null) SelfTest.useOn(shown, front(shown)); }, () -> mc().screen instanceof TombstoneScreen);
        hold("graves_active_screen");
        /* its "i": who rests here, as the hatchery's info shows a drekki, but the traits only counted and an unknown coat a "?" */
        quiet("cap_graves_active_info", 1, () -> Caption.show("Who rests here", "Click a stone's dates: its drekki as it was in life, its eyes, and how many traits it holds (not which). A coat you never had shows ?."));
        step("graves_dates_hint", 10, () -> { if (mc().screen instanceof TombstoneScreen s) TombstoneScreen.testMouse = s.infoSpot(); },
            () -> mc().screen instanceof TombstoneScreen s && s.shownTip() != null && s.shownTip().get(0).getString().equals("Click to view details"));  /* its dates are the button */
        hold("graves_dates_hint");
        step("graves_active_info", 15, () -> { if (mc().screen instanceof TombstoneScreen s) { int[] at = s.infoSpot(); TombstoneScreen.testMouse = at; s.mouseClicked(at[0], at[1], 0); TombstoneScreen.testMouse = new int[]{2, 2}; } },
            () -> mc().screen instanceof TombstoneScreen s && s.infoOpen());
        hold("graves_active_info");
        /* the popup's view drop-down (read only), its Stats view: the shared coat line with rare blood's star, the four rows */
        step("tombstone_details_dropdown", 10, () -> { if (mc().screen instanceof TombstoneScreen s) { int[] b = s.infoViewButton(); TombstoneScreen.testMouse = b; s.mouseClicked(b[0], b[1], 0); } },
            () -> mc().screen instanceof TombstoneScreen s && s.infoViewButton() != null);
        step("tombstone_details_stats", 10, () -> { if (mc().screen instanceof TombstoneScreen s) { s.keyPressed(org.lwjgl.glfw.GLFW.GLFW_KEY_ESCAPE, 0, 0); s.infoView("stats"); TombstoneScreen.testMouse = new int[]{2, 2}; } },
            () -> mc().screen instanceof TombstoneScreen s && s.infoOpen() && s.infoPart("stat_power") != null);
        step("tombstone_details_stats_hover", 10, () -> { if (mc().screen instanceof TombstoneScreen s) TombstoneScreen.testMouse = s.infoPart("stat_power"); },
            () -> mc().screen instanceof TombstoneScreen s && s.shownTip() != null && s.shownTip().get(0).getString().startsWith("Power: "));
        step("tombstone_details_coat_hover", 15, () -> { if (mc().screen instanceof TombstoneScreen s) { int[] c = s.infoPart("coat"); TombstoneScreen.testMouse = new int[]{c[0] + 20, c[1]}; } },
            () -> mc().screen instanceof TombstoneScreen s && s.shownTip() != null && s.shownTip().stream().anyMatch(c -> c.getString().startsWith("Higher purity")));
        step("tombstone_model_follow_left", 10, () -> { if (mc().screen instanceof TombstoneScreen s) TombstoneScreen.testMouse = new int[]{s.getGuiLeft() - 60, s.getGuiTop() + 40}; }, () -> mc().screen instanceof TombstoneScreen);
        step("tombstone_model_follow_right", 10, () -> { if (mc().screen instanceof TombstoneScreen s) TombstoneScreen.testMouse = new int[]{s.getGuiLeft() + 260, s.getGuiTop() + 40}; }, () -> mc().screen instanceof TombstoneScreen);
        step("tombstone_details_details", 10, () -> { if (mc().screen instanceof TombstoneScreen s) { s.infoView("details"); TombstoneScreen.testMouse = new int[]{2, 2}; } },
            () -> mc().screen instanceof TombstoneScreen s && s.infoPart("coat") != null);
        quiet("graves_active_info_close", 5, () -> { TombstoneScreen.testMouse = null; if (mc().screen instanceof TombstoneScreen s) s.keyPressed(org.lwjgl.glfw.GLFW.GLFW_KEY_ESCAPE, 0, 0); });
        quiet("graves_active_close", 5, SelfTest::close);
        quiet("graves_to_decor", 10, () -> {
            shown = null;
            for (List<BlockPos> ts : TOMBS) for (BlockPos p : ts) { TombstoneBlockEntity b = be(p); if (shown == null && b != null && !b.hasRecord()) shown = p; }
            if (shown != null) stand(shown);
        });
        quiet("cap_graves_decor_screen", 1, () -> Caption.show("A blank stone", "No name, no dates: no drekki inside. It takes a message of the player's own, color codes too (Unlocked Typing's buttons). Cracked or whole at random."));
        step("graves_decor_screen", 25, () -> { if (shown != null) SelfTest.useOn(shown, front(shown)); }, () -> mc().screen instanceof TombstoneScreen s && s.takesMessage()
            && (s.formatButtonsShown() || !net.neoforged.fml.ModList.get().isLoaded("unlocked_typing")));  /* its code buttons, with Unlocked Typing */
        hold("graves_decor_screen");
        quiet("graves_decor_close", 5, SelfTest::close);
        /* a pillager leader's tombstone: its loot rolled as a kill by the player, until one drops (a fifth of the time) */
        quiet("graves_leader", 20, () -> {
            int[] xz = AT.get(AT.size() - 1);
            cmd("execute at @s run summon minecraft:pillager ~3 ~ ~ {PatrolLeader:1b,NoAI:1b,PersistenceRequired:1b}");  /* by the player: loaded */
            cmd("clear @s");
        });
        quiet("graves_leader_loot", 20, () -> { for (int i = 0; i < 25; i++) cmd("loot give @s kill @e[type=minecraft:pillager,limit=1,sort=nearest]"); });
        quiet("cap_graves_leader_tombstone", 1, () -> Caption.show("Pillager leaders", "A patrol or raid leader killed by a player drops a found tombstone about 20% of the time."));
        step("graves_leader_tombstone", 20, () -> { cmd("kill @e[type=minecraft:pillager]"); mc().setScreen(new net.minecraft.client.gui.screens.inventory.InventoryScreen(mc().player)); },
            () -> mc().player.getInventory().items.stream().anyMatch(s -> s.is(DrekkiItems.TOMBSTONE.get())));
        quiet("graves_leader_hover", 10, () -> {
            if (mc().screen instanceof net.minecraft.client.gui.screens.inventory.AbstractContainerScreen<?> sc) {
                var menu = sc.getMenu();
                for (int s = 0; s < menu.slots.size(); s++) if (menu.slots.get(s).getItem().is(DrekkiItems.TOMBSTONE.get())) {
                    var slot = menu.slots.get(s);
                    SelfTest.hover(new int[]{sc.getGuiLeft() + slot.x + 8, sc.getGuiTop() + slot.y + 8});
                    break;
                }
            }
        });
        step("graves_leader_tooltip", 5, () -> {}, () -> true);
        hold("graves_leader_tooltip");
        quiet("graves_leader_close", 5, () -> { SelfTest.close(); cmd("clear @s"); });

        /* the hazardous lone grave: a dig wakes its guardian, which fights the player (kept alive for the watcher) */
        quiet("graves_survival", 20, () -> {
            double[] m = middle(hazardous(0));
            cmd("tp @s " + m[0] + " " + (groundY + 1) + " " + (m[1] + 5) + " facing " + m[0] + " " + groundY + " " + m[1]);
            cmd("gamemode survival");
            cmd("effect give @s minecraft:resistance 120 4 true");
            cmd("effect give @s minecraft:regeneration 120 4 true");
        });
        quiet("cap_graves_first_dig_stirs", 1, () -> Caption.show("Hazardous graveyard", "Its only hint is one pumpkin. The first dig of its soul soil or a stone: Something is stirring... in nearby players' chat. The second wakes the Graveyard Guardian."));
        /* the first dig only stirs it (a warning in chat), the second wakes it (Shane, 2026-11-28) */
        step("graves_first_dig_stirs", 30, () -> dig(soil(hazardous(0))), () -> guardians() == 0);
        hold("graves_first_dig_stirs");
        stepUntil("graves_dig_wakes_guardian", 20, 5, () -> dig(soil(hazardous(0), 1)), () -> guardians() == 1);
        hold("graves_guardian");
        quiet("cap_graves_guardian_fights", 1, () -> Caption.show("Graveyard Guardian", "A hostile Mature Bakeneko with a random diet: it bites or throws fireballs."));
        step("graves_guardian_fights", 60, () -> {}, () -> {
            var box = mc().player.getBoundingBox().inflate(64);
            var me = mc().player.getUUID();
            return on(() -> {
                var g = server().getEntitiesOfClass(DrekkiEntity.class, box, DrekkiEntity::guardian);
                return !g.isEmpty() && g.get(0).getTarget() != null && g.get(0).getTarget().getUUID().equals(me);
            });
        });
        hold("graves_guardian_fights");
        /* slain: its loot (tonics or potions, lotus blossoms and seeds, maybe higher barding), and no other wakes there */
        quiet("cap_graves_guardian_slain", 1, () -> Caption.show("Slain", "Drops drekki tonics or potions, 2-3 lotus blossoms and seeds, sometimes dyed iron to netherite barding."));
        step("graves_guardian_slain", 40, () -> { guardians(); cmd("damage @e[type=" + RancherCompanion.ID + ":graveyard_guardian,limit=1,sort=nearest] 1000 minecraft:player_attack by @s"); },
            () -> guardians() == 0);
        quiet("graves_loot_look", 10, () -> {
            var m = lastGuardian != null ? lastGuardian : net.minecraft.world.phys.Vec3.atCenterOf(soil(hazardous(0)));
            cmd("tp @s " + m.x + " " + (m.y + 3) + " " + (m.z + 6) + " facing " + m.x + " " + m.y + " " + m.z);
        });
        step("graves_guardian_loot", 10, () -> {}, () -> on(() -> {
            ServerLevel l = server();
            var items = l.getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class, new net.minecraft.world.phys.AABB(lastGuardian != null ? BlockPos.containing(lastGuardian) : soil(hazardous(0))).inflate(10));
            RancherCompanion.LOG.info("[selftest] guardian loot: {}", items.stream().map(i -> i.getItem().getCount() + " " + i.getItem().getHoverName().getString()).toList());
            var sp = l.getServer().getPlayerList().getPlayer(mc().player.getUUID());  /* it died beside the player, who may have picked some up */
            java.util.function.Predicate<net.minecraft.world.item.Item> got = it -> items.stream().anyMatch(i -> i.getItem().is(it)) || sp != null && sp.getInventory().contains(new net.minecraft.world.item.ItemStack(it));
            return got.test(DrekkiItems.LOTUS_BLOSSOM.get()) && got.test(DrekkiItems.LOTUS_SEEDS.get());
        }));
        hold("graves_guardian_loot");
        quiet("cap_graves_slain_wakes_no_other", 1, () -> Caption.show("Laid to rest", "A defeated graveyard never wakes another guardian."));
        stepUntil("graves_slain_wakes_no_other", 40, 2, () -> dig(TOMBS.get(hazardous(0)).get(0)), () -> guardians() == 0 && be(TOMBS.get(hazardous(0)).get(0)) == null);

        /* the hazardous plot: the guardian leaves with nobody to fight (the player turns creative), the next dig wakes it again */
        quiet("graves_second", 20, () -> {
            cmd("kill @e[type=item]");
            double[] m = middle(hazardous(1));
            cmd("tp @s " + m[0] + " " + (groundY + 1) + " " + (m[1] + 6) + " facing " + m[0] + " " + groundY + " " + m[1]);
        });
        /* reviving a drekki and taking a stone's gear never stir the guardian: only digging does (Shane, 2026-11-28) */
        quiet("cap_graves_revive_quiet", 1, () -> Caption.show("Reviving here is safe", "Claiming a stone, reviving its drekki and taking its gear never stir the guardian. Only digging does."));
        quiet("graves_revive_prep", 20, () -> on(() -> {
            revived = null;
            var sp = server().getServer().getPlayerList().getPlayer(mc().player.getUUID());
            List<BlockPos> ts = TOMBS.get(hazardous(1));
            for (int k = ts.size() - 1; k > 0 && revived == null; k--) if (be(ts.get(k)) instanceof TombstoneBlockEntity b && b.hasRecord()) revived = ts.get(k);
            if (revived == null || sp == null) return false;
            TombstoneBlockEntity b = be(revived);
            if (b.items().getItem(1).isEmpty()) b.items().setItem(1, new net.minecraft.world.item.ItemStack(DrekkiItems.BARDING.values().iterator().next().get()));
            b.items().setItem(3, new net.minecraft.world.item.ItemStack(DrekkiItems.LOTUS_BLOSSOM.get()));
            b.claim(sp);
            b.light();
            b.setReviveStart(dev.frosthaven.ranchercompanion.ranch.Roster.now(server().getServer()) - dev.frosthaven.ranchercompanion.ranch.Rebirth.DAY);
            b.candle();
            return true;
        }));
        quiet("graves_revive_look", 10, () -> { if (revived != null) stand(revived); });
        step("graves_revived_quietly", 40, () -> on(() -> {
            var sp = server().getServer().getPlayerList().getPlayer(mc().player.getUUID());
            if (revived != null && sp != null && be(revived) instanceof TombstoneBlockEntity b) dev.frosthaven.ranchercompanion.ranch.Rebirth.reclaim(sp, revived, b);
            return true;
        }), () -> revived != null && be(revived) instanceof TombstoneBlockEntity b && !b.hasRecord() && guardians() == 0);
        hold("graves_revived_quietly");
        /* the gear out by shift-clicks, one a try (stepUntil runs its action once and then only its check: the clicks are in the check) */
        stepUntil("graves_gear_taken_quietly", 15, 10, () -> { if (revived != null) SelfTest.useOn(revived, front(revived)); }, () -> {
            if (!(mc().screen instanceof TombstoneScreen) || revived == null) return false;
            boolean empty = on(() -> be(revived) instanceof TombstoneBlockEntity b && b.items().isEmpty());
            if (empty) return guardians() == 0;
            var menu = mc().player.containerMenu;
            for (int i = 0; i < 4; i++) if (menu.getSlot(i).hasItem()) {
                mc().gameMode.handleInventoryMouseClick(menu.containerId, i, 0, net.minecraft.world.inventory.ClickType.QUICK_MOVE, mc().player);
                break;
            }
            return false;
        });
        hold("graves_gear_taken_quietly");
        quiet("graves_revived_home", 10, () -> on(() -> {  /* a revived drekki that came along would fight the guardian: home with it */
            var sp = server().getServer().getPlayerList().getPlayer(mc().player.getUUID());
            var out = sp == null ? null : dev.frosthaven.ranchercompanion.ranch.Ranch.roster(server().getServer()).out(sp.getUUID());
            if (out != null && dev.frosthaven.ranchercompanion.ranch.Ranch.liveOf(out.id) instanceof DrekkiEntity d) dev.frosthaven.ranchercompanion.ranch.Checkout.returnHome(sp, d);
            return true;
        }));
        quiet("graves_revive_close", 10, () -> { SelfTest.close(); double[] m = middle(hazardous(1)); cmd("tp @s " + m[0] + " " + (groundY + 1) + " " + (m[1] + 6) + " facing " + m[0] + " " + groundY + " " + m[1]); });
        quiet("cap_graves_second_wakes", 1, () -> Caption.show("Second hazardous graveyard", "A dig stirs it, the next wakes it..."));
        step("graves_second_stirs", 20, () -> dig(soil(hazardous(1))), () -> guardians() == 0);
        stepUntil("graves_second_wakes", 20, 5, () -> dig(soil(hazardous(1), 1)), () -> guardians() == 1);
        quiet("graves_walk_away", 5, () -> cmd("gamemode creative"));
        quiet("cap_graves_guardian_leaves", 1, () -> Caption.show("Nobody to fight", "...and leaves after 10 s with no player to fight. It is never saved with the chunk."));
        stepUntil("graves_guardian_leaves", 100, 10, () -> {}, () -> guardians() == 0);
        hold("graves_guardian_left");
        quiet("graves_back", 10, () -> cmd("gamemode survival"));
        quiet("cap_graves_dig_wakes_it_again", 1, () -> Caption.show("It returns", "Dig again: it stirs, and the dig after wakes it again."));
        step("graves_stirs_again", 20, () -> dig(soil(hazardous(1), 2)), () -> guardians() == 0);
        stepUntil("graves_dig_wakes_it_again", 20, 5, () -> dig(TOMBS.get(hazardous(1)).get(0)), () -> guardians() == 1);
        hold("graves_woken_again");
        quiet("graves_end", 20, () -> {
            cmd("difficulty peaceful");
            cmd("kill @e[type=" + RancherCompanion.ID + ":graveyard_guardian]");
            cmd("gamemode creative");
            cmd("effect clear @s");
        });
        stables(o);
    }

    // ---- the abandoned drekki stable: its strays, tamed by their diet ----

    /** Drekki Footprints within r blocks across (2 up and down) of a spot (server thread) */
    private static int prints(BlockPos at, int r) {
        int n = 0;
        for (BlockPos q : BlockPos.betweenClosed(at.offset(-r, -2, -r), at.offset(r, 2, r)))
            if (server().getBlockState(q).is(dev.frosthaven.ranchercompanion.block.DrekkiBlocks.FOOTPRINT.get())) n++;
        return n;
    }

    /** the site's loot chest within r blocks: a chest with a loot table, or Lootr's own chest when Lootr is loaded (it
     *  turns a structure's loot chest into its own as the structure generates); 0 or 1 (server thread) */
    private static int lootChests(int x0, int y0, int z0, int x1, int y1, int z1) {
        int n = 0;
        for (BlockPos q : BlockPos.betweenClosed(x0, y0, z0, x1, y1, z1)) {
            var st = server().getBlockState(q);
            String id = net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(st.getBlock()).toString();
            boolean lootr = id.startsWith("lootr:") && id.contains("chest");
            boolean table = st.is(net.minecraft.world.level.block.Blocks.CHEST) && server().getBlockEntity(q) instanceof net.minecraft.world.level.block.entity.RandomizableContainerBlockEntity c && c.getLootTable() != null;
            if (lootr || table) { n++; RancherCompanion.LOG.info("[selftest] loot chest at {}: {}", q.toShortString(), id); }
        }
        return n;
    }

    private static BlockPos revived;
    private static int[] stableAt;
    private static java.util.UUID stray;

    private static List<DrekkiEntity> strays() {
        if (stableAt == null) return List.of();
        var box = new net.minecraft.world.phys.AABB(stableAt[0] - 24, groundY - 8, stableAt[1] - 24, stableAt[0] + 40, groundY + 12, stableAt[1] + 40);
        return on(() -> server().getEntitiesOfClass(DrekkiEntity.class, box, x -> x.wildHome() != null));
    }

    /** a food this drekki eats now (its diet's, or any while its diet is open): the first item any diet list holds that it eats */
    private static net.minecraft.world.item.ItemStack foodFor(DrekkiEntity d) {
        for (var it : net.minecraft.core.registries.BuiltInRegistries.ITEM) {
            var st = new net.minecraft.world.item.ItemStack(it);
            if (dev.frosthaven.ranchercompanion.FoodDiets.of(st) != null && dev.frosthaven.ranchercompanion.life.Vitals.eats(d, st)) return st;
        }
        return net.minecraft.world.item.ItemStack.EMPTY;
    }

    /** the hotbar mod's contextual hint labels now (KeyRules.prompts, by reflection: package-private) */
    private static List<String> hintRows() {
        try {
            Class<?> k = Class.forName("dev.frosthaven.havencreateuiux.hud.KeyRules");
            var m = k.getDeclaredMethod("prompts", net.minecraft.client.Minecraft.class, net.minecraft.client.player.LocalPlayer.class);
            m.setAccessible(true);
            List<String> out = new java.util.ArrayList<>();
            for (Object r : (List<?>) m.invoke(null, mc(), mc().player)) {
                var label = r.getClass().getDeclaredMethod("label");
                label.setAccessible(true);
                out.add((String) label.invoke(r));
            }
            RancherCompanion.LOG.info("[selftest] hint rows: {}", out);
            return out;
        } catch (ReflectiveOperationException e) { RancherCompanion.LOG.warn("[selftest] hint rows: {}", e.toString()); return List.of(); }
    }

    private static void stables(BlockPos o) {
        int run = (int) (System.currentTimeMillis() / 1000 % 997);
        int cx = ((o.getX() + 400) >> 4) + 40, cz = ((o.getZ() + 400) >> 4) + 64 + run * 48;
        quiet("stable_place", 40, () -> on(() -> { stableAt = generate(server(), "abandoned_drekki_stable", null, cx, cz); return true; }));
        quiet("stable_visit", 60, () -> { if (stableAt != null) { cmd("tp @s " + (stableAt[0] + 5.5) + " " + (groundY + 6) + " " + (stableAt[1] - 6.5) + " facing " + (stableAt[0] + 5.5) + " " + groundY + " " + (stableAt[1] + 4.5)); fly(); } });
        quiet("cap_stable_strays", 1, () -> Caption.show("Abandoned Drekki Stable", "Half of the drekki sites. One stray drekki, two a fifth of the time, wandering its old stable."));
        stepUntil("stable_strays", 20, 4, () -> {}, () -> {
            var w = strays();
            RancherCompanion.LOG.info("[selftest] stable at {}: strays {}", stableAt == null ? "none" : stableAt[0] + " " + stableAt[1],
                w.stream().map(x -> x.getName().getString() + " stage " + x.stage() + " line " + x.line()).toList());
            if (stableAt == null || on(() -> {  /* its trail of prints, anywhere it was turned to */
                int n = 0;
                for (BlockPos q : BlockPos.betweenClosed(stableAt[0] - 8, groundY - 4, stableAt[1] - 8, stableAt[0] + 24, groundY + 8, stableAt[1] + 24))
                    if (server().getBlockState(q).is(dev.frosthaven.ranchercompanion.block.DrekkiBlocks.FOOTPRINT.get())) n++;
                RancherCompanion.LOG.info("[selftest] stable prints: {}", n);
                return n;
            }) < 5) return false;
            return (w.size() == 1 || w.size() == 2) && w.stream().noneMatch(DrekkiEntity::owned) && w.stream().allMatch(x -> x.line() < dev.frosthaven.ranchercompanion.look.Lineage.BLOODLINES);
        });
        hold("stable_strays");
        step("stable_loot_chest", 5, () -> {}, () -> stableAt != null && on(() -> lootChests(stableAt[0] - 8, groundY - 4, stableAt[1] - 8, stableAt[0] + 24, groundY + 8, stableAt[1] + 24)) == 1);
        quiet("stable_wander", 100, () -> {});
        /* this game's copy of a wandering stray moves its legs (2026-11-29: strays slid about in their idle pose) */
        stepUntil("stable_stray_walks", 5, 30, () -> {}, () -> strays().stream().anyMatch(x -> {
            var c = mc().level.getEntity(x.getId());
            return c instanceof DrekkiEntity cd && (cd.anim() == dev.frosthaven.ranchercompanion.look.Anim.WALK || cd.anim() == dev.frosthaven.ranchercompanion.look.Anim.RUN);
        }));
        step("stable_strays_wander", 5, () -> {}, () -> strays().stream().allMatch(x -> x.blockPosition().distManhattan(x.wildHome()) <= 2 * DrekkiEntity.WILD_REACH));
        /* fed its diet, a stray becomes the player's: staying at its stable, with no hatchery */
        quiet("cap_stable_feed_prep", 1, () -> Caption.show("Taming", "Food of its diet in hand: the key hint says Tame."));
        quiet("stable_feed_prep", 20, () -> {
            var w = strays();
            RancherCompanion.LOG.info("[selftest] feed: strays {}", w.stream().map(x -> x.getName().getString() + " at " + x.blockPosition().toShortString() + " stage " + x.stage() + " diet " + x.diet() + " alive " + x.isAlive()).toList());
            if (w.isEmpty()) return;
            DrekkiEntity d = w.get(0);
            stray = d.getUUID();
            on(() -> { d.setNoAi(true); return true; });  /* held still for the hint's look (it wanders otherwise) */
            var food = foodFor(d);
            cmd("item replace entity @s weapon.mainhand with " + net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(food.getItem()) + " 4");
            cmd("tp @s " + (d.getX() + 1.5) + " " + d.getY() + " " + (d.getZ() + 1.5) + " facing " + d.getX() + " " + (d.getY() + 1) + " " + d.getZ());
        });
        /* the key hint (haven-create-ui-ux, when loaded): "Tame" with food of its diet, looking at the stray */
        if (net.neoforged.fml.ModList.get().isLoaded("haven_create_ui_ux")) {
            stepUntil("stable_hint_tame", 20, 6, () -> mc().options.hideGui = false, () -> {  /* the aim in the check: it runs each try */
                if (mc().level != null) for (var e : mc().level.entitiesForRendering())
                    if (e.getUUID().equals(stray)) mc().player.lookAt(net.minecraft.commands.arguments.EntityAnchorArgument.Anchor.EYES, e.getBoundingBox().getCenter());
                return mc().hitResult instanceof net.minecraft.world.phys.EntityHitResult h && h.getEntity().getUUID().equals(stray) && hintRows().contains("Tame");
            });
            hold("stable_hint_tame");
        }
        quiet("cap_stable_tamed", 1, () -> Caption.show("Tamed", "Fed its diet, it is yours. It stays at its old stable and keeps wandering it."));
        stepUntil("stable_tamed", 20, 4, () -> {
            if (mc().level != null) for (var e : mc().level.entitiesForRendering())
                if (e.getUUID().equals(stray)) { mc().gameMode.interact(mc().player, e, net.minecraft.world.InteractionHand.MAIN_HAND); break; }
        }, () -> on(() -> {
            var d = server().getEntity(stray) instanceof DrekkiEntity x ? x : null;
            if (d == null || !d.owned()) return false;
            var e = dev.frosthaven.ranchercompanion.ranch.Ranch.roster(server().getServer()).get(d.drekkiId());
            return e != null && e.where == dev.frosthaven.ranchercompanion.ranch.Roster.Where.OUT && e.base == null && d.isStaying() && d.wildHome() != null;
        }));
        hold("stable_tamed");
        quiet("stable_release", 5, () -> on(() -> { if (server().getEntity(stray) instanceof DrekkiEntity d) d.setNoAi(false); return true; }));
        quiet("cap_stable_return_home_to_none", 1, () -> Caption.show("Return home", "With no hatchery yet, Return home files it under No hatchery."));
        step("stable_return_home_to_none", 20, () -> on(() -> {
            var d = server().getEntity(stray) instanceof DrekkiEntity x ? x : null;
            var sp = server().getServer().getPlayerList().getPlayer(mc().player.getUUID());
            if (d != null && sp != null) dev.frosthaven.ranchercompanion.ranch.Checkout.returnHome(sp, d);
            return true;
        }), () -> on(() -> dev.frosthaven.ranchercompanion.ranch.Ranch.roster(server().getServer()).of(mc().player.getUUID()).stream()
            .anyMatch(e -> e.where == dev.frosthaven.ranchercompanion.ranch.Roster.Where.NONE && e.save.getUUID("UUID").equals(stray) && !e.save.contains("WildHome"))));
    }
}
