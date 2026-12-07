package dev.frosthaven.ranchercompanion.ranch;

import dev.frosthaven.ranchercompanion.entity.DrekkiEntity;
import dev.frosthaven.ranchercompanion.ranch.Roster.Entry;
import dev.frosthaven.ranchercompanion.ranch.Roster.Where;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;

/**
 * A checked-out drekki with the player it is out with (spec, Checkout; Stay and follow; Go here): its owner, or its
 * holder (a grantee's Take out, a Lend; ranch/Keep). It comes back next to them on the events that part them, keepUp is
 * the net under those, and Stay, Follow and the whistle keep the roster's stay spot. Every lookup here is by the player
 * it is with (Roster.out), never by its owner. Split from Ranch (Owner decides how far access goes).
 */
public final class Follow {
    private Follow() {}

    /* a checked-out drekki comes back next to its owner on the events that part them: login, respawn, a dimension
       change, leaving spectator mode, and its chunk unloading while the owner is online. keepUp is the net under them */
    public static void onLogin(net.neoforged.neoforge.event.entity.player.PlayerEvent.PlayerLoggedInEvent ev) { if (ev.getEntity() instanceof ServerPlayer p) { bringBack(p); Tombs.onLogin(p); Notices.onLogin(p); } }
    public static void onRespawn(net.neoforged.neoforge.event.entity.player.PlayerEvent.PlayerRespawnEvent ev) { if (ev.getEntity() instanceof ServerPlayer p) { bringBack(p); Notices.handOver(p); } }
    public static void onDimension(net.neoforged.neoforge.event.entity.player.PlayerEvent.PlayerChangedDimensionEvent ev) { if (ev.getEntity() instanceof ServerPlayer p) follow(p); }

    /** the owner joins a level: their checked-out drekki comes along when it is loaded in another one. Some portal mods
     *  move the player without the game's dimension change event (Immersive Portals, inside the Haven pack's Aeronautics,
     *  moved an owner to the Nether and left the drekki behind, 2026-11-20), but every move into a level goes through
     *  ServerLevel.addPlayer, which posts this event. After the current work: the player is not in the level yet */
    public static void onPlayerJoinLevel(net.neoforged.neoforge.event.entity.EntityJoinLevelEvent ev) {
        if (!(ev.getEntity() instanceof ServerPlayer p) || ev.getLevel().isClientSide()) return;
        Ranch.later(p.server, () -> follow(p));
        /* once more a second later: a portal mod can add the player to the level before it sets their position there
           (Immersive Portals did), and the drekki then lands at the old coordinates, out of reach */
        RECHECK.put(p.getUUID(), p.server.getTickCount() + 20);
    }

    /** owners to look at once more after joining a level: the server tick that is due */
    private static final Map<UUID, Integer> RECHECK = new HashMap<>();

    public static void onServerTick(net.neoforged.neoforge.event.tick.ServerTickEvent.Post ev) {
        if (!ARRIVALS.isEmpty()) {
            int tick = ev.getServer().getTickCount();
            ARRIVALS.entrySet().removeIf(en -> arrive(ev.getServer(), en.getKey(), en.getValue(), tick));
        }
        if (!DUE.isEmpty()) {
            int tick = ev.getServer().getTickCount();
            List<Runnable> run = new ArrayList<>();
            DUE.removeIf(en -> { if (en.getKey() > tick) return false; run.add(en.getValue()); return true; });
            run.forEach(Runnable::run);
        }
        /* not on the GameTest server: it keeps every finished test's mock owner online, and their drekki went with the test */
        if (ev.getServer().getTickCount() % 20 == 10) Keep.recheck(ev.getServer());  /* a Take out that ended (a rank lost, a grant changed) */
        if (ev.getServer().getTickCount() % 20 == 0 && !(ev.getServer() instanceof net.minecraft.gametest.framework.GameTestServer))
            for (ServerPlayer p : List.copyOf(ev.getServer().getPlayerList().getPlayers())) keepUp(p);
        if (RECHECK.isEmpty()) return;
        int now = ev.getServer().getTickCount();
        RECHECK.entrySet().removeIf(en -> {
            if (en.getValue() > now) return false;
            ServerPlayer p = ev.getServer().getPlayerList().getPlayer(en.getKey());
            if (p != null) {
                bringBack(p);  /* next to them when far, in whatever level they are in */
                Entry out = Ranch.roster(p.server).out(p.getUUID());
                DrekkiEntity d = out == null ? null : Ranch.live(out.id);
                if (d != null) dev.frosthaven.ranchercompanion.RancherCompanion.LOG.info("Drekki {} rechecked: at {} in {}, owner at {} in {}", out.id,
                    d.blockPosition().toShortString(), d.level().dimension().location(), p.blockPosition().toShortString(), p.level().dimension().location());
            }
            return true;
        });
    }

