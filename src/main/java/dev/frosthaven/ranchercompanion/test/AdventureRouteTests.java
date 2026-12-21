package dev.frosthaven.ranchercompanion.test;

import static dev.frosthaven.ranchercompanion.test.AdventureKit.*;

import dev.frosthaven.ranchercompanion.RancherCompanion;
import dev.frosthaven.ranchercompanion.adventure.AdventureData;
import dev.frosthaven.ranchercompanion.adventure.AdventureNbt;
import dev.frosthaven.ranchercompanion.adventure.Adventures;
import dev.frosthaven.ranchercompanion.adventure.Guild;
import dev.frosthaven.ranchercompanion.adventure.QuestGen;
import dev.frosthaven.ranchercompanion.adventure.Returns;
import dev.frosthaven.ranchercompanion.adventure.Route;
import dev.frosthaven.ranchercompanion.mail.Letter;
import dev.frosthaven.ranchercompanion.ranch.Roster;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** A quest's three routes on the server (spec, "Routes"): the send takes the chosen one, a save keeps it, a route the
 *  quest does not have is refused, and a party saved before routes reads as the first route. */
@GameTestHolder(RancherCompanion.ID)
@PrefixGameTestTemplate(false)
public final class AdventureRouteTests {
    private AdventureRouteTests() {}

    static final BlockPos H = new BlockPos(6, 1, 6);

    /** the first quest of the day at a new hatchery of a guild member, with one Mature drekki there */
    record Setup(ServerPlayer p, GlobalPos h, Roster.Entry e, List<Route.Quest> routes) {}

    static Setup setup(GameTestHelper t) {
        ServerPlayer p = MailKit.player(t, H.offset(2, 0, 2));
        GlobalPos h = hatchery(t, p, H);
        Guild.setMember(s(t), p.getUUID(), true);
        Roster.Entry e = mature(t, p, h);
        List<Route.Quest> routes = QuestGen.available(s(t), AdventureData.get(s(t)).book(p.getUUID(), h)).get(0);
        return new Setup(p, h, e, routes);
    }

    @GameTest(template = "field", batch = "adventure")
    public static void theSendTakesTheChosenRouteAndASaveKeepsIt(GameTestHelper t) {
        Setup x = setup(t);
        Route.Quest chosen = x.routes().get(2);
        t.assertTrue(Adventures.send(x.p(), x.p().getUUID(), x.h(), chosen.slot(), 2, List.of(x.e().id)) == null, "sent on the third route");
        AdventureData.Party party = AdventureData.get(s(t)).find(x.p().getUUID(), x.h()).parties.get(0);
        t.assertTrue(party.quest.equals(chosen) && party.quest.route() == 2, "the party's quest is the chosen route");
        Route.Timeline replay = dev.frosthaven.ranchercompanion.adventure.Sim.run(chosen, party.members, party.seed, party.startDay);
        t.assertTrue(replay.returnAt() == party.timeline.returnAt() && replay.steps().size() == party.timeline.steps().size(),
            "the timeline is the simulation of that route");
        CompoundTag saved = AdventureData.get(s(t)).save(new CompoundTag(), s(t).registryAccess());
        AdventureData.Party again = AdventureData.load(saved, s(t).registryAccess()).find(x.p().getUUID(), x.h()).parties.get(0);
        t.assertTrue(again.quest.equals(chosen) && again.quest.route() == 2, "a save and load keep the route");
        Returns.fastForward(s(t), x.p().getUUID(), 1_000_000);
        List<Letter> mail = reports(t, x.p());
        t.assertTrue(mail.stream().anyMatch(l -> l.text.contains("adventure.rancher_companion.route.forage")), "the report names the route (its first letter; more letters carry the rest)");
        cleanUp(t, x.p());
        t.succeed();
    }

    @GameTest(template = "field", batch = "adventure")
    public static void aRouteTheQuestDoesNotHaveIsRefused(GameTestHelper t) {
        Setup x = setup(t);
        int slot = x.routes().get(0).slot();
        for (int bad : new int[]{-1, Route.ROUTES, 99})
            t.assertTrue(AdventureTests.key(Adventures.send(x.p(), x.p().getUUID(), x.h(), slot, bad, List.of(x.e().id))).endsWith("bad_route"), "refused: route " + bad);
        t.assertTrue(AdventureData.get(s(t)).find(x.p().getUUID(), x.h()).parties.isEmpty() && !Adventures.away(x.e()), "nobody left");
        t.assertTrue(QuestGen.slot(QuestGen.available(s(t), AdventureData.get(s(t)).book(x.p().getUUID(), x.h())), slot) != null, "the quest is still on the board");
        cleanUp(t, x.p());
        t.succeed();
    }

    @GameTest(template = "field", batch = "adventure")
    public static void aPartySavedBeforeRoutesReadsAsTheFirstRoute(GameTestHelper t) {
        Setup x = setup(t);
        start(t, x.p(), x.h(), x.routes().get(1), x.e());
        CompoundTag saved = AdventureData.get(s(t)).save(new CompoundTag(), s(t).registryAccess());
        int stripped = 0;
        for (Tag b : saved.getList("books", Tag.TAG_COMPOUND))
            for (Tag p : ((CompoundTag) b).getList("parties", Tag.TAG_COMPOUND)) {
                CompoundTag q = ((CompoundTag) p).getCompound("quest");
                if (q.contains("route")) { q.remove("route"); stripped++; }
            }
        t.assertTrue(stripped == 1, "setup: one party's route taken out, as an older save has it");
        AdventureData.Party old = AdventureData.load(saved, s(t).registryAccess()).find(x.p().getUUID(), x.h()).parties.get(0);
        t.assertTrue(old.quest.route() == 0 && old.quest.nodes().equals(x.routes().get(1).nodes()), "read as route 0, its stops kept");
        CompoundTag bare = AdventureNbt.quest(x.routes().get(2));
        bare.remove("route");
        t.assertTrue(AdventureNbt.quest(bare).route() == 0, "a quest without a route index is route 0");
        cleanUp(t, x.p());
        t.succeed();
    }

    /** a day's quests go to different destinations while the world offers enough (every tier is in reach of every slot's
     *  fallback, so the day repeats one only when fewer than its slots exist); 30 days */
    @GameTest(template = "field", batch = "adventure")
    public static void theDaysQuestsPreferDifferentDestinations(GameTestHelper t) {
        Setup x = setup(t);
        var w = dev.frosthaven.ranchercompanion.adventure.Destinations.of(t.getLevel());
        java.util.Set<String> pool = new java.util.HashSet<>();
        for (var d : w.structures()) pool.add(QuestGen.key(d));
        for (var d : w.biomes()) pool.add(QuestGen.key(d));
        int slots = dev.frosthaven.ranchercompanion.DrekkiConfig.QUESTS_PER_DAY.get(), want = Math.min(slots, pool.size());
        RancherCompanion.LOG.info("[adventure distinct] {} destinations exist, {} slots a day", pool.size(), slots);
        for (long day = 0; day < 30; day++) {
            java.util.Set<String> keys = new java.util.HashSet<>();
            for (int slot = 0; slot < slots; slot++) {
                List<Route.Quest> q = QuestGen.make(s(t), x.p().getUUID(), x.h(), day, slot);
                if (q != null) keys.add(QuestGen.key(q.get(0)));
            }
            t.assertTrue(keys.size() == want, "day " + day + ": " + keys.size() + " different destinations of " + slots + " (" + pool.size() + " exist): " + keys);
        }
        t.succeed();
    }
}
