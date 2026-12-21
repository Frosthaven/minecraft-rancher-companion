package dev.frosthaven.ranchercompanion.mail;

import dev.frosthaven.ranchercompanion.block.MailMenu;
import dev.frosthaven.ranchercompanion.block.MailboxBlock;
import dev.frosthaven.ranchercompanion.block.MailboxBlockEntity;
import dev.frosthaven.ranchercompanion.net.MailAct;
import dev.frosthaven.ranchercompanion.ranch.Access;
import dev.frosthaven.ranchercompanion.ranch.GrantEdits;
import dev.frosthaven.ranchercompanion.ranch.Ranch;
import dev.frosthaven.ranchercompanion.ranch.Roster.Entry;
import java.util.List;
import java.util.UUID;
import java.util.function.LongSupplier;
import net.minecraft.core.GlobalPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.IEventBus;

/**
 * The mail (spec, Mail), on the server: who may use a mailbox, opening the window, every action of it (MailAct), the
 * deliveries and returns, the flags and the chat lines. Every item move is here, on the server thread, in one step: an
 * attachment taken is out of its letter before the player gets it, and every window open on that list gets the new list
 * at once (MailSyncs).
 */
public final class Mail {
    private Mail() {}

    /** the only lore sender so far, and its one letter (text in lang: mail.rancher_companion.lore.benefactor.welcome) */
    public static final String BENEFACTOR = "benefactor", WELCOME = "welcome";
    /** a party's quest report (spec, "Drekki Adventure Board"): signed by the drekki that carried it (its name in
     *  fromName), no player sender, so no Reply and never returned */
    public static final String PARTY = "party";

    /** wall-clock milliseconds (the 7 days); tests move it */
    public static LongSupplier wall = System::currentTimeMillis;

    public static void register(IEventBus bus) {
        bus.addListener(net.neoforged.neoforge.event.tick.ServerTickEvent.Post.class, e -> { if (e.getServer().getTickCount() % 20 == 0) tick(e.getServer()); });
        bus.addListener(net.neoforged.neoforge.event.entity.player.PlayerEvent.PlayerLoggedInEvent.class, e -> { if (e.getEntity() instanceof ServerPlayer p) login(p); });
        bus.addListener(net.neoforged.neoforge.event.server.ServerStoppedEvent.class, e -> { MailCourier.clearForTest(); RATE.clear(); READS.clear(); CHAT.clear(); });
        bus.addListener(net.neoforged.neoforge.event.server.ServerStartedEvent.class, e -> seedNames(e.getServer()));
        bus.addListener(net.neoforged.neoforge.event.level.BlockEvent.BreakEvent.class, Mail::onBreak);
        LetterSends.register(bus);
    }

    /** server game time: delivery timers run while the server runs */
    public static long now(MinecraftServer s) { return s.overworld().getGameTime(); }

    // ---- who may ----

    /** every mailbox is everyone's (Shane, 2026-12-08: "make ALL mailboxes interactive by ALL players"): any real player
     *  opens any mailbox and sees their own mail there; a fake player (a Deployer) never does */
    public static boolean mayOpen(Player p) { return p != null && !(p instanceof net.neoforged.neoforge.common.util.FakePlayer); }

    /** only at a mailbox of their own does a player send (it is that mailbox's courier that carries it); both sides */
    public static boolean maySend(Player p, MailboxBlockEntity be) { return be.owner() != null && Access.owner(p, be.owner()); }

    /** breaking it: its owner, or anyone while it is unowned (Shane: "Non owners can't destroy it of course") */
    public static boolean mayBreak(Player p, net.minecraft.world.level.block.entity.BlockEntity be) {
        return !(be instanceof MailboxBlockEntity m) || m.owner() == null || Access.owner(p, m.owner());
    }

    /** the server's last word on a player's break (creative's instant break never asks getDestroyProgress) */
    static void onBreak(net.neoforged.neoforge.event.level.BlockEvent.BreakEvent e) {
        if (!mayBreak(e.getPlayer(), e.getLevel().getBlockEntity(e.getPos()))) e.setCanceled(true);
    }

    // ---- the block's hooks ----

    /** a click on the mailbox: an unowned one (placed by a command or copied) is the clicker's; then the window, on the
     *  clicker's own mail list, whoever owns the box */
    public static void open(ServerPlayer p, MailboxBlockEntity be) {
        if (!mayOpen(p)) return;  /* a Deployer's fake player never claims, owns or opens a mailbox */
        if (be.owner() == null) { be.claim(p.getUUID()); loaded(be); }
        MailData.get(p.server).used(be.at(), now(p.server));
        MailMenu.open(p, be);
        MailSyncs.send(p);
        sendNames(p);
    }

