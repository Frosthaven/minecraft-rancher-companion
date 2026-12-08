package dev.frosthaven.ranchercompanion.test;

import dev.frosthaven.ranchercompanion.RancherCompanion;
import dev.frosthaven.ranchercompanion.block.DrekkiBlocks;
import dev.frosthaven.ranchercompanion.block.TombstoneBlock;
import dev.frosthaven.ranchercompanion.block.TombstoneBlockEntity;
import dev.frosthaven.ranchercompanion.entity.DrekkiEntity;
import dev.frosthaven.ranchercompanion.item.DrekkiData;
import dev.frosthaven.ranchercompanion.item.DrekkiItems;
import dev.frosthaven.ranchercompanion.look.Lineage;
import dev.frosthaven.ranchercompanion.ranch.Guardians;
import dev.frosthaven.ranchercompanion.ranch.Ranch;
import dev.frosthaven.ranchercompanion.ranch.Rebirth;
import dev.frosthaven.ranchercompanion.ranch.Roster;
import dev.frosthaven.ranchercompanion.ranch.Tombs;
import dev.frosthaven.ranchercompanion.ranch.Wild;
import dev.frosthaven.ranchercompanion.trait.Trait;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.Items;
import net.minecraft.world.entity.monster.Pillager;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.parameters.LootContextParamSets;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * Drekki from the wild (spec, Tombstone: wild tombstones and graveyards; Shane, 2026-11-28): their dates and make-up, a
 * graveyard's tombstone filling itself, the claim at the candle and the reclaim, a pillager leader's tombstone, and the
 * hazardous graveyard's guardian (its loot, that it leaves when it has nobody to fight, and that a slain one is the last).
 */
@GameTestHolder(RancherCompanion.ID)
@PrefixGameTestTemplate(false)
public final class WildTests {
    private WildTests() {}

    @GameTest(template = "floor", timeoutTicks = 200)
    public static void wildDrekkiAreBaseLinesWithOneToFiveTraitsAndAQuarterCenturyLived(GameTestHelper t) {
        var r = t.getLevel().random;
        Set<String> names = new HashSet<>();
        for (int i = 0; i < 400; i++) {
            String[] d = Wild.dates(r);
            LocalDate born = LocalDate.parse(d[0], Tombs.DATE), died = LocalDate.parse(d[1], Tombs.DATE);
            long years = ChronoUnit.YEARS.between(born, died);
            t.assertTrue(died.getYear() >= 1995 && died.getYear() <= 2022, "died 1995 to 2022: " + d[1]);
            t.assertTrue(years >= 25 && years <= 35, "lived 25 to 35 years: " + d[0] + " to " + d[1]);
            names.add(Wild.name(r));
        }
        t.assertTrue(Wild.names().size() == 1000 && names.size() > 300, "names from the 1000: " + Wild.names().size() + " listed, " + names.size() + " seen");
        Set<Integer> lines = new HashSet<>();
        java.util.Map<Trait.Rarity, Integer> byRarity = new java.util.EnumMap<>(Trait.Rarity.class);
        int twoEyed = 0;
        for (int i = 0; i < 120; i++) {
            CompoundTag rec = Wild.record(t.getLevel(), r, "Pip");
            int line = rec.getInt("Line"), stage = rec.getInt("Stage");
            List<String> traits = rec.getCompound("Life").getList("traits", 8).stream().map(x -> x.getAsString()).toList();
            t.assertTrue(line >= 0 && line < Lineage.BLOODLINES, "a base bloodline, never a rare line: " + line);
            t.assertTrue(stage >= 1 && stage <= 3, "any stage: " + stage);
            t.assertTrue(traits.size() >= 3 && traits.size() <= 5, "a found tombstone's drekki: 3 to 5 traits: " + traits);
            t.assertFalse(traits.contains(Trait.SPIRIT_VEIL.id), "never the breeding-only trait");
            int a1 = rec.getInt("Astral"), a2 = rec.getInt("Astral2");
            t.assertTrue(a1 != dev.frosthaven.ranchercompanion.look.Astral.DORMANT && a2 != a1, "lit eyes, a second one different: " + a1 + "/" + a2);
            if (a2 != 0) twoEyed++;
            for (String id : traits) { Trait tr = Trait.byId(id); t.assertTrue(tr.learnedBy(a1) || a2 != 0 && tr.learnedBy(a2), "only traits its eyes can learn: " + id + " for " + a1 + "/" + a2); }
            t.assertTrue(rec.hasUUID("DrekkiId") && !rec.hasUUID("Owner"), "its own id, no owner");
            t.assertTrue(Ranch.label(rec).getString().equals("Pip"), "named");
            lines.add(line);
            for (String id : traits) for (Trait tr : Trait.values()) if (tr.id.equals(id)) byRarity.merge(tr.rarity, 1, Integer::sum);
        }
        int un = byRarity.getOrDefault(Trait.Rarity.UNCOMMON, 0), ra = byRarity.getOrDefault(Trait.Rarity.RARE, 0), ep = byRarity.getOrDefault(Trait.Rarity.EPIC, 0);
        t.assertTrue(un > ra && ra > ep && ep > 0, "rarer traits turn up less (about 73/19/8%): " + byRarity);
        t.assertTrue(twoEyed >= 4 && twoEyed <= 40, "two different eyes about 15% of the time: " + twoEyed + " of 120");
        t.assertTrue(lines.size() > 20, "every color and purity in reach: " + lines.size() + " lines in 120");
        t.succeed();
    }

