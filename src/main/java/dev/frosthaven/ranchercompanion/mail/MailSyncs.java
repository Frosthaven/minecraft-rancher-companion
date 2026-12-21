package dev.frosthaven.ranchercompanion.mail;

import dev.frosthaven.ranchercompanion.block.MailMenu;
import dev.frosthaven.ranchercompanion.block.MailboxBlockEntity;
import dev.frosthaven.ranchercompanion.net.MailSync;
import dev.frosthaven.ranchercompanion.ranch.GrantEdits;
import dev.frosthaven.ranchercompanion.ranch.Ranch;
import dev.frosthaven.ranchercompanion.ranch.Roster.Entry;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.network.PacketDistributor;

/** The mail window's list (MailSync), built for one viewer: always the viewer's own mail, at whichever mailbox (spec, Mail;
 *  "Every mailbox is everyone's"), with that mailbox's courier. */
public final class MailSyncs {
    private MailSyncs() {}

    /** the To field's answer: nobody by that name, no mailbox yet (the mail waits), their Inbox is full, the list's own
     *  owner, fine */
    public static final int LOOK_NONE = 0, LOOK_UNKNOWN = 1, LOOK_NO_MAILBOX = 2, LOOK_FULL = 3, LOOK_SELF = 4, LOOK_OK = 5;

    /** each viewer's last looked-up name and its answer, sent with every list */
    private static final Map<UUID, Object[]> LOOKS = new java.util.HashMap<>();

    /** every window open on this player's list gets it again, and every window open at one of their mailboxes (its
     *  courier: hired, away, home; any viewer's list) */
    public static void list(MinecraftServer s, UUID owner) {
        if (owner == null) return;
        for (ServerPlayer p : s.getPlayerList().getPlayers())
            if (p.containerMenu instanceof MailMenu m && (owner.equals(m.listOwner)
                || p.level().getBlockEntity(m.pos) instanceof MailboxBlockEntity be && owner.equals(be.owner()))) send(p);
    }

    static void lookup(ServerPlayer p, String name, int state) { LOOKS.put(p.getUUID(), new Object[]{name, state}); send(p); }

    /** the list to one viewer, when their window is open and their game takes it */
    public static void send(ServerPlayer p) {
        MailSync v = build(p);
        if (v != null && Ranch.takes(p, MailSync.TYPE)) PacketDistributor.sendToPlayer(p, v);
        SENT.accept(p, v);
    }

    /** tests: every list built (mock players take no payloads) */
    public static java.util.function.BiConsumer<ServerPlayer, MailSync> SENT = (p, v) -> {};

    /** a view's newest letters, at most SYNC_PER_VIEW: a list of any size still opens */
    private static List<Letter> first(List<Letter> l) { return l.size() <= dev.frosthaven.ranchercompanion.mail.MailRules.SYNC_PER_VIEW ? l : l.subList(0, dev.frosthaven.ranchercompanion.mail.MailRules.SYNC_PER_VIEW); }

    /** the key a hired courier's look carries when this viewer may open its details (the bar's portrait and name) */
    public static final String INSPECT = "Inspect";

    /** the mailbox courier's look for this viewer: whole, marked INSPECT, for a player the hatchery screen lists it to
     *  (Access.anyOn: its owner, a borrower, a player with any group at its home); else only what the bar draws (no ranks,
     *  rare blood or traits) */
    static CompoundTag inspectable(ServerPlayer p, Entry c, CompoundTag look) {
        if (!dev.frosthaven.ranchercompanion.ranch.Access.anyOn(p, c)) return MailLook.forRun(look);
        look.putBoolean(INSPECT, true);
        return look;
    }

    public static MailSync build(ServerPlayer p) {
        if (!(p.containerMenu instanceof MailMenu m) || m.listOwner == null || !(p.level().getBlockEntity(m.pos) instanceof MailboxBlockEntity be)) return null;
        MinecraftServer s = p.server;
        UUID owner = m.listOwner;
        MailData d = MailData.get(s);
        Entry c = MailCourier.hired(be);
        int state = c == null ? MailSync.NONE : MailCourier.away(s, c) ? MailSync.AWAY : MailSync.HOME;
        Component name = c == null ? Component.empty() : Ranch.label(c.save);
        CompoundTag look = c == null ? new CompoundTag() : inspectable(p, c, MailLook.of(s, c.save));
        Component hire = MailCourier.whyNotHire(p, be), dismiss = MailCourier.whyNotDismiss(p, be), send = Mail.whyNotSend(p, be);
        Map<UUID, int[]> views = new LinkedHashMap<>();
        Map<UUID, Letter> byId = new LinkedHashMap<>();
        for (Letter l : first(d.inbox(owner))) { views.computeIfAbsent(l.id, k -> new int[1])[0] |= MailSync.Mail.INBOX; byId.put(l.id, l); }
        for (Letter l : first(d.sent(owner))) { views.computeIfAbsent(l.id, k -> new int[1])[0] |= MailSync.Mail.SENT; byId.put(l.id, l); }
        for (Letter l : first(d.quest(owner))) { views.computeIfAbsent(l.id, k -> new int[1])[0] |= MailSync.Mail.QUEST; byId.put(l.id, l); }
        long now = Mail.now(s);
        List<MailSync.Mail> out = new ArrayList<>();
        for (var en : byId.entrySet()) {
            Letter l = en.getValue();
            int flags = (l.opened ? MailSync.Mail.OPENED : 0) | (l.returned ? MailSync.Mail.RETURNED : 0) | (l.archived ? MailSync.Mail.ARCHIVED : 0)
                | (l.inFlight() ? MailSync.Mail.IN_FLIGHT : 0) | (l.isLore() ? MailSync.Mail.LORE : 0);
            int left = l.inFlight() ? (int) Math.max(0, (l.arriveTick - now + 19) / 20) : 0;
            out.add(new MailSync.Mail(l.id, views.get(l.id)[0], l.fromName, l.toName, l.text, l.lore, l.loreLetter, l.items.stream().map(ItemStack::copy).toList(), flags, left, HouseCourier.courierOf(s, l)));
        }
        Object[] look2 = LOOKS.getOrDefault(p.getUUID(), new Object[]{"", LOOK_NONE});
        return new MailSync(m.pos, GrantEdits.name(s, owner), state, name, look, c == null ? 0 : MailCourier.speed(c),
            hire == null ? Component.empty() : hire, dismiss == null ? Component.empty() : dismiss, send == null ? Component.empty() : send,
            d.held(owner), out, (String) look2[0], (int) look2[1]);
    }
}
