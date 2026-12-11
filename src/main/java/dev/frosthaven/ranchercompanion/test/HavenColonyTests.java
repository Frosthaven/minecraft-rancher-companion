package dev.frosthaven.ranchercompanion.test;

import dev.frosthaven.ranchercompanion.compat.minecolonies.ColonyTestKit;
import dev.frosthaven.ranchercompanion.compat.minecolonies.WalkTestKit;
import dev.frosthaven.ranchercompanion.entity.DrekkiEntity;
import dev.frosthaven.ranchercompanion.look.Astral;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * A live colony's walks (2026-12-09, colony 3 on the Haven server, where the courier Link was moved by the stuck net
 * 17 times in two hours and handed back three requests with "no path"). The template {@code haven_colony} is that
 * colony's blocks, read from the server's region file (x 3650..3764, y 66..81, z -1930..-1852; blocks of mods the test
 * server lacks replaced by vanilla ones of the same shape), with a 14 by 14 lot in its north-west corner for the
 * test's hatchery and stable. Every hut block is registered at its real place: the town hall and the warehouse as
 * themselves, the others as homes (or the guard tower as a guard tower for the guard scene).
 *
 * Run alone: {@code ./gradlew runGameTestServer -PhavenTests -Psprint} (MineColonies and its libraries in run/mods).
 */
@GameTestHolder("rancher_haven")
@PrefixGameTestTemplate(false)
public final class HavenColonyTests {
    private HavenColonyTests() {}

    static final Logger LOG = LoggerFactory.getLogger("haven scene");

    /** the template's origin in the live world */
    static final int OX = 3650, OY = 66, OZ = -1930;

    static BlockPos rel(int x, int y, int z) { return new BlockPos(x - OX, y - OY, z - OZ); }

    static Vec3 relv(double x, double y, double z) { return new Vec3(x - OX, y - OY, z - OZ); }

    static final BlockPos TOWN_HALL = rel(3712, 72, -1904), WAREHOUSE = rel(3747, 72, -1878);
    static final BlockPos FARMER = rel(3676, 69, -1895), LUMBERJACK = rel(3687, 70, -1896), GUARD_TOWER = rel(3702, 70, -1900),
        COWBOY = rel(3711, 71, -1860), SAWMILL = rel(3678, 69, -1874), RESIDENCE = rel(3751, 72, -1903);
    /** the colony's other hut blocks in the template */
    static final BlockPos[] OTHERS = {rel(3687, 71, -1917), rel(3673, 70, -1916), rel(3659, 70, -1916), rel(3735, 71, -1930),
        rel(3761, 71, -1872), rel(3758, 72, -1927), rel(3723, 72, -1874)};
    static final BlockPos[] TARGETS = {FARMER, LUMBERJACK, GUARD_TOWER, COWBOY, SAWMILL, RESIDENCE};
    static final String[] NAMES = {"farmer", "lumberjack", "guard tower", "cowboy", "sawmill", "residence"};

    /** where Link stood stuck on the live server, and the hut it was working for (index into TARGETS) */
    static final double[][] STUCK = {
        {3736.8, 71, -1909.4, 2},   /* 23:19, open ground: "no path" to the guard tower */
        {3746.45, 72, -1876.47, 3}, /* 23:16, in the warehouse: "no path" to the cowboy hut */
        {3713.5, 71, -1883.5, 0},   /* 21:35: "no path" to the farmer hut */
        {3680.5, 70, -1893.5, 0},   /* on the farm pen's east fence */
        {3678.5, 70, -1891.5, 0},   /* on the farm pen's south fence */
        {3688.5, 70, -1895.5, 0},   /* by the lumberjack hut */
        {3677.5, 69, -1894.5, 0},   /* in the farm pen */
        {3701.5, 71, -1899.5, 2},   /* by the guard tower hut */
        {3712.5, 71, -1858.5, 3},   /* in the cowboy fence ring */
    };