    /** the player-name fields' suggestions (the mail's To; the hatchery's Add player since 0.11.8): every player who joined
     *  this world and the players online, but the viewer (0.11.2) */
    public static void sendNames(ServerPlayer p) {
        if (!Ranch.takes(p, dev.frosthaven.ranchercompanion.net.PlayerNames.TYPE)) return;
        java.util.Set<String> n = new java.util.TreeSet<>(String.CASE_INSENSITIVE_ORDER);
        for (String s : MailData.get(p.server).names()) if (s != null && !s.isEmpty() && s.length() <= 16) n.add(s);
        for (ServerPlayer o : p.server.getPlayerList().getPlayers()) n.add(o.getGameProfile().getName());
        n.remove(p.getGameProfile().getName());
        net.neoforged.neoforge.network.PacketDistributor.sendToPlayer(p, new dev.frosthaven.ranchercompanion.net.PlayerNames(new java.util.ArrayList<>(n)));
    }

    /** placed by its owner: on their list of mailboxes; the Benefactor's letter when they also own a drekki */
    public static void placed(ServerPlayer p, MailboxBlockEntity be) {
        loaded(be);
        maybeWelcome(p);
    }

    /** a player owns a drekki: a living one of their own in the roster, anywhere (home, out, carried, employed, a ghost
     *  summoned at its tombstone does not count: ghosts are not counted). An egg is not a drekki; a borrowed one is its
     *  owner's, not theirs */
    public static boolean ownsDrekki(MinecraftServer s, UUID p) {
        for (Entry e : Ranch.roster(s).of(p)) if (p.equals(e.owner) && !dev.frosthaven.ranchercompanion.ranch.Pairing.ghost(e)) return true;
        return false;
    }

    /** the Benefactor's welcome (spec, Mail), exactly once: the first time the player has both placed a mailbox and owns a
     *  drekki (checked at the placement, at login and once a second for players online, so a hatch, a tame, a trade or
     *  Take ownership brings it) */
    public static void maybeWelcome(ServerPlayer p) {
        MailData d = MailData.get(p.server);
        if (d.welcomed(p.getUUID()) || d.mailboxes(p.getUUID()).isEmpty() || !ownsDrekki(p.server, p.getUUID())) return;
        if (d.welcome(p.getUUID())) welcome(p.server, p.getUUID(), p.getGameProfile().getName());
    }

    /** loaded or placed: known as one of its owner's mailboxes (where its courier visits); its block state's flag down
     *  (the flag a player sees is their own, MailFlag) */
    public static void loaded(MailboxBlockEntity be) {
        if (be.owner() == null || !(be.getLevel() instanceof ServerLevel l)) return;
        MailData.get(l.getServer()).addMailbox(be.owner(), be.at());
        lower(be);
    }

    /** a mailbox loaded from its chunk: its owner data counts only when the server recorded that owner placing (or
     *  claiming) a mailbox at this spot; a copy from a structure, a schematic or a moved block entity starts unowned, with
     *  no link and no courier (the first real player who opens it claims it) */
    public static void trusted(MailboxBlockEntity be) {
        if (be.owner() == null || !(be.getLevel() instanceof ServerLevel l)) return;
        if (MailData.get(l.getServer()).mailboxes(be.owner()).contains(be.at())) { lower(be); return; }
        be.disown();
        lower(be);
    }

    /** broken (or moved away): off its owner's list, its courier home; the mail list stays the player's */
    public static void broken(MailboxBlockEntity be) {
        if (be.owner() == null || !(be.getLevel() instanceof ServerLevel l)) return;
        MailData.get(l.getServer()).removeMailbox(be.owner(), be.at());
        if (MailCourier.hired(be) != null) MailCourier.release(be, Component.translatable("message.rancher_companion.mail.broken", Ranch.label(MailCourier.hired(be).save)));
    }

    // ---- the window's actions ----

