package dev.frosthaven.ranchercompanion.mail;

import java.util.UUID;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.NonNullList;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.item.ItemStack;

/**
 * One mail (spec, Mail): a letter and its item stacks (MailRules: 3 before 0.13.1, 6 from a player, up to 27 from a lore
 * sender; a letter keeps its own number of slots, saved as "Slots"), kept once in the server's saved data (MailData). The
 * sender's Sent view and the recipient's Inbox both show this one record, so its items exist once. Where it shows:
 * in flight (sent, not arrived: the sender's Sent only), delivered (the recipient's Inbox and the sender's Sent), or
 * returned (recalled or expired: the sender's Inbox, marked Returned). Lore mail has no sender player: {@link #lore} names
 * its sender ("benefactor") and {@link #loreLetter} the letter, whose text is in lang.
 */
public final class Letter {
    public final UUID id;
    /** the sending player, or null for lore mail */
    public UUID from;
    public String fromName = "";
    public UUID to;
    public String toName = "";
    public String text = "";
    /** lore mail: its sender's id and the letter's id (text "mail.rancher_companion.lore.<lore>.<loreLetter>"); "" for player mail */
    public String lore = "", loreLetter = "";
    /** a lore sender's ordinary letter (the Benefactor's repopulation thanks, 0.11.6): signed by {@link #lore}, text from
     *  lang, but not a quest letter: not in Quest, no Archive, deleted once its items are taken as player mail is */
    public boolean ordinary;
    public final NonNullList<ItemStack> items;
    /** server game time it left and arrives (MailRules.deliveryTicks after leaving) */
    public long sentTick, arriveTick;
    /** wall-clock time it was sent: unopened 7 days later, it goes back */
    public long sentWall;
    public boolean delivered, opened, archived, returned;
    /** gone from the Inbox (deleted, or a returned one deleted by its sender) and from the sender's Sent */
    public boolean inboxGone, sentGone;
    /** the courier that carried it, as it was when it left: its save (look and life, no items) and its name; empty for lore */
    public CompoundTag courier = new CompoundTag();
    /** the courier on this trip (its roster id), brought back when it ends; null: it stayed home (already away), or lore */
    public UUID trip;

    /** a letter with this many attachment slots (MailRules.slots) */
    public Letter(UUID id, int slots) { this.id = id; this.items = NonNullList.withSize(MailRules.slots(slots), ItemStack.EMPTY); }

    /** a quest letter (Quest view, archived, never deleted) */
    public boolean isLore() { return !lore.isEmpty() && !ordinary; }
    /** signed by a lore sender, quest letter or ordinary: its sender and text come from lang */
    public boolean signed() { return !lore.isEmpty(); }
    public boolean inFlight() { return !delivered && !returned; }
    public boolean hasItems() { for (ItemStack s : items) if (!s.isEmpty()) return true; return false; }

    /** whose Inbox shows it: the recipient once delivered, the sender once returned; null while in flight or deleted there */
    public UUID box() {
        if (inboxGone) return null;
        if (returned) return from;
        return delivered ? to : null;
    }

    /** the sender's Sent view shows it: player mail, not returned, not deleted there */
    public boolean inSent() { return from != null && !returned && !sentGone; }

    /** nothing shows it any more: it can be forgotten */
    public boolean gone() { return inboxGone && (from == null || returned || sentGone); }

    CompoundTag save(HolderLookup.Provider reg) {
        CompoundTag t = new CompoundTag();
        t.putUUID("Id", id);
        if (from != null) t.putUUID("From", from);
        t.putString("FromName", fromName);
        if (to != null) t.putUUID("To", to);
        t.putString("ToName", toName);
        t.putString("Text", text);
        if (signed()) { t.putString("Lore", lore); t.putString("LoreLetter", loreLetter); if (ordinary) t.putBoolean("Ordinary", true); }
        ListTag items = new ListTag();
        for (int i = 0; i < this.items.size(); i++) {
            if (this.items.get(i).isEmpty()) continue;
            CompoundTag s = (CompoundTag) this.items.get(i).save(reg);
            s.putByte("Slot", (byte) i);
            items.add(s);
        }
        t.put("Items", items);
        if (this.items.size() != MailRules.ATTACH) t.putInt("Slots", this.items.size());  /* absent: the three of a letter before 0.13.1 */
        t.putLong("SentTick", sentTick); t.putLong("ArriveTick", arriveTick); t.putLong("SentWall", sentWall);
        t.putBoolean("Delivered", delivered); t.putBoolean("Opened", opened); t.putBoolean("Archived", archived); t.putBoolean("Returned", returned);
        t.putBoolean("InboxGone", inboxGone); t.putBoolean("SentGone", sentGone);
        if (!courier.isEmpty()) t.put("Courier", courier);
        if (trip != null) t.putUUID("Trip", trip);
        return t;
    }

    static Letter load(CompoundTag t, HolderLookup.Provider reg) {
        ListTag stacks = t.getList("Items", Tag.TAG_COMPOUND);
        int slots = t.contains("Slots") ? t.getInt("Slots") : MailRules.ATTACH;
        for (Tag it : stacks) slots = Math.max(slots, ((CompoundTag) it).getByte("Slot") + 1);  /* no stack is ever left out */
        Letter l = new Letter(t.getUUID("Id"), slots);
        l.from = t.hasUUID("From") ? t.getUUID("From") : null;
        l.fromName = t.getString("FromName");
        l.to = t.hasUUID("To") ? t.getUUID("To") : null;
        l.toName = t.getString("ToName");
        l.text = t.getString("Text");
        l.lore = t.getString("Lore");
        l.loreLetter = t.getString("LoreLetter");
        l.ordinary = t.getBoolean("Ordinary");
        for (Tag it : stacks) {
            CompoundTag s = (CompoundTag) it;
            int slot = s.getByte("Slot");
            if (slot >= 0 && slot < l.items.size()) l.items.set(slot, ItemStack.parseOptional(reg, s));
        }
        l.sentTick = t.getLong("SentTick"); l.arriveTick = t.getLong("ArriveTick"); l.sentWall = t.getLong("SentWall");
        l.delivered = t.getBoolean("Delivered"); l.opened = t.getBoolean("Opened"); l.archived = t.getBoolean("Archived"); l.returned = t.getBoolean("Returned");
        l.inboxGone = t.getBoolean("InboxGone"); l.sentGone = t.getBoolean("SentGone");
        l.courier = t.getCompound("Courier");
        l.trip = t.hasUUID("Trip") ? t.getUUID("Trip") : null;
        return l;
    }
}
