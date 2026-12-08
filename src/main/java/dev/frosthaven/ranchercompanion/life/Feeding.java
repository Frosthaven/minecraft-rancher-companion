package dev.frosthaven.ranchercompanion.life;

import dev.frosthaven.ranchercompanion.block.HatcheryBlockEntity;
import dev.frosthaven.ranchercompanion.block.TroughBlock;
import dev.frosthaven.ranchercompanion.block.TroughBlockEntity;
import dev.frosthaven.ranchercompanion.entity.DrekkiEntity;
import dev.frosthaven.ranchercompanion.ranch.Flood;
import dev.frosthaven.ranchercompanion.ranch.Ground;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Troughs as a drekki eats from them (spec, Feeding at troughs; decided 2026-11-18). Each trough segment has a front spot
 * (any stage; the only one stages 1 and 2 reach), a back spot (stage 3 over the wall), and a line's two end segments an
 * end spot each (stage 3). One drekki per spot: a drekki claims it, walks there, eats one item and lets it go. Only the
 * owner's troughs count: at a hatchery those linked to it or unlinked, checked out any (block/TroughLinks); only food it
 * eats; it picks among them at random.
 */
public final class Feeding {
    private Feeding() {}

    public record Spot(BlockPos trough, BlockPos at) {}

    /** claimed spots: the claiming drekki and the game time the claim lapses */
    private record Claim(UUID by, long until) {}
    private static final Map<BlockPos, Claim> CLAIMS = new HashMap<>();
    /** troughs a drekki could not path to, until a game time (spec: about a minute) */
    private static final Map<UUID, Map<BlockPos, Long>> UNREACHABLE = new HashMap<>();
    /** a checked-out drekki looks this far for troughs, and only while its owner stands still */
    public static final int OUT_RANGE = 16;

    public static List<BlockPos> spots(BlockState s, BlockPos pos, int stage) {
        Direction f = s.getValue(TroughBlock.FACING);
        List<BlockPos> out = new ArrayList<>();
        out.add(pos.relative(f));
        if (stage >= 3) {
            out.add(pos.relative(f.getOpposite()));
            if (!s.getValue(TroughBlock.LEFT)) out.add(pos.relative(TroughBlock.left(s)));
            if (!s.getValue(TroughBlock.RIGHT)) out.add(pos.relative(TroughBlock.right(s)));
        }
        return out;
    }

    /** the troughs this drekki may look at: its hatchery's when checked in, those near it when out */
    private static List<BlockPos> troughs(DrekkiEntity d) {
        Level level = d.level();
        if (!d.isOut()) {
            if (d.home() == null || !level.isLoaded(d.home()) || !(level.getBlockEntity(d.home()) instanceof HatcheryBlockEntity h)) return List.of();
            return h.troughs();
        }
        List<BlockPos> out = new ArrayList<>();
        BlockPos c = d.blockPosition();
        for (int cx = (c.getX() - OUT_RANGE) >> 4; cx <= (c.getX() + OUT_RANGE) >> 4; cx++)
            for (int cz = (c.getZ() - OUT_RANGE) >> 4; cz <= (c.getZ() + OUT_RANGE) >> 4; cz++) {
                var chunk = level.getChunkSource().getChunkNow(cx, cz);
                if (chunk == null) continue;
                for (BlockPos p : chunk.getBlockEntitiesPos())
                    if (p.distSqr(c) <= OUT_RANGE * OUT_RANGE && chunk.getBlockEntity(p) instanceof TroughBlockEntity) out.add(p);
            }
        return out;
    }

