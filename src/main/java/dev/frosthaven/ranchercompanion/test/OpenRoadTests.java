package dev.frosthaven.ranchercompanion.test;

import dev.frosthaven.ranchercompanion.RancherCompanion;
import dev.frosthaven.ranchercompanion.entity.DrekkiEntity;
import dev.frosthaven.ranchercompanion.look.Diet;
import dev.frosthaven.ranchercompanion.life.Life;
import dev.frosthaven.ranchercompanion.life.Ranks;
import dev.frosthaven.ranchercompanion.mail.Letter;
import dev.frosthaven.ranchercompanion.mail.MailRules;
import dev.frosthaven.ranchercompanion.ranch.ColonyRules;
import dev.frosthaven.ranchercompanion.ranch.Ranch;
import dev.frosthaven.ranchercompanion.ranch.Roster;
import dev.frosthaven.ranchercompanion.trail.TrailWalks;
import dev.frosthaven.ranchercompanion.trait.OpenRoad;
import dev.frosthaven.ranchercompanion.trait.RoamTraits;
import dev.frosthaven.ranchercompanion.trait.Trait;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * The Open Road on its holder (spec, "The Open Road on its holder"): the drekki that holds it moves 1.10 times as far in
 * the same time, every way it moves, measured against the same walk without it; once, never twice (another holder's
 * aura, riding). Its owner keeps the +10% near it (RoamTraitTests.theOwnersEffectsWork). The colony run measures
 * MineColonies' navigation (OpenRoadColonyTests).
 */
@GameTestHolder(RancherCompanion.ID)
@PrefixGameTestTemplate(false)
public final class OpenRoadTests {
    private OpenRoadTests() {}

    static final double TOLERANCE = 0.03;

    static void road(DrekkiEntity d) { learn(d, Trait.OPEN_ROAD); }

    /** it holds the trait now, its own bonuses set */
    static void learn(DrekkiEntity d, Trait tr) {
        if (!d.life.traits.contains(tr.id)) { TraitTests.give(d, tr); d.ranksChanged(); }
    }

    static void ratio(GameTestHelper t, String what, double plain, double road) { ratio(t, what, plain, road, OpenRoad.PACE); }

    /** got against plain is want, within TOLERANCE (logged as "[open road]" lines) */
    static void ratio(GameTestHelper t, String what, double plain, double got, double want) {
        double r = got / plain;
        RancherCompanion.LOG.info("[open road] {}: {} -> {} blocks a second, ratio {} (wants {})", what, String.format("%.3f", plain), String.format("%.3f", got), String.format("%.3f", r), String.format("%.3f", want));
        t.assertTrue(Math.abs(r - want) < TOLERANCE * want / OpenRoad.PACE, what + ": " + String.format("%.3f", want) + " of its pace, got " + String.format("%.3f", r) + " (" + plain + " -> " + got + ")");
    }

    /** a walk by navigation, off duty and on the two colony jobs' paces: the holder 1.10, with another holder's aura on it
     *  too still 1.10 */
    @GameTest(template = "field", timeoutTicks = 140)
    public static void theHolderWalksATenthFaster(GameTestHelper t) {
        double[] got = new double[4];
        int[] done = {0};
        PaceTests.pace(t, 3, 3, Ranks.B, 0, v -> { got[0] = v; done[0]++; });
        PaceTests.pace(t, 10, 3, Ranks.B, 0, OpenRoadTests::road, v -> { got[1] = v; done[0]++; });
        PaceTests.pace(t, 17, 3, Ranks.B, 0, d -> { road(d); RoamTraits.roadOn(d, d); }, v -> { got[2] = v; done[0]++; });  /* an aura on a holder each tick */
        PaceTests.pace(t, 24, 3, Ranks.S, 0, OpenRoadTests::road, v -> { got[3] = v; done[0]++; });
        t.succeedWhen(() -> {
            t.assertTrue(done[0] == 4, "walking");
            RancherCompanion.LOG.info("[open road] plain / holder / holder under an aura / holder at S: {}", Arrays.toString(got));
            ratio(t, "on foot", got[0], got[1]);
            ratio(t, "on foot under another holder's aura", got[0], got[2]);
            ratio(t, "on foot at Speed S (against B x S's share)", got[0] * Ranks.more(Ranks.S), got[3]);
        });
    }

