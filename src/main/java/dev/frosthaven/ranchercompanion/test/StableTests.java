package dev.frosthaven.ranchercompanion.test;

import static dev.frosthaven.ranchercompanion.ranch.Access.Group.BREED;
import static dev.frosthaven.ranchercompanion.ranch.Access.Group.CARE;
import static dev.frosthaven.ranchercompanion.ranch.Access.Group.HANDLE;
import static dev.frosthaven.ranchercompanion.ranch.Access.Group.MANAGE;

import dev.frosthaven.ranchercompanion.block.DrekkiBlocks;
import dev.frosthaven.ranchercompanion.block.HatcheryBlockEntity;
import dev.frosthaven.ranchercompanion.block.TroughBlock;
import dev.frosthaven.ranchercompanion.block.TroughBlockEntity;
import dev.frosthaven.ranchercompanion.compat.minecolonies.ColonyTestKit;
import dev.frosthaven.ranchercompanion.compat.minecolonies.stable.StableTestKit;
import dev.frosthaven.ranchercompanion.entity.DrekkiEntity;
import dev.frosthaven.ranchercompanion.item.CreativeEggItem;
import dev.frosthaven.ranchercompanion.look.Diet;
import dev.frosthaven.ranchercompanion.ranch.Access;
import dev.frosthaven.ranchercompanion.ranch.Ranch;
import dev.frosthaven.ranchercompanion.ranch.Roster;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * The Drekki Stable (spec, Part 2) with MineColonies loaded (namespace rancher_colonies, run with -PcolonyTests): the hut
 * places; levels 1 to 5 built through Structurize's placer keep the hatchery's drekki, egg and trough food; the color
 * applies and survives an upgrade; the trough filter rules; the colony's ranks at a stable; the raid hold; each removal
 * path; the colony's border.
 */
@GameTestHolder("rancher_colonies")
@PrefixGameTestTemplate(false)
public final class StableTests {
    private StableTests() {}

    static ServerPlayer player(GameTestHelper t, String name) { return ColonyJobTests.player(t, name); }

    /** a colony with its town hall in a corner of the field (away from a built stable's footprint) */
    static Object colony(GameTestHelper t, ServerPlayer p) { return ColonyTestKit.colony(t.getLevel(), t.absolutePos(new BlockPos(2, 1, 30)), p); }

    /** where a built stable's hut goes: its level 5 (22 wide, 22 deep) fits in the field */
    static final BlockPos BUILT_HUT = new BlockPos(10, 1, 6);

    static GlobalPos at(GameTestHelper t, BlockPos abs) { return GlobalPos.of(t.getLevel().dimension(), abs); }

    /** a stable by hand: the hatchery at (16, 1, 16) of the field, two troughs */
    static Object handStable(GameTestHelper t, Object c, int level) {
        BlockPos h = t.absolutePos(new BlockPos(16, 1, 16));
        for (int x = 8; x <= 24; x++) for (int z = 8; z <= 24; z++) t.setBlock(new BlockPos(x, 0, z), net.minecraft.world.level.block.Blocks.STONE);
        for (int dx = -1; dx <= 1; dx++) for (int dz = -1; dz <= 1; dz++) t.setBlock(new BlockPos(16 + dx, 5, 16 + dz), net.minecraft.world.level.block.Blocks.OAK_PLANKS);
        t.setBlock(new BlockPos(13, 1, 13), net.minecraft.world.level.block.Blocks.TORCH);
        return StableTestKit.stable(t.getLevel(), c, t.absolutePos(new BlockPos(20, 1, 20)), level, h, List.of(h.offset(-2, 0, 0), h.offset(2, 0, 0)));
    }

    @GameTest(template = "field", timeoutTicks = 100, batch = "stable_hut")
    public static void theHutPlacesAndRegisters(GameTestHelper t) {
        if (ColonyJobTests.skip(t)) return;
        ServerPlayer p = player(t, "HutOwner");
        Object c = colony(t, p);
        try {
            Object b = StableTestKit.hut(t.getLevel(), c, t.absolutePos(new BlockPos(16, 1, 20)));
            t.assertTrue(b != null && StableTestKit.level(b) == 0, "a Drekki Stable at level 0");
            t.succeed();
        } finally { ColonyTestKit.delete((com.minecolonies.api.colony.IColony) c); }
    }

