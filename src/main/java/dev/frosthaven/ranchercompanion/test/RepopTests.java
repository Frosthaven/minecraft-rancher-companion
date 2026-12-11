package dev.frosthaven.ranchercompanion.test;

import dev.frosthaven.ranchercompanion.RancherCompanion;
import dev.frosthaven.ranchercompanion.block.MailboxBlockEntity;
import dev.frosthaven.ranchercompanion.entity.DrekkiEntity;
import dev.frosthaven.ranchercompanion.item.CreativeEggItem;
import dev.frosthaven.ranchercompanion.item.DrekkiItems;
import dev.frosthaven.ranchercompanion.item.DrekkiPotions;
import dev.frosthaven.ranchercompanion.mail.Letter;
import dev.frosthaven.ranchercompanion.mail.Mail;
import dev.frosthaven.ranchercompanion.mail.MailData;
import dev.frosthaven.ranchercompanion.mail.Repopulation;
import dev.frosthaven.ranchercompanion.net.MailAct;
import dev.frosthaven.ranchercompanion.ranch.Nest;
import dev.frosthaven.ranchercompanion.ranch.Ranch;
import dev.frosthaven.ranchercompanion.ranch.Roster;
import java.util.List;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * The Benefactor's repopulation letters (spec, Mail: the repopulation letters; 0.11.6): the intro at 12 living drekki of
 * the player's own at one hatchery (not 11, not 12 over two hatcheries, eggs and ghosts not counted), once; releases
 * counted only from the intro on, ghosts not; one ordinary thank-you letter with one reward per 5; the intro a quest
 * letter (no delete, archive once emptied), the thanks ordinary mail (not in Quest, deleted once emptied); the state
 * through a save and load.
 */
@GameTestHolder(RancherCompanion.ID)
@PrefixGameTestTemplate(false)
public final class RepopTests {
    private RepopTests() {}

    private static final BlockPos A = new BlockPos(6, 1, 6), B = new BlockPos(22, 1, 6);

    private static MinecraftServer s(GameTestHelper t) { return t.getLevel().getServer(); }

    private static void hatch(GameTestHelper t, ServerPlayer p, BlockPos h, int n) { for (int i = 0; i < n; i++) SiteTests.hatch(t, p, h); }

    private static List<Letter> signed(GameTestHelper t, ServerPlayer p, String prefix) {
        return MailData.get(s(t)).all().stream().filter(l -> p.getUUID().equals(l.to) && l.loreLetter.startsWith(prefix)).toList();
    }

    private static boolean inPool(ItemStack it) {
        return it.getCount() == 1 && Repopulation.pool().stream().anyMatch(o -> ItemStack.isSameItemSameComponents(o, it));
    }

    /** one item, from the pool, in slot 0 only */
    private static boolean oneReward(Letter l) { return inPool(l.items.get(0)) && l.items.get(1).isEmpty() && l.items.get(2).isEmpty(); }

    /** the mail's saved data as a restarted server reads it: the overworld's storage saved, then the file read by a new
     *  storage over the same folder */
    static MailData fromDisk(MinecraftServer s) {
        s.overworld().getDataStorage().save();
        net.neoforged.neoforge.common.IOUtilities.waitUntilIOWorkerComplete();  /* NeoForge writes saved data on its IO worker */
        var fresh = new net.minecraft.world.level.storage.DimensionDataStorage(s.getWorldPath(net.minecraft.world.level.storage.LevelResource.ROOT).resolve("data").toFile(),
            s.getFixerUpper(), s.registryAccess());
        return fresh.computeIfAbsent(new net.minecraft.world.level.saveddata.SavedData.Factory<>(MailData::new, MailData::load, null), "rancher_companion_mail");
    }

    private static void release(ServerPlayer p, BlockPos h, int n) {
        for (int i = 0; i < n; i++) {
            List<Roster.Entry> at = Ranch.roster(p.server).at(Roster.at(p.level(), h));
            Ranch.act(p, h, Ranch.Action.RELEASE, at.stream().filter(e -> !dev.frosthaven.ranchercompanion.ranch.Pairing.ghost(e)).findFirst().orElseThrow().id);
        }
    }

