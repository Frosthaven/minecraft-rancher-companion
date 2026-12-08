package dev.frosthaven.ranchercompanion.test;

import dev.frosthaven.ranchercompanion.RancherCompanion;
import dev.frosthaven.ranchercompanion.block.TombstoneBlockEntity;
import dev.frosthaven.ranchercompanion.entity.DrekkiEntity;
import dev.frosthaven.ranchercompanion.item.Barding;
import dev.frosthaven.ranchercompanion.item.BardingEnchants;
import dev.frosthaven.ranchercompanion.life.Life;
import dev.frosthaven.ranchercompanion.look.Diet;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.monster.Husk;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** Enchantments on barding (spec, Barding: enchantments): what it accepts, and what each one does on a drekki. */
@GameTestHolder(RancherCompanion.ID)
@PrefixGameTestTemplate(false)
public final class BardingEnchantTests {
    private BardingEnchantTests() {}

    private static ItemStack barding(GameTestHelper t, Object... enchants) { return barding(t, Barding.DIAMOND, enchants); }

    /** wood barding adds nothing to a bite (Barding.bite), so the sword enchantments' numbers show alone */
    private static ItemStack barding(GameTestHelper t, Barding tier, Object... enchants) {
        ItemStack b = GearTests.barding(tier);
        var reg = t.getLevel().registryAccess().lookupOrThrow(Registries.ENCHANTMENT);
        for (int i = 0; i < enchants.length; i += 2) {
            @SuppressWarnings("unchecked") ResourceKey<Enchantment> key = (ResourceKey<Enchantment>) enchants[i];
            b.enchant(reg.getOrThrow(key), (int) enchants[i + 1]);
        }
        return b;
    }

    private static DrekkiEntity fledgling(GameTestHelper t, ServerPlayer p, ItemStack worn) {
        DrekkiEntity d = CombatTests.out(t, p, 2, Diet.SEED, Life.Stance.PASSIVE);
        d.setBardingItem(worn);
        return d;
    }

    /** the wear arithmetic at one durability point per point (a Mature: on a Fledgling each point costs more, see
     *  GearTests.aFledglingWearsTheBardingFaster) */
    private static DrekkiEntity mature(GameTestHelper t, ServerPlayer p, ItemStack worn) {
        DrekkiEntity d = CombatTests.out(t, p, 3, Diet.SEED, Life.Stance.PASSIVE);
        d.setBardingItem(worn);
        return d;
    }

    private static Husk husk(GameTestHelper t, int dx, int dz) { return CombatTests.zombie(t, LifeTests.H.offset(dx, 0, dz)); }

    @GameTest(template = "floor")
    public static void bardingTakesAChestplatesAndASwordsEnchantments(GameTestHelper t) {
        var reg = t.getLevel().registryAccess().lookupOrThrow(Registries.ENCHANTMENT);
        ItemStack fledgling = GearTests.barding(Barding.IRON), mature = new ItemStack(dev.frosthaven.ranchercompanion.item.DrekkiItems.BARDING.get(Barding.NETHERITE).get());
        var yes = java.util.List.of(Enchantments.PROTECTION, Enchantments.FIRE_PROTECTION, Enchantments.BLAST_PROTECTION, Enchantments.PROJECTILE_PROTECTION, Enchantments.THORNS,
            Enchantments.UNBREAKING, Enchantments.MENDING, Enchantments.BINDING_CURSE, Enchantments.VANISHING_CURSE, Enchantments.SHARPNESS, Enchantments.SMITE,
            Enchantments.BANE_OF_ARTHROPODS, Enchantments.KNOCKBACK, Enchantments.FIRE_ASPECT, Enchantments.LOOTING, Enchantments.SWEEPING_EDGE);
        for (var key : yes) for (ItemStack s : new ItemStack[]{fledgling, mature})
            t.assertTrue(reg.getOrThrow(key).value().canEnchant(s), key.location() + " goes on " + s.getItem());
        for (var key : java.util.List.of(Enchantments.FEATHER_FALLING, Enchantments.RESPIRATION, Enchantments.POWER, Enchantments.EFFICIENCY, Enchantments.DENSITY))
            t.assertFalse(reg.getOrThrow(key).value().canEnchant(fledgling), key.location() + " does not");
        t.assertTrue(fledgling.isEnchantable() && fledgling.getEnchantmentValue() > 0, "an enchanting table takes it");
        var offered = net.minecraft.world.item.enchantment.EnchantmentHelper.selectEnchantment(t.getLevel().getRandom(), fledgling, 30,
            reg.get(net.minecraft.tags.EnchantmentTags.IN_ENCHANTING_TABLE).orElseThrow().stream());
        t.assertFalse(offered.isEmpty(), "and offers enchantments for it");
        t.succeed();
    }

    /** a hit's health loss and wear, from full health with the barding as it is */
    private static float[] hit(DrekkiEntity d, net.minecraft.world.damagesource.DamageSource src, float amount) {
        d.setHealth(d.getMaxHealth()); d.invulnerableTime = 0;
        int wear = d.bardingItem().isEmpty() ? 0 : d.bardingItem().getDamageValue();
        d.hurt(src, amount);
        return new float[]{d.getMaxHealth() - d.getHealth(), (d.bardingItem().isEmpty() ? 0 : d.bardingItem().getDamageValue()) - wear};
    }