    /** a stable saved under the pack's old name loads as MineColonies loads a colony: a new building from its saved data,
     *  with no block entity yet (0.11.3 called setStructurePack there, which threw and dropped the stable, haven.397) */
    @GameTest(template = "field", timeoutTicks = 100, batch = "stable_hut")
    public static void aStableSavedUnderTheOldPackNameLoads(GameTestHelper t) {
        if (ColonyJobTests.skip(t)) return;
        ServerPlayer p = player(t, "OldPackOwner");
        Object c = colony(t, p);
        try {
            var b = (com.minecolonies.api.colony.buildings.IBuilding) StableTestKit.hut(t.getLevel(), c, t.absolutePos(new BlockPos(16, 1, 20)));
            var reg = t.getLevel().registryAccess();
            net.minecraft.nbt.CompoundTag tag = b.serializeNBT(reg);
            t.assertTrue(dev.frosthaven.ranchercompanion.compat.minecolonies.stable.StableCompat.PACK.equals(tag.getString("pack")), "saved with the pack name: " + tag.getString("pack"));
            tag.putString("pack", dev.frosthaven.ranchercompanion.compat.minecolonies.stable.StableCompat.OLD_PACK);
            t.getLevel().setBlockAndUpdate(b.getPosition(), net.minecraft.world.level.block.Blocks.AIR.defaultBlockState());  /* as at a server start: the colony loads before the hut's chunk, no block entity */
            var loaded = com.minecolonies.api.colony.buildings.registry.IBuildingDataManager.getInstance()
                .createFrom((com.minecolonies.api.colony.IColony) c, tag, reg);
            t.assertTrue(loaded != null, "the stable loads");
            t.assertTrue(dev.frosthaven.ranchercompanion.compat.minecolonies.stable.StableCompat.PACK.equals(loaded.getStructurePack()), "with the new pack name: " + loaded.getStructurePack());
            t.assertTrue(loaded.getPosition().equals(b.getPosition()), "at its hut");
            t.succeed();
        } finally { ColonyTestKit.delete((com.minecolonies.api.colony.IColony) c); }
    }

    @GameTest(template = "field", timeoutTicks = 400, batch = "stable_build")
    public static void levelsOneToFiveKeepTheStablesState(GameTestHelper t) {
        if (ColonyJobTests.skip(t)) return;
        ServerLevel l = t.getLevel();
        ServerPlayer p = player(t, "Builder");
        Object c = colony(t, p);
        try {
            Object b = StableTestKit.hut(l, c, t.absolutePos(BUILT_HUT));
            String err = StableTestKit.build(b, 1);
            t.assertTrue(err == null, "level 1 built: " + err);
            BlockPos h = StableTestKit.hatchery(b);
            t.assertTrue(h != null && l.getBlockEntity(h) instanceof HatcheryBlockEntity && StableTestKit.troughs(b).size() == 4,
                "the blueprint's hatchery and four troughs are the stable's: " + h + ", " + StableTestKit.troughs(b));
            HatcheryBlockEntity be = (HatcheryBlockEntity) l.getBlockEntity(h);
            t.assertTrue(p.getUUID().equals(be.owner()) && Access.may(p, p.getUUID(), at(t, h), MANAGE), "the colony owner's, by rank (owner " + be.owner() + ", colony owner " + p.getUUID() + ")");
            Roster.Entry e = SiteTests.hatch(t, p, h);
            dev.frosthaven.ranchercompanion.ranch.Nest.putEgg(p, h, CreativeEggItem.egg(1));
            BlockPos tr = StableTestKit.troughs(b).get(0);
            TroughBlock.fill(l, tr, new ItemStack(Items.CARROT, 20));
            for (int level = 2; level <= 5; level++) {
                err = StableTestKit.build(b, level);
                t.assertTrue(err == null && StableTestKit.level(b) == level, "level " + level + " built: " + err);
                t.assertTrue(h.equals(StableTestKit.hatchery(b)), "level " + level + ": the hatchery stands where it stood");
                t.assertTrue(e.livesAt(at(t, h)), "level " + level + ": its drekki still lives there (" + e.where + ")");
                t.assertTrue(l.getBlockEntity(h) instanceof HatcheryBlockEntity x && x.hasEgg() && p.getUUID().equals(x.owner()), "level " + level + ": the egg is in the nest");
                t.assertTrue(l.getBlockEntity(tr) instanceof TroughBlockEntity tb && tb.items().get(0).is(Items.CARROT) && tb.items().get(0).getCount() == 20,
                    "level " + level + ": the trough's food is kept");
            }
            SiteTests.cleanUp(t, p);
            t.succeed();
        } finally { ColonyTestKit.delete((com.minecolonies.api.colony.IColony) c); }
    }

