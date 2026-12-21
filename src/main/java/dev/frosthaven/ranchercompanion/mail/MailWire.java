package dev.frosthaven.ranchercompanion.mail;

import io.netty.buffer.Unpooled;
import java.util.ArrayList;
import java.util.List;
import java.util.function.BiConsumer;
import net.minecraft.core.Holder;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentSerialization;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.item.armortrim.ArmorTrim;
import dev.frosthaven.ranchercompanion.net.MailList.Icon;

/**
 * The mail packets' size limits (0.13.2). A frame on the wire holds at most 2 MiB after compression (NeoForge splits a
 * bigger packet in 8 MiB parts when the connection compresses, in 2 MiB parts when it does not), and 0.13.1 sent every
 * letter's whole stacks in one list: 5 letters of six 100-page books disconnected their recipient. Now every mail packet
 * has a hard maximum, computed here from its fields and checked by MailSizeTests:
 * <ul>
 * <li>the list (net/MailList): ICONS light icons per letter, no text, no courier: at most {@link #LIST_MAX} bytes;</li>
 * <li>an older game's list (net/MailSync, MailSyncs.legacy): plain stacks, LEGACY_PER_VIEW a view, its text cut to
 *     LEGACY_TEXT: at most {@link #LEGACY_MAX} bytes;</li>
 * <li>one opened letter (net/MailLetter): its whole stacks in parts of at most PART_BUDGET bytes of stacks, so at most
 *     {@link #LETTER_HEAD_MAX} + PART_BUDGET bytes a part; a stack bigger than PART_BUDGET goes alone when it deflates to
 *     ALONE_DEFLATED_MAX or less, else as its icon (no stack a player can hold is that big).</li>
 * </ul>
 * The list, the old list and a part are under 1 MiB, so under the 2 MiB frame even without compression; a stack alone is
 * held by its compressed size (without compression NeoForge splits a packet in 2 MiB parts).
 */
public final class MailWire {
    private MailWire() {}

    /** names (from, to, the list owner) and lore ids as a packet carries them, in chars */
    public static final int NAME_CHARS = 64, LORE_CHARS = 32;
    /** a letter's text in an opened letter, in chars (a player's is at most 2 x MailRules.TEXT_MAX; a quest report's
     *  component JSON is a few hundred) */
    public static final int LETTER_TEXT = 8192;
    /** an older game's list: the newest this many letters a view, their text cut to this many chars */
    public static final int LEGACY_PER_VIEW = 54, LEGACY_TEXT = 512;
    /** a courier's look and a component (the courier's name, a why) as a packet carries them, encoded bytes */
    public static final int COURIER_MAX = 2048, COMPONENT_MAX = 1024;
    /** an opened letter's stacks, encoded bytes a part */
    public static final int PART_BUDGET = 1_000_000;
    /** a stack bigger than PART_BUDGET goes alone when it encodes to at most this (a NeoForge part, less a header) and
     *  deflates to at most this (the frame's 2 MiB, less a margin) */
    public static final int ALONE_RAW_MAX = 8_388_608 - 65_536, ALONE_DEFLATED_MAX = 1_572_864;

    /** encoded bytes of a UTF string of at most n chars (writeUtf: up to 3 bytes a char, after a VarInt length) */
    static int utf(int chars) { return varInt(3 * chars) + 3 * chars; }

    static int varInt(int v) { return v < (1 << 7) ? 1 : v < (1 << 14) ? 2 : v < (1 << 21) ? 3 : v < (1 << 28) ? 4 : 5; }

    /**
     * One icon stack at most (icon): count VarInt 5, item id VarInt 5, the patch's two counts 1 + 1, then each kept
     * component's type id (VarInt, 3 for up to 2M types) and value: damage 5, max damage 5, dyed color 4 + 1, custom model
     * data 5, potion (present 1 + id 5, color present 1 + 4, no effects 1), trim (material 5, pattern 5, tooltip 1), glint 1.
     */
    public static final int ICON_MAX = 5 + 5 + 1 + 1 + 7 * 3 + 5 + 5 + 5 + 5 + 12 + 11 + 1;
    /** one plain stack at most (an older game's list): count 5, item id 5, an empty patch 2 */
    public static final int PLAIN_MAX = 5 + 5 + 2;
    /** a slot and an icon (net/MailList.Icon): slot VarInt 1 (at most 27) */
    public static final int SLOT_ICON_MAX = 1 + ICON_MAX;
    /** the icons a list row carries: the first stacks of the letter, the rest shows as "+N" */
    public static final int ICONS = 4;

