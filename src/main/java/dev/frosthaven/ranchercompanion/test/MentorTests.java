package dev.frosthaven.ranchercompanion.test;

import dev.frosthaven.ranchercompanion.RancherCompanion;
import dev.frosthaven.ranchercompanion.entity.DrekkiEntity;
import dev.frosthaven.ranchercompanion.item.CreativeEggItem;
import dev.frosthaven.ranchercompanion.life.Vitals;
import dev.frosthaven.ranchercompanion.ranch.ColonyRules;
import dev.frosthaven.ranchercompanion.ranch.Mentors;
import dev.frosthaven.ranchercompanion.ranch.Ranch;
import dev.frosthaven.ranchercompanion.ranch.Roster;
import dev.frosthaven.ranchercompanion.ranch.Seats;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * Mentoring (spec, Mentoring; Shane, 2026-11-28): only a Mature drekki checked in at the hatchery can mentor it; a mentor
 * cannot be checked out or transferred; while a hatchery has one, its checked-in drekki (the mentor too) have time pass as
 * when out, an employed one does not; Cancel ends it, and a mentor that no longer qualifies is cleared by itself.
 */
@GameTestHolder(RancherCompanion.ID)
@PrefixGameTestTemplate(false)
public final class MentorTests {
    private MentorTests() {}

    /** two drekki hatched at the hatchery: the first made Mature (the mentor to be), the second a pup */
    private static List<DrekkiEntity> two(GameTestHelper t, ServerPlayer p, BlockPos h) {
        for (int i = 0; i < 2; i++) { dev.frosthaven.ranchercompanion.ranch.Nest.putEgg(p, h, CreativeEggItem.egg(4)); dev.frosthaven.ranchercompanion.ranch.Nest.hatch(p, h); }
        List<DrekkiEntity> mine = t.getLevel().getEntitiesOfClass(DrekkiEntity.class, new AABB(h).inflate(20), d -> p.getUUID().equals(d.owner()));
        if (mine.size() != 2) throw new net.minecraft.gametest.framework.GameTestAssertException("expected two drekki, got " + mine.size());
        DrekkiEntity mature = mine.get(0);
        mature.setLook(3, mature.line(), mature.diet(), mature.astral(), mature.horn());
        return mine;
    }

    private static Roster.Entry entry(GameTestHelper t, DrekkiEntity d) { return Ranch.roster(t.getLevel().getServer()).get(d.drekkiId()); }

    /** one second of life for it, as Vitals does once a second (its stamp set back by dt) */
    private static long tick(DrekkiEntity d, long dt) {
        long before = d.life.travel;
        d.life.stamp = Vitals.now(d) - dt;
        Vitals.update(d);
        return d.life.travel - before;
    }

    @GameTest(template = "floor", timeoutTicks = 100)
    public static void aMatureMentorsAndTimePassesForTheHatchery(GameTestHelper t) {
        BlockPos h = LifeTests.stable(t);
        ServerPlayer p = LifeTests.player(t);
        List<DrekkiEntity> ds = two(t, p, h);
        DrekkiEntity mentor = ds.get(0), pup = ds.get(1);
        var server = t.getLevel().getServer();
        GlobalPos here = Roster.at(t.getLevel(), h);
        t.assertTrue(tick(pup, 100) == 0, "no mentor: a checked-in pup does not age (age_at_home off)");
        t.assertFalse(Mentors.set(p, here, entry(t, pup).id), "a pup cannot mentor");
        t.assertTrue(Mentors.of(server, here) == null, "still no mentor");
        t.assertTrue(Mentors.set(p, here, entry(t, mentor).id), "a Mature at the hatchery can");
        t.assertTrue(Mentors.mentoring(server, entry(t, mentor)) && !Mentors.mentoring(server, entry(t, pup)), "the Mature mentors, the pup does not");
        /* slower than travel: each stage takes a day more (6 stage days: 6/7 of the time) */
        double days = dev.frosthaven.ranchercompanion.DrekkiConfig.STAGE_DAYS.get();
        long want = (long) (700 * days / (days + 1));
        long got = 0;
        for (int i = 0; i < 7; i++) got += tick(pup, 100);
        t.assertTrue(Math.abs(got - want) <= 1, "with a mentor, the checked-in pup grows at " + days + "/" + (days + 1) + " of travel: " + got + " of 700");
        t.assertTrue(tick(mentor, 100) > 0 && mentor.mentoring(), "the mentor too, and its screen knows it mentors");
        /* a mentor stays: no check out, no transfer */
        Ranch.act(p, h, Ranch.Action.CHECK_OUT, entry(t, mentor).id);
        t.assertTrue(entry(t, mentor).where == Roster.Where.HOME, "a mentor cannot be checked out");
        /* away at a job from that hatchery: time passes too (Shane, 2026-11-28) */
        Roster.Entry pe = entry(t, pup);
        Ranch.roster(server).move(pe, Roster.Where.WORK, null);
        pup.bind(p.getUUID(), pe.id, null);
        t.assertTrue(tick(pup, 100) > 0, "employed from the mentored hatchery: time passes, slower than travel");
        /* Cancel ends it */
        Mentors.clear(p, here);
        t.assertTrue(Mentors.of(server, here) == null && tick(mentor, 100) == 0 && tick(pup, 100) == 0, "cancelled: no mentor, no time passing, home or at work");
        Ranch.roster(server).remove(pe.id);
        Ranch.roster(server).remove(entry(t, mentor).id);
        t.succeed();
    }

