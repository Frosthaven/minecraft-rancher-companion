package dev.frosthaven.ranchercompanion.test;

import dev.frosthaven.ranchercompanion.RancherCompanion;
import dev.frosthaven.ranchercompanion.entity.DrekkiEntity;
import dev.frosthaven.ranchercompanion.entity.GoHere;
import dev.frosthaven.ranchercompanion.life.Life;
import dev.frosthaven.ranchercompanion.look.Diet;
import dev.frosthaven.ranchercompanion.ranch.Ranch;
import dev.frosthaven.ranchercompanion.ranch.Roster;
import dev.frosthaven.ranchercompanion.ranch.Seats;
import net.minecraft.commands.arguments.EntityAnchorArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * The whistle's Go here (spec, Go here): it walks to the very block looked at and holds; it walks at most 15 blocks,
 * and the last few blocks with no way there it is summoned; on a job seat it is employed (no longer with its owner, Passive), and off the seat it goes home.
 * Create's seats are stood in for by a minecart, so these run without Create.
 */
@GameTestHolder(RancherCompanion.ID)
@PrefixGameTestTemplate(false)
public final class GoHereTests {
    private GoHereTests() {}

    /** the owner looks at the top of a block (relative) */
    private static void lookAt(GameTestHelper t, ServerPlayer p, BlockPos rel) {
        p.lookAt(EntityAnchorArgument.Anchor.EYES, Vec3.atCenterOf(t.absolutePos(rel)).add(0, 0.5, 0));
    }

    @GameTest(template = "floor", timeoutTicks = 300)
    public static void itWalksToTheVeryBlockHoldsThenFollows(GameTestHelper t) {
        ServerPlayer p = LifeTests.player(t);
        DrekkiEntity d = CombatTests.out(t, p, 2, Diet.RAW, Life.Stance.PASSIVE);
        BlockPos floor = new BlockPos(2, 0, 10);
        lookAt(t, p, floor);
        Vec3 from = d.position();
        t.assertTrue(GoHere.command(p), "sent");
        t.assertTrue(d.goHere != null && d.position().equals(from), "with a way there, it walks: not summoned");
        BlockPos stand = t.absolutePos(floor.above());
        long[] arrived = {-1};
        t.onEachTick(() -> {
            if (arrived[0] < 0 && d.goHere == null && d.blockPosition().equals(stand)) {
                arrived[0] = t.getTick();
                t.assertTrue(Math.abs(d.getX() - (stand.getX() + 0.5)) < 0.01 && Math.abs(d.getZ() - (stand.getZ() + 0.5)) < 0.01, "in its middle: " + d.position());
                Roster.Entry e = Ranch.roster(t.getLevel().getServer()).out(p.getUUID());
                t.assertTrue(!d.isStaying() && e != null && e.stay == null && d.held(), "not told to stay: it holds the spot");
                t.runAfterDelay(GoHere.HOLD - 5, () -> t.assertTrue(d.blockPosition().equals(stand), "still there within the hold: " + d.blockPosition()));
                t.runAfterDelay(GoHere.HOLD + 60, () -> {
                    t.assertTrue(!d.held() && d.distanceTo(p) < Vec3.atCenterOf(stand).distanceTo(p.position()) - 2, "after the hold it follows its owner again: " + d.distanceTo(p));
                    t.succeed();
                });
            }
        });
    }

    /** the walkway runs past the test's own loaded area: its chunks are kept ticking while the test runs (else the drekki
     *  freezes where it crosses into one that is not, and the test fails now and then, by where it lands) */
    private static void walkwayTicks(GameTestHelper t) {
        var level = t.getLevel();
        java.util.Set<net.minecraft.world.level.ChunkPos> forced = new java.util.HashSet<>();
        for (int x = 0; x <= 46; x += 4) forced.add(new net.minecraft.world.level.ChunkPos(t.absolutePos(new BlockPos(x, 20, 1))));
        forced.add(new net.minecraft.world.level.ChunkPos(t.absolutePos(new BlockPos(46, 20, 1))));
        for (var c : forced) level.setChunkForced(c.x, c.z, true);
        /* left forced: the game test server ends with the run */
    }