    /** net/MailSync's header (its letters list empty): pos 8, owner, courier state 1, courier name, courier look, speed 5,
     *  three whys, held 5, an empty list 1, the looked-up name (16 chars), its state 5 */
    public static final int HEAD_MAX = 8 + utf(NAME_CHARS) + 1 + COMPONENT_MAX + COURIER_MAX + 5 + 3 * COMPONENT_MAX + 5 + 1 + utf(16) + 5;
    /** one list row: id 16, views 1, from, to, lore, flags 1, seconds left 5, slots 1, stacks 1, the icons (count 1) */
    public static final int ROW_MAX = 16 + 1 + 2 * utf(NAME_CHARS) + utf(LORE_CHARS) + 1 + 5 + 1 + 1 + 1 + ICONS * SLOT_ICON_MAX;
    /** the whole list: the header, the rows' count (VarInt 2) and three views of MailRules.SYNC_PER_VIEW rows */
    public static final int LIST_MAX = HEAD_MAX + 2 + 3 * MailRules.SYNC_PER_VIEW * ROW_MAX;
    /** one letter of an older game's list: id 16, views 1, from, to, text, lore, lore letter, its slots (count 1),
     *  flags 1, seconds left 5, its courier */
    public static final int LEGACY_LETTER_MAX = 16 + 1 + 2 * utf(NAME_CHARS) + utf(LEGACY_TEXT) + 2 * utf(NAME_CHARS) + 1 + MailRules.SYSTEM_ATTACH * PLAIN_MAX + 1 + 5 + COURIER_MAX;
    /** an older game's whole list */
    public static final int LEGACY_MAX = HEAD_MAX + 2 + 3 * LEGACY_PER_VIEW * LEGACY_LETTER_MAX;
    /** an opened letter's part without its stacks: pos 8, id 16, part 2, parts 2, slots 1, text, lore letter, courier,
     *  the stacks' count 1 */
    public static final int LETTER_HEAD_MAX = 8 + 16 + 2 + 2 + 1 + utf(LETTER_TEXT) + utf(NAME_CHARS) + COURIER_MAX + 1;

    /** a stack as a list row draws it: its item and count, and only the components that change the icon (durability bar,
     *  dye, custom model, potion color, trim, glint). Never a book's pages, a container's or bundle's contents, custom data */
    public static ItemStack icon(ItemStack s) {
        if (s.isEmpty()) return ItemStack.EMPTY;
        ItemStack o = new ItemStack(s.getItemHolder(), s.getCount());
        keep(s, o, DataComponents.DAMAGE);
        keep(s, o, DataComponents.MAX_DAMAGE);
        keep(s, o, DataComponents.DYED_COLOR);
        keep(s, o, DataComponents.CUSTOM_MODEL_DATA);
        PotionContents pc = s.get(DataComponents.POTION_CONTENTS);
        if (pc != null) o.set(DataComponents.POTION_CONTENTS, new PotionContents(pc.potion().filter(h -> h.kind() == Holder.Kind.REFERENCE), pc.customColor(), List.of()));
        ArmorTrim tr = s.get(DataComponents.TRIM);
        if (tr != null && tr.material().kind() == Holder.Kind.REFERENCE && tr.pattern().kind() == Holder.Kind.REFERENCE)
            o.set(DataComponents.TRIM, new ArmorTrim(tr.material(), tr.pattern(), false));
        if (s.hasFoil()) o.set(DataComponents.ENCHANTMENT_GLINT_OVERRIDE, true);
        return o;
    }