    /** a MailAct from a player: only through their open window at that mailbox, within reach, and only ever on their own
     *  letters (each asked again here: a packet proves nothing). Send, Hire and Dismiss ask the mailbox's owner rules */
    public static void act(ServerPlayer p, MailAct a) {
        if (!(p.containerMenu instanceof MailMenu m) || !m.pos.equals(a.pos()) || !m.stillValid(p)) return;
        if (!(p.level().getBlockEntity(a.pos()) instanceof MailboxBlockEntity be) || !mayOpen(p)) return;
        MailData d = MailData.get(p.server);
        UUID me = p.getUUID();
        Letter l = d.get(a.letter());
        switch (a.op()) {
            case MailAct.OPEN -> { if (l != null && me.equals(l.box()) && !l.opened) { l.opened = true; d.changed(); changed(p.server, me); } }
            case MailAct.TAKE -> take(p, me, l, a.value());
            case MailAct.SEND -> { if (rate(p)) send(p, be, m, a.name().trim(), a.text()); }
            case MailAct.RECALL -> recall(p.server, me, l);
            case MailAct.DELETE -> delete(p.server, me, l, a.value() == 1);
            case MailAct.ARCHIVE -> archive(p.server, me, l);
            case MailAct.HIRE -> { MailCourier.hire(p, be); MailSyncs.list(p.server, be.owner()); }
            case MailAct.DISMISS -> { MailCourier.dismiss(p, be); MailSyncs.list(p.server, be.owner()); }
            case MailAct.LOOKUP -> { if (rate(p)) lookup(p, a.name().trim()); }
            case MailAct.READ -> {  /* the window reads this letter (0.13.2): its whole contents now and after every change; an
                                       unread one in the Inbox is marked read as OPEN does (a 0.13.2 game sends only READ) */
                m.reading = MailData.shows(me, l) ? l.id : null;
                if (m.reading == null) break;
                if (me.equals(l.box()) && !l.opened) { l.opened = true; d.changed(); changed(p.server, me); }
                else if (readRate(p)) LetterSends.request(p, true);
            }
            default -> {}
        }
    }

    /** an attachment out of a letter in the list owner's Inbox, to the player who took it (a full inventory: at their feet).
     *  The slot is emptied first, in the same step, so a second take of it (another window, the same tick) finds nothing */
    static void take(ServerPlayer p, UUID owner, Letter l, int slot) {
        if (l == null || !owner.equals(l.box()) || slot < 0 || slot >= l.items.size()) return;
        if (give(p, l, slot)) { MailData.get(p.server).changed(); changed(p.server, owner); }
    }

    /** one slot's stack out of the letter and to the player; false when it was empty */
    private static boolean give(ServerPlayer p, Letter l, int slot) {
        ItemStack s = l.items.get(slot);
        if (s.isEmpty()) return false;
        l.items.set(slot, ItemStack.EMPTY);
        l.opened = true;
        ItemStack give = s.copy();
        if (!p.getInventory().add(give) && !give.isEmpty()) p.drop(give, false);
        return true;
    }

    /** every attachment of a letter in the list owner's Inbox at once (a shift-click on one; MailTakeAll), each as take does */
    public static void takeAll(ServerPlayer p, dev.frosthaven.ranchercompanion.net.MailTakeAll a) {
        if (!(p.containerMenu instanceof MailMenu m) || !m.pos.equals(a.pos()) || !m.stillValid(p) || !mayOpen(p)) return;
        Letter l = MailData.get(p.server).get(a.letter());
        if (l == null || !p.getUUID().equals(l.box())) return;
        boolean any = false;
        for (int i = 0; i < l.items.size(); i++) any |= give(p, l, i);
        if (any) { MailData.get(p.server).changed(); changed(p.server, p.getUUID()); }
    }

    /** a recipient's answer to the compose view's To: unknown, no mailbox yet, full, or fine (MailSync's lookup) */
    static void lookup(ServerPlayer p, String name) {
        resolve(p.server, name, prof -> MailSyncs.lookup(p, name, prof == null ? MailSyncs.LOOK_UNKNOWN : state(p.server, prof.getId(), p)));
    }

    static int state(MinecraftServer s, UUID to, ServerPlayer p) {
        MailData d = MailData.get(s);
        if (p.containerMenu instanceof MailMenu m && to.equals(m.listOwner)) return MailSyncs.LOOK_SELF;
        if (!MailRules.room(d.held(to))) return MailSyncs.LOOK_FULL;
        return d.mailboxes(to).isEmpty() ? MailSyncs.LOOK_NO_MAILBOX : MailSyncs.LOOK_OK;
    }

    /** a player by name: online at once; else the profile cache off the server thread, accepted only for a player who has
     *  joined this world (Add player's rule), answered back on the server thread (null: nobody) */
    static void resolve(MinecraftServer s, String name, java.util.function.Consumer<com.mojang.authlib.GameProfile> then) {
        then.accept(profile(s, name));
    }

    /** a player who joined this world, by name: online, else the mod's own name map (filled at every login, seeded at the
     *  start from this world's player files and the server's local cache). Never a web request; synchronous */
    public static com.mojang.authlib.GameProfile profile(MinecraftServer s, String name) {
        if (name == null || name.isEmpty() || name.length() > 16) return null;
        ServerPlayer on = s.getPlayerList().getPlayerByName(name);
        if (on != null) return on.getGameProfile();
        UUID id = MailData.get(s).idOf(name);
        return id == null ? null : new com.mojang.authlib.GameProfile(id, MailData.get(s).nameOf(id));
    }