    /** her buildings' corners as her colony saved them (hut x y z, corner1 x y z, corner2 x y z): MineColonies' "in the
     *  building" (a courier works anywhere inside within 7 blocks of the hut block, as its citizens do) */
    static final int[][] CORNERS = {
        {3687, 71, -1917, 3683, 64, -1924, 3705, 86, -1905}, {3712, 72, -1904, 3709, 67, -1923, 3740, 87, -1891},
        {3702, 70, -1900, 3697, 67, -1902, 3705, 95, -1893}, {3687, 70, -1896, 3684, 66, -1902, 3696, 85, -1883},
        {3673, 70, -1916, 3670, 66, -1920, 3681, 112, -1910}, {3676, 69, -1895, 3670, 66, -1901, 3683, 77, -1891},
        {3735, 71, -1930, 3732, 68, -1937, 3740, 96, -1928}, {3758, 72, -1927, 3743, 66, -1930, 3763, 89, -1912},
        {3659, 70, -1916, 3656, 66, -1920, 3667, 112, -1910}, {3747, 72, -1878, 3731, 67, -1888, 3754, 88, -1861},
        {3723, 72, -1874, 3718, 68, -1883, 3728, 91, -1871}, {3761, 71, -1872, 3756, 68, -1874, 3764, 96, -1865},
        {3678, 69, -1874, 3669, 66, -1883, 3680, 84, -1871}, {3751, 72, -1903, 3745, 68, -1906, 3755, 114, -1895},
        {3711, 71, -1860, 3708, 67, -1863, 3722, 86, -1844}};

    /** her residences' building sites (Magic Complex at 3673, 3659 and 3751): strips between their fence rings and walls
     *  closed by thin Domum Ornamentum posts, which no walker enters (MineColonies' path finder, its citizens' own, never
     *  routes into them and finds no way out of them); a test start placed there is no start a drekki ever has */
    static boolean inSite(GameTestHelper t, BlockPos abs) {
        for (int[] k : CORNERS) {
            if (!(k[0] == 3673 || k[0] == 3659 || k[0] == 3751)) continue;
            BlockPos a = t.absolutePos(rel(k[3], k[4], k[5])), b = t.absolutePos(rel(k[6], k[7], k[8]));
            if (abs.getX() >= Math.min(a.getX(), b.getX()) && abs.getX() <= Math.max(a.getX(), b.getX())
                && abs.getZ() >= Math.min(a.getZ(), b.getZ()) && abs.getZ() <= Math.max(a.getZ(), b.getZ())) return true;
        }
        return false;
    }

    static void corners(GameTestHelper t, Object colony) {
        var c = (com.minecolonies.api.colony.IColony) colony;
        for (int[] k : CORNERS) {
            var b = c.getServerBuildingManager().getBuilding(t.absolutePos(rel(k[0], k[1], k[2])));
            if (b != null) b.setCorners(t.absolutePos(rel(k[3], k[4], k[5])), t.absolutePos(rel(k[6], k[7], k[8])));
        }
    }

    /** the lot: the test's hatchery, stable and player (ColonyJobTests' fixed places) */
    static final BlockPos LOT = new BlockPos(3, 1, 3);

    record Scene(Object c, Object warehouse, BlockPos warehousePos, DrekkiEntity d, net.minecraft.server.level.ServerPlayer p, Object[] homes) {}

    /** the colony on the real blocks, with a Mature hired at the warehouse (courier) or at the guard tower (guard) */
    static Scene scene(GameTestHelper t, String name, boolean courier) {
        var l = t.getLevel();
        l.setDayTime(1000);
        var p = ColonyJobTests.player(t, name);
        DrekkiEntity d = ColonyJobTests.mature(t, p, courier ? Astral.SOLAR : Astral.LUNAR, LOT);
        var c = ColonyTestKit.colony(l, t.absolutePos(TOWN_HALL), p);
        BlockPos hutPos = t.absolutePos(courier ? WAREHOUSE : GUARD_TOWER);
        Object hut = courier ? ColonyTestKit.warehouse(l, c, hutPos, 1) : ColonyTestKit.guardTower(l, c, hutPos, 2);
        Object[] homes = new Object[TARGETS.length];
        for (int i = 0; i < TARGETS.length; i++)
            if (courier || TARGETS[i] != GUARD_TOWER) homes[i] = ColonyTestKit.home(l, c, t.absolutePos(TARGETS[i]), 1);
        for (BlockPos o : OTHERS) ColonyTestKit.home(l, c, t.absolutePos(o), 1);
        if (!courier) ColonyTestKit.warehouse(l, c, t.absolutePos(WAREHOUSE), 1);
        corners(t, c);
        ColonyJobTests.stable(t, c);
        if (courier) ColonyTestKit.courierBag(d);
        BlockPos start = WalkTestKit.free(d, hutPos);
        d.moveTo(start.getX() + 0.5, start.getY(), start.getZ() + 0.5);
        ColonyTestKit.hire(p, hutPos, d);
        t.assertTrue(d.atColonyWork(), "hired: " + ColonyTestKit.why(p, hutPos, d));
        return new Scene(c, hut, hutPos, d, p, homes);
    }

