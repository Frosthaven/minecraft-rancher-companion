package dev.frosthaven.ranchercompanion.client;

import static dev.frosthaven.ranchercompanion.client.SelfTest.at;
import static dev.frosthaven.ranchercompanion.client.SelfTest.close;
import static dev.frosthaven.ranchercompanion.client.SelfTest.cmd;
import static dev.frosthaven.ranchercompanion.client.SelfTest.quiet;
import static dev.frosthaven.ranchercompanion.client.SelfTestBoard.bs;
import static dev.frosthaven.ranchercompanion.client.SelfTestBoard.park;
import static dev.frosthaven.ranchercompanion.client.SelfTestBoard.shot;
import static dev.frosthaven.ranchercompanion.client.SelfTestBoard.shown;
import static dev.frosthaven.ranchercompanion.client.SelfTestMail.server;

import dev.frosthaven.ranchercompanion.adventure.BoardData;
import dev.frosthaven.ranchercompanion.block.AdventureBoardBlock;
import dev.frosthaven.ranchercompanion.block.DrekkiBlocks;
import dev.frosthaven.ranchercompanion.compat.minecolonies.stable.StableBoardKit;
import dev.frosthaven.ranchercompanion.compat.minecolonies.stable.StableSelfKit;
import dev.frosthaven.ranchercompanion.compat.minecolonies.stable.StableTestKit;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/**
 * The colony board (`./gradlew runSelfTestBoard -Prancher_boardcolony`, MineColonies in run/mods): a board as a builder
 * places it inside a Drekki Stable. Seven quests, two of them supply runs with the colony's bell; a supply run's reward
 * is the builder's real shortfall; a party sent on it; its report letter.
 */
final class SelfTestBoardColony {
    private SelfTestBoardColony() {}

    private static int supplyRow = -1;

    static void steps(BlockPos o) {
        BlockPos c = o.offset(40, 0, 0), hut = c, hatchery = c.offset(-3, 0, 0), hall = c.offset(0, 0, 22), builder = c.offset(-10, 0, 14);
        List<BlockPos> troughs = List.of(c.offset(3, 0, 0), c.offset(3, 0, 3));
        BlockPos board = c.offset(0, 0, 4);  /* inside the stable's footprint (x -6..6, z -3..6), facing south */
        SelfTestBoard.board = board;
        quiet("cb_setup", 80, () -> {
            close();
            cmd("time set 1000"); cmd("weather clear");
            cmd("fill " + at(c.offset(-14, -1, -8)) + " " + at(c.offset(14, -1, 28)) + " grass_block");
            cmd("fill " + at(c.offset(-14, 0, -8)) + " " + at(c.offset(14, 10, 28)) + " air");
            cmd("drekki guild grant @s");
            server(p -> {
                var l = p.serverLevel();
                Object colony = StableSelfKit.colony(l, hall, p);
                Object stable = StableTestKit.stable(l, colony, hut, 1, hatchery, troughs);
                Object b = StableBoardKit.builder(l, colony, builder);
                StableBoardKit.needs(b, new ItemStack(Items.OAK_PLANKS), 40);
                StableBoardKit.needs(b, new ItemStack(Items.COBBLESTONE), 64);
                StableBoardKit.request(b, new ItemStack(Items.IRON_INGOT, 5));
                var home = StableTestKit.at(stable);
                SelfTestBoardKit.drekki(p.server, p, home, "Saffron", 3, 0, 1, 1, new int[]{2, 2, 2, 2}, List.of(), 50, null, 0, 0, false);
                SelfTestBoardKit.drekki(p.server, p, home, "Rowan", 3, 0, 2, 2, new int[]{3, 2, 2, 3}, List.of(), 50, null, 0, 0, false);
                dev.frosthaven.ranchercompanion.adventure.AdventureData.get(p.server).setInvited(p.getUUID());
                var st = DrekkiBlocks.ADVENTURE_BOARD.get().defaultBlockState().setValue(AdventureBoardBlock.FACING, Direction.SOUTH);
                for (int i = 0; i < 6; i++) l.setBlockAndUpdate(AdventureBoardBlock.part(board, Direction.SOUTH, i), st.setValue(AdventureBoardBlock.PART, i));
            });
        });
        quiet("cb_open", 30, SelfTestBoard::open);
        shot("colony_board_quests", "Colony", "A board in a Drekki Stable", "The colony's name in the title. Seven quests: the usual five and two supply runs, marked by the colony's bell.", 30,
            SelfTestBoard::use, () -> bs() != null && bs().data().colonyBoard() && bs().data().quests().size() == 7);
        shot("colony_supply_quest", "Colony", "A supply run", "Supplies: the colony's real needs with exact counts (here the builder's cobblestone). Three routes to a village, as any quest. The party brings exactly this.", 15,
            () -> { park(); supplyRow = row(); if (supplyRow >= 0) bs().press("row" + supplyRow); },
            () -> supplyRow >= 0 && bs() != null && bs().data().quests().get(supplyRow).quest().slot() == bs().questSlot());
        shot("colony_badge_hover", "Colony", "The colony's bell", "Hover: whose supply run it is.", 10, () -> SelfTestBoard.hover("rowbadge" + supplyRow), () -> SelfTestBoard.tipHas("Supply run for"));
        SelfTestBoard.party("colony", "Saffron", "Rowan");
        shot("colony_party", "Colony", "A party for the colony", "Drekki of the stable's hatchery.", 10, SelfTestBoard::park, () -> bs() != null && bs().partyIds().size() == 2);
        shot("colony_sent", "Colony", "Supply run sent", "The reward is fixed at the send: later needs do not change it.", 30, () -> { park(); bs().press("send"); },
            () -> shown() != null && shown().supply() != null);
        quiet("cb_close", 10, SelfTest::close);
        quiet("cb_cam", 25, () -> SelfTestBoard.view(board.getX() + 3.5, board.getY() + 1.6, board.getZ() + 5.5, 150, 10));
        shot("colony_board_active", "Colony", "The stable's board, active", "The board in the stable beside its troughs: the route map up, the lantern lit.", 10, () -> {}, SelfTestBoard::active);
        quiet("cb_finish", 60, () -> cmd("drekki adventure fastforward @s 3000"));
        SelfTestBoardMail.openMail();
        SelfTestBoardMail.report("colony", "Saffron", "Rowan", null, null, "The supply run's report", "The supplies delivered to the colony, named in the letter.");
        quiet("cb_end", 10, () -> { close(); SelfTestMail.gui(true); SelfTestBoardKit.writeCaptions(); });
    }

    /** the first supply run in the quest list */
    private static int row() {
        if (bs() == null) return -1;
        List<BoardData.QuestView> q = bs().data().quests();
        for (int i = 0; i < q.size(); i++) if (q.get(i).supply() != null) return i;
        return -1;
    }
}
