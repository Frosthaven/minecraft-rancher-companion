package dev.frosthaven.ranchercompanion.test;

import static dev.frosthaven.ranchercompanion.test.MailKit.H;

import dev.frosthaven.ranchercompanion.RancherCompanion;
import dev.frosthaven.ranchercompanion.block.MailboxBlockEntity;
import dev.frosthaven.ranchercompanion.entity.DrekkiEntity;
import dev.frosthaven.ranchercompanion.look.Astral;
import dev.frosthaven.ranchercompanion.mail.Letter;
import dev.frosthaven.ranchercompanion.mail.MailCourier;
import dev.frosthaven.ranchercompanion.mail.MailData;
import dev.frosthaven.ranchercompanion.ranch.Ranch;
import dev.frosthaven.ranchercompanion.ranch.Roster;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * A mail courier's Straw Bedding (spec, Mail: the courier's bedding; Shane, 2026-12-08): no hire without free bedding
 * within 2 blocks of the mailbox (Chebyshev), each courier its own; it sits on it, is not pushed and pushes nothing, keeps
 * its facing; it sleeps there at its bedtime (night, day for a night-owl eye), a send wakes it; its bedding gone and no
 * other free: dismissed, its letter still arrives.
 */
@GameTestHolder(RancherCompanion.ID)
@PrefixGameTestTemplate(false)
public final class CourierBedTests {
    private CourierBedTests() {}

    private static MinecraftServer s(GameTestHelper t) { return t.getLevel().getServer(); }

    private static String key(Component c) { return c != null && c.getContents() instanceof TranslatableContents k ? k.getKey() : String.valueOf(c); }

    /** the courier's post: on its bedding, sitting (told to stay, awake) */
    private static void onBed(GameTestHelper t, DrekkiEntity d, BlockPos bed, String what) {
        t.assertTrue(d != null && d.blockPosition().equals(bed) && d.position().distanceTo(Vec3.atBottomCenterOf(bed)) < 0.01, what + ": on its bedding at " + bed + " (at " + (d == null ? null : d.position()) + ")");
    }

    @GameTest(template = "field", timeoutTicks = 200, batch = "courier_bed")
    public static void hireNeedsStrawBeddingWithinTwoBlocks(GameTestHelper t) {
        BlockPos h = SiteTests.stable(t, H);
        ServerPlayer p = MailKit.player(t, H.offset(2, 0, 2));
        MailboxBlockEntity be = MailKit.mailbox(t, p, H.offset(2, 0, -3));
        Roster.Entry e = MailKit.outBy(t, p, h, be, 2);
        BlockPos box = be.getBlockPos();
        t.assertTrue(key(MailCourier.whyNotHire(p, be)).equals("screen.rancher_companion.mail.hire_bedding"), "no bedding: refused (" + key(MailCourier.whyNotHire(p, be)) + ")");
        MailKit.bedding(t, box.offset(3, 0, 0));
        t.assertTrue(key(MailCourier.whyNotHire(p, be)).equals("screen.rancher_companion.mail.hire_bedding"), "bedding 3 blocks off: refused");
        MailCourier.hire(p, be);
        t.assertTrue(MailCourier.hired(be) == null && e.where == Roster.Where.OUT, "the refused hire changed nothing");
        BlockPos bed = box.offset(2, 0, 2);  /* 2 on both axes: Chebyshev 2 (2.8 blocks straight) */
        MailKit.bedding(t, bed);
        t.assertTrue(MailCourier.whyNotHire(p, be) == null, "bedding 2 blocks off: allowed (" + key(MailCourier.whyNotHire(p, be)) + ")");
        MailCourier.hire(p, be);
        DrekkiEntity d = Ranch.liveOf(e.id);
        t.assertTrue(MailCourier.hired(be) == e, "hired");
        onBed(t, d, bed, "after the hire");
        t.assertTrue(d.sitsDown() || d.isSleepingLoop(), "it sits there (or sleeps at its bedtime)");
        t.assertTrue(e.stay != null && e.stay.pos().equals(bed), "its stay spot is the bedding");
        MailKit.cleanUp(t, p);
        t.succeed();
    }

