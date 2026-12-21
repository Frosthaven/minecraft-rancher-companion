package dev.frosthaven.ranchercompanion.test;

import static dev.frosthaven.ranchercompanion.test.AdventureKit.*;

import dev.frosthaven.ranchercompanion.RancherCompanion;
import dev.frosthaven.ranchercompanion.adventure.AdventureData;
import dev.frosthaven.ranchercompanion.adventure.Adventures;
import dev.frosthaven.ranchercompanion.adventure.BoardViews;
import dev.frosthaven.ranchercompanion.adventure.ColonyBoards;
import dev.frosthaven.ranchercompanion.adventure.Guild;
import dev.frosthaven.ranchercompanion.adventure.Hazard;
import dev.frosthaven.ranchercompanion.adventure.QuestGen;
import dev.frosthaven.ranchercompanion.adventure.Returns;
import dev.frosthaven.ranchercompanion.adventure.Route;
import dev.frosthaven.ranchercompanion.adventure.Route.NodeType;
import dev.frosthaven.ranchercompanion.block.AdventureBoardBlock;
import dev.frosthaven.ranchercompanion.block.AdventureBoardBlockEntity;
import dev.frosthaven.ranchercompanion.mail.Letter;
import dev.frosthaven.ranchercompanion.mail.MailRules;
import dev.frosthaven.ranchercompanion.mail.MailData;
import dev.frosthaven.ranchercompanion.mail.MailLook;
import dev.frosthaven.ranchercompanion.ranch.Access;
import dev.frosthaven.ranchercompanion.ranch.Grant;
import dev.frosthaven.ranchercompanion.ranch.Grants;
import dev.frosthaven.ranchercompanion.ranch.Ranch;
import dev.frosthaven.ranchercompanion.ranch.Roster;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** The Drekki Adventure Board's server side (spec, "Drekki Adventure Board"): quests, sending, returns, recalls, the
 *  board's breaking and the persistence. Hand-built quests make the outcomes certain (health 1 is knocked out by a hazard). */
@GameTestHolder(RancherCompanion.ID)
@PrefixGameTestTemplate(false)
public final class AdventureTests {
    private AdventureTests() {}

    static final BlockPos H = new BlockPos(6, 1, 6), H2 = new BlockPos(22, 1, 6), BOARD = new BlockPos(10, 1, 3);

    static String key(Component c) { return c != null && c.getContents() instanceof TranslatableContents tc ? tc.getKey() : String.valueOf(c); }

    /** the two-member quest: lava knocks the one at 1 health out; the other comes through */
    static Route.Quest lava(int slot) { return quest(slot, 1, 600, node(NodeType.TRAVEL), node(NodeType.HAZARD, Hazard.LAVA), node(NodeType.DESTINATION)); }

    @GameTest(template = "field", batch = "adventure")
    public static void theDaysQuestsAreTheSameEachTimeAndValid(GameTestHelper t) {
        ServerPlayer p = MailKit.player(t, H.offset(2, 0, 2));
        GlobalPos h = hatchery(t, p, H);
        AdventureData.Book b = AdventureData.get(s(t)).book(p.getUUID(), h);
        List<List<Route.Quest>> a = QuestGen.available(s(t), b), again = QuestGen.available(s(t), b);
        t.assertTrue(!a.isEmpty() && a.equals(again), "the same list twice: " + a.size());
        t.assertTrue(a.size() == dev.frosthaven.ranchercompanion.DrekkiConfig.QUESTS_PER_DAY.get(), "a full day's list: " + a.size());
        t.assertTrue(a.stream().anyMatch(q -> q.get(0).tier() == 1), "at least one tier 1");
        for (List<Route.Quest> routes : a) {
            t.assertTrue(routes.size() == Route.ROUTES, "three routes: " + routes.size());
            for (Route.Quest q : routes) {
                int i = q.tier() - 1, site = q.nodes().size() - q.legs();
                t.assertTrue(site >= dev.frosthaven.ranchercompanion.adventure.Tuning.SITE_MIN[i] && site <= dev.frosthaven.ranchercompanion.adventure.Tuning.SITE_MAX[i], "site length by tier");
                t.assertTrue(q.last().type() == NodeType.DESTINATION && q.last().equals(routes.get(0).last()) && java.util.Objects.equals(q.structure(), routes.get(0).structure())
                    && q.ticks() == dev.frosthaven.ranchercompanion.adventure.Tuning.routeTime(QuestGen.travel(q.tier(), q.near()), q.style())
                        + dev.frosthaven.ranchercompanion.adventure.Tuning.routeTime(QuestGen.site(q.tier()), q.style()),
                    "every route ends at the same destination; its time is the route's share");
            }
        }
        cleanUp(t, p);
        t.succeed();
    }

