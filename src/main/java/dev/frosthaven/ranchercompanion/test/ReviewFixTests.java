package dev.frosthaven.ranchercompanion.test;

import com.mojang.authlib.GameProfile;
import dev.frosthaven.ranchercompanion.RancherCompanion;
import dev.frosthaven.ranchercompanion.entity.DrekkiEntity;
import dev.frosthaven.ranchercompanion.life.DietPick;
import dev.frosthaven.ranchercompanion.life.Life;
import dev.frosthaven.ranchercompanion.look.Diet;
import dev.frosthaven.ranchercompanion.ranch.Follow;
import dev.frosthaven.ranchercompanion.ranch.Ranch;
import dev.frosthaven.ranchercompanion.ranch.Roster;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * The final pass review's findings 3, 5, 6 and 7 (1 is in PetTests, 2 in HatcheryGoneTests, 4 in LateReviewTests): a
 * base a hatchery's removal took stays cleared through a save and load while a 0.9.7 save still migrates; the diet pick
 * only with a server that has it; the diet refusal before fullness; a staying drekki's spot moved by a dismount.
 */
@GameTestHolder(RancherCompanion.ID)
@PrefixGameTestTemplate(false)
public final class ReviewFixTests {
    private ReviewFixTests() {}

    static final BlockPos A = new BlockPos(8, 1, 8), B = new BlockPos(24, 1, 8);

    /** the roster as the world saves it and loads it again (Roster.save, then the load the saved data factory calls) */
    static Roster reload(GameTestHelper t, CompoundTag tag) {
        return Roster.load(tag, t.getLevel().registryAccess());
    }

    static CompoundTag entry(CompoundTag saved, UUID id) {
        for (Tag x : saved.getList("drekki", Tag.TAG_COMPOUND)) if (((CompoundTag) x).getUUID("id").equals(id)) return (CompoundTag) x;
        return null;
    }

    /** finding 3: a drekki out whose base hatchery is broken keeps no base through a save and load (the 0.7 migration gave
     *  it its owner's main hatchery on every load before); a drekki out with no base in a save written by 0.9.7 (no
     *  "baseCleared" flag) still gets that hatchery, once, as 0.9.7 did */
    @GameTest(template = "field", timeoutTicks = 100)
    public static void aBaseARemovalTookStaysClearedAfterALoad(GameTestHelper t) {
        BlockPos a = SiteTests.stable(t, A), b = SiteTests.stable(t, B);
        ServerPlayer p = PartnerReviewTests.named(t, "BaseLoader", a);
        Roster r = Ranch.roster(t.getLevel().getServer());
        Roster.Entry out = SiteTests.hatch(t, p, a);
        PartnerReviewTests.act(p, a, Ranch.Action.CHECK_OUT, out.id);
        SiteTests.hatch(t, p, b); SiteTests.hatch(t, p, b);  /* the owner's main hatchery: the one the migration would pick */
        GlobalPos atB = PartnerReviewTests.at(t, b);
        t.assertTrue(PartnerReviewTests.at(t, a).equals(out.base) && out.where == Roster.Where.OUT, "setup: out, based at A");
        t.getLevel().destroyBlock(a, true);  /* the real removal: HatcheryBlock.onRemove, Ranch.hatcheryBroken, Roster.orphan */
        t.assertTrue(out.base == null, "A broken: its base is cleared");
        CompoundTag saved = r.save(new CompoundTag(), t.getLevel().registryAccess());
        CompoundTag mine = entry(saved, out.id);
        t.assertTrue(!mine.contains("base") && mine.getBoolean("baseCleared"), "on disk: no base, and baseCleared: " + mine.getAllKeys());
        Roster loaded = reload(t, saved);
        t.assertTrue(loaded.get(out.id).base == null && loaded.kin(loaded.get(out.id)) == 0, "loaded: still no base, no kin (was " + loaded.get(out.id).base + ")");
        t.assertTrue(reload(t, loaded.save(new CompoundTag(), t.getLevel().registryAccess())).get(out.id).base == null, "and after a second save and load");
        /* a save from released 0.9.7: the same drekki written by its Roster.save, which had no flag (and no holder) */
        UUID oldId = UUID.randomUUID();
        CompoundTag old = new CompoundTag();
        old.putUUID("id", oldId); old.putUUID("owner", p.getUUID()); old.put("save", out.save.copy()); old.putString("where", "OUT");
        CompoundTag oldSave = saved.copy();
        oldSave.getList("drekki", Tag.TAG_COMPOUND).add(old);
        Roster migrated = reload(t, oldSave);
        t.assertTrue(atB.equals(migrated.get(oldId).base), "a 0.9.7 drekki out with no base: its owner's main hatchery, as before (" + migrated.get(oldId).base + ")");
        t.assertTrue(migrated.get(out.id).base == null, "beside it, the cleared one stays cleared");
        t.assertTrue(atB.equals(reload(t, migrated.save(new CompoundTag(), t.getLevel().registryAccess())).get(oldId).base), "the migrated base is saved: kept");
        /* filed again: the flag goes with the new base */
        r.move(out, Roster.Where.HOME, atB);
        t.assertFalse(entry(r.save(new CompoundTag(), t.getLevel().registryAccess()), out.id).contains("baseCleared"), "checked in again: no flag");
        PartnerReviewTests.done(t, p);
    }