    /** the owner's checked-out drekki, when it is loaded in another level, brought to them */
    public static void follow(ServerPlayer p) {
        Entry out = Ranch.roster(p.server).out(p.getUUID());
        if (out == null || out.where != Where.OUT) return;
        DrekkiEntity d = Ranch.live(out.id);
        if (d == null || d.level() == p.level() || out.stay != null) return;
        if (Aboard.on(p)) { Ranch.roster(p.server).snapshot(out, Ranch.save(d)); d.discard(); return; }  /* through a portal on a train: data until the ride's end */
        /* it leaves the level it was in now, and waits as data for a spot its owner walks over here (arrive) */
        Ranch.roster(p.server).snapshot(out, Ranch.save(d));
        d.discard();
        ARRIVALS.put(p.getUUID(), new Arrival(p.level().dimension(), p.position(), p.server.getTickCount()));
        dev.frosthaven.ranchercompanion.Debug.log("server: {} arrived in {} at {}; the drekki waits for a spot they walk over", p.getName().getString(),
            p.level().dimension().location(), p.blockPosition().toShortString());
    }

    /** an owner who just changed level. Their drekki appears on a spot they stood on after it, once they are 2 blocks
     *  past that spot: wherever a player walked is a good place to stand, on the right side of any portal, in the open,
     *  in their path. Spots picked around the owner landed in the portal's frame, behind it and out of sight
     *  (2026-11-21). An owner who does not walk (stands still, falls, flies) gets it the old way after 3 seconds */
    private static final class Arrival {
        final net.minecraft.resources.ResourceKey<Level> level; final net.minecraft.world.phys.Vec3 from; final int tick;
        net.minecraft.world.phys.Vec3 step;
        Arrival(net.minecraft.resources.ResourceKey<Level> level, net.minecraft.world.phys.Vec3 from, int tick) { this.level = level; this.from = from; this.tick = tick; }
    }
    static final Map<UUID, Arrival> ARRIVALS = new HashMap<>();
    public static final int ARRIVE_WAIT = 60;

    /** one waiting owner, each tick while they wait; true when done with them */
    private static boolean arrive(MinecraftServer s, UUID id, Arrival a, int now) {
        ServerPlayer p = s.getPlayerList().getPlayer(id);
        if (p == null) return true;
        Entry out = Ranch.roster(s).out(id);
        if (out == null || out.where != Where.OUT || out.stay != null || Ranch.live(out.id) != null || !p.isAlive() || p.isSpectator()
            || p.level().dimension() != a.level || now - a.tick > ARRIVE_WAIT || Aboard.on(p)) {
            Ranch.later(s, () -> bringBack(p));  /* the old way, whatever still applies */
            return true;
        }
        if (a.step == null) {
            if (p.onGround() && Math.hypot(p.getX() - a.from.x, p.getZ() - a.from.z) >= 1.5) a.step = p.position();
            return false;
        }
        if (p.position().distanceToSqr(a.step) < 2 * 2) return false;
        DrekkiEntity n = Ranch.spawn(p.serverLevel(), out, BlockPos.containing(a.step), null);
        if (n == null) return true;
        n.moveTo(a.step.x, a.step.y, a.step.z, p.getYRot(), 0);
        if (!p.level().noCollision(n)) { Ranch.later(s, () -> bringBack(p)); return true; }  /* a taller drekki under a low ceiling */
        Ranch.add(p.serverLevel(), n);
        dev.frosthaven.ranchercompanion.RancherCompanion.LOG.info("Drekki {} brought to {} in {} at {}, where they walked (owner at {})", out.id, p.getName().getString(),
            p.level().dimension().location(), n.blockPosition().toShortString(), p.blockPosition().toShortString());
        return true;
    }
    /** fires before the mode changes: look again on the next tick */
    public static void onGameMode(net.neoforged.neoforge.event.entity.player.PlayerEvent.PlayerChangeGameModeEvent ev) {
        if (ev.getEntity() instanceof ServerPlayer p) Ranch.later(p.server, () -> bringBack(p));
    }