    @GameTest(template = "field", batch = "adventure")
    public static void aPartyComesHomeWithItsHealthBardingRestAndAReport(GameTestHelper t) {
        ServerPlayer p = MailKit.player(t, H.offset(2, 0, 2));
        GlobalPos h = hatchery(t, p, H);
        Roster.Entry strong = drekki(t, p, h, 3, 0, dev.frosthaven.ranchercompanion.look.Astral.SOLAR, List.of(), 50, true), weak = drekki(t, p, h, 3, 0,
            dev.frosthaven.ranchercompanion.look.Astral.SOLAR, List.of(), 1, false);
        AdventureData.Party party = start(t, p, h, lava(0), strong, weak);
        t.assertTrue(Adventures.away(strong) && Adventures.away(weak) && seat(strong).equals("role.rancher_companion.adventuring"), "away as Adventuring");
        t.assertTrue(Adventures.status(s(t), p.getUUID(), h) == 1, "the board shows a party away");
        Returns.fastForward(s(t), p.getUUID(), 100000);
        long now = Roster.now(s(t));
        t.assertTrue(strong.livesAt(h) && weak.livesAt(h), "both home");
        float hs = strong.save.getFloat("Health"), hw = weak.save.getFloat("Health");
        t.assertTrue(hs > 1 && hs < 50 && hw == 1, "health from the quest: " + hs + ", knocked out at 1: " + hw);
        ItemStack b = ItemStack.parseOptional(s(t).registryAccess(), strong.save.getCompound("BardingItem"));
        t.assertTrue(b.getDamageValue() > 0, "the barding took wear: " + b.getDamageValue());
        t.assertTrue(weak.restDays(now) == 1 && strong.restDays(now) == 0, "only the knocked out rests a day on a success");
        t.assertTrue(AdventureData.get(s(t)).find(p.getUUID(), h).parties.isEmpty() && Adventures.status(s(t), p.getUUID(), h) == 0, "the party is off the board");
        List<Letter> mail = reports(t, p);
        t.assertTrue(!mail.isEmpty(), "a report came");
        for (Letter l : mail) t.assertTrue(MailLook.name(l.courier, s(t).registryAccess()).getString().equals(Ranch.label(strong.save).getString())
            && l.fromName.equals(Ranch.label(strong.save).getString()), "signed and delivered by the one still standing");
        t.assertTrue(mail.stream().anyMatch(Letter::hasItems), "the pyramid's loot is attached");
        cleanUp(t, p);
        t.succeed();
    }

    static String seat(Roster.Entry e) { return key(dev.frosthaven.ranchercompanion.ranch.Seats.title(e.role)); }

    @GameTest(template = "field", batch = "adventure")
    public static void aFailedQuestTurnsBackAndEveryoneRests(GameTestHelper t) {
        ServerPlayer p = MailKit.player(t, H.offset(2, 0, 2));
        GlobalPos h = hatchery(t, p, H);
        Roster.Entry weak = drekki(t, p, h, 3, 0, dev.frosthaven.ranchercompanion.look.Astral.SOLAR, List.of(), 1, false);
        AdventureData.Party party = start(t, p, h, lava(0), weak);
        t.assertFalse(party.timeline.success(), "knocked out on the lava: failed");
        long at = party.timeline.steps().get(party.timeline.steps().size() - 1).at();
        t.assertTrue(party.timeline.returnAt() == Math.round(at * 1.5), "home after half the way again");
        Returns.fastForward(s(t), p.getUUID(), 100000);
        t.assertTrue(weak.livesAt(h) && weak.restDays(Roster.now(s(t))) == 1, "home, resting a day");
        List<Letter> mail = reports(t, p);
        t.assertTrue(mail.size() == 1 && !mail.get(0).hasItems() && mail.get(0).text.contains("turned_back"), "a report with no loot, turned back");
        t.assertTrue(mail.get(0).fromName.equals(Ranch.label(weak.save).getString()), "no one standing: a member carries it anyway");
        cleanUp(t, p);
        t.succeed();
    }

