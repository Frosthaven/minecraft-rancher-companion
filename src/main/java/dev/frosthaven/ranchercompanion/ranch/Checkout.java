package dev.frosthaven.ranchercompanion.ranch;

import dev.frosthaven.ranchercompanion.RancherCompanion;
import dev.frosthaven.ranchercompanion.block.HatcheryBlockEntity;
import dev.frosthaven.ranchercompanion.entity.DrekkiEntity;
import dev.frosthaven.ranchercompanion.item.DrekkiData;
import dev.frosthaven.ranchercompanion.item.DrekkiItems;
import dev.frosthaven.ranchercompanion.look.Astral;
import dev.frosthaven.ranchercompanion.look.Incubation;
import dev.frosthaven.ranchercompanion.look.Lineage;
import dev.frosthaven.ranchercompanion.ranch.Roster.Entry;
import dev.frosthaven.ranchercompanion.ranch.Roster.Where;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

/** Checking drekki out and in, release, Return home, recall (spec, Checkout; Owner decides how far access goes). Who may
 *  do each is asked here; where a held drekki may be filed is ranch/Keep. Split from Ranch. */
public final class Checkout {
    private Checkout() {}

    /** the owner's checked-out drekki leaves the world (or its carrier) and is returned as data, or null when it cannot be */
    private static Entry pullOut(ServerPlayer p) {
        Roster r = Ranch.roster(p.server);
        Entry out = r.out(p.getUUID());
        if (out == null) return null;
        if (out.where == Where.CARRIED) {
            /* the carrier need not be at hand (lost, given away): the roster brings the drekki home, and that carrier,
               wherever it is, no longer matches */
            ItemStack c = Carriers.carrierOf(p, out);
            if (c != null) Carriers.clearCarrier(c);
        } else {
            DrekkiEntity d = Ranch.live(out.id);
            if (d != null) { r.snapshot(out, Ranch.save(d)); d.discard(); }
        }
        return out;
    }

    static void checkOut(ServerPlayer p, BlockPos pos, UUID id) {
        Roster r = Ranch.roster(p.server);
        ServerLevel level = p.serverLevel();
        GlobalPos home = Roster.at(level, pos);
        Entry e = r.get(id);
        if (e == null || !Access.owner(p, e.owner)) return;
        if (e.where == Where.HOME && !e.livesAt(home)) { Ranch.msg(p, "checkout.elsewhere"); return; }
        if (e.where == Where.OUT || e.where == Where.CARRIED) return;
        /* No hatchery: it must be given one first (Transfer here), then it checks out from there (Shane, 2026-11-28) */
        if (e.where == Where.NONE) { Ranch.msg(p, "checkout.no_hatchery", Ranch.label(e.save)); return; }
        if (Mentors.mentoring(p.server, e)) { Ranch.msg(p, "checkout.mentoring", Ranch.label(e.save)); return; }  /* it mentors: Cancel first */
        long now = Roster.now(p.server);
        if (e.breeding(now)) { Ranch.msg(p, "checkout.breeding", Ranch.label(e.save)); return; }  /* breeding, then resting after it: it stays home */
        int rest = e.restDays(now);
        if (rest > 0) { Ranch.msg(p, "checkout.resting", Ranch.label(e.save), rest); return; }
        Entry prev = r.out(p.getUUID());
        Ground g = new Ground(level);
        if (prev != null) {  /* a swap: the one out comes home here first (spec, Swaps) */
            if (g.place(pos, Math.max(1, prev.save.getInt("Stage"))) == null) { Ranch.msg(p, "no_room"); return; }
            if (pullOut(p) == null) return;
            r.move(prev, Where.HOME, home);
            DrekkiEntity back = Ranch.spawn(level, prev, g.place(pos, Math.max(1, prev.save.getInt("Stage"))), pos);
            if (back != null) Ranch.add(level, back);
        }
        DrekkiEntity d = Ranch.live(e.id);
        if (e.where == Where.WORK && d != null) { r.snapshot(e, Ranch.save(d)); d.discard(); d = null; }  /* off its job, to its owner */
        r.move(e, Where.OUT, null);
        if (d != null && d.level() == level) d.bind(p.getUUID(), e.id, null);
        else {
            if (d != null) d.discard();
            BlockPos at = g.place(pos, Math.max(1, e.save.getInt("Stage")));
            DrekkiEntity n = Ranch.spawn(level, e, at != null ? at : p.blockPosition(), null);
            if (n != null) Ranch.add(level, n);
        }
        Ranch.msg(p, "checkout.done", Ranch.label(e.save));
    }

