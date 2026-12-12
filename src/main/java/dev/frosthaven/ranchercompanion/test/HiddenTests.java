package dev.frosthaven.ranchercompanion.test;

import dev.frosthaven.ranchercompanion.RancherCompanion;
import dev.frosthaven.ranchercompanion.entity.DrekkiEntity;
import dev.frosthaven.ranchercompanion.life.Life;
import dev.frosthaven.ranchercompanion.life.LifeTag;
import dev.frosthaven.ranchercompanion.life.Vitals;
import dev.frosthaven.ranchercompanion.net.HatcheryEdit;
import dev.frosthaven.ranchercompanion.ranch.Access;
import dev.frosthaven.ranchercompanion.ranch.Grant;
import dev.frosthaven.ranchercompanion.ranch.Grants;
import dev.frosthaven.ranchercompanion.ranch.Hidden;
import dev.frosthaven.ranchercompanion.ranch.Mentors;
import dev.frosthaven.ranchercompanion.ranch.Ranch;
import dev.frosthaven.ranchercompanion.ranch.Roster;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * The roster's eye (spec, Hidden at the hatchery; Shane, 2026-12-08): a hidden drekki has no entity but stays checked in;
 * it lives as a visible one at home does, only while its hatchery ticks (hunger, trough meals, mentor growth); away from
 * home it is always in the world, its flag toggled and kept for its return; Handle is checked on the server; the flag is saved.
 */
@GameTestHolder(RancherCompanion.ID)
@PrefixGameTestTemplate(false)
public final class HiddenTests {
    private HiddenTests() {}

    private static Roster roster(GameTestHelper t) { return Ranch.roster(t.getLevel().getServer()); }

    private static List<DrekkiEntity> inWorld(GameTestHelper t, ServerPlayer p, BlockPos h) {
        return t.getLevel().getEntitiesOfClass(DrekkiEntity.class, new AABB(h).inflate(40), d -> p.getUUID().equals(d.owner()) && !d.isRemoved());
    }

    /** the record's life, as saved */
    static Life life(Roster.Entry e) { Life l = new Life(); LifeTag.load(l, e.save.getCompound("Life")); return l; }

    /** the record's stamp set back by dt (a second of life as the hatchery's tick sees it); dt over 200: a gap */
    static void back(GameTestHelper t, Roster.Entry e, long dt) {
        e.save.getCompound("Life").putLong("stamp", t.getLevel().getServer().overworld().getGameTime() - dt);
    }

    private static void cleanUp(GameTestHelper t, ServerPlayer p) {
        Roster r = roster(t);
        for (Roster.Entry e : r.of(p.getUUID())) { DrekkiEntity d = Ranch.liveOf(e.id); if (d != null) d.discard(); r.remove(e.id); }
        Hidden.clearForTest();
    }

    @GameTest(template = "floor", timeoutTicks = 100)
    public static void hidingLeavesTheWorldAndShowingBringsBackOne(GameTestHelper t) {
        BlockPos h = LifeTests.stable(t);
        ServerPlayer p = LifeTests.player(t);
        LifeTests.hatchOne(t, p, h);
        Roster.Entry e = roster(t).of(p.getUUID()).get(0);
        /* the owner through the real packet handler, the hatchery screen open */
        Ranch.TEST_SCREENS.add(p.getUUID());
        Ranch.openHatchery(p, h);
        dev.frosthaven.ranchercompanion.net.DrekkiNet.onEdit(p, new HatcheryEdit(h, HatcheryEdit.VISIBILITY, null, e.id, "hide"));
        Ranch.TEST_SCREENS.remove(p.getUUID());
        t.assertTrue(e.hidden && e.where == Roster.Where.HOME && e.livesAt(Roster.at(t.getLevel(), h)), "hidden, still checked in here");
        t.assertTrue(Ranch.liveOf(e.id) == null && inWorld(t, p, h).isEmpty(), "no entity in the world");
        Ranch.syncHatchery(t.getLevel(), h);
        Hidden.tick(t.getLevel(), h);
        t.assertTrue(inWorld(t, p, h).isEmpty(), "the hatchery does not put a hidden drekki back");
        t.assertTrue(roster(t).at(Roster.at(t.getLevel(), h)).size() == 1, "it still counts at the hatchery");
        t.assertTrue(Hidden.set(p, e.id, false), "show");
        Ranch.syncHatchery(t.getLevel(), h);
        Ranch.syncHatchery(t.getLevel(), h);
        t.assertTrue(inWorld(t, p, h).size() == 1 && Ranch.liveOf(e.id) != null, "shown: one entity, never two: " + inWorld(t, p, h).size());
        cleanUp(t, p);
        t.succeed();
    }