    /** a tier edit marks the stable's view for sending at once (the open Stable tab's grid follows), a second within 2 s
     *  waits for a later colony tick */
    @GameTest(template = "field", timeoutTicks = 200, batch = "stable_tiers")
    public static void aTierEditResendsTheStableTab(GameTestHelper t) {
        if (ColonyJobTests.skip(t)) return;
        ServerPlayer p = player(t, "Tiers");
        Object c = colony(t, p);
        try {
            Object b = StableTestKit.hut(t.getLevel(), c, t.absolutePos(BUILT_HUT));
            t.assertTrue(StableTestKit.build(b, 1) == null, "level 1 built");
            GlobalPos at = StableTestKit.at(b);
            StableTestKit.tick(b);
            StableTestKit.clearDirty(b);
            int[] was = dev.frosthaven.ranchercompanion.ranch.AccessModes.tiers(dev.frosthaven.ranchercompanion.ranch.Hatcheries.get(t.getLevel().getServer()).get(at), dev.frosthaven.ranchercompanion.ranch.AccessModes.COLONY);
            t.assertTrue(dev.frosthaven.ranchercompanion.ranch.AccessModes.setTier(t.getLevel().getServer(), at, 1, was[1] ^ Access.Group.TAKE_OUT.bit), "the stable follows its colony");
            t.assertTrue(StableTestKit.dirty(b), "the tier edit marked the tab's view");
            StableTestKit.clearDirty(b);
            dev.frosthaven.ranchercompanion.ranch.AccessModes.setTier(t.getLevel().getServer(), at, 1, was[1]);
            t.assertFalse(StableTestKit.dirty(b), "a second edit within 2 s waits");
            t.runAfterDelay(45, () -> {
                StableTestKit.tick(b);
                t.assertTrue(StableTestKit.dirty(b), "the held edit went with a later colony tick");
                ColonyTestKit.delete((com.minecolonies.api.colony.IColony) c);
                t.succeed();
            });
        } catch (RuntimeException e) { ColonyTestKit.delete((com.minecolonies.api.colony.IColony) c); throw e; }
    }

    @GameTest(template = "field", timeoutTicks = 400, batch = "stable_color")
    public static void theColorAppliesAndSurvivesAnUpgrade(GameTestHelper t) {
        if (ColonyJobTests.skip(t)) return;
        ServerLevel l = t.getLevel();
        ServerPlayer p = player(t, "Dyer");
        Object c = colony(t, p);
        try {
            Object b = StableTestKit.hut(l, c, t.absolutePos(BUILT_HUT));
            StableTestKit.build(b, 2);  /* level 2: tufted leather on the walls */
            int lime = 6;  /* undyed, white, orange, magenta, light blue, yellow, lime */
            StableTestKit.color(b, lime);
            StableTestKit.tick(b);
            BlockPos h = StableTestKit.hatchery(b), back = h.offset(0, 2, -1);
            t.assertTrue(l.getBlockState(h).getValue(TroughBlock.COLOR) == lime && l.getBlockState(StableTestKit.troughs(b).get(0)).getValue(TroughBlock.COLOR) == lime,
                "the hatchery and troughs take the color");
            t.assertTrue(l.getBlockState(back).is(DrekkiBlocks.TUFTED.get(lime).get()), "the tufted leather takes it: " + l.getBlockState(back));
            StableTestKit.build(b, 3);
            t.assertTrue(l.getBlockState(back).is(DrekkiBlocks.TUFTED.get(lime).get()) && l.getBlockState(h).getValue(TroughBlock.COLOR) == lime,
                "after the upgrade: still lime");
            t.succeed();
        } finally { ColonyTestKit.delete((com.minecolonies.api.colony.IColony) c); }
    }