    /** the name map's seed: each player file of this world, named by the server's local cache (no lookup) */
    static void seedNames(MinecraftServer s) {
        var cache = s.getProfileCache();
        if (cache == null) return;
        try (var files = java.nio.file.Files.list(s.getWorldPath(net.minecraft.world.level.storage.LevelResource.PLAYER_DATA_DIR))) {
            files.forEach(f -> {
                String n = f.getFileName().toString();
                if (!n.endsWith(".dat")) return;
                try { UUID id = UUID.fromString(n.substring(0, n.length() - 4)); cache.get(id).ifPresent(prof -> MailData.get(s).known(id, prof.getName())); }
                catch (IllegalArgumentException ignored) {}
            });
        } catch (java.io.IOException ignored) {}
    }

    /** LOOKUP and SEND, at most this many a second per player; the rest are dropped */
    public static final int RATE_PER_SECOND = 4;
    private static final java.util.Map<UUID, long[]> RATE = new java.util.HashMap<>();

    /** one more name request this second for the player: false when over the rate (dropped) */
    static boolean rate(ServerPlayer p) {
        long t = p.server.getTickCount() / 20;
        long[] r = RATE.computeIfAbsent(p.getUUID(), k -> new long[]{t, 0});
        if (r[0] != t) { r[0] = t; r[1] = 0; }
        return ++r[1] <= RATE_PER_SECOND;
    }

    /** READ answers, at most this many a second per player (the window asks again while its letter is not whole) */
    public static final int READ_PER_SECOND = 8;
    private static final java.util.Map<UUID, long[]> READS = new java.util.HashMap<>();

    static boolean readRate(ServerPlayer p) {
        long t = p.server.getTickCount() / 20;
        long[] r = READS.computeIfAbsent(p.getUUID(), k -> new long[]{t, 0});
        if (r[0] != t) { r[0] = t; r[1] = 0; }
        return ++r[1] <= READ_PER_SECOND;
    }

    /** why this player cannot send from this window now (null: they can): not their mailbox, or no courier hired here */
    public static Component whyNotSend(Player p, MailboxBlockEntity be) {
        if (!maySend(p, be)) return Component.translatable("screen.rancher_companion.mail.send_not_yours");
        return MailCourier.hired(be) == null ? Component.translatable("screen.rancher_companion.mail.send_no_courier") : null;
    }

    /** Send: the compose slots' items and the text, to a player by name, carried by this mailbox's courier. The name is
     *  looked up first; the items are taken only when everything holds, on the server thread, in one step */
    static void send(ServerPlayer p, MailboxBlockEntity be, MailMenu m, String toName, String raw) {
        Component why = whyNotSend(p, be);
        if (why != null) { p.displayClientMessage(why, true); return; }
        String text = MailRules.clean(raw);
        if (text.isEmpty() && m.composeEmpty()) { Ranch.say(p, "mail.empty"); return; }
        resolve(p.server, toName, prof -> {
            if (prof == null) { Ranch.say(p, "mail.unknown", toName); return; }
            sendResolved(p, m, prof, text);
        });
    }

    /** the send once the recipient is known (the step after the name lookup; GameTests call it with a mock player's
     *  profile): everything is asked again here, on the server thread, then the items move in one step */
    public static void sendResolved(ServerPlayer p, MailMenu m, com.mojang.authlib.GameProfile prof, String raw) {
        String text = MailRules.clean(raw);
        if (p.hasDisconnected() || p.containerMenu != m || !m.stillValid(p) || !(p.level().getBlockEntity(m.pos) instanceof MailboxBlockEntity box)) return;
        if (!maySend(p, box)) { p.displayClientMessage(Component.translatable("screen.rancher_companion.mail.send_not_yours"), true); return; }  /* a forged packet at another's mailbox */
        UUID owner = box.owner(), to = prof.getId();
        Entry courier = MailCourier.hired(box);
        if (courier == null) { p.displayClientMessage(Component.translatable("screen.rancher_companion.mail.send_no_courier"), true); return; }
        if (to.equals(owner)) { Ranch.say(p, "mail.self"); return; }
        if (text.isEmpty() && m.composeEmpty()) { Ranch.say(p, "mail.empty"); return; }
        if (!MailWire.fits(m.composeItems(), p.server.registryAccess(), MailWire.PLAYER_LETTER_MAX)) {  /* 0.13.3: a letter opens in one part */
            p.displayClientMessage(Component.translatableWithFallback("message.rancher_companion.mail.too_heavy", TOO_HEAVY), true);
            return;
        }
        MailData d = MailData.get(p.server);
        if (!MailRules.room(d.held(to))) { Ranch.say(p, "mail.full", prof.getName()); return; }
        if (d.unopenedFrom(owner, to) >= MailRules.UNOPENED_PER_SENDER) { Ranch.say(p, "mail.too_many", prof.getName(), MailRules.UNOPENED_PER_SENDER); return; }
        if (!makeSentRoom(d, owner)) { Ranch.say(p, "mail.sent_full"); return; }
        Letter l = new Letter(UUID.randomUUID(), m.composeSlots());  /* at most MailRules.PLAYER_ATTACH: the window's compose slots */
        l.from = owner; l.fromName = GrantEdits.name(p.server, owner);
        l.to = to; l.toName = prof.getName();
        l.text = text;
        List<ItemStack> items = m.takeCompose();
        for (int i = 0; i < items.size() && i < l.items.size(); i++) l.items.set(i, items.get(i));
        long now = now(p.server);
        l.sentTick = now;
        l.arriveTick = now + MailRules.deliveryTicks(MailCourier.speed(courier), MailCourier.pace(courier));
        l.sentWall = wall.getAsLong();
        d.add(l);
        MailCourier.depart(box, courier, l);
        Ranch.say(p, "mail.sent", prof.getName(), MailRules.minutesText(MailCourier.speed(courier), MailCourier.pace(courier)));
        MailSyncs.list(p.server, owner);
        MailSyncs.list(p.server, to);
    }