    /** the owner's trough with food this drekki eats: linked to its hatchery or unlinked; any of them when it is out (TroughLinks) */
    private static boolean feeds(DrekkiEntity d, BlockPos p) {
        if (!(d.level().getBlockEntity(p) instanceof TroughBlockEntity be) || !ownerFeeds(be, d) || !dev.frosthaven.ranchercompanion.block.TroughLinks.feeds(be, d)) return false;
        int diet = d.level().getBlockState(p).getValue(TroughBlock.DIET);
        if (diet == 0 || DietPick.wants(d) >= 0 && diet - 1 != DietPick.wants(d)) return false;  /* a grown drekki's diet, a pup's pick; a Random pup any */
        for (BlockPos q : TroughBlock.line(d.level(), p))
            if (d.level().getBlockEntity(q) instanceof TroughBlockEntity t) for (ItemStack s : t.items()) if (Vitals.eats(d, s)) return true;
        return false;
    }

    /** its owner's trough, or a Drekki Stable's trough linked to its hatchery, whatever its owner (Part 2) */
    static boolean ownerFeeds(TroughBlockEntity be, DrekkiEntity d) {
        return java.util.Objects.equals(be.owner(), d.owner()) || !d.isOut() && be.link() != null && dev.frosthaven.ranchercompanion.ranch.Stables.shared.test(be.link());
    }

    private static boolean inArea(DrekkiEntity d, BlockPos spot) {
        if (d.isOut()) return spot.distSqr(d.blockPosition()) <= OUT_RANGE * OUT_RANGE;
        return d.inPen(spot);
    }

    /** a free spot at a random usable trough, claimed for this drekki; null when none */
    public static Spot claim(DrekkiEntity d) {
        long now = d.level().getGameTime();
        CLAIMS.values().removeIf(c -> c.until < now);
        Map<BlockPos, Long> bad = UNREACHABLE.getOrDefault(d.drekkiId(), Map.of());
        List<Spot> free = new ArrayList<>();
        Ground g = new Ground(d.level());
        for (BlockPos t : troughs(d)) {
            if (bad.getOrDefault(t, Long.MIN_VALUE) > now || !feeds(d, t)) continue;
            for (BlockPos at : spots(d.level().getBlockState(t), t, d.stage())) {
                Claim c = CLAIMS.get(at);
                if (c != null && !c.by.equals(d.drekkiId())) continue;
                if (!inArea(d, at) || !g.fits(Flood.pack(at.getX(), at.getY(), at.getZ()), d.stage())) continue;
                free.add(new Spot(t, at));
            }
        }
        if (free.isEmpty()) return null;
        Spot s = free.get(d.getRandom().nextInt(free.size()));
        CLAIMS.put(s.at(), new Claim(d.drekkiId(), now + 600));
        return s;
    }

    public static void release(DrekkiEntity d, Spot s) {
        if (s == null) return;
        Claim c = CLAIMS.get(s.at());
        if (c != null && c.by.equals(d.drekkiId())) CLAIMS.remove(s.at());
    }

    public static void unreachable(DrekkiEntity d, Spot s) {
        UNREACHABLE.computeIfAbsent(d.drekkiId(), k -> new HashMap<>()).put(s.trough(), d.level().getGameTime() + 1200);
        release(d, s);
    }

    /** one item it eats from the trough's line, taken out; empty when none is left */
    public static ItemStack take(DrekkiEntity d, BlockPos trough) {
        if (!feeds(d, trough)) return ItemStack.EMPTY;
        for (BlockPos q : TroughBlock.line(d.level(), trough))
            if (d.level().getBlockEntity(q) instanceof TroughBlockEntity t) {
                var c = t.container();
                for (int i = 0; i < TroughBlockEntity.SLOTS; i++) if (Vitals.eats(d, c.getItem(i))) {
                    ItemStack one = c.removeItem(i, 1);
                    TroughBlock.contentsChangedAt(d.level(), q);
                    return one;
                }
            }
        return ItemStack.EMPTY;
    }