    @GameTest(template = "floor", timeoutTicks = 400)
    public static void aHiddenDrekkiGetsHungryAndEatsFromItsTrough(GameTestHelper t) {
        BlockPos h = LifeTests.stable(t);
        ServerPlayer p = LifeTests.player(t);
        DrekkiEntity d = LifeTests.hatchOne(t, p, h);
        Roster.Entry e = roster(t).of(p.getUUID()).get(0);
        /* hunger drains at the at-home rate: a known gap of 100 ticks */
        d.life.food = 10; d.life.sat = 0;
        Hidden.set(p, e.id, true);
        back(t, e, 100);
        Hidden.tick(t.getLevel(), h);
        double want = 10 - Life.drain(100, Vitals.hungerShare(life(e)) * dev.frosthaven.ranchercompanion.DrekkiConfig.HUNGER_PER_DAY.get());
        t.assertTrue(Math.abs(life(e).food - want) < 1e-6, "hidden, it drains at home's rate: " + life(e).food + " (want " + want + ")");
        /* hungry: the hatchery's own tick feeds it from its linked trough, mood up */
        e.save.getCompound("Life").putDouble("food", 0);
        e.save.getCompound("Life").putDouble("mood", 50);
        BlockPos trough = LifeTests.trough(t, p, new ItemStack(Items.CARROT, 16));
        t.succeedWhen(() -> {
            t.assertTrue(life(e).food > 0, "it ate: food " + life(e).food);
            t.assertTrue(LifeTests.food(t, trough) < 16, "from its trough: " + LifeTests.food(t, trough) + " left");
            t.assertTrue(life(e).mood > 52, "the meal lifted its mood: " + life(e).mood);
            t.assertTrue(inWorld(t, p, h).isEmpty(), "and it never appeared");
            cleanUp(t, p);
        });
    }

    @GameTest(template = "floor", timeoutTicks = 100)
    public static void mentorGrowthGoesOnWhileHiddenAndAGapCostsNothing(GameTestHelper t) {
        BlockPos h = LifeTests.stable(t);
        ServerPlayer p = LifeTests.player(t);
        for (int i = 0; i < 2; i++) { dev.frosthaven.ranchercompanion.ranch.Nest.putEgg(p, h, dev.frosthaven.ranchercompanion.item.CreativeEggItem.egg(4)); dev.frosthaven.ranchercompanion.ranch.Nest.hatch(p, h); }
        List<DrekkiEntity> ds = inWorld(t, p, h);
        t.assertTrue(ds.size() == 2, "two drekki");
        DrekkiEntity mentor = ds.get(0), pup = ds.get(1);
        mentor.setLook(3, mentor.line(), mentor.diet(), mentor.astral(), mentor.horn());
        Roster r = roster(t);
        Roster.Entry pe = r.get(pup.drekkiId());
        GlobalPos here = Roster.at(t.getLevel(), h);
        Hidden.set(p, pe.id, true);
        long t0 = life(pe).travel;
        back(t, pe, 100);
        Hidden.tick(t.getLevel(), h);
        t.assertTrue(life(pe).travel == t0, "no mentor: hidden at home it does not age (age_at_home off)");
        t.assertTrue(Mentors.set(p, here, mentor.drekkiId()), "a mentor");
        double days = dev.frosthaven.ranchercompanion.DrekkiConfig.STAGE_DAYS.get();
        long want = (long) (700 * days / (days + 2));
        for (int i = 0; i < 7; i++) { back(t, pe, 100); Hidden.tick(t.getLevel(), h); }
        long got = life(pe).travel - t0;
        t.assertTrue(Math.abs(got - want) <= 1, "hidden, it grows at the mentor's rate " + days + "/" + (days + 2) + ": " + got + " of 700");
        /* the hatchery unloaded (no tick, then a gap): nothing is caught up, as for a visible drekki */
        double food = life(pe).food;
        long travel = life(pe).travel;
        back(t, pe, Roster.DAY);
        Hidden.tick(t.getLevel(), h);
        t.assertTrue(life(pe).travel == travel && life(pe).food == food, "a gap (unloaded hatchery) costs nothing: travel " + life(pe).travel + ", food " + life(pe).food);
        t.assertTrue(life(pe).stamp >= t.getLevel().getServer().overworld().getGameTime() - 1, "and it carries on from now");
        Mentors.clear(p, here);
        cleanUp(t, p);
        t.succeed();
    }