    @GameTest(template = "field", timeoutTicks = 200, batch = "courier_bed")
    public static void eachCourierNeedsItsOwnBedding(GameTestHelper t) {
        BlockPos h = SiteTests.stable(t, H);
        ServerPlayer p = MailKit.player(t, H.offset(2, 0, 2));
        MailboxBlockEntity a = MailKit.mailbox(t, p, H.offset(1, 0, -3)), b = MailKit.mailbox(t, p, H.offset(3, 0, -3));
        MailKit.bedding(t, t.absolutePos(H.offset(2, 0, -2)));  /* one bedding in reach of both */
        Roster.Entry ea = MailKit.outBy(t, p, h, a, 2);
        MailCourier.hire(p, a);
        t.assertTrue(MailCourier.hired(a) == ea, "the first courier takes the bedding");
        Roster.Entry eb = MailKit.outBy(t, p, h, b, 2);
        t.assertTrue(key(MailCourier.whyNotHire(p, b)).equals("screen.rancher_companion.mail.hire_bedding_taken"), "the shared bedding is taken: refused (" + key(MailCourier.whyNotHire(p, b)) + ")");
        MailKit.bedding(t, t.absolutePos(H.offset(4, 0, -2)));
        MailCourier.hire(p, b);
        t.assertTrue(MailCourier.hired(b) == eb && !eb.stay.pos().equals(ea.stay.pos()), "with its own bedding, hired on that one");
        MailKit.cleanUp(t, p);
        t.succeed();
    }

    @GameTest(template = "field", timeoutTicks = 300, batch = "courier_bed")
    public static void aWaitingCourierIsNotPushedAndKeepsItsFacing(GameTestHelper t) {
        BlockPos h = SiteTests.stable(t, H);
        ServerPlayer p = MailKit.player(t, H.offset(2, 0, 2));
        MailboxBlockEntity be = MailKit.mailbox(t, p, H.offset(2, 0, -3));
        Roster.Entry e = MailKit.courier(t, p, h, be, 2);
        DrekkiEntity d = Ranch.liveOf(e.id);
        BlockPos bed = e.stay.pos();
        onBed(t, d, bed, "hired");
        Vec3 at = d.position();
        float yaw = d.getYHeadRot(), body = d.yBodyRot;
        float boxYaw = be.getBlockState().getValue(dev.frosthaven.ranchercompanion.block.MailboxBlock.FACING).toYRot();
        t.assertTrue(Math.abs(net.minecraft.util.Mth.wrapDegrees(yaw - boxYaw)) < 0.01, "it faces the way the mailbox faces (" + boxYaw + ", " + yaw + ")");
        t.assertFalse(d.isPushable(), "nothing pushes it");
        /* a mob and a player stand in it; a player's shove, a hit's knockback */
        var zombie = EntityType.ZOMBIE.create(t.getLevel());
        zombie.moveTo(at.x + 0.2, at.y, at.z + 0.1);
        t.getLevel().addFreshEntity(zombie);
        var pig = EntityType.PIG.create(t.getLevel());
        pig.moveTo(at.x - 0.2, at.y, at.z - 0.1);
        t.getLevel().addFreshEntity(pig);
        p.moveTo(at.x, at.y, at.z + 0.3);
        Vec3 pigV = pig.getDeltaMovement();
        d.push(pig);
        t.assertTrue(pig.getDeltaMovement().equals(pigV), "it pushes nothing");
        p.push(d);
        zombie.push(d);
        d.knockback(1.0, 1, 0);
        double[] most = {0}, turn = {0};
        int[] n = {0};
        t.onEachTick(() -> {
            if (d.isRemoved()) return;
            most[0] = Math.max(most[0], d.position().distanceTo(at));
            turn[0] = Math.max(turn[0], Math.max(Math.abs(net.minecraft.util.Mth.wrapDegrees(d.getYHeadRot() - yaw)), Math.abs(net.minecraft.util.Mth.wrapDegrees(d.yBodyRot - body))));
            double a = ++n[0] * 0.3;  /* the player walks round it, close */
            p.moveTo(at.x + Math.cos(a) * 1.5, at.y, at.z + Math.sin(a) * 1.5);
            p.push(d);
        });
        t.runAfterDelay(120, () -> {
            t.assertTrue(most[0] < 1e-6, "not moved by the shoves, the mob or the player in it (" + most[0] + " blocks)");
            t.assertTrue(turn[0] < 0.01, "head and body kept their facing while the player walked round it (" + turn[0] + " degrees)");
            zombie.discard(); pig.discard();
            MailKit.cleanUp(t, p);
            t.succeed();
        });
    }

