package dev.frosthaven.ranchercompanion.mail;

import dev.frosthaven.ranchercompanion.item.Barding;
import dev.frosthaven.ranchercompanion.item.DrekkiItems;
import dev.frosthaven.ranchercompanion.item.Dyeing;
import dev.frosthaven.ranchercompanion.life.Ranks;
import dev.frosthaven.ranchercompanion.look.Astral;
import dev.frosthaven.ranchercompanion.look.Gear;
import dev.frosthaven.ranchercompanion.look.Lineage;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.ItemStack;

/**
 * The Benefactor's courier (Shane, 2026-12-20): one fixed drekki, never an entity, never on a roster, owned by nobody. A
 * Mature of the Glitch line named Lucy in Diamond Drekki Barding and Diamond Saddlebags, both dyed full black (main and
 * trim: the color one black dye gives), with awake rare blood and its ranks, two eyes (Shane, 2026-12-20): the left Deep,
 * the right Aero (not the line's own End), and six traits, the Deep and Aero capstones among them: she has had the Potion
 * of Horizons. Every Benefactor letter is "Delivered by" her (MailSyncs, also letters saved before she existed: a letter
 * keeps no copy of her) and she runs the visit to the mailbox (Mail.fromBenefactor), as a player's courier does.
 */
public final class Lucy {
    private Lucy() {}

    public static final String NAME = "Lucy";
    public static final int STAGE = 3;
    /** Power B, Speed S, Toughness A, Stamina S: awake rare blood's +5 with its two S on Speed and Stamina, the last point on
     *  Toughness (S there would be a third S) */
    public static final int[] RANKS = {Ranks.B, Ranks.S, Ranks.A, Ranks.S};
    /** Deep, not the Glitch line's own astral: her left eye */
    public static final int ASTRAL = Astral.DEEP;
    /** her right eye (Shane, 2026-12-20: "deep/aero"): a two-eyed drekki's second eye, the game's own Astral2 */
    public static final int ASTRAL2 = Astral.AERO;
    /** her traits in slot order: the bred legendary first; the last is the slot the Potion of Horizons opened */
    public static final java.util.List<String> TRAITS = java.util.List.of("spirit_veil", "point_break", "live_wire", "lava_walker", "wings_of_hope", "open_road");
    /** full black: what one black dye gives an undyed item */
    public static final int BLACK = DyeColor.BLACK.getTextureDiffuseColor() & 0xFFFFFF;

    /** her barding, as a drekki would wear it */
    public static ItemStack barding() {
        ItemStack s = new ItemStack(DrekkiItems.BARDING.get(Barding.DIAMOND).get());
        Dyeing.set(s, BLACK, BLACK);
        return s;
    }

    /** her saddlebags, as a drekki would wear them */
    public static ItemStack bag() {
        ItemStack s = new ItemStack(DrekkiItems.BAGS.get(java.util.Arrays.asList(Gear.BAGS).indexOf("diamond_saddlebag") - 1).get());
        Dyeing.set(s, BLACK, BLACK);
        return s;
    }

    /** her save, in a drekki's own keys (DrekkiEntity), so MailLook makes her letter look as for any courier */
    public static CompoundTag save(HolderLookup.Provider reg) {
        CompoundTag t = new CompoundTag();
        t.putInt("Stage", STAGE);
        t.putInt("Line", Lineage.GLITCH);
        t.putInt("Diet", 0);
        t.putInt("Astral", ASTRAL);
        t.putInt("Astral2", ASTRAL2);
        t.putInt("Horn", 0);
        t.putInt("Hat", 0);
        t.putInt("Barding", Barding.DIAMOND.gearIndex());
        t.putInt("Dye", Dyeing.main(barding()));
        t.putInt("Dye2", Dyeing.trim(barding()));
        t.put("BardingItem", barding().save(reg));
        t.put("Accessory", bag().save(reg));
        CompoundTag life = new CompoundTag();
        life.putIntArray("ranks", RANKS.clone());
        life.putBoolean("rareBlood", true);
        ListTag traits = new ListTag();
        for (String id : TRAITS) traits.add(StringTag.valueOf(id));
        life.put("traits", traits);
        life.putBoolean("horizons", true);
        t.put("Life", life);
        t.putString("CustomName", Component.Serializer.toJson(Component.literal(NAME), reg));
        return t;
    }

    /** her look on a letter (MailLook) */
    public static CompoundTag look(MinecraftServer s) { return MailLook.of(s, save(s.registryAccess())); }

    /** she carries every Benefactor letter */
    public static boolean carries(Letter l) { return Mail.BENEFACTOR.equals(l.lore); }

    /** the courier a letter shows: its own, or hers for a Benefactor letter (which keeps none) */
    public static CompoundTag courierOf(MinecraftServer s, Letter l) { return l.courier.isEmpty() && carries(l) ? look(s) : l.courier; }
}