    @GameTest(template = "field", batch = "adventure")
    public static void aRecallBringsTheWholePartyHomeAtOnce(GameTestHelper t) {
        ServerPlayer p = MailKit.player(t, H.offset(2, 0, 2));
        GlobalPos h = hatchery(t, p, H);
        Roster.Entry strong = drekki(t, p, h, 3, 0, dev.frosthaven.ranchercompanion.look.Astral.SOLAR, List.of(), 50, false), weak = drekki(t, p, h, 3, 0,
            dev.frosthaven.ranchercompanion.look.Astral.SOLAR, List.of(), 1, false);
        Route.Quest q = quest(0, 1, 6000, node(NodeType.HAZARD, Hazard.LAVA), node(NodeType.TRAVEL), node(NodeType.TRAVEL), node(NodeType.DESTINATION));
        AdventureData.Party party = start(t, p, h, q, strong, weak);
        party.start = Adventures.now(s(t)) - party.timeline.steps().get(0).at() - 1;  /* the first step is past */
        float lost = party.timeline.steps().get(0).damage()[0];
        ServerPlayer stranger = MailKit.player(t, H.offset(3, 0, 2));
        Ranch.act(stranger, h.pos(), Ranch.Action.CHECK_IN, strong.id);  /* the hatchery screen's recall, without Take out */
        t.assertTrue(Adventures.away(strong) && Adventures.away(weak), "a player without the right recalls nothing");
        Ranch.act(p, h.pos(), Ranch.Action.CHECK_IN, strong.id);  /* its owner's recall: the same path as a job's */
        t.assertTrue(strong.livesAt(h) && weak.livesAt(h), "the whole party is home");
        t.assertTrue(Math.abs(strong.save.getFloat("Health") - (50 - lost)) < 0.01, "its health as it was at the recall");
        long now = Roster.now(s(t));
        t.assertTrue(strong.restDays(now) == 0 && weak.restDays(now) == 1, "a recall is no failure: only the knocked out rests");
        t.assertTrue(AdventureData.get(s(t)).find(p.getUUID(), h).parties.isEmpty(), "off the board");
        t.assertTrue(reports(t, p).stream().anyMatch(l -> l.text.contains("called_home")), "a report: called home");
        t.assertFalse(Returns.recall(s(t), strong), "a recall after the end does nothing");
        cleanUp(t, p, stranger);
        t.succeed();
    }

    @GameTest(template = "field", batch = "adventure")
    public static void sendingNeedsTheGuildTheRightAndAnEligibleDrekki(GameTestHelper t) {
        ServerPlayer p = MailKit.player(t, H.offset(2, 0, 2)), guest = MailKit.player(t, H.offset(3, 0, 2));
        GlobalPos h = hatchery(t, p, H), h2 = hatchery(t, p, H2);
        AdventureData.Book b = AdventureData.get(s(t)).book(p.getUUID(), h);
        b.forced.add(lava(QuestGen.FORCED));
        Roster.Entry ok = mature(t, p, h);
        t.assertTrue(key(Adventures.send(p, p.getUUID(), h, QuestGen.FORCED, 0, List.of(ok.id))).endsWith("guild_only"), "a non-member is refused");
        Guild.setMember(s(t), p.getUUID(), true);
        Guild.setMember(s(t), guest.getUUID(), true);
        Roster.Entry young = drekki(t, p, h, 2, 0, 1, List.of(), 30, false), resting = mature(t, p, h), breeding = mature(t, p, h), away = mature(t, p, h2), ghost = mature(t, p, h);
        long day = Roster.now(s(t));
        resting.restUntil = day + Roster.DAY; breeding.breedUntil = day + Roster.DAY;
        ghost.save.getCompound("Life").putBoolean("ghost", true); ghost.save.getCompound("Life").putInt("rev", 2);
        String[][] cases = {{"not_mature"}, {"resting"}, {"breeding"}, {"not_home"}, {"ghost"}};
        Roster.Entry[] es = {young, resting, breeding, away, ghost};
        for (int i = 0; i < es.length; i++)
            t.assertTrue(key(Adventures.send(p, p.getUUID(), h, QuestGen.FORCED, 0, List.of(es[i].id))).endsWith(cases[i][0]), "refused: " + cases[i][0]);
        t.assertTrue(key(Adventures.send(guest, p.getUUID(), h, QuestGen.FORCED, 0, List.of(ok.id))).endsWith("access.denied"), "without the Adventure right: refused");
        Grants g = Grants.get(s(t));
        g.add(p.getUUID(), guest.getUUID(), "guest", h); g.scope(p.getUUID(), guest.getUUID(), Grant.ALL, h); g.groups(p.getUUID(), guest.getUUID(), Access.Group.ADVENTURE.bit);
        t.assertTrue(Adventures.send(guest, p.getUUID(), h, QuestGen.FORCED, 0, List.of(ok.id)) == null && Adventures.away(ok), "granted, a member: sent");
        t.assertTrue(b.forced.isEmpty(), "the quest is spent");
        g.groups(p.getUUID(), guest.getUUID(), 0);
        cleanUp(t, p, guest);
        t.succeed();
    }