    /** the refusal of a letter over MailWire.PLAYER_LETTER_MAX, also for a game whose lang lacks it */
    static final String TOO_HEAVY = "Too heavy for one letter: send fewer books";

    /** the Sent view keeps at most SENT_CAP: when full, the oldest copy that holds nothing the recipient may still want
     *  (no items, and opened or deleted by the recipient) is forgotten; false when none can be, and the send is refused */
    static boolean makeSentRoom(MailData d, UUID owner) {
        List<Letter> sent = d.sent(owner);
        if (sent.size() < MailRules.SENT_CAP) return true;
        for (int i = sent.size() - 1; i >= 0; i--) {  /* newest first: from the end, the oldest */
            Letter l = sent.get(i);
            if (!l.hasItems() && (l.delivered && l.opened || l.inboxGone)) { l.sentGone = true; d.changed(); d.forget(l); return true; }
        }
        return false;
    }

    /** Recall from the Sent view: mail not opened yet comes back at once, with its items, into the sender's Inbox
     *  (Returned, already read: the sender did it). At any mailbox: the letter is the sender's, and its courier's trip
     *  ends wherever they stand (it is home at its own mailbox at once) */
    static void recall(MinecraftServer s, UUID owner, Letter l) {
        if (l == null || !owner.equals(l.from) || !l.inSent() || l.opened) return;
        back(s, l, false);
    }

    /** back to its sender: recalled, or unopened for 7 days (expired: unread, and they hear it) */
    static void back(MinecraftServer s, Letter l, boolean expired) {
        boolean wasDelivered = l.delivered;
        l.returned = true;
        l.opened = !expired;
        l.inboxGone = false;
        l.archived = false;
        UUID trip = MailData.get(s).endTrip(l);
        if (trip != null) MailCourier.back(s, trip);
        MailData.get(s).changed();
        if (expired) tell(s, l.from, Component.translatable("message.rancher_companion.mail.returned", l.toName));
        changed(s, l.from);
        if (wasDelivered) changed(s, l.to); else MailSyncs.list(s, l.to);
    }

    /** Delete: from the Inbox (fromSent false) or the Sent view, only once it holds no items; lore mail never */
    static void delete(MinecraftServer s, UUID owner, Letter l, boolean fromSent) {
        if (l == null || l.hasItems() || l.isLore()) return;
        MailData d = MailData.get(s);
        if (fromSent) { if (!owner.equals(l.from) || !l.inSent()) return; l.sentGone = true; }
        else { if (!owner.equals(l.box())) return; l.inboxGone = true; l.opened = true; }
        d.changed();
        d.forget(l);
        changed(s, owner);
        if (l.from != null && !l.from.equals(owner)) MailSyncs.list(s, l.from);
    }

    /** Archive: lore mail out of the Inbox, still in Quest, once its items are taken; player mail cannot be archived */
    static void archive(MinecraftServer s, UUID owner, Letter l) {
        if (l == null || !l.isLore() || !owner.equals(l.box()) || l.archived || l.hasItems()) return;  /* its items taken first, as Delete asks */
        l.archived = true;
        l.opened = true;
        MailData.get(s).changed();
        changed(s, owner);
    }

    // ---- lore ----

