package dev.frosthaven.ranchercompanion.client;

import dev.frosthaven.ranchercompanion.RancherCompanion;
import dev.frosthaven.ranchercompanion.block.HatcheryBlockEntity;
import dev.frosthaven.ranchercompanion.client.screen.HatcheryScreen;
import dev.frosthaven.ranchercompanion.client.screen.TroughScreen;
import dev.frosthaven.ranchercompanion.entity.DrekkiEntity;
import dev.frosthaven.ranchercompanion.item.DrekkiData;
import dev.frosthaven.ranchercompanion.item.DrekkiItems;
import dev.frosthaven.ranchercompanion.net.HatcheryView;
import java.util.ArrayList;
import java.util.List;
import java.util.function.BooleanSupplier;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.screens.inventory.MerchantScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.ClientTickEvent;

/**
 * The pup release's in-game test (-Drancher_companion.selftest=true): in single player or on a server where the player
 * is an operator, it builds a test stable 200 blocks up and plays the whole flow through the game's own client
 * interactions (the same packets a click sends; no desktop input): egg, incubation tooltips, a failed and a good hatch,
 * check out, follow, pet, hat, name tag, Easy Anvils' quick rename, carrier, check in, sleep on bedding, the trough
 * screen, the trader's hats and release. Each step logs "[selftest] PASS|FAIL <step>" and takes a screenshot
 * selftest_<n>_<step>.png; at the end it logs a summary and closes the game.
 */
public final class SelfTest {
    private SelfTest() {}

    public static final boolean ON = Boolean.getBoolean("rancher_companion.selftest");
    /** with -Drancher_companion.selftest.traits=true: hatch and check out a pup, then only the trait checks */
    private static final boolean TRAITS = Boolean.getBoolean("rancher_companion.selftest.traits");
    /** with -Drancher_companion.selftest.ui=true: hatch and check out a pup, then only the trait screen and chat shots */
    private static final boolean UI = Boolean.getBoolean("rancher_companion.selftest.ui");
    private static final boolean GEAR = Boolean.getBoolean("rancher_companion.selftest.gear");
    /** with -Drancher_companion.selftest.hearts=true: hatch and check out a pup, then only its screen at each stage (hearts rows, no name tag) */
    private static final boolean HEARTS = Boolean.getBoolean("rancher_companion.selftest.hearts");
    /** with -Drancher_companion.selftest.breed=true: the hatchery's Roster and Breeding tabs, a pairing and the bred hatch (SelfTestBreed) */
    private static final boolean BREED = Boolean.getBoolean("rancher_companion.selftest.breed");
    /** with -Drancher_companion.selftest.sites=true: the hatchery picker, transfers and names (SelfTestSites) */
    private static final boolean SITES = Boolean.getBoolean("rancher_companion.selftest.sites");
    /** with -Drancher_companion.selftest.lootr=true (and Lootr in run/mods): Drekki tonics and potions in Lootr chests (SelfTestLootr) */
    private static final boolean LOOTR = Boolean.getBoolean("rancher_companion.selftest.lootr");
    /** with -Drancher_companion.selftest.graves=true: the graveyards, their tombstones and the hazardous ones' guardian (SelfTestGraves) */
    private static final boolean GRAVES = Boolean.getBoolean("rancher_companion.selftest.graves");
    /** with -Drancher_companion.selftest.tour=true: the watched walkthrough of the 0.9.0 work, captioned (SelfTestTour) */
    private static final boolean TOUR = Boolean.getBoolean("rancher_companion.selftest.tour");
    /** with -Drancher_companion.selftest.rebirth=true: the way back from death (SelfTestRebirth) */
    private static final boolean REBIRTH = Boolean.getBoolean("rancher_companion.selftest.rebirth");
    /** with -Drancher_companion.selftest.basin=true (and Create in run/mods): the tonics brewed in Create's Basin (SelfTestBasin) */
    private static final boolean BASIN = Boolean.getBoolean("rancher_companion.selftest.basin");
    /** with -Drancher_companion.selftest.trails=true: footprint trails (SelfTestTrails) */
    private static final boolean TRAILS = Boolean.getBoolean("rancher_companion.selftest.trails");
    /** only the 0.5.0 section: the Potion of Horizons, the nine new traits, the void (SelfTestNewTraits) */
    private static final boolean NEW = Boolean.getBoolean("rancher_companion.selftest.new");
    /** with -Drancher_companion.selftest.perms=true: hatchery permissions and trough links (SelfTestPerms) */
    private static final boolean PERMS = Boolean.getBoolean("rancher_companion.selftest.perms");
    /** with -Drancher_companion.selftest.diet=true: a pup's diet pick (SelfTestDiet) */
    private static final boolean DIET = Boolean.getBoolean("rancher_companion.selftest.diet");
    /** with -Drancher_companion.selftest.combat=true: the barding tooltip's damage lines and a ranged drekki's footwork (SelfTestCombat) */
    private static final boolean COMBAT = Boolean.getBoolean("rancher_companion.selftest.combat");
    /** with -Drancher_companion.selftest.stats=true: the stat ranks on the drekki screen, the roster and the pairing tab (SelfTestStats) */
    private static final boolean STATS = Boolean.getBoolean("rancher_companion.selftest.stats");
    /* MineColonies jobs (client/SelfTestColonies; MineColonies and its libraries in run/mods) */
    private static final boolean COLONIES = Boolean.getBoolean("rancher_companion.selftest.colonies");
    /** with -Drancher_companion.selftest.mail=true: the mail (SelfTestMail) */
    private static final boolean MAIL = Boolean.getBoolean("rancher_companion.selftest.mail");
    /* the Drekki Stable (client/SelfTestStable; MineColonies and its libraries in run/mods) */
    private static final boolean STABLE = Boolean.getBoolean("rancher_companion.selftest.stable"), STABLE_LIVE = Boolean.getBoolean("rancher_companion.selftest.stablelive");
    /* the Build Tool's first pick of a style pack's blueprint (client/SelfTestBuildTool; MineColonies in run/mods) */
    private static final String BUILD_TOOL = System.getProperty("rancher_companion.selftest.buildtool");