    private static TombstoneBlockEntity found(GameTestHelper t, BlockPos rel, int wild) {
        t.setBlock(rel.below(), Blocks.SOUL_SOIL);
        t.setBlock(rel.south().below(), Blocks.SOUL_SOIL);
        t.setBlock(rel, DrekkiBlocks.TOMBSTONE.get().defaultBlockState().setValue(TombstoneBlock.FACING, Direction.SOUTH));
        TombstoneBlockEntity be = (TombstoneBlockEntity) t.getLevel().getBlockEntity(t.absolutePos(rel));
        CompoundTag tag = be.saveWithoutMetadata(t.getLevel().registryAccess());
        tag.putInt("Wild", wild);
        be.loadWithComponents(tag, t.getLevel().registryAccess());
        return be;
    }

    private static ItemStack strike(GameTestHelper t, ServerPlayer p, TombstoneBlockEntity be) {
        BlockPos pos = be.getBlockPos();
        p.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, new ItemStack(net.minecraft.world.item.Items.FLINT_AND_STEEL));
        var hit = new net.minecraft.world.phys.BlockHitResult(net.minecraft.world.phys.Vec3.atCenterOf(pos), Direction.NORTH, pos, false);
        t.getLevel().getBlockState(pos).useItemOn(p.getMainHandItem(), t.getLevel(), p, net.minecraft.world.InteractionHand.MAIN_HAND, hit);
        return p.getMainHandItem();
    }

    @GameTest(template = "floor", timeoutTicks = 100)
    public static void aFoundTombstoneFillsItselfAndTheFirstToLightItClaimsIt(GameTestHelper t) {
        TombstoneBlockEntity active = found(t, new BlockPos(3, 1, 3), TombstoneBlockEntity.WILD_ACTIVE);
        TombstoneBlockEntity decor = found(t, new BlockPos(8, 1, 3), TombstoneBlockEntity.WILD_DECOR);
        TombstoneBlockEntity mined = found(t, new BlockPos(6, 1, 7), TombstoneBlockEntity.WILD_ACTIVE);
        t.runAfterDelay(3, () -> {
            String name = active.name();
            t.assertTrue(!name.isEmpty() && !active.born().isEmpty() && !active.date().isEmpty(), "named, born and died");
            t.assertTrue(active.hasRecord() && active.recordOwner() == null, "a wild drekki's record, nobody's yet");
            t.assertTrue(decor.name().isEmpty() && decor.born().isEmpty() && decor.date().isEmpty() && !decor.hasRecord() && decor.items().isEmpty(), "a decorative one: blank (no name or dates), no drekki, no gear");
            /* its message keeps formatting codes, as names do (Shane, 2026-11-28): an unknown code goes, the text shows styled */
            t.assertTrue(decor.setMessage("\u00a7cRest \u00a7zwell"), "a blank stone takes a message");
            var shown = dev.frosthaven.ranchercompanion.item.TombstoneItem.styled(decor.message());
            t.assertTrue(decor.message().contains("\u00a7c") && !decor.message().contains("\u00a7z") && shown.getString().equals("Rest well"),
                "codes kept, an unknown one dropped: '" + decor.message() + "' shows '" + shown.getString() + "'");
            t.assertTrue(dev.frosthaven.ranchercompanion.item.TombstoneItem.lines("", "", "", decor.message()).get(0).getString().contains("Rest well"), "the hover shows it styled");
            @SuppressWarnings("removal") ServerPlayer finder = t.makeMockServerPlayerInLevel();
            @SuppressWarnings("removal") ServerPlayer other = t.makeMockServerPlayerInLevel();
            finder.moveTo(t.absoluteVec(new BlockPos(3, 1, 5).getCenter()));
            finder.setGameMode(net.minecraft.world.level.GameType.SURVIVAL);  /* its flint and steel wears, as a player's does */
            other.moveTo(t.absoluteVec(new BlockPos(4, 1, 5).getCenter()));
            t.assertTrue(Rebirth.owner(other, active) && Rebirth.owner(finder, active), "unclaimed: anyone may put a blossom in");
            active.items().setItem(3, new ItemStack(DrekkiItems.LOTUS_BLOSSOM.get()));
            t.assertTrue(!active.summoned(), "a blossom in: the ghost waits for its claim");
            /* picked up, lit or not, it is the miner's: a second found stone, mined by `other` in survival */
            t.getLevel().setBlock(mined.getBlockPos(), mined.getBlockState().setValue(dev.frosthaven.ranchercompanion.block.TombstoneBlock.CANDLE, dev.frosthaven.ranchercompanion.block.TombstoneBlock.Candle.LIT), 3);
            other.setGameMode(net.minecraft.world.level.GameType.SURVIVAL);  /* a creative player does not claim by mining */
            mined.getBlockState().getBlock().playerWillDestroy(t.getLevel(), mined.getBlockPos(), mined.getBlockState(), other);
            var rec = mined.collectComponents().get(DrekkiData.TOMB_DREKKI.get());
            t.assertTrue(other.getUUID().equals(mined.recordOwner()) && rec != null && other.getUUID().equals(rec.getUUID("Owner")) && !mined.summoned(),
                "a found stone, mined: the item's record is the miner's, no ghost (owner " + mined.recordOwner() + ", record " + mined.hasRecord() + ", summoned " + mined.summoned() + ")");
            /* taken home: the item placed elsewhere on soul soil, a blossom in: its ghost rises there for the miner */
            ItemStack carried = new ItemStack(DrekkiBlocks.TOMBSTONE.get());
            carried.applyComponents(mined.collectComponents());
            BlockPos home = new BlockPos(1, 1, 7);
            t.setBlock(home.below(), Blocks.SOUL_SOIL);
            t.setBlock(home, DrekkiBlocks.TOMBSTONE.get().defaultBlockState().setValue(TombstoneBlock.FACING, Direction.SOUTH));
            TombstoneBlockEntity placed = (TombstoneBlockEntity) t.getLevel().getBlockEntity(t.absolutePos(home));
            placed.applyComponentsFromItemStack(carried);
            placed.items().setItem(3, new ItemStack(DrekkiItems.LOTUS_BLOSSOM.get()));
            t.assertTrue(placed.hasRecord() && other.getUUID().equals(placed.recordOwner()) && placed.summoned(), "taken home: its ghost rises at the new spot (owner " + placed.recordOwner() + ", summoned " + placed.summoned() + ")");
            /* found lit: a sneak click puts it out (it stays out), so the next light can claim it */
            var at = active.getBlockPos();
            t.getLevel().setBlock(at, active.getBlockState().setValue(dev.frosthaven.ranchercompanion.block.TombstoneBlock.CANDLE, dev.frosthaven.ranchercompanion.block.TombstoneBlock.Candle.LIT), 3);
            active.putOut(other);
            t.assertTrue(t.getLevel().getBlockState(at).getValue(dev.frosthaven.ranchercompanion.block.TombstoneBlock.CANDLE) == dev.frosthaven.ranchercompanion.block.TombstoneBlock.Candle.UNLIT
                && active.recordOwner() == null, "found lit: put out by anyone, still unclaimed");
            t.assertTrue(strike(t, finder, active).getDamageValue() == 1 && finder.getUUID().equals(active.recordOwner()), "the first to light its candle claims it");
            t.assertTrue(active.summoned() && active.reviveStart() != 0, "its ghost rises and the day starts");
            t.assertFalse(Rebirth.owner(other, active), "now it is the finder's alone");
            var ow = t.getLevel().getServer().overworld();
            ow.setDayTime(ow.getDayTime() + Roster.DAY + 20);  /* its day has passed */
            t.assertTrue(Rebirth.reclaimWhy(finder, active) == null, "ready to reclaim: " + Rebirth.reclaimWhy(finder, active));
            Rebirth.reclaim(finder, active.getBlockPos(), active);
            Roster.Entry e = Ranch.roster(t.getLevel().getServer()).out(finder.getUUID());
            t.assertTrue(e != null && Ranch.label(e.save).getString().equals(name), "reclaimed: " + name + " is with its finder");
            t.assertTrue(!active.hasRecord(), "the tombstone is used");
            DrekkiEntity d = Ranch.liveOf(e.id);
            if (d != null) d.discard();
            Ranch.roster(t.getLevel().getServer()).remove(e.id);
            t.succeed();
        });
    }

    @GameTest(template = "floor", timeoutTicks = 200)
    public static void aPillagerLeaderDropsAWildTombstoneAFifthOfTheTime(GameTestHelper t) {
        var table = t.getLevel().getServer().reloadableRegistries().getLootTable(ResourceKey.create(Registries.LOOT_TABLE, ResourceLocation.parse("minecraft:entities/pillager")));
        @SuppressWarnings("removal") ServerPlayer p = t.makeMockServerPlayerInLevel();
        Pillager leader = EntityType.PILLAGER.create(t.getLevel()), plain = EntityType.PILLAGER.create(t.getLevel());
        leader.moveTo(t.absoluteVec(new BlockPos(3, 1, 3).getCenter()));
        plain.moveTo(t.absoluteVec(new BlockPos(5, 1, 3).getCenter()));
        leader.setPatrolLeader(true);
        int rolls = 1500, fromLeader = 0;
        for (int i = 0; i < rolls; i++) {
            for (Pillager who : new Pillager[]{leader, plain}) {
                LootParams params = new LootParams.Builder(t.getLevel()).withParameter(LootContextParams.THIS_ENTITY, who)
                    .withParameter(LootContextParams.ORIGIN, who.position()).withParameter(LootContextParams.DAMAGE_SOURCE, t.getLevel().damageSources().playerAttack(p))
                    .withOptionalParameter(LootContextParams.ATTACKING_ENTITY, p).withOptionalParameter(LootContextParams.DIRECT_ATTACKING_ENTITY, p)
                    .withParameter(LootContextParams.LAST_DAMAGE_PLAYER, p).create(LootContextParamSets.ENTITY);
                for (ItemStack s : table.getRandomItems(params)) {
                    if (!s.is(DrekkiItems.TOMBSTONE.get())) continue;
                    if (who == plain) { t.fail("a pillager that leads nothing dropped a tombstone"); return; }
                    CompoundTag rec = s.get(DrekkiData.TOMB_DREKKI.get());
                    t.assertTrue(rec != null && rec.hasUUID("DrekkiId") && !rec.hasUUID("Owner") && !rec.getString("TombBorn").isEmpty()
                        && s.has(DrekkiData.TOMB_NAME.get()) && s.has(DrekkiData.TOMB_DATE.get()), "a wild drekki's tombstone: named, dated, nobody's");
                    fromLeader++;
                }
            }
        }
        double rate = fromLeader / (double) rolls;
        t.assertTrue(rate > 0.16 && rate < 0.24, "about a fifth of a leader's drops: " + rate);
        t.succeed();
    }

    @GameTest(template = "floor", timeoutTicks = 400)
    public static void theGuardianFightsLeavesWhenAloneAndOnceSlainIsTheLast(GameTestHelper t) {
        @SuppressWarnings("removal") ServerPlayer p = t.makeMockServerPlayerInLevel();
        p.setGameMode(net.minecraft.world.level.GameType.SURVIVAL);
        p.moveTo(t.absoluteVec(new BlockPos(2, 1, 2).getCenter()));
        String key = "test@" + t.absolutePos(BlockPos.ZERO).asLong();
        DrekkiEntity g = Guardians.wake(t.getLevel(), t.absolutePos(new BlockPos(6, 1, 6)), p, key);
        t.assertTrue(g instanceof net.minecraft.world.entity.monster.Enemy && g.stage() == 3 && g.line() == Lineage.BAKENEKO && !g.owned(), "a hostile Mature Bakeneko, nobody's");
        t.assertTrue(g.getTarget() == p, "it goes for the one who dug");
        t.assertFalse(g.shouldBeSaved(), "never saved with its chunk");
        p.setGameMode(net.minecraft.world.level.GameType.CREATIVE);  /* nobody it may fight now */
        t.runAfterDelay(230, () -> {
            t.assertTrue(g.isRemoved(), "with nobody to fight for 10 s it leaves");
            t.assertFalse(Guardians.get(t.getLevel().getServer()).defeated(key), "a guardian that left is not defeated: its graveyard wakes it again");
            DrekkiEntity g2 = Guardians.wake(t.getLevel(), t.absolutePos(new BlockPos(6, 1, 6)), p, key);
            BlockPos at = g2.blockPosition();
            g2.hurt(t.getLevel().damageSources().playerAttack(p), 1000);
            t.runAfterDelay(2, () -> {
                t.assertTrue(Guardians.get(t.getLevel().getServer()).defeated(key), "slain: its graveyard is done for good");
                List<ItemStack> drops = t.getLevel().getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class, new net.minecraft.world.phys.AABB(at).inflate(4)).stream().map(i -> i.getItem()).toList();
                int blossoms = drops.stream().filter(s -> s.is(DrekkiItems.LOTUS_BLOSSOM.get())).mapToInt(ItemStack::getCount).sum();
                int seeds = drops.stream().filter(s -> s.is(DrekkiItems.LOTUS_SEEDS.get())).mapToInt(ItemStack::getCount).sum();
                long brews = drops.stream().filter(s -> DrekkiItems.TONICS.stream().anyMatch(x -> s.is(x.get())) || DrekkiItems.STAT_TONICS.stream().anyMatch(x -> s.is(x.get())) || dev.frosthaven.ranchercompanion.item.DrekkiPotions.step(s) > 0).count();  /* the stat tonics are in the pool too */
                t.assertTrue(blossoms >= 2 && blossoms <= 3 && seeds >= 2 && seeds <= 3, "2 to 3 lotus blossoms and seeds: " + blossoms + ", " + seeds);
                t.assertTrue(brews >= 1 && brews <= 3, "1 to 3 tonics or potions: " + brews);
                t.succeed();
            });
        });
    }

    /** a drekki with no owner moves its legs as an owned one does (2026-11-29: an abandoned stable's stray slid about in
     *  its idle pose); only a showcase display (no AI) keeps its pinned loop */
    @GameTest(template = "floor", timeoutTicks = 40)
    public static void strayAndGuardianWalkOnlyADisplayKeepsItsLoop(GameTestHelper t) {
        Wild.wanderers(t.getLevel(), t.absolutePos(new BlockPos(5, 1, 5)));
        DrekkiEntity s = t.getLevel().getEntitiesOfClass(DrekkiEntity.class, new net.minecraft.world.phys.AABB(t.absolutePos(new BlockPos(5, 1, 5))).inflate(12), x -> x.wild()).get(0);
        DrekkiEntity g = Guardians.wake(t.getLevel(), t.absolutePos(new BlockPos(2, 1, 2)), null, "test_anim");
        DrekkiEntity show = RancherCompanion.DREKKI.get().create(t.getLevel());
        show.setNoAi(true);
        show.setAnim(dev.frosthaven.ranchercompanion.look.Anim.FEED, 0);
        for (DrekkiEntity d : new DrekkiEntity[]{s, g}) {
            d.speedForTest(0); t.assertTrue(d.anim() == dev.frosthaven.ranchercompanion.look.Anim.IDLE, d.getName().getString() + " standing: idle");
            d.speedForTest(1.2); t.assertTrue(d.anim() == dev.frosthaven.ranchercompanion.look.Anim.WALK, d.getName().getString() + " walking: its walk, not a slide");
            d.speedForTest(4); t.assertTrue(d.anim() == dev.frosthaven.ranchercompanion.look.Anim.RUN, d.getName().getString() + " fast: its run");
        }
        show.speedForTest(1.2);
        t.assertTrue(show.anim() == dev.frosthaven.ranchercompanion.look.Anim.FEED, "a showcase display keeps its pinned loop");
        s.discard(); g.discard(); show.discard();
        t.getLevel().getEntitiesOfClass(DrekkiEntity.class, new net.minecraft.world.phys.AABB(t.absolutePos(new BlockPos(5, 1, 5))).inflate(12), DrekkiEntity::wild).forEach(DrekkiEntity::discard);
        t.succeed();
    }

    /** an abandoned stable's trough brings one or two strays on its first tick: unowned, wild to clients, within reach of
     *  it. Fed its diet, one becomes the feeder's (out, staying, no hatchery, still wandering); Return home files it under
     *  No hatchery with its stable forgotten */
    @GameTest(template = "floor", timeoutTicks = 100)
    public static void aStableStrayIsTamedByItsDietAndGoesHomeToNoHatchery(GameTestHelper t) {
        BlockPos at = new BlockPos(5, 1, 5);
        t.setBlock(at, DrekkiBlocks.TROUGH.get());
        var be = (dev.frosthaven.ranchercompanion.block.TroughBlockEntity) t.getBlockEntity(at);
        CompoundTag tag = be.saveCustomOnly(t.getLevel().registryAccess());
        tag.putBoolean("Wild", true);
        be.loadCustomOnly(tag, t.getLevel().registryAccess());
        ServerPlayer p = LifeTests.player(t);
        p.setGameMode(net.minecraft.world.level.GameType.SURVIVAL);
        t.runAfterDelay(4, () -> {
            var box = new net.minecraft.world.phys.AABB(t.absolutePos(at)).inflate(12);
            List<DrekkiEntity> w = t.getLevel().getEntitiesOfClass(DrekkiEntity.class, box, x -> x.wildHome() != null);
            t.assertTrue(w.size() == 1 || w.size() == 2, "one or two strays: " + w.size());
            DrekkiEntity d = w.get(0);
            t.assertTrue(!d.owned() && d.wild() && d.line() < Lineage.BLOODLINES && d.wildHome().equals(t.absolutePos(at)), "unowned, wild, a base line, tied to its trough");
            t.assertTrue(w.stream().allMatch(x -> x.life.traits.size() >= 1 && x.life.traits.size() <= 3 && !x.life.traits.contains(Trait.SPIRIT_VEIL.id)), "a stray: 1 to 3 traits, never the breeding-only one");
            java.util.Set<Integer> overworld = java.util.Set.of(dev.frosthaven.ranchercompanion.look.Astral.SOLAR, dev.frosthaven.ranchercompanion.look.Astral.LUNAR, dev.frosthaven.ranchercompanion.look.Astral.DEEP);
            t.assertTrue(w.stream().allMatch(x -> overworld.contains(x.astral()) && (x.astral2() == 0 || overworld.contains(x.astral2()))), "a stray's eyes: the overworld's (no Aero, Underworld or End)");
            t.assertTrue(d.getRestrictCenter().equals(t.absolutePos(at)) && d.getRestrictRadius() == DrekkiEntity.WILD_REACH, "it wanders within reach of the trough");
            ItemStack food = ItemStack.EMPTY;
            for (var it : new net.minecraft.world.item.Item[]{Items.BEEF, Items.COOKED_BEEF, Items.WHEAT_SEEDS, Items.CARROT}) {
                if (dev.frosthaven.ranchercompanion.life.Vitals.eats(d, new ItemStack(it))) { food = new ItemStack(it, 3); break; }
            }
            t.assertFalse(food.isEmpty(), "some food fits its diet");
            t.assertTrue(d.interact(p, net.minecraft.world.InteractionHand.MAIN_HAND) != null, "a click does not throw");
            t.assertTrue(!d.owned(), "an empty hand does not tame it");
            p.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, food);
            d.interact(p, net.minecraft.world.InteractionHand.MAIN_HAND);
            Roster.Entry e = Ranch.roster(t.getLevel().getServer()).get(d.drekkiId());
            t.assertTrue(d.owned() && p.getUUID().equals(d.owner()) && !d.wild(), "fed its diet, it is the feeder's: " + d.owned());
            t.assertTrue(e != null && e.where == Roster.Where.OUT && e.base == null && d.isStaying() && d.wildHome() != null, "out with them, staying at its stable, no hatchery");
            t.assertTrue(p.getMainHandItem().getCount() == 2, "one food eaten");
            dev.frosthaven.ranchercompanion.ranch.Checkout.returnHome(p, d);
            Roster.Entry h = Ranch.roster(t.getLevel().getServer()).get(e.id);
            t.assertTrue(h.where == Roster.Where.NONE && !h.save.contains("WildHome") && d.isRemoved(), "Return home: No hatchery, its stable forgotten");
            for (DrekkiEntity x : w) if (!x.isRemoved()) x.discard();
            t.succeed();
        });
    }
}
