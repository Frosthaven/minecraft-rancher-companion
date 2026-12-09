package dev.frosthaven.ranchercompanion.compat.minecolonies.stable;

import com.ldtteam.structurize.blueprints.v1.Blueprint;
import com.minecolonies.api.colony.IColony;
import com.minecolonies.core.colony.buildings.AbstractBuilding;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

/**
 * The Drekki Stable (spec, Part 2): a MineColonies building of 5 levels whose blueprint holds a hatchery and four
 * troughs of ours (tags "hatchery" and "trough"). The building keeps the stable's state beside them: where they stand,
 * the color applied, the drekki checked in there, its egg, each trough's food and the foods each trough last held (the
 * rancher's request filter). After every build or upgrade (StableSite.settle) and every colony tick (StableTick) it
 * brings the hatchery and troughs in line; removal (StableRemoval) sends its drekki to No hatchery.
 */
public class StableBuilding extends AbstractBuilding {
    public StableBuilding(IColony colony, BlockPos pos) {
        super(colony, pos);
        /* what the rancher works with stays in the hut (a courier's pickup took delivered food back to the warehouse:
           Part 2 review, finding 4): drekki food, the gear it puts on, barding repair materials */
        keepX.put(s -> dev.frosthaven.ranchercompanion.FoodDiets.of(s) != null, new net.minecraft.util.Tuple<>(256, false));
        keepX.put(RancherGear::gear, new net.minecraft.util.Tuple<>(8, false));
        keepX.put(RancherGear::repairMaterial, new net.minecraft.util.Tuple<>(16, false));
    }

    /** where its hatchery and troughs stand (null and empty before the first build) */
    @Nullable BlockPos hatchery;
    final List<BlockPos> troughs = new ArrayList<>();
    /** the color last applied (StableColor index), -1 for none yet */
    int appliedColor = -1;
    /** a color not yet on every block (some not loaded) is tried again from this game time (not saved) */
    long colorRetry;
    /** the real owner the stable's hatchery and troughs were last claimed for (kept when the colony is abandoned) */
    @Nullable UUID claimedFor;
    /** the stable's drekki at colony jobs when last looked (a change sends the Stable tab anew) */
    int hiredSeen = -1;
    /** the tiers the Stable tab last got, and when (StableTick.mirror resends a change, at most once every 2 s) */
    int[] tiersSeen;
    long tiersSentAt;
    /** the state kept with the building: the drekki checked in, the egg, each trough's food */
    final List<UUID> drekki = new ArrayList<>();
    ItemStack egg = ItemStack.EMPTY;
    final Map<BlockPos, ItemStack> food = new HashMap<>();
    /** the foods each trough last held, kept while it is empty (the request filter; spec, Part 2: Food) */
    final Map<BlockPos, List<Item>> lastFoods = new HashMap<>();
    /** drekki whose owner took colony gear off, by the hire time it was taken off at: not equipped again until hired
     *  anew (IssuedGear; Phase 3 review, finding 2) */
    final Map<UUID, Long> gearOptOut = new HashMap<>();

    @Override
    public String getSchematicName() { return StableCompat.SCHEMATIC; }

    @Override
    public int getMaxBuildingLevel() { return 5; }

    @Nullable
    public BlockPos hatchery() { return hatchery; }

    public List<BlockPos> troughs() { return troughs; }

    @Nullable
    public GlobalPos hatcheryAt() { return hatchery == null ? null : GlobalPos.of(getColony().getDimension(), hatchery); }

    @Override
    public void onUpgradeComplete(@Nullable Blueprint blueprint, int newLevel) {
        super.onUpgradeComplete(blueprint, newLevel);
        StableSite.settle(this);
    }

    @Override
    public void onColonyTick(IColony colony) {
        super.onColonyTick(colony);
        StableTick.colonyTick(this);
    }

    /** the colony deleted: our part goes before MineColonies breaks the blocks */
    @Override
    public void deconstruct() {
        StableRemoval.remove(this, "colony_deleted");
        super.deconstruct();
    }