    @GameTest(template = "field", timeoutTicks = 200, batch = "stable_food")
    public static void theTroughIsTheRanchersFilter(GameTestHelper t) {
        if (ColonyJobTests.skip(t)) return;
        ServerLevel l = t.getLevel();
        ServerPlayer p = player(t, "Feeder");
        Object c = colony(t, p);
        try {
            Object b = handStable(t, c, 1);
            BlockPos tr = StableTestKit.troughs(b).get(0);
            List<net.minecraft.world.item.Item> root = dev.frosthaven.ranchercompanion.compat.minecolonies.stable.StableFood.foods(Diet.ROOT);
            t.assertTrue(StableTestKit.asks(b, tr, Diet.ROOT).equals(root), "a trough that never held food: any food of its diet");
            TroughBlock.fill(l, tr, new ItemStack(Items.CARROT, 4));
            StableTestKit.tick(b);
            t.assertTrue(StableTestKit.asks(b, tr, Diet.ROOT).equals(root), "the colony has no carrots: any other food of the diet");
            Object w = StableTestKit.warehouse(l, c, t.absolutePos(new BlockPos(4, 1, 24)));
            StableTestKit.stock(w, new ItemStack(Items.CARROT, 16));
            t.assertTrue(StableTestKit.asks(b, tr, Diet.ROOT).equals(List.of(Items.CARROT)), "the colony has carrots: the trough's food first ("
                + StableTestKit.filterInfo(b, tr) + ", warehouse holds " + ColonyTestKit.count(w, Items.CARROT) + ")");
            ((TroughBlockEntity) l.getBlockEntity(tr)).take(64, false);
            StableTestKit.tick(b);
            t.assertTrue(StableTestKit.asks(b, tr, Diet.ROOT).equals(List.of(Items.CARROT)), "emptied: its last food is still the filter");
            StableTestKit.rancher(b);
            Roster.Entry e = SiteTests.hatch(t, p, StableTestKit.hatchery(b));
            t.assertTrue(dev.frosthaven.ranchercompanion.ranch.Mentors.timePasses(l.getServer(), e), "a rancher at work raises the stable's drekki (no mentor drekki)");
            SiteTests.cleanUp(t, p);
            t.succeed();
        } finally { ColonyTestKit.delete((com.minecolonies.api.colony.IColony) c); }
    }

    @GameTest(template = "field", timeoutTicks = 200, batch = "stable_ranks")
    public static void theColonysRanksAnswerAtAStable(GameTestHelper t) {
        if (ColonyJobTests.skip(t)) return;
        ServerPlayer p = player(t, "Chief"), officer = player(t, "Officer"), friend = player(t, "Friend"), stranger = player(t, "Stranger");
        Object c = colony(t, p);
        try {
            Object b = handStable(t, c, 1);
            BlockPos h = StableTestKit.hatchery(b);
            var ic = (com.minecolonies.api.colony.IColony) c;
            ColonyTestKit.rank(ic, officer, "officer");
            ColonyTestKit.rank(ic, friend, "friend");
            Roster.Entry e = SiteTests.hatch(t, p, h);
            var srv = t.getLevel().getServer();
            t.assertTrue(Access.may(srv, officer.getUUID(), p.getUUID(), at(t, h), Access.Group.MANAGE), "an officer manages the hatchery (check in, mentor settings)");
            for (Access.Group g : Access.Group.values()) {
                /* Part 2 review, finding 6: ranks give Care on any drekki; Handle, Breed, Manage of a given drekki stay its owner's */
                t.assertTrue(Access.may(officer, e, g) == (g == CARE || g == MANAGE), "an officer on the stable owner's drekki: the first tier's defaults (Care, Manage), " + g);
                t.assertTrue(Access.may(friend, e, g) == (g == CARE || g == MANAGE), "a friend may Care and Manage by default: " + g);
                t.assertFalse(Access.may(stranger, e, g), "a neutral player may nothing: " + g);
            }
            Ranch.act(officer, h, Ranch.Action.RELEASE, e.id);
            Ranch.act(officer, h, Ranch.Action.CHECK_OUT, e.id);
            t.assertTrue(Ranch.roster(t.getLevel().getServer()).get(e.id) != null && e.livesAt(at(t, h)), "owner-only stays with the drekki's owner: no release, no check out");
            /* an egg is its owner's: the chief's egg neither taken nor hatched by the officer */
            dev.frosthaven.ranchercompanion.ranch.Nest.putEgg(p, h, dev.frosthaven.ranchercompanion.item.CreativeEggItem.egg(4));
            int before = Ranch.roster(srv).of(officer.getUUID()).size();
            dev.frosthaven.ranchercompanion.ranch.Nest.hatch(officer, h);
            t.assertTrue(t.getLevel().getBlockEntity(h) instanceof dev.frosthaven.ranchercompanion.block.HatcheryBlockEntity be && be.hasEgg()
                && Ranch.roster(srv).of(officer.getUUID()).size() == before, "the officer cannot hatch the chief's egg");
            dev.frosthaven.ranchercompanion.ranch.Nest.hatch(p, h);
            Roster.Entry mine = SiteTests.hatch(t, officer, h);
            t.assertTrue(officer.getUUID().equals(mine.owner) && mine.livesAt(at(t, h)), "a manager hatches their own egg at the stable: the drekki is the egg's owner's");
            SiteTests.cleanUp(t, p);
            SiteTests.cleanUp(t, officer);
            t.succeed();
        } finally { ColonyTestKit.delete((com.minecolonies.api.colony.IColony) c); }
    }