    @GameTest(template = "field", batch = "adventure")
    public static void twoPartiesFromOneHatcheryRunTogether(GameTestHelper t) {
        ServerPlayer p = MailKit.player(t, H.offset(2, 0, 2));
        GlobalPos h = hatchery(t, p, H);
        Roster.Entry a = mature(t, p, h), b = mature(t, p, h);
        start(t, p, h, lava(QuestGen.FORCED), a);
        start(t, p, h, lava(QuestGen.FORCED + 1), b);
        t.assertTrue(AdventureData.get(s(t)).find(p.getUUID(), h).parties.size() == 2, "both away");
        Returns.fastForward(s(t), p.getUUID(), 100000);
        t.assertTrue(a.livesAt(h) && b.livesAt(h) && reports(t, p).size() >= 2, "both home, each with its report");
        cleanUp(t, p);
        t.succeed();
    }

    @GameTest(template = "field", batch = "adventure")
    public static void aSaveMidQuestKeepsEverything(GameTestHelper t) {
        ServerPlayer p = MailKit.player(t, H.offset(2, 0, 2));
        GlobalPos h = hatchery(t, p, H);
        AdventureData.Party party = start(t, p, h, lava(0), drekki(t, p, h, 3, 0, 1, List.of("lava_walker"), 40, true));
        CompoundTag saved = AdventureData.get(s(t)).save(new CompoundTag(), s(t).registryAccess());
        AdventureData back = AdventureData.load(saved, s(t).registryAccess());
        AdventureData.Party again = back.find(p.getUUID(), h).parties.get(0);
        t.assertTrue(again.id.equals(party.id) && again.start == party.start && again.seed == party.seed && again.sender.equals(p.getUUID()), "the party as it left");
        t.assertTrue(again.quest.equals(party.quest) && again.timeline.steps().size() == party.timeline.steps().size()
            && again.timeline.returnAt() == party.timeline.returnAt() && again.timeline.success() == party.timeline.success(), "its quest and timeline");
        t.assertTrue(again.members.get(0).traits().equals(List.of("lava_walker")) && again.members.get(0).barding() != null, "its members");
        t.assertTrue(again.timeline.steps().get(1).events().stream().anyMatch(e -> e.kind() == Route.Kind.COUNTERED), "the counter on the lava node");
        int items = 0, itemsBack = 0;
        for (var l : party.loot) items += l.size();
        for (var l : again.loot) itemsBack += l.size();
        t.assertTrue(items == itemsBack, "its loot");
        cleanUp(t, p);
        t.succeed();
    }

    @GameTest(template = "field", batch = "adventure")
    public static void aBrokenBoardChangesNothingAndANewOneShowsTheSame(GameTestHelper t) {
        ServerPlayer p = MailKit.player(t, H.offset(2, 0, 2));
        GlobalPos h = hatchery(t, p, H);
        AdventureBoardBlockEntity be = board(t, p, BOARD, h);
        BlockPos m = be.getBlockPos();
        t.assertTrue(t.getLevel().getBlockState(AdventureBoardBlock.part(m, net.minecraft.core.Direction.SOUTH, 5)).getBlock() instanceof AdventureBoardBlock, "six parts");
        start(t, p, h, lava(0), mature(t, p, h));
        t.assertTrue(t.getLevel().getBlockState(m).getValue(AdventureBoardBlock.STATUS) == AdventureBoardBlock.Status.ACTIVE, "the board shows the party away");
        t.getLevel().destroyBlock(AdventureBoardBlock.part(m, net.minecraft.core.Direction.SOUTH, 3), false);
        for (int i = 0; i < 6; i++) t.assertTrue(t.getLevel().getBlockState(AdventureBoardBlock.part(m, net.minecraft.core.Direction.SOUTH, i)).isAir(), "every part gone: " + i);
        t.assertTrue(AdventureData.get(s(t)).find(p.getUUID(), h).parties.size() == 1, "the party is still away");
        AdventureBoardBlockEntity again = board(t, p, BOARD.offset(0, 0, 4), h);
        t.assertTrue(BoardViews.of(p, again).parties().size() == 1, "a new board shows it");
        cleanUp(t, p);
        t.succeed();
    }

