package dev.frosthaven.ranchercompanion.test;

import dev.frosthaven.ranchercompanion.RancherCompanion;
import dev.frosthaven.ranchercompanion.entity.DrekkiEntity;
import dev.frosthaven.ranchercompanion.item.DrekkiData;
import dev.frosthaven.ranchercompanion.item.DrekkiItems;
import dev.frosthaven.ranchercompanion.item.StatTonics;
import dev.frosthaven.ranchercompanion.life.Ranks;
import dev.frosthaven.ranchercompanion.ranch.Pairing;
import dev.frosthaven.ranchercompanion.ranch.Ranch;
import dev.frosthaven.ranchercompanion.ranch.Roster;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** The stat tonics (spec, Drekki stats: tonics): brewed, taken by a pairing and carried on its egg to the hatch. */
@GameTestHolder(RancherCompanion.ID)
@PrefixGameTestTemplate(false)
public final class StatTonicTests {
    private StatTonicTests() {}

    /** every stat tonic has its brewing recipe: Greater from an Awkward Potion, Lesser from Greater */
    @GameTest(template = "floor")
    public static void everyStatTonicIsBrewed(GameTestHelper t) {
        var brewing = t.getLevel().getServer().potionBrewing();
        for (Ranks.Stat s : Ranks.Stat.values()) for (boolean g : new boolean[]{true, false}) {
            ItemStack out = new ItemStack(DrekkiItems.statTonic(s, g));
            boolean made = brewing.getRecipes().stream().anyMatch(r -> r instanceof net.neoforged.neoforge.common.brewing.BrewingRecipe b && ItemStack.isSameItem(b.getOutput(), out));
            t.assertTrue(made, StatTonics.id(s, g) + " is brewed");
            t.assertTrue(out.is(dev.frosthaven.ranchercompanion.block.HatcheryMenu.TONICS), StatTonics.id(s, g) + " fits the tonic slot");
        }
        ItemStack lesser = new ItemStack(DrekkiItems.statTonic(Ranks.Stat.SPEED, false));
        t.assertTrue(brewing.mix(new ItemStack(net.minecraft.world.item.Items.FERMENTED_SPIDER_EYE), new ItemStack(DrekkiItems.statTonic(Ranks.Stat.SPEED, true))).is(lesser.getItem()),
            "Greater Speed and a fermented spider eye brew Lesser Speed");
        t.succeed();
    }

    /** a pairing with Greater Power in the slot: the egg carries the favor and the tonic is used up; the pup hatched from it
     *  has its parents' higher Power and one more */
    @GameTest(template = "floor")
    public static void aStatTonicGoesWithTheEggToTheHatch(GameTestHelper t) {
        BlockPos h = PairingTests.stable(t);
        ServerPlayer p = PairingTests.player(t);
        Roster.Entry a = PairingTests.mature(t, p, h, 3, 0), b = PairingTests.mature(t, p, h, 3, 0);  /* two pure Moss: a pure pup, budget 3 */
        Ranch.liveOf(a.id).life.ranks = new int[]{Ranks.A, Ranks.B, Ranks.B, Ranks.A};
        Ranch.liveOf(b.id).life.ranks = new int[]{Ranks.B, Ranks.A, Ranks.A, Ranks.B};
        Ranch.touch(Ranch.liveOf(a.id)); Ranch.touch(Ranch.liveOf(b.id));
        Ranch.act(p, h, Ranch.Action.PAIR, a.id, b.id);
        var be = PairingTests.be(t, h);
        be.startBreeding(be.breedA(), be.breedB(), be.breedStart(), new ItemStack(DrekkiItems.statTonic(Ranks.Stat.POWER, true)));
        PairingTests.dayPasses(t, h, a, b);
        var bred = be.egg().get(DrekkiData.BRED.get());
        if (bred == null) throw new GameTestAssertException("no bred egg");
        t.assertTrue(StatTonics.unpack(bred.getInt("Favor")) != null && StatTonics.unpack(bred.getInt("Favor")).greater(), "the egg carries Greater Power");
        t.assertTrue(be.breedTonic().isEmpty(), "the tonic is used up");
        var pinned = Ranks.pinned;
        Ranks.pinned = null;  /* the real roll for this hatch (the GameTest server pins rolls) */
        try {
            int sure = 0;
            for (int i = 0; i < 40; i++) {
                DrekkiEntity pup = RancherCompanion.DREKKI.get().create(t.getLevel());
                Pairing.hatchBred(pup, bred, t.getLevel().getRandom());
                t.assertTrue(Ranks.sum(pup.life.ranks) == 3, "the pup sums to its pure budget: " + java.util.Arrays.toString(pup.life.ranks));
                t.assertTrue(pup.life.ranks[0] >= Ranks.A, "Power from the higher parent (A), one up, the variance at most one down: " + java.util.Arrays.toString(pup.life.ranks));
                if (pup.life.ranks[0] == Ranks.S) sure++;
                pup.discard();
            }
            t.assertTrue(sure >= 30, "mostly S Power: " + sure + " of 40");
        } finally { Ranks.pinned = pinned; }
        for (Roster.Entry e : Ranch.roster(t.getLevel().getServer()).of(p.getUUID())) Ranch.act(p, h, Ranch.Action.RELEASE, e.id);
        t.succeed();
    }