    private static boolean about(float a, double b) { return Math.abs(a - b) < 0.01; }

    /** barding as armor (0.11.0): the protections cut the whole hit before the diamond barding's 80% is split off, with
     *  the game's numbers for one armor piece (4% a level, 8% for the matching one); Protection cuts magic too, which
     *  skips the barding; a specialized one only its own type */
    @GameTest(template = "floor")
    public static void theProtectionsCutTheWholeHit(GameTestHelper t) {
        ServerPlayer p = LifeTests.player(t);
        DrekkiEntity d = mature(t, p, barding(t));
        Husk z = husk(t, -3, 3);
        float[] plain = hit(d, d.damageSources().mobAttack(z), 32);
        t.assertTrue(about(plain[0], 6.4) && (plain[1] == 6 || plain[1] == 7), "plain diamond: 6.4 health and 6.4 wear (6 or 7) of 32, got " + plain[0] + " / " + plain[1]);
        d.setBardingItem(barding(t, Enchantments.PROTECTION, 4));
        float[] prot = hit(d, d.damageSources().mobAttack(z), 32);
        t.assertTrue(about(prot[0], 32 * 0.84 * 0.2) && (prot[1] == 5 || prot[1] == 6), "Protection IV: 16% off the whole hit, 5.376 health, wear 5 or 6, got " + prot[0] + " / " + prot[1]);
        float[] magic = hit(d, d.damageSources().magic(), 10);
        t.assertTrue(about(magic[0], 8.4) && magic[1] == 0, "Protection IV on magic, which skips the barding: 8.4, no wear, got " + magic[0] + " / " + magic[1]);
        d.setBardingItem(barding(t, Enchantments.BLAST_PROTECTION, 4));
        float[] blast = hit(d, d.damageSources().explosion(null, null), 32);
        t.assertTrue(about(blast[0], 32 * 0.68 * 0.2) && (blast[1] == 4 || blast[1] == 5), "Blast Protection IV against a blast: 32% off, got " + blast[0] + " / " + blast[1]);
        float[] bite = hit(d, d.damageSources().mobAttack(z), 32);
        t.assertTrue(about(bite[0], 6.4), "and nothing off a bite: " + bite[0]);
        float[] magicBlast = hit(d, d.damageSources().magic(), 10);
        t.assertTrue(about(magicBlast[0], 10), "nor off magic: " + magicBlast[0]);
        t.succeed();
    }

    @GameTest(template = "floor")
    public static void thornsUnbreakingMendingAndTheGlint(GameTestHelper t) {
        ServerPlayer p = LifeTests.player(t);
        DrekkiEntity d = mature(t, p, barding(t));
        t.assertFalse(d.bardingGlint(), "plain barding has no glint");
        Husk z = husk(t, -3, 3);
        d.setBardingItem(barding(t, Enchantments.THORNS, 3));
        t.assertTrue(d.bardingGlint(), "enchanted barding glints");
        float full = z.getHealth();
        /* 22 hits of 10 on diamond: 8 absorbed each, 2 wear a hit, 44 without Thorns (whose 2 a firing come on top) */
        for (int i = 0; i < 22; i++) { d.setHealth(d.getMaxHealth()); d.invulnerableTime = 0; z.invulnerableTime = 0; d.hurt(d.damageSources().mobAttack(z), 10); }
        t.assertTrue(z.getHealth() < full && d.bardingItem().getDamageValue() > 44, "Thorns III hits back and costs the barding more (husk " + z.getHealth() + ", wear " + d.bardingItem().getDamageValue() + ")");
        d.setBardingItem(barding(t, Enchantments.UNBREAKING, 3));
        for (int i = 0; i < 50; i++) { d.setHealth(d.getMaxHealth()); d.invulnerableTime = 0; d.hurt(d.damageSources().mobAttack(z), 10); }
        t.assertTrue(d.bardingItem().getDamageValue() < 90, "Unbreaking III spares some wear (about 70 on armor's rule): " + d.bardingItem().getDamageValue() + " of 100");
        ItemStack worn = barding(t, Enchantments.MENDING, 1);
        worn.setDamageValue(20);
        d.setBardingItem(worn);
        int before = p.totalExperience;
        p.takeXpDelay = 0;
        ExperienceOrb orb = new ExperienceOrb(t.getLevel(), p.getX(), p.getY(), p.getZ(), 7);
        t.getLevel().addFreshEntity(orb);
        orb.playerTouch(p);
        t.assertTrue(d.bardingItem().getDamageValue() == 6 && p.totalExperience == before, "Mending: 7 experience repairs 14 durability and none is left for the owner (wear " + d.bardingItem().getDamageValue() + ", gained " + (p.totalExperience - before) + ")");
        p.takeXpDelay = 0;
        ExperienceOrb more = new ExperienceOrb(t.getLevel(), p.getX(), p.getY(), p.getZ(), 7);
        t.getLevel().addFreshEntity(more);
        more.playerTouch(p);
        t.assertTrue(d.bardingItem().getDamageValue() == 0 && p.totalExperience == before + 4, "the next orb repairs the last 6 and gives its owner the other 4 points (gained " + (p.totalExperience - before) + ")");
        t.succeed();
    }