    @GameTest(template = "field", timeoutTicks = 140)
    public static void aColonyJobsWalkIsATenthFaster(GameTestHelper t) {
        double[] got = new double[4];
        int[] done = {0};
        PaceTests.pace(t, 3, 3, Ranks.B, ColonyRules.GUARD, v -> { got[0] = v; done[0]++; });
        PaceTests.pace(t, 10, 3, Ranks.B, ColonyRules.GUARD, OpenRoadTests::road, v -> { got[1] = v; done[0]++; });
        PaceTests.pace(t, 17, 2, Ranks.B, ColonyRules.COURIER, v -> { got[2] = v; done[0]++; });
        PaceTests.pace(t, 24, 2, Ranks.B, ColonyRules.COURIER, OpenRoadTests::road, v -> { got[3] = v; done[0]++; });
        t.succeedWhen(() -> {
            t.assertTrue(done[0] == 4, "walking");
            ratio(t, "a guard's walk (own navigation)", got[0], got[1]);
            ratio(t, "a courier's walk (own navigation)", got[2], got[3]);
        });
    }

    /** one bonus, set the same however often, never with the aura's modifier beside it; a ghost holder gets nothing */
    @GameTest(template = "floor", timeoutTicks = 40)
    public static void oneBonusAndNoneForAGhost(GameTestHelper t) {
        DrekkiEntity d = RancherCompanion.DREKKI.get().create(t.getLevel());
        d.moveTo(t.absolutePos(new BlockPos(6, 1, 6)).getCenter());
        t.getLevel().addFreshEntity(d);
        d.life.ranks = Ranks.average();
        var a = d.getAttribute(Attributes.MOVEMENT_SPEED);
        d.ranksChanged();
        double plain = a.getValue();
        RoamTraits.roadOn(d, d);  /* the aura from before it learned */
        t.assertTrue(Math.abs(a.getValue() / plain - (1 + RoamTraits.ROAD_MOB)) < 1e-9, "the aura alone: the root of 1.1 (" + a.getValue() / plain + ")");
        road(d);
        d.ranksChanged(); d.ranksChanged();
        RoamTraits.roadOn(d, d);  /* another holder's aura now passes it by */
        t.assertTrue(Math.abs(a.getValue() / plain - Math.sqrt(OpenRoad.PACE)) < 1e-9 && a.getModifiers().size() == 1,
            "a holder: the root of 1.1 once, one modifier (" + a.getValue() / plain + ", " + a.getModifiers().size() + ")");
        d.life.ghost = true; d.syncLife(); d.ranksChanged();
        t.assertTrue(OpenRoad.pace(d) == 1 && Math.abs(a.getValue() - plain) < 1e-9, "a ghost holder: nothing (" + a.getValue() / plain + ")");
        t.succeed();
    }

    /** ridden on open ground by a rider whose game moves it (the server's own physics, as the rider's game runs them):
     *  1.10 with the trait, not 1.21 (the attribute's root is not read when ridden). Its own batch: its rider is a real
     *  player in the list, which other tests' mobs and learners would see */
    @GameTest(template = "field", timeoutTicks = 200, batch = "open_road_ride")
    public static void ridingAHolderIsATenthFaster(GameTestHelper t) {
        TrailTests.ground(t);
        ride(t, 20, List.of(d -> {}, OpenRoadTests::road), (d, got) -> ratio(t, "ridden", got[0], got[1]));
    }

    /** a checked-out saddled Mature with no traits, ridden forward (+x) along this lane by localRider, once per stage
     *  (each stage set before its run, from the lane's start); its pace in blocks a second per run, the median of six
     *  5-tick windows from tick 10 of 40; then the check, and the rider leaves */
    static void ride(GameTestHelper t, int z, List<java.util.function.Consumer<DrekkiEntity>> stages, java.util.function.BiConsumer<DrekkiEntity, double[]> check) {
        ServerPlayer p = LifeTests.player(t);
        DrekkiEntity d = CombatTests.out(t, p, 3, Diet.RAW, Life.Stance.PASSIVE);
        TraitTests.room(d);
        d.setSaddle(new ItemStack(Items.SADDLE));
        ServerPlayer rider = localRider(t);
        BlockPos start = t.absolutePos(new BlockPos(1, 1, z));
        int n = stages.size();
        double[] got = new double[n];
        double[] last = {0};
        double[] w = new double[6];
        int[] tick = {-1}, run = {0};
        Runnable place = () -> {
            stages.get(run[0]).accept(d);
            d.teleportTo(start.getX() + 0.5, start.getY(), start.getZ() + 0.5);
            d.setDeltaMovement(net.minecraft.world.phys.Vec3.ZERO);
            if (rider.getVehicle() != d) rider.startRiding(d, true);
            tick[0] = 0;
        };
        t.runAfterDelay(5, place);
        t.onEachTick(() -> {
            if (tick[0] < 0 || run[0] >= n) return;
            rider.setYRot(-90); rider.zza = 1; rider.xxa = 0;  /* facing +x, forward held */
            tick[0]++;
            if (tick[0] >= 10 && tick[0] % 5 == 0) {
                if (tick[0] > 10) w[tick[0] / 5 - 3] = (d.getX() - last[0]) * 4;
                last[0] = d.getX();
            }
            if (tick[0] == 40) {
                double[] s = w.clone(); Arrays.sort(s);
                got[run[0]] = (s[2] + s[3]) / 2;
                run[0]++;
                if (run[0] < n) place.run();
            }
        });
        t.succeedWhen(() -> {
            t.assertTrue(run[0] == n && d.getControllingPassenger() == rider, "ridden " + n + " times, steered by its rider (" + d.getControllingPassenger() + ")");
            t.assertTrue(got[0] > 0.5, "it moved under its rider: " + got[0] + " blocks a second");
            check.accept(d, got);
            rider.stopRiding();
            t.getLevel().getServer().getPlayerList().remove(rider);
        });
    }

