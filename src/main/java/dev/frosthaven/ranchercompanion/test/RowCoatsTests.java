package dev.frosthaven.ranchercompanion.test;

import dev.frosthaven.ranchercompanion.RancherCompanion;
import dev.frosthaven.ranchercompanion.net.ColonyRoster;
import dev.frosthaven.ranchercompanion.net.RowCoats;
import dev.frosthaven.ranchercompanion.net.StableRows;
import io.netty.buffer.ByteBufUtil;
import io.netty.buffer.Unpooled;
import java.util.List;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.StreamCodec;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * The coats for the MineColonies lists' Coat sort (Shane, 2026-12-20) travel in their own optional payload, RowCoats, so a
 * game one release behind joins either way: the server sends it only to a game that has its channel, and the lists' own
 * formats (ColonyRoster, StableRows; the hut module view is not changed either) stay byte for byte as 0.11.17 writes them.
 */
@GameTestHolder(RancherCompanion.ID)
@PrefixGameTestTemplate(false)
public final class RowCoatsTests {
    private RowCoatsTests() {}

    private static final UUID A = new UUID(1, 2), B = new UUID(3, 4);

    private static <T> String hex(GameTestHelper t, StreamCodec<RegistryFriendlyByteBuf, T> codec, T value) {
        var buf = new RegistryFriendlyByteBuf(Unpooled.buffer(), t.getLevel().registryAccess());
        codec.encode(buf, value);
        return ByteBufUtil.hexDump(buf);
    }

    private static <T> T back(GameTestHelper t, StreamCodec<RegistryFriendlyByteBuf, T> codec, T value) {
        var buf = new RegistryFriendlyByteBuf(Unpooled.buffer(), t.getLevel().registryAccess());
        codec.encode(buf, value);
        return codec.decode(buf);
    }

    /** a game without the channel (0.11.17, or the test's mock player) gets nothing and nothing fails */
    @SuppressWarnings("removal")
    @GameTest(template = "floor", timeoutTicks = 20)
    public static void aGameWithoutRowCoatsIsSentNothing(GameTestHelper t) {
        var p = t.makeMockServerPlayerInLevel();
        if (RowCoats.send(p, List.of(A, B))) t.fail("RowCoats went to a game without its channel");
        t.succeed();
    }

    @GameTest(template = "floor", timeoutTicks = 20)
    public static void rowCoatsReadBack(GameTestHelper t) {
        var v = new RowCoats(List.of(new RowCoats.Row(A, 9), new RowCoats.Row(B, 35)));
        if (!back(t, RowCoats.CODEC, v).equals(v)) t.fail("RowCoats did not read back");
        t.succeed();
    }

    /** the lists' formats as 0.11.17 writes them (these bytes were taken from its unchanged codecs) */
    static final String STABLE_ROWS = "0000007fffffe0400108000341736808000448657265",
        COLONY_ROSTER = "05486176656e02010401000000000000000100000000000000020800034173680353616d0105746f776572000001400000604615636f6c6f6e792e7374617475732e6f6e5f6475747941a0000041c000004100000046";

    @GameTest(template = "floor", timeoutTicks = 20)
    public static void theListsFormatsAreAsBefore(GameTestHelper t) {
        String stable = hex(t, StableRows.CODEC, new StableRows(new BlockPos(1, 64, -2), List.of(new StableRows.Row(Component.literal("Ash"), Component.literal("Here")))));
        String colony = hex(t, ColonyRoster.CODEC, new ColonyRoster("Haven", 2, 1, 4, List.of(new ColonyRoster.Row(A, Component.literal("Ash"), "Sam", 1, "tower",
            new BlockPos(5, 70, 6), "colony.status.on_duty", 20f, 24f, 8f, 70))));
        if (!stable.equals(STABLE_ROWS)) t.fail("StableRows changed: " + stable);
        if (!colony.equals(COLONY_ROSTER)) t.fail("ColonyRoster changed: " + colony);
        t.succeed();
    }
}