    /** -PhavenOnly=<part of a test name>: the other haven scenes pass at once (a single scene's run) */
    static boolean skipped(GameTestHelper t, String name) {
        String only = System.getProperty("rancher_companion.test.haven_only");
        if (only == null || name.toLowerCase().contains(only.toLowerCase())) return false;
        t.succeed();
        return true;
    }

    static void sprint(GameTestHelper t) {
        if (Boolean.getBoolean("rancher_companion.test.sprint")) t.getLevel().getServer().tickRateManager().requestGameToSprint(2_000_000);
    }

    /** onto a spot, its walk dropped, as the player's push or a net move does */
    static void place(DrekkiEntity d, Vec3 at) {
        d.getNavigation().stop();
        d.setDeltaMovement(Vec3.ZERO);
        d.moveTo(at.x, at.y, at.z, d.getYRot(), 0);
    }

    // ---- couriers -----------------------------------------------------------------------------------------------------

    /** one pickup round: where it starts, which hut */
    record Round(Vec3 start, int hut, String why) {}

    static final int ROUND_TICKS = 2400, LOOPS = 20;
    /** a scene stops after this many failed rounds: the count is the evidence, the rest would only take time */
    static final int MAX_FAILS = 12;

    /**
     * Pickups at each of her huts, 20 loops per hut plus every live stuck spot three times, each from a start with a
     * random offset (by the warehouse, by another hut, or the live spot): the courier walks to the hut, takes 16 cobblestone
     * and walks back to the warehouse with it. A round fails on a stuck net move, on "No path", or when the cobblestone is
     * not in the warehouse within 2 minutes.
     */
    @GameTest(template = "haven_colony", timeoutTicks = 400_000, batch = "haven_courier")
    public static void hersCourierDeliversToEveryHut(GameTestHelper t) {
        if (skipped(t, "hersCourierDeliversToEveryHut") || ColonyJobTests.skip(t)) return;
        Scene s = scene(t, "HavenCourier", true);
        sprint(t);
        Random r = new Random(Long.getLong("rancher_companion.test.seed", 20261209L));
        List<Round> rounds = new ArrayList<>();
        for (double[] st : STUCK) for (int k = 0; k < 3; k++)
            rounds.add(new Round(t.absoluteVec(relv(st[0] + jitter(r, k), st[1], st[2] + jitter(r, k))), (int) st[3], "live spot " + (int) st[0] + "," + (int) st[1] + "," + (int) st[2]));
        for (int loop = 0; loop < LOOPS; loop++) for (int h = 0; h < TARGETS.length; h++) {
            BlockPos near = switch (r.nextInt(3)) { case 0 -> WAREHOUSE; case 1 -> TARGETS[r.nextInt(TARGETS.length)]; default -> OTHERS[r.nextInt(OTHERS.length)]; };
            if (near.getX() < 18 && near.getZ() < 18) near = WAREHOUSE;  /* not by the test's lot (a pit cut into her terrain) */
            BlockPos spot = WalkTestKit.free(s.d(), t.absolutePos(near.offset(r.nextInt(7) - 3, 0, r.nextInt(7) - 3)));
            if (inSite(t, spot)) spot = WalkTestKit.free(s.d(), t.absolutePos(WAREHOUSE.offset(r.nextInt(7) - 3, 0, r.nextInt(7) - 3)));
            rounds.add(new Round(Vec3.atBottomCenterOf(spot).add(r.nextDouble() * 0.6 - 0.3, 0, r.nextDouble() * 0.6 - 0.3), h, "near " + near.toShortString()));
        }
        courierLoops(t, "courier", s.d(), s.warehouse(), s.homes(), NAMES, rounds, s.c());
    }

