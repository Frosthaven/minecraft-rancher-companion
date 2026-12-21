package dev.frosthaven.ranchercompanion.client;

import static dev.frosthaven.ranchercompanion.client.SelfTest.cmd;
import static dev.frosthaven.ranchercompanion.client.SelfTest.close;
import static dev.frosthaven.ranchercompanion.client.SelfTest.mc;
import static dev.frosthaven.ranchercompanion.client.SelfTest.quiet;
import static dev.frosthaven.ranchercompanion.client.SelfTest.step;
import static dev.frosthaven.ranchercompanion.client.SelfTest.stepSeen;
import static dev.frosthaven.ranchercompanion.client.SelfTest.stepUntil;

import dev.frosthaven.ranchercompanion.block.AdventureBoardBlock;
import dev.frosthaven.ranchercompanion.block.DrekkiBlocks;
import dev.frosthaven.ranchercompanion.block.MailboxBlock;
import dev.frosthaven.ranchercompanion.compat.minecolonies.stable.StableLiveKit;
import dev.frosthaven.ranchercompanion.compat.minecolonies.stable.StableSelfKit;
import java.util.function.Supplier;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;

/**
 * The Drekki Stable's post corner in the real game (spec, "Drekki Adventure Board": blueprint blocks): the mailbox from
 * level 3 and the board from level 4 inside the yard's east fence. Placer-built levels (SelfTestStable): each level from
 * the front, the mailbox and the board close up, the server's check of their owners and the board's 7 quests. Real
 * builder (SelfTestStableLive with -Prancher_post): the builder's resource list naming the mailbox (level 3) and the
 * board (level 4), and the same check and close ups after its build.
 */
final class SelfTestStablePost {
    private SelfTestStablePost() {}

    /** the mailbox and the board's master, from the hatchery (tools/stable_blueprints.py MAILBOX_AT, BOARD_AT) */
    static final BlockPos MAILBOX = new BlockPos(6, 0, 10), BOARD = new BlockPos(6, 0, 12);

    private static <T> T on(Supplier<T> f) {
        var s = mc().getSingleplayerServer();
        if (s == null) return null;
        return s.isSameThread() ? f.get() : s.submit(f).join();
    }

    private static ServerPlayer sp() { var s = mc().getSingleplayerServer(); return s == null ? null : s.getPlayerList().getPlayer(mc().player.getUUID()); }

    /** the camera here (eye at y + dy), looking at that spot (+ ty) */
    private static void look(BlockPos from, double dy, BlockPos to, double ty) {
        cmd("gamemode spectator");
        cmd("tp @s " + (from.getX() + 0.5) + " " + (from.getY() + dy) + " " + (from.getZ() + 0.5) + " facing " + (to.getX() + 0.5) + " " + (to.getY() + ty) + " " + (to.getZ() + 0.5));
    }

    /** the whole stable from the front, a little to the west so the board (facing west into the yard) shows its face;
     *  the same spot at every level */
    static void frontShot(BlockPos h) { look(h.offset(-12, 6, 30), 0, h.offset(0, 2, 8), 0); }

    static boolean mailboxSeen(BlockPos h) { return mc().level.getBlockState(h.offset(MAILBOX)).getBlock() instanceof MailboxBlock; }
    static boolean boardSeen(BlockPos h) { return mc().level.getBlockState(h.offset(BOARD)).getBlock() instanceof AdventureBoardBlock; }

    /** a placer-built level's pictures and checks (levels 3 to 5) */
    static void shots(BlockPos h, int lv, Supplier<Object> stable, String prefix) {
        step(prefix + "_level" + lv + "_front", 30, () -> { close(); Caption.hide(); frontShot(h); }, () -> lv < 3 || mailboxSeen(h));
        step(prefix + "_level" + lv + "_post_checked", 1, () -> {}, () -> {
            String why = on(() -> StableSelfKit.postCorner(stable.get(), sp()));
            if (why != null) dev.frosthaven.ranchercompanion.RancherCompanion.LOG.warn("[selftest] level {} post corner: {}", lv, why);
            return why == null; });
        if (lv == 3 || prefix.equals("live")) step(prefix + "_level" + lv + "_mailbox_close", 30, () -> look(h.offset(4, 0, 9), 1.3, h.offset(MAILBOX), 0.55), () -> mailboxSeen(h));
        if (lv >= 4 && (lv == 4 || prefix.equals("live"))) step(prefix + "_level" + lv + "_board_close", 30, () -> look(h.offset(3, 0, 12), 1.62, h.offset(BOARD), 1.0), () -> boardSeen(h));
        if (lv == 5) step(prefix + "_level5_post_corner", 30, () -> look(h.offset(1, 0, 15), 1.62, h.offset(6, 0, 11), 0.8), () -> mailboxSeen(h) && boardSeen(h));
    }

    /** the real builder's resource list for a level: waits (every tick, so a short stage is seen) until its work order
     *  needs the mailbox (level 3) or the board (level 4), opens the builder hut's resources tab scrolled to that row,
     *  then closes it */
    static void resources(int lv) {
        var item = (lv == 3 ? DrekkiBlocks.MAILBOX : DrekkiBlocks.ADVENTURE_BOARD).get().asItem();
        int[] tries = {0};
        quiet("live_resources_l" + lv + "_rate", 5, () -> cmd("tick rate 20"));  /* the stage that asks for it lasts long enough to see */
        stepSeen("live_resources_l" + lv + "_needed", 5, 900, () -> {}, () -> {
            boolean need = Boolean.TRUE.equals(on(() -> StableLiveKit.builderNeeds(item)));
            if (tries[0]++ % 200 == 0 || need) dev.frosthaven.ranchercompanion.RancherCompanion.LOG.info("[selftest] builder needs {}: {}; {}", item, need, on(StableLiveKit::builderNeeds));
            return need; });
        /* beside the builder's hut: MineColonies sends a colony's building views only to players near it */
        quiet("live_resources_l" + lv + "_open", 60, () -> { BlockPos b = on(StableLiveKit::builderHut); look(b.offset(3, 0, 4), 1.62, b, 1); cmd("gamemode creative"); });
        /* the client's copy of the list comes a moment after the order: open (again) until the window lists the item */
        stepUntil("live_resources_l" + lv, 20, 30, () -> {}, () -> {
            if (StableSelfKit.scrollResourcesTo(item)) return true;
            close();
            StableSelfKit.openBuilderResources(on(StableLiveKit::builderHut));
            return false; });
        quiet("live_resources_l" + lv + "_close", 10, () -> { close(); cmd("tick rate 100"); });
    }
}
