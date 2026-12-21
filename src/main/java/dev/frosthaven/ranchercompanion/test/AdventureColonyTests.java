package dev.frosthaven.ranchercompanion.test;

import static dev.frosthaven.ranchercompanion.test.AdventureKit.*;

import dev.frosthaven.ranchercompanion.adventure.AdventureData;
import dev.frosthaven.ranchercompanion.adventure.Adventures;
import dev.frosthaven.ranchercompanion.adventure.BoardData;
import dev.frosthaven.ranchercompanion.adventure.BoardViews;
import dev.frosthaven.ranchercompanion.adventure.ColonyBoards;
import dev.frosthaven.ranchercompanion.adventure.Guild;
import dev.frosthaven.ranchercompanion.adventure.QuestGen;
import dev.frosthaven.ranchercompanion.adventure.Returns;
import dev.frosthaven.ranchercompanion.block.AdventureBoardBlock;
import dev.frosthaven.ranchercompanion.block.AdventureBoardBlockEntity;
import dev.frosthaven.ranchercompanion.block.DrekkiBlocks;
import dev.frosthaven.ranchercompanion.compat.minecolonies.ColonyTestKit;
import dev.frosthaven.ranchercompanion.compat.minecolonies.stable.StableBoardKit;
import dev.frosthaven.ranchercompanion.compat.minecolonies.stable.StableTestKit;
import dev.frosthaven.ranchercompanion.look.Astral;
import dev.frosthaven.ranchercompanion.mail.Letter;
import dev.frosthaven.ranchercompanion.ranch.Roster;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.GlobalPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * Colony boards (spec, "Drekki Adventure Board": colony boards), with MineColonies (namespace rancher_colonies, run with
 * -PcolonyTests): a board in a Drekki Stable offers 7 quests, outside 5; the supply rewards follow the colony's needs
 * (a builder's shortfall, a request waiting for a player), staples when nothing is needed, never a denied item; the
 * reward is frozen at the send; a board placed as a builder places it serves the colony's members only; a stable removed
 * leaves a normal board and the party away comes home.
 */
@GameTestHolder("rancher_colonies")
@PrefixGameTestTemplate(false)
public final class AdventureColonyTests {
    private AdventureColonyTests() {}

    /** inside the hand-made stable's footprint (x 11..23, z 13..23), clear of its hut, hatchery and troughs */
    static final BlockPos IN = new BlockPos(16, 1, 21), OUT = new BlockPos(4, 1, 4), BUILDER = new BlockPos(6, 1, 26);

    /** a board as a builder citizen places it: the six parts' states, no placing player */
    static AdventureBoardBlockEntity blueprintBoard(GameTestHelper t, BlockPos rel) {
        BlockState st = DrekkiBlocks.ADVENTURE_BOARD.get().defaultBlockState().setValue(AdventureBoardBlock.FACING, Direction.SOUTH);
        BlockPos m = t.absolutePos(rel);
        for (int i = 0; i < 6; i++) t.getLevel().setBlockAndUpdate(AdventureBoardBlock.part(m, Direction.SOUTH, i), st.setValue(AdventureBoardBlock.PART, i));
        return (AdventureBoardBlockEntity) t.getLevel().getBlockEntity(m);
    }

    static ColonyBoards.Colony colonyOf(GameTestHelper t, AdventureBoardBlockEntity be) { return ColonyBoards.at(t.getLevel(), be.getBlockPos()); }

    static List<BoardData.QuestView> supplies(BoardData v) { return v.quests().stream().filter(q -> q.supply() != null).toList(); }

    /** the GameTest log shows an exception's message only: its trace goes to the log */
    static void trace(RuntimeException x) { dev.frosthaven.ranchercompanion.RancherCompanion.LOG.error("[colony board test]", x); }

    static void end(GameTestHelper t, Object c, ServerPlayer... ps) {
        cleanUp(t, ps);
        ColonyTestKit.delete((com.minecolonies.api.colony.IColony) c);
    }

    @GameTest(template = "field", timeoutTicks = 200, batch = "colony_board")
    public static void aBoardInAStableOffersSevenQuestsAndOutsideFive(GameTestHelper t) {
        if (ColonyJobTests.skip(t)) return;
        ServerPlayer p = StableTests.player(t, "BoardOwner");
        Object c = StableTests.colony(t, p);
        try {
            GlobalPos h = StableTestKit.at(StableTests.handStable(t, c, 1));
            AdventureBoardBlockEntity in = blueprintBoard(t, IN);
            t.assertTrue(in.owner() == null && colonyOf(t, in) != null && colonyOf(t, in).hatchery().equals(h), "a colony board, no owner, the stable's hatchery");
            BoardData v = BoardViews.of(p, in);
            t.assertTrue(v.colonyBoard() && v.quests().size() == 7 && supplies(v).size() == 2, "7 quests, 2 of them supply runs: " + v.quests().size());
            t.assertTrue(supplies(v).stream().allMatch(q -> q.supply().colonyName().equals(v.colony()) && q.reward().equals(q.supply().items())), "marked with the colony; the reward is the real list");
            AdventureBoardBlockEntity out = board(t, p, OUT, h);
            out.claim(p.getUUID());
            BoardData w = BoardViews.of(p, out);
            t.assertTrue(!w.colonyBoard() && w.quests().size() == 5, "outside: 5 quests");
            t.succeed();
        } catch (RuntimeException x) { trace(x); throw x; }
        finally { end(t, c, p); }
    }

    @GameTest(template = "field", timeoutTicks = 200, batch = "colony_board")
    public static void supplyRewardsFollowTheColonysNeeds(GameTestHelper t) {
        if (ColonyJobTests.skip(t)) return;
        ServerPlayer p = StableTests.player(t, "NeedsOwner");
        Object c = StableTests.colony(t, p);
        try {
            StableTests.handStable(t, c, 1);
            AdventureBoardBlockEntity in = blueprintBoard(t, IN);
            ColonyBoards.Colony col = colonyOf(t, in);
            List<ColonyBoards.Supply> none = ColonyBoards.offers(col, ColonyBoards.hook.needs(s(t), col));
            t.assertTrue(none.size() == 2 && none.stream().flatMap(x -> x.items().stream()).anyMatch(i -> i.is(Items.BREAD)), "nothing needed: staples, two quests");
            Object builder = StableBoardKit.builder(t.getLevel(), c, t.absolutePos(BUILDER));
            StableBoardKit.needs(builder, new ItemStack(Items.OAK_PLANKS), 40);
            StableBoardKit.needs(builder, new ItemStack(Items.NETHERITE_INGOT), 2);
            boolean waits = StableBoardKit.request(builder, new ItemStack(Items.IRON_INGOT, 5));
            t.assertTrue(waits, "setup: the iron request waits for a player");
            List<ColonyBoards.Supply> got = ColonyBoards.offers(col, ColonyBoards.hook.needs(s(t), col));
            List<ItemStack> all = got.stream().flatMap(x -> x.items().stream()).toList();
            t.assertTrue(got.stream().anyMatch(x -> x.group().equals("builder") && x.items().stream().anyMatch(i -> i.is(Items.OAK_PLANKS) && i.getCount() == 40)), "the builder's shortfall: 40 planks");
            t.assertTrue(got.stream().anyMatch(x -> x.group().equals("requests") && x.items().stream().anyMatch(i -> i.is(Items.IRON_INGOT) && i.getCount() == 5)), "the request: 5 iron");
            t.assertTrue(all.stream().noneMatch(i -> i.is(Items.NETHERITE_INGOT)), "never a denied item");
            t.succeed();
        } catch (RuntimeException x) { trace(x); throw x; }
        finally { end(t, c, p); }
    }

    @GameTest(template = "field", timeoutTicks = 200, batch = "colony_board")
    public static void aSupplyRewardIsFrozenAtTheSendAndMailedWithTheColony(GameTestHelper t) {
        if (ColonyJobTests.skip(t)) return;
        ServerPlayer p = StableTests.player(t, "FrozenOwner");
        Object c = StableTests.colony(t, p);
        try {
            GlobalPos h = StableTestKit.at(StableTests.handStable(t, c, 1));
            AdventureBoardBlockEntity in = blueprintBoard(t, IN);
            ColonyBoards.Colony col = colonyOf(t, in);
            Object builder = StableBoardKit.builder(t.getLevel(), c, t.absolutePos(BUILDER));
            StableBoardKit.needs(builder, new ItemStack(Items.COBBLESTONE), 30);
            Guild.setMember(s(t), p.getUUID(), true);
            Roster.Entry e = drekki(t, p, h, 3, 0, Astral.SOLAR, List.of(), 200, false);
            QuestGen.Offer offer = QuestGen.supplies(s(t), AdventureData.get(s(t)).book(p.getUUID(), h), col).get(0);
            t.assertTrue(Adventures.send(p, p.getUUID(), h, offer.quest().slot(), 0, List.of(e.id), col, in.at()) == null, "sent");
            AdventureData.Party party = AdventureData.get(s(t)).find(p.getUUID(), h).parties.get(0);
            List<ItemStack> frozen = party.supply.items();
            t.assertTrue(frozen.stream().anyMatch(i -> i.is(Items.COBBLESTONE) && i.getCount() == 30), "the reward as it was at the send");
            t.assertTrue(t.getLevel().getBlockState(in.getBlockPos()).getValue(AdventureBoardBlock.STATUS) == AdventureBoardBlock.Status.ACTIVE, "the board looks active");
            StableBoardKit.needs(builder, new ItemStack(Items.COBBLESTONE), 20);
            t.assertTrue(party.supply.items().equals(frozen), "a later need changes nothing");
            t.assertTrue(QuestGen.supplies(s(t), AdventureData.get(s(t)).book(p.getUUID(), h), col).stream().noneMatch(o -> o.quest().slot() == offer.quest().slot()), "that quest is taken");
            Returns.fastForward(s(t), p.getUUID(), 1_000_000);
            List<Letter> mail = reports(t, p);
            t.assertTrue(mail.stream().anyMatch(l -> l.text.contains("party.colony")), "the report names the colony (its first letter; more letters carry the rest)");
            if (party.timeline.success()) t.assertTrue(mail.stream().flatMap(l -> l.items.stream()).anyMatch(i -> i.is(Items.COBBLESTONE)), "the supplies came");
            t.succeed();
        } catch (RuntimeException x) { trace(x); throw x; }
        finally { end(t, c, p); }
    }

    @GameTest(template = "field", timeoutTicks = 200, batch = "colony_board")
    public static void aBuilderPlacedBoardServesMembersOnly(GameTestHelper t) {
        if (ColonyJobTests.skip(t)) return;
        ServerPlayer p = StableTests.player(t, "MemberOwner"), stranger = StableTests.player(t, "Stranger");
        Object c = StableTests.colony(t, p);
        try {
            StableTests.handStable(t, c, 1);
            AdventureBoardBlockEntity in = blueprintBoard(t, IN);
            t.assertTrue(BoardViews.may(p, in), "a member uses it");
            t.assertFalse(BoardViews.may(stranger, in), "a stranger does not");
            BoardViews.open(stranger, in);
            t.assertTrue(in.owner() == null, "a stranger's click claims nothing");
            t.succeed();
        } finally { end(t, c, p, stranger); }
    }

    @GameTest(template = "field", timeoutTicks = 200, batch = "colony_board")
    public static void aRemovedStableLeavesANormalBoardAndThePartyComesHome(GameTestHelper t) {
        if (ColonyJobTests.skip(t)) return;
        ServerPlayer p = StableTests.player(t, "RemovedOwner");
        Object c = StableTests.colony(t, p);
        try {
            Object st = StableTests.handStable(t, c, 1);
            GlobalPos h = StableTestKit.at(st);
            AdventureBoardBlockEntity in = blueprintBoard(t, IN);
            ColonyBoards.Colony col = colonyOf(t, in);
            Guild.setMember(s(t), p.getUUID(), true);
            Roster.Entry e = drekki(t, p, h, 3, 0, Astral.SOLAR, List.of(), 200, false);
            QuestGen.Offer offer = QuestGen.supplies(s(t), AdventureData.get(s(t)).book(p.getUUID(), h), col).get(0);
            t.assertTrue(Adventures.send(p, p.getUUID(), h, offer.quest().slot(), 0, List.of(e.id), col, in.at()) == null, "sent");
            StableTestKit.destroy(st);
            t.assertTrue(colonyOf(t, in) == null, "no stable: a normal board");
            t.assertTrue(AdventureData.get(s(t)).find(p.getUUID(), h).parties.size() == 1 && Adventures.away(e), "the party is still away");
            Returns.fastForward(s(t), p.getUUID(), 1_000_000);
            t.assertFalse(Adventures.away(e), "it came back (" + e.where + ")");
            t.assertTrue(!reports(t, p).isEmpty(), "with its report");
            t.succeed();
        } catch (RuntimeException x) { trace(x); throw x; }
        finally { end(t, c, p); }
    }
}