    /** the Benefactor's welcome (spec, Mail): once per player (maybeWelcome). A Drekki Whistle */
    static void welcome(MinecraftServer s, UUID p, String name) {
        fromBenefactor(s, p, name, WELCOME, new ItemStack(dev.frosthaven.ranchercompanion.item.DrekkiItems.WHISTLE.get()), false);  /* Shane: the first letter carries a plain whistle */
    }

    /** a Benefactor letter straight into the player's Inbox (past the Inbox cap, as returns: items are never lost), with
     *  the arrival line; her courier (Lucy, not kept on the letter) visits the mailbox a player's courier would. Ordinary (Letter.ordinary): no quest letter, deleted as player mail; its sender and
     *  text are also written out in the server's language, which is all a game a release behind shows of it */
    static Letter fromBenefactor(MinecraftServer s, UUID p, String name, String letter, ItemStack item, boolean ordinary) {
        return fromHouse(s, p, name, BENEFACTOR, letter, item, ordinary);
    }

    /** a lore sender's letter (the Benefactor's, the D.A.G.'s) the same way; its house courier (HouseCourier.of) runs it */
    public static Letter fromHouse(MinecraftServer s, UUID p, String name, String lore, String letter, ItemStack item, boolean ordinary) {
        Letter l = new Letter(UUID.randomUUID(), MailRules.ATTACH);
        l.to = p; l.toName = name;
        l.lore = lore; l.loreLetter = letter; l.ordinary = ordinary;
        if (ordinary) {
            var lang = net.minecraft.locale.Language.getInstance();
            l.fromName = lang.getOrDefault("mail.rancher_companion.lore." + lore);
            l.text = lang.getOrDefault("mail.rancher_companion.lore." + lore + "." + letter);
        }
        l.items.set(0, item);
        l.sentTick = l.arriveTick = now(s);
        l.sentWall = wall.getAsLong();
        l.delivered = true;
        MailData.get(s).add(l);
        MailboxBlockEntity box = visitAt(s, p);  /* the house courier runs it to the mailbox, as a player's courier does */
        if (box != null) MailCourier.visit(box, HouseCourier.of(lore).look(s));
        tell(s, p, Component.translatable("message.rancher_companion.mail.arrived", Component.translatable("mail.rancher_companion.lore." + lore)));
        changed(s, p);
        return l;
    }

    /**
     * A lore sender's letter with its own text (a party's quest report, the D.A.G.'s invite): delivered at once into the player's Inbox,
     * past the Inbox cap, never returned (no sender player), as every lore letter. textJson is a component's JSON (a
     * translation with arguments, shown in the reader's language); loreLetter stays empty so the client shows that text.
     * courier: the look shown as "Delivered by" (a party member's MailLook), or null for the sender's house courier,
     * which then runs the visit to the mailbox. fromName: the sender's shown name (a drekki's for Mail.PARTY), or null for
     * the lore sender's own (lang, in the server's language for the stored copy; the client shows its own translation).
     */
    public static Letter report(MinecraftServer s, UUID p, String name, String lore, String fromName, String textJson, List<ItemStack> items, net.minecraft.nbt.CompoundTag courier) {
        Letter l = new Letter(UUID.randomUUID(), items.size());  /* up to MailRules.SYSTEM_ATTACH; the caller splits more */
        l.to = p; l.toName = name;
        l.lore = lore; l.loreLetter = ""; l.ordinary = true;
        l.fromName = fromName != null ? fromName : net.minecraft.locale.Language.getInstance().getOrDefault("mail.rancher_companion.lore." + lore);
        l.text = textJson;
        for (int i = 0; i < items.size() && i < l.items.size(); i++) l.items.set(i, items.get(i).copy());
        if (courier != null) l.courier = courier;
        l.sentTick = l.arriveTick = now(s);
        l.sentWall = wall.getAsLong();
        l.delivered = true;
        MailData.get(s).add(l);
        MailboxBlockEntity box = courier == null && HouseCourier.of(lore) != null ? visitAt(s, p) : null;
        if (box != null) MailCourier.visit(box, HouseCourier.of(lore).look(s));
        tell(s, p, Component.translatable("message.rancher_companion.mail.arrived", fromName != null ? Component.literal(fromName) : Component.translatable("mail.rancher_companion.lore." + lore)));
        changed(s, p);
        return l;
    }

    /** the self test only: a Benefactor letter as the welcome writes one (Lucy's visit with it), whatever was sent before */
    public static Letter testBenefactor(MinecraftServer s, ServerPlayer p, ItemStack item) {
        return fromBenefactor(s, p.getUUID(), p.getGameProfile().getName(), WELCOME, item, false);
    }

