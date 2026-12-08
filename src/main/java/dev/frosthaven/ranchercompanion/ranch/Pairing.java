package dev.frosthaven.ranchercompanion.ranch;

import dev.frosthaven.ranchercompanion.block.HatcheryBlockEntity;
import dev.frosthaven.ranchercompanion.block.HatcheryMenu;
import dev.frosthaven.ranchercompanion.entity.DrekkiEntity;
import dev.frosthaven.ranchercompanion.item.DrekkiData;
import dev.frosthaven.ranchercompanion.item.DrekkiItems;
import dev.frosthaven.ranchercompanion.life.Breeding;
import dev.frosthaven.ranchercompanion.life.Ranks;
import dev.frosthaven.ranchercompanion.life.Life;
import dev.frosthaven.ranchercompanion.life.LifeTag;
import dev.frosthaven.ranchercompanion.look.Astral;
import dev.frosthaven.ranchercompanion.ranch.Roster.Entry;
import dev.frosthaven.ranchercompanion.trait.Trait;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.ItemStack;

/**
 * Pairing two drekki at their hatchery (spec, Breeding: Pairing; first pass decided with Shane 2026-11-26): both Mature,
 * both living here, neither resting, breeding nor a ghost; the nest empty and the hatchery under its cap. Breeding takes
 * one Minecraft day (overworld day time, as the rest), which the owner can cancel; meanwhile both are "Breeding", stay
 * home and the nest is kept for their egg. At the end the egg goes into the nest and incubates as usual, and both rest 3
 * days, in which they can neither pair nor be checked out. Hunger does not matter. The child's rules are {@link Breeding};
 * its eyes are lit from the hatch. A tonic in the screen's slot goes with the breeding (the Starlight Tonic: one eye of
 * each parent's astral) and comes back on a cancel.
 */
public final class Pairing {
    private Pairing() {}

    static { Breeding.bakeneko = dev.frosthaven.ranchercompanion.look.Lineage.BAKENEKO; }

    public static boolean ghost(Entry e) { return life(e).ghost; }

    /** it has had a Potion of Horizons (or hatched with Unstable Knowledge): its last trait slot is the extra one */
    public static boolean horizons(Entry e) { return life(e).horizons; }

    public static int stage(Entry e) {
        DrekkiEntity d = Ranch.liveOf(e.id);
        return d != null ? d.stage() : Math.max(1, e.save.getInt("Stage"));
    }

    /** a parent's ranks: the live drekki's, else its record's (a copy that has not ticked yet has the record's: Ranch.onJoin) */
    public static int[] parentRanks(Entry e) { return ranks(e); }

    static int[] ranks(Entry e) {
        int[] r = life(e).ranks;
        return r != null ? r : Ranks.valid(e.save.getCompound("Life").getIntArray("ranks"));
    }

    private static Life life(Entry e) {
        DrekkiEntity d = Ranch.liveOf(e.id);
        if (d != null) return d.life;
        Life l = new Life();
        if (e.save.contains("Life")) LifeTag.load(l, e.save.getCompound("Life"));
        return l;
    }

    /** every trait it holds: what it can pass on */
    public static List<String> traits(Entry e) { return new ArrayList<>(life(e).traits); }

    /** a drekki that may be picked to pair at this hatchery now */
    public static boolean fit(Entry e, GlobalPos home, long now) {
        return here(e, home) && stage(e) >= 3 && e.restDays(now) == 0 && !e.breeding(now);
    }

    /** ghosts at their tombstones count within this many blocks of a hatchery (Shane, 2026-11-26) */
    public static final int GHOST_REACH = 24;

    /** it lives at this hatchery, or it is a ghost summoned at a tombstone within 24 blocks of it */
    public static boolean here(Entry e, GlobalPos home) {
        if (e.livesAt(home)) return true;
        return e.where == Roster.Where.TOMB && e.home != null && e.home.dimension().equals(home.dimension())
            && e.home.pos().distSqr(home.pos()) <= GHOST_REACH * GHOST_REACH;
    }

    /** a breeding takes one Minecraft day */
    public static final long DAY = Roster.DAY;

    /** what stops any pairing at this hatchery, as a message key, or null: the nest must be empty and the paddock not full */
    public static String blocked(Roster r, GlobalPos home, HatcheryBlockEntity be) {
        if (be.breeding()) return "pair.busy";
        if (be.hasEgg()) return "pair.nest";
        if (r.at(home).size() >= HatcheryBlockEntity.CAP) return "pair.full";
        return null;
    }

    public static void pair(ServerPlayer p, BlockPos pos, HatcheryBlockEntity be, UUID a, UUID b) { pair(p, pos, be, a, b, ""); }