    /**
     * Pickup rounds: the courier starts at each round's spot, walks to the round's home, takes 16 cobblestone and walks
     * back to the warehouse with it. A round fails on a stuck net move, on "No path", or when the cobblestone is not in
     * the warehouse within 2 minutes. Ends the test (a summary line per home).
     */
    static void courierLoops(GameTestHelper t, String label, DrekkiEntity d, Object warehouse, Object[] homes, String[] names, List<Round> rounds, Object colony) {
        int[] tally = new int[homes.length * 4];
        int[] navs = new int[4];  /* ticks at work on MineColonies' navigation, ticks on another, fallback walk steps, set-downs */
        WalkTestKit.takeFallback();
        WalkTestKit.takeBudges();  /* per hut: done, net moves, no path rounds, timeouts */
        List<String> fails = new ArrayList<>();
        int[] at = {-1}, expect = {0};
        long[] since = {0};
        boolean[] flagged = {false};
        Runnable next = () -> {
            at[0]++;
            if (at[0] >= rounds.size()) return;
            Round rd = rounds.get(at[0]);
            t.getLevel().setDayTime(1000);
            place(d, rd.start());
            WalkTestKit.takeNet();
            Object home = homes[rd.hut()];
            /* the test's warehouse is a hut block's 27 slots: emptied of the last rounds' cobblestone (else full by round ~108) */
            var wh = ColonyTestKit.items(warehouse);
            for (int i = 0; i < wh.getSlots(); i++) if (wh.getStackInSlot(i).is(Items.COBBLESTONE)) wh.extractItem(i, 64, false);
            expect[0] = 0;
            net.neoforged.neoforge.items.ItemHandlerHelper.insertItemStacked(ColonyTestKit.items(home), new ItemStack(Items.COBBLESTONE, 16), false);
            expect[0] = 16;
            ColonyTestKit.pickup(home);
            since[0] = t.getTick();
            flagged[0] = false;
        };
        t.onEachTick(() -> {
            if (fails.size() >= MAX_FAILS) at[0] = Math.max(at[0], rounds.size());  /* enough to know: the rest is not run */
            if (at[0] >= rounds.size()) return;
            if (at[0] < 0) { next.run(); return; }
            Round rd = rounds.get(at[0]);
            int h = rd.hut();
            nav(d, navs);
            String net = WalkTestKit.takeNet();
            boolean noPath = "colony.status.no_path".equals(WalkTestKit.tabStatus(d));
            if ((!net.isEmpty() || noPath) && !flagged[0]) {
                flagged[0] = true;
                tally[h * 4 + (net.isEmpty() ? 2 : 1)]++;
                String line = names[h] + " from " + rd.why() + ": " + (net.isEmpty() ? "No path" : "net " + net) + ", " + WalkTestKit.info(d);
                fails.add(line);
                LOG.warn("[haven scene] {} round {} {}", label, at[0], line);
            }
            if (ColonyTestKit.count(warehouse, Items.COBBLESTONE) >= expect[0]) {
                if (!flagged[0]) tally[h * 4]++;
                next.run();
            } else if (t.getTick() - since[0] > ROUND_TICKS) {
                tally[h * 4 + 3]++;
                String line = names[h] + " from " + rd.why() + ": not back in " + ROUND_TICKS / 20 + " s, " + WalkTestKit.info(d);
                fails.add(line);
                LOG.warn("[haven scene] {} round {} {}", label, at[0], line);
                expect[0] = ColonyTestKit.count(warehouse, Items.COBBLESTONE);  /* the next round counts from here */
                next.run();
            }
        });
        boolean[] ended = {false};
        t.onEachTick(() -> {
            if (ended[0] || at[0] < rounds.size()) return;
            ended[0] = true;
            StringBuilder sum = new StringBuilder();
            for (int h = 0; h < homes.length; h++)
                sum.append(names[h]).append(": done ").append(tally[h * 4]).append(", net ").append(tally[h * 4 + 1]).append(", no path ").append(tally[h * 4 + 2])
                    .append(", timeout ").append(tally[h * 4 + 3]).append("; ");
            LOG.info("[haven scene] {} {} rounds planned, {} failures: {}", label, rounds.size(), fails.size(), sum);
            LOG.info("[haven scene] {} navigation: MineColonies' {} ticks, other {} ticks, fallback used {} times{}, set down {} times", label, navs[0], navs[1], navs[2], fallbackWhy, navs[3]);
            if (navs[1] > 0) fails.add(0, "walked without MineColonies' navigation: " + navs[1] + " ticks");  /* fallback stretches (MineColonies made no plan) are counted in the log line, not failures */
            delete(colony);
            if (fails.isEmpty()) t.succeed();
            else t.fail(fails.size() + " rounds stuck (" + sum + "), first: " + fails.get(0));
        });
    }

    /** the scene's fallback steps' reason, the last one seen */
    static String fallbackWhy = "";

    /** counts this tick: on MineColonies' navigation while at work, or not; and the walk steps that went the fallback way */
    static void nav(DrekkiEntity d, int[] navs) {
        if (d.atColonyWork()) navs[WalkTestKit.minecoloniesNav(d) ? 0 : 1]++;
        navs[3] += WalkTestKit.takeBudges();
        String f = WalkTestKit.takeFallback();
        if (!f.isEmpty()) { navs[2] += Integer.parseInt(f.substring(0, f.indexOf(' '))); fallbackWhy = " " + f.substring(f.indexOf(' ') + 1); }
    }

