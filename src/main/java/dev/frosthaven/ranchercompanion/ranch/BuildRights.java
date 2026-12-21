package dev.frosthaven.ranchercompanion.ranch;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.BiPredicate;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;

/**
 * May this player build at this spot (0.13.3, the named grave's text)? Vanilla's answer (adventure mode, spawn
 * protection), then each claim mod's: FTB Chunks (compat/ftb/ChunkMode) and MineColonies (compat/minecolonies) add a
 * refusal while they are loaded. Asked directly, never through a fake break event, so no claim mod warns the player or
 * counts it.
 */
public final class BuildRights {
    private BuildRights() {}

    private static final List<BiPredicate<ServerPlayer, BlockPos>> REFUSALS = new CopyOnWriteArrayList<>();

    /** a claim mod's refusal: true when it stops this player building there */
    public static void refuse(BiPredicate<ServerPlayer, BlockPos> r) { REFUSALS.add(r); }

    public static boolean may(ServerPlayer p, BlockPos pos) {
        if (!p.mayBuild() || !p.serverLevel().mayInteract(p, pos)) return false;
        for (var r : REFUSALS) {
            try { if (r.test(p, pos)) return false; }
            catch (LinkageError | RuntimeException e) { return false; }  /* a claim mod that broke: refuse, never allow */
        }
        return true;
    }
}
