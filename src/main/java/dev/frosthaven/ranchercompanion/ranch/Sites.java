package dev.frosthaven.ranchercompanion.ranch;

import dev.frosthaven.ranchercompanion.block.HatcheryBlock;
import dev.frosthaven.ranchercompanion.block.HatcheryBlockEntity;
import dev.frosthaven.ranchercompanion.block.HatcheryMenu;
import dev.frosthaven.ranchercompanion.entity.DrekkiEntity;
import dev.frosthaven.ranchercompanion.item.DrekkiData;
import dev.frosthaven.ranchercompanion.look.Incubation;
import dev.frosthaven.ranchercompanion.net.HatcheryEdit;
import dev.frosthaven.ranchercompanion.net.HatcherySites;
import dev.frosthaven.ranchercompanion.net.HatcheryView;
import dev.frosthaven.ranchercompanion.ranch.Roster.Entry;
import dev.frosthaven.ranchercompanion.ranch.Roster.Where;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * The hatchery screen's picker (spec, Checkout: the hatchery picker; Shane, 2026-11-28): the places a player's drekki
 * are filed under, each with its own Roster and Breeding tabs. A place is a hatchery (the one the screen is open at,
 * the player's other hatcheries, any hatchery one of their drekki lives at) or No hatchery. A drekki at home is filed
 * under its hatchery; one out, carried, employed or a ghost under its base hatchery (a ghost under a hatchery within
 * reach of its tombstone first, where it can pair); anything else under No hatchery. Another place's nest and
 * breeding are shown, not used: its drekki come here with Transfer here, which stops at this hatchery's cap. Names:
 * any drekki of the player's, and any hatchery of theirs (or unowned), "" clears one.
 */
public final class Sites {
    private Sites() {}

    /** the places of one player's picker, worked out for one view */
    static final class Listing {
        final GlobalPos here;
        /** this hatchery first, then the others by name */
        final List<GlobalPos> hatcheries = new ArrayList<>();
        final Map<GlobalPos, Component> names = new HashMap<>();
        final Map<GlobalPos, Boolean> mine = new HashMap<>();
        /** each of the player's drekki's place; null: No hatchery */
        final Map<UUID, GlobalPos> placeOf = new HashMap<>();
        int none;

        Listing(GlobalPos here) { this.here = here; }

        Component title(GlobalPos at) {
            Component n = at == null ? null : names.get(at);
            return at == null ? Component.translatable("screen.rancher_companion.where.none") : n != null ? n : Component.translatable("block.rancher_companion.hatchery");
        }
    }

    /** a hatchery's name as players read it: its own, or "Drekki Hatchery" (from the saved copy when it is not loaded) */
    public static Component hatcheryName(MinecraftServer s, GlobalPos at) {
        HatcheryBlockEntity be = loaded(s, at);
        Hatcheries.Site site = Hatcheries.get(s).get(at);
        Component n = be != null ? be.name() : site != null ? site.name : null;
        return n != null ? n : Component.translatable("block.rancher_companion.hatchery");
    }

    /** a loaded hatchery's block entity, or null (unloaded, or gone) */
    static HatcheryBlockEntity loaded(MinecraftServer s, GlobalPos at) {
        ServerLevel l = s.getLevel(at.dimension());
        return l != null && l.isLoaded(at.pos()) && l.getBlockEntity(at.pos()) instanceof HatcheryBlockEntity be ? be : null;
    }

    /** a loaded spot that holds no hatchery any more (a gone one is not listed) */
    private static boolean gone(MinecraftServer s, GlobalPos at) {
        ServerLevel l = s.getLevel(at.dimension());
        if (l == null) return true;
        return l.isLoaded(at.pos()) && !(l.getBlockState(at.pos()).getBlock() instanceof HatcheryBlock);
    }

    /** whose drekki a hatchery's screen lists: its owner's (a granted player sees the owner's; spec, Permissions) */
    static UUID subject(ServerPlayer p, HatcheryBlockEntity be) {
        if (Stables.shared(be.getLevel(), be.getBlockPos())) return p.getUUID();  /* a Drekki Stable: each player's own drekki there (Part 2) */
        return be.owner() != null ? be.owner() : p.getUUID();
    }

    static Listing list(ServerPlayer p, GlobalPos here) { return list(p, p.getUUID(), here); }

    /** the subject's places as the viewer may see them: a granted player only the hatcheries (and No hatchery) where they
     *  hold a group, and the one the screen is open at */
    static Listing list(ServerPlayer p, UUID me, GlobalPos here) {
        MinecraftServer s = p.server;
        Roster r = Ranch.roster(s);
        Hatcheries h = Hatcheries.get(s);
        boolean guest = !p.getUUID().equals(me);
        List<Entry> mine = r.of(me);
        Set<GlobalPos> found = new LinkedHashSet<>();
        for (Hatcheries.Site site : h.all()) if (me.equals(site.owner)) found.add(site.pos);
        for (Entry e : mine) {
            if (e.where == Where.HOME && e.home != null) found.add(e.home);
            if (e.base != null) found.add(e.base);
        }
        found.remove(here);
        Listing L = new Listing(here);
        List<GlobalPos> others = new ArrayList<>();
        for (GlobalPos at : found) {
            if (gone(s, at)) { h.remove(at); continue; }
            others.add(at);
        }
        for (GlobalPos at : others) info(s, h, L, at, p.getUUID());
        info(s, h, L, here, p.getUUID());
        others.sort((a, b) -> L.title(a).getString().compareToIgnoreCase(L.title(b).getString()));
        Set<GlobalPos> all = new LinkedHashSet<>();
        all.add(here);
        all.addAll(others);
        if (guest) others.removeIf(at -> !Access.any(s, p.getUUID(), me, at));
        L.hatcheries.add(here);
        L.hatcheries.addAll(others);
        boolean none = !guest || Access.any(s, p.getUUID(), me, null);
        for (Entry e : mine) {
            GlobalPos at = placeOf(e, all);  /* filed against every hatchery: one at a hidden hatchery stays hidden */
            L.placeOf.put(e.id, at);
            if (at == null && none) L.none++;
        }
        return L;
    }

    private static void info(MinecraftServer s, Hatcheries h, Listing L, GlobalPos at, UUID me) {
        HatcheryBlockEntity be = loaded(s, at);
        Hatcheries.Site site = h.get(at);
        Component name = be != null ? be.name() : site != null ? site.name : null;
        UUID owner = be != null ? be.owner() : site != null ? site.owner : null;
        if (name != null) L.names.put(at, name);
        L.mine.put(at, owner == null || owner.equals(me));
    }

    /** where a drekki is filed, among the listed hatcheries; null: No hatchery */
    static GlobalPos placeOf(Entry e, Set<GlobalPos> listed) {
        if (e.where == Where.HOME) return e.home != null && listed.contains(e.home) ? e.home : null;
        if (e.where == Where.NONE) return null;
        if (e.where == Where.TOMB) for (GlobalPos at : listed) if (Pairing.here(e, at)) return at;
        return e.base != null && listed.contains(e.base) ? e.base : null;
    }

    /** the place the open screen shows: the menu's pick while it is still listed, else this hatchery; null: No hatchery */
    private static GlobalPos shown(ServerPlayer p, HatcheryBlockEntity be, Listing L) {
        HatcheryMenu m = p.containerMenu instanceof HatcheryMenu mm && mm.pos.equals(be.getBlockPos()) ? mm : null;
        if (m == null) return L.here;
        if (m.viewingNone && L.none > 0) return null;
        m.viewingNone = false;
        if (m.viewing != null && L.hatcheries.contains(m.viewing)) return m.viewing;
        m.viewing = null;
        return L.here;
    }

    /** drekki lists sort A to Z by the name they show (formatting codes and case ignored; an unnamed one by its coat's
     *  name), then by id so equal names keep one order (Shane, 2026-11-28) */
    public static final java.util.Comparator<HatcheryView.Row> BY_NAME = java.util.Comparator
        .comparing((HatcheryView.Row r) -> r.name().getString().toLowerCase(java.util.Locale.ROOT))
        .thenComparing(HatcheryView.Row::id);

    /** another owner's drekki is listed to a viewer that owner put on their own list with more than Care (a tier, a
     *  Friend with Care, sees the count only: review 3b, finding 7) */
    static boolean fromOwnList(ServerPlayer p, Entry o) {
        Grant g = Grants.get(p.server).of(o.owner, p.getUUID());
        return g != null && (g.groups & ~Access.Group.CARE.bit) != 0 && Access.anyOn(p, o);
    }

    /** the screen's view of the place it shows (HatcheryView.of) */
    public static HatcheryView view(ServerPlayer p, HatcheryBlockEntity be) {
        MinecraftServer s = p.server;
        GlobalPos here = Roster.at(p.level(), be.getBlockPos());
        UUID subject = subject(p, be);
        Listing L = list(p, subject, here);
        GlobalPos at = shown(p, be, L);
        Roster r = Ranch.roster(s);
        long now = Roster.now(s);
        List<HatcheryView.Row> rows = new ArrayList<>();
        List<Entry> listed = new ArrayList<>(r.of(subject));
        /* this hatchery also lists other owners' drekki that live or are based here and that the viewer may act on (a
           shared stable's members with each other's grants, a drekki moved here by Owner rights; spec, Owner decides
           how far access goes, rule 6) */
        if (here.equals(at)) for (Entry o : r.all()) if (!o.owner.equals(subject) && (here.equals(o.home) && o.where == Where.HOME || here.equals(o.base) && o.where != Where.HOME)
            && (p.getUUID().equals(o.owner) || p.getUUID().equals(o.holder) || fromOwnList(p, o))) { listed.add(o); L.placeOf.put(o.id, here); }
        for (Entry e : listed) {
            if (!Objects.equals(L.placeOf.get(e.id), at)) continue;
            int where = switch (e.where) {
                case OUT -> HatcheryView.WITH_YOU;
                case CARRIED -> HatcheryView.CARRIED;
                case NONE -> HatcheryView.NO_HATCHERY;
                case WORK -> HatcheryView.EMPLOYED;
                case TOMB -> HatcheryView.TOMB;
                case HOME -> e.livesAt(at) ? HatcheryView.HERE : HatcheryView.ELSEWHERE;
            };
            Component place = where == HatcheryView.EMPLOYED ? Seats.title(e.role) : where == HatcheryView.ELSEWHERE ? L.title(e.home) : Component.empty();
            rows.add(HatcheryView.row(e, where, place, at != null && Pairing.fit(e, at, now), now, Mentors.mentoring(s, e), note(p, e), p.getUUID().equals(e.owner)));
        }
        rows.sort(BY_NAME);  /* A to Z by the name shown (Shane, 2026-11-28): the roster and the breeding picker */
        ItemStack egg = ItemStack.EMPTY;
        List<String> problems = List.of();
        UUID ba = null, bb = null;
        long bs = 0;
        boolean twin = false;
        String block;
        if (here.equals(at)) {
            egg = be.eggWithProgress();
            if (be.hasEgg() && Incubation.ready(be.incubation())) problems = Nest.hatchProblems(p.serverLevel(), be.getBlockPos());
            ba = be.breedA(); bb = be.breedB(); bs = be.breedStart(); twin = Pairing.starlight(be.breedTonic());
            String why = Pairing.blocked(r, here, be);
            block = why == null ? "" : why;
        } else if (at != null) {
            HatcheryBlockEntity o = loaded(s, at);
            Hatcheries.Site site = Hatcheries.get(s).get(at);
            if (o != null) { egg = o.eggWithProgress(); ba = o.breedA(); bb = o.breedB(); bs = o.breedStart(); twin = Pairing.starlight(o.breedTonic()); }
            else if (site != null) {
                egg = site.egg.copy();
                if (!egg.isEmpty()) egg.set(DrekkiData.INCUBATION.get(), site.incubation(s));
                if (site.breedA != null) { ba = site.breedA; bb = site.breedB; bs = site.breedStart; twin = site.twin; }
            }
            block = "pair.remote";
        } else block = "pair.none";
        Long inc = egg.get(DrekkiData.INCUBATION.get());
        boolean ready = !egg.isEmpty() && Incubation.ready(inc == null ? 0 : inc);
        int count = at != null ? r.at(at).size() : rows.size();
        return new HatcheryView(be.getBlockPos(), L.title(at), at != null && L.names.containsKey(at), egg, ready, problems, count, rows, block,
            ba, bb, bs, r.coats(subject), twin, Mentors.raises(s, here));
    }

    /** a row's words in place of where it is: who it is out with when that is not the viewer, or whose it is */
    static Component note(ServerPlayer p, Entry e) {
        MinecraftServer s = p.server;
        UUID me = p.getUUID();
        if (e.holder != null && !me.equals(e.holder))
            return Component.translatable(e.lent ? "screen.rancher_companion.where.lent_to" : "screen.rancher_companion.where.with", GrantEdits.name(s, e.holder));
        if (e.holder != null) return Component.translatable(e.lent ? "screen.rancher_companion.where.lent_by" : "screen.rancher_companion.where.with_you_of", GrantEdits.name(s, e.owner));
        if (!me.equals(e.owner) && e.where == Where.OUT) return Component.translatable("screen.rancher_companion.where.with", GrantEdits.name(s, e.owner));
        if (!me.equals(e.owner) && Stables.shared.test(e.home != null ? e.home : e.base)) return Component.translatable("screen.rancher_companion.where.owner", GrantEdits.name(s, e.owner));
        return Component.empty();
    }

    /** the picker's list, after each view, to a game that has the packet */
    public static void sendList(ServerPlayer p, HatcheryBlockEntity be) {
        if (!Ranch.takes(p, HatcherySites.TYPE)) return;
        PacketDistributor.sendToPlayer(p, places(p, be));
    }

    public static HatcherySites places(ServerPlayer p, HatcheryBlockEntity be) {
        GlobalPos here = Roster.at(p.level(), be.getBlockPos());
        UUID subject = subject(p, be);
        Listing L = list(p, subject, here);
        GlobalPos at = shown(p, be, L);
        Roster r = Ranch.roster(p.server);
        List<HatcherySites.Place> places = new ArrayList<>();
        for (GlobalPos h : L.hatcheries)
            places.add(new HatcherySites.Place(h, L.title(h), L.names.containsKey(h), r.at(h).size(), h.equals(here), L.mine.getOrDefault(h, false)));
        if (L.none > 0) places.add(new HatcherySites.Place(null, L.title(null), false, L.none, false, false));
        int shown = at == null ? places.size() - 1 : L.hatcheries.indexOf(at);
        return new HatcherySites(be.getBlockPos(), places, shown, r.at(here).size(), r.out(subject) != null);
    }

    // ---- the picker's actions ----

    public static void edit(ServerPlayer p, HatcheryEdit a) {
        if (!(p.level().getBlockEntity(a.pos()) instanceof HatcheryBlockEntity be)) return;
        if (!(p.containerMenu instanceof HatcheryMenu m) || !m.pos.equals(a.pos())) return;
        GlobalPos here = Roster.at(p.level(), a.pos());
        switch (a.op()) {
            case HatcheryEdit.VIEW -> { m.viewingNone = a.site() == null; m.viewing = here.equals(a.site()) ? null : a.site(); }
            case HatcheryEdit.TRANSFER -> transfer(p, a.pos(), a.id());
            case HatcheryEdit.NAME_DREKKI -> nameDrekki(p, a.id(), a.text());  /* the shown place may be another hatchery's: the drekki's own rules */
            case HatcheryEdit.NAME_HATCHERY -> { if (a.site() != null) nameHatchery(p, a.site(), a.text()); }
            case HatcheryEdit.MENTOR -> Mentors.set(p, here, a.id());  /* the mentor panel: only at the hatchery itself */
            case HatcheryEdit.UNMENTOR -> Mentors.clear(p, here);
            case HatcheryEdit.RAISE -> { try { Mentors.setRaise(p, here, Integer.parseInt(a.text())); } catch (NumberFormatException ignored) { return; } }
            case HatcheryEdit.CALL_BACK -> { if (!Keep.callBack(p, a.id() == null ? null : Ranch.roster(p.server).get(a.id()))) return; }
            case HatcheryEdit.TAKE_OWNERSHIP -> Keep.takeOwnership(p, a.id() == null ? null : Ranch.roster(p.server).get(a.id()));
            case HatcheryEdit.VISIBILITY -> Hidden.set(p, a.id(), "hide".equals(a.text()));
            default -> { return; }
        }
        Ranch.send(p, be);
    }

    /** a drekki of the player's comes to live at this hatchery: one out comes in (Check in), an employed one off its job,
     *  one at another hatchery or at No hatchery leaves its spot (a trail too) and appears here. Not while it breeds (its
     *  pairing needs it there) and not a ghost (it stays at its tombstone); this hatchery's cap holds */
    static void transfer(ServerPlayer p, BlockPos pos, UUID id) {
        Roster r = Ranch.roster(p.server);
        Entry e = id == null ? null : r.get(id);
        ServerLevel level = p.serverLevel();
        GlobalPos here = Roster.at(level, pos);
        if (e == null || !(level.getBlockEntity(pos) instanceof HatcheryBlockEntity be) || e.livesAt(here)) return;
        /* out with someone else: its owner calls it home (or Take out on one not lent), wherever it goes (Keep.goHome) */
        if ((e.where == Where.OUT || e.where == Where.CARRIED) && e.holder != null && !p.getUUID().equals(e.holder)) {
            if (!Keep.callBack(p, e)) Ranch.say(p, "own.out", Ranch.label(e.save), GrantEdits.name(p.server, e.keeper()));
            return;
        }
        /* by its rules where it is now: Manage (or Owner rights); where it may be filed is Keep.mayFile (the theft limit) */
        if (!Access.may(p, e, Access.Group.MANAGE) && !Keep.ownerRights(p, e)) { Ranch.denied(p, e.owner, Access.Group.MANAGE); return; }
        if (!Keep.mayFile(p, e, here, be.owner())) { Keep.refuse(p, e); return; }
        if (e.breeding(Roster.now(p.server))) { Ranch.say(p, "transfer.breeding", Ranch.label(e.save)); return; }
        if (Mentors.mentoring(p.server, e)) { Ranch.say(p, "transfer.mentoring", Ranch.label(e.save)); return; }
        if (dev.frosthaven.ranchercompanion.adventure.Adventures.away(e)) { Ranch.say(p, "adventure.away", Ranch.label(e.save)); return; }  /* recall the party first */
        switch (e.where) {
            case TOMB -> { Ranch.say(p, "transfer.ghost", Ranch.label(e.save)); return; }
            /* one out, carried or employed: a call back (Take out); one out with someone else comes in only from them */
            case OUT, CARRIED -> { if (r.out(p.getUUID()) == e) Checkout.checkIn(p, pos, be.owner()); else Ranch.say(p, "own.out", Ranch.label(e.save), GrantEdits.name(p.server, e.keeper())); return; }
            case WORK -> { Checkout.recall(p, pos, id); return; }
            default -> {}
        }
        if (r.at(here).size() >= HatcheryBlockEntity.CAP) { Ranch.say(p, "hatchery.full"); return; }
        BlockPos at = new Ground(level).place(pos, Math.max(1, e.save.getInt("Stage")));
        if (at == null) { Ranch.say(p, "no_room"); return; }
        dev.frosthaven.ranchercompanion.trail.TrailWalks.get(p.server).end(e.id);
        DrekkiEntity d = Ranch.liveOf(e.id);
        if (d != null) {
            r.snapshot(e, Ranch.save(d));
            Ranch.poof((ServerLevel) d.level(), d.getX(), d.getY(), d.getZ());
            d.discard();
        }
        r.move(e, Where.HOME, here);
        DrekkiEntity n = Ranch.spawn(level, e, at, pos);
        if (n != null) { Ranch.add(level, n); Ranch.poofAt(n); }
        Ranch.say(p, "transfer.done", Ranch.label(e.save));
    }

    /** names one of the player's drekki ("" back to its bloodline), wherever it is: the live one, else its record (and
     *  the carrier it rides in) */
    static void nameDrekki(ServerPlayer p, UUID id, String text) {
        Roster r = Ranch.roster(p.server);
        Entry e = id == null ? null : r.get(id);
        if (e == null) return;
        if (!Access.may(p, e, Access.Group.HANDLE)) { Ranch.denied(p, e.owner, Access.Group.HANDLE); return; }
        Component name = Names.parse(text);
        DrekkiEntity d = Ranch.liveOf(id);
        if (d != null) { d.setCustomName(name); Ranch.touch(d); }
        else {
            if (name == null) e.save.remove("CustomName");
            else e.save.putString("CustomName", Component.Serializer.toJson(name, p.registryAccess()));
            r.snapshot(e, e.save);
        }
        if (e.where == Where.CARRIED) {
            ItemStack c = Carriers.carrierOf(p, e);
            if (c != null) c.set(DrekkiData.CARRIED_NAME.get(), Ranch.label(e.save).getString());
        }
        Ranch.say(p, name == null ? "name.cleared" : "name.done", Ranch.label(e.save));
    }

    /** names a hatchery of the player's (or an unowned one), as an anvil would: at once when it is loaded, else when it
     *  next loads (the picker shows the new name meanwhile) */
    static void nameHatchery(ServerPlayer p, GlobalPos at, String text) {
        Component name = Names.parse(text);
        GlobalPos here = Roster.at(p.level(), p.containerMenu instanceof HatcheryMenu m ? m.pos : p.blockPosition());
        Listing L = list(p, here);
        if (!L.hatcheries.contains(at) || !L.mine.getOrDefault(at, false)) return;
        HatcheryBlockEntity be = loaded(p.server, at);
        if (be != null) be.setName(name);
        else {
            Hatcheries h = Hatcheries.get(p.server);
            h.renameLater(h.site(at), name == null ? "" : Names.legacy(name));
        }
        Ranch.say(p, name == null ? "hatchery.name_cleared" : "hatchery.named", name == null ? "" : name);
    }
}