    /** a rider whose game moves its mount: the server runs the ride's physics as the rider's game does (GameTestHelper's
     *  mock player, which the server never lets steer) */
    static ServerPlayer localRider(GameTestHelper t) {
        var cookie = net.minecraft.server.network.CommonListenerCookie.createInitial(new com.mojang.authlib.GameProfile(UUID.randomUUID(), "Rider"), false);
        ServerPlayer sp = new ServerPlayer(t.getLevel().getServer(), t.getLevel(), cookie.gameProfile(), cookie.clientInformation()) {
            @Override public boolean isSpectator() { return false; }
            @Override public boolean isLocalPlayer() { return true; }
        };
        var connection = new net.minecraft.network.Connection(net.minecraft.network.protocol.PacketFlow.SERVERBOUND);
        new io.netty.channel.embedded.EmbeddedChannel(connection);
        t.getLevel().getServer().getPlayerList().placeNewPlayer(connection, sp, cookie);
        sp.moveTo(t.absolutePos(new BlockPos(1, 1, 20)).getCenter());
        return sp;
    }

    /** a swim (the stroke is linear in the speed value: the swim speed takes the other root) */
    @GameTest(template = "field", timeoutTicks = 200)
    public static void theHolderSwimsATenthFaster(GameTestHelper t) {
        TrailTests.ground(t);
        for (int lane : new int[]{6, 16}) channel(t, lane, 3);
        double[] got = new double[2];
        int[] done = {0};
        swim(t, 6, d -> {}, v -> { got[0] = v; done[0]++; });
        swim(t, 16, OpenRoadTests::road, v -> { got[1] = v; done[0]++; });
        t.succeedWhen(() -> {
            t.assertTrue(done[0] == 2, "swimming");
            t.assertTrue(got[0] > 0.2, "it swam: " + got[0]);
            ratio(t, "swimming", got[0], got[1]);
        });
    }

    /** a water channel along x, 3 wide inside glass, this deep */
    static void channel(GameTestHelper t, int lane, int deep) {
        for (int x = 0; x <= 32; x++) for (int y = 1; y <= deep + 1; y++) for (int dz = -2; dz <= 2; dz++)
            t.setBlock(new BlockPos(x, y, lane + dz), Math.abs(dz) == 2 || x == 0 || x == 32 ? Blocks.GLASS : y == deep + 1 ? Blocks.AIR : Blocks.WATER);
    }

    /** a fresh wild Fledgling swims the channel at this lane (its move control asked each tick); its pace in blocks a
     *  second is the median of eight 10-tick windows from tick 60 */
    static void swim(GameTestHelper t, int z, java.util.function.Consumer<DrekkiEntity> setup, java.util.function.DoubleConsumer out) { swim(t, z, 1.0, setup, out); }