    /** the eye's click through the server's packet handler, the hatchery screen open */
    private static void eyeClick(ServerPlayer p, BlockPos h, Roster.Entry e, boolean hide) {
        Ranch.TEST_SCREENS.add(p.getUUID());
        Ranch.openHatchery(p, h);
        dev.frosthaven.ranchercompanion.net.DrekkiNet.onEdit(p, new HatcheryEdit(h, HatcheryEdit.VISIBILITY, null, e.id, hide ? "hide" : "show"));
        Ranch.TEST_SCREENS.remove(p.getUUID());
    }

    private static final int EYE = dev.frosthaven.ranchercompanion.net.HatcheryModes.Extra.EYE, HIDDEN = dev.frosthaven.ranchercompanion.net.HatcheryModes.Extra.HIDDEN,
        AWAY = dev.frosthaven.ranchercompanion.net.HatcheryModes.Extra.AWAY_EYE;

    /** Shane, 2026-12-11 ("the eye icon shouldnt ever NOT work to toggle"): the eye toggles for a drekki of this hatchery
     *  wherever it is. Out with its owner: the flag flips both ways and it stays in the world; home again, it is hidden.
     *  Employed with its chunk unloaded (no entity anywhere): the flag flips both ways from the record alone. Before
     *  0.11.8 the server refused every click on a drekki away from home */
    @GameTest(template = "floor", timeoutTicks = 100)
    public static void theEyeTogglesAwayAndAppliesAtHome(GameTestHelper t) {
        BlockPos h = LifeTests.stable(t);
        ServerPlayer p = LifeTests.player(t);
        LifeTests.hatchOne(t, p, h);
        Roster.Entry e = roster(t).of(p.getUUID()).get(0);
        Ranch.act(p, h, Ranch.Action.CHECK_OUT, e.id);
        t.assertTrue(e.where == Roster.Where.OUT && Ranch.liveOf(e.id) != null, "checked out: in the world with the player");
        t.assertTrue(Hidden.flags(e) == (EYE | AWAY), "out: the row has a working eye (flags " + Hidden.flags(e) + ")");
        eyeClick(p, h, e, true);
        t.assertTrue(e.hidden && Hidden.flags(e) == (EYE | AWAY | HIDDEN), "out: hidden by the eye");
        Hidden.tick(t.getLevel(), h);
        t.assertTrue(Ranch.liveOf(e.id) != null && inWorld(t, p, h).size() == 1, "away, it stays in the world");
        eyeClick(p, h, e, false);
        t.assertFalse(e.hidden, "out: shown again by the eye");
        eyeClick(p, h, e, true);
        Ranch.act(p, h, Ranch.Action.CHECK_IN, null);
        t.assertTrue(e.where == Roster.Where.HOME, "checked back in");
        Hidden.tick(t.getLevel(), h);
        t.assertTrue(Ranch.liveOf(e.id) == null && inWorld(t, p, h).isEmpty() && e.hidden, "home again: the flag set away hides it");

        /* employed, its chunk unloaded: no entity to ask */
        eyeClick(p, h, e, false);
        t.assertTrue(!e.hidden, "shown at home");
        Ranch.syncHatchery(t.getLevel(), h);
        Ranch.act(p, h, Ranch.Action.CHECK_OUT, e.id);
        DrekkiEntity d = Ranch.liveOf(e.id);
        t.assertTrue(d != null && e.where == Roster.Where.OUT, "out again");
        roster(t).move(e, Roster.Where.WORK, null);
        d.setStaying(true); d.setJob(dev.frosthaven.ranchercompanion.mail.MailCourier.ROLE);
        d.remove(net.minecraft.world.entity.Entity.RemovalReason.UNLOADED_TO_CHUNK);
        t.assertTrue(Ranch.liveOf(e.id) == null && e.where == Roster.Where.WORK, "employed, unloaded: no live entity");
        t.assertTrue(Hidden.flags(e) == (EYE | AWAY), "employed: the row has a working eye (flags " + Hidden.flags(e) + ")");
        eyeClick(p, h, e, true);
        t.assertTrue(e.hidden && Hidden.flags(e) == (EYE | AWAY | HIDDEN), "employed and unloaded: hidden by the eye");
        eyeClick(p, h, e, false);
        t.assertFalse(e.hidden, "employed and unloaded: shown by the eye");
        cleanUp(t, p);
        t.succeed();
    }