    /** the owner's checked-out drekki (not in a carrier) beside them: kept when near, moved when far in the same level,
     *  otherwise saved and spawned again next to them */
    public static void bringBack(ServerPlayer p) {
        /* the game mode itself, not isSpectator(): the same for a real player, and true of GameTest's mock player too */
        if (!p.isAlive() || p.gameMode.getGameModeForPlayer() == net.minecraft.world.level.GameType.SPECTATOR || p.hasDisconnected()) return;
        Roster r = Ranch.roster(p.server);
        Entry out = r.out(p.getUUID());
        if (out == null || out.where != Where.OUT) return;
        if (out.stay != null) { STAYS.put(p.getUUID(), out.stay); place(p.server, out); return; }  /* told to stay: at its spot, not with them */
        if (ARRIVALS.containsKey(p.getUUID())) return;  /* it waits for a spot its owner walks over */
        if (Aboard.on(p)) return;  /* riding a Create contraption: it waits for the ride's end (Aboard) */
        DrekkiEntity d = Ranch.live(out.id);
        if (d != null && d.level() == p.level()) {
            if (d.distanceTo(p) > dev.frosthaven.ranchercompanion.entity.DrekkiGoals.CATCH_UP && d.goHere == null && !d.held() && d.ordered == null) d.teleportNear(p);  /* sent off by Go here: not pulled back meanwhile */
            return;
        }
        if (d != null) { r.snapshot(out, Ranch.save(d)); d.discard(); }
        DrekkiEntity n = Ranch.spawn(p.serverLevel(), out, p.blockPosition(), null);
        if (n == null) return;
        /* no spot by an owner in the air (flying, gliding, falling): it stays data until they are near ground, and
           keepUp looks again each second. Spawned in the air it only fell, and was left behind again */
        if (!n.teleportNear(p) && airborne(p)) return;
        Ranch.add(p.serverLevel(), n);
    }

    /** nothing to stand on within 4 blocks under them (or their mount), and not in a liquid */
    private static boolean airborne(ServerPlayer p) {
        Entity v = p.getRootVehicle();
        return !v.isInLiquid() && p.level().noCollision(v, v.getBoundingBox().expandTowards(0, -4, 0));
    }

    /** blocks from its owner past which a follower is looked for by keepUp: twice the catch-up, so its own goal goes first */
    public static final double LOST = dev.frosthaven.ranchercompanion.entity.DrekkiGoals.CATCH_UP * 2;

    /** once a second for each owner online: a follower out of reach comes back. The events do not cover every way to
     *  lose one: a catch-up that found no spot (the owner in the air, the chunks around them not loaded yet) left it
     *  in a chunk that stopped ticking, where its goal no longer runs, and when that chunk unloaded no event followed
     *  (Shane, 2026-11-23: lost when flying far and fast, only the whistle brought it back) */
    public static void keepUp(ServerPlayer p) {
        Entry out = Ranch.roster(p.server).out(p.getUUID());
        if (out == null || out.where != Where.OUT || out.stay != null || ARRIVALS.containsKey(p.getUUID())) return;
        if (Aboard.hold(p, Ranch.roster(p.server), out)) return;  /* riding a Create contraption: it waits for the ride's end */
        DrekkiEntity d = Ranch.live(out.id);
        if (d != null && d.level() == p.level() && d.distanceToSqr(p) <= LOST * LOST) return;
        bringBack(p);
    }