    /** the world's time pinned for these tests (their own batch: other tests set the shared world's time) */
    private static void pin(GameTestHelper t, long at) {
        t.getLevel().setDayTime(at);
        t.onEachTick(() -> { long now = t.getLevel().getDayTime() % 24000; if (Math.abs(now - at) > 2000) t.getLevel().setDayTime(at); });
    }

    private static void eye(DrekkiEntity d, int astral) { d.setLook(d.stage(), d.line(), d.diet(), astral, d.horn()); }

    @GameTest(template = "field", timeoutTicks = 200, batch = "courier_night")
    public static void atNightADayEyeSleepsOnItsBeddingAndANightOwlStaysAwake(GameTestHelper t) {
        pin(t, 18000);
        sleepCase(t, true);
    }

    @GameTest(template = "field", timeoutTicks = 200, batch = "courier_day")
    public static void byDayANightOwlSleepsOnItsBeddingAndADayEyeStaysAwake(GameTestHelper t) {
        pin(t, 6000);
        sleepCase(t, false);
    }

    private static void sleepCase(GameTestHelper t, boolean night) {
        BlockPos h = SiteTests.stable(t, H);
        ServerPlayer p = MailKit.player(t, H.offset(2, 0, 2));
        MailboxBlockEntity a = MailKit.mailbox(t, p, H.offset(1, 0, -3)), b = MailKit.mailbox(t, p, H.offset(5, 0, -3));
        Roster.Entry ea = MailKit.courier(t, p, h, a, 2), eb = MailKit.courier(t, p, h, b, 2);
        DrekkiEntity day = Ranch.liveOf(ea.id), owl = Ranch.liveOf(eb.id);
        eye(day, Astral.SOLAR);
        eye(owl, Astral.LUNAR);
        t.runAfterDelay(45, () -> {
            DrekkiEntity sleeper = night ? day : owl, awake = night ? owl : day;
            t.assertTrue(sleeper.isSleepingLoop(), (night ? "a Solar eye at night" : "a Lunar eye by day") + ": asleep");
            t.assertTrue(!awake.isSleepingLoop() && awake.sitsDown(), (night ? "a Lunar eye at night" : "a Solar eye by day") + ": awake, sitting");
            onBed(t, sleeper, (night ? ea : eb).stay.pos(), "asleep");
            onBed(t, awake, (night ? eb : ea).stay.pos(), "awake");
            MailKit.cleanUp(t, p);
            t.succeed();
        });
    }