    @GameTest(template = "floor", timeoutTicks = 100)
    public static void onlyTheOwnerOrHandleMayToggle(GameTestHelper t) {
        BlockPos h = LifeTests.stable(t);
        ServerPlayer p = LifeTests.player(t);
        LifeTests.hatchOne(t, p, h);
        Roster.Entry e = roster(t).of(p.getUUID()).get(0);
        @SuppressWarnings("removal") ServerPlayer q = t.makeMockServerPlayerInLevel();
        GlobalPos here = Roster.at(t.getLevel(), h);
        Grants g = Grants.get(t.getLevel().getServer());
        g.add(p.getUUID(), q.getUUID(), "guest", here);
        g.scope(p.getUUID(), q.getUUID(), Grant.THIS, here);
        g.groups(p.getUUID(), q.getUUID(), Access.Group.CARE.bit | Access.Group.MANAGE.bit);
        t.assertFalse(Hidden.set(q, e.id, true), "Care and Manage without Handle: refused");
        t.assertTrue(!e.hidden && Ranch.liveOf(e.id) != null, "still visible");
        g.groups(p.getUUID(), q.getUUID(), Access.Group.HANDLE.bit);
        t.assertTrue(Hidden.set(q, e.id, true) && e.hidden && Ranch.liveOf(e.id) == null, "Handle: hidden");
        g.groups(p.getUUID(), q.getUUID(), 0); g.prune(p.getUUID());
        cleanUp(t, p);
        t.succeed();
    }

    @GameTest(template = "floor", timeoutTicks = 100)
    public static void theFlagSurvivesASave(GameTestHelper t) {
        BlockPos h = LifeTests.stable(t);
        ServerPlayer p = LifeTests.player(t);
        for (int i = 0; i < 2; i++) { dev.frosthaven.ranchercompanion.ranch.Nest.putEgg(p, h, dev.frosthaven.ranchercompanion.item.CreativeEggItem.egg(4)); dev.frosthaven.ranchercompanion.ranch.Nest.hatch(p, h); }
        Roster r = roster(t);
        Roster.Entry a = r.of(p.getUUID()).get(0), b = r.of(p.getUUID()).get(1);
        Hidden.set(p, a.id, true);
        var reg = t.getLevel().registryAccess();
        Roster again = Roster.load(r.save(new CompoundTag(), reg), reg);
        t.assertTrue(again.get(a.id).hidden && again.get(a.id).offWorld(), "hidden after a load");
        t.assertFalse(again.get(b.id).hidden, "the other visible (the default)");
        Ranch.act(p, h, Ranch.Action.CHECK_OUT, a.id);
        Roster out = Roster.load(r.save(new CompoundTag(), reg), reg);
        t.assertTrue(out.get(a.id).hidden && !out.get(a.id).offWorld(), "out: the flag saved, not applied");
        cleanUp(t, p);
        t.succeed();
    }
}
