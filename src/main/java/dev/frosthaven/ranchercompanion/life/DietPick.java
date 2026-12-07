package dev.frosthaven.ranchercompanion.life;

import dev.frosthaven.ranchercompanion.entity.DrekkiEntity;
import dev.frosthaven.ranchercompanion.look.Diet;
import dev.frosthaven.ranchercompanion.ranch.Access;
import dev.frosthaven.ranchercompanion.ranch.Ranch;
import net.minecraft.world.entity.player.Player;

/**
 * A pup's diet pick (spec, Pup diet pick; Shane, 2026-12-07). Random (0, the default and every older save) is the
 * diet left open: any trough, any food, and what it eats most decides its diet when it grows. A pick (Diet index + 1)
 * makes the pup eat only that diet's food, by hand and at troughs, and is its diet when it grows, whatever it ate
 * before. Its owner or a player with Breed on it picks, from the drekki screen (DrekkiMenu's buttons {@link #BUTTON}
 * + pick, vanilla's button packet: a server without the pick ignores the ids). Saved in its Life, shown to clients in
 * its trait view ("dietPick").
 */
public final class DietPick {
    private DietPick() {}

    public static final int RANDOM = 0;
    /** DrekkiMenu button ids: BUTTON (Random) to BUTTON + 4 (Root); past the stance and deal ids */
    public static final int BUTTON = 20;

    /** a saved or sent pick, Random when it is out of range */
    public static int valid(int pick) { return pick >= 0 && pick <= Diet.values().length ? pick : RANDOM; }

    /** the pick of a live drekki: its Life on the server, its synced trait view on a client */
    public static int of(DrekkiEntity d) { return d.level().isClientSide ? valid(d.traitView().getInt("dietPick")) : d.life.dietPick; }

    /** the diet it eats now (Diet index), or -1 for any: a grown drekki its own, a pup its pick, a Random pup any */
    public static int wants(DrekkiEntity d) {
        if (d.stage() > 1) return d.diet();
        int p = of(d);
        return p == RANDOM ? -1 : p - 1;
    }

    /** the pick can still change: a pup (its diet is fixed when it grows), not a ghost */
    public static boolean open(DrekkiEntity d) { return d.stage() == 1 && !d.ghost(); }

    /** the drekki screen shows the pick's cells: the pick is open and the server has the feature, which a game knows by
     *  its pup_diets channel (review finding 5: against an older server the cells were drawn and did nothing); else the
     *  plain diet line. The client asks with its connection to the server */
    public static boolean shown(DrekkiEntity d, net.neoforged.neoforge.common.extensions.ICommonPacketListener server) {
        return open(d) && server != null && server.hasChannel(dev.frosthaven.ranchercompanion.net.PupDiets.TYPE);
    }

    /** its owner, or a player with Breed on it (a loan gives Care and Handle only: Access.lendGives) */
    public static boolean may(Player p, DrekkiEntity d) { return p != null && Access.may(p, d, Access.Group.BREED); }

    /** a DrekkiMenu button: true when the id is one of the pick's (handled, whether allowed or not) */
    public static boolean button(Player p, DrekkiEntity d, int id) {
        if (id < BUTTON || id > BUTTON + Diet.values().length) return false;
        set(p, d, id - BUTTON);
        return true;
    }

    /** the server's check and change: false when refused (not a pup, no right, out of range) */
    public static boolean set(Player p, DrekkiEntity d, int pick) {
        if (d.level().isClientSide || !open(d) || !may(p, d) || pick != valid(pick)) return false;
        if (d.life.dietPick == pick) return true;
        d.life.dietPick = pick;
        d.syncLife();
        Ranch.touch(d);
        return true;
    }

    /** the pick in a roster record's save (0 Random; a grown drekki's is no longer used) */
    public static int ofSave(net.minecraft.nbt.CompoundTag save) { return valid(save.getCompound("Life").getInt("dietPick")); }
}