    /** finding 5: the diet pick's cells show only when the game's connection has the pup_diets channel (a server with
     *  the feature); a pup's screen against an older server shows the plain diet line. The screen asks DietPick.shown
     *  with its connection; here the connection is a real one, its channels negotiated or not */
    @GameTest(template = "field", timeoutTicks = 100)
    public static void theDietPickShowsOnlyWithAServerThatHasIt(GameTestHelper t) {
        BlockPos a = SiteTests.stable(t, A);
        ServerPlayer p = PartnerReviewTests.named(t, "DietChannel", a);
        DrekkiEntity pup = Ranch.liveOf(SiteTests.hatch(t, p, a).id);
        t.assertTrue(DietPick.open(pup), "setup: a pup, its pick open");
        t.assertFalse(DietPick.shown(pup, p.connection), "no pup_diets channel (an older server): no cells");
        t.assertFalse(DietPick.shown(pup, null), "no connection: no cells");
        net.neoforged.neoforge.network.registration.ChannelAttributes.getOrCreateAdHocChannels(p.connection.getConnection())
            .add(dev.frosthaven.ranchercompanion.net.PupDiets.TYPE.id());
        t.assertTrue(DietPick.shown(pup, p.connection), "with the channel: the cells");
        pup.setLook(2, pup.line(), pup.diet(), pup.astral(), pup.horn());
        t.assertFalse(DietPick.shown(pup, p.connection), "grown: the plain diet line");
        PartnerReviewTests.done(t, p);
    }

    /** a mock player whose action bar lines are kept */
    static ServerPlayer listening(GameTestHelper t, String name, BlockPos near, List<Component> bar) {
        var server = t.getLevel().getServer();
        GameProfile profile = new GameProfile(UUID.randomUUID(), name);
        var cookie = net.minecraft.server.network.CommonListenerCookie.createInitial(profile, false);
        ServerPlayer p = new ServerPlayer(server, t.getLevel(), profile, cookie.clientInformation()) {
            @Override public boolean isSpectator() { return false; }
            @Override public boolean isCreative() { return true; }
            @Override public void displayClientMessage(Component c, boolean actionBar) { if (actionBar) bar.add(c); super.displayClientMessage(c, actionBar); }
        };
        var connection = new net.minecraft.network.Connection(net.minecraft.network.protocol.PacketFlow.SERVERBOUND);
        new io.netty.channel.embedded.EmbeddedChannel(connection);
        server.getPlayerList().placeNewPlayer(connection, p, cookie);
        Ranch.TEST_SCREENS.add(p.getUUID());
        PartnerReviewTests.stand(t, p, near);
        return p;
    }

    /** a plain click with this food by packets: the action bar line's key, or "" */
    static String offer(ServerPlayer p, DrekkiEntity d, ItemStack food, List<Component> bar) {
        bar.clear();
        p.closeContainer();
        p.setItemInHand(InteractionHand.MAIN_HAND, food.copy());
        PetTests.packetClick(p, d, false);
        return bar.isEmpty() || !(bar.get(bar.size() - 1).getContents() instanceof TranslatableContents tc) ? "" : tc.getKey();
    }