    @GameTest(template = "floor", timeoutTicks = 500)
    public static void itWalksAtMost15Blocks(GameTestHelper t) {
        ServerPlayer p = LifeTests.player(t);
        DrekkiEntity d = CombatTests.out(t, p, 2, Diet.RAW, Life.Stance.PASSIVE);
        /* a long walkway 20 blocks above the floor, clear of the tests around this one */
        for (int x = 0; x <= 46; x++) for (int z = 0; z <= 2; z++) t.setBlock(new BlockPos(x, 20, z), Blocks.STONE);
        walkwayTicks(t);
        Vec3[] from = new Vec3[1];
        t.runAfterDelay(5, () -> {  /* it is placed after the first tick */
            d.moveTo(Vec3.atBottomCenterOf(t.absolutePos(new BlockPos(1, 21, 1))));
            d.setDeltaMovement(Vec3.ZERO);
            from[0] = d.position();
            GoHere.sendTo(d, t.absolutePos(new BlockPos(45, 21, 1)));
            int sent = d.tickCount;
            t.succeedWhen(() -> {
                t.assertTrue(d.goHere == null && d.held(), "it stopped and holds: goHere " + d.goHere + " at " + d.position() + " after " + (d.tickCount - sent)
                    + " ticks, walked " + Math.hypot(d.getX() - from[0].x, d.getZ() - from[0].z) + ", on ground " + d.onGround() + ", goals " + d.goalSelector.getAvailableGoals().stream().filter(g -> g.isRunning()).map(g -> g.getGoal().getClass().getSimpleName()).toList());
                double went = Math.hypot(d.getX() - from[0].x, d.getZ() - from[0].z);
                t.assertTrue(went > 10 && went < 17 && d.getY() > from[0].y - 1, "about 15 blocks along the walkway, not 44: " + went + " at y " + d.getY());
            });
        });
    }

    @GameTest(template = "floor", timeoutTicks = 500)
    public static void aPupWalksAtMost15Blocks(GameTestHelper t) {
        ServerPlayer p = LifeTests.player(t);
        DrekkiEntity d = CombatTests.out(t, p, 1, Diet.RAW, Life.Stance.PASSIVE);
        /* a long walkway 20 blocks above the floor, clear of the tests around this one */
        for (int x = 0; x <= 46; x++) for (int z = 0; z <= 2; z++) t.setBlock(new BlockPos(x, 20, z), Blocks.STONE);
        walkwayTicks(t);
        Vec3[] from = new Vec3[1];
        t.runAfterDelay(5, () -> {  /* it is placed after the first tick */
            d.moveTo(Vec3.atBottomCenterOf(t.absolutePos(new BlockPos(1, 21, 1))));
            d.setDeltaMovement(Vec3.ZERO);
            from[0] = d.position();
            GoHere.sendTo(d, t.absolutePos(new BlockPos(45, 21, 1)));
            t.succeedWhen(() -> {
                t.assertTrue(d.goHere == null && d.held(), "it stopped and holds: goHere " + d.goHere + " at " + d.position());
                double went = Math.hypot(d.getX() - from[0].x, d.getZ() - from[0].z);
                t.assertTrue(went > 10 && went < 17 && d.getY() > from[0].y - 1, "about 15 blocks along the walkway, not 44: " + went + " at y " + d.getY());
            });
        });
    }

    @GameTest(template = "floor", timeoutTicks = 200)
    public static void goHereOnAHostileMobIsAnAttackOrderEvenWhenPassive(GameTestHelper t) {
        ServerPlayer p = LifeTests.player(t);
        DrekkiEntity d = CombatTests.out(t, p, 2, Diet.RAW, Life.Stance.PASSIVE);
        var z = CombatTests.zombie(t, new BlockPos(9, 1, 9));
        t.runAfterDelay(5, () -> {
            p.lookAt(EntityAnchorArgument.Anchor.EYES, z.position().add(0, 1, 0));
            t.assertTrue(GoHere.command(p), "ordered");
            t.assertTrue(d.ordered == z && d.getTarget() == z, "its target is that mob, in Passive");
            t.succeedWhen(() -> t.assertTrue(z.getHealth() < z.getMaxHealth(), "it bites: " + z.getHealth()));
        });
    }