    /** a colonist with nothing to do walks to a drekki at home at the stable and pets it (spec, Part 3): Recently pet */
    @GameTest(template = "field", timeoutTicks = 600, batch = "stable_raid")
    public static void aColonistPetsAStableDrekki(GameTestHelper t) {
        if (ColonyJobTests.skip(t)) return;
        t.getLevel().setDayTime(1000);
        ServerPlayer p = player(t, "Petted");
        Object c = colony(t, p);
        Object b = handStable(t, c, 1);
        Roster.Entry e = SiteTests.hatch(t, p, StableTestKit.hatchery(b));
        DrekkiEntity d = Ranch.liveOf(e.id);
        Object citizen = ColonyTestKit.citizen((com.minecolonies.api.colony.IColony) c, t.getLevel(), d.blockPosition().offset(4, 0, 0));
        long before = d.life.petUntil;
        int[] waits = {0};
        t.succeedWhen(() -> {
            if (waits[0]++ % 20 == 0) ColonyTestKit.petDue(d);
            ColonyTestKit.idle(citizen);  /* the citizen's AI is attached on its first ticks */
            t.assertTrue(d.life.petUntil > before, "a colonist pets the stable's drekki (Recently pet; citizen " + ColonyTestKit.aiState(citizen) + "; " + ColonyTestKit.petWhy(d) + ")");
            t.assertTrue(ColonyTestKit.petHappiness(citizen) > 1, "and is happier for it");
            SiteTests.cleanUp(t, p);
            ColonyTestKit.delete((com.minecolonies.api.colony.IColony) c);
        });
    }

    @GameTest(template = "field", timeoutTicks = 200, batch = "stable_raid")
    public static void inARaidItsDrekkiStayHome(GameTestHelper t) {
        if (ColonyJobTests.skip(t)) return;
        ServerPlayer p = player(t, "Raided");
        Object c = colony(t, p);
        try {
            Object b = handStable(t, c, 1);
            Roster.Entry e = SiteTests.hatch(t, p, StableTestKit.hatchery(b));
            DrekkiEntity d = Ranch.liveOf(e.id);
            var z = CombatTests.zombie(t, new BlockPos(16, 1, 10));
            d.setTarget(z);
            StableTestKit.raided(b, true);
            t.assertTrue(dev.frosthaven.ranchercompanion.ranch.Stables.holdHome.test(d) && d.getTarget() == null, "a raid: it holds home and leaves its fight");
            StableTestKit.raided(b, false);
            t.assertFalse(dev.frosthaven.ranchercompanion.ranch.Stables.holdHome.test(d), "the raid over: free again");
            SiteTests.cleanUp(t, p);
            t.succeed();
        } finally { ColonyTestKit.delete((com.minecolonies.api.colony.IColony) c); }
    }