    /** its colony gone, so the next run can claim the place again (no MineColonies type in a lambda) */
    static void delete(Object c) { ColonyTestKit.delete((com.minecolonies.api.colony.IColony) c); }

    static double jitter(Random r, int k) { return k == 0 ? 0 : r.nextDouble() * 0.6 - 0.3; }

    // ---- guards -------------------------------------------------------------------------------------------------------

    /** her patrol: by the lumberjack, in and by the farm pen, the guard tower, outside the cowboy ring, the warehouse */
    static final BlockPos[] PATROL = {rel(3688, 70, -1899), rel(3678, 69, -1895), rel(3682, 69, -1898), rel(3700, 71, -1903),
        rel(3708, 71, -1862), rel(3740, 72, -1885)};

    /**
     * A guard of her tower on a manual patrol through her colony, 20 loops, each loop's points moved by up to 2 blocks:
     * every point reached, no stuck net move, no "No path".
     */
    @GameTest(template = "haven_colony", timeoutTicks = 400_000, batch = "haven_guard")
    public static void hersGuardPatrolsHerColony(GameTestHelper t) {
        if (skipped(t, "hersGuardPatrolsHerColony") || ColonyJobTests.skip(t)) return;
        Scene s = scene(t, "HavenGuard", false);
        sprint(t);
        Random r = new Random(Long.getLong("rancher_companion.test.seed", 20261209L));
        guardLoops(t, "guard", s.d(), s.warehouse(), PATROL, r, s.c());
    }

    /** a guard's manual patrol over these points (relative), 20 loops, each loop's points moved by up to 2 blocks: every
     *  point reached, no stuck net move, no "No path". Ends the test */
    static void guardLoops(GameTestHelper t, String label, DrekkiEntity d, Object hut, BlockPos[] patrol, Random r, Object colony) {
        WalkTestKit.alwaysDoze(d, false);
        int[] loop = {-1}, seen = {0}, stuck = {0}, noPath = {0}, reached = {0};
        int[] navs = new int[4];
        WalkTestKit.takeFallback();
        WalkTestKit.takeBudges();
        long[] since = {0};
        BlockPos[] pts = new BlockPos[patrol.length];
        boolean[] flagged = {false};
        List<String> fails = new ArrayList<>();
        Runnable newLoop = () -> {
            loop[0]++;
            seen[0] = 0;
            for (int i = 0; i < patrol.length; i++)
            {
                BlockPos want = t.absolutePos(patrol[i].offset(r.nextInt(5) - 2, 0, r.nextInt(5) - 2)), got = WalkTestKit.free(d, want);
                pts[i] = Math.abs(got.getY() - want.getY()) <= 1 ? got : t.absolutePos(patrol[i]);  /* a moved point off its level (in the air by a tower): the point itself */
            }
            WalkTestKit.patrol(hut, pts);
            since[0] = t.getTick();
        };
        t.onEachTick(() -> {
            if (fails.size() >= MAX_FAILS) loop[0] = Math.max(loop[0], LOOPS);  /* enough to know */
            if (loop[0] >= LOOPS) return;
            if (loop[0] < 0) { newLoop.run(); return; }
            t.getLevel().setDayTime(1000);
            nav(d, navs);
            String net = WalkTestKit.takeNet();
            boolean np = "colony.status.no_path".equals(WalkTestKit.tabStatus(d));
            if (!net.isEmpty()) { stuck[0]++; fails.add("loop " + loop[0] + ": net " + net + ", " + WalkTestKit.info(d)); LOG.warn("[haven scene] {} {}", label, fails.get(fails.size() - 1)); }
            if (np && !flagged[0]) { noPath[0]++; fails.add("loop " + loop[0] + ": No path, " + WalkTestKit.info(d)); LOG.warn("[haven scene] {} {}", label, fails.get(fails.size() - 1)); }
            flagged[0] = np;
            for (int i = 0; i < pts.length; i++)
                if ((seen[0] & 1 << i) == 0 && d.blockPosition().distSqr(pts[i]) <= 9) { seen[0] |= 1 << i; reached[0]++; since[0] = t.getTick(); }
            if (seen[0] == (1 << pts.length) - 1) newLoop.run();
            else if (t.getTick() - since[0] > ROUND_TICKS) {
                StringBuilder miss = new StringBuilder();
                for (int i = 0; i < pts.length; i++) if ((seen[0] & 1 << i) == 0) miss.append(' ').append(pts[i].toShortString());
                fails.add("loop " + loop[0] + ": no new point in " + ROUND_TICKS / 20 + " s, missing" + miss + ", " + WalkTestKit.info(d));
                LOG.warn("[haven scene] {} {}", label, fails.get(fails.size() - 1));
                newLoop.run();
            }
        });
        boolean[] ended = {false};
        t.onEachTick(() -> {
            if (ended[0] || loop[0] < LOOPS) return;
            ended[0] = true;
            LOG.info("[haven scene] {} {} loops planned: points reached {}, net {}, no path {}, failures {}", label, LOOPS, reached[0], stuck[0], noPath[0], fails.size());
            LOG.info("[haven scene] {} navigation: MineColonies' {} ticks, other {} ticks, fallback used {} times{}, set down {} times", label, navs[0], navs[1], navs[2], fallbackWhy, navs[3]);
            if (navs[1] > 0) fails.add(0, "walked without MineColonies' navigation: " + navs[1] + " ticks");  /* fallback stretches (MineColonies made no plan) are counted in the log line, not failures */
            delete(colony);
            if (fails.isEmpty()) t.succeed();
            else t.fail(fails.size() + " failures (net " + stuck[0] + ", no path " + noPath[0] + "), first: " + fails.get(0));
        });
    }

