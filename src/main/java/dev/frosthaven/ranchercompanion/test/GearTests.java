package dev.frosthaven.ranchercompanion.test;

import dev.frosthaven.ranchercompanion.RancherCompanion;
import dev.frosthaven.ranchercompanion.entity.DrekkiEntity;
import dev.frosthaven.ranchercompanion.entity.DrekkiMenu;
import dev.frosthaven.ranchercompanion.item.Barding;
import dev.frosthaven.ranchercompanion.item.DrekkiItems;
import dev.frosthaven.ranchercompanion.item.Dyeing;
import dev.frosthaven.ranchercompanion.life.Life;
import dev.frosthaven.ranchercompanion.look.Diet;
import java.util.List;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.RecipeType;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** Barding and the accessory slot (spec, Barding; Accessory: bags; Dyeing). */
@GameTestHolder(RancherCompanion.ID)
@PrefixGameTestTemplate(false)
public final class GearTests {
    private GearTests() {}

    static ItemStack barding(Barding tier) { return new ItemStack(DrekkiItems.BARDING.get(tier).get()); }
    static ItemStack bag(int kind) { return new ItemStack(DrekkiItems.BAGS.get(kind - 1).get()); }

    /** barding as armor (0.11.0): no armor points (the armor would cut the health share a second time); a hit's health
     *  share is exactly its tier's, with the barding worn, swapped, reloaded or gone */
    @GameTest(template = "floor")
    public static void bardingGivesNoArmorPoints(GameTestHelper t) {
        ServerPlayer p = LifeTests.player(t);
        DrekkiEntity d = CombatTests.out(t, p, 3, Diet.RAW, Life.Stance.PASSIVE);
        for (Barding tier : new Barding[]{Barding.IRON, Barding.NETHERITE}) {
            d.setBardingItem(barding(tier));
            d.load(d.saveWithoutId(new net.minecraft.nbt.CompoundTag()));
            t.assertTrue(d.getArmorValue() == 0, tier + ": no armor points, got " + d.getArmorValue());
            d.setHealth(d.getMaxHealth()); d.invulnerableTime = 0;
            d.hurt(d.damageSources().generic(), 10);
            t.assertTrue(Math.abs(d.getMaxHealth() - d.getHealth() - 10 * (1 - tier.absorbs)) < 0.01f, tier + ": a hit of 10 costs " + 10 * (1 - tier.absorbs) + " health, got " + (d.getMaxHealth() - d.getHealth()));
        }
        t.succeed();
    }

    /** each hit is split (Shane, 2026-12-08): the tier's share into the barding at 1 durability per 4, the rest to health;
     *  starving skips the barding; the hit that breaks it costs its health share only; the wear reaches every game */
    @GameTest(template = "floor", timeoutTicks = 40)
    public static void bardingSplitsEachHit(GameTestHelper t) {
        ServerPlayer p = LifeTests.player(t);
        DrekkiEntity d = CombatTests.out(t, p, 3, Diet.RAW, Life.Stance.PASSIVE);
        for (Barding tier : Barding.values()) {
            d.setBardingItem(barding(tier));
            d.setHealth(d.getMaxHealth()); d.invulnerableTime = 0;
            d.hurt(d.damageSources().generic(), 40);
            float lost = d.getMaxHealth() - d.getHealth(), wear = 40 * tier.absorbs / 4;
            int worn = d.bardingItem().getDamageValue();
            t.assertTrue(Math.abs(lost - 40 * (1 - tier.absorbs)) < 0.01f && (worn == (int) Math.floor(wear) || worn == (int) Math.ceil(wear)),
                tier + ": 40 costs " + 40 * (1 - tier.absorbs) + " health and " + wear + " wear, got " + lost + " / " + worn);
        }
        d.setBardingItem(barding(Barding.IRON));
        d.setHealth(d.getMaxHealth()); d.invulnerableTime = 0;
        d.hurt(d.damageSources().generic(), 10);
        t.assertTrue(Math.abs(d.getMaxHealth() - d.getHealth() - 3) < 0.01f, "iron: a hit of 10 costs 3 health and the barding takes 7: " + (d.getMaxHealth() - d.getHealth()));
        d.setBardingItem(barding(Barding.IRON));
        float full = d.getMaxHealth();
        d.setHealth(full); d.invulnerableTime = 0;
        d.hurt(d.damageSources().starve(), 4);
        t.assertTrue(d.getHealth() == full - 4 && d.bardingItem().getDamageValue() == 0, "starving skips the barding: health " + d.getHealth());
        ItemStack last = barding(Barding.IRON);
        last.setDamageValue(last.getMaxDamage() - 1);  /* one durability left */
        d.setBardingItem(last);
        d.setHealth(full); d.invulnerableTime = 0;
        d.hurt(d.damageSources().generic(), 40);
        t.assertTrue(d.bardingItem().isEmpty() && d.barding() == 0 && Math.abs(full - d.getHealth() - 12) < 0.01f,
            "it broke on a hit of 40 and comes off; that hit cost its 30% (12), not the 28 it could not take: " + (full - d.getHealth()));
        d.setHealth(full); d.invulnerableTime = 0;
        d.hurt(d.damageSources().generic(), 5);
        t.assertTrue(d.getHealth() == full - 5, "now hits land whole: health " + d.getHealth());
        /* every game sees the barding and its wear (another mod's health bar reads it there): 28 absorbed, 7 wear */
        d.setBardingItem(barding(Barding.IRON));
        d.invulnerableTime = 0;
        d.hurt(d.damageSources().generic(), 40);
        t.runAfterDelay(8, () -> {
            t.assertTrue(d.bardingSeen().getDamageValue() == 7 && d.bardingSeen().getItem() == d.bardingItem().getItem(), "the wear is synced: " + d.bardingSeen() + " " + d.bardingSeen().getDamageValue());
            d.setBardingItem(net.minecraft.world.item.ItemStack.EMPTY);
            t.runAfterDelay(8, () -> { t.assertTrue(d.bardingSeen().isEmpty(), "taken off, it is gone for every game"); t.succeed(); });
        });
    }