    /** the mentor settings (Shane, 2026-11-29): each group only while ticked; kept with no mentor, raising nobody */
    @GameTest(template = "floor", timeoutTicks = 100)
    public static void theMentorRaisesOnlyTheTickedGroups(GameTestHelper t) {
        BlockPos h = LifeTests.stable(t);
        ServerPlayer p = LifeTests.player(t);
        List<DrekkiEntity> ds = two(t, p, h);
        DrekkiEntity mentor = ds.get(0), pup = ds.get(1);
        var server = t.getLevel().getServer();
        GlobalPos here = Roster.at(t.getLevel(), h);
        t.assertTrue(Mentors.raises(server, here) == Mentors.ALL, "all three at first");
        t.assertTrue(Mentors.set(p, here, entry(t, mentor).id), "mentoring");
        Mentors.setRaise(p, here, Mentors.CREATE | Mentors.COLONY);
        t.assertTrue(tick(pup, 100) == 0 && tick(mentor, 100) == 0, "at the hatchery unticked: neither the pup nor the mentor grows");
        Roster.Entry pe = entry(t, pup);
        Ranch.roster(server).move(pe, Roster.Where.WORK, null);
        pup.bind(p.getUUID(), pe.id, null);
        pe.role = Seats.CONDUCTOR;
        t.assertTrue(tick(pup, 100) > 0, "at a Create seat, Create ticked: it grows");
        Mentors.setRaise(p, here, Mentors.HOME | Mentors.COLONY);
        t.assertTrue(tick(pup, 100) == 0 && tick(mentor, 100) > 0, "Create unticked: the conductor stops, the mentor at home grows");
        pe.role = ColonyRules.GUARD;
        t.assertTrue(tick(pup, 100) > 0, "a colony guard, MineColonies ticked: it grows");
        Mentors.setRaise(p, here, Mentors.HOME);
        t.assertTrue(tick(pup, 100) == 0, "MineColonies unticked: the guard stops");
        /* no mentor: the settings stay, nobody grows; a new mentor brings them back */
        Mentors.clear(p, here);
        Mentors.setRaise(p, here, Mentors.HOME | Mentors.COLONY);
        t.assertTrue(Mentors.raises(server, here) == (Mentors.HOME | Mentors.COLONY) && tick(pup, 100) == 0, "no mentor: kept, and the guard does not grow");
        t.assertTrue(Mentors.set(p, here, entry(t, mentor).id) && tick(pup, 100) > 0 && tick(mentor, 100) > 0, "a mentor again: the kept settings apply");
        pe.role = 0;
        Ranch.roster(server).remove(pe.id);
        Ranch.roster(server).remove(entry(t, mentor).id);
        t.succeed();
    }

    @GameTest(template = "floor", timeoutTicks = 100)
    public static void aMentorThatNoLongerQualifiesClearsItself(GameTestHelper t) {
        BlockPos h = LifeTests.stable(t);
        ServerPlayer p = LifeTests.player(t);
        List<DrekkiEntity> ds = two(t, p, h);
        DrekkiEntity mentor = ds.get(0);
        var server = t.getLevel().getServer();
        GlobalPos here = Roster.at(t.getLevel(), h);
        t.assertTrue(Mentors.set(p, here, entry(t, mentor).id), "mentoring");
        /* released: the roster no longer holds it, and the hatchery has no mentor */
        Roster.Entry e = entry(t, mentor);
        Ranch.roster(server).remove(e.id);
        mentor.discard();
        t.assertTrue(Mentors.of(server, here) == null, "a released mentor is no longer the hatchery's");
        t.assertTrue(dev.frosthaven.ranchercompanion.ranch.Hatcheries.get(server).get(here).mentor == null, "and the record is cleared");
        Ranch.roster(server).remove(entry(t, ds.get(1)).id);
        t.succeed();
    }

    /** drekki lists sort A to Z by the name shown, case and formatting codes ignored (Shane, 2026-11-28) */
    @GameTest(template = "floor", timeoutTicks = 100)
    public static void theRosterSortsByName(GameTestHelper t) {
        BlockPos h = LifeTests.stable(t);
        ServerPlayer p = LifeTests.player(t);
        String[] names = {"zed", "\u00a7cBolt", "Amber"};
        for (int i = 0; i < names.length; i++) { dev.frosthaven.ranchercompanion.ranch.Nest.putEgg(p, h, CreativeEggItem.egg(4)); dev.frosthaven.ranchercompanion.ranch.Nest.hatch(p, h); }
        List<DrekkiEntity> mine = t.getLevel().getEntitiesOfClass(DrekkiEntity.class, new AABB(h).inflate(20), d -> p.getUUID().equals(d.owner()));
        for (int i = 0; i < mine.size(); i++) {
            mine.get(i).setCustomName(dev.frosthaven.ranchercompanion.ranch.Names.parse(names[i]));
            Ranch.touch(mine.get(i));
        }
        var be = (dev.frosthaven.ranchercompanion.block.HatcheryBlockEntity) t.getLevel().getBlockEntity(h);
        var shown = dev.frosthaven.ranchercompanion.net.HatcheryView.of(p, be).rows().stream().map(r -> r.name().getString()).toList();
        t.assertTrue(shown.equals(List.of("Amber", "Bolt", "zed")), "A to Z, case and codes ignored: " + shown);
        for (var e : Ranch.roster(t.getLevel().getServer()).of(p.getUUID())) Ranch.roster(t.getLevel().getServer()).remove(e.id);
        t.succeed();
    }
}