    /** keep: the trait the Heirloom Tonic in the slot keeps (one of either parent's); Pair is refused without one */
    public static void pair(ServerPlayer p, BlockPos pos, HatcheryBlockEntity be, UUID a, UUID b, String keep) {
        Roster r = Ranch.roster(p.server);
        GlobalPos home = Roster.at(p.level(), pos);
        Entry ea = a == null ? null : r.get(a), eb = b == null ? null : r.get(b);
        long now = Roster.now(p.server);
        /* the hatchery owner's own pair, picked by its owner or a player granted Breed there (Ranch.act asked) */
        /* at a Drekki Stable: one owner's pair, any owner (rank decides Breed there; Part 2) */
        java.util.UUID pairOwner = Stables.shared.test(home) && ea != null ? ea.owner : be.owner();
        if (ea != null && eb != null && !ea.owner.equals(eb.owner)) { Ranch.say(p, "pair.one_owner"); return; }  /* one owner's pair */
        if (ea == null || eb == null || ea == eb || !ea.owner.equals(pairOwner) || !eb.owner.equals(pairOwner)
            || !Access.may(p, ea, Access.Group.BREED) || !Access.may(p, eb, Access.Group.BREED)) return;
        String why = blocked(r, home, be);
        if (why == null && !(fit(ea, home, now) && fit(eb, home, now))) why = "pair.unfit";
        if (why != null) { Ranch.say(p, why); return; }
        HatcheryMenu menu = p.containerMenu instanceof HatcheryMenu m && m.pos.equals(pos) ? m : null;
        boolean heirloom = menu != null && heirloom(menu.tonic());
        if (heirloom && (keep == null || !(traits(ea).contains(keep) || traits(eb).contains(keep)))) { Ranch.say(p, "pair.keep"); return; }
        ItemStack tonic = menu != null ? menu.takeTonic() : ItemStack.EMPTY;
        be.startBreeding(ea.id, eb.id, now, tonic, heirloom ? keep : "");
        r.startBreeding(ea, now);
        r.startBreeding(eb, now);
        p.level().playSound(null, pos, SoundEvents.CHICKEN_AMBIENT, SoundSource.BLOCKS, 0.6f, 0.8f);
        Ranch.say(p, "breed.started", Ranch.label(ea.save), Ranch.label(eb.save));
    }

    /** the owner ends a breeding before its day is out: no egg, no rest */
    public static void cancel(ServerPlayer p, BlockPos pos, HatcheryBlockEntity be) {
        if (!be.breeding()) return;
        Entry first = be.breedA() == null ? null : Ranch.roster(p.server).get(be.breedA());  /* read before the stop clears it */
        ItemStack tonic = stop(Ranch.roster(p.server), be, true);
        java.util.UUID to = Stables.shared.test(Roster.at(p.level(), pos)) && first != null ? first.owner : be.owner() != null ? be.owner() : p.getUUID();
        if (!tonic.isEmpty()) giveBack(p.server, to, tonic);  /* to the hatchery's owner, never to a granted canceller */
        Ranch.say(p, "breed.cancelled");
    }

    /** a cancelled breeding's tonic goes back to the hatchery's owner: now (inventory, or at their feet when full), else
     *  at their next login (Notices). A player granted Breed cancels for the owner and gets nothing (Part 1 review) */
    static void giveBack(net.minecraft.server.MinecraftServer s, UUID owner, ItemStack tonic) {
        net.minecraft.nbt.ListTag l = new net.minecraft.nbt.ListTag();
        l.add(tonic.save(s.registryAccess()));
        Notices.parcel(s, owner, l);
    }

    /** ends a breeding; returns the tonic it held */
    private static ItemStack stop(Roster r, HatcheryBlockEntity be, boolean cancelled) {
        for (UUID id : new UUID[]{be.breedA(), be.breedB()}) { Entry e = r.get(id); if (e != null) r.endBreeding(e, cancelled); }
        return be.stopBreeding();
    }

    public static boolean starlight(ItemStack tonic) { return tonic.is(DrekkiItems.TONICS.get(3).get()); }

    public static boolean heirloom(ItemStack tonic) { return tonic.is(DrekkiItems.TONICS.get(1).get()); }

    /** the Tonic of Potential, or Mind's Eye: 2 of the child's rolled traits are taken away at random, any kind */
    public static boolean potential(ItemStack tonic) { return tonic.is(DrekkiItems.TONICS.get(6).get()) || tonic.is(DrekkiItems.TONICS.get(8).get()); }

