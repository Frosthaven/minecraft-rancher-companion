package dev.frosthaven.ranchercompanion.ranch;

import dev.frosthaven.ranchercompanion.RancherCompanion;
import dev.frosthaven.ranchercompanion.block.HatcheryBlockEntity;
import dev.frosthaven.ranchercompanion.entity.DrekkiEntity;
import dev.frosthaven.ranchercompanion.item.CarrierItem;
import dev.frosthaven.ranchercompanion.item.DrekkiData;
import dev.frosthaven.ranchercompanion.item.DrekkiItems;
import dev.frosthaven.ranchercompanion.look.Astral;
import dev.frosthaven.ranchercompanion.look.Incubation;
import dev.frosthaven.ranchercompanion.look.Lineage;
import dev.frosthaven.ranchercompanion.net.HatcheryView;
import dev.frosthaven.ranchercompanion.ranch.Roster.Entry;
import dev.frosthaven.ranchercompanion.ranch.Roster.Where;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * The server's side of owning drekki (spec, Checkout and Pup release): hatching, checking in and out, carriers,
 * releasing, and keeping each drekki in the world exactly once. The {@link Roster} is the truth; a live entity that
 * disagrees with it (a stale copy from a chunk, a released or carried drekki) is removed when it joins a level.
 */
public final class Ranch {
    private Ranch() {}

    /** the live entity of each drekki, by roster id */
    private static final Map<UUID, DrekkiEntity> LIVE = new HashMap<>();

    public static Roster roster(MinecraftServer s) { return Roster.get(s); }

    /** every live drekki, for the effects that look around them */
    /** the live entity of a drekki by roster id, or null */
    public static DrekkiEntity liveOf(UUID id) { return live(id); }

    public static java.util.Collection<DrekkiEntity> lives() { return java.util.Collections.unmodifiableCollection(LIVE.values()); }

    /** the other drekki of its base hatchery (spec, Mood: Kinship) */
    public static int kin(MinecraftServer s, UUID id) {
        Entry e = roster(s).get(id);
        return e == null ? 0 : roster(s).kin(e);
    }

    static void msg(Player p, String key, Object... args) {
        p.displayClientMessage(Component.translatable("message.rancher_companion." + key, args), true);
    }

    static DrekkiEntity live(UUID id) {
        DrekkiEntity d = LIVE.get(id);
        return d != null && !d.isRemoved() ? d : null;
    }

    /** "Pip", or the bloodline for an unnamed one (spec, Pup release: Names) */
    public static Component label(CompoundTag save) {
        if (save.contains("CustomName")) {
            Component c = Component.Serializer.fromJson(save.getString("CustomName"), net.minecraft.core.RegistryAccess.EMPTY);
            if (c != null) return c;
        }
        return Component.literal(Lineage.of(save.getInt("Line")).name());
    }

    public static Component ownerName(DrekkiEntity d) {
        var server = d.level().getServer();
        if (server == null || d.owner() == null) return Component.literal("?");
        return server.getProfileCache() == null ? Component.literal("?")
            : Component.literal(server.getProfileCache().get(d.owner()).map(com.mojang.authlib.GameProfile::getName).orElse("?"));
    }

    public static CompoundTag save(DrekkiEntity d) {
        CompoundTag t = new CompoundTag();
        d.saveWithoutId(t);
        return t;
    }

    /** a name or hat change: keep the record in step */
    public static void touch(DrekkiEntity d) {
        if (d.level().isClientSide || d.drekkiId() == null) return;
        Entry e = roster(d.level().getServer()).get(d.drekkiId());
        if (e != null) roster(d.level().getServer()).snapshot(e, save(d));
    }

