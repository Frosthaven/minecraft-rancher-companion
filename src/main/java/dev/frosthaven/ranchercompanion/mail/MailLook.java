package dev.frosthaven.ranchercompanion.mail;

import dev.frosthaven.ranchercompanion.item.DrekkiBag;
import dev.frosthaven.ranchercompanion.item.Dyeing;
import dev.frosthaven.ranchercompanion.look.Gear;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.item.ItemStack;

/**
 * A courier's look and record as a letter keeps it (spec, Mail: the receiver sees the sender's drekki as it is; "Delivered
 * by" opens its details): only what a model and the read-only details popup need, never an item's contents (a bag's
 * items stay on the drekki). The keys are DrekkiEntity's own save keys, so a client's display copy loads them as a drekki
 * does (a drawn bag by "Bag", the shown hat in "Hat"); the details read Ranks, RareBlood, Traits and Horizons (the
 * Potion of Horizons' slot, marked as on a drekki's own details).
 */
public final class MailLook {
    private MailLook() {}

    /** the job hat a courier with a bare head shows (Gear.HATS) */
    public static final int NEWS = Gear.NEWS_CAP;

    private static final String[] COPY = {"Stage", "Line", "Diet", "Astral", "Astral2", "Horn", "Barding", "Dye", "Dye2", "Birth", "CustomName"};

    public static CompoundTag of(MinecraftServer s, CompoundTag save) {
        CompoundTag t = new CompoundTag();
        for (String k : COPY) if (save.contains(k)) t.put(k, save.get(k).copy());
        int hat = save.getInt("Hat");
        t.putInt("Hat", hat != 0 ? hat : NEWS);  /* a courier's bare head wears its job hat */
        ItemStack bag = save.contains("Accessory") ? ItemStack.parseOptional(s.registryAccess(), save.getCompound("Accessory")) : ItemStack.EMPTY;
        t.putInt("Bag", DrekkiBag.kindOf(bag));
        t.putInt("BagDye", Dyeing.main(bag));
        t.putInt("BagDye2", Dyeing.trim(bag));
        if (save.contains("Saddle")) t.put("Saddle", new ItemStack(net.minecraft.world.item.Items.SADDLE).save(s.registryAccess()));
        CompoundTag life = save.getCompound("Life");
        if (life.contains("ranks")) t.putIntArray("Ranks", life.getIntArray("ranks"));
        if (life.getBoolean("rareBlood")) t.putBoolean("RareBlood", true);
        t.put("Traits", life.getList("traits", net.minecraft.nbt.Tag.TAG_STRING).copy());
        if (life.getBoolean("horizons")) t.putBoolean("Horizons", true);
        t.putString("Name", net.minecraft.network.chat.Component.Serializer.toJson(dev.frosthaven.ranchercompanion.ranch.Ranch.label(save), s.registryAccess()));
        return t;
    }

    /** the look a run puppet needs, for every player near: no ranks, rare blood, traits or Horizons (only the recipient's details
     *  popup reads those, from the letter) */
    public static CompoundTag forRun(CompoundTag look) {
        CompoundTag t = look.copy();
        t.remove("Ranks"); t.remove("RareBlood"); t.remove("Traits"); t.remove("Horizons");
        return t;
    }

    /** the name as players read it ("Delivered by <name>") */
    public static net.minecraft.network.chat.Component name(CompoundTag look, net.minecraft.core.HolderLookup.Provider reg) {
        if (!look.contains("Name")) return net.minecraft.network.chat.Component.empty();
        var c = net.minecraft.network.chat.Component.Serializer.fromJson(look.getString("Name"), reg);
        return c == null ? net.minecraft.network.chat.Component.empty() : c;
    }

    /** it had the Potion of Horizons: the details mark its last trait slot */
    public static boolean horizons(CompoundTag look) { return look.getBoolean("Horizons"); }

    /** the traits it held, for the details popup */
    public static java.util.List<String> traits(CompoundTag look) {
        java.util.List<String> out = new java.util.ArrayList<>();
        ListTag l = look.getList("Traits", net.minecraft.nbt.Tag.TAG_STRING);
        for (int i = 0; i < l.size(); i++) out.add(l.getString(i));
        return out;
    }
}
