package dev.frosthaven.ranchercompanion.mail;

import dev.frosthaven.ranchercompanion.block.MailMenu;
import dev.frosthaven.ranchercompanion.block.MailboxBlockEntity;
import dev.frosthaven.ranchercompanion.net.MailLetter;
import dev.frosthaven.ranchercompanion.net.MailList;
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
import net.neoforged.neoforge.network.PacketDistributor;

/** The mail window's list, built for one viewer: always the viewer's own mail, at whichever mailbox (spec, Mail; "Every
 *  mailbox is everyone's"), with that mailbox's courier. 0.13.2: the light list (MailList) and the letter the window reads
 *  (MailLetter), or the bounded old list (MailSync) for a game without them; every size limit is MailWire's. */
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

    /** the list to one viewer, when their window is open: a 0.13.2 game gets the light list (MailList) and then the
     *  letter it reads (MailLetter), an older game the bounded old list (legacy) */
    public static void send(ServerPlayer p) {
        MailList v = list(p);
        if (v != null && Ranch.takes(p, MailList.TYPE)) {
            PacketDistributor.sendToPlayer(p, v);
            sendLetter(p);
        } else if (v != null && Ranch.takes(p, MailSync.TYPE)) PacketDistributor.sendToPlayer(p, legacy(p));
        SENT.accept(p, v);
    }

    /** tests: every list built (mock players take no payloads) */
    public static java.util.function.BiConsumer<ServerPlayer, MailList> SENT = (p, v) -> {};

    /** the letter the viewer's window reads, whole, in its parts (MailLetter); nothing when it is gone from their views */
    public static void sendLetter(ServerPlayer p) {
        if (!(p.containerMenu instanceof MailMenu m) || m.reading == null || !Ranch.takes(p, MailLetter.TYPE)) return;
        Letter l = MailData.get(p.server).get(m.reading);
        if (!MailData.shows(m.listOwner, l)) { m.reading = null; return; }
        for (MailLetter part : letter(p.server, m.pos, l)) PacketDistributor.sendToPlayer(p, part);
    }

    /** a letter whole, in parts of at most MailWire.PART_BUDGET bytes of stacks (MailWire.parts) */
    public static List<MailLetter> letter(MinecraftServer s, net.minecraft.core.BlockPos pos, Letter l) {
        var reg = s.registryAccess();
        String text = MailWire.text(l.text, MailWire.json(l), MailWire.LETTER_TEXT, reg);
        CompoundTag courier = MailWire.courier(HouseCourier.courierOf(s, l), reg);
        List<List<MailList.Icon>> parts = MailWire.parts(l.items, i -> MailWire.bytes(MailList.Icon.CODEC::encode, i, reg));
        List<MailLetter> out = new ArrayList<>();
        for (int i = 0; i < parts.size(); i++) out.add(new MailLetter(pos, l.id, i, parts.size(), l.items.size(), text, l.loreLetter, courier, parts.get(i)));
        return out;
    }

    /** a view's newest letters, at most n: a list of any size still opens */
    private static List<Letter> first(List<Letter> l, int n) { return l.size() <= n ? l : l.subList(0, n); }

    /** the letters of the three views (their newest perView each), each once with its view bits, in the views' order */
    private static Map<Letter, Integer> views(MailData d, UUID owner, int perView) {
        Map<Letter, Integer> out = new LinkedHashMap<>();
        for (Letter l : first(d.inbox(owner), perView)) out.merge(l, MailSync.Mail.INBOX, (a, b) -> a | b);
        for (Letter l : first(d.sent(owner), perView)) out.merge(l, MailSync.Mail.SENT, (a, b) -> a | b);
        for (Letter l : first(d.quest(owner), perView)) out.merge(l, MailSync.Mail.QUEST, (a, b) -> a | b);
        return out;
    }

    private static int flags(Letter l) {
        return (l.opened ? MailSync.Mail.OPENED : 0) | (l.returned ? MailSync.Mail.RETURNED : 0) | (l.archived ? MailSync.Mail.ARCHIVED : 0)
            | (l.inFlight() ? MailSync.Mail.IN_FLIGHT : 0) | (l.isLore() ? MailSync.Mail.LORE : 0);
    }

    private static int secondsLeft(Letter l, long now) { return l.inFlight() ? (int) Math.max(0, (l.arriveTick - now + 19) / 20) : 0; }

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

    /** the window's header for this viewer (MailSync without letters), every component and look within MailWire's
     *  limits; null when no mail window is open */
    private static MailSync head(ServerPlayer p) {
        if (!(p.containerMenu instanceof MailMenu m) || m.listOwner == null || !(p.level().getBlockEntity(m.pos) instanceof MailboxBlockEntity be)) return null;
        MinecraftServer s = p.server;
        var reg = s.registryAccess();
        UUID owner = m.listOwner;
        Entry c = MailCourier.hired(be);
        int state = c == null ? MailSync.NONE : MailCourier.away(s, c) ? MailSync.AWAY : MailSync.HOME;
        Component name = c == null ? Component.empty() : MailWire.component(Ranch.label(c.save), reg);
        CompoundTag look = c == null ? new CompoundTag() : MailWire.courier(inspectable(p, c, MailLook.of(s, c.save)), reg);
        Component hire = MailCourier.whyNotHire(p, be), dismiss = MailCourier.whyNotDismiss(p, be), send = Mail.whyNotSend(p, be);
        Object[] look2 = LOOKS.getOrDefault(p.getUUID(), new Object[]{"", LOOK_NONE});
        return new MailSync(m.pos, GrantEdits.name(s, owner), state, name, look, c == null ? 0 : MailCourier.speed(c),
            MailWire.component(hire, reg), MailWire.component(dismiss, reg), MailWire.component(send, reg), MailData.get(s).held(owner), List.of(), (String) look2[0], (int) look2[1]);
    }

    /** the light list (MailList): MailRules.SYNC_PER_VIEW letters a view, MailWire.ICONS icons each; at most MailWire.LIST_MAX bytes */
    public static MailList list(ServerPlayer p) {
        MailSync h = head(p);
        if (h == null) return null;
        UUID owner = ((MailMenu) p.containerMenu).listOwner;
        long now = Mail.now(p.server);
        List<MailList.Row> rows = new ArrayList<>();
        for (var en : views(MailData.get(p.server), owner, MailRules.SYNC_PER_VIEW).entrySet()) {
            Letter l = en.getKey();
            List<MailList.Icon> icons = new ArrayList<>();
            for (int i = 0; i < l.items.size() && icons.size() < MailWire.ICONS; i++) if (!l.items.get(i).isEmpty()) icons.add(new MailList.Icon(i, MailWire.icon(l.items.get(i))));
            rows.add(new MailList.Row(l.id, en.getValue(), MailRules.clip(l.fromName, MailWire.NAME_CHARS), MailRules.clip(l.toName, MailWire.NAME_CHARS),
                MailRules.clip(l.lore, MailWire.LORE_CHARS), flags(l), secondsLeft(l, now), l.items.size(), MailSync.Mail.count(l.items), icons));
        }
        return new MailList(h, rows);
    }

    /** the list for a game without MailList (0.13.1 and older): the old packet, every letter whole as that game reads it,
     *  but bounded: MailWire.LEGACY_PER_VIEW letters a view, plain stacks (item and count: no glint, no pages), the text cut
     *  to MailWire.LEGACY_TEXT, the courier within MailWire.COURIER_MAX; at most MailWire.LEGACY_MAX bytes */
    public static MailSync legacy(ServerPlayer p) {
        MailSync h = head(p);
        if (h == null) return null;
        MinecraftServer s = p.server;
        var reg = s.registryAccess();
        UUID owner = ((MailMenu) p.containerMenu).listOwner;
        long now = Mail.now(s);
        List<MailSync.Mail> out = new ArrayList<>();
        for (var en : views(MailData.get(s), owner, MailWire.LEGACY_PER_VIEW).entrySet()) {
            Letter l = en.getKey();
            out.add(new MailSync.Mail(l.id, en.getValue(), l.fromName, l.toName, MailWire.text(l.text, MailWire.json(l), MailWire.LEGACY_TEXT, reg), l.lore, l.loreLetter,
                l.items.stream().map(MailWire::plain).toList(), flags(l), secondsLeft(l, now), MailWire.courier(HouseCourier.courierOf(s, l), reg), MailSync.Mail.count(l.items), true));
        }
        return new MailSync(h.pos(), h.owner(), h.courierState(), h.courierName(), h.courierLook(), h.courierSpeed(), h.hireWhy(), h.dismissWhy(), h.sendWhy(),
            h.held(), out, h.lookName(), h.lookState());
    }

    /** tests: the window as a 0.13.2 game sees it once it has read every letter (the list with each letter's MailLetter) */
    public static MailSync build(ServerPlayer p) {
        MailList v = list(p);
        if (v == null) return null;
        MailMenu m = (MailMenu) p.containerMenu;
        MailData d = MailData.get(p.server);
        List<MailSync.Mail> all = new ArrayList<>();
        for (MailList.Row r : v.rows()) {
            MailLetter.Detail det = null;
            for (MailLetter part : letter(p.server, m.pos, d.get(r.id()))) det = MailLetter.Detail.add(det, part);
            all.add(v.model(det).letters().stream().filter(x -> x.id().equals(r.id())).findFirst().orElseThrow());
        }
        MailSync h = v.head();
        return new MailSync(h.pos(), h.owner(), h.courierState(), h.courierName(), h.courierLook(), h.courierSpeed(), h.hireWhy(), h.dismissWhy(), h.sendWhy(),
            h.held(), all, h.lookName(), h.lookState());
    }
}