    @GameTest(template = "field", batch = "adventure")
    public static void aPartyWhoseHatcheryIsGoneComesHomeToNoHatchery(GameTestHelper t) {
        ServerPlayer p = MailKit.player(t, H.offset(2, 0, 2));
        GlobalPos h = hatchery(t, p, H);
        Roster.Entry e = mature(t, p, h);
        start(t, p, h, lava(0), e);
        t.getLevel().setBlockAndUpdate(h.pos(), Blocks.AIR.defaultBlockState());
        Ranch.roster(s(t)).orphan(h);
        Returns.fastForward(s(t), p.getUUID(), 100000);
        t.assertTrue(e.where == Roster.Where.NONE, "No hatchery: " + e.where);
        cleanUp(t, p);
        t.succeed();
    }

    @GameTest(template = "field", batch = "adventure")
    public static void anOfflineOwnersPartyComesHomeAndTheReportWaits(GameTestHelper t) {
        ServerPlayer p = MailKit.plain(t, "offline", H.offset(2, 0, 2));
        GlobalPos h = hatchery(t, p, H);
        Roster.Entry e = mature(t, p, h);
        start(t, p, h, lava(0), e);
        t.assertTrue(s(t).getPlayerList().getPlayer(p.getUUID()) == null, "setup: the owner is not online");
        Returns.fastForward(s(t), p.getUUID(), 100000);
        t.assertTrue(e.livesAt(h) && reports(t, p).size() >= 1, "home, the report in their Inbox with no mailbox");
        Letter l = reports(t, p).get(0);
        t.assertTrue(l.delivered && !l.returned && l.from == null, "delivered at once, never returned (no sender player)");
        cleanUp(t, p);
        t.succeed();
    }

    /** a party home with this many stacks of loot: its report letters */
    private static List<Letter> lootHome(GameTestHelper t, ServerPlayer p, int stacks) {
        GlobalPos h = hatchery(t, p, H);
        Roster.Entry e = mature(t, p, h);
        AdventureData.Party party = start(t, p, h, lava(0), e);
        party.loot.clear();
        for (int i = 0; i < party.timeline.steps().size(); i++) party.loot.add(new java.util.ArrayList<>());
        for (int i = 0; i < stacks; i++) party.loot.get(0).add(new ItemStack(net.minecraft.world.item.Items.STICK, i % 64 + 1));
        Returns.fastForward(s(t), p.getUUID(), 100000);
        return reports(t, p);
    }

    private static int stacks(List<Letter> mail) {
        int n = 0;
        for (Letter l : mail) for (ItemStack it : l.items) if (!it.isEmpty()) n++;
        return n;
    }

    @GameTest(template = "field", batch = "adventure")
    public static void theMostAQuestBringsIsOneLetter(GameTestHelper t) {
        ServerPlayer p = MailKit.player(t, H.offset(2, 0, 2));
        List<Letter> mail = lootHome(t, p, MailRules.SYSTEM_ATTACH);
        t.assertTrue(mail.size() == 1 && stacks(mail) == MailRules.SYSTEM_ATTACH && mail.get(0).items.size() == MailRules.SYSTEM_ATTACH,
            "27 stacks in one letter: " + mail.size() + ", " + stacks(mail));
        t.assertTrue(!mail.get(0).text.contains("title_part"), "one letter: no number in its title");
        CompoundTag saved = MailData.get(s(t)).save(new CompoundTag(), s(t).registryAccess());
        Letter again = MailData.load(saved, s(t).registryAccess()).get(mail.get(0).id);
        t.assertTrue(again != null && again.lore.equals(mail.get(0).lore) && again.fromName.equals(mail.get(0).fromName) && again.text.equals(mail.get(0).text)
            && again.courier.equals(mail.get(0).courier) && again.items.size() == MailRules.SYSTEM_ATTACH && stacks(List.of(again)) == MailRules.SYSTEM_ATTACH,
            "a report and its 27 stacks survive a save and load");
        cleanUp(t, p);
        t.succeed();
    }

