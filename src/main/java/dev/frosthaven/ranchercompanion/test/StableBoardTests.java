package dev.frosthaven.ranchercompanion.test;

import dev.frosthaven.ranchercompanion.adventure.BoardData;
import dev.frosthaven.ranchercompanion.adventure.BoardViews;
import dev.frosthaven.ranchercompanion.adventure.ColonyBoards;
import dev.frosthaven.ranchercompanion.block.AdventureBoardBlock;
import dev.frosthaven.ranchercompanion.block.AdventureBoardBlockEntity;
import dev.frosthaven.ranchercompanion.block.MailboxBlock;
import dev.frosthaven.ranchercompanion.block.MailboxBlockEntity;
import dev.frosthaven.ranchercompanion.block.TroughBlock;
import dev.frosthaven.ranchercompanion.compat.minecolonies.ColonyTestKit;
import dev.frosthaven.ranchercompanion.compat.minecolonies.stable.StableTestKit;
import dev.frosthaven.ranchercompanion.mail.MailData;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * The Drekki Stable's mailbox (level 3 on) and Drekki Adventure Board (level 4 on), built from the blueprints through
 * Structurize's placer (spec, "Drekki Adventure Board": blueprint blocks; colony run): the mailbox becomes the colony
 * owner's, the board an ownerless colony board with 7 quests for a member; upgrades keep both blocks as they are (the
 * same block entities, recolored, never a second one, no item dropped); a level 3 stable built before the blueprints had
 * a mailbox gets it from its level 4 upgrade or from a repair; a mirrored stable's board is whole.
 */
@GameTestHolder("rancher_colonies")
@PrefixGameTestTemplate(false)
public final class StableBoardTests {
    private StableBoardTests() {}

    /** the cells in the building's corners holding a block of this class */
    static List<BlockPos> find(ServerLevel l, Object b, Class<?> block) {
        BlockPos[] k = StableTestKit.corners(b);
        List<BlockPos> out = new ArrayList<>();
        for (BlockPos q : BlockPos.betweenClosed(k[0], k[1])) if (block.isInstance(l.getBlockState(q).getBlock())) out.add(q.immutable());
        return out;
    }

    /** the board masters in the building (part 1) */
    static List<BlockPos> masters(ServerLevel l, Object b) {
        return find(l, b, AdventureBoardBlock.class).stream().filter(q -> l.getBlockState(q).getValue(AdventureBoardBlock.PART) == AdventureBoardBlock.MASTER).toList();
    }

