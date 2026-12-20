package dev.frosthaven.ranchercompanion.client;

import static dev.frosthaven.ranchercompanion.client.SelfTest.close;
import static dev.frosthaven.ranchercompanion.client.SelfTest.cmd;
import static dev.frosthaven.ranchercompanion.client.SelfTest.ds;
import static dev.frosthaven.ranchercompanion.client.SelfTest.mc;
import static dev.frosthaven.ranchercompanion.client.SelfTest.quiet;
import static dev.frosthaven.ranchercompanion.client.SelfTest.step;
import static dev.frosthaven.ranchercompanion.client.SelfTest.useOn;

import dev.frosthaven.ranchercompanion.RancherCompanion;
import dev.frosthaven.ranchercompanion.client.screen.DrekkiScreen;
import dev.frosthaven.ranchercompanion.client.screen.HatcheryScreen;
import dev.frosthaven.ranchercompanion.entity.DrekkiEntity;
import dev.frosthaven.ranchercompanion.item.CreativeEggItem;
import dev.frosthaven.ranchercompanion.look.Astral;
import dev.frosthaven.ranchercompanion.look.Lineage;
import dev.frosthaven.ranchercompanion.ranch.Ranch;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.neoforged.neoforge.client.event.RenderFrameEvent;
import net.neoforged.neoforge.common.NeoForge;

/**
 * Every line's effect in a screen model (`./gradlew runSelfTestMail -Prancher_fx`; Shane, 2026-12-20): the drekki screen's
 * portrait once per line with an effect (two frames each, `fx_<line>_1/2`), then the cost of the effects in a hatchery
 * roster full of effect lines: frame times with the screen effects on and off, alternated, logged as `[fx cost]`.
 */
final class SelfTestFx {
    private SelfTestFx() {}

    /** frame times in nanoseconds while a measure runs */
    private static final List<Long> FRAMES = new ArrayList<>();
    private static volatile boolean measuring;
    private static long last;
    private static boolean listening;

    private static void onFrame(RenderFrameEvent.Post e) {
        long now = System.nanoTime();
        if (measuring && last != 0) FRAMES.add(now - last);
        last = now;
    }

    private static void start(boolean effects) {
        if (!listening) { NeoForge.EVENT_BUS.addListener(SelfTestFx::onFrame); listening = true; }
        DrekkiParticles.screens = effects;
        FRAMES.clear(); last = 0; DrekkiParticles.screenNanos = 0; DrekkiParticles.modelNanos = 0; measuring = true;
    }

    private static void stop(String what) {
        measuring = false;
        List<Long> f = new ArrayList<>(FRAMES);
        f.sort(Long::compare);
        if (f.isEmpty()) { RancherCompanion.LOG.warn("[fx cost] {}: no frames", what); return; }
        double mean = f.stream().mapToLong(Long::longValue).average().orElse(0) / 1e6;
        RancherCompanion.LOG.info("[fx cost] {}: {} frames, mean {} ms, median {} ms, p95 {} ms; effects {} ms a frame, models {} ms a frame", what, f.size(),
            String.format(Locale.ROOT, "%.3f", mean), String.format(Locale.ROOT, "%.3f", f.get(f.size() / 2) / 1e6),
            String.format(Locale.ROOT, "%.3f", f.get((int) (f.size() * 0.95)) / 1e6),
            String.format(Locale.ROOT, "%.4f", DrekkiParticles.screenNanos / 1e6 / f.size()), String.format(Locale.ROOT, "%.4f", DrekkiParticles.modelNanos / 1e6 / f.size()));
        DrekkiParticles.screens = true;
    }

    private static HatcheryScreen hs() { return mc().screen instanceof HatcheryScreen s ? s : null; }

    static void steps(BlockPos o, BlockPos hatch) {
        SelfTestMail.setup(o);
        /* the portrait: the checked-out pup set to each line with an effect, Mature */
        step("fx_screen_open", 30, () -> { close(); SelfTest.near(SelfTest.pup()); SelfTest.interact("open its screen"); }, () -> ds() != null);
        quiet("fx_pointer", 5, () -> { mc().options.hideGui = true; DrekkiScreen.testMouse = new int[]{ds().getGuiLeft() - 40, ds().getGuiTop() + 60}; });
        for (int i = Lineage.BLOODLINES; i < Lineage.COUNT; i++) {
            Lineage l = Lineage.of(i);
            if (l.sparkle() == null) continue;
            int line = i;
            String name = l.name().toLowerCase(Locale.ROOT);
            quiet("fx_set_" + name, 2, () -> SelfTest.life(d -> { d.setLook(3, line, 1, Astral.SOLAR, 1); d.applyStageHealth(true); }));
            step("fx_" + name + "_1", 50, () -> {}, () -> ds() != null && SelfTest.pup() != null && SelfTest.pup().line() == line);
            step("fx_" + name + "_2", 7, () -> {}, () -> ds() != null);
        }
        quiet("fx_screen_close", 10, () -> { DrekkiScreen.testMouse = null; close(); });
        /* the roster: twelve Matures of effect lines at the hatchery */
        quiet("fx_herd", 60, () -> {
            var server = mc().getSingleplayerServer();
            java.util.UUID me = mc().player.getUUID();
            if (server != null) server.execute(() -> {
                var p = server.getPlayerList().getPlayer(me);
                var r = Ranch.roster(server);
                int n = 0;
                for (int i = Lineage.BLOODLINES; i < Lineage.COUNT && n < 12; i++) {
                    if (Lineage.of(i).sparkle() == null) continue;
                    dev.frosthaven.ranchercompanion.ranch.Nest.putEgg(p, hatch, CreativeEggItem.egg(4));
                    dev.frosthaven.ranchercompanion.ranch.Nest.hatch(p, hatch);
                    var mine = r.of(me);
                    DrekkiEntity d = Ranch.liveOf(mine.get(mine.size() - 1).id);
                    if (d == null) continue;
                    d.setCustomName(Component.literal(Lineage.of(i).name()));
                    d.setLook(3, i, 1, Astral.SOLAR, 1);
                    d.applyStageHealth(true);
                    Ranch.touch(d);
                    n++;
                }
                p.closeContainer();
            });
        });
        quiet("fx_to_hatchery", 20, () -> cmd("tp @s " + (hatch.getX() - 3.5) + " " + hatch.getY() + " " + (hatch.getZ() + 0.5) + " 90 60"));  /* in reach before the click */
        step("fx_roster", 40, () -> {
            mc().options.framerateLimit().set(260); mc().options.enableVsync().set(false);  /* unlimited: the frame time is the work */
            SelfTest.select(8); useOn(hatch, Direction.NORTH); HatcheryScreen.testMouse = new int[]{2, 2};  /* an empty hand: the mailbox in slot 0 would be placed */
        }, () -> { RancherCompanion.LOG.info("[fx cost] roster rows: {}", hs() == null ? -1 : hs().view().rows().size()); return hs() != null && hs().view().rows().size() >= 4; });
        quiet("fx_warm", 100, () -> {});
        for (int run = 1; run <= 3; run++) {
            int r = run;
            quiet("fx_cost_on_" + r, 200, () -> start(true));
            quiet("fx_cost_on_end_" + r, 1, () -> stop("roster, effects on, run " + r));
            quiet("fx_cost_off_" + r, 200, () -> start(false));
            quiet("fx_cost_off_end_" + r, 1, () -> stop("roster, effects off, run " + r));
        }
        step("fx_roster_shot", 10, () -> {}, () -> hs() != null);
    }
}