    /** patience: for a check that waits on the server (movement, AI), how many more 20-tick tries before it fails;
     *  everyTick: the check is tried each tick in that time (a moment shorter than a second, as a courier in a doorway) */
    private record Step(String name, int delay, Runnable act, BooleanSupplier check, boolean shot, int patience, boolean everyTick) {
        Step(String name, int delay, Runnable act, BooleanSupplier check, boolean shot, int patience) { this(name, delay, act, check, shot, patience, false); }
    }

    private static final List<Step> STEPS = new ArrayList<>();
    private static int index = -1, timer, started = -1, passed, failed, waited;
    private static final List<String> FAILS = new ArrayList<>();
    private static BlockPos o, hatch, trough;
    /** the relog step: the world folder to open again once the title screen shows */
    static String reopen;
    /** the relog step on a server: its address, joined again once a menu shows */
    static String rejoin;
    /** the pup's baked model before the resource reload step */
    private static dev.frosthaven.ranchercompanion.client.rig.Baked beforeReload;

    static Minecraft mc() { return Minecraft.getInstance(); }

    /** closes the open screen as Escape does: a container screen tells the server (else the server keeps its menu open) */
    static void close() {
        if (mc().player != null && mc().screen instanceof net.minecraft.client.gui.screens.inventory.AbstractContainerScreen<?>) mc().player.closeContainer();
        else mc().setScreen(null);
    }

    static void cmd(String c) {
        Minecraft mc = mc();
        var server = mc.getSingleplayerServer();
        java.util.UUID me = mc.player.getUUID();
        if (server != null) server.execute(() -> {  /* as the player (so @s is them), with full permission */
            var p = server.getPlayerList().getPlayer(me);
            server.getCommands().performPrefixedCommand(p != null ? p.createCommandSourceStack().withPermission(4) : server.createCommandSourceStack(), c);
        });
        else mc.player.connection.sendCommand(c);
    }

    static void step(String name, int delay, Runnable act, BooleanSupplier check) { STEPS.add(new Step(name, delay, act, check, true, 0)); }
    static void shiftClick(int slot) {
        var sc = (net.minecraft.client.gui.screens.inventory.AbstractContainerScreen<?>) mc().screen;
        mc().gameMode.handleInventoryMouseClick(sc.getMenu().containerId, slot, 0, net.minecraft.world.inventory.ClickType.QUICK_MOVE, mc().player);
    }
    /** a 9 x 9 stone pad at y 100 (the level's y for the overworld's pad is o's) with air above, its chunk kept loaded */
    private static void pad(String dim, int x, int z) {
        int y = dim.endsWith("overworld") ? o.getY() : 100;
        cmd("execute in " + dim + " run forceload add " + x + " " + z);
        cmd("execute in " + dim + " run fill " + (x - 4) + " " + y + " " + (z - 4) + " " + (x + 4) + " " + y + " " + (z + 4) + " minecraft:stone");
        cmd("execute in " + dim + " run fill " + (x - 4) + " " + (y + 1) + " " + (z - 4) + " " + (x + 4) + " " + (y + 4) + " " + (z + 4) + " minecraft:air");
    }

    static void stepUntil(String name, int delay, int patience, Runnable act, BooleanSupplier check) { STEPS.add(new Step(name, delay, act, check, true, patience)); }
    /** as stepUntil, but the check is tried every tick for up to patience seconds: it passes when the moment is seen once */
    static void stepSeen(String name, int delay, int patience, Runnable act, BooleanSupplier check) { STEPS.add(new Step(name, delay, act, check, true, patience * 20, true)); }
    static void quiet(String name, int delay, Runnable act) { STEPS.add(new Step(name, delay, act, null, false, 0)); }

    static String at(BlockPos p) { return p.getX() + " " + p.getY() + " " + p.getZ(); }

    static void hotbar(int slot, String item) { cmd("item replace entity @s hotbar." + slot + " with " + item); }

    static void select(int slot) { mc().player.getInventory().selected = slot; }

    static void useOn(BlockPos pos, Direction face) {
        Minecraft mc = mc();
        Vec3 hit = Vec3.atCenterOf(pos).add(face.getStepX() * 0.5, face.getStepY() * 0.5, face.getStepZ() * 0.5);
        mc.gameMode.useItemOn(mc.player, InteractionHand.MAIN_HAND, new BlockHitResult(hit, face, pos, false));
    }

    /** the pup as the server sees it, for a failed sleep check: where it is, whether it sleeps, its pen and bedding, its goals */
    private static void sleepState() {
        var srv = mc().getSingleplayerServer();
        DrekkiEntity c = pup();
        if (srv == null || c == null) { RancherCompanion.LOG.info("[selftest] sleep state: no pup on the client"); return; }
        srv.execute(() -> {
            if (!(srv.overworld().getEntity(c.getUUID()) instanceof DrekkiEntity d)) { RancherCompanion.LOG.info("[selftest] sleep state: no server pup"); return; }
            var beds = d.bedding(); var pen = d.pen();
            StringBuilder goals = new StringBuilder();
            d.goalSelector.getAvailableGoals().forEach(w -> { if (w.isRunning()) goals.append(w.getGoal().getClass().getSimpleName()).append(' '); });
            RancherCompanion.LOG.info("[selftest] sleep state: at {} home {} out {} sleeping {} pen {} beds {} onBed {} path {} goals [{}] time {}",
                d.blockPosition(), d.home(), d.isOut(), d.isSleepingLoop(), pen == null ? -1 : pen.size(), beds == null ? -1 : beds.size(),
                beds != null && beds.contains(dev.frosthaven.ranchercompanion.ranch.Flood.pack(d.getBlockX(), d.getBlockY(), d.getBlockZ())),
                d.getNavigation().getPath() == null ? "none" : d.getNavigation().getPath().getTarget(), goals, d.level().getDayTime() % 24000);
        });
    }