    /** each way a stable goes leaves its drekki at No hatchery, its egg and food on the ground */
    static void removalLeaves(GameTestHelper t, String name, int how) {
        ServerLevel l = t.getLevel();
        ServerPlayer p = player(t, name);
        Object c = colony(t, p);
        Object b = handStable(t, c, 1);
        BlockPos h = StableTestKit.hatchery(b), tr = StableTestKit.troughs(b).get(0);
        Roster.Entry e = SiteTests.hatch(t, p, h);
        dev.frosthaven.ranchercompanion.ranch.Nest.putEgg(p, h, CreativeEggItem.egg(1));
        TroughBlock.fill(l, tr, new ItemStack(Items.CARROT, 5));
        Roster.Entry worker = null;
        if (how == 2) {  /* a drekki of the stable at a colony job: its job ends with the hatchery (Part 2 review, findings 2 and 3) */
            worker = SiteTests.hatch(t, p, h);
            DrekkiEntity wd = Ranch.liveOf(worker.id);
            wd.setLook(3, wd.line(), wd.diet(), dev.frosthaven.ranchercompanion.look.Astral.LUNAR, wd.horn());
            Ranch.act(p, h, Ranch.Action.CHECK_OUT, worker.id);
            wd = Ranch.liveOf(worker.id);
            dev.frosthaven.ranchercompanion.ranch.Jobs.employColony(wd, dev.frosthaven.ranchercompanion.ranch.ColonyRules.GUARD, ((com.minecolonies.api.colony.IColony) c).getID(), at(t, h.offset(4, 0, 4)));
            t.assertTrue(worker.where == Roster.Where.WORK && at(t, h).equals(worker.base), "employed from the stable (" + worker.where + ", base " + worker.base + ")");
        }
        try {
            switch (how) {
                case 0 -> StableTestKit.destroy(b);                                     /* hut broken, picked up or moved */
                case 1 -> ColonyTestKit.delete((com.minecolonies.api.colony.IColony) c); /* colony deleted */
                default -> StableTestKit.deconstructHatchery(b);                        /* a builder takes it down */
            }
            t.assertTrue(e.where == Roster.Where.NONE, "its drekki at No hatchery (" + e.where + ")");
            if (worker != null) t.assertTrue(worker.where != Roster.Where.WORK && worker.role == 0, "the hatchery mined: its colony job ended (" + worker.where + ")");
            var eggs = l.getEntitiesOfClass(ItemEntity.class, new AABB(h).inflate(4), x -> x.getItem().is(dev.frosthaven.ranchercompanion.item.DrekkiItems.INTRIGUING_EGG.get()));
            t.assertTrue(!eggs.isEmpty(), "the egg dropped");
            if (how != 2) {
                var food = l.getEntitiesOfClass(ItemEntity.class, new AABB(tr).inflate(4), x -> x.getItem().is(Items.CARROT));
                t.assertTrue(!food.isEmpty(), "the trough's food dropped");
            }
            t.assertFalse(l.getBlockState(h).getBlock() instanceof dev.frosthaven.ranchercompanion.block.HatcheryBlock, "no working hatchery left");
            SiteTests.cleanUp(t, p);
            t.succeed();
        } finally { if (how != 1) ColonyTestKit.delete((com.minecolonies.api.colony.IColony) c); }
    }

    @GameTest(template = "field", timeoutTicks = 200, batch = "stable_removed")
    public static void aRemovedHutLeavesNoHatchery(GameTestHelper t) { if (!ColonyJobTests.skip(t)) removalLeaves(t, "Broken", 0); }

    @GameTest(template = "field", timeoutTicks = 200, batch = "stable_colony_gone")
    public static void aDeletedColonyLeavesNoHatchery(GameTestHelper t) { if (!ColonyJobTests.skip(t)) removalLeaves(t, "Deleted", 1); }

    @GameTest(template = "field", timeoutTicks = 200, batch = "stable_deconstructed")
    public static void aDeconstructedStableLeavesNoHatchery(GameTestHelper t) { if (!ColonyJobTests.skip(t)) removalLeaves(t, "Taken", 2); }