    /** the starts where the drekki courier found no way out (in her residences' building sites), a MineColonies citizen
     *  (its own navigation) and a drekki guard (sent there as its guard position) each sent to the same spot by her
     *  warehouse: the drekki gets out wherever the citizen does */
    static final double[][] LEAVE = {{3671.5, 70, -1912.5}, {3748.5, 72, -1904.5}, {3749.5, 72, -1902.5}, {3672.5, 70, -1914.5}};

    @GameTest(template = "haven_colony", timeoutTicks = 20_000, batch = "haven_leave")
    public static void aDrekkiLeavesWhereACitizenLeaves(GameTestHelper t) {
        if (skipped(t, "aDrekkiLeavesWhereACitizenLeaves") || ColonyJobTests.skip(t)) return;
        Scene s = scene(t, "HavenLeave", false);
        WalkTestKit.alwaysDoze(s.d(), false);
        BlockPos goal = WalkTestKit.free(s.d(), t.absolutePos(WAREHOUSE.offset(-6, 0, 0)));
        Object citizen = ColonyTestKit.citizen((com.minecolonies.api.colony.IColony) s.c(), t.getLevel(), t.absolutePos(LOT.offset(2, 0, 2)));
        int[] at = {-1};
        long[] since = {0};
        boolean[][] got = new boolean[2][LEAVE.length];
        WalkTestKit.guardAt(s.warehouse(), goal);
        t.onEachTick(() -> {
            if (at[0] >= LEAVE.length) return;
            var c = ColonyTestKit.citizenEntity(citizen);
            if (at[0] < 0 || got[0][at[0]] && got[1][at[0]] || t.getTick() - since[0] > 2400) {
                if (at[0] >= 0) LOG.info("[haven scene] leave {} ({}): citizen {}, drekki {}", at[0], java.util.Arrays.toString(LEAVE[at[0]]), got[0][at[0]], got[1][at[0]]);
                at[0]++;
                since[0] = t.getTick();
                if (at[0] >= LEAVE.length) return;
                Vec3 v = t.absoluteVec(relv(LEAVE[at[0]][0], LEAVE[at[0]][1], LEAVE[at[0]][2]));
                place(s.d(), v);
                if (c instanceof net.minecraft.world.entity.Mob m) { m.getNavigation().stop(); m.moveTo(v.x, v.y, v.z); }
                return;
            }
            if (t.getTick() % 20 == 0 && c instanceof net.minecraft.world.entity.Mob m) m.getNavigation().moveTo(goal.getX() + 0.5, goal.getY(), goal.getZ() + 0.5, 1.0);
            if (c != null && c.blockPosition().distSqr(goal) <= 16) got[0][at[0]] = true;
            if (s.d().blockPosition().distSqr(goal) <= 16) got[1][at[0]] = true;
        });
        t.onEachTick(() -> {
            if (at[0] < LEAVE.length) return;
            at[0] = Integer.MAX_VALUE / 2;
            delete(s.c());
            StringBuilder bad = new StringBuilder();
            for (int i = 0; i < LEAVE.length; i++) if (got[0][i] && !got[1][i]) bad.append(' ').append(i);
            if (bad.length() == 0) t.succeed(); else t.fail("the citizen got out but the drekki did not:" + bad);
        });
    }
    // ---- pets --------------------------------------------------------------------------------------------------------