    /** finding 6: food of another diet is refused for its diet first, even when it is full; a full pup with a pick that is
     *  hurt (it would take its own food) and a full grown drekki both hear "Eats ... food only"; its own food on a full,
     *  unhurt one is "Not hungry". By the real click (the server's interaction packet handler) */
    @GameTest(template = "field", timeoutTicks = 100)
    public static void theWrongDietIsSaidBeforeNotHungry(GameTestHelper t) {
        BlockPos a = SiteTests.stable(t, A);
        List<Component> bar = new ArrayList<>();
        ServerPlayer p = listening(t, "DietWords", a, bar);
        Roster.Entry e = SiteTests.hatch(t, p, a);
        DrekkiEntity pup = Ranch.liveOf(e.id);
        t.assertTrue(PartnerReviewTests.clickDrekki(p, pup) != null, "setup: its screen");
        PupDietTests.pick(p, Diet.RAW.ordinal() + 1);
        t.assertTrue(DietPick.wants(pup) == Diet.RAW.ordinal(), "setup: picked Raw");
        String wrong = "message.rancher_companion.wrong_diet", full = "message.rancher_companion.not_hungry";
        pup.life.food = Life.FOOD_MAX; pup.syncLife();
        pup.setHealth(pup.getMaxHealth() - 4);
        String said = offer(p, pup, new ItemStack(Items.WHEAT_SEEDS), bar);
        t.assertTrue(wrong.equals(said), "a full, hurt pup picked Raw, offered seeds: the diet (" + said + ")");
        pup.setHealth(pup.getMaxHealth());
        said = offer(p, pup, new ItemStack(Items.WHEAT_SEEDS), bar);
        t.assertTrue(wrong.equals(said), "full and unhurt, offered seeds: the diet (" + said + ")");
        said = offer(p, pup, new ItemStack(Items.BEEF), bar);
        t.assertTrue(full.equals(said), "full and unhurt, offered its own food: not hungry (" + said + ")");
        /* grown, of the Seed diet */
        pup.setLook(2, pup.line(), Diet.SEED.ordinal(), pup.astral(), pup.horn());
        pup.life.food = Life.FOOD_MAX; pup.syncLife();
        said = offer(p, pup, new ItemStack(Items.BEEF), bar);
        t.assertTrue(wrong.equals(said), "a full grown Seed drekki offered beef: the diet (" + said + ")");
        said = offer(p, pup, new ItemStack(Items.WHEAT_SEEDS), bar);
        t.assertTrue(full.equals(said), "and offered seeds: not hungry (" + said + ")");
        PartnerReviewTests.done(t, p);
    }

    /** finding 7: a rider gets off a drekki told to Stay somewhere else: its Stay spot is where it stands now, kept through
     *  a save and load, and it is put there again when its copy is gone (a relog, the chunk unloaded) */
    @GameTest(template = "floor", timeoutTicks = 100)
    public static void offAStayingDrekkiItStaysWhereItWasLeft(GameTestHelper t) {
        ServerPlayer p = LifeTests.player(t);
        DrekkiEntity d = CombatTests.out(t, p, 3, Diet.RAW, Life.Stance.PASSIVE);
        d.setSaddle(new ItemStack(Items.SADDLE));
        Roster r = Ranch.roster(t.getLevel().getServer());
        Roster.Entry out = r.out(p.getUUID());
        t.assertTrue(Follow.setStay(p, true) && out.stay != null, "setup: told to Stay");
        BlockPos first = out.stay.pos();
        p.startRiding(d, true);
        d.setPos(d.getX() + 3, d.getY(), d.getZ() + 2);  /* ridden away */
        p.stopRiding();  /* the real dismount: Entity.removeVehicle, its mount event */
        BlockPos here = d.blockPosition();
        t.assertTrue(!here.equals(first) && here.equals(out.stay.pos()), "off its back: its Stay spot is where it stands, " + here.toShortString() + " (" + out.stay.pos().toShortString() + ", was " + first.toShortString() + ")");
        t.assertTrue(d.isStaying(), "still told to Stay");
        Roster loaded = reload(t, r.save(new CompoundTag(), t.getLevel().registryAccess()));
        t.assertTrue(here.equals(loaded.get(out.id).stay.pos()), "saved and loaded: the new spot");
        /* its copy gone (as a relog or an unloaded chunk leaves it): it is put back at the new spot */
        Ranch.touch(d);
        d.discard();
        Follow.bringBack(p);
        DrekkiEntity back = Ranch.liveOf(out.id);
        t.assertTrue(back != null && back.blockPosition().closerThan(here, 1.5), "back at the new spot: " + (back == null ? "none" : back.blockPosition().toShortString()));
        r.remove(out.id);
        if (back != null) back.discard();
        t.succeed();
    }
}