    /** each slot takes only what fits the stage: barding from 2 (one barding for both stages since 0.6.0), the satchel
     *  from 2, saddlebags from 3 */
    @GameTest(template = "floor", timeoutTicks = 40)
    public static void slotsTakeTheirStage(GameTestHelper t) {
        ServerPlayer p = LifeTests.player(t);
        DrekkiEntity d = CombatTests.out(t, p, 2, Diet.RAW, Life.Stance.PASSIVE);
        d.setLook(1, d.line(), d.diet(), d.astral(), d.horn());
        t.assertTrue(!DrekkiMenu.fitsBarding(d, barding(Barding.IRON)), "a Pup wears no barding");
        d.setLook(2, d.line(), d.diet(), d.astral(), d.horn());
        t.assertTrue(DrekkiMenu.fitsBarding(d, barding(Barding.IRON)) && !DrekkiMenu.fitsBarding(d, new ItemStack(Items.IRON_CHESTPLATE)), "a Fledgling wears barding");
        t.assertTrue(DrekkiMenu.fitsAccessory(d, bag(1)) && !DrekkiMenu.fitsAccessory(d, bag(2)) && !DrekkiMenu.fitsAccessory(d, new ItemStack(Items.CHEST)),
            "a Fledgling wears a satchel, not a saddlebag or anything else");
        d.setLook(3, d.line(), d.diet(), d.astral(), d.horn());
        t.assertTrue(DrekkiMenu.fitsBarding(d, barding(Barding.IRON)) && DrekkiMenu.fitsAccessory(d, bag(1))
            && DrekkiMenu.fitsAccessory(d, bag(6)), "a Mature wears the same barding, a satchel or any saddlebag");
        t.succeed();
    }

    /** growing up keeps the barding on (one barding for both stages since 0.6.0; it went back to the owner before) */
    @GameTest(template = "floor", timeoutTicks = 40)
    public static void growingUpKeepsTheBarding(GameTestHelper t) {
        ServerPlayer p = LifeTests.player(t);
        DrekkiEntity d = CombatTests.out(t, p, 2, Diet.RAW, Life.Stance.PASSIVE);
        d.setBardingItem(barding(Barding.GOLD));
        d.setLook(3, d.line(), d.diet(), d.astral(), d.horn());
        d.outgrowBarding();
        t.assertTrue(d.bardingItem().is(DrekkiItems.BARDING.get(Barding.GOLD).get()) && !p.getInventory().contains(barding(Barding.GOLD)), "still worn, not given back");
        t.succeed();
    }