    /** the self test only: Lucy's visit at the player's mailbox alone (no letter), for a close look at her */
    public static void testVisit(MinecraftServer s, ServerPlayer p) {
        MailboxBlockEntity box = visitAt(s, p.getUUID());
        if (box != null) MailCourier.visit(box, Lucy.look(s));
    }

    /** tests and the self test only: a letter from another player straight into the list (delivered, or in flight with
     *  arriveIn ticks left), its courier's look from a drekki's save */
    public static Letter testLetter(MinecraftServer s, UUID from, String fromName, UUID to, String toName, String text, List<ItemStack> items,
                                    net.minecraft.nbt.CompoundTag courierSave, long arriveIn) {
        Letter l = new Letter(UUID.randomUUID(), items.size());
        l.from = from; l.fromName = fromName; l.to = to; l.toName = toName; l.text = MailRules.clean(text);
        for (int i = 0; i < items.size() && i < l.items.size(); i++) l.items.set(i, items.get(i).copy());
        l.sentTick = now(s);
        l.arriveTick = l.sentTick + Math.max(0, arriveIn);
        l.sentWall = wall.getAsLong();
        l.delivered = arriveIn <= 0;
        if (courierSave != null) l.courier = MailLook.of(s, courierSave);
        MailData.get(s).add(l);
        changed(s, to);
        MailSyncs.list(s, from);
        return l;
    }

    // ---- time ----

    /** once a second: arrivals, then unopened mail past 7 days back to its sender */
    public static void tick(MinecraftServer s) {
        MailData d = MailData.get(s);
        for (ServerPlayer p : s.getPlayerList().getPlayers()) { maybeWelcome(p); Repopulation.check(p); dev.frosthaven.ranchercompanion.adventure.Guild.check(p); d.known(p.getUUID(), p.getGameProfile().getName()); }
        flushLines(s);
        if (s.getTickCount() % 100 == 0) sweep(s);
        long now = now(s), wallNow = wall.getAsLong();
        for (Letter l : d.pending()) {
            if (l.inFlight() && now >= l.arriveTick) deliver(s, l);
            else if (l.delivered && !l.returned && !l.opened && !l.isLore() && l.from != null && MailRules.expired(l.sentWall, wallNow)) back(s, l, true);
        }
    }

    /** tests: the 5-second sweep now */
    public static void sweepForTest(MinecraftServer s) { sweep(s); }

    /** every 5 seconds: a mail courier whose post has no mailbox any more (a block entity removed without the block's
     *  removal, as Carry On lifts it) goes home, and stale mailbox spots leave the list; only loaded spots are judged */
    static void sweep(MinecraftServer s) {
        MailData d = MailData.get(s);
        for (Entry e : List.copyOf(Ranch.roster(s).all())) {
            if (e.where != dev.frosthaven.ranchercompanion.ranch.Roster.Where.WORK || e.role != MailCourier.ROLE || e.post == null) continue;
            ServerLevel level = s.getLevel(e.post.dimension());
            if (level == null || !level.isLoaded(e.post.pos())) continue;
            if (!(level.getBlockEntity(e.post.pos()) instanceof MailboxBlockEntity be) || !e.id.equals(be.courier())) {
                d.endTrips(e.id);
                dev.frosthaven.ranchercompanion.ranch.Jobs.dismiss(s, e, Component.translatable("message.rancher_companion.mail.broken", Ranch.label(e.save)));
            }
        }
        d.dropStale(s);
    }

    /** arrived: in the recipient's Inbox, their chat says who sent it (when online), the sender's courier visits each of
     *  their mailboxes that is loaded; the sender's own courier comes home */
    static void deliver(MinecraftServer s, Letter l) {
        l.delivered = true;
        MailData d = MailData.get(s);
        d.changed();
        d.watch(l);
        UUID trip = d.endTrip(l);
        if (trip != null) MailCourier.back(s, trip);
        arrivedLine(s, l.to, l.from, l.fromName);
        MailboxBlockEntity box = visitAt(s, l.to);
        if (box != null && !l.courier.isEmpty()) MailCourier.visit(box, l.courier);
        changed(s, l.to);
        MailSyncs.list(s, l.from);
    }

    /** the one mailbox a delivery's visit goes to: the loaded one nearest the recipient when online (in their level), else
     *  the loaded one they used last; null when none is loaded */
    static MailboxBlockEntity visitAt(MinecraftServer s, UUID to) {
        MailData d = MailData.get(s);
        ServerPlayer on = s.getPlayerList().getPlayer(to);
        MailboxBlockEntity best = null;
        double bd = Double.MAX_VALUE;
        for (GlobalPos at : d.mailboxes(to)) {
            ServerLevel level = s.getLevel(at.dimension());
            if (level == null || !level.isLoaded(at.pos()) || !(level.getBlockEntity(at.pos()) instanceof MailboxBlockEntity box)) continue;
            double score = on != null ? (on.level() == level ? on.distanceToSqr(net.minecraft.world.phys.Vec3.atCenterOf(at.pos())) : 1e18) : -d.usedAt(at);
            if (score < bd) { bd = score; best = box; }
        }
        return best;
    }