    /** idle citizens along her courier's and guard's ways (her lanes by the farm, the tower, the town hall, the cowboy
     *  ring and the warehouse) */
    static final BlockPos[] PETTERS = {rel(3740, 72, -1880), rel(3725, 72, -1885), rel(3705, 71, -1890), rel(3690, 70, -1900),
        rel(3710, 71, -1868), rel(3700, 71, -1905)};
    static final int PET_WALKS = 8;

    /**
     * Citizens pet her guard on its patrol (0.11.7): 24 idle citizens along her patrol, the guard on its manual patrol, at
     * 20 ticks a second (the citizens' and the drekki's plans are made off the server thread, in real time). The
     * citizens' rest after a pet is cut to 10 s; each finds, walks and pets on its own. 8 pets, at most one walk given up.
     * Measured on this scene (the probe, 10 minutes, 24 citizens): 0.11.6 (the guard never stopped) 10 pets in 16 walks, 6
     * given up, the citizen 2.4 to 3.9 blocks behind a guard that kept walking; with the fix 15 of 15; 0.11.5 23 of 23.
     */
    @GameTest(template = "haven_colony", timeoutTicks = 20_000, batch = "haven_pets")
    public static void citizensPetHerGuardOnPatrol(GameTestHelper t) {
        if (skipped(t, "citizensPetHerGuardOnPatrol") || ColonyJobTests.skip(t)) return;
        Scene s = scene(t, "HavenPets", false);
        WalkTestKit.alwaysDoze(s.d(), false);
        BlockPos[] pts = new BlockPos[PATROL.length];
        for (int i = 0; i < pts.length; i++) pts[i] = WalkTestKit.free(s.d(), t.absolutePos(PATROL[i]));
        WalkTestKit.patrol(s.warehouse(), pts);
        pets(t, s, null);
    }

    /** the same for her courier on pickup rounds to her six huts (0.11.7: every colony job's walk waits for a pet). In the
     *  measurement the courier was petted on 0.11.6 too (5 of 5): this guards the wait on a courier, not a 0.11.6 failure */
    @GameTest(template = "haven_colony", timeoutTicks = 20_000, batch = "haven_pets_courier")
    public static void citizensPetHerCourierOnRounds(GameTestHelper t) {
        if (skipped(t, "citizensPetHerCourierOnRounds") || ColonyJobTests.skip(t)) return;
        Scene s = scene(t, "HavenPetsC", true);
        int[] round = {0};
        pets(t, s, () -> {
            if (t.getTick() % 20 != 0 || ColonyTestKit.queued((com.minecolonies.api.colony.buildings.IBuilding) s.warehouse()) != 0) return;
            var wh = ColonyTestKit.items(s.warehouse());
            for (int i = 0; i < wh.getSlots(); i++) if (wh.getStackInSlot(i).is(Items.COBBLESTONE)) wh.extractItem(i, 64, false);
            Object home = s.homes()[round[0]++ % s.homes().length];
            net.neoforged.neoforge.items.ItemHandlerHelper.insertItemStacked(ColonyTestKit.items(home), new ItemStack(Items.COBBLESTONE, 16), false);
            ColonyTestKit.pickup(home);
        });
    }

    /** 24 idle citizens along her lanes, 20 ticks a second, until 8 pets with at most one walk given up (a citizen whose
     *  own way is blocked: 2026-12-11, one stuck 4.9 blocks off a waiting courier). Ends the test */
    static void pets(GameTestHelper t, Scene s, Runnable each) {
        t.getLevel().getServer().tickRateManager().stopSprinting();
        Object[] cs = new Object[PETTERS.length * 4];
        for (int i = 0; i < cs.length; i++)
            cs[i] = ColonyTestKit.citizen((com.minecolonies.api.colony.IColony) s.c(), t.getLevel(), WalkTestKit.free(s.d(), t.absolutePos(PETTERS[i % PETTERS.length].offset(i / PETTERS.length, 0, 0))));
        int pets0 = ColonyTestKit.pets(), giveUps0 = ColonyTestKit.giveUps();
        ColonyTestKit.petRest(200);
        long[] last = {System.nanoTime()};
        boolean[] ended = {false};
        t.onEachTick(() -> {
            if (ended[0]) return;
            long now = System.nanoTime(), wait = 50_000_000L - (now - last[0]);  /* 20 ticks a second */
            if (wait > 0) java.util.concurrent.locks.LockSupport.parkNanos(wait);
            last[0] = System.nanoTime();
            t.getLevel().setDayTime(1000);
            for (Object c : cs) ColonyTestKit.fed(c);
            if (each != null) each.run();
            int pets = ColonyTestKit.pets() - pets0, giveUps = ColonyTestKit.giveUps() - giveUps0;
            if (giveUps > 1 || pets >= PET_WALKS || t.getTick() > 18_000) {
                ended[0] = true;
                ColonyTestKit.petRest(-1);
                LOG.info("[haven scene] pets ({}): {} pets, {} given up{}", s.p().getGameProfile().getName(), pets, giveUps, giveUps > 0 ? " (" + ColonyTestKit.lastGiveUp() + ")" : "");
                delete(s.c());
                if (giveUps > 1) t.fail(giveUps + " citizens gave up their walk to pet the drekki after " + pets + " pets, the last: " + ColonyTestKit.lastGiveUp());
                else if (pets < PET_WALKS) t.fail("only " + pets + " pets in 15 minutes");
                else t.succeed();
            }
        });
    }
    // ---- standing where the job wants it -----------------------------------------------------------------------------

