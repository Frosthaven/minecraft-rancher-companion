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

    /** wall-clock milliseconds (the 7 days); tests move it */
    public static LongSupplier wall = System::currentTimeMillis;

    public static void register(IEventBus bus) {
        bus.addListener(net.neoforged.neoforge.event.tick.ServerTickEvent.Post.class, e -> { if (e.getServer().getTickCount() % 20 == 0) tick(e.getServer()); });
        bus.addListener(net.neoforged.neoforge.event.entity.player.PlayerEvent.PlayerLoggedInEvent.class, e -> { if (e.getEntity() instanceof ServerPlayer p) login(p); });
        bus.addListener(net.neoforged.neoforge.event.server.ServerStoppedEvent.class, e -> MailCourier.clearForTest());
    }

    /** server game time: delivery timers run while the server runs */
    public static long now(MinecraftServer s) { return s.overworld().getGameTime(); }

    // ---- who may ----

    /** the mailbox's owner, or Mail at its linked hatchery (No hatchery while unlinked); both sides (the client's held grants) */
    public static boolean mayUse(Player p, MailboxBlockEntity be) {
        return be.owner() != null && (Access.owner(p, be.owner()) || Access.may(p, be.owner(), be.link(), Access.Group.MAIL));
    }

    // ---- the block's hooks ----

    /** a click on the mailbox: an unowned one (placed by a command) is the clicker's; else the window, when they may */
    public static void open(ServerPlayer p, MailboxBlockEntity be) {
        if (be.owner() == null) { be.claim(p.getUUID()); loaded(be); }
        if (!mayUse(p, be)) { Ranch.say(p, "mail.not_yours", GrantEdits.name(p.server, be.owner())); return; }
        MailMenu.open(p, be);
        MailSyncs.send(p);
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

    /** loaded or placed: known as one of its owner's mailboxes, its flag as their mail is */
    public static void loaded(MailboxBlockEntity be) {
        if (be.owner() == null || !(be.getLevel() instanceof ServerLevel l)) return;
        MailData.get(l.getServer()).addMailbox(be.owner(), be.at());
        flag(be, MailData.get(l.getServer()).unread(be.owner()) > 0);
    }

    /** broken (or moved away): off its owner's list, its courier home; the mail list stays the player's */
    public static void broken(MailboxBlockEntity be) {
        if (be.owner() == null || !(be.getLevel() instanceof ServerLevel l)) return;
        MailData.get(l.getServer()).removeMailbox(be.owner(), be.at());
        if (MailCourier.hired(be) != null) MailCourier.release(be, Component.translatable("message.rancher_companion.mail.broken", Ranch.label(MailCourier.hired(be).save)));
    }

    // ---- the window's actions ----

    /** a MailAct from a player: only through their open window at that mailbox, within reach, with the Mail group (each
     *  asked again here: a packet proves nothing) */
    public static void act(ServerPlayer p, MailAct a) {
        if (!(p.containerMenu instanceof MailMenu m) || !m.pos.equals(a.pos()) || !m.stillValid(p)) return;
        if (!(p.level().getBlockEntity(a.pos()) instanceof MailboxBlockEntity be) || !mayUse(p, be)) return;
        MailData d = MailData.get(p.server);
        UUID owner = be.owner();
        Letter l = d.get(a.letter());
        switch (a.op()) {
            case MailAct.OPEN -> { if (l != null && owner.equals(l.box()) && !l.opened) { l.opened = true; d.changed(); changed(p.server, owner); } }
            case MailAct.TAKE -> take(p, owner, l, a.value());
            case MailAct.SEND -> send(p, be, m, a.name().trim(), a.text());
            case MailAct.RECALL -> recall(p.server, owner, l);
            case MailAct.DELETE -> delete(p.server, owner, l, a.value() == 1);
            case MailAct.ARCHIVE -> archive(p.server, owner, l);
            case MailAct.HIRE -> { MailCourier.hire(p, be); MailSyncs.list(p.server, owner); }
            case MailAct.DISMISS -> { MailCourier.dismiss(p, be); MailSyncs.list(p.server, owner); }
            case MailAct.LOOKUP -> lookup(p, a.name().trim());
            default -> {}
        }
    }

    /** an attachment out of a letter in the list owner's Inbox, to the player who took it (a full inventory: at their feet).
     *  The slot is emptied first, in the same step, so a second take of it (another window, the same tick) finds nothing */
    static void take(ServerPlayer p, UUID owner, Letter l, int slot) {
        if (l == null || !owner.equals(l.box()) || slot < 0 || slot >= l.items.size()) return;
        ItemStack s = l.items.get(slot);
        if (s.isEmpty()) return;
        l.items.set(slot, ItemStack.EMPTY);
        l.opened = true;
        MailData.get(p.server).changed();
        ItemStack give = s.copy();
        if (!p.getInventory().add(give) && !give.isEmpty()) p.drop(give, false);
        changed(p.server, owner);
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
        if (name.isEmpty() || name.length() > 16) { then.accept(null); return; }
        ServerPlayer on = s.getPlayerList().getPlayerByName(name);
        if (on != null) { then.accept(on.getGameProfile()); return; }
        var cache = s.getProfileCache();
        if (cache == null) { then.accept(null); return; }
        cache.getAsync(name).thenAccept(found -> s.execute(() -> then.accept(found.filter(prof -> GrantEdits.joined(s, prof.getId())).orElse(null))));
    }

    /** why a send from this window cannot go now (null: it can): no courier hired here */
    public static Component whyNotSend(MailboxBlockEntity be) {
        return MailCourier.hired(be) == null ? Component.translatable("screen.rancher_companion.mail.send_no_courier") : null;
    }

    /** Send: the compose slots' items and the text, to a player by name, carried by this mailbox's courier. The name is
     *  looked up first; the items are taken only when everything holds, on the server thread, in one step */
    static void send(ServerPlayer p, MailboxBlockEntity be, MailMenu m, String toName, String raw) {
        Component why = whyNotSend(be);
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
        UUID owner = box.owner(), to = prof.getId();
        Entry courier = MailCourier.hired(box);
        if (courier == null) { p.displayClientMessage(Component.translatable("screen.rancher_companion.mail.send_no_courier"), true); return; }
        if (to.equals(owner)) { Ranch.say(p, "mail.self"); return; }
        if (text.isEmpty() && m.composeEmpty()) { Ranch.say(p, "mail.empty"); return; }
        MailData d = MailData.get(p.server);
        if (!MailRules.room(d.held(to))) { Ranch.say(p, "mail.full", prof.getName()); return; }
        Letter l = new Letter(UUID.randomUUID());
        l.from = owner; l.fromName = GrantEdits.name(p.server, owner);
        l.to = to; l.toName = prof.getName();
        l.text = text;
        List<ItemStack> items = m.takeCompose();
        for (int i = 0; i < items.size() && i < l.items.size(); i++) l.items.set(i, items.get(i));
        long now = now(p.server);
        l.sentTick = now;
        l.arriveTick = now + MailRules.deliveryTicks(MailCourier.speed(courier));
        l.sentWall = wall.getAsLong();
        MailCourier.depart(box, courier, l);
        d.add(l);
        Ranch.say(p, "mail.sent", prof.getName(), MailRules.minutes(MailCourier.speed(courier)));
        MailSyncs.list(p.server, owner);
        MailSyncs.list(p.server, to);
    }

    /** Recall from the Sent view: mail not opened yet comes back at once, with its items, into the sender's Inbox
     *  (Returned, already read: the sender did it) */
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
        if (l.trip != null) { UUID c = l.trip; l.trip = null; MailCourier.back(s, c); }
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

    /** the Benefactor's welcome (spec, Mail): once per player (maybeWelcome). A Drekki Whistle, no courier */
    static void welcome(MinecraftServer s, UUID p, String name) {
        Letter l = new Letter(UUID.randomUUID());
        l.to = p; l.toName = name;
        l.lore = BENEFACTOR; l.loreLetter = WELCOME;
        l.items.set(0, new ItemStack(dev.frosthaven.ranchercompanion.item.DrekkiItems.WHISTLE.get()));  /* Shane: the first letter carries a plain whistle */
        l.sentTick = l.arriveTick = now(s);
        l.sentWall = wall.getAsLong();
        l.delivered = true;
        MailData.get(s).add(l);
        tell(s, p, Component.translatable("message.rancher_companion.mail.arrived", Component.translatable("mail.rancher_companion.lore." + BENEFACTOR)));
        changed(s, p);
    }

    /** tests and the self test only: a letter from another player straight into the list (delivered, or in flight with
     *  arriveIn ticks left), its courier's look from a drekki's save */
    public static Letter testLetter(MinecraftServer s, UUID from, String fromName, UUID to, String toName, String text, List<ItemStack> items,
                                    net.minecraft.nbt.CompoundTag courierSave, long arriveIn) {
        Letter l = new Letter(UUID.randomUUID());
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
        for (ServerPlayer p : s.getPlayerList().getPlayers()) maybeWelcome(p);
        if (d.all().isEmpty()) return;
        long now = now(s), wallNow = wall.getAsLong();
        for (Letter l : List.copyOf(d.all())) {
            if (l.inFlight() && now >= l.arriveTick) deliver(s, l);
            else if (l.delivered && !l.returned && !l.opened && !l.isLore() && l.from != null && MailRules.expired(l.sentWall, wallNow)) back(s, l, true);
        }
    }

    /** arrived: in the recipient's Inbox, their chat says who sent it (when online), the sender's courier visits each of
     *  their mailboxes that is loaded; the sender's own courier comes home */
    static void deliver(MinecraftServer s, Letter l) {
        l.delivered = true;
        MailData.get(s).changed();
        if (l.trip != null) { UUID c = l.trip; l.trip = null; MailCourier.back(s, c); }
        tell(s, l.to, Component.translatable("message.rancher_companion.mail.arrived", l.fromName));
        for (GlobalPos at : MailData.get(s).mailboxes(l.to)) {
            ServerLevel level = s.getLevel(at.dimension());
            if (level != null && level.isLoaded(at.pos()) && level.getBlockEntity(at.pos()) instanceof MailboxBlockEntity box && !l.courier.isEmpty())
                MailCourier.visit(box, l.courier);
        }
        changed(s, l.to);
        MailSyncs.list(s, l.from);
    }

    /** a chat line to a player online now (mail arrives; the 7 days ran out); nothing for one away (the login line counts) */
    static void tell(MinecraftServer s, UUID p, Component line) {
        ServerPlayer on = p == null ? null : s.getPlayerList().getPlayer(p);
        if (on != null) on.sendSystemMessage(line);
    }

    /** at login: one line with the unread count, when there is any */
    public static void login(ServerPlayer p) {
        maybeWelcome(p);
        int n = MailData.get(p.server).unread(p.getUUID());
        if (n > 0) p.sendSystemMessage(Component.translatable(n == 1 ? "message.rancher_companion.mail.login_one" : "message.rancher_companion.mail.login", n));
    }

    // ---- after a change ----

    /** a player's mail changed: their open windows get the list, their mailboxes' flags follow */
    static void changed(MinecraftServer s, UUID p) {
        if (p == null) return;
        MailSyncs.list(s, p);
        boolean up = MailData.get(s).unread(p) > 0;
        for (GlobalPos at : MailData.get(s).mailboxes(p)) {
            ServerLevel level = s.getLevel(at.dimension());
            if (level != null && level.isLoaded(at.pos()) && level.getBlockEntity(at.pos()) instanceof MailboxBlockEntity be) flag(be, up);
        }
    }

    static void flag(MailboxBlockEntity be, boolean up) {
        var st = be.getBlockState();
        if (st.hasProperty(MailboxBlock.FLAG) && st.getValue(MailboxBlock.FLAG) != up) be.getLevel().setBlock(be.getBlockPos(), st.setValue(MailboxBlock.FLAG, up), 3);
    }
}