    /** a pairing with Lesser Speed: the egg carries it, the tonic is used up, and the pups neglect Speed (never above the
     *  higher parent's, lower than both parents' A most of the time) */
    @GameTest(template = "floor")
    public static void aLesserTonicThroughARealPairing(GameTestHelper t) {
        BlockPos h = PairingTests.stable(t);
        ServerPlayer p = PairingTests.player(t);
        Roster.Entry a = PairingTests.mature(t, p, h, 3, 0), b = PairingTests.mature(t, p, h, 3, 0);
        Ranch.liveOf(a.id).life.ranks = new int[]{Ranks.A, Ranks.A, Ranks.B, Ranks.B};
        Ranch.liveOf(b.id).life.ranks = new int[]{Ranks.B, Ranks.A, Ranks.A, Ranks.B};
        Ranch.touch(Ranch.liveOf(a.id)); Ranch.touch(Ranch.liveOf(b.id));
        Ranch.act(p, h, Ranch.Action.PAIR, a.id, b.id);
        var be = PairingTests.be(t, h);
        be.startBreeding(be.breedA(), be.breedB(), be.breedStart(), new ItemStack(DrekkiItems.statTonic(Ranks.Stat.SPEED, false)));
        PairingTests.dayPasses(t, h, a, b);
        var bred = be.egg().get(DrekkiData.BRED.get());
        if (bred == null) throw new GameTestAssertException("no bred egg");
        Ranks.Favor f = StatTonics.unpack(bred.getInt("Favor"));
        t.assertTrue(f != null && !f.greater() && f.stat() == Ranks.Stat.SPEED, "the egg carries Lesser Speed");
        t.assertTrue(be.breedTonic().isEmpty(), "the tonic is used up");
        var pinned = Ranks.pinned;
        Ranks.pinned = null;
        try {
            int below = 0;
            for (int i = 0; i < 40; i++) {
                DrekkiEntity pup = RancherCompanion.DREKKI.get().create(t.getLevel());
                Pairing.hatchBred(pup, bred, t.getLevel().getRandom());
                t.assertTrue(Ranks.sum(pup.life.ranks) == 3 && pup.life.ranks[1] <= Ranks.A, "Speed never above the parents' A: " + java.util.Arrays.toString(pup.life.ranks));
                if (pup.life.ranks[1] < Ranks.A) below++;
                pup.discard();
            }
            t.assertTrue(below >= 30, "mostly under A: " + below + " of 40");
        } finally { Ranks.pinned = pinned; }
        for (Roster.Entry e : Ranch.roster(t.getLevel().getServer()).of(p.getUUID())) Ranch.act(p, h, Ranch.Action.RELEASE, e.id);
        t.succeed();
    }

    /** a cancelled pairing gives its tonic back to the hatchery's owner, a stat tonic as any other */
    @GameTest(template = "floor")
    public static void aCancelledPairingGivesTheStatTonicBack(GameTestHelper t) {
        BlockPos h = PairingTests.stable(t);
        ServerPlayer p = PairingTests.player(t);
        Roster.Entry a = PairingTests.mature(t, p, h, 3, 0), b = PairingTests.mature(t, p, h, 3, 0);
        Ranch.act(p, h, Ranch.Action.PAIR, a.id, b.id);
        var be = PairingTests.be(t, h);
        ItemStack tonic = new ItemStack(DrekkiItems.statTonic(Ranks.Stat.POWER, true));
        be.startBreeding(be.breedA(), be.breedB(), be.breedStart(), tonic);
        Ranch.act(p, h, Ranch.Action.CANCEL_PAIR, null);
        t.assertTrue(p.getInventory().contains(tonic), "the tonic is back in the owner's inventory");
        for (Roster.Entry e : Ranch.roster(t.getLevel().getServer()).of(p.getUUID())) Ranch.act(p, h, Ranch.Action.RELEASE, e.id);
        t.succeed();
    }
}