    /** the items lying in the building (one block round its corners), removed; their names */
    static List<String> loose(ServerLevel l, Object b) {
        BlockPos[] k = StableTestKit.corners(b);
        var box = new net.minecraft.world.phys.AABB(k[0].getX() - 1, k[0].getY() - 1, k[0].getZ() - 1, k[1].getX() + 2, k[1].getY() + 2, k[1].getZ() + 2);
        List<String> out = new ArrayList<>();
        for (var e : l.getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class, box)) { out.add(e.getItem().toString()); e.discard(); }
        return out;
    }

    /** every part of the board at this master finds it again (its state's part and facing fit its cell) */
    static boolean whole(ServerLevel l, BlockPos master) {
        BlockState m = l.getBlockState(master);
        if (!(m.getBlock() instanceof AdventureBoardBlock)) return false;
        for (int i = 0; i < 6; i++) {
            BlockPos q = AdventureBoardBlock.part(master, m.getValue(AdventureBoardBlock.FACING), i);
            BlockState s = l.getBlockState(q);
            if (!(s.getBlock() instanceof AdventureBoardBlock) || s.getValue(AdventureBoardBlock.PART) != i || !AdventureBoardBlock.master(q, s).equals(master)) return false;
        }
        return true;
    }

    /** the one mailbox, the colony owner's and on the owner's mail list */
    static MailboxBlockEntity ownedMailbox(GameTestHelper t, Object b, ServerPlayer owner, int level) {
        ServerLevel l = t.getLevel();
        List<BlockPos> mail = find(l, b, MailboxBlock.class);
        t.assertTrue(mail.size() == 1, "level " + level + ": one mailbox, found " + mail);
        t.assertTrue(StableTestKit.tagged(b, "mailbox").equals(mail), "level " + level + ": the mailbox is the tagged one " + StableTestKit.tagged(b, "mailbox"));
        MailboxBlockEntity mb = (MailboxBlockEntity) l.getBlockEntity(mail.get(0));
        t.assertTrue(owner.getUUID().equals(mb.owner()), "level " + level + ": the colony owner's mailbox (owner " + mb.owner() + ")");
        t.assertTrue(MailData.get(l.getServer()).mailboxes(owner.getUUID()).contains(mb.at()), "level " + level + ": on the owner's mail list");
        return mb;
    }

    @GameTest(template = "field", timeoutTicks = 400, batch = "stable_boards")
    public static void levelsThreeToFiveHoldOneMailboxAndOneColonyBoard(GameTestHelper t) {
        if (ColonyJobTests.skip(t)) return;
        ServerLevel l = t.getLevel();
        ServerPlayer p = StableTests.player(t, "PostOwner");
        Object c = StableTests.colony(t, p);
        try {
            Object b = StableTestKit.hut(l, c, t.absolutePos(StableTests.BUILT_HUT));
            for (int lv = 1; lv <= 2; lv++) t.assertTrue(StableTestKit.build(b, lv) == null, "level " + lv + " built");
            t.assertTrue(find(l, b, MailboxBlock.class).isEmpty() && find(l, b, AdventureBoardBlock.class).isEmpty(), "level 2: no mailbox, no board");
            t.assertTrue(StableTestKit.build(b, 3) == null, "level 3 built");
            MailboxBlockEntity mb = ownedMailbox(t, b, p, 3);
            t.assertTrue(find(l, b, AdventureBoardBlock.class).isEmpty(), "level 3: no board yet");
            StableTestKit.color(b, 15);  /* red: the trim follows the stable's color */
            StableTestKit.tick(b);
            t.assertTrue(l.getBlockState(mb.getBlockPos()).getValue(TroughBlock.COLOR) == 15, "level 3: the mailbox's trim is the stable's red");
            t.assertTrue(loose(l, b).isEmpty(), "level 3: nothing dropped");
            AdventureBoardBlockEntity board = null;
            for (int lv = 4; lv <= 5; lv++) {
                t.assertTrue(StableTestKit.build(b, lv) == null, "level " + lv + " built");
                t.assertTrue(ownedMailbox(t, b, p, lv) == mb, "level " + lv + ": the same mailbox, never placed again");
                List<BlockPos> ms = masters(l, b);
                t.assertTrue(ms.size() == 1 && find(l, b, AdventureBoardBlock.class).size() == 6 && whole(l, ms.get(0)), "level " + lv + ": one whole board, found masters " + ms);
                t.assertTrue(StableTestKit.tagged(b, "adventure_board").equals(ms), "level " + lv + ": the board is the tagged one");
                AdventureBoardBlockEntity be = (AdventureBoardBlockEntity) l.getBlockEntity(ms.get(0));
                if (board != null) t.assertTrue(be == board, "level " + lv + ": the same board, never placed again");
                board = be;
                t.assertTrue(be.owner() == null, "level " + lv + ": ownerless (owner " + be.owner() + ")");
                ColonyBoards.Colony col = ColonyBoards.at(l, be.getBlockPos());
                t.assertTrue(col != null && col.hatchery().equals(StableTestKit.at(b)), "level " + lv + ": a colony board linked to the stable's hatchery");
                BoardData v = BoardViews.of(p, be);
                t.assertTrue(v.colonyBoard() && v.quests().size() == 7, "level " + lv + ": 7 quests for a member, got " + v.quests().size());
                for (int i = 0; i < 6; i++) t.assertTrue(l.getBlockState(AdventureBoardBlock.part(be.getBlockPos(), l.getBlockState(be.getBlockPos()).getValue(AdventureBoardBlock.FACING), i)).getValue(TroughBlock.COLOR) == 15,
                    "level " + lv + ": board part " + i + " in the stable's red");
                t.assertTrue(l.getBlockState(mb.getBlockPos()).getValue(TroughBlock.COLOR) == 15, "level " + lv + ": the mailbox still red");
                List<String> dropped = loose(l, b);
                t.assertTrue(dropped.isEmpty(), "level " + lv + ": nothing dropped: " + dropped);
            }
            SiteTests.cleanUp(t, p);
            t.succeed();
        } finally { ColonyTestKit.delete((com.minecolonies.api.colony.IColony) c); }
    }

    /** a level 3 stable from before the mailbox (built, then its mailbox taken out, as such a world holds it): nothing
     *  appears by itself; its level 4 upgrade brings the mailbox (the colony owner's) and the board */
    @GameTest(template = "field", timeoutTicks = 400, batch = "stable_boards_old")
    public static void anOldLevelThreeGetsItsMailboxFromTheUpgrade(GameTestHelper t) {
        if (ColonyJobTests.skip(t)) return;
        ServerLevel l = t.getLevel();
        ServerPlayer p = StableTests.player(t, "OldPostOwner");
        Object c = StableTests.colony(t, p);
        try {
            Object b = StableTestKit.hut(l, c, t.absolutePos(StableTests.BUILT_HUT));
            for (int lv = 1; lv <= 3; lv++) t.assertTrue(StableTestKit.build(b, lv) == null, "level " + lv + " built");
            for (BlockPos q : find(l, b, MailboxBlock.class)) l.setBlockAndUpdate(q, Blocks.AIR.defaultBlockState());
            loose(l, b);
            StableTestKit.tick(b);
            t.assertTrue(find(l, b, MailboxBlock.class).isEmpty(), "the old level 3: no mailbox, and none appears on a colony tick");
            t.assertTrue(StableTestKit.build(b, 4) == null, "level 4 built");
            ownedMailbox(t, b, p, 4);
            t.assertTrue(masters(l, b).size() == 1 && whole(l, masters(l, b).get(0)), "level 4: its board");
            SiteTests.cleanUp(t, p);
            t.succeed();
        } finally { ColonyTestKit.delete((com.minecolonies.api.colony.IColony) c); }
    }

    /** the same old level 3 repaired (the hut window's Repair): the repair places the mailbox and the stable gives it to
     *  the colony owner; a second repair changes nothing */
    @GameTest(template = "field", timeoutTicks = 400, batch = "stable_boards_repair")
    public static void aRepairGivesAnOldLevelThreeItsMailbox(GameTestHelper t) {
        if (ColonyJobTests.skip(t)) return;
        ServerLevel l = t.getLevel();
        ServerPlayer p = StableTests.player(t, "RepairOwner");
        Object c = StableTests.colony(t, p);
        try {
            Object b = StableTestKit.hut(l, c, t.absolutePos(StableTests.BUILT_HUT));
            for (int lv = 1; lv <= 3; lv++) t.assertTrue(StableTestKit.build(b, lv) == null, "level " + lv + " built");
            for (BlockPos q : find(l, b, MailboxBlock.class)) l.setBlockAndUpdate(q, Blocks.AIR.defaultBlockState());
            loose(l, b);
            t.assertTrue(StableTestKit.repair(b) == null, "repaired");
            MailboxBlockEntity mb = ownedMailbox(t, b, p, 3);
            t.assertTrue(StableTestKit.level(b) == 3, "still level 3");
            t.assertTrue(StableTestKit.repair(b) == null, "repaired again");
            t.assertTrue(ownedMailbox(t, b, p, 3) == mb, "the same mailbox after a second repair");
            t.assertTrue(loose(l, b).isEmpty(), "nothing dropped");
            SiteTests.cleanUp(t, p);
            t.succeed();
        } finally { ColonyTestKit.delete((com.minecolonies.api.colony.IColony) c); }
    }

    /** the Build Tool's mirror: the board's left and right trade places, and every part still finds its master */
    @GameTest(template = "field", timeoutTicks = 400, batch = "stable_boards_mirror")
    public static void aMirroredStablesBoardIsWhole(GameTestHelper t) {
        if (ColonyJobTests.skip(t)) return;
        ServerLevel l = t.getLevel();
        ServerPlayer p = StableTests.player(t, "MirrorOwner");
        Object c = StableTests.colony(t, p);
        try {
            Object b = StableTestKit.hut(l, c, t.absolutePos(new BlockPos(20, 1, 6)));  /* mirrored, the stable grows east of its hut */
            t.assertTrue(StableTestKit.build(b, 4, true) == null, "level 4 built mirrored");
            List<BlockPos> ms = masters(l, b);
            t.assertTrue(ms.size() == 1 && find(l, b, AdventureBoardBlock.class).size() == 6, "one board of six parts: " + ms);
            BlockPos hut = StableTestKit.hut(b), rel = ms.get(0).subtract(hut);
            org.slf4j.LoggerFactory.getLogger("stable boards").info("mirrored board master at hut {}, facing {}, parts {}", rel.toShortString(),
                l.getBlockState(ms.get(0)).getValue(AdventureBoardBlock.FACING), find(l, b, AdventureBoardBlock.class).stream().map(q -> q.subtract(hut).toShortString() + "=" + l.getBlockState(q).getValue(AdventureBoardBlock.PART)).toList());
            t.assertFalse(rel.equals(new BlockPos(11, 0, 9)), "the build is mirrored (unmirrored, the master stands at hut 11, 0, 9)");
            t.assertTrue(whole(l, ms.get(0)), "every part finds its master");
            t.assertTrue(StableTestKit.tagged(b, "adventure_board").equals(ms), "the tag follows the mirror");
            ownedMailbox(t, b, p, 4);
            t.assertTrue(((AdventureBoardBlockEntity) l.getBlockEntity(ms.get(0))).owner() == null && ColonyBoards.at(l, ms.get(0)) != null, "an ownerless colony board");
            SiteTests.cleanUp(t, p);
            t.succeed();
        } finally { ColonyTestKit.delete((com.minecolonies.api.colony.IColony) c); }
    }
}