    @GameTest(template = "floor", timeoutTicks = 60)
    public static void aPupIsTooYoungToFight(GameTestHelper t) {
        ServerPlayer p = LifeTests.player(t);
        DrekkiEntity d = CombatTests.out(t, p, 1, Diet.RAW, Life.Stance.AGGRESSIVE);
        var z = CombatTests.zombie(t, new BlockPos(9, 1, 9));
        t.runAfterDelay(5, () -> {
            p.lookAt(EntityAnchorArgument.Anchor.EYES, z.position().add(0, 1, 0));
            t.assertTrue(!GoHere.command(p), "no order for a pup");
            t.assertTrue(d.ordered == null && d.getTarget() == null, "no target");
            t.succeed();
        });
    }

    @GameTest(template = "floor", timeoutTicks = 60)
    public static void goHereElsewhereDropsTheOrder(GameTestHelper t) {
        ServerPlayer p = LifeTests.player(t);
        DrekkiEntity d = CombatTests.out(t, p, 2, Diet.RAW, Life.Stance.PASSIVE);
        var z = CombatTests.zombie(t, new BlockPos(9, 1, 9));
        t.runAfterDelay(5, () -> {
            GoHere.attack(d, z);
            lookAt(t, p, new BlockPos(2, 0, 10));
            t.assertTrue(GoHere.command(p), "sent elsewhere");
            t.runAfterDelay(25, () -> {
                t.assertTrue(d.ordered == null && d.getTarget() == null, "the order and its target are gone: " + d.getTarget());
                t.succeed();
            });
        });
    }

    @GameTest(template = "floor", timeoutTicks = 120)
    public static void noCatchUpTeleportWithin16Blocks(GameTestHelper t) {
        ServerPlayer p = LifeTests.player(t);
        DrekkiEntity d = CombatTests.out(t, p, 2, Diet.RAW, Life.Stance.PASSIVE);
        /* a walkway 20 above the floor: the owner 13 blocks along it from the drekki, a wall between them (no walking) */
        for (int x = 0; x <= 16; x++) t.setBlock(new BlockPos(x, 20, 1), net.minecraft.world.level.block.Blocks.STONE);
        for (int y = 21; y <= 24; y++) for (int z = -2; z <= 4; z++) t.setBlock(new BlockPos(7, y, z), net.minecraft.world.level.block.Blocks.STONE);  /* wider than the drekki: no edge to hug round it */
        t.runAfterDelay(5, () -> {
            p.teleportTo(t.getLevel(), t.absolutePos(new BlockPos(14, 21, 1)).getX() + 0.5, t.absolutePos(new BlockPos(14, 21, 1)).getY(), t.absolutePos(new BlockPos(14, 21, 1)).getZ() + 0.5, 0, 0);
            d.moveTo(Vec3.atBottomCenterOf(t.absolutePos(new BlockPos(1, 21, 1))));
            Vec3 at = d.position();
            t.runAfterDelay(30, () -> {
                double wall = Vec3.atBottomCenterOf(t.absolutePos(new BlockPos(7, 21, 1))).distanceTo(at);
                t.assertTrue(d.position().distanceTo(at) < wall, "13 blocks behind, not teleported past the wall: moved " + d.position().distanceTo(at) + " from " + t.relativePos(BlockPos.containing(at)) + " to " + t.relativePos(d.blockPosition()) + " owner " + t.relativePos(p.blockPosition()));
                t.succeed();
            });
        });
    }

    @GameTest(template = "floor", timeoutTicks = 60)
    public static void withNoWayThereItIsSummoned(GameTestHelper t) {
        ServerPlayer p = LifeTests.player(t);
        DrekkiEntity d = CombatTests.out(t, p, 2, Diet.RAW, Life.Stance.PASSIVE);
        for (int y = 1; y <= 3; y++) t.setBlock(new BlockPos(10, y, 2), Blocks.STONE);  /* a pillar too tall to climb */
        BlockPos top = new BlockPos(10, 3, 2);
        lookAt(t, p, top);
        t.assertTrue(GoHere.command(p), "sent");
        BlockPos stand = t.absolutePos(top.above());
        t.succeedWhen(() -> t.assertTrue(d.goHere == null && d.blockPosition().equals(stand) && d.held() && !d.isStaying(), "summoned onto the pillar, holding: " + d.blockPosition()));
    }