    /** this player's nearest drekki (a world may hold other players' drekki near the test site) */
    static DrekkiEntity pup() {
        Minecraft mc = mc();
        DrekkiEntity best = null;
        for (var e : mc.level.entitiesForRendering()) if (e instanceof DrekkiEntity d && d.live() && mc.player.getUUID().equals(d.owner()) && (best == null || d.distanceTo(mc.player) < best.distanceTo(mc.player))) best = d;
        return best;
    }

    /** logs each drekki of this player the client has in range, and every owned drekki on the server (a step that needs none names the one it saw) */
    private static void ownedInRange(String step) {
        for (var e : mc().level.entitiesForRendering()) if (e instanceof DrekkiEntity d && mc().player.getUUID().equals(d.owner()))
            RancherCompanion.LOG.info("[selftest] {}: own drekki in range: {} at {} ({} blocks), live {}, home {}", step, d.getName().getString(), d.blockPosition(),
                (int) d.distanceTo(mc().player), d.live(), d.home());
        var server = mc().getSingleplayerServer();
        if (server != null) server.execute(() -> {
            var r = dev.frosthaven.ranchercompanion.ranch.Ranch.roster(server);
            for (var en : server.overworld().getAllEntities()) if (en instanceof DrekkiEntity d && d.owned())
                RancherCompanion.LOG.info("[selftest] {}: server drekki {} id {} at {} ticks {} home {} roster {}", step, d.getName().getString(), d.drekkiId(), d.blockPosition(), d.tickCount, d.home(),
                    r.get(d.drekkiId()) == null ? "none" : r.get(d.drekkiId()).where + " " + r.get(d.drekkiId()).home);
        });
    }

    static void near(DrekkiEntity d) {
        if (d != null) cmd("tp @s " + (d.getX() + 1.2) + " " + d.getY() + " " + (d.getZ() + 1.2));
    }

    private static net.minecraft.world.InteractionResult last = net.minecraft.world.InteractionResult.PASS;

    static void interact(String why) {
        DrekkiEntity d = pup();
        if (d == null) { RancherCompanion.LOG.warn("[selftest] no drekki to {}", why); return; }
        last = mc().gameMode.interact(mc().player, d, InteractionHand.MAIN_HAND);
    }

    static dev.frosthaven.ranchercompanion.client.screen.DrekkiScreen ds() {
        return mc().screen instanceof dev.frosthaven.ranchercompanion.client.screen.DrekkiScreen s ? s : null;
    }

    /** the cursor over a part of the drekki screen (its tooltip shows in the step's screenshot) */
    static void hoverSpot(String key) { if (ds() != null && ds().spot(key) != null) dev.frosthaven.ranchercompanion.client.screen.DrekkiScreen.testMouse = ds().spot(key); }

    static void clickSpot(String key) { if (ds() != null && ds().spot(key) != null) { int[] c = ds().spot(key); hover(c); ds().mouseClicked(c[0], c[1], 0); } }

    /** the player as the integrated server sees it */
    static net.minecraft.server.level.ServerPlayer me() {
        var server = mc().getSingleplayerServer();
        return server == null ? null : server.getPlayerList().getPlayer(mc().player.getUUID());
    }

    /** changes the drekki's life on the integrated server (single player), to show each screen state without waiting days */
    static void life(java.util.function.Consumer<DrekkiEntity> f) {
        var server = mc().getSingleplayerServer();
        DrekkiEntity c = pup();
        if (server == null || c == null) return;
        java.util.UUID id = c.getUUID();
        server.execute(() -> { for (var l : server.getAllLevels()) if (l.getEntity(id) instanceof DrekkiEntity d) { f.accept(d); d.syncLife(); } });
    }

    /** the camera just over the drekki: it and its mood icon in view, the crosshair off it (so Jade's box stays away) */
    private static void lookOver() {
        DrekkiEntity d = pup();
        if (d != null) mc().player.lookAt(net.minecraft.commands.arguments.EntityAnchorArgument.Anchor.EYES, d.position().add(0, d.getBbHeight() + 1.6, 0));
    }

    /** the camera on the drekki, for Jade */
    static void look() {
        DrekkiEntity d = pup();
        if (d != null) mc().player.lookAt(net.minecraft.commands.arguments.EntityAnchorArgument.Anchor.EYES, d.position().add(0, d.getBbHeight() * 0.5, 0));
    }

    private static HatcheryScreen hs() { return mc().screen instanceof HatcheryScreen s ? s : null; }

    private static boolean where(int where) {
        HatcheryScreen s = hs();
        return s != null && s.view().rows().stream().anyMatch(r -> r.where() == where);
    }

    static void hover(int[] gui) { SelfTestMouse.hover(gui); }