    /** the hut broken, picked up or moved, the colony deleted: no working hatchery is left behind */
    @Override
    public void onDestroyed() {
        StableRemoval.remove(this, "removed");
        super.onDestroyed();
    }

    @Override
    public CompoundTag serializeNBT(HolderLookup.Provider reg) {
        CompoundTag tag = super.serializeNBT(reg);
        CompoundTag s = new CompoundTag();
        if (hatchery != null) s.put("Hatchery", NbtUtils.writeBlockPos(hatchery));
        ListTag tr = new ListTag();
        for (BlockPos p : troughs) {
            CompoundTag t = new CompoundTag();
            t.put("Pos", NbtUtils.writeBlockPos(p));
            ItemStack f = food.getOrDefault(p, ItemStack.EMPTY);
            if (!f.isEmpty()) t.put("Food", f.save(reg));
            ListTag last = new ListTag();
            for (Item i : lastFoods.getOrDefault(p, List.of())) last.add(net.minecraft.nbt.StringTag.valueOf(net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(i).toString()));
            t.put("Last", last);
            tr.add(t);
        }
        s.put("Troughs", tr);
        s.putInt("Color", appliedColor);
        if (claimedFor != null) s.putUUID("ClaimedFor", claimedFor);
        ListTag ids = new ListTag();
        for (UUID id : drekki) ids.add(NbtUtils.createUUID(id));
        s.put("Drekki", ids);
        if (!egg.isEmpty()) s.put("Egg", egg.save(reg));
        ListTag opt = new ListTag();
        for (var en : gearOptOut.entrySet()) { CompoundTag o = new CompoundTag(); o.putUUID("Id", en.getKey()); o.putLong("HiredAt", en.getValue()); opt.add(o); }
        s.put("GearOptOut", opt);
        tag.put("DrekkiStable", s);
        return tag;
    }

    @Override
    public void deserializeNBT(HolderLookup.Provider reg, CompoundTag tag) {
        /* the pack was renamed in 0.11.3: the saved name is moved over before MineColonies reads it (setStructurePack here, during
           load, reaches for the hut's block entity, which is not there yet: 0.11.3 dropped a stable that way, haven.397) */
        if (StableCompat.OLD_PACK.equals(tag.getString("pack"))) tag.putString("pack", StableCompat.PACK);
        super.deserializeNBT(reg, tag);
        CompoundTag s = tag.getCompound("DrekkiStable");
        hatchery = NbtUtils.readBlockPos(s, "Hatchery").orElse(null);
        troughs.clear(); food.clear(); lastFoods.clear(); drekki.clear();
        for (Tag t : s.getList("Troughs", Tag.TAG_COMPOUND)) {
            CompoundTag c = (CompoundTag) t;
            BlockPos p = NbtUtils.readBlockPos(c, "Pos").orElse(null);
            if (p == null) continue;
            troughs.add(p);
            if (c.contains("Food")) food.put(p, ItemStack.parseOptional(reg, c.getCompound("Food")));
            List<Item> last = new ArrayList<>();
            for (Tag i : c.getList("Last", Tag.TAG_STRING))
                net.minecraft.core.registries.BuiltInRegistries.ITEM.getOptional(net.minecraft.resources.ResourceLocation.tryParse(i.getAsString())).ifPresent(last::add);
            lastFoods.put(p, last);
        }
        appliedColor = s.contains("Color") ? s.getInt("Color") : -1;
        claimedFor = s.hasUUID("ClaimedFor") ? s.getUUID("ClaimedFor") : null;
        for (Tag t : s.getList("Drekki", Tag.TAG_INT_ARRAY)) drekki.add(NbtUtils.loadUUID(t));
        egg = s.contains("Egg") ? ItemStack.parseOptional(reg, s.getCompound("Egg")) : ItemStack.EMPTY;
        gearOptOut.clear();
        for (Tag t : s.getList("GearOptOut", Tag.TAG_COMPOUND)) { CompoundTag o = (CompoundTag) t; if (o.hasUUID("Id")) gearOptOut.put(o.getUUID("Id"), o.getLong("HiredAt")); }
    }
}