    @GameTest(template = "field", timeoutTicks = 300, batch = "stable_border")
    public static void itsDrekkiNeverWanderOutOfTheColony(GameTestHelper t) {
        if (ColonyJobTests.skip(t)) return;
        ServerLevel l = t.getLevel();
        ServerPlayer p = player(t, "Border");
        Object c = colony(t, p);
        try {
            Object b = handStable(t, c, 1);
            GlobalPos h = StableTestKit.at(b);
            var ic = (com.minecolonies.api.colony.IColony) c;
            BlockPos far = null;
            for (int dx = 16; dx <= 512 && far == null; dx += 16) {  /* the first loaded spot east of the claim */
                BlockPos q = h.pos().offset(dx, 0, 0);
                l.getChunk(q);
                if (!ic.isCoordInColony(l, q)) far = q;
            }
            t.assertTrue(far != null, "a spot outside the colony");
            t.assertFalse(dev.frosthaven.ranchercompanion.ranch.Stables.mayRoam.test(h, GlobalPos.of(l.dimension(), far)), "outside the border: no wander there");
            t.assertTrue(dev.frosthaven.ranchercompanion.ranch.Stables.mayRoam.test(h, h), "inside: yes (" + ic.isCoordInColony(l, h.pos()) + ", town hall "
                + ic.isCoordInColony(l, t.absolutePos(new BlockPos(2, 1, 30))) + ", center " + ic.getCenter().toShortString() + ")");
            Roster.Entry e = SiteTests.hatch(t, p, h.pos());
            DrekkiEntity d = Ranch.liveOf(e.id);
            for (long s : d.pen()) {
                BlockPos q = new BlockPos(dev.frosthaven.ranchercompanion.ranch.Flood.x(s), dev.frosthaven.ranchercompanion.ranch.Flood.y(s), dev.frosthaven.ranchercompanion.ranch.Flood.z(s));
                t.assertTrue(ic.isCoordInColony(l, q), "every pen spot inside the colony: " + q.toShortString());
            }
            d.moveTo(far.getX() + 0.5, far.getY() + 1, far.getZ() + 0.5);
            BlockPos home = h.pos();
            t.succeedWhen(() -> {  /* the colony held as Object here: a lambda must not take a MineColonies type */
                DrekkiEntity now = Ranch.liveOf(e.id);  /* the same drekki, or its copy put back at the hatchery */
                t.assertTrue(now != null && now.blockPosition().distSqr(home) < 16 * 16, "found outside, it is brought home (" + (now == null ? "not live" : now.blockPosition().toShortString()) + ")");
                SiteTests.cleanUp(t, p);
                ColonyTestKit.delete((com.minecolonies.api.colony.IColony) c);
            });
        } catch (RuntimeException ex) { ColonyTestKit.delete((com.minecolonies.api.colony.IColony) c); throw ex; }
    }