    private static void build() {
        BlockPos p0 = mc().player.blockPosition();  /* the site, known when the steps are built (later steps use it) */
        o = new BlockPos(p0.getX(), 201, p0.getZ());
        hatch = o.offset(3, 0, 0);
        trough = o.offset(-3, 0, 3);
        quiet("setup", 40, () -> {
            cmd("gamemode creative");
            cmd("time set 1000");
            cmd("gamerule doMobSpawning false");
            cmd("fill " + at(o.offset(-9, 0, -9)) + " " + at(o.offset(9, 11, 9)) + " air");
            cmd("fill " + at(o.offset(-9, -1, -9)) + " " + at(o.offset(9, -1, 9)) + " stone");
            cmd("fill " + at(o.offset(36, -1, -3)) + " " + at(o.offset(44, -1, 3)) + " stone");
            cmd("tp @s " + (o.getX() + 0.5) + " " + o.getY() + " " + (o.getZ() + 0.5) + " -90 30");
            cmd("clear @s");
            /* drekki left by an earlier run in this world: gone, so this run's checks see only its own */
            var server = mc().getSingleplayerServer();
            java.util.UUID me = mc().player.getUUID();
            if (server != null) server.execute(() -> {
                var r = dev.frosthaven.ranchercompanion.ranch.Ranch.roster(server);
                int n = 0, m = 0;
                for (var e : r.of(me)) { r.remove(e.id); n++; }
                /* listed first, discarded after: a discard inside the level's entity iteration skipped the next entity (a first
                   game's drekki stayed, 1 in 3 runs of the sort test's second game) */
                List<DrekkiEntity> old = new ArrayList<>();
                for (var l : server.getAllLevels()) for (var en : l.getAllEntities()) if (en instanceof DrekkiEntity d && me.equals(d.owner())) old.add(d);
                for (DrekkiEntity d : old) { d.discard(); m++; }
                RancherCompanion.LOG.info("[selftest] setup: {} roster entries removed, {} drekki entities discarded", n, m);
            });
            cmd("setblock " + at(hatch) + " rancher_companion:hatchery[facing=west]");
            cmd("setblock " + at(o.offset(1, 0, -3)) + " torch");
            /* sorts an earlier run left in this world (list_sorts.txt is the game folder's): every list starts unsorted, so a
               sort icon's press has a known result; the sort test's second game checks the first game's sorts and keeps them */
            if (!Boolean.getBoolean("rancher_companion.selftest.sort.again")) dev.frosthaven.ranchercompanion.client.screen.ListSorts.forgetWorld();
        });
        if (BUILD_TOOL != null) { SelfTestBuildTool.steps(o, BUILD_TOOL); return; }
        if (Boolean.getBoolean("rancher_companion.selftest.mailheavy")) { SelfTestMailHeavy.steps(o); return; }
        if (Boolean.getBoolean("rancher_companion.selftest.crafted")) { SelfTestCrafted.steps(o); return; }
        step("creative_egg_turns_into_egg", 30, () -> hotbar(0, "rancher_companion:creative_egg_day_1"), () -> {
            ItemStack s = mc().player.getInventory().getItem(0);
            return s.is(DrekkiItems.INTRIGUING_EGG.get()) && s.has(DrekkiData.INCUBATION.get());
        });
        step("egg_into_nest", 30, () -> { select(0); useOn(hatch, Direction.UP); },
            () -> mc().level.getBlockEntity(hatch) instanceof HatcheryBlockEntity be && be.hasEgg());
        quiet("open_day1", 25, () -> { select(8); useOn(hatch, Direction.NORTH); });
        step("egg_tooltip_warm", 15, () -> { if (hs() != null) hover(hs().eggCenter()); }, () -> tooltip("warm"));
        for (String[] d : new String[][]{{"2", "noises"}, {"3", "active"}, {"4", "ready"}}) {
            quiet("advance_day" + d[0], 30, () -> { cmd("time add 24000"); close(); });
            quiet("open_day" + d[0], 25, () -> useOn(hatch, Direction.NORTH));
            step("egg_tooltip_" + d[1], 15, () -> { if (hs() != null) hover(hs().eggCenter()); }, () -> tooltip(d[1]));
        }
        step("hatch_refused_without_roof", 30, () -> { close(); HatchRefusal.reset(); useOn(hatch, Direction.UP); },
            () -> { ownedInRange("hatch_refused_without_roof");
                return pup() == null && "message.rancher_companion.hatch.ceiling".equals(HatchRefusal.last()) && mc().level.getBlockEntity(hatch) instanceof HatcheryBlockEntity be && be.hasEgg(); });
        quiet("roof", 20, () -> { close(); cmd("fill " + at(hatch.offset(-1, 4, -1)) + " " + at(hatch.offset(1, 4, 1)) + " oak_planks"); cmd("time set 1000"); });
        step("hatch", 40, () -> { close(); useOn(hatch, Direction.UP); }, () -> pup() != null && pup().stage() == 1 && hs() != null);
        step("check_out", 30, () -> { if (hs() != null) { hs().press("row0"); hs().press("out"); } }, () -> where(HatcheryView.WITH_YOU));
        quiet("walk_off", 100, () -> { close(); cmd("tp @s " + (o.getX() + 7.5) + " " + o.getY() + " " + (o.getZ() + 6.5)); });
        stepUntil("follows", 10, 15, () -> {}, () -> pup() != null && pup().distanceTo(mc().player) < 6);
        if (TRAITS) { SelfTestTraits.build(o); return; }
        if (NEW) { SelfTestTraits.site(o); SelfTestNewTraits.steps(); quiet("new_end", 10, () -> cmd("gamemode creative")); return; }
        if (UI) { SelfTestTraits.ui(); return; }
        if (HEARTS) { SelfTestTraits.hearts(); return; }
        if (BREED) { SelfTestBreed.steps(hatch); return; }
        if (TOUR) { SelfTestTour.steps(o, hatch); return; }
        if (SITES) { SelfTestSites.steps(o, hatch); return; }
        if (Boolean.getBoolean("rancher_companion.selftest.sort")) { SelfTestSort.steps(o, hatch); return; }
        if (PERMS) { SelfTestPerms.steps(o, hatch); return; }
        if (Boolean.getBoolean("rancher_companion.selftest.fixes")) { SelfTestFixes.steps(o, hatch); return; }
        if (DIET) { SelfTestDiet.steps(hatch); return; }
        if (COMBAT) { SelfTestCombat.steps(o); return; }
        if (STATS) { SelfTestStats.steps(hatch); return; }
        if (MAIL && Boolean.getBoolean("rancher_companion.selftest.mailnames")) { SelfTestMailNames.steps(o); return; }
        if (MAIL && Boolean.getBoolean("rancher_companion.selftest.ponderall")) { SelfTestPonderAll.steps(); return; }
        if (MAIL && Boolean.getBoolean("rancher_companion.selftest.fx")) { SelfTestFx.steps(o, hatch); return; }
        if (MAIL && Boolean.getBoolean("rancher_companion.selftest.mailview")) { SelfTestMailView.steps(o); return; }
        if (MAIL) { SelfTestMail.steps(o, hatch); return; }
        if (Boolean.getBoolean("rancher_companion.selftest.board")) { SelfTestBoard.steps(o, hatch); return; }
        if (COLONIES) { SelfTestColonies.steps(o, hatch); return; }
        if (STABLE) { SelfTestStable.steps(o, hatch); return; }
        if (STABLE_LIVE) { SelfTestStableLive.steps(o); return; }
        if (LOOTR) { SelfTestLootr.steps(o); return; }
        if (GRAVES) { SelfTestGraves.steps(o); return; }
        if (REBIRTH) { SelfTestRebirth.steps(hatch); return; }
        if (BASIN) { SelfTestBasin.steps(hatch); return; }
        if (TRAILS) { SelfTestTrails.steps(hatch); return; }
        if (GEAR) { SelfTestTraits.gear(o); return; }
        quiet("far_away", 80, () -> cmd("tp @s " + (o.getX() + 40.5) + " " + o.getY() + " " + (o.getZ() + 0.5)));
        stepUntil("teleports_to_owner", 10, 15, () -> {}, () -> pup() != null && pup().distanceTo(mc().player) < 6);
        /* a real nether portal (in the Haven pack, Immersive Portals carries the player through without the game's
           dimension change event): the checked-out pup must come along */
        BlockPos gate = o.offset(0, 0, -14);
        quiet("portal_build", 40, () -> {
            cmd("fill " + at(gate.offset(-3, 1, -4)) + " " + at(gate.offset(6, 6, 4)) + " air");
            cmd("fill " + at(gate.offset(-3, 0, -4)) + " " + at(gate.offset(6, 0, 4)) + " stone");  /* flush with the frame's bottom: walked through, no step up */
            cmd("fill " + at(gate) + " " + at(gate.offset(3, 4, 0)) + " obsidian");
            cmd("fill " + at(gate.offset(1, 1, 0)) + " " + at(gate.offset(2, 3, 0)) + " air");
            cmd("setblock " + at(gate.offset(1, 1, 0)) + " fire");
        });
        quiet("portal_approach", 60, () -> { cmd("tp @s " + (gate.getX() + 2.0) + " " + (gate.getY() + 1) + " " + (gate.getZ() - 2.5) + " 0 0"); });
        stepUntil("portal_into_nether", 20, 40, () -> mc().options.keyUp.setDown(true),
            () -> mc().level != null && mc().level.dimension() == net.minecraft.world.level.Level.NETHER);
        quiet("portal_stop", 10, () -> mc().options.keyUp.setDown(false));
        stepUntil("portal_pup_came_along", 20, 15, () -> {}, () -> mc().level.dimension() == net.minecraft.world.level.Level.NETHER
            && pup() != null && pup().distanceTo(mc().player) < 16);
        quiet("portal_home", 80, () -> { mc().options.keyUp.setDown(false);
            cmd("execute in minecraft:overworld run tp @s " + (o.getX() + 0.5) + " " + o.getY() + " " + (o.getZ() - 4.5));
            cmd("fill " + at(gate) + " " + at(gate.offset(3, 4, 0)) + " air"); });
        stepUntil("portal_back_home", 10, 15, () -> {}, () -> mc().level.dimension() == net.minecraft.world.level.Level.OVERWORLD
            && pup() != null && pup().distanceTo(mc().player) < 16);
        /* a resource reload with JourneyMap's minimap showing the pup (a server's resource pack does one at login):
           JourneyMap releases the textures it made mob icons from, and the pup must be baked again, not drawn as missing */
        quiet("reload_near", 100, () -> { near(pup()); look(); });  /* the minimap makes its icon */
        quiet("reload_resources", 20, () -> { if (pup() != null) beforeReload = dev.frosthaven.ranchercompanion.client.DrekkiModels.get(pup()).baked; mc().reloadResourcePacks(); });
        stepUntil("reload_done", 20, 30, () -> {}, () -> mc().getOverlay() == null);
        quiet("reload_report", 5, () -> RancherCompanion.LOG.info("[selftest] the reload released the pup's old textures: {}", beforeReload != null && !beforeReload.alive()));
        step("pup_drawn_after_reload", 20, () -> { near(pup()); look(); }, () -> pup() != null && dev.frosthaven.ranchercompanion.client.DrekkiModels.get(pup()).baked.alive());
        quiet("back", 80, () -> cmd("tp @s " + (o.getX() + 0.5) + " " + o.getY() + " " + (o.getZ() - 4.5)));
        quiet("near_for_pet", 15, () -> near(pup()));
        quiet("sneak", 5, () -> { select(8); mc().options.keyShift.setDown(true); });
        step("pet", 6, () -> {
            DrekkiEntity d = pup();
            RancherCompanion.LOG.info("[selftest] pet: shift {}, hand '{}', distance {}", mc().player.isShiftKeyDown(), mc().player.getMainHandItem(), d == null ? -1 : d.distanceTo(mc().player));
            interact("pet");
        }, () -> pup() != null && pup().petTicks() > 0 && last.shouldSwing());  /* the client swings the arm as on any use */
        quiet("unsneak", 30, () -> mc().options.keyShift.setDown(false));
        quiet("give_hat", 15, () -> { hotbar(1, "rancher_companion:straw_hat"); near(pup()); });
        step("hat_on", 20, () -> { select(1); interact("hat"); }, () -> pup() != null && pup().hat() == 5);
        quiet("give_tag", 15, () -> { hotbar(2, "name_tag[custom_name='\"Pip\"']"); near(pup()); });
        step("name_tag", 20, () -> { select(2); interact("name"); }, () -> pup() != null && pup().hasCustomName() && "Pip".equals(pup().getCustomName().getString()));
        quiet("near_for_screen", 15, () -> { select(8); near(pup()); });
        step("drekki_screen", 25, () -> interact("open its screen"),
            () -> mc().screen instanceof dev.frosthaven.ranchercompanion.client.screen.DrekkiScreen s && s.getMenu().slots.get(0).getItem().is(DrekkiItems.hatStack(5).getItem()));
        step("drekki_screen_hat_off", 15, () -> shiftClick(0),  /* the empty slot shows the dim hat */
            () -> mc().screen instanceof dev.frosthaven.ranchercompanion.client.screen.DrekkiScreen s && s.getMenu().slots.get(0).getItem().isEmpty());
        step("drekki_screen_hat_back", 15, () -> {
            var m = ((dev.frosthaven.ranchercompanion.client.screen.DrekkiScreen) mc().screen).getMenu();
            for (int i = 1; i < m.slots.size(); i++) if (m.slots.get(i).getItem().is(DrekkiItems.hatStack(5).getItem())) { shiftClick(i); break; }
        }, () -> mc().screen instanceof dev.frosthaven.ranchercompanion.client.screen.DrekkiScreen s && s.getMenu().slots.get(0).getItem().is(DrekkiItems.hatStack(5).getItem()));
        /* the growth release's details: food, mood and its buffs, traits (set on the server to show them now) */
        quiet("life_for_screens", 20, () -> life(d -> { d.life.food = 6.5; d.life.mood = 70; dev.frosthaven.ranchercompanion.life.Vitals.pet(d);
            d.life.traits.add(dev.frosthaven.ranchercompanion.trait.Trait.HOOK_LINE_SINKER.id); d.life.traits.add(dev.frosthaven.ranchercompanion.trait.Trait.CLOUD_STOMPERS.id); }));
        step("drekki_details", 10, () -> {}, () -> ds() != null && pup().food() < 7 && pup().petLeft() > 0);
        step("drekki_mood_tooltip", 10, () -> hoverSpot("mood"), () -> ds() != null && ds().spot("mood") != null);
        step("drekki_pet_tooltip", 10, () -> hoverSpot("pet"), () -> ds() != null && ds().spot("pet") != null);
        step("drekki_astral_tooltip", 10, () -> hoverSpot("astral"), () -> ds() != null && ds().shownTip() != null);
        /* past the end of "Astral: Dormant" on the same row: no tooltip (the hover covers the text only) */
        step("drekki_astral_past_text", 10, () -> { int[] a = ds().spot("astral"); dev.frosthaven.ranchercompanion.client.screen.DrekkiScreen.testMouse = new int[]{a[0] + 70, a[1]}; },
            () -> ds() != null && ds().shownTip() == null);
        step("drekki_traits_tab", 10, () -> { if (ds() != null) ds().showView("traits"); }, () -> ds() != null && ds().spot("trait1") != null);
        step("drekki_trait_tooltip", 10, () -> hoverSpot("trait1"), () -> ds() != null);
        quiet("details_again", 5, () -> { dev.frosthaven.ranchercompanion.client.screen.DrekkiScreen.testMouse = null; { if (ds() != null) ds().showView("details"); }; });
        quiet("close_screen", 10, () -> close());
        quiet("give_sword", 10, () -> hotbar(5, "iron_sword"));
        step("drekki_screen_with_sword", 25, () -> { select(5); interact("open its screen holding a sword"); },
            () -> mc().screen instanceof dev.frosthaven.ranchercompanion.client.screen.DrekkiScreen);
        quiet("close_screen2", 10, () -> close());
        quiet("give_tag2", 10, () -> { hotbar(2, "name_tag"); mc().options.keyShift.setDown(true); });
        step("easy_anvils_quick_rename", 25, () -> { select(2); mc().gameMode.useItem(mc().player, InteractionHand.MAIN_HAND); },
            () -> { String n = mc().screen == null ? "none" : mc().screen.getClass().getName(); RancherCompanion.LOG.info("[selftest] screen after sneak+use name tag: {}", n); return n.contains("NameTag"); });
        quiet("close_rename", 10, () -> { mc().options.keyShift.setDown(false); close(); });
        quiet("give_carrier", 15, () -> { hotbar(3, "rancher_companion:small_drekki_carrier"); near(pup()); });
        step("into_carrier", 20, () -> { select(3); interact("carry"); },
            () -> pup() == null && mc().player.getInventory().getItem(3).has(DrekkiData.CARRIED.get()));
        step("let_out", 25, () -> useOn(mc().player.blockPosition().offset(2, -1, 0), Direction.UP), () -> pup() != null && !mc().player.getInventory().getItem(3).has(DrekkiData.CARRIED.get()));
        /* a checked-out drekki comes back to its owner on the real events: a dimension change, its chunk unloading, a respawn */
        quiet("nether_pad", 20, () -> { cmd("gamerule keepInventory true"); pad("minecraft:the_nether", 0, 0); });
        stepUntil("follows_into_the_nether", 40, 15, () -> cmd("execute in minecraft:the_nether run tp @s 0.5 101 0.5"),
            () -> mc().level.dimension() == net.minecraft.world.level.Level.NETHER && pup() != null && pup().distanceTo(mc().player) < 6);
        stepUntil("follows_back_to_the_overworld", 40, 15, () -> cmd("execute in minecraft:overworld run tp @s " + (o.getX() + 0.5) + " " + o.getY() + " " + (o.getZ() - 4.5)),
            () -> mc().level.dimension() == net.minecraft.world.level.Level.OVERWORLD && pup() != null && pup().distanceTo(mc().player) < 6);
        quiet("far_pad", 20, () -> pad("minecraft:overworld", o.getX() + 3000, o.getZ()));
        stepUntil("back_after_its_chunk_unloads", 60, 30, () -> cmd("tp @s " + (o.getX() + 3000.5) + " " + (o.getY() + 1) + " " + (o.getZ() + 0.5)),
            () -> pup() != null && pup().distanceTo(mc().player) < 6);
        quiet("die", 40, () -> { cmd("spawnpoint @s " + o.getX() + " " + o.getY() + " " + (o.getZ() - 4)); cmd("kill @s"); });
        stepUntil("back_after_a_respawn", 40, 15, () -> mc().player.respawn(),
            () -> mc().player.isAlive() && mc().player.distanceToSqr(o.getX(), o.getY(), o.getZ() - 4) < 25 && pup() != null && pup().distanceTo(mc().player) < 6);
        /* log out and in through the game's own events: quit to the title screen (the server logs the player out) and
           open the world again (it logs them in); single player only */
        if (mc().getSingleplayerServer() != null) {
            quiet("relog", 80, () -> {
                reopen = mc().getSingleplayerServer().getWorldPath(net.minecraft.world.level.storage.LevelResource.ROOT).toAbsolutePath().normalize().getFileName().toString();
                mc().level.disconnect();
                mc().disconnect(new net.minecraft.client.gui.screens.TitleScreen());
            });
            stepUntil("back_after_logging_in", 40, 15, () -> {}, () -> pup() != null && pup().distanceTo(mc().player) < 6);
        }
        /* growing up on travel: the stage, the astral lock-in and their messages; then the Fledgling's screen */
        quiet("grow_soon", 10, () -> life(d -> d.life.travel = dev.frosthaven.ranchercompanion.life.Life.stageTicks(dev.frosthaven.ranchercompanion.DrekkiConfig.STAGE_DAYS.get()) - 60));
        stepUntil("grew_to_fledgling", 80, 15, () -> {}, () -> pup() != null && pup().stage() == 2 && pup().astral() != 0);
        quiet("near_fledgling", 15, () -> { select(7); near(pup()); });  /* an empty slot: slot 9 holds the hat by now */
        step("fledgling_screen", 25, () -> interact("open its screen"), () -> ds() != null && ds().getMenu().gear && ds().spot("stance0") != null);
        step("stance_tooltip", 10, () -> hoverSpot("stance0"), () -> ds() != null);
        step("stance_aggressive", 15, () -> clickSpot("stance0"), () -> pup().stance() == dev.frosthaven.ranchercompanion.life.Life.Stance.AGGRESSIVE);
        quiet("close_fledgling", 10, () -> { dev.frosthaven.ranchercompanion.client.screen.DrekkiScreen.testMouse = null; close(); });
        quiet("miserable", 30, () -> life(d -> { d.life.food = 0; d.life.mood = 5; d.life.petUntil = 0; }));
        step("mood_icon_miserable", 10, SelfTest::lookOver, () -> pup() != null && pup().band() == dev.frosthaven.ranchercompanion.life.Life.Band.MISERABLE);
        step("jade_food", 10, SelfTest::look, () -> pup() != null && pup().food() == 0);
        quiet("ghost", 30, () -> life(d -> d.life.ghost = true));
        step("ghost_look", 10, SelfTest::lookOver, () -> pup() != null && pup().ghost());
        quiet("unghost", 20, () -> life(d -> { d.life.ghost = false; d.life.food = 9; d.life.mood = 60; d.life.stance = dev.frosthaven.ranchercompanion.life.Life.Stance.PASSIVE; }));
        quiet("to_hatchery", 20, () -> { select(8); cmd("tp @s " + (o.getX() + 0.5) + " " + o.getY() + " " + (o.getZ() + 0.5)); });
        quiet("open_for_check_in", 25, () -> useOn(hatch, Direction.NORTH));
        step("check_in", 30, () -> { if (hs() != null) hs().press("in"); }, () -> where(HatcheryView.HERE) && pup() != null && pup().blockPosition().distManhattan(hatch) <= 5);
        quiet("bedding_and_night", 400, () -> {
            close();
            for (int dx = -1; dx <= 1; dx++) cmd("setblock " + at(hatch.offset(dx, 0, 3)) + " rancher_companion:straw_bedding");
            cmd("time set 18000");
        });
        stepUntil("sleeps_on_bedding", 10, 30, () -> cmd("tp @s " + (hatch.getX() - 3.5) + " " + o.getY() + " " + (hatch.getZ() + 3.5) + " -90 20"),
            () -> {
                boolean ok = pup() != null && pup().isSleepingLoop() && pup().blockPosition().distManhattan(hatch.offset(0, 0, 3)) <= 2;
                if (!ok) sleepState();
                return ok;
            });
        quiet("morning", 20, () -> cmd("time set 1000"));
        quiet("trough", 25, () -> { cmd("setblock " + at(trough) + " rancher_companion:trough"); hotbar(4, "wheat 16"); cmd("tp @s " + (o.getX() + 0.5) + " " + o.getY() + " " + (o.getZ() + 0.5)); });
        quiet("open_trough", 20, () -> { select(8); useOn(trough, Direction.UP); });
        step("trough_screen_takes_food", 25, () -> {
            if (mc().screen instanceof TroughScreen t) mc().gameMode.handleInventoryMouseClick(t.getMenu().containerId, 4 + 27 + 4, 0, ClickType.QUICK_MOVE, mc().player);
        }, () -> mc().screen instanceof TroughScreen t && t.getMenu().slots.get(0).getItem().is(net.minecraft.world.item.Items.WHEAT));
        quiet("trader", 30, () -> { close(); cmd("summon wandering_trader " + (o.getX() + 0.5) + " " + o.getY() + " " + (o.getZ() - 2.5) + " {NoAI:1b}"); });
        step("trader_sells_no_hats", 25, () -> {
            for (var e : mc().level.entitiesForRendering()) if (e instanceof net.minecraft.world.entity.npc.WanderingTrader w) { select(8); mc().gameMode.interact(mc().player, w, InteractionHand.MAIN_HAND); break; }
        }, () -> mc().screen instanceof MerchantScreen m && !m.getMenu().getOffers().isEmpty() && m.getMenu().getOffers().stream()
            .noneMatch(of -> DrekkiItems.hatIndex(of.getResult()) > 0));
        step("drekki_hat_subtext", 5, () -> close(), () -> {
            var lines = DrekkiItems.hatStack(5).getTooltipLines(net.minecraft.world.item.Item.TooltipContext.of(mc().level), mc().player, TooltipFlag.NORMAL);
            return lines.size() > 1 && lines.get(1).getString().equals("Drekki Hat");
        });
        if (net.neoforged.fml.ModList.get().isLoaded("ponder")) {
            String hat = RancherCompanion.ID + ":hatchery", tr = RancherCompanion.ID + ":trough";
            quiet("ponder_open_stable", 300, () -> dev.frosthaven.ranchercompanion.compat.ponder.DrekkiPonder.open(net.minecraft.resources.ResourceLocation.parse(hat)));
            step("ponder_stable_roof", 400, () -> {}, () -> mc().screen != null && mc().screen.getClass().getSimpleName().equals("PonderUI"));
            step("ponder_stable_wander", 500, () -> {}, null);
            step("ponder_stable_end", 10, () -> {}, null);
            quiet("ponder_open_trough", 60, () -> dev.frosthaven.ranchercompanion.compat.ponder.DrekkiPonder.open(net.minecraft.resources.ResourceLocation.parse(tr)));
            step("ponder_trough_alone", 46, () -> {}, () -> mc().screen != null && mc().screen.getClass().getSimpleName().equals("PonderUI"));  /* one trough, unjoined */
            step("ponder_trough_joining", 344, () -> {}, null);  /* the next troughs joining one by one */
            step("ponder_trough_line", 10, () -> {}, null);
            quiet("ponder_next_diets", 450, dev.frosthaven.ranchercompanion.compat.ponder.DrekkiPonder::next);
            step("ponder_trough_diets", 10, () -> {}, null);
            quiet("ponder_next_feeding", 300, dev.frosthaven.ranchercompanion.compat.ponder.DrekkiPonder::next);
            step("ponder_trough_feeding_side", 10, () -> {}, null);
            step("ponder_trough_feeding_mature", 100, () -> {}, null);  /* behind, and the line's end */
            step("ponder_trough_feeding_meal", 110, () -> {}, null);
            step("ponder_trough_feeding_owner", 80, () -> {}, null);
            quiet("ponder_close", 10, () -> close());
        }
        quiet("open_for_release", 25, () -> useOn(hatch, Direction.NORTH));
        quiet("release", 10, () -> { if (hs() != null) { hs().press("row0"); hs().press("release"); } });
        step("release_confirm", 10, () -> {}, () -> hs() != null);
        step("released", 30, () -> { if (hs() != null) hs().press("confirm"); }, () -> pup() == null && hs() != null && hs().view().rows().isEmpty());
    }

