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

}
