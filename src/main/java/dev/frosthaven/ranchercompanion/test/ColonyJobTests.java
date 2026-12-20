package dev.frosthaven.ranchercompanion.test;

import dev.frosthaven.ranchercompanion.RancherCompanion;
import dev.frosthaven.ranchercompanion.compat.minecolonies.ColonyTestKit;
import dev.frosthaven.ranchercompanion.compat.minecolonies.WalkTestKit;
import dev.frosthaven.ranchercompanion.entity.DrekkiEntity;
import dev.frosthaven.ranchercompanion.look.Diet;
import dev.frosthaven.ranchercompanion.life.Life;
import dev.frosthaven.ranchercompanion.look.Astral;
import dev.frosthaven.ranchercompanion.ranch.ColonyRules;
import dev.frosthaven.ranchercompanion.ranch.Ranch;
import dev.frosthaven.ranchercompanion.ranch.Roster;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** Colony jobs in a colony made through MineColonies' API (spec, MineColonies jobs). Their own namespace, run by
 *  {@code runGameTestServer -PcolonyTests} with MineColonies in run/mods; fake players, which MineColonies sends nothing */
@GameTestHolder("rancher_colonies")
@PrefixGameTestTemplate(false)
public final class ColonyJobTests {
    private ColonyJobTests() {}

    static boolean skip(GameTestHelper t) {
        if (ModList.get().isLoaded("minecolonies") && ColonyTestKit.on()) {
            ColonyTestKit.clearStale(t.getLevel().getServer());
            t.testInfo.addListener(new CleanUpOnFail());
            return false;
        }
        t.succeed();
        return true;
    }

    /** a test cleans up its colony only when it passes: a failed one's colony goes here, so it cannot fail its neighbors */
    private static final class CleanUpOnFail implements net.minecraft.gametest.framework.GameTestListener {
        @Override public void testFailed(net.minecraft.gametest.framework.GameTestInfo info, net.minecraft.gametest.framework.GameTestRunner runner) {
            int n = ColonyTestKit.deleteIn(info.getLevel(), info.getStructureBounds().inflate(1));
            org.slf4j.LoggerFactory.getLogger("colony tests").info("[colony tests] {} failed: {} colony(ies) of its plot deleted", info.getTestName(), n);
        }
        @Override public void testStructureLoaded(net.minecraft.gametest.framework.GameTestInfo info) {}
        @Override public void testPassed(net.minecraft.gametest.framework.GameTestInfo info, net.minecraft.gametest.framework.GameTestRunner runner) {}
        @Override public void testAddedForRerun(net.minecraft.gametest.framework.GameTestInfo a, net.minecraft.gametest.framework.GameTestInfo b, net.minecraft.gametest.framework.GameTestRunner runner) {}
    }

    /** a test player MineColonies leaves alone (a fake player never logs in) */
    static ServerPlayer player(GameTestHelper t, String name) {
        var p = net.neoforged.neoforge.common.util.FakePlayerFactory.get(t.getLevel(),
            new com.mojang.authlib.GameProfile(java.util.UUID.randomUUID(), name));  /* new each run: the test world's roster is kept between runs */
        p.moveTo(t.absoluteVec(LifeTests.H.offset(2, 0, 2).getCenter()));
        p.setGameMode(net.minecraft.world.level.GameType.SURVIVAL);
        return p;
    }