    /** arrival lines: one per sender per 10 seconds at most; letters arriving inside that wait are told as one line */
    static final int CHAT_GAP = 200;
    private static final java.util.Map<java.util.List<UUID>, long[]> CHAT = new java.util.HashMap<>();
    private static final java.util.Map<java.util.List<UUID>, String> CHAT_NAME = new java.util.HashMap<>();

    static void arrivedLine(MinecraftServer s, UUID to, UUID from, String fromName) {
        var key = java.util.Arrays.asList(to, from);
        long now = s.getTickCount();
        long[] c = CHAT.get(key);
        if (c == null || now - c[0] >= CHAT_GAP) {
            CHAT.put(key, new long[]{now, 0});
            tell(s, to, Component.translatable("message.rancher_companion.mail.arrived", fromName));
            return;
        }
        c[1]++;
        CHAT_NAME.put(key, fromName);
    }

    /** the waiting lines whose 10 seconds are over */
    static void flushLines(MinecraftServer s) {
        long now = s.getTickCount();
        for (var it = CHAT.entrySet().iterator(); it.hasNext(); ) {
            var en = it.next();
            long[] c = en.getValue();
            if (now - c[0] < CHAT_GAP) continue;
            if (c[1] > 0) {
                Component line = c[1] == 1 ? Component.translatable("message.rancher_companion.mail.arrived", CHAT_NAME.get(en.getKey()))
                    : Component.translatable("message.rancher_companion.mail.arrived_many", c[1], CHAT_NAME.get(en.getKey()));
                tell(s, en.getKey().get(0), line);
                c[0] = now; c[1] = 0;
            } else it.remove();
        }
    }

    /** a chat line to a player online now (mail arrives; the 7 days ran out); nothing for one away (the login line counts) */
    static void tell(MinecraftServer s, UUID p, Component line) {
        ServerPlayer on = p == null ? null : s.getPlayerList().getPlayer(p);
        if (on != null) on.sendSystemMessage(line);
    }

    /** at login: one line with the unread count, when there is any */
    public static void login(ServerPlayer p) {
        MailData.get(p.server).known(p.getUUID(), p.getGameProfile().getName());
        maybeWelcome(p);
        Repopulation.check(p);
        dev.frosthaven.ranchercompanion.adventure.Guild.check(p);
        int n = MailData.get(p.server).unread(p.getUUID());
        flagTo(p);
        if (n > 0) p.sendSystemMessage(Component.translatable(n == 1 ? "message.rancher_companion.mail.login_one" : "message.rancher_companion.mail.login", n));
    }

    // ---- after a change ----

    /** a player's mail changed: their open window gets the list, their game its flag (every mailbox, for them) */
    static void changed(MinecraftServer s, UUID p) {
        if (p == null) return;
        MailSyncs.list(s, p);
        ServerPlayer on = s.getPlayerList().getPlayer(p);
        if (on != null) flagTo(on);
    }

    /** the player's own flag (spec, "Every mailbox is everyone's"): up at every mailbox while they have unread mail. Each
     *  player gets only their own state (MailFlag, at login and on every change of their mail); the client draws the flag
     *  and the envelope from it, so nobody sees another player's mail */
    public static void flagTo(ServerPlayer p) {
        boolean up = MailData.get(p.server).unread(p.getUUID()) > 0;
        FLAGS.accept(p, up);
        if (Ranch.takes(p, dev.frosthaven.ranchercompanion.net.MailFlag.TYPE)) net.neoforged.neoforge.network.PacketDistributor.sendToPlayer(p, new dev.frosthaven.ranchercompanion.net.MailFlag(up));
    }

    /** tests: every flag state sent (mock players take no payloads) */
    public static java.util.function.BiConsumer<ServerPlayer, Boolean> FLAGS = (p, up) -> {};

    /** the block state's flag stays down: kept only so block state ids match 0.11.2 (a game one release apart still joins)
     *  and for Ponder's pictures; a save from 0.11.2 with it up is lowered on load */
    static void lower(MailboxBlockEntity be) {
        var st = be.getBlockState();
        if (st.hasProperty(MailboxBlock.FLAG) && st.getValue(MailboxBlock.FLAG)) be.getLevel().setBlock(be.getBlockPos(), st.setValue(MailboxBlock.FLAG, false), 3);
    }
}