    // ---- stay and follow (spec, Stay and follow) ----

    /** the owners online whose checked-out drekki stays, and where: a loading chunk looks here */
    static final Map<UUID, GlobalPos> STAYS = new HashMap<>();
    /** within this of its owner a drekki is with them: the whistle and the screen toggle it; beyond, they call it first */
    static final double WITH = 30;
    /** called by the whistle from within this, it walks to its owner when a path reaches them */
    static final double CALL_WALK = 20;

    /** a staying drekki stands at its spot while that chunk is loaded and its owner is online; otherwise it is data */
    static void place(MinecraftServer s, Entry out) {
        if (out.stay == null || out.where != Where.OUT || Ranch.live(out.id) != null || s.getPlayerList().getPlayer(out.keeper()) == null) return;
        ServerLevel level = s.getLevel(out.stay.dimension());
        if (level == null || !level.isLoaded(out.stay.pos())) return;
        DrekkiEntity n = Ranch.spawn(level, out, out.stay.pos(), null);
        if (n == null) return;
        n.setStaying(true);
        Ranch.add(level, n);
        Seats.Seat seat = Seats.get().at(level, out.stay.pos());  /* sent to a seat (Go here): it sits there again */
        if (seat != null && seat.free()) seat.sit(n);
    }

    /** the chunk of a stay spot loads: its drekki is put there next tick, unless the chunk brings its own copy first */
    public static void onChunkLoad(net.neoforged.neoforge.event.level.ChunkEvent.Load ev) {
        if (STAYS.isEmpty() || !(ev.getLevel() instanceof ServerLevel level)) return;
        var cp = ev.getChunk().getPos();
        for (var en : STAYS.entrySet()) {
            GlobalPos g = en.getValue();
            if (!g.dimension().equals(level.dimension()) || g.pos().getX() >> 4 != cp.x || g.pos().getZ() >> 4 != cp.z) continue;
            UUID owner = en.getKey();
            MinecraftServer s = level.getServer();
            Ranch.later(s, () -> { Entry out = Ranch.roster(s).out(owner); if (out != null) place(s, out); });
        }
    }

    /** the whistle: a drekki with its owner changes between staying and following; one that is not comes to them and follows */
    public static boolean whistle(ServerPlayer p) {
        Entry out = Ranch.roster(p.server).out(p.getUUID());
        /* in a fight the whistle always calls it (never Stay), and the fight is off until 2 seconds after it is with
           its owner (Shane, 2026-11-23: in Aggressive or Reactive it stayed in the fight after a whistle, and died) */
        DrekkiEntity d = out == null ? null : Ranch.live(out.id);
        if (d != null && !d.ghost() && dev.frosthaven.ranchercompanion.combat.CombatGoals.inFight(d)) {
            setStay(p, false, true);
            d.callOff();
            return false;
        }
        return setStay(p, out != null && out.stay == null, true);
    }

    public static boolean setStay(ServerPlayer p, boolean stay) { return setStay(p, stay, false); }

    /** work for a later tick (the whistle's second note): the tick it is due, and what to do */
    private static final List<Map.Entry<Integer, Runnable>> DUE = new ArrayList<>();
    public static void after(MinecraftServer s, int ticks, Runnable r) { DUE.add(Map.entry(s.getTickCount() + ticks, r)); }