    @GameTest(template = "floor", timeoutTicks = 200)
    public static void onAJobSeatItIsEmployedAndOffItItGoesHome(GameTestHelper t) {
        ServerPlayer p = LifeTests.player(t);
        DrekkiEntity d = CombatTests.out(t, p, 2, Diet.RAW, Life.Stance.AGGRESSIVE);
        ServerLevel level = t.getLevel();
        var cart = EntityType.MINECART.create(level);
        cart.moveTo(Vec3.atBottomCenterOf(t.absolutePos(new BlockPos(9, 1, 9))));
        level.addFreshEntity(cart);
        Seats.Seat seat = new Seats.Seat() {
            @Override public Vec3 at() { return cart.position(); }
            @Override public boolean free() { return !cart.isVehicle(); }
            @Override public boolean sit(Mob mob) { return mob.startRiding(cart, true); }
            @Override public int role() { return Seats.EMPLOYED; }
        };
        Seats before = Seats.Holder.seats;
        Seats.Holder.seats = new Seats() {
            @Override public Seat looked(ServerPlayer pl, double range, double blockDist) { return seat; }
            @Override public Seat at(ServerLevel l, BlockPos pos) { return null; }
        };
        try {
            lookAt(t, p, new BlockPos(9, 0, 9));
            t.assertTrue(GoHere.command(p), "sent to the seat");
        } finally { Seats.Holder.seats = before; }
        Roster r = Ranch.roster(level.getServer());
        t.runAtTickTime(t.getTick() + 120, () -> {
            Roster.Entry e = r.get(d.drekkiId());
            t.assertTrue(d.getVehicle() == cart, "it sat on the seat");
            t.assertTrue(e.where == Roster.Where.WORK && r.out(p.getUUID()) == null, "employed: no longer out with its owner, who may take out another");
            t.assertTrue(d.life.stance == Life.Stance.PASSIVE, "Passive at work: " + d.life.stance);
            d.stopRiding();  /* the train taken apart */
            t.runAfterDelay(60, () -> {
                t.assertTrue(d.isRemoved() && e.where == Roster.Where.HOME && e.home != null, "off its seat, it went home to its hatchery: " + e.where);
                t.succeed();
            });
        });
    }

    @GameTest(template = "floor", timeoutTicks = 200)
    public static void recallFromJobTakesItOffItsSeatToFollow(GameTestHelper t) {
        ServerPlayer p = LifeTests.player(t);
        DrekkiEntity d = CombatTests.out(t, p, 2, Diet.RAW, Life.Stance.PASSIVE);
        ServerLevel level = t.getLevel();
        var cart = EntityType.MINECART.create(level);
        cart.moveTo(Vec3.atBottomCenterOf(t.absolutePos(new BlockPos(9, 1, 9))));
        level.addFreshEntity(cart);
        Seats.Seat seat = new Seats.Seat() {
            @Override public Vec3 at() { return cart.position(); }
            @Override public boolean free() { return !cart.isVehicle(); }
            @Override public boolean sit(Mob mob) { return mob.startRiding(cart, true); }
            @Override public int role() { return Seats.EMPLOYED; }
        };
        Seats before = Seats.Holder.seats;
        Seats.Holder.seats = new Seats() {
            @Override public Seat looked(ServerPlayer pl, double range, double blockDist) { return seat; }
            @Override public Seat at(ServerLevel l, BlockPos pos) { return null; }
        };
        try { lookAt(t, p, new BlockPos(9, 0, 9)); GoHere.command(p); } finally { Seats.Holder.seats = before; }
        Roster r = Ranch.roster(level.getServer());
        t.runAtTickTime(t.getTick() + 120, () -> {
            Roster.Entry e = r.get(d.drekkiId());
            t.assertTrue(e.where == Roster.Where.WORK && d.job() == 1, "employed, the button on: " + e.where + " job " + d.job());
            dev.frosthaven.ranchercompanion.ranch.Jobs.recallFromJob(p, d);
            t.assertTrue(e.where == Roster.Where.OUT && r.out(p.getUUID()) == e, "checked out with its owner again: " + e.where);
            t.assertTrue(!d.isPassenger() && !d.isStaying() && d.job() == 0, "off its seat, following");
            t.succeed();
        });
    }

