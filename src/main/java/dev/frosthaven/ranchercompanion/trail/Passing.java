package dev.frosthaven.ranchercompanion.trail;

import dev.frosthaven.ranchercompanion.entity.DrekkiEntity;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * Two trail walkers that meet on a path one block wide pushed against each other and stood there (Shane, 2026-11-28).
 * A walker counts as blocked when it is on its way (a path under way), moved less than {@link #MOVED} in
 * {@link #CHECK} ticks, and another walker is within {@link #NEAR}; only then do those two stop pushing each other, for
 * {@link #FOR} ticks, so they slip past. Never otherwise: drekki do not walk through each other just because they can
 * (Shane). Server side; DrekkiEntity's push and doPush ask {@link #through}.
 *
 * A pass that did not free the walker shows that no walker blocks it: it stands within {@link #FREED} of where the pass
 * began. For {@link #RETRY} ticks it then gets no new pass there, so the walk sees that it stands still and turns back
 * (live, 2026-12-18: walkers that stood together renewed their pass every 1.5 s for minutes, 1,641 log lines).
 */
public final class Passing {
    static final int CHECK = 30, FOR = 60, RETRY = 600;
    static final double MOVED = 0.3, NEAR = 1.3, FREED = 1.0;

    private Passing() {}

    /** a pass: the other walker, the game time it ends, and where this walker stood when it began */
    private record Pass(Entity with, long until, Vec3 from) {}
    private static final Map<Entity, Pass> PASSES = new WeakHashMap<>();
    private static final Map<Entity, Vec3> SAMPLE = new WeakHashMap<>();

    /** these two pass through each other now */
    public static boolean through(Entity a, Entity b) {
        if (!(a instanceof DrekkiEntity) || !(b instanceof DrekkiEntity)) return false;
        long now = a.level().getGameTime();
        Pass p = PASSES.get(a), q = PASSES.get(b);
        return p != null && p.with() == b && now < p.until() || q != null && q.with() == a && now < q.until();
    }

    /** this walker passes through another one now */
    static boolean passing(Entity a) {
        Pass p = PASSES.get(a);
        return p != null && a.level().getGameTime() < p.until();
    }

    /** every tick of a trail walk: is this walker blocked by another one? */
    static void check(DrekkiEntity d) {
        if (d.tickCount % CHECK != 0) return;
        Vec3 was = SAMPLE.put(d, d.position());
        if (was == null || !d.getNavigation().isInProgress() || was.distanceTo(d.position()) >= MOVED) return;
        blockedBy(d);
    }

    /** another walker within reach blocks this one: they pass through each other now. False when none is near */
    static boolean blockedBy(DrekkiEntity d) {
        long now = d.level().getGameTime();
        Pass last = PASSES.get(d);
        if (last != null && last.from().distanceTo(d.position()) < FREED) {
            if (now < last.until()) return true;            /* that pass is under way */
            if (now < last.until() + RETRY) return false;   /* it passed through and still stands here */
        }
        for (DrekkiEntity o : d.level().getEntitiesOfClass(DrekkiEntity.class, new AABB(d.blockPosition()).inflate(NEAR),
                o -> o != d && o.isAlive() && o.distanceTo(d) <= NEAR && TrailWalks.walking(o))) {
            long until = now + FOR;
            PASSES.put(d, new Pass(o, until, d.position()));
            PASSES.put(o, new Pass(d, until, o.position()));
            dev.frosthaven.ranchercompanion.RancherCompanion.LOG.info("[trails] {} and {} blocked each other on a trail: they pass through each other for {} s",
                d.getName().getString(), o.getName().getString(), FOR / 20);
            return true;
        }
        return false;
    }
}