    /** the screen's Stay and Follow, and the whistle. Stay holds only for a drekki with its owner (loaded, the same
     *  level, within 30 blocks); otherwise this calls it to them, following. call (the whistle): following, it jumps to
     *  them from wherever it is, near too. Returns whether it stays now */
    static boolean setStay(ServerPlayer p, boolean stay, boolean call) {
        Roster r = Ranch.roster(p.server);
        Entry out = r.out(p.getUUID());
        if (out == null || out.where != Where.OUT) { Ranch.msg(p, "stay.none"); return false; }
        DrekkiEntity d = Ranch.live(out.id);
        if (d != null && d.ghost()) { Ranch.msg(p, "stay.none"); return false; }
        stay &= d != null && d.level() == p.level() && d.distanceToSqr(p) <= WITH * WITH;
        if (stay) {
            r.stay(out, Roster.at(d.level(), d.blockPosition()));
            STAYS.put(p.getUUID(), out.stay);
            d.setStaying(true);
            d.disengage();  /* a stay command ends its fights (decided 2026-11-22) */
        } else {
            r.stay(out, null);
            STAYS.remove(p.getUUID());
            ARRIVALS.remove(p.getUUID());  /* called: it comes now */
            if (d != null) { d.setStaying(false); d.goHere = null; d.setWildHome(null); if (d.isPassenger()) d.stopRiding(); }  /* off its seat or train (or its old stable), to follow */
            if (call && d != null && d.level() == p.level()) {
                /* the whistle: it walks over when it can. It jumps to them only from more than 20 blocks or with no
                   way to walk there */
                var path = d.distanceToSqr(p) > CALL_WALK * CALL_WALK ? null : d.getNavigation().createPath(p, 1);
                if (path == null || !path.canReach()) {
                    d.teleportNear(p);
                    if (d.distanceToSqr(p) > 8 * 8) d.jumpTo(p.position());  /* no safe spot around them (they fly): onto their own, unless that is in lava or fire */
                }
            } else bringBack(p);
        }
        Component who = out.save.contains("CustomName") ? Ranch.label(out.save) : Component.translatable("drekki.rancher_companion.yours");
        Ranch.msg(p, stay ? "stay.on" : "stay.off", who);
        return stay;
    }

    // ---- go here (spec, Go here): entity/GoHere sends it, these keep the roster in step ----

    /** the owner's checked-out drekki when it is live with them (the same level, no ghost), else null */
    public static DrekkiEntity withOwner(ServerPlayer p) {
        Entry out = Ranch.roster(p.server).out(p.getUUID());
        DrekkiEntity d = out == null || out.where != Where.OUT ? null : Ranch.live(out.id);
        return d != null && !d.ghost() && d.level() == p.level() ? d : null;
    }

    /** the whistle's call: it comes to its owner and follows (from another level or an unloaded chunk too) */
    public static void call(ServerPlayer p) { setStay(p, false, true); }

    /** on its way somewhere: it stays nowhere and follows nobody until it gets there */
    public static void leaveStay(DrekkiEntity d) {
        Entry out = d.keeper() == null ? null : Ranch.roster(d.getServer()).out(d.keeper());
        if (out != null && out.stay != null) Ranch.roster(d.getServer()).stay(out, null);
        if (d.keeper() != null) { STAYS.remove(d.keeper()); ARRIVALS.remove(d.keeper()); }
        d.setStaying(false);
    }

    /** a rider gets off a drekki told to Stay: its Stay spot is where it stands now, so after a relog or a chunk reload it is
     *  there and not back where it was told to Stay (review finding 7; spec, Stay and follow). Runs last, only for a
     *  dismount nothing cancelled */
    public static void onDismount(net.neoforged.neoforge.event.entity.EntityMountEvent ev) {
        if (ev.isMounting() || !(ev.getEntityBeingMounted() instanceof DrekkiEntity d) || d.level().isClientSide || !d.isStaying()) return;
        Entry out = d.keeper() == null || d.drekkiId() == null ? null : Ranch.roster(d.getServer()).out(d.keeper());
        if (out == null || out.where != Where.OUT || out.stay == null || !out.id.equals(d.drekkiId())) return;
        Ranch.roster(d.getServer()).stay(out, Roster.at(d.level(), d.blockPosition()));
        STAYS.put(d.keeper(), out.stay);
    }

    /** it got where it was sent (or rides a seat that moves): it stays here, the roster keeps the spot */
    public static void stayHere(DrekkiEntity d) {
        Entry out = d.keeper() == null ? null : Ranch.roster(d.getServer()).out(d.keeper());
        if (out == null || out.where != Where.OUT) return;
        Ranch.roster(d.getServer()).stay(out, Roster.at(d.level(), d.blockPosition()));
        STAYS.put(d.keeper(), out.stay);
        d.setStaying(true);
        d.disengage();
    }

}