    /** a meal from the bag it wears (stage 2 on): when it has no usable trough, or is out with its owner on the move.
     *  Only a bag with a feeding upgrade feeds it (Sophisticated Backpacks; spec, Accessory: bags), and only food its
     *  filter allows; a plain bag holds food but never feeds it */
    public static ItemStack fromPack(DrekkiEntity d) {
        var bag = d.bagStorage();
        if (bag == null || d.accessory().getItem() instanceof dev.frosthaven.ranchercompanion.item.BagItem) return ItemStack.EMPTY;
        for (int i = 0; i < bag.getSlots(); i++) {
            ItemStack s = bag.getStackInSlot(i);
            if (Vitals.eats(d, s) && dev.frosthaven.ranchercompanion.compat.sophisticated.SophBags.feeds(d.accessory(), s)) return bag.extractItem(i, 1, false);
        }
        return ItemStack.EMPTY;
    }

    /** an employed drekki's meal from its hatchery's troughs, wherever it works (its seat is its post), while the hatchery
     *  is loaded (Shane, 2026-11-27): the trough line closest to the hatchery that is its owner's, of its diet (any, for a
     *  pup) and not empty (Shane, 2026-11-28: closest first, not the chunk scan's order); each line looked at once */
    public static ItemStack fromHome(DrekkiEntity d) {
        var s = d.getServer();
        var e = s == null || d.drekkiId() == null ? null : dev.frosthaven.ranchercompanion.ranch.Ranch.roster(s).get(d.drekkiId());
        if (e == null) return ItemStack.EMPTY;
        /* a mail courier eats from its mailbox's linked hatchery (spec, Mail); every other employed drekki from its base */
        net.minecraft.core.GlobalPos base = e.role == dev.frosthaven.ranchercompanion.mail.MailCourier.ROLE ? dev.frosthaven.ranchercompanion.mail.MailCourier.mealPlace(s, e) : e.base;
        if (base == null) return ItemStack.EMPTY;
        net.minecraft.server.level.ServerLevel level = s.getLevel(base.dimension());
        if (level == null || !level.isLoaded(base.pos())
            || !(level.getBlockEntity(base.pos()) instanceof dev.frosthaven.ranchercompanion.block.HatcheryBlockEntity be)) return ItemStack.EMPTY;
        BlockPos home = base.pos();
        java.util.List<BlockPos> byDistance = new java.util.ArrayList<>(be.troughs());
        byDistance.sort(java.util.Comparator.comparingDouble(p -> p.distSqr(home)));
        java.util.Set<BlockPos> seen = new java.util.HashSet<>();
        for (BlockPos p : byDistance) {
            if (seen.contains(p)) continue;  /* a trough of a line already looked at */
            if (!(level.getBlockEntity(p) instanceof TroughBlockEntity tb)
                || !java.util.Objects.equals(tb.owner(), d.owner()) && !(tb.link() != null && dev.frosthaven.ranchercompanion.ranch.Stables.shared.test(tb.link()))
                || !dev.frosthaven.ranchercompanion.block.TroughLinks.feedsBase(tb, base)) continue;  /* linked to its base or unlinked; any owner's at a stable */  /* linked to its base or unlinked */
            int diet = level.getBlockState(p).getValue(TroughBlock.DIET);
            if (diet == 0 || DietPick.wants(d) >= 0 && diet - 1 != DietPick.wants(d)) continue;
            java.util.List<BlockPos> line = TroughBlock.line(level, p);
            seen.addAll(line);
            for (BlockPos q : line)
                if (level.getBlockEntity(q) instanceof TroughBlockEntity t) {
                    var c = t.container();
                    for (int i = 0; i < TroughBlockEntity.SLOTS; i++) if (Vitals.eats(d, c.getItem(i))) {
                        ItemStack one = c.removeItem(i, 1);
                        TroughBlock.contentsChangedAt(level, q);
                        return one;
                    }
                }
        }
        return ItemStack.EMPTY;
    }

    public static void forget(UUID drekki) { UNREACHABLE.remove(drekki); CLAIMS.values().removeIf(c -> c.by.equals(drekki)); }

    public static void clear() { CLAIMS.clear(); UNREACHABLE.clear(); }
}