    private static <T> void keep(ItemStack from, ItemStack to, DataComponentType<T> type) {
        T v = from.get(type);
        if (v != null) to.set(type, v);
    }

    /** the item and count only (an older game's list) */
    public static ItemStack plain(ItemStack s) { return s.isEmpty() ? ItemStack.EMPTY : new ItemStack(s.getItemHolder(), s.getCount()); }

    /** the look keys a model needs, without names, ranks or traits: a courier whose look is too big keeps only these */
    private static final String[] LOOK = {"Stage", "Line", "Diet", "Astral", "Astral2", "Horn", "Barding", "Dye", "Dye2", "Birth", "Hat", "Bag", "BagDye", "BagDye2"};

    /** a courier's look within COURIER_MAX: as it is; too big (a name made by a command), its name plain and cut, then
     *  only the model's keys */
    public static CompoundTag courier(CompoundTag look, RegistryAccess reg) {
        if (look == null) return new CompoundTag();
        if (size((b, t) -> ByteBufCodecs.COMPOUND_TAG.encode(b, t), look, reg) <= COURIER_MAX) return look;
        CompoundTag t = look.copy();
        t.remove("CustomName");
        if (t.contains("Name")) t.putString("Name", Component.Serializer.toJson(Component.literal(MailRules.clip(MailLook.name(look, reg).getString(), 32)), reg));
        if (size((b, x) -> ByteBufCodecs.COMPOUND_TAG.encode(b, x), t, reg) <= COURIER_MAX) return t;
        CompoundTag small = new CompoundTag();
        for (String k : LOOK) if (look.contains(k) && look.get(k) instanceof net.minecraft.nbt.NumericTag n) small.put(k, n.copy());
        return small;
    }

    /** a component within COMPONENT_MAX: as it is, else its plain text cut to NAME_CHARS */
    public static Component component(Component c, RegistryAccess reg) {
        if (c == null) return Component.empty();
        if (size((b, x) -> ComponentSerialization.STREAM_CODEC.encode(b, x), c, reg) <= COMPONENT_MAX) return c;
        return Component.literal(MailRules.clip(c.getString(), NAME_CHARS));
    }

    /** a letter's text within max chars. A report's text (json: a component's JSON, MailViews.body) too long keeps its
     *  meaning as a plain literal's JSON in the server's language, cut until it fits; other text is cut */
    public static String text(String text, boolean json, int max, RegistryAccess reg) {
        if (text == null) return "";
        if (text.length() <= max) return text;
        if (!json) return MailRules.clip(text, max);
        Component c = null;
        try { c = Component.Serializer.fromJson(text, reg); } catch (RuntimeException ignored) {}
        String plain = c != null ? c.getString() : text;
        for (int n = max; n > 0; n /= 2) {
            String j = Component.Serializer.toJson(Component.literal(MailRules.clip(plain, n)), reg);
            if (j.length() <= max) return j;
        }
        return "";
    }

    /** a report's text is a component's JSON (MailViews.body: signed, no lore letter) */
    public static boolean json(Letter l) { return !l.lore.isEmpty() && l.loreLetter.isEmpty(); }

    /** encoded bytes of a value */
    public static <T> int size(BiConsumer<RegistryFriendlyByteBuf, T> enc, T v, RegistryAccess reg) {
        return bytes(enc, v, reg).length;
    }

    /** a value as its encoded bytes */
    public static <T> byte[] bytes(BiConsumer<RegistryFriendlyByteBuf, T> enc, T v, RegistryAccess reg) {
        RegistryFriendlyByteBuf b = new RegistryFriendlyByteBuf(Unpooled.buffer(), reg, net.neoforged.neoforge.network.connection.ConnectionType.NEOFORGE);
        try {
            enc.accept(b, v);
            byte[] out = new byte[b.readableBytes()];
            b.readBytes(out);
            return out;
        } finally { b.release(); }
    }

    /** bytes after the game's own compression (CompressionEncoder: a default Deflater) */
    public static int deflated(byte[] raw) {
        java.util.zip.Deflater d = new java.util.zip.Deflater();
        try {
            d.setInput(raw);
            d.finish();
            byte[] buf = new byte[65536];
            int n = 0;
            while (!d.finished()) n += d.deflate(buf);
            return n;
        } finally { d.end(); }
    }

