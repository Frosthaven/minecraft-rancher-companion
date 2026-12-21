package dev.frosthaven.ranchercompanion.net;

import dev.frosthaven.ranchercompanion.ranch.Ranch;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

/** The mod's packets. The client handler is set by the client side (ClientHooks), so this class loads on a server. */
public final class DrekkiNet {
    private DrekkiNet() {}

    /** set by the client: opens or refreshes the hatchery screen */
    public static java.util.function.Consumer<HatcheryView> onView = v -> {};
    /** set by the client: marks where the player's drekki died (JourneyMap, when installed) */
    public static java.util.function.Consumer<DeathMark> onDeathMark = m -> {};
    /** set by the client: the hatchery picker's list for the open screen */
    public static java.util.function.Consumer<HatcherySites> onSites = v -> {};
    /** set by the MineColonies compat: a Drekki tab's Hire or Dismiss */
    public static java.util.function.BiConsumer<ServerPlayer, ColonyAct> onColonyAct = (p, a) -> {};
    /** set by the MineColonies compat: a town hall's Drekki list asked for */
    public static java.util.function.BiConsumer<ServerPlayer, ColonyRoster.Ask> onColonyRosterAsk = (p, a) -> {};
    /** set by the client: the town hall's Drekki list arrived */
    public static java.util.function.Consumer<ColonyRoster> onColonyRoster = r -> {};
    /** set by the MineColonies compat: a Stable tab asks for the viewer's own drekki there */
    public static java.util.function.BiConsumer<ServerPlayer, StableRows.Ask> onStableRowsAsk = (p, a) -> {};
    /** set by the client: the viewer's own drekki at a stable arrived */
    public static java.util.function.Consumer<StableRows> onStableRows = r -> {};
    /** set by the client: the player's grants, given and held (the permissions window, Access's client copy) */
    public static java.util.function.Consumer<GrantSync> onGrants = g -> {};
    /** client: a hatchery's permission mode and the viewer's groups there (set by the client) */
    public static java.util.function.Consumer<HatcheryModes> onModes = m -> {};
    /** client: each roster pup's diet pick (set by the client) */
    public static java.util.function.Consumer<PupDiets> onPupDiets = m -> {};
    public static java.util.function.Consumer<RowRanks> onRowRanks = m -> {};
    public static java.util.function.Consumer<RowCoats> onRowCoats = m -> {};
    /** client: the mail window's list, and a courier's run near a mailbox (spec, Mail; set by the client) */
    public static java.util.function.Consumer<MailSync> onMailSync = m -> {};
    public static java.util.function.Consumer<MailList> onMailList = m -> {};
    public static java.util.function.Consumer<MailLetter> onMailLetter = m -> {};
    public static java.util.function.Consumer<MailRun> onMailRun = m -> {};
    /** client: every player name for the mail's To suggestions (set by the client) */
    public static java.util.function.Consumer<PlayerNames> onPlayerNames = m -> {};
    /** client: the player's own unread state, for every mailbox's flag and envelope (set by the client) */
    public static java.util.function.Consumer<MailFlag> onMailFlag = m -> {};
    /** the roster's adventuring rows (AdventureNotes), set by the client side */
    public static java.util.function.Consumer<AdventureNotes> onAdventureNotes = m -> {};
    /** the board's key-hint facts (AdventureFacts), set by the client side */
    public static java.util.function.Consumer<AdventureFacts> onAdventureFacts = m -> {};
    /** client: the mentor panel at a Drekki Stable (set by the client) */
    public static java.util.function.Consumer<StableMentor> onStableMentor = m -> {};
    /** the client: a named grave's text window (0.13.3) */
    public static java.util.function.Consumer<GraveText> onGraveText = m -> {};