    /** the Tonic of Visions, or Mind's Eye: the child hatches Dormant and kindles its eyes by its travels */
    public static boolean visions(ItemStack tonic) { return tonic.is(DrekkiItems.TONICS.get(7).get()) || tonic.is(DrekkiItems.TONICS.get(8).get()); }

    /** the Tonic of Unstable Knowledge: the child has the Horizons slot from the hatch and all 6 slots filled */
    public static boolean unstable(ItemStack tonic) { return tonic.is(DrekkiItems.TONICS.get(9).get()); }

    /** the traits after the tonic of Potential's: 2 fewer, picked at random after the roll (so a kept or breed-only one may go) */
    public static List<String> lessened(List<String> traits, ItemStack tonic, RandomSource rnd) {
        List<String> out = new ArrayList<>(traits);
        if (potential(tonic)) for (int i = 0; i < 2 && !out.isEmpty(); i++) out.remove(rnd.nextInt(out.size()));
        if (unstable(tonic)) Wild.fill(out, 6, rnd);  /* to six, by rarity, never a breed-only one */
        return out;
    }

    /** its mood band (Life.Band ordinal), from the live drekki, else from its record as the drekki would work it out */
    public static int band(Entry e) {
        if (life(e).ghost) return -1;  /* a ghost has no mood: none counts toward the pairing's score */
        DrekkiEntity d = Ranch.liveOf(e.id);
        if (d != null) return d.band().ordinal();
        Life l = life(e);
        return Life.band(Life.effective(l.mood, 0), l.petted(System.currentTimeMillis()), false, l.soulflame(Roster.now(net.neoforged.neoforge.server.ServerLifecycleHooks.getCurrentServer())), l.food).ordinal();
    }

    private static Breeding.Parent parent(Entry e) {
        return new Breeding.Parent(e.save.getInt("Line"), e.save.getInt("Horn"), traits(e), eyes(e), band(e), life(e).ghost);
    }

    /** a drekki's astral set from its record */
    public static int[] eyes(Entry e) { return Breeding.set(e.save.getInt("Astral"), e.save.getInt("Astral2")); }

    /** every second while a hatchery breeds: a parent gone (released, moved away) ends it; a full day lays the egg */
    public static void tick(ServerLevel level, BlockPos pos, HatcheryBlockEntity be) {
        Roster r = Ranch.roster(level.getServer());
        GlobalPos home = Roster.at(level, pos);
        Entry ea = r.get(be.breedA()), eb = r.get(be.breedB());
        if (ea == null || eb == null || !here(ea, home) || !here(eb, home)) {  /* a parent left (a ghost laid to rest, a mined tombstone): no egg */
            ItemStack tonic = stop(r, be, true);
            if (!tonic.isEmpty()) net.minecraft.world.level.block.Block.popResource(level, pos.above(), tonic);  /* its tonic comes back */
            return;
        }
        long now = Roster.now(level.getServer()), end = be.breedStart() + DAY;
        if (now < end || be.hasEgg()) return;
        lay(level, pos, be, r, ea, eb, now - end);
    }