    /** a stand-in for Create's seats: a minecart seat on "train" W; returnTools hands back paper in place of a schedule */
    private static Seats toolSeats(net.minecraft.world.entity.vehicle.Minecart cart, java.util.UUID w, java.util.List<java.util.UUID> calls) {
        Seats.Seat seat = new Seats.Seat() {
            @Override public Vec3 at() { return cart.position(); }
            @Override public boolean free() { return !cart.isVehicle(); }
            @Override public boolean sit(Mob mob) { return mob.startRiding(cart, true); }
            @Override public int role() { return Seats.CONDUCTOR; }
        };
        return new Seats() {
            @Override public Seat looked(ServerPlayer pl, double range, double blockDist) { return seat; }
            @Override public Seat at(ServerLevel l, BlockPos pos) { return null; }
            @Override public java.util.UUID workplace(Mob mob) { return mob.getVehicle() == cart ? w : null; }
            @Override public void returnTools(ServerPlayer pl, java.util.UUID workplace, java.util.UUID rider) {
                calls.add(workplace);
                if (w.equals(workplace)) pl.getInventory().placeItemBackInInventory(new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.PAPER));
            }
        };
    }

    @GameTest(template = "floor", timeoutTicks = 200)
    public static void recallsHandTheScheduleBack(GameTestHelper t) {
        ServerPlayer p = LifeTests.player(t);
        DrekkiEntity d = CombatTests.out(t, p, 2, Diet.RAW, Life.Stance.PASSIVE);
        ServerLevel level = t.getLevel();
        var cart = EntityType.MINECART.create(level);
        cart.moveTo(Vec3.atBottomCenterOf(t.absolutePos(new BlockPos(9, 1, 9))));
        level.addFreshEntity(cart);
        java.util.UUID w = java.util.UUID.randomUUID();
        java.util.List<java.util.UUID> calls = new java.util.ArrayList<>();
        Seats before = Seats.Holder.seats, tools = toolSeats(cart, w, calls);
        Seats.Holder.seats = tools;  /* only around each call: the tests run side by side */
        try { lookAt(t, p, new BlockPos(9, 0, 9)); GoHere.command(p); } finally { Seats.Holder.seats = before; }
        Roster r = Ranch.roster(level.getServer());
        t.runAtTickTime(t.getTick() + 120, () -> {
            Roster.Entry e = r.get(d.drekkiId());
            t.assertTrue(e.where == Roster.Where.WORK, "conducting: " + e.where);
            Seats.Holder.seats = tools;
            try { dev.frosthaven.ranchercompanion.ranch.Jobs.recallFromJob(p, d); } finally { Seats.Holder.seats = before; }
            {
                t.assertTrue(calls.equals(java.util.List.of(w)) && p.getInventory().countItem(net.minecraft.world.item.Items.PAPER) == 1, "the screen's recall hands it back: " + calls);
                t.assertTrue(e.workplace == null, "its workplace is forgotten off the job");
                t.succeed();
            }
        });
    }

    @GameTest(template = "floor", timeoutTicks = 200)
    public static void aHatcheryRecallHandsItBackAtTheFeetWhenFull(GameTestHelper t) {
        ServerPlayer p = LifeTests.player(t);
        DrekkiEntity d = CombatTests.out(t, p, 2, Diet.RAW, Life.Stance.PASSIVE);
        ServerLevel level = t.getLevel();
        var cart = EntityType.MINECART.create(level);
        cart.moveTo(Vec3.atBottomCenterOf(t.absolutePos(new BlockPos(9, 1, 9))));
        level.addFreshEntity(cart);
        java.util.UUID w = java.util.UUID.randomUUID();
        java.util.List<java.util.UUID> calls = new java.util.ArrayList<>();
        Seats before = Seats.Holder.seats, tools = toolSeats(cart, w, calls);
        Seats.Holder.seats = tools;  /* only around each call: the tests run side by side */
        try { lookAt(t, p, new BlockPos(9, 0, 9)); GoHere.command(p); } finally { Seats.Holder.seats = before; }
        Roster r = Ranch.roster(level.getServer());
        t.runAtTickTime(t.getTick() + 120, () -> {
            Roster.Entry e = r.get(d.drekkiId());
            t.assertTrue(e.where == Roster.Where.WORK, "employed");
            for (int i = 0; i < p.getInventory().items.size(); i++) p.getInventory().items.set(i, new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.STONE, 64));
            Seats.Holder.seats = tools;
            try { Ranch.act(p, t.absolutePos(LifeTests.H), Ranch.Action.CHECK_IN, e.id); } finally { Seats.Holder.seats = before; }
            {
                t.assertTrue(e.where == Roster.Where.HOME && calls.equals(java.util.List.of(w)), "checked in at the hatchery, the schedule handed back: " + e.where + " " + calls);
                var dropped = level.getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class, p.getBoundingBox().inflate(3), it -> it.getItem().is(net.minecraft.world.item.Items.PAPER));
                t.assertTrue(dropped.size() == 1, "a full inventory: at the player's feet, " + dropped.size());
                t.succeed();
            }
        });
    }

    @GameTest(template = "floor", timeoutTicks = 200)
    public static void recallWithAnotherOutSendsItHome(GameTestHelper t) {
        ServerPlayer p = LifeTests.player(t);
        DrekkiEntity d = CombatTests.out(t, p, 2, Diet.RAW, Life.Stance.PASSIVE);
        BlockPos hatchery = t.absolutePos(LifeTests.H);
        ServerLevel level = t.getLevel();
        var cart = EntityType.MINECART.create(level);
        cart.moveTo(Vec3.atBottomCenterOf(t.absolutePos(new BlockPos(9, 1, 9))));
        level.addFreshEntity(cart);
        Seats.Seat seat = new Seats.Seat() {
            @Override public Vec3 at() { return cart.position(); }
            @Override public boolean free() { return !cart.isVehicle(); }
            @Override public boolean sit(Mob mob) { return mob.startRiding(cart, true); }
            @Override public int role() { return Seats.STOCK_KEEPER; }
        };
        Seats before = Seats.Holder.seats;
        Seats.Holder.seats = new Seats() {
            @Override public Seat looked(ServerPlayer pl, double range, double blockDist) { return seat; }
            @Override public Seat at(ServerLevel l, BlockPos pos) { return null; }
        };
        try { lookAt(t, p, new BlockPos(9, 0, 9)); GoHere.command(p); } finally { Seats.Holder.seats = before; }
        Roster r = Ranch.roster(level.getServer());
        t.runAtTickTime(t.getTick() + 120, () -> {
            Roster.Entry e = r.get(d.drekkiId());
            t.assertTrue(e.where == Roster.Where.WORK && e.role == Seats.STOCK_KEEPER && d.job() == Seats.STOCK_KEEPER, "employed as the stock keeper: " + e.where + " role " + e.role);
            dev.frosthaven.ranchercompanion.ranch.Nest.putEgg(p, hatchery, dev.frosthaven.ranchercompanion.item.CreativeEggItem.egg(4));
            dev.frosthaven.ranchercompanion.ranch.Nest.hatch(p, hatchery);
            Roster.Entry second = r.of(p.getUUID()).stream().filter(x -> !x.id.equals(e.id)).findFirst().orElseThrow();
            Ranch.act(p, hatchery, Ranch.Action.CHECK_OUT, second.id);
            t.assertTrue(r.out(p.getUUID()) == second, "another drekki is out");
            dev.frosthaven.ranchercompanion.ranch.Jobs.recallFromJob(p, d);
            t.assertTrue(d.isRemoved() && e.where == Roster.Where.HOME && e.role == 0 && r.out(p.getUUID()) == second, "it went home to its hatchery; the other stays out: " + e.where);
            t.succeed();
        });
    }
}