    /** a new entity from a record, bound to its owner, at a spot (not yet added to the level) */
    static DrekkiEntity spawn(ServerLevel level, Entry e, BlockPos at, BlockPos home) {
        DrekkiEntity d = RancherCompanion.DREKKI.get().create(level);
        if (d == null) return null;
        d.load(e.save);
        d.setUUID(UUID.randomUUID());
        d.bind(e.owner, e.id, home);
        Keep.bindDeal(level.getServer(), d, e);  /* out with a holder: it follows them, the screens say so */
        d.moveTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5, level.random.nextFloat() * 360, 0);
        d.setHealth(Math.max(d.getHealth(), 1));
        return d;
    }

    /** a drekki on a footprint trail appears at its walk's print (trail/TrailWalks) */
    public static DrekkiEntity placeWalker(ServerLevel level, Entry e, BlockPos at) {
        DrekkiEntity d = spawn(level, e, at, e.home.pos());
        if (d != null) add(level, d);
        return d;
    }

    /** a drekki at a job comes back into the world at a spot (a mail courier back from its trip; MailCourier) */
    public static DrekkiEntity placeAt(ServerLevel level, Entry e, BlockPos at) {
        DrekkiEntity d = spawn(level, e, at, null);
        if (d != null) add(level, d);
        return d;
    }

    static void add(ServerLevel level, DrekkiEntity d) {
        LIVE.put(d.drekkiId(), d);
        dev.frosthaven.ranchercompanion.trait.Traits.changed();
        level.addFreshEntity(d);
    }

    static void poofAt(DrekkiEntity d) { poof((ServerLevel) d.level(), d.getX(), d.getY(), d.getZ()); }
    public static void say(Player p, String key, Object... args) { msg(p, key, args); }

    public static void poof(ServerLevel level, double x, double y, double z) {
        level.sendParticles(ParticleTypes.POOF, x, y + 0.3, z, 12, 0.25, 0.25, 0.25, 0.02);
        level.playSound(null, x, y, z, SoundEvents.CHICKEN_EGG, SoundSource.NEUTRAL, 0.8f, 1.2f);
    }

    // ---- the hatchery ----

    /** the hatchery for a player's click or screen: its owner's, or a player the owner granted anything there or at No
     *  hatchery (spec, Permissions: they see its screen; each action asks for its own group) */
    static HatcheryBlockEntity hatchery(ServerPlayer p, BlockPos pos) {
        if (!(p.level().getBlockEntity(pos) instanceof HatcheryBlockEntity be)) return null;
        if (be.owner() == null) {
            /* a builder's hatchery in a Drekki Stable before the stable settled: the stable claims it, nobody else */
            if (Stables.inStable.test(p.level(), pos)) { msg(p, "stable.not_settled"); return null; }
            be.claim(p.getUUID());  /* a hatchery placed before 0.3.0 has no owner: the first user claims it */
        }
        if (!mayView(p, be)) {
            msg(p, "hatchery.not_yours", GrantEdits.name(p.server, be.owner()));
            return null;
        }
        return be;
    }

    /** the opening rule of a hatchery's screen, without a message: its owner, or a group here or at No hatchery */
    public static boolean mayView(Player p, HatcheryBlockEntity be) {
        if (be.owner() == null || Access.owner(p, be.owner()) || p.getServer() == null) return true;
        GlobalPos here = Roster.at(p.level(), be.getBlockPos());
        /* a Drekki Stable's: a player with any group by rank, or with drekki of their own filed there (Part 2) */
        if (Stables.shared.test(here)) return Access.any(p.getServer(), p.getUUID(), be.owner(), here)
            || roster(p.getServer()).of(p.getUUID()).stream().anyMatch(e -> here.equals(e.home) || here.equals(e.base));
        return Access.any(p.getServer(), p.getUUID(), be.owner(), here) || Access.any(p.getServer(), p.getUUID(), be.owner(), null);
    }

    /** a Drekki Stable's hatchery (shared by its colony: each player's own drekki, rank for the rest) */
    static boolean shared(HatcheryBlockEntity be) { return Stables.shared(be.getLevel(), be.getBlockPos()); }

    /** a group at this hatchery, else the action bar says whose it is and what is missing */
    static boolean allowed(ServerPlayer p, HatcheryBlockEntity be, Access.Group g) {
        if (Access.may(p, be.owner(), Roster.at(p.level(), be.getBlockPos()), g)) return true;
        denied(p, be.owner(), g);
        return false;
    }

    /** a stable's breeding pair is its owner's to cancel */
    static boolean pairAllowed(ServerPlayer p, HatcheryBlockEntity be) {
        Entry a = be.breedA() == null ? null : roster(p.server).get(be.breedA());
        if (a != null && Access.may(p, a, Access.Group.BREED)) return true;
        if (a != null) denied(p, a.owner, Access.Group.BREED);
        return false;
    }

    /** taking or hatching the nest's egg: its owner's (a drekki-level Manage; Part 2 review, finding 6) */
    static boolean eggAllowed(ServerPlayer p, HatcheryBlockEntity be) {
        if (Access.mayEgg(p, be.eggOwner(), Roster.at(p.level(), be.getBlockPos()))) return true;
        denied(p, be.eggOwner(), Access.Group.MANAGE);
        return false;
    }

    /** "Ask <owner> for <group> here" on the action bar */
    public static void denied(ServerPlayer p, UUID owner, Access.Group g) {
        msg(p, "access.denied", GrantEdits.name(p.server, owner), Component.translatable("screen.rancher_companion.access." + g.name().toLowerCase(java.util.Locale.ROOT)));
    }


    /** a real player's game that takes this packet: not a fake player (a Create deployer, a test's), whose connection has
     *  no channel to ask (asking threw), nor a game without the mod's channel */
    public static boolean takes(ServerPlayer p, net.minecraft.network.protocol.common.custom.CustomPacketPayload.Type<?> type) {
        return !(p instanceof net.neoforged.neoforge.common.util.FakePlayer) && p.connection != null && p.connection.hasChannel(type);
    }

    /** the screen's view to a player whose client has the mod's channel (a GameTest's mock player has none): a refresh
     *  while its hatchery screen is open, else the screen opens */
    static void send(ServerPlayer p, HatcheryBlockEntity be) {
        if (!takes(p, HatcheryView.TYPE)) return;
        HatcheryView v = HatcheryView.of(p, be);
        if (p.containerMenu instanceof dev.frosthaven.ranchercompanion.block.HatcheryMenu m && m.pos.equals(be.getBlockPos())) PacketDistributor.sendToPlayer(p, v);
        else dev.frosthaven.ranchercompanion.block.HatcheryMenu.open(p, be.getBlockPos(), v);
        Sites.sendList(p, be);
        GrantEdits.modes(p, be, v.rows());
    }

    /** GameTests: mock players whose screens open as the server keeps them (their connection takes no payloads): the
     *  menu is put on the player after the same checks, with no packet */
    public static final java.util.Set<UUID> TEST_SCREENS = java.util.concurrent.ConcurrentHashMap.newKeySet();

    /** a click on the hatchery (or on a drekki that lives there): the screen opens fresh */
    public static void openHatchery(ServerPlayer p, BlockPos pos) {
        HatcheryBlockEntity be = hatchery(p, pos);
        if (be != null && TEST_SCREENS.contains(p.getUUID())) { p.containerMenu = new dev.frosthaven.ranchercompanion.block.HatcheryMenu(1, p.getInventory(), pos, null); return; }
        if (be == null || !takes(p, HatcheryView.TYPE)) return;
        if (Access.owner(p, be.owner())) GrantEdits.prune(p);  /* players left with nothing ticked leave the list */
        HatcheryView v = HatcheryView.of(p, be);
        dev.frosthaven.ranchercompanion.block.HatcheryMenu.open(p, pos, v);
        Sites.sendList(p, be);
        GrantEdits.modes(p, be, v.rows());
        dev.frosthaven.ranchercompanion.mail.Mail.sendNames(p);  /* Add player's suggestions (PermissionsWindow) */
    }

    /** a change made without the player's click (a breeding laid its egg): refresh their screen when it shows this hatchery */
    public static void refreshFor(ServerPlayer p, BlockPos pos) {
        if (p.containerMenu instanceof dev.frosthaven.ranchercompanion.block.HatcheryMenu m && m.pos.equals(pos)
            && p.level().getBlockEntity(pos) instanceof HatcheryBlockEntity be && takes(p, HatcheryView.TYPE)) {
            HatcheryView v = HatcheryView.of(p, be);
            PacketDistributor.sendToPlayer(p, v);
            Sites.sendList(p, be);
            GrantEdits.modes(p, be, v.rows());
        }
    }

    /** after a change: the open screen refreshes, else it opens */
    static void refresh(ServerPlayer p, BlockPos pos) {
        HatcheryBlockEntity be = hatchery(p, pos);
        if (be != null) send(p, be);
    }

    /** a broken hatchery: its drekki leave the world and go to No hatchery, kept as data (spec, Checkout) */
    public static void hatcheryBroken(ServerLevel level, BlockPos pos) {
        Roster r = roster(level.getServer());
        GlobalPos home = Roster.at(level, pos);
        for (Entry e : r.at(home)) if (e.breedUntil != 0) r.endBreeding(e, true);  /* a breeding ends with its hatchery */
        for (Entry e : r.at(home)) {
            DrekkiEntity d = live(e.id);
            if (d != null) { r.snapshot(e, save(d)); poof(level, d.getX(), d.getY(), d.getZ()); d.discard(); }
        }
        /* a Drekki Stable's hatchery: the colony jobs of drekki based there end now (orphan clears their base, and a job
           with no base reads as one from before the stables, kept forever: Part 2 review, findings 2 and 3) */
        if (Stables.shared.test(home))
            for (Entry e : java.util.List.copyOf(r.inColonies())) if (home.equals(e.base))
                Jobs.dismissFromColony(level.getServer(), e, Component.translatable("message.rancher_companion.colony.stable_gone.ended", label(e.save)));
        r.orphan(home);
        Hatcheries.get(level.getServer()).remove(home);
        HatcheryGone.relink(level, pos, home);  /* its troughs take a new link now, not on their 5 s check */
    }

    /**
     * The player's drekki filed at a hatchery (home or base) whose block is gone are handled as if it broke: to "No
     * hatchery" (Shane, 2026-11-26: Carry On picked a hatchery up without breaking it; its drekki stayed "At Drekki
     * Hatchery" at the old spot and the moved hatchery showed 0/20). Only loaded spots are checked: an unloaded one waits.
     */
    public static void lostHatcheries(ServerPlayer p) {
        Roster r = roster(p.server);
        java.util.Set<GlobalPos> gone = new java.util.HashSet<>();
        for (Entry e : r.of(p.getUUID()))
            for (GlobalPos g : new GlobalPos[] {e.where == Roster.Where.HOME ? e.home : null, e.base}) {
                if (g == null || gone.contains(g)) continue;
                ServerLevel level = p.server.getLevel(g.dimension());
                if (level == null || !level.isLoaded(g.pos())) continue;
                if (!(level.getBlockState(g.pos()).getBlock() instanceof dev.frosthaven.ranchercompanion.block.HatcheryBlock)) gone.add(g);
            }
        for (GlobalPos g : gone) {
            RancherCompanion.LOG.info("[hatchery] the hatchery at {} {} is gone: its drekki go to No hatchery", g.dimension().location(), g.pos().toShortString());
            hatcheryBroken(p.server.getLevel(g.dimension()), g.pos());
        }
    }

    /** every few seconds: put back any of this hatchery's drekki that are missing (spec, Spawning) */
    public static void syncHatchery(ServerLevel level, BlockPos pos) {
        Roster r = roster(level.getServer());
        var walks = dev.frosthaven.ranchercompanion.trail.TrailWalks.get(level.getServer());
        for (Entry e : r.at(Roster.at(level, pos))) {
            if (live(e.id) != null || walks.of(e.id) != null) continue;  /* one out on a trail appears where its walk is */
            if (e.offWorld()) continue;  /* kept off the world by the roster's eye (Hidden) */
            int stage = e.save.getInt("Stage");
            BlockPos at = new Ground(level).place(pos, Math.max(1, stage));
            if (at == null) continue;  /* no room: it waits as data */
            DrekkiEntity d = spawn(level, e, at, pos);
            if (d != null) add(level, d);
        }
    }

    // ---- the screen's actions ----

    public enum Action { CHECK_OUT, CHECK_IN, RELEASE, HATCH, PAIR, CANCEL_PAIR }

    public static void act(ServerPlayer p, BlockPos pos, Action a, UUID id) { act(p, pos, a, id, null, ""); }

    public static void act(ServerPlayer p, BlockPos pos, Action a, UUID id, UUID other) { act(p, pos, a, id, other, ""); }

    public static void act(ServerPlayer p, BlockPos pos, Action a, UUID id, UUID other, String trait) {
        HatcheryBlockEntity be = hatchery(p, pos);
        if (be == null) return;
        switch (a) {
            /* at a Drekki Stable Breed is asked of the pair's two drekki only: their owner's (Part 2 review, finding 6) */
            case PAIR -> { if (shared(be) || allowed(p, be, Access.Group.BREED)) Pairing.pair(p, pos, be, id, other, trait); }
            case CANCEL_PAIR -> { if (shared(be) ? pairAllowed(p, be) : allowed(p, be, Access.Group.BREED)) Pairing.cancel(p, pos, be); }
            /* each asks of the drekki itself (spec, Owner decides how far access goes): check out its owner or Take out;
               check in where Keep.mayFile allows it; release its owner or Owner rights */
            case CHECK_OUT -> Checkout.checkOut(p, pos, id);
            case CHECK_IN -> { if (id == null || !Checkout.recall(p, pos, id)) Checkout.checkIn(p, pos, be.owner()); }
            case RELEASE -> Checkout.release(p, id);
            case HATCH -> { Nest.hatch(p, pos); return; }
        }
        send(p, be);
    }

    // ---- keeping each drekki in the world once ----

    /** a drekki entity joins a level: kept only when the roster says it belongs there and no other copy is live */
    public static void onJoin(net.neoforged.neoforge.event.entity.EntityJoinLevelEvent ev) {
        if (ev.getLevel().isClientSide || !(ev.getEntity() instanceof DrekkiEntity d) || !d.owned()) return;
        Entry e = roster(ev.getLevel().getServer()).get(d.drekkiId());
        DrekkiEntity other = live(d.drekkiId());
        boolean ok = e != null && (other == null || other == d)
            && ((e.where == Where.OUT || e.where == Where.WORK) && d.isOut() || (e.where == Where.HOME || e.where == Where.TOMB) && !d.isOut() && e.home != null
                && e.home.pos().equals(d.home()) && e.home.dimension().equals(ev.getLevel().dimension()));  /* TOMB: a risen ghost at its tombstone */
        /* a checked-out copy a chunk loads (not one this class just made): never while its owner is offline, it left
           with them; one told to stay only at its stay spot, an older spot's copy is stale */
        if (ok && other != d && e.where == Where.OUT) {
            MinecraftServer s = ev.getLevel().getServer();
            if (s.getPlayerList().getPlayer(e.keeper()) == null) ok = false;
            else if (e.stay != null && !(e.stay.dimension().equals(ev.getLevel().dimension()) && e.stay.pos().distSqr(d.blockPosition()) <= 16 * 16)) {
                ok = false;
                later(s, () -> Follow.place(s, e));
            }
        }
        /* a drekki out on a trail as a record: it appears at its walk's print, never from a chunk's old copy */
        var walk = ok ? dev.frosthaven.ranchercompanion.trail.TrailWalks.get(ev.getLevel().getServer()).of(d.drekkiId()) : null;
        if (walk != null && !walk.live) ok = false;
        /* a colony drekki's copy anywhere in its colony's level: its load is on its record, never on the entity, so an
           older copy duplicates nothing; one live copy at a time (above) */
        if (ok && e.offWorld()) ok = false;  /* hidden at its hatchery (Hidden): a chunk's old copy stays out */
        if (ok && other != d && e.where == Where.WORK && ColonyRules.colonyRole(e.role) && (e.post == null || !e.post.dimension().equals(ev.getLevel().dimension()))) ok = false;
        /* a mail courier away on a trip is only its record: a chunk's old copy never comes back early (spec, Mail) */
        if (ok && e.where == Where.WORK && e.role == dev.frosthaven.ranchercompanion.mail.MailCourier.ROLE && dev.frosthaven.ranchercompanion.mail.MailCourier.away(ev.getLevel().getServer(), e)) ok = false;
        if (ok && dev.frosthaven.ranchercompanion.adventure.Adventures.away(e)) ok = false;  /* away on a quest: only its record, never a chunk's old copy */
        if (!ok) { dev.frosthaven.ranchercompanion.Debug.log("server: refused a copy, {} (roster {}, live copy {})", dev.frosthaven.ranchercompanion.Debug.of(d), e == null ? "none" : e.where, other != null); ev.setCanceled(true); return; }
        d.setStaying(e.stay != null);
        d.setJob(e.where == Where.WORK ? e.role : 0);
        if (e.where == Where.WORK && ColonyRules.colonyRole(e.role)) d.setColonyWork();
        /* a copy saved before 0.11.0 takes its record's ranks at once (the record was rolled at load), before any tick:
           an unloaded chunk's copy must never write a rank-less save back, nor breed without ranks */
        if (d.life.ranks == null) {
            d.life.ranks = dev.frosthaven.ranchercompanion.life.Ranks.valid(e.save.getCompound("Life").getIntArray("ranks"));
            if (e.save.getCompound("Life").getBoolean("rareBlood")) d.life.rareBlood = true;  /* the record's flag with its ranks */
            if (d.life.ranks != null) d.ranksChanged();  /* its max health and speed from the copied ranks, not the old save's (rc2 upgrade test) */
        }
        LIVE.put(d.drekkiId(), d);
        dev.frosthaven.ranchercompanion.trait.Traits.changed();
    }

    public static void onLeave(net.neoforged.neoforge.event.entity.EntityLeaveLevelEvent ev) {
        if (ev.getLevel().isClientSide || !(ev.getEntity() instanceof DrekkiEntity d) || !d.owned()) return;
        if (LIVE.get(d.drekkiId()) != d) return;
        var walk = dev.frosthaven.ranchercompanion.trail.TrailWalks.get(d.getServer()).of(d.drekkiId());
        if (walk != null && walk.live && !d.isOut()) {
            /* on a trail: ground that stops ticking makes it a record that walks on; an unload already saved it */
            if (d.getRemovalReason() == null) {
                later(d.getServer(), () -> { if (LIVE.get(d.drekkiId()) == d && !((ServerLevel) d.level()).isPositionEntityTicking(d.blockPosition()))
                    dev.frosthaven.ranchercompanion.trail.TrailWalks.get(d.getServer()).toRecord(d); });
                return;
            }
            if (d.getRemovalReason() != Entity.RemovalReason.KILLED) walk.live = false;
        }
        ServerPlayer owner = d.isOut() && d.keeper() != null ? d.getServer().getPlayerList().getPlayer(d.keeper()) : null;  /* the player it is out with */
        if (d.getRemovalReason() == null) {
            /* no removal: its chunk stopped ticking but stays loaded (the owner went far; a chunk loader holds it). It is
               still this drekki's one copy, so it stays live and is moved to its owner; forgetting it here made a
               second copy when the owner came back */
            if (owner != null) later(owner.server, () -> Follow.bringBack(owner));
            return;
        }
        LIVE.remove(d.drekkiId());
        dev.frosthaven.ranchercompanion.trait.Traits.changed();
        if (d.getRemovalReason() == Entity.RemovalReason.UNLOADED_TO_CHUNK || d.getRemovalReason() == Entity.RemovalReason.UNLOADED_WITH_PLAYER) {
            touch(d);
            /* a checked-out drekki left behind in a chunk that unloaded: back to its owner, once the unload is done */
            if (owner != null) later(owner.server, () -> Follow.bringBack(owner));
        }
    }

    static void forgetLive(UUID id) { LIVE.remove(id); dev.frosthaven.ranchercompanion.trait.Traits.changed(); dev.frosthaven.ranchercompanion.life.Feeding.forget(id); }

    /** a player leaves: the checked-out drekki leaves with them, kept as data */
    public static void onLogout(net.neoforged.neoforge.event.entity.player.PlayerEvent.PlayerLoggedOutEvent ev) {
        if (!(ev.getEntity() instanceof ServerPlayer p)) return;
        Roster r = roster(p.server);
        if (Keep.onLogout(p)) { Aboard.forget(p.getUUID()); return; }  /* borrowed, or taken out without Owner rights: home */
        Entry out = r.out(p.getUUID());
        if (out == null || out.where != Where.OUT) return;
        DrekkiEntity d = live(out.id);
        if (d != null) { r.snapshot(out, save(d)); d.discard(); }
        Follow.STAYS.remove(p.getUUID());
        Follow.ARRIVALS.remove(p.getUUID());
        Aboard.forget(p.getUUID());
    }

    /** an abandoned stable's stray fed its diet (Shane, 2026-11-28): it becomes the feeder's, out with them but told to stay
     *  at its old stable, which it keeps wandering; its home is No hatchery (no base) until they give it one (Return home,
     *  then Transfer here at a hatchery; or Follow and Check in). The drekki they had out goes home to its own hatchery first */
    public static void tameWild(ServerPlayer p, DrekkiEntity d, ItemStack food) {
        if (d.owned() || d.wildHome() == null) return;
        Roster r = roster(p.server);
        Entry prev = r.out(p.getUUID());
        if (prev != null && !Checkout.sendHome(p, prev)) return;
        dev.frosthaven.ranchercompanion.life.Vitals.eat(d, food, true);
        if (!p.getAbilities().instabuild) food.shrink(1);
        UUID id = UUID.randomUUID();
        d.bind(p.getUUID(), id, null);
        d.setWildHome(d.wildHome());  /* tamed: no longer wild to clients, still wandering */
        Entry e = r.add(id, p.getUUID(), save(d), Where.OUT, null);
        LIVE.put(id, d);
        dev.frosthaven.ranchercompanion.trait.Traits.changed();
        r.stay(e, Roster.at(d.level(), d.blockPosition()));
        Follow.STAYS.put(p.getUUID(), e.stay);
        d.setStaying(true);
        ((ServerLevel) d.level()).sendParticles(net.minecraft.core.particles.ParticleTypes.HEART, d.getX(), d.getY() + d.getBbHeight(), d.getZ(), 8, 0.4, 0.3, 0.4, 0.02);
        /* in chat, green (Shane, 2026-11-28): it shows in the hatchery's roster (No hatchery) from now on */
        p.sendSystemMessage(Component.translatable("message.rancher_companion.tame.done", label(e.save)).withStyle(net.minecraft.ChatFormatting.GREEN));
    }

    public static void tell(ServerPlayer p, String key, DrekkiEntity d) {
        Entry out = d != null && d.drekkiId() != null ? roster(p.server).get(d.drekkiId()) : roster(p.server).out(p.getUUID());
        Component who = out != null && out.save.contains("CustomName") ? label(out.save) : Component.translatable("drekki.rancher_companion.yours");
        msg(p, key, who);
    }

    /** the world saves: every live drekki's state goes to the roster first, so the roster saved with it is current */
    public static void onSave(net.neoforged.neoforge.event.level.LevelEvent.Save ev) {
        if (!(ev.getLevel() instanceof ServerLevel l) || l != l.getServer().overworld()) return;
        for (DrekkiEntity d : List.copyOf(LIVE.values())) if (!d.isRemoved()) touch(d);
    }

    /** runs r after the current work: server.execute runs at once when called on the server thread, which is too soon
     *  in an unload or before a game mode applies; tell always queues */
    static void later(MinecraftServer s, Runnable r) { s.tell(new net.minecraft.server.TickTask(s.getTickCount(), r)); }

    public static void onStopped(net.neoforged.neoforge.event.server.ServerStoppedEvent ev) { LIVE.clear(); }
}