    /** a player's letter (0.13.3): its attachments together encode to at most this as a letter part writes them, so it
     *  always opens in one part (PART_BUDGET). Six full shulker boxes of ordinary items take tens of kB; six boxes of
     *  100-page books take about 50 MB and are refused at Send (Mail.sendResolved) */
    public static final int PLAYER_LETTER_MAX = PART_BUDGET;

    /** one slot's stack as a letter part writes it: its encoded bytes, and whether it goes whole (else as its icon) */
    public record Measure(int raw, boolean whole) {}

    /** a stack measured: encoded as the packet writes it (MailList.Icon.CODEC); a stack over PART_BUDGET also deflated.
     *  The slot's VarInt is one byte for every slot a letter has, so the measure holds in any slot. Costs a full encode:
     *  LetterSends runs it off the server thread, once a stack */
    public static Measure measure(int slot, ItemStack s, RegistryAccess reg) {
        byte[] raw = bytes(Icon.CODEC::encode, new Icon(slot, s), reg);
        return new Measure(raw.length, raw.length <= PART_BUDGET || raw.length <= ALONE_RAW_MAX && deflated(raw) <= ALONE_DEFLATED_MAX);
    }

    /** true when these stacks, each with its slot as a letter part writes it, encode to at most max bytes together. The
     *  encoding stops at max (a buffer that cannot grow past it), so it costs about max bytes of work at most, whatever
     *  the stacks hold */
    public static boolean fits(List<ItemStack> items, RegistryAccess reg, int max) {
        io.netty.buffer.ByteBuf raw = Unpooled.buffer(Math.min(max, 4096), max);
        RegistryFriendlyByteBuf b = new RegistryFriendlyByteBuf(raw, reg, net.neoforged.neoforge.network.connection.ConnectionType.NEOFORGE);
        try {
            for (int i = 0; i < items.size(); i++) if (!items.get(i).isEmpty()) Icon.CODEC.encode(b, new Icon(i, items.get(i)));
            return true;
        } catch (RuntimeException e) {
            for (Throwable c = e; c != null; c = c.getCause()) if (c instanceof IndexOutOfBoundsException) return false;  /* past max */
            throw e;
        } finally { raw.release(); }
    }

    /**
     * A letter's stacks in parts of at most PART_BUDGET encoded bytes each, in slot order: a stack too big for a part goes
     * alone when it fits ALONE_RAW_MAX and ALONE_DEFLATED_MAX, else as its icon. At least one part (it may be empty).
     * measured: each non-empty slot's Measure (measure).
     */
    public static List<List<Icon>> parts(List<ItemStack> items, java.util.function.IntFunction<Measure> measured) {
        List<List<Icon>> out = new ArrayList<>();
        List<Icon> cur = new ArrayList<>();
        int used = 0;
        for (int i = 0; i < items.size(); i++) {
            ItemStack s = items.get(i);
            if (s.isEmpty()) continue;
            Icon x = new Icon(i, s);
            Measure ms = measured.apply(i);
            int raw = ms.raw();
            if (raw > PART_BUDGET) {
                Icon alone = ms.whole() ? x : new Icon(i, icon(s));
                if (alone.stack() != s) { /* its icon is small: it joins the current part */
                    if (used + SLOT_ICON_MAX > PART_BUDGET) { out.add(cur); cur = new ArrayList<>(); used = 0; }
                    cur.add(alone); used += SLOT_ICON_MAX;
                    continue;
                }
                if (!cur.isEmpty()) { out.add(cur); cur = new ArrayList<>(); used = 0; }
                out.add(List.of(alone));
                continue;
            }
            if (used + raw > PART_BUDGET) { out.add(cur); cur = new ArrayList<>(); used = 0; }
            cur.add(x);
            used += raw;
        }
        if (!cur.isEmpty() || out.isEmpty()) out.add(cur);
        return out;
    }
}