    /** a saved Fledgling barding of 0.4.0 to 0.5.x (its old id, still registered: DrekkiItems.LEGACY_FLEDGLING_BARDING)
     *  loads on the server as the one barding (mixin/LegacyBardingStackMixin; this test server is a dedicated server),
     *  both dye channels and its wear kept, in a chest too; a Mature wears it (the touch conversion is for clients) */
    @GameTest(template = "floor", timeoutTicks = 20)
    public static void anOldFledglingBardingBecomesTheOneBarding(GameTestHelper t) {
        var access = t.getLevel().registryAccess();
        ItemStack worn = barding(Barding.IRON);
        dev.frosthaven.ranchercompanion.item.Dyeing.set(worn, 0x3355aa, 0xcc2211);
        worn.setDamageValue(20);
        var tag = (net.minecraft.nbt.CompoundTag) worn.save(access);
        tag.putString("id", "rancher_companion:" + Barding.IRON.fledglingId());   /* as 0.5.x saved it */
        ItemStack loaded = ItemStack.parseOptional(access, tag);
        t.assertTrue(loaded.is(DrekkiItems.BARDING.get(Barding.IRON).get()), "loads as the one iron barding: " + loaded);
        t.assertTrue(dev.frosthaven.ranchercompanion.item.Dyeing.main(loaded) == 0x3355aa && loaded.getDamageValue() == 20, "dye and wear kept on load: " + loaded.getDamageValue());
        // a chest saved by 0.5.x: its contents load converted too
        var pos = t.absolutePos(new net.minecraft.core.BlockPos(1, 1, 1));
        t.getLevel().setBlock(pos, net.minecraft.world.level.block.Blocks.CHEST.defaultBlockState(), 3);
        var items = new net.minecraft.nbt.ListTag(); var slot = tag.copy(); slot.putByte("Slot", (byte) 4); items.add(slot);
        var chestTag = new net.minecraft.nbt.CompoundTag(); chestTag.put("Items", items);
        t.getLevel().getBlockEntity(pos).loadWithComponents(chestTag, access);
        ItemStack inChest = ((net.minecraft.world.Container) t.getLevel().getBlockEntity(pos)).getItem(4);
        t.assertTrue(inChest.is(DrekkiItems.BARDING.get(Barding.IRON).get()) && inChest.getDamageValue() == 20, "a chest's old barding loads as the one barding: " + inChest);
        // on a dedicated server no stack keeps the old id: one made under it in code is the one barding as well
        ItemStack made = new ItemStack(DrekkiItems.LEGACY_FLEDGLING_BARDING.get(Barding.IRON).get());
        t.assertTrue(made.is(DrekkiItems.BARDING.get(Barding.IRON).get()), "made under the old id: " + made);
        ServerPlayer p = LifeTests.player(t);
        DrekkiEntity d = CombatTests.out(t, p, 3, Diet.RAW, Life.Stance.PASSIVE);
        t.assertTrue(DrekkiMenu.fitsBarding(d, loaded), "a Mature wears it too");
        d.setBardingItem(loaded);
        ItemStack on = d.bardingItem();
        t.assertTrue(on.is(DrekkiItems.BARDING.get(Barding.IRON).get()), "worn, it is the one iron barding: " + on);
        t.assertTrue(dev.frosthaven.ranchercompanion.item.Dyeing.main(on) == 0x3355aa && dev.frosthaven.ranchercompanion.item.Dyeing.trim(on) == 0xcc2211,
            "both dye channels kept: " + Integer.toHexString(dev.frosthaven.ranchercompanion.item.Dyeing.main(on)) + "/" + Integer.toHexString(dev.frosthaven.ranchercompanion.item.Dyeing.trim(on)));
        t.assertTrue(on.getDamageValue() == 20 && d.getArmorValue() == 0, "its wear kept (" + on.getDamageValue() + "), no armor points since 0.11.0 (" + d.getArmorValue() + ")");
        t.succeed();
    }

