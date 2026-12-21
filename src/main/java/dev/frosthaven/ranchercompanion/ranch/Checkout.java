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
import net.minecraft.server.MinecraftServer;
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

    /** the drekki out with this player leaves the world (or its carrier) and is returned as data, or null when there is none */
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

    /** the hatchery's owner at a spot (its block, else the saved copy) */
    static UUID ownerAt(MinecraftServer s, GlobalPos at) {
        HatcheryBlockEntity be = Sites.loaded(s, at);
        Hatcheries.Site site = Hatcheries.get(s).get(at);
        return be != null ? be.owner() : site != null ? site.owner : null;
    }

    /** Check out: its owner, or a player with Take out on it (then it is out with them, still its owner's) */
    static void checkOut(ServerPlayer p, BlockPos pos, UUID id) {
        Roster r = Ranch.roster(p.server);
        ServerLevel level = p.serverLevel();
        GlobalPos home = Roster.at(level, pos);
        Entry e = r.get(id);
        if (e == null) return;
        if (!Keep.takeOut(p, e)) { Ranch.denied(p, e.owner, Access.Group.TAKE_OUT); return; }
        if (e.where == Where.HOME && !e.livesAt(home)) { Ranch.msg(p, "checkout.elsewhere"); return; }
        if (e.where == Where.OUT || e.where == Where.CARRIED) return;
        /* No hatchery: it must be given one first (Transfer here), then it checks out from there (Shane, 2026-11-28) */
        if (e.where == Where.NONE) { Ranch.msg(p, "checkout.no_hatchery", Ranch.label(e.save)); return; }
        if (e.where == Where.TOMB) return;
        if (e.where == Where.WORK && e.role == dev.frosthaven.ranchercompanion.mail.MailCourier.ROLE) { Ranch.msg(p, "mail.courier_busy", Ranch.label(e.save)); return; }  /* tied to its mailbox (spec, Mail) */
        if (dev.frosthaven.ranchercompanion.adventure.Adventures.away(e)) { Ranch.msg(p, "adventure.away", Ranch.label(e.save)); return; }  /* on a quest: recall it (the whole party) first */
        if (Mentors.mentoring(p.server, e)) { Ranch.msg(p, "checkout.mentoring", Ranch.label(e.save)); return; }  /* it mentors: Cancel first */
        long now = Roster.now(p.server);
        if (e.breeding(now)) { Ranch.msg(p, "checkout.breeding", Ranch.label(e.save)); return; }  /* breeding, then resting after it: it stays home */
        int rest = e.restDays(now);
        if (rest > 0) { Ranch.msg(p, "checkout.resting", Ranch.label(e.save), rest); return; }
        Entry prev = r.out(p.getUUID());
        Ground g = new Ground(level);
        if (prev != null) {
            if (Keep.mayFile(p, prev, home, ownerAt(p.server, home))) {  /* a swap: the one out comes home here first (spec, Swaps) */
                if (g.place(pos, Math.max(1, prev.save.getInt("Stage"))) == null) { Ranch.msg(p, "no_room"); return; }
                if (r.at(home).size() >= HatcheryBlockEntity.CAP && !e.livesAt(home)) { Ranch.msg(p, "hatchery.full"); return; }
                if (pullOut(p) == null) return;
                r.move(prev, Where.HOME, home);
                DrekkiEntity back = Ranch.spawn(level, prev, g.place(pos, Math.max(1, prev.save.getInt("Stage"))), pos);
                if (back != null) Ranch.add(level, back);
            } else if (prev.holder != null) Keep.goHome(p.server, prev, "swapped");  /* another owner's that may not live here: to its own home */
            else if (!sendHome(p, prev)) return;
        }
        DrekkiEntity d = Ranch.live(e.id);
        if (e.where == Where.WORK && d != null) { r.snapshot(e, Ranch.save(d)); d.discard(); d = null; }  /* off its job, to the player */
        r.move(e, Where.OUT, null);
        r.hold(e, p.getUUID(), false);  /* its owner's own: no holder */
        if (d != null && d.level() == level) { d.bind(e.owner, e.id, null); Keep.bindDeal(p.server, d, e); }
        else {
            if (d != null) d.discard();
            BlockPos at = g.place(pos, Math.max(1, e.save.getInt("Stage")));
            DrekkiEntity n = Ranch.spawn(level, e, at != null ? at : p.blockPosition(), null);
            if (n != null) Ranch.add(level, n);
        }
        Ranch.msg(p, "checkout.done", Ranch.label(e.save));
    }

    /** Check in: the drekki out with this player comes to live at this hatchery, where Keep.mayFile allows it */
    static void checkIn(ServerPlayer p, BlockPos pos, UUID hatcheryOwner) {
        Roster r = Ranch.roster(p.server);
        ServerLevel level = p.serverLevel();
        GlobalPos home = Roster.at(level, pos);
        Entry out = r.out(p.getUUID());
        if (out == null) return;
        if (!Keep.mayFile(p, out, home, hatcheryOwner)) { Keep.refuse(p, out); return; }
        if (r.at(home).size() >= HatcheryBlockEntity.CAP) { Ranch.msg(p, "hatchery.full"); return; }
        BlockPos at = new Ground(level).place(pos, Math.max(1, out.save.getInt("Stage")));
        if (at == null) { Ranch.msg(p, "no_room"); return; }
        DrekkiEntity d = out.where == Where.OUT ? Ranch.live(out.id) : null;
        if (d != null && d.level() == level) {
            d.bind(out.owner, out.id, pos);
            d.moveTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5, d.getYRot(), 0);
            d.getNavigation().stop();
            r.move(out, Where.HOME, home);
            Keep.bindDeal(p.server, d, out);
            r.snapshot(out, Ranch.save(d));
        } else {
            if (pullOut(p) == null) return;
            r.move(out, Where.HOME, home);
            DrekkiEntity n = Ranch.spawn(level, out, at, pos);
            if (n != null) Ranch.add(level, n);
        }
        Ranch.msg(p, "checkin.done", Ranch.label(out.save));
    }

    /** released to the wild: its owner or Owner rights. It poofs on the spot; every piece of gear it wears goes to the
     *  player who released it (Shane, 2026-12-11; before 0.11.8 only the hat came back, the rest was lost); its record is gone */
    static void release(ServerPlayer p, UUID id) {
        Roster r = Ranch.roster(p.server);
        Entry e = r.get(id);
        if (e == null) return;
        if (!Keep.ownerRights(p, e)) { Ranch.denied(p, e.owner, Access.Group.OWNER); return; }
        if (dev.frosthaven.ranchercompanion.adventure.Adventures.away(e)) { Ranch.msg(p, "adventure.away", Ranch.label(e.save)); return; }  /* on a quest: it is not here to release */
        Component name = Ranch.label(e.save);
        boolean ghost = Pairing.ghost(e);  /* asked of its live entity, before it is discarded */
        DrekkiEntity d = Ranch.live(id);
        List<ItemStack> gear = gear(d != null ? Ranch.save(d) : e.save, p.registryAccess());
        if (d != null) {
            Ranch.poof((ServerLevel) d.level(), d.getX(), d.getY(), d.getZ());
            d.discard();
        } else {
            ServerPlayer keeper = p.server.getPlayerList().getPlayer(e.keeper());
            if (e.where == Where.CARRIED && keeper != null) { ItemStack c = Carriers.carrierOf(keeper, e); if (c != null) Carriers.clearCarrier(c); }
        }
        /* into the releaser's inventory, at their feet when it is full (the hat's way before). A Drekki Stable's issued
           gear is not handed over: the job's end below (Roster.remove, leaveColony) sends it back to its hut (IssuedGear) */
        for (ItemStack g : gear) if (!dev.frosthaven.ranchercompanion.entity.DrekkiMenu.issued(g)) p.getInventory().placeItemBackInInventory(g);
        UUID owner = e.owner;
        r.remove(id);
        Ranch.forgetLive(id);
        dev.frosthaven.ranchercompanion.mail.Repopulation.released(p.server, owner, ghost);  /* the Benefactor's count (0.11.6) */
        dev.frosthaven.ranchercompanion.trait.Traits.changed();
        Ranch.msg(p, "release.done", name);
        if (!owner.equals(p.getUUID())) Notices.tell(p.server, owner, Component.translatable("message.rancher_companion.release.by", name, p.getGameProfile().getName()));
    }

    /** everything a drekki wears, from its save: the hat, the barding, the bag (what is in it lives on the bag item:
     *  its own storage, or Sophisticated Backpacks' by the item's id) and the saddle */
    static List<ItemStack> gear(net.minecraft.nbt.CompoundTag save, net.minecraft.core.HolderLookup.Provider reg) {
        List<ItemStack> out = new java.util.ArrayList<>();
        if (save.getInt("Hat") > 0) out.add(DrekkiItems.hatStack(save.getInt("Hat")));
        for (String k : new String[] {"BardingItem", "Accessory", "Saddle"})
            if (save.contains(k)) { ItemStack s = ItemStack.parseOptional(reg, save.getCompound(k)); if (!s.isEmpty()) out.add(s); }
        return out;
    }

    /** the drekki screen's Return home (Shane, 2026-11-28): any drekki that is not at home (out, in a carrier, employed)
     *  goes back to its hatchery (its base), off its job first; with no hatchery, to No hatchery. Its owner, Take out on
     *  it, or the player it is out with (a borrower's Send back). One out with a holder comes home by Keep.goHome. A full
     *  hatchery takes it not. syncHatchery puts it in the world there once that ground is loaded */
    public static boolean returnHome(ServerPlayer p, DrekkiEntity d) {
        Entry e = d.drekkiId() == null ? null : Ranch.roster(p.server).get(d.drekkiId());
        if (e == null) return false;
        boolean keeper = p.getUUID().equals(e.holder);
        /* a loan ends by its owner, its Manage lender or its borrower (Take out alone does not end one) */
        if (!keeper && (e.lent ? !Keep.mayEndLoan(p, e) : !Keep.takeOut(p, e))) { Ranch.denied(p, e.owner, e.lent ? Access.Group.MANAGE : Access.Group.TAKE_OUT); return false; }
        if (e.holder != null) { Keep.goHome(p.server, e, keeper ? "sent_back" : "called_back"); return true; }
        return sendHome(p, e);
    }

    static boolean sendHome(ServerPlayer p, Entry e) {
        Roster r = Ranch.roster(p.server);
        if (e.where != Where.OUT && e.where != Where.CARRIED && e.where != Where.WORK) return false;
        if (dev.frosthaven.ranchercompanion.adventure.Adventures.away(e)) return false;  /* a quest ends only by its time or a recall (Returns) */
        GlobalPos to = e.base;
        if (to != null && r.at(to).size() >= HatcheryBlockEntity.CAP) { Ranch.msg(p, "hatchery.full"); return false; }
        DrekkiEntity d = Ranch.live(e.id);
        if (e.where == Where.WORK) {  /* off its job (a colony job is released by the roster's move): the train's schedule back to its owner, off its seat */
            if (!ColonyRules.colonyRole(e.role)) Seats.get().returnTools(p, e.workplace != null ? e.workplace : d != null ? Seats.get().workplace(d) : null, d != null ? d.getUUID() : null);
            if (d != null) { if (d.isPassenger()) d.stopRiding(); d.setJob(0); d.goHere = null; }
        }
        ServerPlayer keeper = p.server.getPlayerList().getPlayer(e.keeper());
        if (e.where == Where.CARRIED && keeper != null) { ItemStack c = Carriers.carrierOf(keeper, e); if (c != null) Carriers.clearCarrier(c); }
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
        if (e == null || e.where != Where.HOME || e.home == null) return;
        if (!Keep.takeOut(p, e)) { Ranch.denied(p, e.owner, Access.Group.TAKE_OUT); return; }
        if (!e.home.dimension().equals(p.level().dimension())) return;
        Entry prev = r.out(p.getUUID());
        if (prev != null && prev != e) {
            if (prev.holder != null) Keep.goHome(p.server, prev, "swapped");
            else if (!sendHome(p, prev)) return;
        }
        checkOut(p, e.home.pos(), e.id);
    }

    /** the hatchery screen's Check in on an employed drekki: off its job, home here (Take out on it, and Keep.mayFile).
     *  Returns false for a drekki that is not employed */
    static boolean recall(ServerPlayer p, BlockPos pos, UUID id) {
        Roster r = Ranch.roster(p.server);
        Entry e = r.get(id);
        if (e == null || e.where != Where.WORK) return false;
        ServerLevel level = p.serverLevel();
        GlobalPos home = Roster.at(level, pos);
        if (!Keep.takeOut(p, e)) { Ranch.denied(p, e.owner, Access.Group.TAKE_OUT); return true; }
        /* on a quest: the whole party comes home now and the quest ends (Returns.recall), to their own hatchery */
        if (dev.frosthaven.ranchercompanion.adventure.Adventures.away(e)) { dev.frosthaven.ranchercompanion.adventure.Returns.recall(p.server, e); Ranch.msg(p, "adventure.recall_done", Ranch.label(e.save)); return true; }
        if (!Keep.mayFile(p, e, home, ownerAt(p.server, home))) { Keep.refuse(p, e); return true; }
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