    @GameTest(template = "field", batch = "adventure")
    public static void moreLootThanALetterSplitsOverLetters(GameTestHelper t) {
        ServerPlayer p = MailKit.player(t, H.offset(2, 0, 2));
        List<Letter> mail = lootHome(t, p, MailRules.SYSTEM_ATTACH + 3);
        t.assertTrue(mail.size() == 2 && stacks(mail) == MailRules.SYSTEM_ATTACH + 3, "30 stacks over 2 letters: " + mail.size() + ", " + stacks(mail));
        t.assertTrue(mail.stream().allMatch(l -> l.text.contains("title_part")), "numbered titles");
        cleanUp(t, p);
        t.succeed();
    }

    static ColonyBoards.Need need(ColonyBoards.Group g, net.minecraft.world.item.Item i, int n) { return new ColonyBoards.Need(g, new ItemStack(i, n)); }

    static int carried(List<ColonyBoards.Supply> got, net.minecraft.world.item.Item i) {
        return got.stream().flatMap(x -> x.items().stream()).filter(s -> s.is(i)).mapToInt(ItemStack::getCount).sum();
    }

    /** a colony's two supply runs carry what it is short of, the most needed first: a need one run has no room for goes
     *  to the other while it has room (a builder's third stack was dropped beside a requests run of one stack); only when
     *  both are full is the least needed left out. Common code: no colony needed */
    @GameTest(template = "field", batch = "adventure")
    public static void supplyRunsCarryEveryNeedWhileARunHasRoom(GameTestHelper t) {
        var B = ColonyBoards.Group.BUILDER;
        GlobalPos g = GlobalPos.of(t.getLevel().dimension(), t.absolutePos(BlockPos.ZERO));
        ColonyBoards.Colony c = new ColonyBoards.Colony(1, g, "Test", g);
        List<ColonyBoards.Supply> two = ColonyBoards.offers(c, List.of(need(B, Items.COBBLESTONE, 64), need(B, Items.OAK_PLANKS, 40)));
        t.assertTrue(two.size() == 2 && two.get(0).items().get(0).is(Items.COBBLESTONE) && carried(two, Items.COBBLESTONE) == 64
            && carried(two, Items.OAK_PLANKS) == 40, "one kind split in two, the most needed first: 64 cobblestone and 40 planks");
        List<ColonyBoards.Supply> spill = ColonyBoards.offers(c, List.of(need(B, Items.COBBLESTONE, 64), need(B, Items.OAK_PLANKS, 40),
            need(B, Items.TORCH, 30), need(ColonyBoards.Group.REQUESTS, Items.IRON_INGOT, 5)));
        t.assertTrue(spill.get(0).group().equals("builder") && spill.get(1).group().equals("requests"), "two kinds, one run each");
        t.assertTrue(carried(spill, Items.TORCH) == 30 && carried(spill, Items.IRON_INGOT) == 5 && carried(spill, Items.COBBLESTONE) == 64
            && carried(spill, Items.OAK_PLANKS) == 40, "the builder's third need rides on the requests run, which had room");
        List<ColonyBoards.Supply> full = ColonyBoards.offers(c, List.of(need(B, Items.COBBLESTONE, 64), need(B, Items.OAK_PLANKS, 40),
            need(B, Items.GLASS, 20), need(B, Items.STONE_BRICKS, 16), need(B, Items.OAK_LOG, 12), need(B, Items.TORCH, 8)));
        t.assertTrue(full.stream().allMatch(x -> x.items().size() <= ColonyBoards.STACKS[x.tier() - 1]), "each run within its tier's stacks");
        t.assertTrue(carried(full, Items.COBBLESTONE) == 64 && carried(full, Items.OAK_PLANKS) == 40 && carried(full, Items.GLASS) == 20
            && carried(full, Items.STONE_BRICKS) == 16 && carried(full, Items.TORCH) == 0, "both runs full: the least needed is left out");
        t.succeed();
    }
}