    private static boolean tooltip(String key) {
        HatcheryScreen s = hs();
        if (s == null) return false;
        var lines = s.view().egg().getTooltipLines(net.minecraft.world.item.Item.TooltipContext.of(mc().level), mc().player, TooltipFlag.NORMAL);
        String all = lines.stream().map(net.minecraft.network.chat.Component::getString).reduce("", (a, b) -> a + " | " + b);
        RancherCompanion.LOG.info("[selftest] egg tooltip: {}", all);
        return all.contains(net.minecraft.network.chat.Component.translatable("item.rancher_companion.intriguing_egg." + key).getString());
    }

    public static void tick(ClientTickEvent.Post e) {
        if (!ON) return;
        Minecraft mc = mc();
        if (mc.level == null || mc.player == null) {
            /* back at a menu (vanilla's title screen, or a menu mod's own), not while a world is still closing or loading */
            var sc = mc.screen;
            boolean menu = sc != null && !(sc instanceof net.minecraft.client.gui.screens.GenericMessageScreen || sc instanceof net.minecraft.client.gui.screens.ProgressScreen
                || sc instanceof net.minecraft.client.gui.screens.LevelLoadingScreen || sc instanceof net.minecraft.client.gui.screens.ReceivingLevelScreen
                || sc instanceof net.minecraft.client.gui.screens.ConnectScreen);
            if (rejoin != null && menu) {
                String a = rejoin; rejoin = null;
                RancherCompanion.LOG.info("[selftest] joining {} again", a);
                net.minecraft.client.gui.screens.ConnectScreen.startConnecting(new net.minecraft.client.gui.screens.TitleScreen(), mc,
                    net.minecraft.client.multiplayer.resolver.ServerAddress.parseString(a), new net.minecraft.client.multiplayer.ServerData("selftest", a, net.minecraft.client.multiplayer.ServerData.Type.OTHER), false, null);
            }
            if (started >= 0 && index >= 0 && reopen == null && rejoin == null && sc instanceof net.minecraft.client.gui.screens.DisconnectedScreen d) {
                RancherCompanion.LOG.info("[selftest] FAIL disconnected: {}", d.getTitle().getString());  /* a test must stop, never sit at this screen */
                RancherCompanion.LOG.info("[selftest] done: {} passed, {} failed {}", passed, failed + 1, FAILS);
                mc.stop();
                return;
            }
            if (reopen != null && menu) {
                RancherCompanion.LOG.info("[selftest] at {}", sc.getClass().getName());
                String w = reopen; reopen = null;
                RancherCompanion.LOG.info("[selftest] reopening {}", w);
                mc.createWorldOpenFlows().openWorld(w, () -> RancherCompanion.LOG.error("[selftest] could not reopen {}", w));
            }
            return;
        }
        if (TRAITS || UI || GEAR || NEW) SelfTestTraits.tick();
        if (started < 0) { started = 0; build(); timer = 200; RancherCompanion.LOG.info("[selftest] start, {} steps", STEPS.size()); return; }
        if (--timer > 0) return;
        if (index >= 0 && index < STEPS.size()) {
            Step s = STEPS.get(index);
            if (s.check != null) {
                boolean ok;
                try { ok = s.check.getAsBoolean(); } catch (RuntimeException ex) { ok = false; RancherCompanion.LOG.error("[selftest] {} threw", s.name, ex); }
                if (!ok && waited < s.patience) { waited++; timer = s.everyTick ? 1 : 20; return; }  /* the server may be behind: look again */
                waited = 0;
                if (ok) passed++; else { failed++; FAILS.add(s.name); }
                RancherCompanion.LOG.info("[selftest] {} {}", ok ? "PASS" : "FAIL", s.name);
            }
            if (s.shot) Screenshot.grab(mc.gameDirectory, String.format("selftest_%02d_%s.png", index, s.name), mc.getMainRenderTarget(), c -> {});
        }
        index++;
        if (index >= STEPS.size()) {
            RancherCompanion.LOG.info("[selftest] done: {} passed, {} failed {}", passed, failed, FAILS);
            index = Integer.MIN_VALUE / 2;
            timer = 40;
            return;
        }
        if (index < 0) { mc.stop(); return; }
        Step s = STEPS.get(index);
        try { s.act.run(); } catch (RuntimeException ex) { RancherCompanion.LOG.error("[selftest] {} threw", s.name, ex); }
        timer = s.delay;
    }
}
