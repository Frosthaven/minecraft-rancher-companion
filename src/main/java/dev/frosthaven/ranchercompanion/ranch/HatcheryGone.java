package dev.frosthaven.ranchercompanion.ranch;

import dev.frosthaven.ranchercompanion.RancherCompanion;
import dev.frosthaven.ranchercompanion.block.HatcheryBlock;
import dev.frosthaven.ranchercompanion.block.TroughBlockEntity;
import dev.frosthaven.ranchercompanion.block.TroughLinks;
import java.util.HashSet;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;

/**
 * Every way a hatchery leaves its spot reaches {@link Ranch#hatcheryBroken} (spec, Hatchery: when a hatchery leaves its
 * spot; Shane, 2026-12-07): the block's own removal (a break, a builder, /setblock, Carry On, which takes the block entity
 * first: HatcheryBlock.onRemove), and this net every 5 s over the loaded spots where drekki are filed or a hatchery was
 * last seen, for a removal no call announces (a mod writing the chunk directly). An unloaded spot is checked once it is
 * loaded. Troughs near it that linked to it take a new link at once.
 */
public final class HatcheryGone {
    private HatcheryGone() {}

    static final int EVERY = 100;

    public static void serverTick(MinecraftServer s) { if (s.getTickCount() % EVERY == 0) check(s); }

    /** the net's one pass (GameTests call it) */
    public static void check(MinecraftServer s) {
        Set<GlobalPos> spots = new HashSet<>();
        for (Roster.Entry e : Ranch.roster(s).all()) {
            if (e.where == Roster.Where.HOME && e.home != null) spots.add(e.home);
            if (e.base != null) spots.add(e.base);
        }
        for (Hatcheries.Site site : Hatcheries.get(s).all()) spots.add(site.pos);
        for (GlobalPos g : spots) {
            if (g == null || Access.NOWHERE.equals(g)) continue;
            ServerLevel level = s.getLevel(g.dimension());
            if (level == null || !level.isLoaded(g.pos()) || level.getBlockState(g.pos()).getBlock() instanceof HatcheryBlock) continue;
            RancherCompanion.LOG.info("[hatchery] the hatchery at {} {} is gone without a removal: its drekki go to No hatchery", g.dimension().location(), g.pos().toShortString());
            Ranch.hatcheryBroken(level, g.pos());
        }
    }

    /** the troughs near a gone hatchery that linked to it: their owner's nearest hatchery now (TroughLinks.refresh) */
    static void relink(ServerLevel level, BlockPos pos, GlobalPos home) {
        int r = Ground.LEASH + 2;
        for (int cx = (pos.getX() - r) >> 4; cx <= (pos.getX() + r) >> 4; cx++)
            for (int cz = (pos.getZ() - r) >> 4; cz <= (pos.getZ() + r) >> 4; cz++) {
                var chunk = level.getChunkSource().getChunkNow(cx, cz);
                if (chunk == null) continue;
                for (BlockPos p : java.util.List.copyOf(chunk.getBlockEntitiesPos()))
                    if (chunk.getBlockEntity(p) instanceof TroughBlockEntity t && home.equals(t.link())) { t.setLink(null); TroughLinks.refresh(t); }
            }
    }
}