    @GameTest(template = "field", timeoutTicks = 200, batch = "repop")
    public static void theIntroComesAtTwelveInOneHatcheryOnce(GameTestHelper t) {
        BlockPos a = SiteTests.stable(t, A), b = SiteTests.stable(t, B);
        ServerPlayer p = MailKit.player(t, A.offset(2, 0, 2));
        hatch(t, p, a, 6);
        hatch(t, p, b, 6);
        Mail.tick(s(t));
        t.assertTrue(signed(t, p, Repopulation.INTRO).isEmpty(), "12 drekki over two hatcheries (6 and 6): no intro");
        hatch(t, p, a, 5);
        Nest.putEgg(p, a, CreativeEggItem.egg(4));
        Mail.tick(s(t));
        t.assertTrue(signed(t, p, Repopulation.INTRO).isEmpty(), "11 drekki and an egg at one hatchery: no intro");
        Nest.hatch(p, a);
        List<Roster.Entry> home = Ranch.roster(s(t)).at(Roster.at(t.getLevel(), a));
        DrekkiEntity ghost = Ranch.liveOf(home.get(0).id);
        ghost.life.ghost = true;
        Mail.tick(s(t));
        t.assertTrue(home.size() == 12 && signed(t, p, Repopulation.INTRO).isEmpty(), "12 at one hatchery, one of them a ghost: no intro");
        ghost.life.ghost = false;
        Mail.tick(s(t));
        List<Letter> intro = signed(t, p, Repopulation.INTRO);
        t.assertTrue(intro.size() == 1 && intro.get(0).isLore() && intro.get(0).delivered && oneReward(intro.get(0)), "12 living drekki at one hatchery: one intro quest letter with one reward");
        t.assertTrue(MailData.get(s(t)).quest(p.getUUID()).contains(intro.get(0)) && MailData.get(s(t)).inbox(p.getUUID()).contains(intro.get(0)), "the intro is in the Inbox and the Quest view");
        hatch(t, p, a, 1);
        Repopulation.check(p);
        Mail.login(p);
        Mail.tick(s(t));
        t.assertTrue(signed(t, p, Repopulation.INTRO).size() == 1, "once ever: no second intro at 13, at a login or the next second");
        MailKit.cleanUp(t, p);
        t.succeed();
    }