    public static void register(RegisterPayloadHandlersEvent e) {
        var r = e.registrar("2");  /* 2: the hatchery action carries a second drekki (pairing), its view the rest and pairing state */
        r.playToClient(HatcheryView.TYPE, HatcheryView.CODEC, (v, ctx) -> ctx.enqueueWork(() -> onView.accept(v)));
        r.playToClient(DeathMark.TYPE, DeathMark.CODEC, (m, ctx) -> ctx.enqueueWork(() -> onDeathMark.accept(m)));
        r.playToServer(HatcheryAction.TYPE, HatcheryAction.CODEC, (a, ctx) -> ctx.enqueueWork(() -> { if (ctx.player() instanceof ServerPlayer p) onAction(p, a); }));
        /* the hatchery picker (0.9.0): optional both ways, so a game a release ahead joins an older server and the
           reverse; the server sends the list only to a game that has it, and the game sends edits only to such a server */
        var opt = r.optional();
        opt.playToClient(HatcherySites.TYPE, HatcherySites.CODEC, (v, ctx) -> ctx.enqueueWork(() -> onSites.accept(v)));
        opt.playToServer(HatcheryEdit.TYPE, HatcheryEdit.CODEC, (a, ctx) -> ctx.enqueueWork(() -> { if (ctx.player() instanceof ServerPlayer p) onEdit(p, a); }));
        /* a MineColonies hut's Drekki tab (0.9.2): optional, the compat answers it when MineColonies is loaded */
        opt.playToServer(ColonyAct.TYPE, ColonyAct.CODEC, (a, ctx) -> ctx.enqueueWork(() -> { if (ctx.player() instanceof ServerPlayer p) handleColonyAct(p, a); }));
        opt.playToServer(ColonyRoster.Ask.TYPE, ColonyRoster.Ask.CODEC, (a, ctx) -> ctx.enqueueWork(() -> {
            if (ctx.player() instanceof ServerPlayer p) onColonyRosterAsk.accept(p, a);
        }));
        opt.playToClient(ColonyRoster.TYPE, ColonyRoster.CODEC, (list, ctx) -> ctx.enqueueWork(() -> onColonyRoster.accept(list)));
        opt.playToServer(StableRows.Ask.TYPE, StableRows.Ask.CODEC, (a, ctx) -> ctx.enqueueWork(() -> { if (ctx.player() instanceof ServerPlayer p) onStableRowsAsk.accept(p, a); }));
        opt.playToClient(StableRows.TYPE, StableRows.CODEC, (rows, ctx) -> ctx.enqueueWork(() -> onStableRows.accept(rows)));
        /* hatchery permissions (spec, Permissions: Part 1): optional both ways, as the picker */
        opt.playToClient(GrantSync.TYPE, GrantSync.CODEC, (g, ctx) -> ctx.enqueueWork(() -> onGrants.accept(g)));
        opt.playToClient(HatcheryModes.TYPE, HatcheryModes.CODEC, (m, ctx) -> ctx.enqueueWork(() -> onModes.accept(m)));
        opt.playToServer(GrantEdit.TYPE, GrantEdit.CODEC, (a, ctx) -> ctx.enqueueWork(() -> { if (ctx.player() instanceof ServerPlayer p) onGrantEdit(p, a); }));
        /* Lend and Take ownership from a drekki's screen (Owner decides how far access goes): optional, as the grants */
        /* a pup's diet pick on the roster (Pup diet pick): optional; the pick itself is a drekki screen button */
        opt.playToClient(PupDiets.TYPE, PupDiets.CODEC, (m, ctx) -> ctx.enqueueWork(() -> onPupDiets.accept(m)));
        /* the roster's stat ranks (Drekki stats, 0.11.0): optional, so 0.10.1 and 0.11.0 join each other */
        opt.playToClient(RowRanks.TYPE, RowRanks.CODEC, (m, ctx) -> ctx.enqueueWork(() -> onRowRanks.accept(m)));
        /* the MineColonies lists' coats, for their Coat sort (2026-12-20): optional, so 0.11.17 joins either way */
        opt.playToClient(RowCoats.TYPE, RowCoats.CODEC, (m, ctx) -> ctx.enqueueWork(() -> onRowCoats.accept(m)));
        opt.playToServer(LendAct.TYPE, LendAct.CODEC, (a, ctx) -> ctx.enqueueWork(() -> { if (ctx.player() instanceof ServerPlayer p) onLend(p, a); }));
        /* the mail (spec, Mail): optional both ways, so a game without it joins and the reverse */
        opt.playToServer(MailAct.TYPE, MailAct.CODEC, (a, ctx) -> ctx.enqueueWork(() -> { if (ctx.player() instanceof ServerPlayer p) onMail(p, a); }));
        opt.playToClient(MailSync.TYPE, MailSync.CODEC, (m, ctx) -> ctx.enqueueWork(() -> onMailSync.accept(m)));
        /* take all of a letter (0.13.1): optional; its channel also marks a game with six compose slots (MailMenu.open) */
        opt.playToServer(MailTakeAll.TYPE, MailTakeAll.CODEC, (a, ctx) -> ctx.enqueueWork(() -> { if (ctx.player() instanceof ServerPlayer p) dev.frosthaven.ranchercompanion.mail.Mail.takeAll(p, a); }));
        /* the light list and the opened letter (0.13.2): optional; a game without them gets MailSync, bounded. The heavy mail
           self test leaves them out with -Drancher_companion.selftest.oldmail, to be a 0.13.1 game (client/SelfTestMailHeavy) */
        if (!Boolean.getBoolean("rancher_companion.selftest.oldmail")) {
            opt.playToClient(MailList.TYPE, MailList.CODEC, (m, ctx) -> ctx.enqueueWork(() -> onMailList.accept(m)));
            opt.playToClient(MailLetter.TYPE, MailLetter.CODEC, (m, ctx) -> ctx.enqueueWork(() -> onMailLetter.accept(m)));
        }
        opt.playToClient(MailRun.TYPE, MailRun.CODEC, (m, ctx) -> ctx.enqueueWork(() -> onMailRun.accept(m)));
        opt.playToClient(PlayerNames.TYPE, PlayerNames.CODEC, (m, ctx) -> ctx.enqueueWork(() -> onPlayerNames.accept(m)));
        opt.playToClient(MailFlag.TYPE, MailFlag.CODEC, (m, ctx) -> ctx.enqueueWork(() -> onMailFlag.accept(m)));
        /* the Drekki Adventure Board (0.13.0): optional both ways */
        opt.playToClient(BoardNet.BoardView.TYPE, BoardNet.BoardView.CODEC, (v, ctx) -> ctx.enqueueWork(() -> dev.frosthaven.ranchercompanion.adventure.BoardViews.onView.accept(v)));
        opt.playToServer(BoardNet.BoardAct.TYPE, BoardNet.BoardAct.CODEC, (a, ctx) -> ctx.enqueueWork(() -> { if (ctx.player() instanceof ServerPlayer p) dev.frosthaven.ranchercompanion.adventure.BoardViews.act(p, a); }));
        opt.playToClient(AdventureNotes.TYPE, AdventureNotes.CODEC, (m, ctx) -> ctx.enqueueWork(() -> onAdventureNotes.accept(m)));
        opt.playToClient(AdventureFacts.TYPE, AdventureFacts.CODEC, (m, ctx) -> ctx.enqueueWork(() -> onAdventureFacts.accept(m)));
        opt.playToClient(StableMentor.TYPE, StableMentor.CODEC, (m, ctx) -> ctx.enqueueWork(() -> onStableMentor.accept(m)));
        /* a decorative named grave's text (0.13.3): the window to the client, its text back; optional, so 0.13.2 games join */
        opt.playBidirectional(GraveText.TYPE, GraveText.CODEC, (m, ctx) -> ctx.enqueueWork(() -> {
            if (ctx.player() instanceof ServerPlayer p) dev.frosthaven.ranchercompanion.compat.minecolonies.graves.GraveEdit.receive(p, m);
            else onGraveText.accept(m);
        }));
        /* a decorative tombstone's message, typed in its screen */
        r.playToServer(TombMessage.TYPE, TombMessage.CODEC, (m, ctx) -> ctx.enqueueWork(() -> {
            if (ctx.player() instanceof ServerPlayer p) dev.frosthaven.ranchercompanion.block.TombstoneBlockEntity.editMessage(p, m.pos(), m.text());
        }));
        /* the open-backpack key on a drekki whose bag the player may open (owner, Manage, borrower): its bag, if it wears one and is within reach */
        r.playToServer(OpenBag.TYPE, OpenBag.CODEC, (o, ctx) -> ctx.enqueueWork(() -> {
            if (ctx.player() instanceof ServerPlayer p && p.level().getEntity(o.entityId()) instanceof dev.frosthaven.ranchercompanion.entity.DrekkiEntity d
                && dev.frosthaven.ranchercompanion.ranch.Access.mayBag(p, d) && p.distanceToSqr(d) <= 64 && d.bagStorage() != null) dev.frosthaven.ranchercompanion.entity.BagMenu.open(p, d);
        }));
    }

    // ---- the server's handlers (the GameTests call these: the packet path without the network) ----

    public static void onAction(ServerPlayer p, HatcheryAction a) { if (p.blockPosition().closerThan(a.pos(), 8)) Ranch.act(p, a.pos(), a.kind(), a.id(), a.other(), a.trait()); }

    public static void onEdit(ServerPlayer p, HatcheryEdit a) { if (p.blockPosition().closerThan(a.pos(), 8)) dev.frosthaven.ranchercompanion.ranch.Sites.edit(p, a); }

    public static void onGrantEdit(ServerPlayer p, GrantEdit a) { if (p.blockPosition().closerThan(a.pos(), 8)) dev.frosthaven.ranchercompanion.ranch.GrantEdits.apply(p, a); }

    public static void onMail(ServerPlayer p, MailAct a) { dev.frosthaven.ranchercompanion.mail.Mail.act(p, a); }

    public static void onLend(ServerPlayer p, LendAct a) { dev.frosthaven.ranchercompanion.ranch.Lends.apply(p, a); }

    public static void handleColonyAct(ServerPlayer p, ColonyAct a) { if (p.blockPosition().closerThan(a.hut(), 12)) onColonyAct.accept(p, a); }
}