    @GameTest(template = "field", timeoutTicks = 200, batch = "courier_night")
    public static void aSendWakesASleepingCourierAndItSleepsAgainWhenBack(GameTestHelper t) {
        pin(t, 18000);
        BlockPos h = SiteTests.stable(t, H);
        ServerPlayer p = MailKit.player(t, H.offset(2, 0, 2)), q = MailKit.player(t, H.offset(3, 0, 2));
        MailboxBlockEntity be = MailKit.mailbox(t, p, H.offset(2, 0, -3));
        MailKit.mailbox(t, q, H.offset(5, 0, -3));
        Roster.Entry e = MailKit.courier(t, p, h, be, 2);
        eye(Ranch.liveOf(e.id), Astral.SOLAR);
        t.runAfterDelay(45, () -> {
            t.assertTrue(Ranch.liveOf(e.id).isSleepingLoop(), "asleep at night");
            Letter l = MailKit.send(p, be, q);
            t.assertTrue(l != null && l.inFlight() && MailCourier.away(s(t), e), "the send went: the courier left with it");
            MailKit.arrive(t, l);
            t.assertTrue(l.delivered && MailData.get(s(t)).inbox(q.getUUID()).contains(l), "delivered");
            MailCourier.clearForTest();  /* its run in is over */
            MailCourier.upkeep(be);
            DrekkiEntity d = Ranch.liveOf(e.id);
            onBed(t, d, e.stay.pos(), "back");
            eye(d, Astral.SOLAR);
            MailCourier.upkeep(be);
            t.assertTrue(d.isSleepingLoop(), "back on its bedding at night: asleep again");
            MailKit.cleanUp(t, p, q);
            t.succeed();
        });
    }

    @GameTest(template = "field", timeoutTicks = 900, batch = "courier_night")
    public static void aHomeDrekkiNeverSleepsOnACouriersBeddingUntilItIsDismissed(GameTestHelper t) {
        pin(t, 18000);
        BlockPos h = SiteTests.stable(t, H);
        ServerPlayer p = MailKit.player(t, H.offset(4, 0, 4)), q = MailKit.player(t, H.offset(5, 0, 4));
        MailboxBlockEntity be = MailKit.mailbox(t, p, H.offset(2, 0, -3));
        MailKit.mailbox(t, q, H.offset(-4, 0, 4));
        Roster.Entry c = MailKit.courier(t, p, h, be, 2);  /* its bedding in front of the mailbox: in the pen, the pen's only one */
        BlockPos bed = c.stay.pos();
        eye(Ranch.liveOf(c.id), Astral.SOLAR);
        Roster.Entry home = SiteTests.hatch(t, p, h);
        Letter[] l = {null};
        boolean[] free = {false};
        int[] tick = {0};
        t.onEachTick(() -> {
            tick[0]++;
            DrekkiEntity d = Ranch.liveOf(home.id);
            if (d == null) return;
            if (tick[0] == 2) eye(d, Astral.SOLAR);
            if (!free[0]) {
                t.assertFalse(d.blockPosition().equals(bed), "the home drekki stepped onto the courier's bedding (tick " + tick[0] + ", courier away " + MailCourier.away(s(t), c) + ")");
                t.assertTrue(dev.frosthaven.ranchercompanion.entity.Beds.pick(d, java.util.List.of(bed), java.util.List.of()) == null, "the courier's bedding is never picked");
                dev.frosthaven.ranchercompanion.entity.Beds.release(d);
            }
            if (tick[0] == 120) {  /* out on a delivery: its bedding looks free */
                l[0] = MailKit.send(p, be, q);
                t.assertTrue(l[0] != null && MailCourier.away(s(t), c) && Ranch.liveOf(c.id) == null, "the courier is out with a letter");
            }
            if (tick[0] == 360) {
                t.assertTrue(d.isSleepingLoop() && !d.blockPosition().equals(bed), "the home drekki sleeps, not on the courier's bedding");
                MailCourier.dismiss(p, be);
                t.assertTrue(MailCourier.hired(be) == null && MailCourier.reservedBy(s(t), t.getLevel().dimension(), bed) == null, "dismissed: the bedding is free");
                free[0] = true;
            }
        });
        t.succeedWhen(() -> {
            t.assertTrue(free[0], "not dismissed yet");
            DrekkiEntity d = Ranch.liveOf(home.id), x = Ranch.liveOf(c.id);
            t.assertTrue(d != null && d.blockPosition().equals(bed) && d.isSleepingLoop() || x != null && x.blockPosition().equals(bed) && x.isSleepingLoop(),
                "after the dismissal a home drekki may sleep on that bedding");
            MailKit.cleanUp(t, p, q);
        });
    }