    @GameTest(template = "field", timeoutTicks = 200, batch = "repop")
    public static void everyFifthReleaseFromTheIntroOnSendsOneThankYou(GameTestHelper t) {
        BlockPos a = SiteTests.stable(t, A);
        ServerPlayer p = MailKit.player(t, A.offset(2, 0, 2));
        UUID me = p.getUUID();
        MailData d = MailData.get(s(t));
        hatch(t, p, a, 6);
        release(p, a, 5);
        t.assertTrue(!d.repopStarted(me) && d.repopReleases(me) == 0 && signed(t, p, Repopulation.THANKS).isEmpty(), "5 releases before the intro: nothing counted, no letter");
        hatch(t, p, a, 11);
        Mail.tick(s(t));
        t.assertTrue(signed(t, p, Repopulation.INTRO).size() == 1, "the intro at 12");
        release(p, a, 4);
        t.assertTrue(d.repopReleases(me) == 4 && signed(t, p, Repopulation.THANKS).isEmpty(), "4 releases: no thank-you yet");
        Roster.Entry g = Ranch.roster(s(t)).at(Roster.at(t.getLevel(), a)).get(0);
        Ranch.liveOf(g.id).life.ghost = true;
        Ranch.act(p, a, Ranch.Action.RELEASE, g.id);
        t.assertTrue(Ranch.roster(s(t)).get(g.id) == null && d.repopReleases(me) == 4, "a ghost released: gone, not counted: record " + (Ranch.roster(s(t)).get(g.id) != null) + ", count " + d.repopReleases(me) + ", live " + (Ranch.liveOf(g.id) != null));
        release(p, a, 1);
        List<Letter> thanks = signed(t, p, Repopulation.THANKS);
        t.assertTrue(d.repopReleases(me) == 5 && thanks.size() == 1 && oneReward(thanks.get(0)), "the 5th release: exactly one thank-you letter with one reward");
        Letter first = thanks.get(0);
        t.assertTrue(first.ordinary && !first.isLore() && first.signed() && d.inbox(me).contains(first) && !d.quest(me).contains(first),
            "the thank-you is ordinary mail from the Benefactor: in the Inbox, not in Quest");
        release(p, a, 4);
        t.assertTrue(signed(t, p, Repopulation.THANKS).size() == 1, "9 releases: still one");
        release(p, a, 1);
        thanks = signed(t, p, Repopulation.THANKS);
        t.assertTrue(thanks.size() == 2 && thanks.stream().allMatch(RepopTests::oneReward), "the 10th release: a second thank-you with one reward");
        t.assertTrue(thanks.stream().map(l -> l.loreLetter).sorted().toList().equals(List.of(Repopulation.THANKS + 1, Repopulation.THANKS + 2)),
            "the texts in turn: variant 1, then 2: " + thanks.stream().map(l -> l.loreLetter).toList());

        t.assertTrue(d.releasedEver(me) == 15 && d.releasedTotal() >= 15, "lifetime: all 15 living releases, the 5 before the intro too, the ghost not: " + d.releasedEver(me));

        /* a restart: the world's saved data written to disk (<world>/data/rancher_companion_mail.dat) and read back from
           the file by a fresh storage, as a server start reads it */
        MailData back = fromDisk(s(t));
        t.assertTrue(back != d && back.repopStarted(me) && back.repopReleases(me) == 10 && back.releasedEver(me) == 15 && back.releasedTotal() == d.releasedTotal()
            && back.get(first.id).ordinary && !back.get(first.id).isLore() && back.get(signed(t, p, Repopulation.INTRO).get(0).id).isLore(),
            "from the file: intro sent, 10 counted, 15 lifetime, the total and the letters' kinds: " + back.repopStarted(me) + " " + back.repopReleases(me) + " "
            + back.releasedEver(me) + " " + back.releasedTotal() + "/" + d.releasedTotal() + " " + (back.get(first.id) != null) + " " + back.all().size() + "/" + d.all().size());

        /* the window: the intro is never deleted and archives once emptied; a thank-you deletes once emptied, never archives */
        MailboxBlockEntity box = MailKit.mailbox(t, p, A.offset(2, 0, -3));
        MailKit.open(p, box);
        BlockPos at = box.getBlockPos();
        Letter intro = signed(t, p, Repopulation.INTRO).get(0);
        MailKit.act(p, at, MailAct.DELETE, intro.id, 0);
        MailKit.act(p, at, MailAct.ARCHIVE, intro.id, 0);
        t.assertTrue(d.inbox(me).contains(intro) && !intro.archived, "the intro with its reward: neither deleted nor archived");
        MailKit.act(p, at, MailAct.TAKE, intro.id, 0);
        MailKit.act(p, at, MailAct.DELETE, intro.id, 0);
        t.assertTrue(d.inbox(me).contains(intro) && !intro.inboxGone, "the emptied intro: not deleted");
        MailKit.act(p, at, MailAct.ARCHIVE, intro.id, 0);
        t.assertTrue(intro.archived && !d.inbox(me).contains(intro) && d.quest(me).contains(intro), "the emptied intro archives into Quest");
        MailKit.act(p, at, MailAct.DELETE, first.id, 0);
        MailKit.act(p, at, MailAct.ARCHIVE, first.id, 0);
        t.assertTrue(d.inbox(me).contains(first) && !first.archived, "the thank-you with its reward: neither deleted nor archived");
        ItemStack reward = first.items.get(0).copy();
        MailKit.act(p, at, MailAct.TAKE, first.id, 0);
        t.assertTrue(MailKit.count(p, reward.getItem()) >= 1, "its reward taken into the inventory");
        MailKit.act(p, at, MailAct.ARCHIVE, first.id, 0);
        t.assertTrue(!first.archived, "an ordinary letter never archives");
        MailKit.act(p, at, MailAct.DELETE, first.id, 0);
        t.assertTrue(!d.inbox(me).contains(first) && d.get(first.id) == null && !d.quest(me).contains(first), "the emptied thank-you deletes and is forgotten");
        MailKit.cleanUp(t, p);
        t.succeed();
    }

