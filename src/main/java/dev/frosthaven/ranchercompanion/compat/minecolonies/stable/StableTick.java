package dev.frosthaven.ranchercompanion.compat.minecolonies.stable;

import dev.frosthaven.ranchercompanion.block.HatcheryBlockEntity;
import dev.frosthaven.ranchercompanion.block.TroughBlockEntity;
import dev.frosthaven.ranchercompanion.ranch.Ranch;
import dev.frosthaven.ranchercompanion.ranch.Roster;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

/**
 * Every Drekki Stable the server knows (by its hatchery), and their colony tick (spec, Part 2): the hatchery and troughs
 * kept as the building's, the building's copy of the stable's state refreshed (its drekki, its egg, each trough's food
 * and the foods it last held), a color changed on the Settings tab applied, and whether its colony is raided.
 */
public final class StableTick {
    private StableTick() {}

    /** stables by their hatchery; filled by colony ticks and builds, emptied by removal and the server's stop */
    static final Map<GlobalPos, StableBuilding> BY_HATCHERY = new ConcurrentHashMap<>();
    /** the hatcheries of stables whose colony is raided now */
    static final Set<GlobalPos> RAIDED = ConcurrentHashMap.newKeySet();

    public static StableBuilding at(GlobalPos hatchery) { return hatchery == null ? null : BY_HATCHERY.get(hatchery); }

    static void colonyTick(StableBuilding b) {
        GlobalPos at = b.hatcheryAt();
        if (at == null) return;
        ServerLevel l = StableSite.level(b);
        boolean loaded = l != null && b.getBuildingLevel() >= 1 && l.isLoaded(at.pos());
        if (loaded) StableSite.claim(b, false);
        /* the net: its hatchery left the spot with no removal (a mod that moves blocks; 2026-12-07, Carry On before the
           block's own fix): its drekki go to No hatchery and the jobs based there end, as when it breaks */
        if (loaded && !(l.getBlockState(at.pos()).getBlock() instanceof dev.frosthaven.ranchercompanion.block.HatcheryBlock) && filedAt(l, at)) {
            StableCompat.LOG.info("[drekki stable] {}: its hatchery at {} is gone without a break: its drekki go to No hatchery", b.getColony().getName(), at.pos().toShortString());
            Ranch.hatcheryBroken(l, at.pos());
        }
        /* another player's hatchery on the spot is not the stable's: no border, raid hold or rancher for its drekki
           (Phase 3 review, finding 1) */
        if (!StableSite.ours(b)) { if (BY_HATCHERY.remove(at, b)) RAIDED.remove(at); return; }
        BY_HATCHERY.put(at, b);
        if (b.getColony().getRaiderManager().isRaided()) RAIDED.add(at); else RAIDED.remove(at);
        if (!loaded) return;
        IssuedGear.tick(b, l.getServer());
        mirror(b, l, at);
        if (StableColor.chosen(b) != b.appliedColor && l.getGameTime() >= b.colorRetry) StableColor.apply(b);
    }

    /** any drekki filed at this hatchery: at home there, or employed with it as their base */
    static boolean filedAt(ServerLevel l, GlobalPos at) {
        Roster r = Ranch.roster(l.getServer());
        if (!r.at(at).isEmpty()) return true;
        for (Roster.Entry e : r.inColonies()) if (at.equals(e.base)) return true;
        return false;
    }

    /** the building's copy of the stable's state, for the hut window and as the record an upgrade cannot lose */
    static void mirror(StableBuilding b, ServerLevel l, GlobalPos at) {
        List<java.util.UUID> ids = new ArrayList<>();
        for (Roster.Entry e : Ranch.roster(l.getServer()).at(at)) ids.add(e.id);
        boolean changed = !ids.equals(b.drekki), saved = false;
        b.drekki.clear(); b.drekki.addAll(ids);
        if (l.getBlockEntity(at.pos()) instanceof HatcheryBlockEntity be && !ItemStack.matches(be.egg(), b.egg)) { b.egg = be.egg().copy(); changed = true; }
        for (BlockPos p : b.troughs) {
            if (!l.isLoaded(p) || !(l.getBlockEntity(p) instanceof TroughBlockEntity t)) continue;
            ItemStack now = t.items().get(0);
            if (!ItemStack.matches(now, b.food.getOrDefault(p, ItemStack.EMPTY))) { b.food.put(p, now.copy()); saved = true; }  /* saved, not shown: no view resend */
            if (!now.isEmpty()) {  /* the foods it holds now are the filter; an empty trough keeps the last ones */
                List<Item> last = List.of(now.getItem());
                if (!last.equals(b.lastFoods.get(p))) { b.lastFoods.put(p, last); changed = true; }
            }
        }
        int hired = StableJobs.hired(l.getServer(), b).size();  /* the Stable tab lists them too */
        if (hired != b.hiredSeen) { b.hiredSeen = hired; changed = true; }
        /* a tier edit held back by the rate limit (tiersChanged) goes out now */
        tiersChanged(b, l.getServer());
        if (changed) b.markDirty();
        else if (saved) b.getColony().markDirty();  /* the colony saves its buildings; the hut window does not show food (Part 2 review, finding 10) */
    }

    /** a tier edit in the Permissions window: the tab's grid follows without a reopen (the view resent at once, at most
     *  once every 2 s; one held back goes with the next colony tick's mirror). True when it marked the view */
    static boolean tiersChanged(StableBuilding b, net.minecraft.server.MinecraftServer s) {
        int[] tiers = StablePerms.tiers(s, b);
        if (java.util.Arrays.equals(tiers, b.tiersSeen)) return false;
        long now = s.overworld().getGameTime();
        if (b.tiersSeen != null && now - b.tiersSentAt < 40) return false;
        boolean first = b.tiersSeen == null;  /* the first look only records them (the view has them already) */
        b.tiersSeen = tiers;
        if (first) return false;
        b.tiersSentAt = now;
        var m = StableCompat.STABLE == null ? null : b.getModule(StableCompat.STABLE);
        if (m != null) m.markDirty();  /* as DrekkiModule: the module and its building */
        b.markDirty();
        return true;
    }

    /** the stable's live drekki at home (checked in there, in the world) */
    static List<dev.frosthaven.ranchercompanion.entity.DrekkiEntity> live(ServerLevel l, GlobalPos at) {
        List<dev.frosthaven.ranchercompanion.entity.DrekkiEntity> out = new ArrayList<>();
        for (Roster.Entry e : Ranch.roster(l.getServer()).at(at)) { var d = Ranch.liveOf(e.id); if (d != null && d.level() == l) out.add(d); }
        return out;
    }

    static void clear() { BY_HATCHERY.clear(); RAIDED.clear(); }
}