    /** the day is out (since this many ticks: a hatchery unloaded at the end lays when it loads, the egg already that far
     *  along): the child's rolls go on an egg in the nest; the parents' rest was set on the clock at the start */
    static void lay(ServerLevel level, BlockPos pos, HatcheryBlockEntity be, Roster r, Entry ea, Entry eb, long since) {
        RandomSource rnd = level.getRandom();
        boolean twin = starlight(be.breedTonic());
        String keep = be.breedKeep().isEmpty() ? null : be.breedKeep();
        Breeding.Parent pa = parent(ea), pb = parent(eb);
        /* a rare line's cross (Shane, 2026-12-08): its line is drawn at the hatch, so the egg (its data reaches every game)
           holds only the two lines it can be */
        int[] cross = pa.ghost() || pb.ghost() ? null : Breeding.rareCross(pa.line(), pb.line());
        Breeding.Child c = Breeding.child(pa, pb, twin, keep, rng(rnd), cross != null);
        CompoundTag bred = new CompoundTag();
        if (cross != null) bred.putIntArray("Cross", cross); else bred.putInt("Line", c.line());
        bred.putInt("Horn", c.horn());
        boolean dormant = visions(be.breedTonic());  /* Visions: no eyes from the parents, it kindles its own */
        bred.putInt("Astral", dormant ? Astral.DORMANT : c.astral());
        if (c.astral2() != 0 && !dormant) bred.putInt("Astral2", c.astral2());
        ListTag t = new ListTag();
        for (String id : lessened(c.traits(), be.breedTonic(), rnd)) t.add(StringTag.valueOf(id));
        bred.put("Traits", t);
        if (unstable(be.breedTonic())) bred.putBoolean("Horizons", true);
        /* the parents' stat ranks, for the child's at its hatch (Drekki stats, 0.11.0); the egg's tooltip shows none */
        int[] ra = ranks(ea), rb = ranks(eb);
        if (ra != null && rb != null) { bred.putIntArray("RanksA", ra); bred.putIntArray("RanksB", rb); }
        if (life(ea).rareBlood) bred.putBoolean("BloodA", true);  /* the parents' rare blood, for the pup's at the hatch */
        if (life(eb).rareBlood) bred.putBoolean("BloodB", true);
        int favor = dev.frosthaven.ranchercompanion.item.StatTonics.pack(dev.frosthaven.ranchercompanion.item.StatTonics.favor(be.breedTonic()));
        if (favor != 0) bred.putInt("Favor", favor);  /* a stat tonic's favor, for the hatch */
        bred.putString("A", Ranch.label(ea.save).getString());
        bred.putString("B", Ranch.label(eb.save).getString());
        ItemStack egg = new ItemStack(DrekkiItems.INTRIGUING_EGG.get());
        egg.set(DrekkiData.BRED.get(), bred);
        egg.set(DrekkiData.INCUBATION.get(), Math.max(0, since));
        stop(r, be, false);
        be.putEgg(egg, ea.owner);  /* the pair's owner's egg (Part 2 review, finding 6) */
        level.playSound(null, pos, SoundEvents.CHICKEN_EGG, SoundSource.BLOCKS, 0.8f, 0.9f);
        ServerPlayer owner = level.getServer().getPlayerList().getPlayer(ea.owner);
        if (owner != null) {
            owner.sendSystemMessage(net.minecraft.network.chat.Component.translatable("message.rancher_companion.breed.laid", Ranch.label(ea.save), Ranch.label(eb.save)));
            Ranch.refreshFor(owner, pos);
        }
    }

    /** a bred egg's child at its hatch: its line, horns and eyes (lit, one astral or two), and every inherited trait (up to
     *  5), even past its stage's cap (Shane, 2026-11-26): it learns more only while it holds fewer than its cap. An egg laid before the eye rules has no astral: it hatches Dormant, as those did */
    public static void hatchBred(DrekkiEntity d, CompoundTag bred, RandomSource rnd) {
        /* a rare cross's line is drawn now (an egg of an earlier build holds its Line) */
        int[] cross = bred.getIntArray("Cross");
        int line = cross.length == 2 ? Breeding.crossLine(cross, rng(rnd)) : bred.getInt("Line");
        d.setLook(1, line, 0, bred.contains("Astral") ? bred.getInt("Astral") : Astral.DORMANT, bred.getInt("Horn"));
        d.setAstral2(bred.getInt("Astral2"));
        List<String> traits = new java.util.ArrayList<>();
        for (Tag s : bred.getList("Traits", Tag.TAG_STRING)) traits.add(s.getAsString());
        d.life.traits.addAll(cross.length == 2 ? Breeding.withLegendary(line, traits) : traits);  /* a Bakeneko's Spirit Veil, as child() gives it */
        if (bred.getBoolean("Horizons")) d.life.horizons = true;  /* Unstable Knowledge: the extra slot from the hatch */
        /* its stat ranks (Drekki stats): from both parents' when the egg carries them, else a parentless egg's (an egg laid
           before 0.11.0); the budget is its own coat's */
        int[] ra = Ranks.valid(bred.getIntArray("RanksA")), rb = Ranks.valid(bred.getIntArray("RanksB"));
        /* rare blood (Shane, 2026-12-08): both parents carry, the pup does; one, at Ranks.CARRY; a rare line always (its coat is decided first) */
        d.life.rareBlood = Ranks.carries(bred.getBoolean("BloodA"), bred.getBoolean("BloodB"), d.lineage().rare(), rng(rnd));
        Ranks.Coat coat = Ranks.coat(d.line(), d.life.rareBlood);
        d.life.ranks = ra != null && rb != null ? Ranks.inherit(ra, rb, coat, dev.frosthaven.ranchercompanion.item.StatTonics.unpack(bred.getInt("Favor")), rng(rnd))
            : Ranks.fresh(coat, rng(rnd));
    }

    /** the game's random numbers as the pure rules draw them */
    public static Breeding.Rng rng(RandomSource rnd) {
        return new Breeding.Rng() {
            public int below(int n) { return rnd.nextInt(n); }
            public double unit() { return rnd.nextDouble(); }
        };
    }
}