    /** Owner rights: a partner's release of the owner's drekki counts for the owner, none for the partner */
    @GameTest(template = "field", timeoutTicks = 200, batch = "repop")
    public static void aPartnersReleaseCountsForTheOwner(GameTestHelper t) {
        BlockPos a = SiteTests.stable(t, A);
        ServerPlayer p = MailKit.player(t, A.offset(2, 0, 2)), q = MailKit.player(t, A.offset(3, 0, 2));
        hatch(t, p, a, 12);
        Mail.tick(s(t));
        KeepTests.grant(t, p, q, dev.frosthaven.ranchercompanion.ranch.Grant.THIS, Roster.at(t.getLevel(), a), dev.frosthaven.ranchercompanion.ranch.Access.Group.ALL_BITS);
        release(q, a, 1);
        MailData d = MailData.get(s(t));
        t.assertTrue(d.repopReleases(p.getUUID()) == 1 && d.repopReleases(q.getUUID()) == 0 && d.releasedEver(p.getUUID()) == 1 && d.releasedEver(q.getUUID()) == 0,
            "counted for the owner, not the partner: " + d.repopReleases(p.getUUID()) + " / " + d.repopReleases(q.getUUID()));
        MailKit.cleanUp(t, p, q);
        t.succeed();
    }

    /** `/drekki releases` (operators): the total and the top players, one player by name; refused below level 2 */
    @GameTest(template = "field", timeoutTicks = 200, batch = "repop")
    public static void theReleasesCommandReadsTheLifetimeCounts(GameTestHelper t) {
        BlockPos a = SiteTests.stable(t, A);
        String name = "Rel" + (100000 + t.getLevel().getRandom().nextInt(900000));
        ServerPlayer p = MailKit.plain(t, name, A.offset(2, 0, 2));
        MailData d = MailData.get(s(t));
        d.known(p.getUUID(), name);
        hatch(t, p, a, 3);
        release(p, a, 3);
        java.util.List<String> said = new java.util.ArrayList<>();
        net.minecraft.commands.CommandSource out = new net.minecraft.commands.CommandSource() {
            @Override public void sendSystemMessage(net.minecraft.network.chat.Component c) { said.add(c.getString()); }
            @Override public boolean acceptsSuccess() { return true; }
            @Override public boolean acceptsFailure() { return true; }
            @Override public boolean shouldInformAdmins() { return false; }
        };
        java.util.function.IntFunction<net.minecraft.commands.CommandSourceStack> at = lvl -> new net.minecraft.commands.CommandSourceStack(out,
            net.minecraft.world.phys.Vec3.ZERO, net.minecraft.world.phys.Vec2.ZERO, t.getLevel(), lvl, "test", net.minecraft.network.chat.Component.literal("test"), s(t), null);
        var cmds = s(t).getCommands();
        cmds.performPrefixedCommand(at.apply(2), "drekki releases " + name);
        t.assertTrue(said.size() == 1 && said.get(0).startsWith(name + ": 3 released") && said.get(0).contains("no intro letter yet"), "one player's line: " + said);
        said.clear();
        cmds.performPrefixedCommand(at.apply(2), "drekki releases");
        t.assertTrue(!said.isEmpty() && said.get(0).contains(d.releasedTotal() + " in all"), "the total first: " + said);
        said.clear();
        cmds.performPrefixedCommand(at.apply(2), "drekki releases Nobody" + name);
        t.assertTrue(said.size() == 1 && said.get(0).startsWith("No player named"), "an unknown name: " + said);
        var parsed = cmds.getDispatcher().parse("drekki releases", at.apply(0));
        t.assertTrue(net.minecraft.commands.Commands.getParseException(parsed) != null || parsed.getReader().canRead(), "refused below permission level 2");
        MailKit.cleanUp(t, p);
        t.succeed();
    }