    /** a second player's drekki: hatched at their own hatchery (the first player's refuses them), out, beside the hut */
    static DrekkiEntity theirs(GameTestHelper t, ServerPlayer q, int astral, BlockPos near) {
        BlockPos hRel = new BlockPos(9, 1, 3), h = t.absolutePos(hRel);
        t.setBlock(hRel, dev.frosthaven.ranchercompanion.block.DrekkiBlocks.HATCHERY.get());
        q.moveTo(t.absoluteVec(hRel.offset(1, 0, 1).getCenter()));
        dev.frosthaven.ranchercompanion.ranch.Nest.putEgg(q, h, dev.frosthaven.ranchercompanion.item.CreativeEggItem.egg(4));
        dev.frosthaven.ranchercompanion.ranch.Nest.hatch(q, h);
        var list = t.getLevel().getEntitiesOfClass(DrekkiEntity.class, new net.minecraft.world.phys.AABB(h).inflate(12), x -> q.getUUID().equals(x.owner()));
        if (list.isEmpty()) throw new net.minecraft.gametest.framework.GameTestAssertException("the second player's drekki did not hatch");
        DrekkiEntity d = list.get(0);
        Ranch.act(q, h, Ranch.Action.CHECK_OUT, d.drekkiId());
        Roster r = Ranch.roster(t.getLevel().getServer());
        r.setBase(r.get(d.drekkiId()), Roster.at(t.getLevel(), t.absolutePos(LifeTests.H)));  /* its home the colony's Drekki Stable */
        d.setLook(3, d.line(), d.diet(), astral, d.horn());
        BlockPos at = t.absolutePos(near);
        d.moveTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5);
        return d;
    }

    /** a Mature with a night eye, out with the player beside the hut */
    static DrekkiEntity mature(GameTestHelper t, ServerPlayer p, int astral, BlockPos near) {
        DrekkiEntity d = CombatTests.out(t, p, 3, Diet.RAW, Life.Stance.PASSIVE);
        d.setLook(3, d.line(), d.diet(), astral, d.horn());
        BlockPos at = t.absolutePos(near);
        d.moveTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5);
        return d;
    }

    @GameTest(template = "floor", timeoutTicks = 200)
    public static void aColonyGuardIsHiredByTheRules(GameTestHelper t) {
        if (skip(t)) return;
        var l = t.getLevel();
        ServerPlayer p = player(t, "Keeper");
        BlockPos towerRel = new BlockPos(1, 1, 11), tower = t.absolutePos(towerRel);
        DrekkiEntity d = mature(t, p, Astral.LUNAR, towerRel.offset(2, 0, 0));  /* the stable first: its floor is y 0 */
        var c = ColonyTestKit.colony(l, t.absolutePos(new BlockPos(1, 1, 1)), p);
        try {
            var b = ColonyTestKit.guardTower(l, c, tower, 1);
            Roster.Entry e = Ranch.roster(l.getServer()).get(d.drekkiId());
            t.assertTrue(e.where == Roster.Where.OUT && d.move() == 1, "out with the player: " + e.where + " move " + d.move());
            /* its home a plain hatchery: no colony job (Part 2: only a Drekki Stable's drekki) */
            ColonyTestKit.hire(p, tower, d);
            t.assertTrue(e.where == Roster.Where.OUT && ColonyTestKit.why(p, tower, d).contains("not_from_stable"), "a plain hatchery's drekki: no hire (" + ColonyTestKit.why(p, tower, d) + ")");
            stable(t, c);  /* its hatchery becomes the colony's Drekki Stable */
            String why = ColonyTestKit.why(p, tower, d);
            ColonyTestKit.hire(p, tower, d);
            t.assertTrue(e.where == Roster.Where.WORK && e.role == ColonyRules.GUARD && e.colony == c.getID(), "hired as a guard: " + e.where + " role " + e.role + " (" + why + ")");
            t.assertTrue(d.atColonyWork() && ColonyRules.guarding(d), "at colony work, guarding");
            t.succeed();
        } catch (RuntimeException ex) { org.slf4j.LoggerFactory.getLogger("colony tests").error("failed", ex); throw ex; }
        finally { ColonyTestKit.delete(c); }
    }

    // ---- a colony to work in ------------------------------------------------------------------------------------------

    /** a stable for the player's drekki, then a colony of {@code built} level-1 buildings (town hall, the hut, homes) */
    record Colony(com.minecolonies.api.colony.IColony c, com.minecolonies.api.colony.buildings.IBuilding hut, BlockPos hutPos, DrekkiEntity d, ServerPlayer p) {}

    static final BlockPos HUT = new BlockPos(1, 1, 11), BESIDE = HUT.offset(2, 0, 0);
    static final BlockPos[] HOMES = {new BlockPos(11, 1, 1), new BlockPos(11, 1, 5), new BlockPos(11, 1, 9), new BlockPos(11, 1, 12), new BlockPos(5, 1, 12),
        new BlockPos(8, 1, 12), new BlockPos(1, 1, 5), new BlockPos(1, 1, 8)};

    /** the stable's hut; the hatchery at LifeTests.H (where mature() hatches) becomes its hatchery */
    static final BlockPos STABLE_HUT = new BlockPos(9, 1, 7);

    /** the colony's Drekki Stable at level 1 around the test's hatchery (Part 2: only its drekki take colony jobs) */
    static Object stable(GameTestHelper t, Object colony) {
        return dev.frosthaven.ranchercompanion.compat.minecolonies.stable.StableTestKit.stable(t.getLevel(), colony, t.absolutePos(STABLE_HUT), 1,
            t.absolutePos(LifeTests.H), java.util.List.of());
    }

    static Colony colony(GameTestHelper t, String name, int astral, int stage, boolean warehouse, int built) {
        ServerPlayer p = player(t, name);
        DrekkiEntity d = mature(t, p, astral, BESIDE);
        if (stage != 3) d.setLook(stage, d.line(), d.diet(), d.astral(), d.horn());
        var l = t.getLevel();
        var c = ColonyTestKit.colony(l, t.absolutePos(new BlockPos(1, 1, 1)), p);
        BlockPos hutPos = t.absolutePos(HUT);
        var hut = warehouse ? ColonyTestKit.warehouse(l, c, hutPos, 1) : ColonyTestKit.guardTower(l, c, hutPos, 1);
        if (warehouse) ColonyTestKit.courierBag(d);  /* a courier carries in its bag */
        for (int i = 0; i < built - 2; i++) ColonyTestKit.home(l, c, t.absolutePos(HOMES[i]), 1);
        stable(t, c);
        return new Colony(c, hut, hutPos, d, p);
    }

    static Roster.Entry entry(GameTestHelper t, DrekkiEntity d) { return Ranch.roster(t.getLevel().getServer()).get(d.drekkiId()); }

    static void done(GameTestHelper t, Colony k) {
        ColonyTestKit.delete(k.c());
        /* 0.11.6: a working drekki walks with MineColonies' navigation; the JobWalker fallback is not used */
        String f = WalkTestKit.takeFallback();
        boolean off = k.d().atColonyWork() && !k.d().ownWalkForTests && !WalkTestKit.minecoloniesNav(k.d());
        org.slf4j.LoggerFactory.getLogger("colony nav").info("[colony nav] {}: MineColonies' navigation {}, fallback used {}", k.p().getGameProfile().getName(),
            k.d().atColonyWork() ? (off ? "NO" : "yes") : "(not at work)", f.isEmpty() ? "0 times" : f);
        t.assertTrue(!off, "at work on MineColonies' navigation: " + k.d().getNavigation().getClass().getSimpleName());
        if (!k.d().ownWalkForTests) t.assertTrue(f.isEmpty(), "the JobWalker fallback was not used: " + f);
    }

    // ---- rules --------------------------------------------------------------------------------------------------------

    @GameTest(template = "floor", timeoutTicks = 200, batch = "colony_eyes")
    public static void onlyTheRightStageAndEyesAreHired(GameTestHelper t) {
        if (skip(t)) return;
        Colony k = colony(t, "Eyes", Astral.SOLAR, 3, false, 5);
        try {
            ColonyTestKit.hire(k.p(), k.hutPos(), k.d());
            t.assertTrue(entry(t, k.d()).where == Roster.Where.OUT, "a Solar Mature cannot guard");
            k.d().setLook(3, k.d().line(), k.d().diet(), Astral.SOLAR, k.d().horn());
            k.d().setLook(2, k.d().line(), k.d().diet(), Astral.LUNAR, k.d().horn());
            ColonyTestKit.hire(k.p(), k.hutPos(), k.d());
            t.assertTrue(entry(t, k.d()).where == Roster.Where.OUT, "a Lunar Fledgling cannot guard");
            k.d().setLook(3, k.d().line(), k.d().diet(), Astral.SOLAR, k.d().horn());
            setSecondEye(k.d(), Astral.DEEP);
            ColonyTestKit.hire(k.p(), k.hutPos(), k.d());
            t.assertTrue(entry(t, k.d()).where == Roster.Where.WORK, "a Mature Solar with a second Deep eye guards (any eye)");
            t.succeed();
        } finally { done(t, k); }
    }

    static void setSecondEye(DrekkiEntity d, int a2) { d.setAstral2(a2); }

    @GameTest(template = "floor", timeoutTicks = 200, batch = "colony_courier_rules")
    public static void aDaytimeFledglingCarriesAndANightOneDoesNot(GameTestHelper t) {
        if (skip(t)) return;
        Colony k = colony(t, "Carrier", Astral.LUNAR, 2, true, 5);
        try {
            ColonyTestKit.hire(k.p(), k.hutPos(), k.d());
            t.assertTrue(entry(t, k.d()).where == Roster.Where.OUT, "a Lunar cannot carry");
            k.d().setLook(1, k.d().line(), k.d().diet(), Astral.SOLAR, k.d().horn());
            ColonyTestKit.hire(k.p(), k.hutPos(), k.d());
            t.assertTrue(entry(t, k.d()).where == Roster.Where.OUT, "a pup takes no job");
            k.d().setLook(2, k.d().line(), k.d().diet(), Astral.DORMANT, k.d().horn());
            ColonyTestKit.hire(k.p(), k.hutPos(), k.d());
            Roster.Entry e = entry(t, k.d());
            t.assertTrue(e.where == Roster.Where.WORK && e.role == ColonyRules.COURIER, "a Dormant-eyed Fledgling carries");
            t.assertTrue(ColonyTestKit.services(k.hut()) == 2, "the warehouse has the drekki courier services: " + ColonyTestKit.services(k.hut()));
            t.succeed();
        } finally { done(t, k); }
    }

    @GameTest(template = "floor", timeoutTicks = 200, batch = "colony_caps")
    public static void theHutCapAndTheReachHold(GameTestHelper t) {
        if (skip(t)) return;
        Colony k = colony(t, "Caps", Astral.LUNAR, 3, false, 10);
        try {
            BlockPos far = t.absolutePos(HUT.offset(8, 0, -6));
            k.d().moveTo(far.getX() + 0.5, far.getY(), far.getZ() + 0.5);
            ColonyTestKit.hire(k.p(), k.hutPos(), k.d());
            t.assertTrue(entry(t, k.d()).where == Roster.Where.OUT, "8 blocks from the hut block: no hire");
            BlockPos near = t.absolutePos(BESIDE);
            k.d().moveTo(near.getX() + 0.5, near.getY(), near.getZ() + 0.5);
            ColonyTestKit.hire(k.p(), k.hutPos(), k.d());
            t.assertTrue(entry(t, k.d()).where == Roster.Where.WORK, "beside it: hired");
            /* a second guard (another player's) at the same tower: a guard tower holds one, the colony two (10 built) */
            ServerPlayer q = player(t, "Second");
            ColonyTestKit.rank(k.c(), q, "officer");
            DrekkiEntity d2 = theirs(t, q, Astral.LUNAR, BESIDE.offset(0, 0, -1));
            ColonyTestKit.hire(q, k.hutPos(), d2);
            t.assertTrue(entry(t, d2).where == Roster.Where.OUT, "a guard tower holds one drekki");
            t.succeed();
        } finally { done(t, k); }
    }

    @GameTest(template = "floor", timeoutTicks = 200, batch = "colony_ranks")
    public static void ranksThatManageHutsHireAndDismissAnyone(GameTestHelper t) {
        if (skip(t)) return;
        Colony k = colony(t, "Owner", Astral.LUNAR, 3, false, 5);
        try {
            ServerPlayer stranger = player(t, "Stranger");
            DrekkiEntity theirs = theirs(t, stranger, Astral.LUNAR, BESIDE.offset(0, 0, -1));
            ColonyTestKit.hire(stranger, k.hutPos(), theirs);
            t.assertTrue(entry(t, theirs).where == Roster.Where.OUT, "not a member: no hire");
            ColonyTestKit.rank(k.c(), stranger, "friend");
            ColonyTestKit.hire(stranger, k.hutPos(), theirs);
            t.assertTrue(entry(t, theirs).where == Roster.Where.OUT, "a Friend cannot manage huts");
            ColonyTestKit.hire(k.p(), k.hutPos(), k.d());
            Roster.Entry e = entry(t, k.d());
            t.assertTrue(e.where == Roster.Where.WORK, "the owner hires");
            ColonyTestKit.dismiss(stranger, k.hutPos(), e.id);
            t.assertTrue(e.where == Roster.Where.WORK, "a Friend cannot dismiss");
            ColonyTestKit.rank(k.c(), stranger, "officer");
            ColonyTestKit.dismiss(stranger, k.hutPos(), e.id);
            t.assertTrue(e.where == Roster.Where.HOME && e.role == 0 && e.colony == 0, "an Officer dismisses the owner's drekki: home, job cleared (" + e.where + ")");
            t.succeed();
        } finally { done(t, k); }
    }

    // ---- guards ------------------------------------------------------------------------------------------------------

    @GameTest(template = "floor", timeoutTicks = 300, batch = "colony_fight")
    public static void aGuardFightsMonstersAndNeverPlayers(GameTestHelper t) {
        if (skip(t)) return;
        Colony k = colony(t, "Fighter", Astral.LUNAR, 3, false, 5);
        ColonyTestKit.hire(k.p(), k.hutPos(), k.d());
        var zombie = CombatTests.zombie(t, BESIDE.offset(0, 0, -3));
        t.assertFalse(ColonyTestKit.guardFair(k.d(), k.p()), "never a player");
        t.assertTrue(ColonyTestKit.guardFair(k.d(), zombie), "a husk is a monster to the colony (" + ColonyTestKit.monsters(zombie) + ")");
        t.succeedWhen(() -> {
            t.assertTrue(k.d().getTarget() == zombie || !zombie.isAlive(), "the guard takes the husk on: " + k.d().getTarget());
            t.assertTrue(entry(t, k.d()).where == Roster.Where.WORK, "still at work (not sent home off a seat)");
            done(t, k);
        });
    }

    // ---- the sweep ------------------------------------------------------------------------------------------------------

    @GameTest(template = "floor", timeoutTicks = 200, batch = "colony_sweep")
    public static void theSweepEndsJobsThatNoLongerHold(GameTestHelper t) {
        if (skip(t)) return;
        Colony k = colony(t, "Sweep", Astral.LUNAR, 3, false, 5);
        try {
            var s = t.getLevel().getServer();
            ColonyTestKit.hire(k.p(), k.hutPos(), k.d());
            Roster.Entry e = entry(t, k.d());
            /* its eyes change: no night eye, no guard */
            k.d().setLook(3, k.d().line(), k.d().diet(), Astral.SOLAR, k.d().horn());
            ColonyTestKit.sweepLater(s);
            t.assertTrue(e.where == Roster.Where.HOME, "Solar now: dismissed home (" + e.where + ")");
            t.assertTrue(dev.frosthaven.ranchercompanion.ranch.Notices.waiting(s, k.p().getUUID()) >= 1, "its owner hears why (kept for a fake player, who is never online)");
            t.succeed();
        } finally { done(t, k); }
    }

    @GameTest(template = "floor", timeoutTicks = 200, batch = "colony_hut_gone")
    public static void aRemovedHutSendsItsDrekkiHome(GameTestHelper t) {
        if (skip(t)) return;
        Colony k = colony(t, "HutGone", Astral.LUNAR, 3, false, 5);
        try {
            ColonyTestKit.hire(k.p(), k.hutPos(), k.d());
            Roster.Entry e = entry(t, k.d());
            ColonyTestKit.removeHut(k.c(), k.hut());
            ColonyTestKit.sweepNow(t.getLevel().getServer());
            t.assertTrue(e.where == Roster.Where.WORK, "within the grace (a hut picked up to move it): still at work");
            ColonyTestKit.sweepLater(t.getLevel().getServer());
            t.assertTrue(e.where == Roster.Where.HOME, "the hut gone past the grace: home (" + e.where + ")");
            t.succeed();
        } finally { done(t, k); }
    }

    @GameTest(template = "floor", timeoutTicks = 200, batch = "colony_deleted")
    public static void aDeletedColonySendsItsDrekkiHome(GameTestHelper t) {
        if (skip(t)) return;
        Colony k = colony(t, "Deleted", Astral.LUNAR, 3, false, 5);
        ColonyTestKit.hire(k.p(), k.hutPos(), k.d());
        Roster.Entry e = entry(t, k.d());
        ColonyTestKit.delete(k.c());
        ColonyTestKit.sweepLater(t.getLevel().getServer());
        /* its home was the colony's Drekki Stable, gone with the colony: No hatchery (Part 2: Removal) */
        t.assertTrue(e.where == Roster.Where.NONE && e.role == 0, "colony deleted: off the job, at No hatchery (" + e.where + ")");
        t.succeed();
    }

    // ---- couriers ----------------------------------------------------------------------------------------------------

    @GameTest(template = "floor", timeoutTicks = 900, batch = "colony_deliver")
    public static void aDrekkiCourierDeliversARequest(GameTestHelper t) {
        if (skip(t)) return;
        t.getLevel().setDayTime(1000);
        Colony k = colony(t, "Deliver", Astral.SOLAR, 3, true, 5);
        ColonyTestKit.hire(k.p(), k.hutPos(), k.d());
        Object home = ColonyTestKit.building(k.c(), t.absolutePos(HOMES[0]));
        net.neoforged.neoforge.items.ItemHandlerHelper.insertItemStacked(ColonyTestKit.items(k.hut()), new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.BREAD, 8), false);
        Object token = ColonyTestKit.deliver(k.c(), k.hut(), home, new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.BREAD, 8));
        t.assertTrue(ColonyTestKit.ours(k.c(), token), "no citizen couriers: the drekki courier service takes it (" + ColonyTestKit.state(k.c(), token) + ")");
        t.assertTrue(ColonyTestKit.queueAfterReload(k.hut(), t.getLevel().registryAccess()) == 1, "the queued request survives a save and load");
        t.succeedWhen(() -> {
            t.assertTrue(ColonyTestKit.count(home, net.minecraft.world.item.Items.BREAD) == 8, "the home has the bread (" + ColonyTestKit.count(home, net.minecraft.world.item.Items.BREAD) + "), request " + ColonyTestKit.state(k.c(), token));
            t.assertTrue(ColonyTestKit.inBag(k.d(), net.minecraft.world.item.Items.BREAD) == 0, "nothing left in its bag");
            t.assertTrue(ColonyTestKit.queued(k.hut()) == 0, "the queue is empty");
            done(t, k);
        });
    }

    @GameTest(template = "floor", timeoutTicks = 900, batch = "colony_pickup")
    public static void aDrekkiCourierPicksUpFromAHut(GameTestHelper t) {
        if (skip(t)) return;
        t.getLevel().setDayTime(1000);
        Colony k = colony(t, "Pickup", Astral.SOLAR, 3, true, 5);
        ColonyTestKit.hire(k.p(), k.hutPos(), k.d());
        Object home = ColonyTestKit.building(k.c(), t.absolutePos(HOMES[1]));
        net.neoforged.neoforge.items.ItemHandlerHelper.insertItemStacked(ColonyTestKit.items(home), new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.COBBLESTONE, 32), false);
        t.assertTrue(ColonyTestKit.pickup(home), "the home asks for a pickup");
        t.succeedWhen(() -> {
            t.assertTrue(ColonyTestKit.count(k.hut(), net.minecraft.world.item.Items.COBBLESTONE) == 32, "the warehouse has the cobblestone (" + ColonyTestKit.count(k.hut(), net.minecraft.world.item.Items.COBBLESTONE) + ")");
            t.assertTrue(ColonyTestKit.count(home, net.minecraft.world.item.Items.COBBLESTONE) == 0, "taken from the home");
            done(t, k);
        });
    }

    @GameTest(template = "floor", timeoutTicks = 200, batch = "colony_release")
    public static void dismissingTheLastCourierHandsItsRequestsBack(GameTestHelper t) {
        if (skip(t)) return;
        Colony k = colony(t, "Release", Astral.SOLAR, 3, true, 5);
        ColonyTestKit.night(k.d());  /* night: the courier sleeps, the request waits in its queue */
        try {
            ColonyTestKit.hire(k.p(), k.hutPos(), k.d());
            Object home = ColonyTestKit.building(k.c(), t.absolutePos(HOMES[0]));
            Object token = ColonyTestKit.deliver(k.c(), k.hut(), home, new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.BREAD, 4));
            t.assertTrue(ColonyTestKit.ours(k.c(), token) && ColonyTestKit.queued(k.hut()) == 1, "queued with the drekki service");
            Roster.Entry e = entry(t, k.d());
            ColonyTestKit.dismiss(k.p(), k.hutPos(), e.id);
            t.assertTrue(ColonyTestKit.queued(k.hut()) == 0, "the queue is handed back");
            t.assertFalse(ColonyTestKit.ours(k.c(), token), "the request is no longer the drekki service's (" + ColonyTestKit.state(k.c(), token) + ")");
            t.succeed();
        } finally { done(t, k); }
    }

    /** a hungry guard eats from its hatchery's troughs (Shane, 2026-12-04: guards starved), and its owner feeds it by hand
     *  at work with a plain click */
    @GameTest(template = "floor", timeoutTicks = 600, batch = "colony_food_home")
    public static void aHungryGuardEatsFromHomeAndFromItsOwnersHand(GameTestHelper t) {
        if (skip(t)) return;
        t.getLevel().setDayTime(1000);
        Colony k = colony(t, "Starved", Astral.LUNAR, 3, false, 5);
        ColonyTestKit.hire(k.p(), k.hutPos(), k.d());
        t.assertTrue(entry(t, k.d()).where == Roster.Where.WORK, "hired");
        k.d().life.food = 0;
        k.d().syncLife();
        var beef = new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.BEEF, 4);
        k.p().setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, beef.copy());
        var ev = new net.neoforged.neoforge.event.entity.player.PlayerInteractEvent.EntityInteractSpecific(k.p(), net.minecraft.world.InteractionHand.MAIN_HAND, k.d(), net.minecraft.world.phys.Vec3.ZERO);
        dev.frosthaven.ranchercompanion.entity.DrekkiInteract.onEntityInteractSpecific(ev);
        t.assertTrue(ev.isCanceled() && k.p().getMainHandItem().getCount() == 3 && k.d().life.food > 0, "a plain click with beef fed it: hand "
            + k.p().getMainHandItem().getCount() + ", food " + k.d().life.food);
        k.p().setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.NAME_TAG));
        var plain = new net.neoforged.neoforge.event.entity.player.PlayerInteractEvent.EntityInteractSpecific(k.p(), net.minecraft.world.InteractionHand.MAIN_HAND, k.d(), net.minecraft.world.phys.Vec3.ZERO);
        dev.frosthaven.ranchercompanion.entity.DrekkiInteract.onEntityInteractSpecific(plain);
        t.assertFalse(plain.isCanceled(), "a plain click with a name tag keeps the tag's own use");
        k.d().life.food = 0;
        k.d().syncLife();
        BlockPos tr = LifeTests.trough(t, k.p(), beef.copy());
        t.succeedWhen(() -> {
            t.assertTrue(LifeTests.food(t, tr) < 4 && k.d().life.food > 0, "it ate beef from its hatchery's trough (" + LifeTests.food(t, tr) + " left, food " + k.d().life.food + ")");
            t.assertTrue(entry(t, k.d()).where == Roster.Where.WORK, "still at work");
            done(t, k);
        });
    }

    /** a hungry courier eats from the warehouse it works at before its hatchery's trough */
    @GameTest(template = "floor", timeoutTicks = 600, batch = "colony_food")
    public static void aHungryCourierEatsFromItsWarehouse(GameTestHelper t) {
        if (skip(t)) return;
        t.getLevel().setDayTime(1000);
        Colony k = colony(t, "Hungry", Astral.SOLAR, 3, true, 5);
        ColonyTestKit.hire(k.p(), k.hutPos(), k.d());
        var beef = new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.BEEF, 4);
        net.neoforged.neoforge.items.ItemHandlerHelper.insertItemStacked(ColonyTestKit.items(k.hut()), beef.copy(), false);
        BlockPos tr = LifeTests.trough(t, k.p(), beef.copy());
        k.d().life.food = 0;
        k.d().syncLife();
        t.succeedWhen(() -> {
            t.assertTrue(ColonyTestKit.count(k.hut(), net.minecraft.world.item.Items.BEEF) < 4 && k.d().life.food > 0, "it ate beef from its warehouse (" + ColonyTestKit.count(k.hut(), net.minecraft.world.item.Items.BEEF) + " left)");
            t.assertTrue(LifeTests.food(t, tr) == 4, "the trough at home is untouched: " + LifeTests.food(t, tr));
            done(t, k);
        });
    }

    /** a hungry guard eats from its own tower, not from a warehouse of the colony */
    @GameTest(template = "floor", timeoutTicks = 600, batch = "colony_food_tower")
    public static void aHungryGuardEatsFromItsTowerNotTheWarehouse(GameTestHelper t) {
        if (skip(t)) return;
        t.getLevel().setDayTime(1000);
        Colony k = colony(t, "Tower", Astral.LUNAR, 3, false, 5);
        Object store = ColonyTestKit.warehouse(t.getLevel(), k.c(), t.absolutePos(new BlockPos(1, 1, 2)), 1);
        ColonyTestKit.hire(k.p(), k.hutPos(), k.d());
        var beef = new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.BEEF, 4);
        net.neoforged.neoforge.items.ItemHandlerHelper.insertItemStacked(ColonyTestKit.items(store), beef.copy(), false);
        net.neoforged.neoforge.items.ItemHandlerHelper.insertItemStacked(ColonyTestKit.items(k.hut()), beef.copy(), false);
        k.d().life.food = 0;
        k.d().syncLife();
        t.succeedWhen(() -> {
            t.assertTrue(ColonyTestKit.count(k.hut(), net.minecraft.world.item.Items.BEEF) < 4 && k.d().life.food > 0, "it ate beef from its tower (" + ColonyTestKit.count(k.hut(), net.minecraft.world.item.Items.BEEF) + " left)");
            t.assertTrue(ColonyTestKit.count(store, net.minecraft.world.item.Items.BEEF) == 4, "the warehouse's beef is untouched: " + ColonyTestKit.count(store, net.minecraft.world.item.Items.BEEF));
            done(t, k);
        });
    }

    @GameTest(template = "floor", timeoutTicks = 600, batch = "colony_night")
    public static void aCourierSleepsOnBeddingByTheWarehouseAtNight(GameTestHelper t) {
        if (skip(t)) return;
        Colony k = colony(t, "Night", Astral.SOLAR, 3, true, 5);
        ColonyTestKit.night(k.d());  /* its night (the tests share one clock) */
        ColonyTestKit.hire(k.p(), k.hutPos(), k.d());  /* hired from the stable first: its hatchery goes next */
        /* the open stable beside the warehouse: its pen keeps to the building's corners, so bedding outside them is a
           courier's (Phase 3 review, finding 4; a wall round the hatchery hid that before) */
        BlockPos bedRel = HUT.offset(3, 0, -2), bed = t.absolutePos(bedRel);
        t.setBlock(bedRel, dev.frosthaven.ranchercompanion.block.DrekkiBlocks.STRAW_BEDDING.get());
        dev.frosthaven.ranchercompanion.trail.Trails.get(t.getLevel()).putBed(bed);
        dev.frosthaven.ranchercompanion.compat.minecolonies.stable.StableTestKit.corners(t.getLevel(), t.absolutePos(LifeTests.H), t.absolutePos(new BlockPos(5, 0, 5)), t.absolutePos(new BlockPos(10, 6, 8)));
        t.assertFalse(ColonyTestKit.inStablePen(t.getLevel(), t.absolutePos(LifeTests.H), bed), "bedding outside the stable's corners is not in its pen");
        t.succeedWhen(() -> {
            t.assertTrue(k.d().isSleepingLoop() && k.d().blockPosition().equals(bed), "asleep on the bedding by the warehouse (at " + k.d().blockPosition().toShortString() + ", sleeping " + k.d().isSleepingLoop() + "; " + ColonyTestKit.bedInfo(k.c(), t.getLevel(), k.hutPos(), bed) + "; " + ColonyTestKit.status(k.d()) + ")");
            done(t, k);
        });
    }

    /** under the cap, hired and dismissed twice: each time a clean start and nothing left behind (Shane, 2026-11-28) */
    @GameTest(template = "floor", timeoutTicks = 300, batch = "colony_again")
    public static void hiringAndDismissingAgainLeavesNothingBehind(GameTestHelper t) {
        if (skip(t)) return;
        Colony k = colony(t, "Again", Astral.SOLAR, 3, true, 5);
        try {
            Roster.Entry e = entry(t, k.d());
            for (int round = 1; round <= 2; round++) {
                BlockPos near = t.absolutePos(BESIDE);
                k.d().moveTo(near.getX() + 0.5, near.getY(), near.getZ() + 0.5);
                ColonyTestKit.hire(k.p(), k.hutPos(), k.d());
                t.assertTrue(e.where == Roster.Where.WORK && e.role == ColonyRules.COURIER && e.post != null, "round " + round + ": hired (" + e.where + ")");
                t.assertTrue(ColonyTestKit.services(k.hut()) == 2, "round " + round + ": two courier services, no more (" + ColonyTestKit.services(k.hut()) + ")");
                ColonyTestKit.dismiss(k.p(), k.hutPos(), e.id);
                t.assertTrue(e.where == Roster.Where.HOME && e.role == 0 && e.colony == 0 && e.post == null && e.hiredAt == 0 && e.cargo.isEmpty(),
                    "round " + round + ": home with no job left on its record (" + e.where + ", role " + e.role + ")");
                t.assertTrue(ColonyTestKit.queued(k.hut()) == 0, "round " + round + ": no queued request");
                /* home: out again with the player for the next round */
                Ranch.act(k.p(), Ranch.roster(t.getLevel().getServer()).get(e.id).home.pos(), Ranch.Action.CHECK_OUT, e.id);
                DrekkiEntity d = Ranch.liveOf(e.id);
                t.assertTrue(d != null && ColonyTestKit.leftovers(d).isEmpty(), "round " + round + ": nothing left on the drekki or in our maps (" + (d == null ? "not live" : ColonyTestKit.leftovers(d)) + ")");
                k = new Colony(k.c(), k.hut(), k.hutPos(), d, k.p());
            }
            t.assertTrue(dev.frosthaven.ranchercompanion.ranch.Ranch.roster(t.getLevel().getServer()).inColony(k.c().getID(), k.c().getDimension()).isEmpty(), "the colony has no drekki left");
            t.succeed();
        } finally { done(t, k); }
    }

    /** a stable that loses its level (no job slots): its drekki leave their jobs after the grace */
    @GameTest(template = "floor", timeoutTicks = 200, batch = "colony_shrink")
    public static void aStableWithNoSlotsSendsItsDrekkiHome(GameTestHelper t) {
        if (skip(t)) return;
        Colony k = colony(t, "Shrink", Astral.LUNAR, 3, false, 5);
        try {
            ColonyTestKit.hire(k.p(), k.hutPos(), k.d());
            Roster.Entry e = entry(t, k.d());
            t.assertTrue(e.where == Roster.Where.WORK, "hired");
            ((com.minecolonies.api.colony.buildings.IBuilding) ColonyTestKit.building(k.c(), t.absolutePos(STABLE_HUT))).setBuildingLevel(0);
            ColonyTestKit.sweepNow(t.getLevel().getServer());
            t.assertTrue(e.where == Roster.Where.WORK, "within the grace: still at work");
            ColonyTestKit.sweepLater(t.getLevel().getServer());
            t.assertTrue(e.where != Roster.Where.WORK, "its stable without slots past the grace: off the job (" + e.where + ")");
            t.succeed();
        } finally { done(t, k); }
    }

    /** a courier carries in its bag: none, or one with things in it, is refused; dismissed, its load stays in the bag */
    @GameTest(template = "floor", timeoutTicks = 200, batch = "colony_bag")
    public static void aCourierNeedsAnEmptyBagAndKeepsItsLoad(GameTestHelper t) {
        if (skip(t)) return;
        Colony k = colony(t, "Bag", Astral.SOLAR, 3, true, 5);
        try {
            Roster.Entry e = entry(t, k.d());
            k.d().setAccessory(net.minecraft.world.item.ItemStack.EMPTY);
            ColonyTestKit.hire(k.p(), k.hutPos(), k.d());
            t.assertTrue(e.where == Roster.Where.OUT, "no bag: no hire");
            ColonyTestKit.courierBag(k.d());
            ColonyTestKit.load(k.d(), new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.APPLE, 2));
            ColonyTestKit.hire(k.p(), k.hutPos(), k.d());
            t.assertTrue(e.where == Roster.Where.OUT, "a bag with things in it: no hire");
            ColonyTestKit.courierBag(k.d());  /* a fresh, empty one */
            ColonyTestKit.night(k.d());
            ColonyTestKit.hire(k.p(), k.hutPos(), k.d());
            t.assertTrue(e.where == Roster.Where.WORK, "an empty bag: hired");
            ColonyTestKit.load(k.d(), new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.BREAD, 3));
            ColonyTestKit.dismiss(k.p(), k.hutPos(), e.id);
            t.assertTrue(e.where == Roster.Where.HOME, "dismissed: home");
            var tag = e.save.getCompound("Accessory");
            var bag = net.minecraft.world.item.ItemStack.parseOptional(t.getLevel().registryAccess(), tag);
            var h = dev.frosthaven.ranchercompanion.item.Dyeing.storage(bag);
            int bread = 0;
            for (int i = 0; h != null && i < h.getSlots(); i++) if (h.getStackInSlot(i).is(net.minecraft.world.item.Items.BREAD)) bread += h.getStackInSlot(i).getCount();
            t.assertTrue(bread == 3, "its bread stays in its bag (" + bread + ")");
            t.succeed();
        } finally { done(t, k); }
    }

    @GameTest(template = "floor", timeoutTicks = 900, batch = "colony_old_warehouse")
    public static void anOlderWarehouseTakesTheServicesGently(GameTestHelper t) {
        if (skip(t)) return;
        t.getLevel().setDayTime(1000);
        Colony k = colony(t, "Older", Astral.SOLAR, 3, true, 5);
        int own = ColonyTestKit.allServices(k.hut()) - 2;
        ColonyTestKit.stripServices(k.c(), k.hut());
        t.assertTrue(ColonyTestKit.services(k.hut()) == 0 && ColonyTestKit.allServices(k.hut()) == own, "an older warehouse: its own " + own + " services, none of ours");
        ColonyTestKit.hire(k.p(), k.hutPos(), k.d());
        t.assertTrue(ColonyTestKit.services(k.hut()) == 2 && ColonyTestKit.allServices(k.hut()) == own + 2, "ours added, its own kept (" + ColonyTestKit.allServices(k.hut()) + ")");
        Object home = ColonyTestKit.building(k.c(), t.absolutePos(HOMES[0]));
        net.neoforged.neoforge.items.ItemHandlerHelper.insertItemStacked(ColonyTestKit.items(k.hut()), new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.BREAD, 5), false);
        Object token = ColonyTestKit.deliver(k.c(), k.hut(), home, new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.BREAD, 5));
        t.succeedWhen(() -> {
            t.assertTrue(ColonyTestKit.count(home, net.minecraft.world.item.Items.BREAD) == 5, "delivered (" + ColonyTestKit.state(k.c(), token) + ")");
            done(t, k);
        });
    }

    /** automatic patrol spots are dry ground inside the colony (Pom Pom was sent swimming and into a neighbor's base) */
    @GameTest(template = "floor", timeoutTicks = 200, batch = "colony_patrol")
    public static void patrolSpotsAreDryGroundInTheColony(GameTestHelper t) {
        if (skip(t)) return;
        Colony k = colony(t, "Patrol", Astral.LUNAR, 3, false, 5);
        try {
            /* a wide pool around the colony (the floor's own spots aside): most of its land is water */
            for (int x = -30; x <= 42; x++) for (int z = -30; z <= 42; z++)
                if (x < 0 || x > 12 || z < 0 || z > 12) t.setBlock(new BlockPos(x, 0, z), net.minecraft.world.level.block.Blocks.WATER);
            ColonyTestKit.hire(k.p(), k.hutPos(), k.d());
            String bad = ColonyTestKit.badPatrolSpots(k.d(), k.c(), k.hut(), 200);
            t.assertTrue(bad.isEmpty(), "every patrol spot dry and in the colony: " + bad);
            t.succeed();
        } finally { done(t, k); }
    }

    /** the Drekki Companions happiness line: 1.1 for one drekki at work; citizens pet a due drekki; a hired drekki's name
     *  always shows (its bloodline unnamed) and only on hover again once dismissed (Shane, 2026-11-28) */
    @GameTest(template = "floor", timeoutTicks = 600, batch = "colony_citizens")
    public static void citizensPetDrekkiAndAreHappierWithThem(GameTestHelper t) {
        if (skip(t)) return;
        t.getLevel().setDayTime(1000);
        Colony k = colony(t, "Citizens", Astral.LUNAR, 3, false, 5);
        k.d().setCustomName(null);
        t.assertFalse(k.d().shouldShowName(), "out with its owner: the name only on hover");
        ColonyTestKit.hire(k.p(), k.hutPos(), k.d());
        t.assertTrue(k.d().shouldShowName() && k.d().getName().getString().equals(dev.frosthaven.ranchercompanion.look.Lineage.of(k.d().line()).name()),
            "at work: its name always shows, its bloodline when unnamed (" + k.d().getName().getString() + ")");
        Object citizen = ColonyTestKit.citizen(k.c(), t.getLevel(), k.d().blockPosition().offset(1, 0, 0));
        ColonyTestKit.sweepNow(t.getLevel().getServer());
        double v = ColonyTestKit.drekkiHappiness(citizen);
        t.assertTrue(Math.abs(v - ColonyTestKit.expectedHappiness(1)) < 1e-6, "one drekki at work: Drekki Companions " + ColonyTestKit.expectedHappiness(1) + " (" + v + ")");
        long before = k.d().life.petUntil;
        ColonyTestKit.petDue(k.d());
        var reg = t.getLevel().registryAccess();
        int[] waits = {0};
        t.succeedWhen(() -> {
            if (waits[0]++ % 20 == 0) ColonyTestKit.petDue(k.d());
            ColonyTestKit.idle(citizen);  /* the citizen's AI is attached on its first ticks */
            t.assertTrue(k.d().life.petUntil > before, "a citizen pets it (Recently pet)");
            t.assertTrue(Math.abs(ColonyTestKit.petHappiness(citizen) - 1.5) < 1e-6, "the citizen's Petted a drekki happiness: 1.5 (" + ColonyTestKit.petHappiness(citizen) + ")");
            t.assertTrue(Math.abs(ColonyTestKit.petHappinessAfterReload(citizen, reg) - 1.5) < 1e-6, "kept over a save and load (" + ColonyTestKit.petHappinessAfterReload(citizen, reg) + ")");
            Roster.Entry e = entry(t, k.d());
            ColonyTestKit.dismiss(k.p(), k.hutPos(), e.id);
            done(t, k);
        });
    }
    /** the Benefactor's intro counts a drekki at a colony job for the hatchery it belongs to (Shane, 2026-12-11: 11 at home
     *  and a working twelfth sent no letter in 0.11.6) */
    @GameTest(template = "floor", timeoutTicks = 200, batch = "colony_repop")
    public static void aColonyDrekkiCountsForItsHatcheryIntro(GameTestHelper t) {
        if (skip(t)) return;
        t.getLevel().setDayTime(1000);
        Colony k = colony(t, "RepopColony", Astral.LUNAR, 3, false, 5);
        try {
            BlockPos h = t.absolutePos(LifeTests.H);
            for (int i = 0; i < 11; i++) SiteTests.hatch(t, k.p(), h);
            ColonyTestKit.hire(k.p(), k.hutPos(), k.d());
            Roster.Entry e = entry(t, k.d());
            t.assertTrue(e.where == Roster.Where.WORK && Ranch.roster(t.getLevel().getServer()).at(Roster.at(t.getLevel(), h)).size() == 11,
                "setup: 11 at home and the guard at work (" + e.where + ")");
            t.assertTrue(dev.frosthaven.ranchercompanion.mail.Repopulation.mostAtOneHatchery(t.getLevel().getServer(), k.p().getUUID()) == 12,
                "11 at home and 1 at a colony job: 12 for the hatchery (" + dev.frosthaven.ranchercompanion.mail.Repopulation.mostAtOneHatchery(t.getLevel().getServer(), k.p().getUUID()) + ")");
            dev.frosthaven.ranchercompanion.mail.Repopulation.check(k.p());
            t.assertTrue(dev.frosthaven.ranchercompanion.mail.MailData.get(t.getLevel().getServer()).repopStarted(k.p().getUUID()), "the intro letter is sent");
            ColonyTestKit.dismiss(k.p(), k.hutPos(), e.id);
            t.succeed();
        } finally { done(t, k); }
    }
    /** a guard with an attack target never waits for a pet (0.11.7): a citizen on its way to pet it stops when the
     *  guard starts a fight, the guard keeps its target, no pet */
    @GameTest(template = "floor", timeoutTicks = 900, batch = "colony_pet_fight")
    public static void aFightingGuardDoesNotWaitForAPet(GameTestHelper t) {
        if (skip(t)) return;
        t.getLevel().setDayTime(1000);
        Colony k = colony(t, "PetFight", Astral.LUNAR, 3, false, 5);
        ColonyTestKit.hire(k.p(), k.hutPos(), k.d());
        WalkTestKit.alwaysDoze(k.d(), false);
        Object citizen = ColonyTestKit.citizen(k.c(), t.getLevel(), t.absolutePos(new BlockPos(11, 1, 1)));
        int pets0 = ColonyTestKit.pets();
        net.minecraft.world.entity.monster.Zombie[] z = {null};
        int[] n = {0}, after = {0};
        t.onEachTick(() -> {
            n[0]++;
            ColonyTestKit.idle(citizen);
            if (z[0] == null) {
                if (n[0] % 20 == 0) ColonyTestKit.petDue(k.d());
                if (!ColonyTestKit.petComing(k.d())) return;
                /* a citizen sets out: a monster the guard fights, held in place */
                z[0] = net.minecraft.world.entity.EntityType.ZOMBIE.create(t.getLevel());
                BlockPos at = k.d().blockPosition().offset(2, 0, 0);
                z[0].moveTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5);
                z[0].setNoAi(true); z[0].setInvulnerable(true); z[0].setPersistenceRequired();
                t.getLevel().addFreshEntity(z[0]);
                k.d().setTarget(z[0]);
                return;
            }
            after[0]++;
            if (k.d().getTarget() == null) k.d().setTarget(z[0]);  /* it stays in the fight */
            t.assertFalse(ColonyTestKit.petAwaited(k.d()), "a guard in a fight does not wait for a pet");
            if (after[0] == 60) {
                t.assertFalse(ColonyTestKit.petComing(k.d()), "the citizen's walk ended when the fight began");
                t.assertTrue(ColonyTestKit.pets() == pets0, "no pet in a fight");
                z[0].discard();
                done(t, k);
                t.succeed();
            }
        });
    }
    /** the live measure (0.11.7): "[drekki pets]" lines when a citizen sets out to pet a working drekki and pets it, and
     *  one "not pettable" line with the reason when the drekki is in a fight, once per drekki per 5 minutes */
    @GameTest(template = "floor", timeoutTicks = 900, batch = "colony_pet_lines")
    public static void petWalksAreLogged(GameTestHelper t) {
        if (skip(t)) return;
        t.getLevel().setDayTime(1000);
        Colony k = colony(t, "PetLines", Astral.LUNAR, 3, false, 5);
        ColonyTestKit.hire(k.p(), k.hutPos(), k.d());
        WalkTestKit.alwaysDoze(k.d(), false);
        Object citizen = ColonyTestKit.citizen(k.c(), t.getLevel(), k.d().blockPosition().offset(3, 0, 0));
        var lines = ColonyTestKit.petLines(true);
        int pets0 = ColonyTestKit.pets();
        net.minecraft.world.entity.monster.Zombie[] z = {null};
        int[] n = {0};
        t.onEachTick(() -> {
            n[0]++;
            ColonyTestKit.idle(citizen);
            if (ColonyTestKit.pets() == pets0) { if (n[0] % 20 == 0) ColonyTestKit.petDue(k.d()); return; }
            if (z[0] == null) {  /* petted: now a fight, and the citizen looks again */
                z[0] = net.minecraft.world.entity.EntityType.ZOMBIE.create(t.getLevel());
                BlockPos at = k.d().blockPosition().offset(2, 0, 0);
                z[0].moveTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5);
                z[0].setNoAi(true); z[0].setInvulnerable(true);
                t.getLevel().addFreshEntity(z[0]);
                n[0] = 0;
            }
            k.d().setTarget(z[0]);
            ColonyTestKit.petDue(k.d());
            ColonyTestKit.petLook(citizen);  /* it looks now (a citizen in a leisure state looks only when IDLE again) */
            boolean out = lines.stream().anyMatch(l -> l.startsWith("[drekki pets] citizen ") && l.contains(" sets out to pet ") && l.contains(", guard]"));
            boolean petted = lines.stream().anyMatch(l -> l.contains(" petted ") && l.contains(", guard]"));
            long fight = lines.stream().filter(l -> l.contains("but not pettable: in a fight")).count();
            if (n[0] < 200 && fight == 0) return;
            ColonyTestKit.petLines(false);
            z[0].discard();
            t.assertTrue(out && petted, "a set-out and a petted line: " + lines);
            t.assertTrue(fight == 1, "one not-pettable line for the fight, not one per look: " + lines);
            done(t, k);
            t.succeed();
        });
    }
    /** Haven Compat's two enderman switches (0.11.7, the rule of Haven Compat 0.52.0's GuardEndermen): with Haven Compat
     *  loaded a drekki guard leaves a calm enderman alone unless "Enderman (Unprovoked)" (haven_compat:enderman_unprovoked
     *  in the tower's ignore list) is on, then takes it on; a provoked one follows "Enderman (Hostile)" (minecraft:enderman
     *  not in the list); without Haven Compat a calm one is fair as before */
    @GameTest(template = "floor", timeoutTicks = 600, batch = "colony_endermen")
    public static void aGuardFollowsTheEndermanSwitches(GameTestHelper t) {
        if (skip(t)) return;
        t.getLevel().setDayTime(1000);
        Colony k = colony(t, "Endermen", Astral.LUNAR, 3, false, 5);
        ColonyTestKit.hire(k.p(), k.hutPos(), k.d());
        WalkTestKit.alwaysDoze(k.d(), false);
        var e = net.minecraft.world.entity.EntityType.ENDERMAN.create(t.getLevel());
        BlockPos at = k.d().blockPosition().offset(0, 0, -3);
        e.moveTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5);
        e.setNoAi(true);
        t.getLevel().addFreshEntity(e);
        var hostile = net.minecraft.resources.ResourceLocation.withDefaultNamespace("enderman");
        var unprovoked = net.minecraft.resources.ResourceLocation.fromNamespaceAndPath("haven_compat", "enderman_unprovoked");
        try {
            ColonyTestKit.havenCompat(false);
            t.assertTrue(ColonyTestKit.guardFair(k.d(), e), "without Haven Compat a calm enderman is fair, as before (" + ColonyTestKit.monsters(e) + ")");
            ColonyTestKit.havenCompat(true);
            ColonyTestKit.guardIgnores(k.hut(), unprovoked, false);
            t.assertFalse(ColonyTestKit.guardFair(k.d(), e), "Unprovoked off: a calm enderman is left alone");
            e.setLastHurtByMob(k.p());
            t.assertTrue(ColonyTestKit.guardFair(k.d(), e), "a provoked enderman with Hostile on (minecraft:enderman not ignored): fair");
            ColonyTestKit.guardIgnores(k.hut(), hostile, true);
            t.assertFalse(ColonyTestKit.guardFair(k.d(), e), "a provoked enderman with Hostile off: left alone");
            ColonyTestKit.guardIgnores(k.hut(), hostile, false);
            e.setLastHurtByMob(null);
        } catch (RuntimeException ex) { ColonyTestKit.havenCompat(null); throw ex; }
        int[] n = {0};
        t.onEachTick(() -> {
            if (n[0] < 0) return;
            n[0]++;
            if (n[0] <= 100) {  /* Unprovoked off: 5 s beside a calm one, no fight */
                t.assertTrue(k.d().getTarget() != e, "a calm enderman is not attacked with Unprovoked off");
                if (n[0] == 100) ColonyTestKit.guardIgnores(k.hut(), unprovoked, true);
                return;
            }
            if (k.d().getTarget() == e || !e.isAlive()) {
                n[0] = -1;
                e.discard();
                ColonyTestKit.havenCompat(null);
                done(t, k);
                t.succeed();
            } else if (n[0] > 500) {
                ColonyTestKit.havenCompat(null);
                t.fail("Unprovoked on: the guard did not take the calm enderman on (target " + k.d().getTarget() + ", fair " + ColonyTestKit.guardFair(k.d(), e) + ")");
            }
        });
    }
}