    /** the same at a goal's factor */
    static void swim(GameTestHelper t, int z, double factor, java.util.function.Consumer<DrekkiEntity> setup, java.util.function.DoubleConsumer out) {
        BlockPos start = t.absolutePos(new BlockPos(2, 2, z));
        DrekkiEntity d = RancherCompanion.DREKKI.get().create(t.getLevel());
        d.setLook(2, 7, 0, 1, 0);
        d.life.ranks = Ranks.average();
        d.moveTo(start.getX() + 0.5, start.getY(), start.getZ() + 0.5, -90, 0);
        t.getLevel().addFreshEntity(d);
        d.ranksChanged();
        setup.accept(d);
        double gx = start.getX() + 28.5;
        double[] w = new double[8];
        double[] last = {0};
        int[] tick = {0};
        t.onEachTick(() -> {
            if (tick[0] > 140) return;
            tick[0]++;
            setup.accept(d);  /* a timed aura renewed as its source does */
            d.getMoveControl().setWantedPosition(gx, d.getY(), start.getZ() + 0.5, factor);
            if (tick[0] >= 40 && tick[0] % 10 == 0) {
                if (tick[0] > 60) w[tick[0] / 10 - 7] = (d.getX() - last[0]) * 2;
                last[0] = d.getX();
            }
            if (tick[0] == 140) { double[] s = w.clone(); Arrays.sort(s); out.accept((s[3] + s[4]) / 2); d.discard(); }
        });
    }

    /** a mail trip: its time divided by 1.1, from the courier's record */
    @GameTest(template = "field", timeoutTicks = 200, batch = "mail")
    public static void aMailTripIsATenthShorter(GameTestHelper t) {
        BlockPos h = SiteTests.stable(t, MailKit.H);
        ServerPlayer p = MailKit.player(t, MailKit.H.offset(2, 0, 2)), q = MailKit.player(t, MailKit.H.offset(3, 0, 2));
        var be = MailKit.mailbox(t, p, MailKit.H.offset(2, 0, -3));
        Roster.Entry c = MailKit.courier(t, p, h, be, Ranks.B);
        Letter a = MailKit.send(p, be, q);
        long plain = a.arriveTick - a.sentTick;
        MailKit.arrive(t, a);
        DrekkiEntity d = Ranch.liveOf(c.id);
        if (d != null) { road(d); Ranch.touch(d); }
        else { CompoundTag life = c.save.getCompound("Life"); ListTag tr = life.getList("traits", 8); tr.add(StringTag.valueOf(Trait.OPEN_ROAD.id)); life.put("traits", tr); c.save.put("Life", life); }
        Letter b = MailKit.send(p, be, q);
        long road = b.arriveTick - b.sentTick;
        double r = (double) plain / road;
        RancherCompanion.LOG.info("[open road] mail trip at B: {} -> {} ticks, ratio {}", plain, road, String.format("%.4f", r));
        t.assertTrue(plain == 3 * MailRules.MINUTE && road == Math.round(3 * MailRules.MINUTE / OpenRoad.PACE), "B: 3 minutes, a holder 3 / 1.1 (" + plain + ", " + road + ")");
        t.assertTrue(MailRules.minutesText(Ranks.B, OpenRoad.PACE).equals("2.7") && MailRules.minutesText(Ranks.B, 1).equals("3"), "shown as 2.7 and 3 minutes");
        MailKit.cleanUp(t, p, q);
        t.succeed();
    }

    /** a trail walk's record (no entity): its step per second from the record's Life */
    @GameTest(template = "field", timeoutTicks = 40, batch = "trails_by_day")
    public static void aTrailRecordWalksATenthFarther(GameTestHelper t) {
        TrailTests.ground(t);
        for (int x = 1; x <= 31; x++) TrailTests.print(t, x, 10, Direction.EAST);
        TrailTests.day(t);
        CompoundTag plain = new CompoundTag(), holder = new CompoundTag(), ghost = new CompoundTag();
        ListTag tr = new ListTag(); tr.add(StringTag.valueOf(Trait.OPEN_ROAD.id));
        holder.put("traits", tr); ghost.put("traits", tr.copy()); ghost.putBoolean("ghost", true);
        t.runAfterDelay(3, () -> {
            TrailWalks walks = TrailWalks.get(t.getLevel().getServer());
            double[] far = new double[2];
            CompoundTag[] lives = {plain, holder};
            for (int i = 0; i < 2; i++) {
                TrailWalks.Walk w = new TrailWalks.Walk(UUID.randomUUID(), t.getLevel().dimension(), TrailTests.at(t, 1, 10));
                for (int s = 0; s < 10; s++) walks.walk(t.getLevel(), w, false, TrailWalks.PACE * OpenRoad.pace(lives[i]));
                far[i] = BlockPos.getX(w.node) - t.absolutePos(new BlockPos(1, 1, 10)).getX() + w.progress;
            }
            RancherCompanion.LOG.info("[open road] trail record, 10 s: {} -> {} blocks", far[0], far[1]);
            t.assertTrue(OpenRoad.pace(ghost) == 1, "a ghost's record: no bonus");
            ratio(t, "a trail record", far[0] / 10, far[1] / 10);
            t.succeed();
        });
    }
}