    /** the reward pool (spec): the six built breeding tonics, the eight stat tonics and the Drekki Potion of Horizons, no
     *  unbuilt tonic */
    @GameTest(template = "floor", timeoutTicks = 20, batch = "repop")
    public static void theRewardPoolIsTheBuiltTonicsAndHorizons(GameTestHelper t) {
        List<ItemStack> pool = Repopulation.pool();
        long distinct = pool.stream().map(s -> s.getItem().toString() + s.getComponentsPatch()).distinct().count();
        t.assertTrue(pool.size() == 15 && distinct == 15, "15 distinct rewards: " + pool);
        t.assertTrue(pool.stream().anyMatch(DrekkiPotions::horizons), "the Drekki Potion of Horizons is in it");
        t.assertTrue(DrekkiItems.STAT_TONICS.stream().allMatch(st -> pool.stream().anyMatch(s -> s.is(st.get()))), "every stat tonic is in it");
        for (String unbuilt : List.of("bloodline_tonic", "clean_slate_tonic", "purity_tonic", "rarity_tonic"))
            t.assertTrue(pool.stream().noneMatch(s -> net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(s.getItem()).getPath().equals(unbuilt)), unbuilt + " (no effect yet) is not in it");
        t.succeed();
    }
    /** 11 at home and the 12th away from its hatchery doing this (Shane, 2026-12-11: a drekki at a hatchery always counts,
     *  whatever it does); the intro comes. "other": the 12th belongs to another hatchery; no intro */
    private static void twelfthAway(GameTestHelper t, String how) {
        BlockPos a = SiteTests.stable(t, A), b = SiteTests.stable(t, B);
        ServerPlayer p = MailKit.player(t, A.offset(2, 0, 2));
        hatch(t, p, a, 11);
        Mail.tick(s(t));
        t.assertTrue(signed(t, p, Repopulation.INTRO).isEmpty(), "11 at home: no intro yet");
        Roster.Entry e;
        if (how.equals("mail")) {  /* the real hire (MailKit.courier hatches the 12th at the hatchery, checks it out and hires it) */
            e = MailKit.courier(t, p, a, MailKit.mailbox(t, p, new BlockPos(2, 1, 12)), 2);
            t.assertTrue(e.where == Roster.Where.WORK && Ranch.roster(s(t)).at(Roster.at(t.getLevel(), a)).size() == 11, "setup: 11 at home and the mail courier at work (" + e.where + ")");
        } else {
            e = SiteTests.hatch(t, p, how.equals("other") ? b : a);
            Ranch.act(p, how.equals("other") ? b : a, Ranch.Action.CHECK_OUT, e.id);
            if (how.equals("create")) dev.frosthaven.ranchercompanion.ranch.Jobs.employ(Ranch.liveOf(e.id), 1);
        }
        t.assertTrue(how.equals("other") ? e.where == Roster.Where.OUT : e.where != Roster.Where.HOME, "setup: the 12th is away (" + e.where + ")");
        Mail.tick(s(t));
        boolean got = !signed(t, p, Repopulation.INTRO).isEmpty();
        if (how.equals("other")) t.assertFalse(got, "11 at one hatchery and the 12th of another hatchery: no intro");
        else t.assertTrue(got, "11 at home and the 12th " + how + " (" + e.where + "): the intro (" + Repopulation.mostAtOneHatchery(s(t), p.getUUID()) + ")");
        MailKit.cleanUp(t, p);
        t.succeed();
    }

    @GameTest(template = "field", timeoutTicks = 200, batch = "repop_away")
    public static void aDrekkiOutWithThePlayerCountsForItsHatchery(GameTestHelper t) { twelfthAway(t, "out"); }

    @GameTest(template = "field", timeoutTicks = 200, batch = "repop_away")
    public static void aDrekkiAtACreateJobCountsForItsHatchery(GameTestHelper t) { twelfthAway(t, "create"); }

    @GameTest(template = "field", timeoutTicks = 200, batch = "repop_away")
    public static void aMailCourierCountsForItsHatchery(GameTestHelper t) { twelfthAway(t, "mail"); }

    @GameTest(template = "field", timeoutTicks = 200, batch = "repop_away")
    public static void aDrekkiOfAnotherHatcheryDoesNotCount(GameTestHelper t) { twelfthAway(t, "other"); }

    /** a ghost away from home (out with the player) does not count either */
    @GameTest(template = "field", timeoutTicks = 200, batch = "repop_away")
    public static void aGhostAwayDoesNotCount(GameTestHelper t) {
        BlockPos a = SiteTests.stable(t, A);
        ServerPlayer p = MailKit.player(t, A.offset(2, 0, 2));
        hatch(t, p, a, 11);
        Roster.Entry e = SiteTests.hatch(t, p, a);
        Ranch.act(p, a, Ranch.Action.CHECK_OUT, e.id);
        Ranch.liveOf(e.id).life.ghost = true;
        Mail.tick(s(t));
        t.assertTrue(e.where == Roster.Where.OUT && signed(t, p, Repopulation.INTRO).isEmpty(), "11 at home and a ghost out: no intro (" + e.where + ")");
        Ranch.liveOf(e.id).life.ghost = false;
        Mail.tick(s(t));
        t.assertTrue(!signed(t, p, Repopulation.INTRO).isEmpty(), "and once it is no ghost: the intro");
        MailKit.cleanUp(t, p);
        t.succeed();
    }
}
