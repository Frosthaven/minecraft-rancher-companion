package dev.frosthaven.ranchercompanion.mail;

import dev.frosthaven.ranchercompanion.adventure.Guild;
import java.util.List;
import java.util.function.Supplier;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.item.ItemStack;

/**
 * A house courier: a fixed drekki that carries one lore sender's letters, never an entity, never on a roster, owned by
 * nobody (Lucy for the Benefactor, Manj'o for the D.A.G.). Its save is written in a drekki's own keys (DrekkiEntity), so
 * MailLook makes the letter's "Delivered by" look as for any player's courier, and it runs the visit to the mailbox.
 */
public record HouseCourier(String name, int stage, int line, int astral, int astral2, int[] ranks, List<String> traits,
                           Supplier<ItemStack> barding, Supplier<ItemStack> bag, boolean rareBlood, boolean horizons) {

    /** its save, as a drekki's */
    public CompoundTag save(HolderLookup.Provider reg) {
        CompoundTag t = new CompoundTag();
        t.putInt("Stage", stage);
        t.putInt("Line", line);
        t.putInt("Diet", 0);
        t.putInt("Astral", astral);
        t.putInt("Astral2", astral2);
        t.putInt("Horn", 0);
        t.putInt("Hat", 0);
        ItemStack b = barding.get();
        t.putInt("Barding", b.getItem() instanceof dev.frosthaven.ranchercompanion.item.BardingItem bi ? bi.tier.gearIndex() : 0);
        t.putInt("Dye", dev.frosthaven.ranchercompanion.item.Dyeing.main(b));
        t.putInt("Dye2", dev.frosthaven.ranchercompanion.item.Dyeing.trim(b));
        t.put("BardingItem", b.save(reg));
        t.put("Accessory", bag.get().save(reg));
        CompoundTag life = new CompoundTag();
        life.putIntArray("ranks", ranks.clone());
        if (rareBlood) life.putBoolean("rareBlood", true);
        ListTag tl = new ListTag();
        for (String id : traits) tl.add(StringTag.valueOf(id));
        life.put("traits", tl);
        if (horizons) life.putBoolean("horizons", true);
        t.put("Life", life);
        t.putString("CustomName", Component.Serializer.toJson(Component.literal(name), reg));
        return t;
    }

    /** its look on a letter (MailLook) */
    public CompoundTag look(MinecraftServer s) { return MailLook.of(s, save(s.registryAccess())); }

    /** the house courier of a lore sender, or null (a player's letter keeps its own courier) */
    public static HouseCourier of(String lore) {
        if (Mail.BENEFACTOR.equals(lore)) return Lucy.COURIER;
        if (Guild.LORE.equals(lore)) return Guild.COURIER;
        return null;
    }

    /** the courier a letter shows: its own, or its sender's house courier (a lore letter keeps none) */
    public static CompoundTag courierOf(MinecraftServer s, Letter l) {
        HouseCourier c = l.courier.isEmpty() ? of(l.lore) : null;
        return c != null ? c.look(s) : l.courier;
    }
}