    @GameTest(template = "floor")
    public static void aSwordsEnchantmentsWorkOnItsBite(GameTestHelper t) {
        ServerPlayer p = LifeTests.player(t);
        DrekkiEntity d = fledgling(t, p, barding(t, Barding.WOOD));
        Husk plain = husk(t, -3, 3);
        float full = plain.getHealth();
        BardingEnchants.strike(d, plain, d.damageSources().mobAttack(d), 4, true);
        float base = full - plain.getHealth();
        t.assertTrue(!plain.isOnFire(), "a plain bite sets nothing on fire");
        d.setBardingItem(barding(t, Barding.WOOD, Enchantments.SHARPNESS, 5, Enchantments.FIRE_ASPECT, 2, Enchantments.KNOCKBACK, 2, Enchantments.SWEEPING_EDGE, 3));
        Husk hit = husk(t, 3, -3), beside = husk(t, 4, -3), far = husk(t, -3, -3);
        BardingEnchants.strike(d, hit, d.damageSources().mobAttack(d), 4, true);
        float sharp = full - hit.getHealth();
        t.assertTrue(sharp > base + 2.5f, "Sharpness V adds 3 to the bite (" + base + " to " + sharp + ")");
        t.assertTrue(hit.isOnFire() && hit.getDeltaMovement().horizontalDistance() > 0.1, "Fire Aspect lights the target and Knockback throws it");
        t.assertTrue(beside.getHealth() < full && far.getHealth() == full, "Sweeping Edge hurts the mob beside the target, not one across the floor");
        d.setBardingItem(barding(t, Barding.WOOD, Enchantments.SMITE, 5));
        Husk undead = husk(t, -3, 0);
        BardingEnchants.strike(d, undead, d.damageSources().mobAttack(d), 4, true);
        t.assertTrue(full - undead.getHealth() > base + 10, "Smite V adds 12.5 against the undead");
        var spider = t.spawn(EntityType.SPIDER, LifeTests.H.offset(0, 0, -4));
        spider.setNoAi(true);
        float spiderFull = spider.getHealth();
        BardingEnchants.strike(d, spider, d.damageSources().mobAttack(d), 4, true);
        t.assertTrue(spiderFull - spider.getHealth() < 4.5f, "and nothing against a spider");
        t.succeed();
    }

    private static int flesh(GameTestHelper t) {
        int n = 0;
        for (ItemEntity e : t.getLevel().getEntitiesOfClass(ItemEntity.class, new AABB(t.absolutePos(LifeTests.H)).inflate(16)))
            if (e.getItem().is(Items.ROTTEN_FLESH)) { n += e.getItem().getCount(); e.discard(); }
        return n;
    }

    private static final int KILLS = 100;

    @GameTest(template = "floor")
    public static void lootingCountsForItsKills(GameTestHelper t) {
        ServerPlayer p = LifeTests.player(t);
        DrekkiEntity d = fledgling(t, p, barding(t));
        t.assertTrue(d.getMainHandItem().isEmpty(), "it holds nothing");
        /* 100 kills each (2026-11-29: 40 missed the bar once by chance, 77 against 54; a husk drops 0 to 2 flesh, Looting III
           up to 3 more: about 100 against 250 here) */
        for (int i = 0; i < KILLS; i++) BardingEnchants.strike(d, husk(t, -3, 3), d.damageSources().mobAttack(d), 1000, true);
        int plain = flesh(t);
        d.setBardingItem(barding(t, Enchantments.LOOTING, 3));
        for (int i = 0; i < KILLS; i++) BardingEnchants.strike(d, husk(t, -3, 3), d.damageSources().mobAttack(d), 1000, true);
        int looted = flesh(t);
        t.assertTrue(looted > plain * 1.5 && d.getMainHandItem().isEmpty(), KILLS + " kills with Looting III drop far more than " + KILLS + " without (" + looted + " against " + plain + "), and its barding is in no hand after");
        t.succeed();
    }

    @GameTest(template = "floor", timeoutTicks = 60)
    public static void aVanishingBardingIsNotLeftInTheTombstone(GameTestHelper t) {
        ServerPlayer p = LifeTests.player(t);
        DrekkiEntity d = fledgling(t, p, barding(t, Enchantments.VANISHING_CURSE, 1));
        d.setGear(1, d.barding(), d.dye());  /* a hat, so there is a tombstone */
        t.assertTrue(BardingEnchants.vanishes(d.bardingItem()) && !BardingEnchants.vanishes(barding(t)), "the curse is read");
        TombstoneBlockEntity be = TombTests.dieForGood(t, d);
        t.assertTrue(be != null && !be.items().getItem(0).isEmpty() && be.items().getItem(1).isEmpty(), "its hat is in the tombstone, its cursed barding is gone");
        t.succeed();
    }
}
