package dev.frosthaven.ranchercompanion.client;

import dev.frosthaven.ranchercompanion.block.AdventureBoardBlock;
import dev.frosthaven.ranchercompanion.block.DrekkiBlocks;
import dev.frosthaven.ranchercompanion.net.AdventureFacts;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;

/**
 * The adventure board's display facts on the client (AdventureFacts, sent by BoardFacts), for key hints. Stable public
 * names: the hotbar mod calls {@link #member()} and {@link #mayOpen(BlockPos)} by name. The server stays the authority.
 */
public final class AdventureClient {
    private AdventureClient() {}

    private static volatile boolean member;
    private static volatile Set<BlockPos> refused = Set.of();

    public static void accept(AdventureFacts f) { member = f.member(); refused = Set.copyOf(f.refused()); }

    public static void clear() { member = false; refused = Set.of(); }

    /** the local player is a Drekki Adventurers Guild member */
    public static boolean member() { return member; }

    /** the local player may open the board at this position (any of its parts); true when unknown */
    public static boolean mayOpen(BlockPos pos) {
        Level level = Here.level();
        return level == null || mayOpen(level, pos);
    }

    /** the client's level, apart so this class loads on a server too (the GameTests) */
    private static final class Here {
        static Level level() { return net.minecraft.client.Minecraft.getInstance().level; }
    }

    /** the same in a given level (the tests call it without a client) */
    public static boolean mayOpen(Level level, BlockPos pos) {
        if (pos == null) return true;
        BlockState s = level.getBlockState(pos);
        BlockPos master = s.is(DrekkiBlocks.ADVENTURE_BOARD.get()) ? AdventureBoardBlock.master(pos, s) : pos;
        return !refused.contains(master);
    }
}