    /** another player's Mature with a night eye: hatched at its own hatchery, out with them beside a hut, its base the
     *  given hatchery (a stable's, or its own plain one) */
    static DrekkiEntity guardOf(GameTestHelper t, ServerPlayer q, BlockPos hatchRel, BlockPos nearRel, GlobalPos base) {
        BlockPos h = t.absolutePos(hatchRel);
        t.setBlock(hatchRel, DrekkiBlocks.HATCHERY.get());
        t.setBlock(hatchRel.offset(0, 4, 0), net.minecraft.world.level.block.Blocks.OAK_PLANKS);
        q.moveTo(t.absoluteVec(hatchRel.offset(1, 0, 1).getCenter()));
        Roster.Entry e = SiteTests.hatch(t, q, h);
        Ranch.act(q, h, Ranch.Action.CHECK_OUT, e.id);
        DrekkiEntity d = Ranch.liveOf(e.id);
        d.setLook(3, d.line(), d.diet(), dev.frosthaven.ranchercompanion.look.Astral.LUNAR, d.horn());
        if (base != null) Ranch.roster(t.getLevel().getServer()).setBase(e, base);
        BlockPos at = t.absolutePos(nearRel);
        d.moveTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5);
        return d;
    }

    @GameTest(template = "floor", timeoutTicks = 300, batch = "stable_slots")
    public static void aStablesSlotsLimitHiresAndOldJobsStay(GameTestHelper t) {
        if (ColonyJobTests.skip(t)) return;
        var k = ColonyJobTests.colony(t, "Slots", dev.frosthaven.ranchercompanion.look.Astral.LUNAR, 3, false, 2);
        try {
            var l = t.getLevel();
            GlobalPos stable = at(t, t.absolutePos(LifeTests.H));
            ColonyTestKit.hire(k.p(), k.hutPos(), k.d());
            t.assertTrue(ColonyJobTests.entry(t, k.d()).where == Roster.Where.WORK, "the stable's first: hired (1 of 2)");
            BlockPos t2 = new BlockPos(11, 1, 1), t3 = new BlockPos(11, 1, 9);
            ColonyTestKit.guardTower(l, k.c(), t.absolutePos(t2), 1);
            ColonyTestKit.guardTower(l, k.c(), t.absolutePos(t3), 1);
            ServerPlayer q = player(t, "Second"), r = player(t, "Third"), old = player(t, "Veteran");
            ColonyTestKit.rank(k.c(), q, "officer");
            ColonyTestKit.rank(k.c(), r, "officer");
            ColonyTestKit.rank(k.c(), old, "officer");  /* a rank that manages huts (the sweep's own rule) */
            DrekkiEntity d2 = guardOf(t, q, new BlockPos(3, 1, 9), t2.offset(-1, 0, 1), stable);
            ColonyTestKit.hire(q, t.absolutePos(t2), d2);
            t.assertTrue(ColonyJobTests.entry(t, d2).where == Roster.Where.WORK, "the stable's second: hired (2 of 2) " + ColonyTestKit.why(q, t.absolutePos(t2), d2));
            DrekkiEntity d3 = guardOf(t, r, new BlockPos(3, 1, 11), t3.offset(-1, 0, 1), stable);
            String why = ColonyTestKit.why(r, t.absolutePos(t3), d3);
            ColonyTestKit.hire(r, t.absolutePos(t3), d3);
            t.assertTrue(ColonyJobTests.entry(t, d3).where == Roster.Where.OUT && why.contains("stable_full"), "the third: refused, the stable's slots are full (" + why + ")");
            /* a drekki employed before the stables (its base a plain hatchery): its job stays */
            DrekkiEntity d4 = guardOf(t, old, new BlockPos(9, 1, 3), t3.offset(-1, 0, -1), null);
            dev.frosthaven.ranchercompanion.ranch.Jobs.employColony(d4, dev.frosthaven.ranchercompanion.ranch.ColonyRules.GUARD, k.c().getID(), GlobalPos.of(l.dimension(), t.absolutePos(t3)));
            ColonyTestKit.sweepLater(l.getServer());
            t.assertTrue(ColonyJobTests.entry(t, d4).where == Roster.Where.WORK, "employed before the stables: kept (" + ColonyJobTests.entry(t, d4).where + ")");
            t.assertTrue(ColonyJobTests.entry(t, d2).where == Roster.Where.WORK && ColonyJobTests.entry(t, k.d()).where == Roster.Where.WORK, "the stable's two keep their jobs");
            for (ServerPlayer x : new ServerPlayer[]{k.p(), q, r, old}) SiteTests.cleanUp(t, x);
            t.succeed();
        } finally { ColonyJobTests.done(t, k); }
    }

    @GameTest(template = "floor", timeoutTicks = 20, batch = "stable_crafters")
    public static void theBlacksmithAndFletcherKnowDrekkiGear(GameTestHelper t) {
        if (ColonyJobTests.skip(t)) return;
        List<String> smith = StableTestKit.crafterOutputs("blacksmith_crafting"), fletcher = StableTestKit.crafterOutputs("fletcher_crafting");
        for (String id : List.of("stone_barding", "iron_barding", "gold_barding", "diamond_barding", "netherite_barding"))
            t.assertTrue(smith.contains("rancher_companion:" + id), "the Blacksmith makes " + id + " (pre-taught: its leather rule is for taught recipes)");
        for (String id : List.of("wood_barding", "leather_barding", "satchel", "saddlebag", "iron_saddlebag", "gold_saddlebag", "diamond_saddlebag", "netherite_saddlebag"))
            t.assertTrue(fletcher.contains("rancher_companion:" + id), "the Fletcher makes " + id);
        t.assertFalse(smith.contains("rancher_companion:leather_barding") || smith.contains("rancher_companion:wood_barding"), "leather and wood barding are the Fletcher's");
        /* and with MineColonies loaded the server start never dismisses colony drekki (Part 2 review, finding 1) */
        t.assertFalse(dev.frosthaven.ranchercompanion.RancherCompanion.COLONY_GONE_CLEANUP, "no start cleanup with MineColonies loaded");
        List<String> bad = StableTestKit.crafterMismatches(t.getLevel().getServer());
        t.assertTrue(bad.isEmpty(), "a colony pays what a player pays: " + bad);
        t.succeed();
    }
}