    @GameTest(template = "field", timeoutTicks = 200, batch = "courier_bed")
    public static void beddingGoneDismissesTheCourierAndItsLetterStillArrives(GameTestHelper t) {
        BlockPos h = SiteTests.stable(t, H);
        ServerPlayer p = MailKit.player(t, H.offset(2, 0, 2)), q = MailKit.player(t, H.offset(3, 0, 2));
        MailboxBlockEntity be = MailKit.mailbox(t, p, H.offset(2, 0, -3));
        MailKit.mailbox(t, q, H.offset(5, 0, -3));
        Roster.Entry e = MailKit.courier(t, p, h, be, 2);
        BlockPos bed = e.stay.pos(), spare = be.getBlockPos().offset(-1, 0, 1);
        /* another free bedding in reach: it moves over and stays hired */
        MailKit.bedding(t, spare);
        t.getLevel().setBlockAndUpdate(bed, Blocks.AIR.defaultBlockState());
        MailCourier.upkeep(be);
        t.assertTrue(MailCourier.hired(be) == e && e.stay.pos().equals(spare), "its bedding broken, another free one near: it moves onto that");
        onBed(t, Ranch.liveOf(e.id), spare, "moved");
        /* a courier hired before 0.11.2 (its spot beside the mailbox) with free bedding near: onto it, still hired */
        Ranch.roster(s(t)).stay(e, GlobalPos.of(t.getLevel().dimension(), be.getBlockPos().east()));
        MailCourier.upkeep(be);
        t.assertTrue(MailCourier.hired(be) == e && e.stay.pos().equals(spare), "an old courier with bedding near: onto it");
        /* a letter on its way, then the last bedding broken: dismissed, the letter still arrives */
        Letter l = MailKit.send(p, be, q);
        t.assertTrue(l != null && MailCourier.away(s(t), e), "it left with a letter");
        t.getLevel().setBlockAndUpdate(spare, Blocks.AIR.defaultBlockState());
        MailCourier.upkeep(be);
        t.assertTrue(MailCourier.hired(be) == null && e.where != Roster.Where.WORK, "no bedding left: dismissed (" + e.where + ")");
        MailKit.arrive(t, l);
        t.assertTrue(l.delivered && MailData.get(s(t)).inbox(q.getUUID()).contains(l), "its letter still arrived");
        MailKit.cleanUp(t, p, q);
        t.succeed();
    }

    @GameTest(template = "field", timeoutTicks = 200, batch = "courier_bed")
    public static void anOldCourierWithNoBeddingIsDismissed(GameTestHelper t) {
        BlockPos h = SiteTests.stable(t, H);
        ServerPlayer p = MailKit.player(t, H.offset(2, 0, 2));
        MailboxBlockEntity be = MailKit.mailbox(t, p, H.offset(2, 0, -3));
        Roster.Entry e = MailKit.courier(t, p, h, be, 2);
        /* as 0.11.0 saved it: its stay spot beside the mailbox, and no Straw Bedding within 2 blocks */
        t.getLevel().setBlockAndUpdate(e.stay.pos(), Blocks.AIR.defaultBlockState());
        Ranch.roster(s(t)).stay(e, GlobalPos.of(t.getLevel().dimension(), be.getBlockPos().east()));
        MailCourier.upkeep(be);
        t.assertTrue(MailCourier.hired(be) == null && e.where != Roster.Where.WORK, "dismissed on its first check (" + e.where + ")");
        t.assertTrue(Ranch.liveOf(e.id) == null || Ranch.liveOf(e.id).job() == 0, "off the job");
        MailKit.cleanUp(t, p);
        t.succeed();
    }
}