    /** a huge hit (/damage 1e10, a mod's Float.MAX_VALUE) breaks the barding (its wear once wrapped to a negative number
     *  and repaired it); its health share still lands (since 0.11.0 such a hit kills the drekki, as it kills a player in
     *  armor). The part the barding could not take is never added: bardingSplitsEachHit */
    @GameTest(template = "floor", timeoutTicks = 40)
    public static void aHugeHitBreaksTheBarding(GameTestHelper t) {
        ServerPlayer p = LifeTests.player(t);
        DrekkiEntity d = CombatTests.out(t, p, 3, Diet.RAW, Life.Stance.PASSIVE);
        float full = d.getHealth();
        /* NaN: no hit at all, the barding and the health untouched */
        d.setBardingItem(barding(Barding.IRON));
        d.invulnerableTime = 0;
        d.hurt(d.damageSources().generic(), Float.NaN);
        t.assertTrue(!Float.isNaN(d.getHealth()) && d.getHealth() == full && d.bardingItem().getDamageValue() == 0, "a NaN hit does nothing (" + d.getHealth() + ")");
        /* 1e10, Float.MAX_VALUE, infinity: the barding breaks (never repaired by a wrapped wear) and the drekki dies, its
           health never NaN. Each on the same drekki with its health set back by hand (the hit kills it) */
        for (float hit : new float[]{1e10f, Float.MAX_VALUE, Float.POSITIVE_INFINITY}) {
            ItemStack worn = barding(Barding.IRON);
            d.setBardingItem(worn);
            d.invulnerableTime = 0;
            d.actuallyHurtForTest(d.damageSources().generic(), hit);
            t.assertTrue(d.bardingItem().isEmpty() && worn.isEmpty(), "a hit of " + hit + " breaks the barding, never repairs it (wear " + worn.getDamageValue() + ")");
            t.assertTrue(!Float.isNaN(d.getHealth()) && d.getHealth() <= 0, "and its health share kills it, a number not NaN (" + d.getHealth() + ")");
            d.setHealth(full);
        }
        t.succeed();
    }

    /** on a Fledgling the barding (the Mature's durability) wears by Mature/Fledgling a point, so it takes as many hits as
     *  the Fledgling barding did, each at 1 durability per 4 damage absorbed (0.11.0) */
    @GameTest(template = "floor", timeoutTicks = 40)
    public static void aFledglingWearsTheBardingFaster(GameTestHelper t) {
        ServerPlayer p = LifeTests.player(t);
        for (int stage : new int[]{2, 3}) {
            DrekkiEntity d = CombatTests.out(t, p, stage, Diet.RAW, Life.Stance.PASSIVE);
            int hits = 0, worn = 0, runs = 40;  /* 5% tolerance: 40 pieces keep the spread of the random wear at under 2% */
            for (int r = 0; r < runs; r++) {
                d.setBardingItem(barding(Barding.IRON));
                while (!d.bardingItem().isEmpty() && hits < 100_000) { d.setHealth(d.getMaxHealth()); d.hurt(d.damageSources().generic(), 1); d.invulnerableTime = 0; hits++; }
                worn++;
            }
            /* a one-point hit on iron puts 0.7 into the barding at 1 per 4 (Barding.wear), rounded at random: 5.7 hits per durability */
            double perBarding = (double) hits / worn, expected = (stage == 2 ? Barding.IRON.fledglingDurability : Barding.IRON.matureDurability) * 4 / Barding.IRON.absorbs;
            t.assertTrue(Math.abs(perBarding - expected) < expected * 0.05, "stage " + stage + ": " + perBarding + " one-point hits a barding, expected about " + expected);
            d.discard();
        }
        t.succeed();
    }

    /** a bag keeps what it holds when taken off, as a shulker box does */
    @GameTest(template = "floor", timeoutTicks = 40)
    public static void aBagKeepsItsContents(GameTestHelper t) {
        ServerPlayer p = LifeTests.player(t);
        DrekkiEntity d = CombatTests.out(t, p, 2, Diet.RAW, Life.Stance.PASSIVE);
        d.setAccessory(bag(1));
        t.assertTrue(d.bagStorage().getSlots() == 9, "a satchel holds 9");
        d.bagStorage().insertItem(4, new ItemStack(Items.APPLE, 5), false);
        ItemStack off = d.accessory();
        d.setAccessory(ItemStack.EMPTY);
        t.assertTrue(d.bagStorage() == null, "no bag, no storage");
        t.assertTrue(off.get(net.minecraft.core.component.DataComponents.CONTAINER).nonEmptyStream().anyMatch(s -> s.is(Items.APPLE) && s.getCount() == 5), "the apples are in the bag item");
        d.setAccessory(off);
        t.assertTrue(d.bagStorage().getStackInSlot(4).is(Items.APPLE) && d.bagStorage().getStackInSlot(4).getCount() == 5, "back on, the apples are there");
        t.succeed();
    }