    static final int STAND_TICKS = 6000;

    /**
     * A guard at task GUARD by her tower, its guard position the spot hers stands on (3702 70 -1904), 24 idle citizens
     * about: it stays within 5 blocks of it (its reach of 3 and a nudge) for 5 minutes. 0.11.6: MineColonies' stuck handler sent it off on 20-40 block walks (222 block changes in
     * 5 minutes; 0.11.5: 12).
     */
    @GameTest(template = "haven_colony", timeoutTicks = STAND_TICKS + 1000, batch = "haven_stand_guard")
    public static void herGuardStaysAtItsGuardPosition(GameTestHelper t) {
        if (skipped(t, "herGuardStaysAtItsGuardPosition") || ColonyJobTests.skip(t)) return;
        Scene s = scene(t, "HavenStandG", false);
        WalkTestKit.alwaysDoze(s.d(), false);
        BlockPos post = t.absolutePos(rel(3702, 70, -1904));
        WalkTestKit.guardAt(s.warehouse(), post);
        stands(t, s, "guard", post, 5);  /* its reach of 3, and a citizen's nudge before it walks back */
    }

    /** a courier with no request waits by her warehouse (within its waiting reach of 6) for 5 minutes, her citizens about */
    @GameTest(template = "haven_colony", timeoutTicks = STAND_TICKS + 1000, batch = "haven_stand_courier")
    public static void herIdleCourierWaitsByTheWarehouse(GameTestHelper t) {
        if (skipped(t, "herIdleCourierWaitsByTheWarehouse") || ColonyJobTests.skip(t)) return;
        Scene s = scene(t, "HavenStandC", true);
        stands(t, s, "courier", s.warehousePos(), 7);
    }

    /** after 30 s to settle, 5 minutes within {@code within} blocks of the spot; the block changes are logged. Ends the test */
    static void stands(GameTestHelper t, Scene s, String label, BlockPos spot, int within) {
        /* her citizens about: 24 idle ones along her lanes (they pass, push and pet it, as in her colony) */
        Object[] cs = new Object[PETTERS.length * 4];
        for (int i = 0; i < cs.length; i++)
            cs[i] = ColonyTestKit.citizen((com.minecolonies.api.colony.IColony) s.c(), t.getLevel(), WalkTestKit.free(s.d(), t.absolutePos(PETTERS[i % PETTERS.length].offset(i / PETTERS.length, 0, 0))));
        int[] n = {0}, changes = {0};
        double[] far = {0};
        BlockPos[] last = {null};
        t.onEachTick(() -> {
            if (n[0] < 0) return;
            n[0]++;
            t.getLevel().setDayTime(1000);
            for (Object c : cs) ColonyTestKit.fed(c);
            if (n[0] < 600) return;
            DrekkiEntity d = s.d();
            if (!d.blockPosition().equals(last[0])) { if (last[0] != null) changes[0]++; last[0] = d.blockPosition(); }
            far[0] = Math.max(far[0], Math.sqrt(d.blockPosition().distSqr(spot)));
            if (n[0] >= 600 + STAND_TICKS) {
                n[0] = -1;
                LOG.info("[haven scene] {} standing: {} block changes in 5 minutes, farthest {} blocks from its spot", label, changes[0], String.format("%.1f", far[0]));
                delete(s.c());
                if (far[0] > within) t.fail("the " + label + " left its spot: " + String.format("%.1f", far[0]) + " blocks away (" + changes[0] + " block changes)");
                else t.succeed();
            }
        });
    }
}
