package dev.frosthaven.ranchercompanion.test;

import static dev.frosthaven.ranchercompanion.test.AdventureKit.board;
import static dev.frosthaven.ranchercompanion.test.AdventureKit.mature;
import static dev.frosthaven.ranchercompanion.test.AdventureKit.reports;
import static dev.frosthaven.ranchercompanion.test.AdventureKit.s;

import dev.frosthaven.ranchercompanion.adventure.AdventureData;
import dev.frosthaven.ranchercompanion.adventure.BoardFacts;
import dev.frosthaven.ranchercompanion.adventure.BoardViews;
import dev.frosthaven.ranchercompanion.adventure.Guild;
import dev.frosthaven.ranchercompanion.adventure.QuestGen;
import dev.frosthaven.ranchercompanion.block.AdventureBoardBlockEntity;
import dev.frosthaven.ranchercompanion.net.BoardNet.BoardAct;
import dev.frosthaven.ranchercompanion.ranch.Access;
import dev.frosthaven.ranchercompanion.ranch.AccessModes;
import dev.frosthaven.ranchercompanion.ranch.Hatcheries;
import dev.frosthaven.ranchercompanion.ranch.Roster;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;

/**
 * The Drekki Adventure Board's rights in one permission mode (spec, "Drekki Adventure Board": who may use it), the same
 * checks for Manual and both follow modes: a player whose tier (or grant) holds Adventure opens, sends and recalls; one
 * without it is refused; the open tier never holds it (masked when set, masked when a saved tier has it); a granted
 * player who is not a guild member opens but cannot send; the party is the board owner's drekki and its report goes to
 * the sender. Each mode's suite sets the mode and its players, then calls {@link #run}.
 */
final class AdventureModeCheck {
    private AdventureModeCheck() {}

    /**
     * @param mode    the hatchery's mode now: MANUAL (the caller granted {@code with} Adventure and {@code without} only
     *                Care) or a follow mode, whose tiers this sets ({@code with} in tier 0, {@code without} in tier 1,
     *                {@code open} in the open tier)
     */
    static void run(GameTestHelper t, ServerPlayer owner, GlobalPos h, BlockPos boardRel, int mode, ServerPlayer with, ServerPlayer without, ServerPlayer open) {
        var server = s(t);
        String m = " (mode " + mode + ")";
        t.assertTrue(AccessModes.mode(server, h) == mode, "the hatchery answers in the mode under test" + m);
        if (mode != AccessModes.MANUAL) {
            int adv = Access.Group.ADVENTURE.bit, base = Access.Group.CARE.bit | Access.Group.MANAGE.bit;
            t.assertTrue(AccessModes.setTier(server, h, 0, base | adv) && AccessModes.setTier(server, h, 1, base), "the owner's tier editor sets the tiers" + m);
            AccessModes.setTier(server, h, AccessModes.OPEN_TIER, Access.Group.CARE.bit | adv);
            Hatcheries.Site site = Hatcheries.get(server).get(h);
            t.assertTrue((AccessModes.tiers(site, mode)[AccessModes.OPEN_TIER] & adv) == 0, "the open tier cannot be given Adventure" + m);
            site.tiers[mode][AccessModes.OPEN_TIER] = Access.Group.ALL_BITS;  /* a saved tier from elsewhere with the bit on */
            t.assertFalse(Access.may(server, open.getUUID(), owner.getUUID(), h, Access.Group.ADVENTURE), "a saved open tier with Adventure is masked" + m);
            t.assertTrue(Access.may(server, open.getUUID(), owner.getUUID(), h, Access.Group.CARE), "the rest of that saved tier still counts" + m);
        }
        Roster.Entry e = mature(t, owner, h);
        AdventureData.Book book = AdventureData.get(server).book(owner.getUUID(), h);
        book.forced.add(AdventureTests.lava(QuestGen.FORCED));
        AdventureBoardBlockEntity be = board(t, owner, boardRel, h);
        for (ServerPlayer p : List.of(with, without, open)) p.moveTo(t.absoluteVec(boardRel.offset(1, 0, 2).getCenter()));  /* in reach of the board */
        t.assertTrue(BoardViews.may(with, be), "Adventure: opens the board" + m);
        t.assertTrue(owner.getUUID().equals(be.owner()), "the board is the owner's" + m);
        t.assertFalse(BoardViews.may(without, be), "no Adventure: refused" + m);
        t.assertTrue(BoardFacts.of(without).refused().contains(be.getBlockPos()) && !BoardFacts.of(with).refused().contains(be.getBlockPos()),
            "the client's display facts agree: refused without Adventure, open with it" + m);
        t.assertFalse(BoardViews.may(open, be), "the open tier: refused" + m);
        /* the guild: open without it, never send */
        Guild.setMember(server, with.getUUID(), false);
        BoardViews.act(with, new BoardAct(be.getBlockPos(), BoardAct.SEND, QuestGen.FORCED, 0, List.of(e.id), null));
        t.assertTrue(book.parties.isEmpty() && BoardViews.may(with, be), "granted but not in the guild: opens, sends nothing" + m);
        for (ServerPlayer p : List.of(with, without, open)) Guild.setMember(server, p.getUUID(), true);
        for (ServerPlayer p : List.of(without, open)) BoardViews.act(p, new BoardAct(be.getBlockPos(), BoardAct.SEND, QuestGen.FORCED, 0, List.of(e.id), null));
        t.assertTrue(book.parties.isEmpty(), "guild members without Adventure send nothing" + m);
        BoardViews.act(with, new BoardAct(be.getBlockPos(), BoardAct.SEND, QuestGen.FORCED, 0, List.of(e.id), null));
        t.assertTrue(book.parties.size() == 1, "a member with Adventure sends" + m);
        AdventureData.Party party = book.parties.get(0);
        t.assertTrue(party.sender.equals(with.getUUID()) && party.members.get(0).id().equals(e.id) && e.owner.equals(owner.getUUID()),
            "the party is the board owner's drekki, sent by the granted player" + m);
        BoardViews.act(without, new BoardAct(be.getBlockPos(), BoardAct.RECALL, 0, 0, List.of(party.id), null));
        t.assertTrue(book.parties.size() == 1, "no Adventure: no recall" + m);
        BoardViews.act(with, new BoardAct(be.getBlockPos(), BoardAct.RECALL, 0, 0, List.of(party.id), null));
        t.assertTrue(book.parties.isEmpty() && e.livesAt(h), "Adventure: recalls, the drekki is home" + m);
        t.assertTrue(!reports(t, with).isEmpty() && reports(t, owner).isEmpty(), "the report goes to the sender, not the owner" + m);
        t.getLevel().destroyBlock(be.getBlockPos(), false);
        AdventureKit.cleanUp(t, owner, with, without, open);
    }
}