    static void checkIn(ServerPlayer p, BlockPos pos) {
        Roster r = Ranch.roster(p.server);
        ServerLevel level = p.serverLevel();
        GlobalPos home = Roster.at(level, pos);
        Entry out = r.out(p.getUUID());
        if (out == null) return;
        if (r.at(home).size() >= HatcheryBlockEntity.CAP) { Ranch.msg(p, "hatchery.full"); return; }
        BlockPos at = new Ground(level).place(pos, Math.max(1, out.save.getInt("Stage")));
        if (at == null) { Ranch.msg(p, "no_room"); return; }
        DrekkiEntity d = out.where == Where.OUT ? Ranch.live(out.id) : null;
        if (d != null && d.level() == level) {
            d.bind(p.getUUID(), out.id, pos);
            d.moveTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5, d.getYRot(), 0);
            d.getNavigation().stop();
            r.move(out, Where.HOME, home);
            r.snapshot(out, Ranch.save(d));
        } else {
            if (pullOut(p) == null) return;
            r.move(out, Where.HOME, home);
            DrekkiEntity n = Ranch.spawn(level, out, at, pos);
            if (n != null) Ranch.add(level, n);
        }
        Ranch.msg(p, "checkin.done", Ranch.label(out.save));
    }

    /** released to the wild: it poofs on the spot and drops its hat; its record is gone (spec, Pup release) */
    static void release(ServerPlayer p, UUID id) {
        Roster r = Ranch.roster(p.server);
        Entry e = r.get(id);
        if (e == null || !Access.owner(p, e.owner)) return;
        Component name = Ranch.label(e.save);
        int hat = e.save.getInt("Hat");
        DrekkiEntity d = Ranch.live(id);
        if (d != null) {
            hat = d.hat();
            ServerLevel l = (ServerLevel) d.level();
            Ranch.poof(l, d.getX(), d.getY(), d.getZ());
            if (hat > 0) d.spawnAtLocation(DrekkiItems.hatStack(hat));
            d.discard();
        } else {
            if (e.where == Where.CARRIED) { ItemStack c = Carriers.carrierOf(p, e); if (c != null) Carriers.clearCarrier(c); }
            if (hat > 0) p.getInventory().placeItemBackInInventory(DrekkiItems.hatStack(hat));
        }
        r.remove(id);
        Ranch.forgetLive(id);
        dev.frosthaven.ranchercompanion.trait.Traits.changed();
        Ranch.msg(p, "release.done", name);
    }

    /** the drekki screen's Return home (Shane, 2026-11-28): any of the owner's drekki that is not at home (with them, in a
     *  carrier, employed) goes back to its hatchery (its base), off its job first; with no hatchery, to No hatchery. A full
     *  hatchery takes it not. syncHatchery puts it in the world there once that ground is loaded */
    public static boolean returnHome(ServerPlayer p, DrekkiEntity d) {
        Entry e = d.drekkiId() == null ? null : Ranch.roster(p.server).get(d.drekkiId());
        return e != null && Access.owner(p, e.owner) && sendHome(p, e);  /* calling back: owner only */
    }

    static boolean sendHome(ServerPlayer p, Entry e) {
        Roster r = Ranch.roster(p.server);
        if (e.where != Where.OUT && e.where != Where.CARRIED && e.where != Where.WORK) return false;
        GlobalPos to = e.base;
        if (to != null && r.at(to).size() >= HatcheryBlockEntity.CAP) { Ranch.msg(p, "hatchery.full"); return false; }
        DrekkiEntity d = Ranch.live(e.id);
        if (e.where == Where.WORK) {  /* off its job (a colony job is released by the roster's move): the train's schedule back to its owner, off its seat */
            if (!ColonyRules.colonyRole(e.role)) Seats.get().returnTools(p, e.workplace != null ? e.workplace : d != null ? Seats.get().workplace(d) : null, d != null ? d.getUUID() : null);
            if (d != null) { if (d.isPassenger()) d.stopRiding(); d.setJob(0); d.goHere = null; }
        }
        if (e.where == Where.CARRIED) { ItemStack c = Carriers.carrierOf(p, e); if (c != null) Carriers.clearCarrier(c); }
        if (d != null) { d.setWildHome(null); r.snapshot(e, Ranch.save(d)); Ranch.poof((ServerLevel) d.level(), d.getX(), d.getY(), d.getZ()); d.discard(); }  /* home: no longer its old stable's */
        r.move(e, to != null ? Where.HOME : Where.NONE, to);
        if (to != null) Ranch.msg(p, "home.sent", Ranch.label(e.save), dev.frosthaven.ranchercompanion.ranch.Sites.hatcheryName(p.server, to));
        else Ranch.msg(p, "home.none", Ranch.label(e.save));
        return true;
    }

    /** the drekki screen's Check out on one at its hatchery: the one out (if any) goes home to its own hatchery first,
     *  then this one comes along (as the hatchery's Check out, with its rest and breeding rules) */
    public static void checkOutHere(ServerPlayer p, DrekkiEntity d) {
        Roster r = Ranch.roster(p.server);
        Entry e = d.drekkiId() == null ? null : r.get(d.drekkiId());
        if (e == null || !Access.owner(p, e.owner) || e.where != Where.HOME || e.home == null) return;
        if (!e.home.dimension().equals(p.level().dimension())) return;
        Entry prev = r.out(p.getUUID());
        if (prev != null && prev != e && !sendHome(p, prev)) return;
        checkOut(p, e.home.pos(), e.id);
    }

    /** the hatchery screen's Check in on an employed drekki: off its job, home here */
    static boolean recall(ServerPlayer p, BlockPos pos, UUID id) {
        Roster r = Ranch.roster(p.server);
        Entry e = r.get(id);
        if (e == null || !Access.owner(p, e.owner) || e.where != Where.WORK) return false;
        ServerLevel level = p.serverLevel();
        GlobalPos home = Roster.at(level, pos);
        if (r.at(home).size() >= HatcheryBlockEntity.CAP) { Ranch.msg(p, "hatchery.full"); return true; }
        BlockPos at = new Ground(level).place(pos, Math.max(1, e.save.getInt("Stage")));
        if (at == null) { Ranch.msg(p, "no_room"); return true; }
        DrekkiEntity d = Ranch.live(e.id);
        if (!ColonyRules.colonyRole(e.role)) {
            java.util.UUID work = e.workplace != null ? e.workplace : d != null ? Seats.get().workplace(d) : null;
            Seats.get().returnTools(p, work, d != null ? d.getUUID() : e.save.hasUUID("UUID") ? e.save.getUUID("UUID") : null);
        }
        if (d != null) { r.snapshot(e, Ranch.save(d)); d.discard(); }
        r.move(e, Where.HOME, home);
        DrekkiEntity n = Ranch.spawn(level, e, at, pos);
        if (n != null) Ranch.add(level, n);
        Ranch.msg(p, "checkin.done", Ranch.label(e.save));
        return true;
    }

}
