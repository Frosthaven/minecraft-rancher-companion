package dev.frosthaven.ranchercompanion.compat.minecolonies.stable;

import dev.frosthaven.ranchercompanion.entity.DrekkiEntity;
import dev.frosthaven.ranchercompanion.item.Barding;
import dev.frosthaven.ranchercompanion.item.BardingItem;
import dev.frosthaven.ranchercompanion.item.DrekkiBag;
import dev.frosthaven.ranchercompanion.item.DrekkiItems;
import dev.frosthaven.ranchercompanion.look.Gear;
import dev.frosthaven.ranchercompanion.ranch.ColonyRules;
import dev.frosthaven.ranchercompanion.ranch.Ranch;
import dev.frosthaven.ranchercompanion.ranch.Roster;
import java.util.List;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

/**
 * The rancher's gear chores (spec, Part 3): the stable's employed drekki get the gear the colony gives its own guards
 * and couriers, and at every level worn barding is repaired with its tier's own material (Shane, 2026-12-07: from level 1;
 * level 3 before 0.10.1).
 *
 * <p>Equip: only a drekki at a colony job based at this stable, only an EMPTY slot (gear a player put on is never taken
 * off or replaced). Guards get barding by the stable's level, as colony guards get armor by their tower's (MineColonies'
 * GuardConstants: leather at 1, gold and chain at 2 and 3, iron at 3 and 4, diamond at 4 and 5): level 1 leather, 2
 * stone, 3 iron, 4 diamond, 5 netherite (Shane, 2026-12-07; gold left the ladder, still made and requested by hand; the
 * colony's Blacksmith makes netherite barding from level 4, a template kept and given back). Couriers get a bag: a satchel at stage 2;
 * from stage 3 a saddlebag, iron from level 3, gold at 4, diamond at 5.
 *
 * <p>Repair: barding with a quarter or more of its durability gone; each piece of the tier's repair material (the
 * barding's own isValidRepairItem, as an anvil takes) gives back a quarter of its durability, as an anvil does.
 */
final class RancherGear {
    private RancherGear() {}

    static Barding bardingFor(int level) {
        return switch (Math.max(1, Math.min(5, level))) { case 1 -> Barding.LEATHER; case 2 -> Barding.STONE; case 3 -> Barding.IRON; case 4 -> Barding.DIAMOND; default -> Barding.NETHERITE; };
    }

    /** the Gear.BAGS index for a courier of this stage at this stable level (0: none fits) */
    static int bagFor(int level, int stage) {
        if (stage < 2) return 0;
        if (stage == 2) return 1;
        return level >= 5 ? 5 : level >= 4 ? 4 : level >= 3 ? 3 : 2;
    }

    /** the item this employed drekki should be given now, or null (its slot is filled, or it has no colony job) */
    static Item wanted(DrekkiEntity d, Roster.Entry e, int level) {
        if (e == null || e.where != Roster.Where.WORK || d.ghost()) return null;
        if (e.role == ColonyRules.GUARD && d.stage() >= 2 && d.bardingItem().isEmpty()) return DrekkiItems.BARDING.get(bardingFor(level)).get();
        if (e.role == ColonyRules.COURIER && d.accessory().isEmpty()) {
            int k = bagFor(level, d.stage());
            if (k > 0 && Gear.BAG_STAGE[k] <= d.stage()) return DrekkiItems.BAGS.get(k - 1).get();
        }
        return null;
    }

    /** puts it on, only into the empty slot it fits; false when the slot was filled meanwhile (by a player) */
    static boolean put(DrekkiEntity d, ItemStack s) {
        if (s.getItem() instanceof BardingItem) {
            if (!d.bardingItem().isEmpty() || d.stage() < 2) return false;
            d.setBardingItem(s.copyWithCount(1));
        } else if (DrekkiBag.kindOf(s) > 0) {
            if (!d.accessory().isEmpty() || Gear.BAG_STAGE[DrekkiBag.kindOf(s)] > d.stage()) return false;
            d.setAccessory(s.copyWithCount(1));
        } else return false;
        d.playSound(net.minecraft.sounds.SoundEvents.ARMOR_EQUIP_LEATHER.value(), 0.8f, 1f);
        Ranch.touch(d);
        return true;
    }

    /** barding or a bag the rancher hands out */
    static boolean gear(ItemStack s) { return s.getItem() instanceof BardingItem || DrekkiBag.kindOf(s) > 0; }

    // ---- repair ----

    static boolean worn(ItemStack b) { return b.getItem() instanceof BardingItem && b.isDamageableItem() && b.getMaxDamage() > 0 && b.getDamageValue() * 4 >= b.getMaxDamage(); }

    static boolean repairs(ItemStack barding, ItemStack material) { return barding.getItem() instanceof BardingItem bi && !material.isEmpty() && bi.isValidRepairItem(barding, material); }

    /** any barding tier's repair material (kept in the hut) */
    static boolean repairMaterial(ItemStack s) {
        for (var b : DrekkiItems.BARDING.values()) if (repairs(new ItemStack(b.get()), s)) return true;
        return false;
    }

    /** each tier's repair items, found once per tier (the scan walks the whole item registry: Phase 3 review, finding 8) */
    private static final java.util.Map<Barding, List<Item>> MATERIALS = new java.util.concurrent.ConcurrentHashMap<>();

    /** every item that repairs this barding (planks and stone materials are tags: any of them) */
    static List<Item> materials(ItemStack barding) {
        if (!(barding.getItem() instanceof BardingItem bi)) return List.of();
        return MATERIALS.computeIfAbsent(bi.tier, k -> BuiltInRegistries.ITEM.stream().filter(i -> i != net.minecraft.world.item.Items.AIR && repairs(barding, new ItemStack(i))).toList());
    }

    /** tags change on a data reload: the next ask finds the repair items anew */
    static void forgetMaterials() { MATERIALS.clear(); }

    /** pieces of material for a full repair: a quarter of the durability each */
    static int needed(ItemStack b) { int q = Math.max(1, b.getMaxDamage() / 4); return (b.getDamageValue() + q - 1) / q; }

    /** this many pieces' worth of repair */
    static void repair(DrekkiEntity d, int pieces) {
        ItemStack b = d.bardingItem();
        b.setDamageValue(Math.max(0, b.getDamageValue() - pieces * Math.max(1, b.getMaxDamage() / 4)));
        d.syncBarding();
        d.playSound(net.minecraft.sounds.SoundEvents.ANVIL_USE, 0.5f, 1.2f);
        Ranch.touch(d);
    }
}