    /** without Sophisticated a bag is a shulker box of its size: no bag and no shulker box goes inside one */
    @GameTest(template = "floor", timeoutTicks = 40)
    public static void noBagsInBags(GameTestHelper t) {
        ServerPlayer p = LifeTests.player(t);
        DrekkiEntity d = CombatTests.out(t, p, 2, Diet.RAW, Life.Stance.PASSIVE);
        d.setAccessory(bag(1));
        var h = d.bagStorage();
        t.assertTrue(!h.insertItem(0, bag(1), true).isEmpty() && !h.insertItem(0, new ItemStack(Items.SHULKER_BOX), true).isEmpty()
            && h.insertItem(0, new ItemStack(Items.APPLE), true).isEmpty(), "a satchel takes apples, not a satchel or a shulker box");
        t.succeed();
    }

    /** a plain bag placed in the world (sneak + right-click), opened as a shulker box, broken back into the same bag */
    @GameTest(template = "floor", timeoutTicks = 60)
    public static void aBagPlacesAndBreaksLikeAShulkerBox(GameTestHelper t) {
        ServerPlayer p = LifeTests.player(t);
        ItemStack sb = bag(2);
        Dyeing.set(sb, DyeColor.RED.getTextureDiffuseColor() & 0xFFFFFF, -1);
        sb.set(net.minecraft.core.component.DataComponents.CONTAINER, net.minecraft.world.item.component.ItemContainerContents.fromItems(List.of(new ItemStack(Items.APPLE, 7))));
        p.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, sb);
        p.setShiftKeyDown(true);
        var ground = t.absolutePos(LifeTests.H.offset(-3, -1, 0));
        t.getLevel().setBlockAndUpdate(ground, net.minecraft.world.level.block.Blocks.STONE.defaultBlockState());  /* something to place it on */
        var hit = new net.minecraft.world.phys.BlockHitResult(ground.getCenter().add(0, 0.5, 0), net.minecraft.core.Direction.UP, ground, false);
        var result = sb.useOn(new net.minecraft.world.item.context.UseOnContext(p, net.minecraft.world.InteractionHand.MAIN_HAND, hit));
        var at = ground.above();
        t.assertTrue(result.consumesAction() && t.getLevel().getBlockEntity(at) instanceof dev.frosthaven.ranchercompanion.block.BagBlockEntity, "sneak + right-click placed it: " + result);
        var be = (dev.frosthaven.ranchercompanion.block.BagBlockEntity) t.getLevel().getBlockEntity(at);
        t.assertTrue(be.getBlockState().getValue(dev.frosthaven.ranchercompanion.block.BagBlock.KIND) == 2 && be.storage().getStackInSlot(0).is(Items.APPLE),
            "the placed saddlebag holds its apples");
        be.storage().insertItem(1, new ItemStack(Items.BREAD), false);
        t.getLevel().destroyBlock(at, true);
        var drops = t.getLevel().getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class, new net.minecraft.world.phys.AABB(at).inflate(2));
        t.assertTrue(drops.size() == 1 && drops.get(0).getItem().is(DrekkiItems.BAGS.get(1).get()) && Dyeing.main(drops.get(0).getItem()) >= 0
            && drops.get(0).getItem().get(net.minecraft.core.component.DataComponents.CONTAINER).nonEmptyStream().anyMatch(s -> s.is(Items.BREAD)),
            "broken, it drops itself with its dye, apples and bread: " + drops);
        t.succeed();
    }

    /** dyes left of the item color the main part, right of it the trim; re-dyeing blends; a tier up keeps it all */
    @GameTest(template = "floor", timeoutTicks = 40)
    public static void dyeColumnsAndTierUps(GameTestHelper t) {
        var level = t.getLevel();
        ItemStack red = new ItemStack(Items.RED_DYE), blue = new ItemStack(Items.BLUE_DYE);
        int r = DyeColor.RED.getTextureDiffuseColor() & 0xFFFFFF, b = DyeColor.BLUE.getTextureDiffuseColor() & 0xFFFFFF;
        ItemStack barding = barding(Barding.IRON);
        ItemStack out = craft(t, CraftingInput.of(3, 1, List.of(red, barding, blue)));
        t.assertTrue(Dyeing.main(out) == r && Dyeing.trim(out) == b, "red left is the main, blue right the trim: " + Integer.toHexString(Dyeing.main(out)) + " " + Integer.toHexString(Dyeing.trim(out)));
        ItemStack again = craft(t, CraftingInput.of(2, 1, List.of(blue, out)));
        t.assertTrue(Dyeing.main(again) != r && Dyeing.main(again) != b && Dyeing.trim(again) == b, "blue over red blends the main, the trim stays");
        ItemStack column = craft(t, CraftingInput.of(1, 2, List.of(red, barding)));
        t.assertTrue(Dyeing.main(column) == r && Dyeing.trim(column) == r, "in its column a dye colors both");
        /* a saddlebag with apples and a dye, ringed by iron: the iron saddlebag keeps both */
        ItemStack sb = bag(2);
        Dyeing.set(sb, r, -1);
        sb.set(net.minecraft.core.component.DataComponents.CONTAINER, net.minecraft.world.item.component.ItemContainerContents.fromItems(List.of(new ItemStack(Items.APPLE, 3))));
        ItemStack iron = new ItemStack(Items.IRON_INGOT);
        ItemStack up = craft(t, CraftingInput.of(3, 3, List.of(iron, iron, iron, iron, sb, iron, iron, iron, iron)));
        t.assertTrue(up.is(DrekkiItems.BAGS.get(2).get()) && Dyeing.main(up) == r
            && up.get(net.minecraft.core.component.DataComponents.CONTAINER).nonEmptyStream().anyMatch(s -> s.is(Items.APPLE)), "the iron saddlebag kept its dye and apples");
        t.succeed();
    }

    /** two wheat side by side make 3 Straw Bedding, with or without Farmer's Delight (its straw is the other recipe) */
    @GameTest(template = "floor", timeoutTicks = 20)
    public static void twoWheatMakeStrawBedding(GameTestHelper t) {
        ItemStack w = new ItemStack(Items.WHEAT);
        ItemStack out = craft(t, CraftingInput.of(2, 1, List.of(w, w)));
        t.assertTrue(out.is(dev.frosthaven.ranchercompanion.block.DrekkiBlocks.STRAW_BEDDING.get().asItem()) && out.getCount() == 3, "two wheat made " + out);
        t.succeed();
    }

    /** dirt and a feather make 16 Drekki Footprints (Shane, 2026-11-27) */
    @GameTest(template = "floor", timeoutTicks = 20)
    public static void dirtAndAFeatherMakeSixteenFootprints(GameTestHelper t) {
        ItemStack out = craft(t, CraftingInput.of(2, 1, List.of(new ItemStack(Items.DIRT), new ItemStack(Items.FEATHER))));
        t.assertTrue(out.is(dev.frosthaven.ranchercompanion.block.DrekkiBlocks.FOOTPRINT.get().asItem()) && out.getCount() == 16, "dirt and a feather made " + out);
        t.succeed();
    }

    static ItemStack craft(GameTestHelper t, CraftingInput in) {
        var level = t.getLevel();
        var hit = level.getRecipeManager().getRecipeFor(RecipeType.CRAFTING, in, level);
        t.assertTrue(hit.isPresent(), "a recipe matches");
        return hit.get().value().assemble(in, level.registryAccess());
    }

    /** a water cauldron washes both dyes off barding and bags with the one named action the Haven pack's bleach runs */
    @GameTest(template = "floor", timeoutTicks = 20)
    public static void aCauldronWashesBothDyesOff(GameTestHelper t) {
        ServerPlayer p = LifeTests.player(t);
        net.minecraft.core.BlockPos c = t.absolutePos(new net.minecraft.core.BlockPos(1, 2, 1));
        for (ItemStack s : List.of(barding(Barding.IRON), bag(1))) {
            t.getLevel().setBlock(c, net.minecraft.world.level.block.Blocks.WATER_CAULDRON.defaultBlockState()
                .setValue(net.minecraft.world.level.block.LayeredCauldronBlock.LEVEL, 3), 3);
            Dyeing.set(s, 0xff0000, 0x0000ff);
            var action = net.minecraft.core.cauldron.CauldronInteraction.WATER.map().get(s.getItem());
            t.assertTrue(action instanceof dev.frosthaven.ranchercompanion.item.LeatherWash, s.getItem() + " uses the named wash: " + action);
            action.interact(t.getLevel().getBlockState(c), t.getLevel(), c, p, net.minecraft.world.InteractionHand.MAIN_HAND, s);
            t.assertTrue(Dyeing.main(s) < 0 && Dyeing.trim(s) < 0, s.getItem() + " is undyed");
            t.assertTrue(t.getLevel().getBlockState(c).getValue(net.minecraft.world.level.block.LayeredCauldronBlock.LEVEL) == 2, "one level of water used");
        }
        t.succeed();
    }
}
