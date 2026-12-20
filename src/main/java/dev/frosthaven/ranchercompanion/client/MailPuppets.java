package dev.frosthaven.ranchercompanion.client;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.frosthaven.ranchercompanion.RancherCompanion;
import dev.frosthaven.ranchercompanion.entity.DrekkiEntity;
import dev.frosthaven.ranchercompanion.look.Anim;
import dev.frosthaven.ranchercompanion.net.MailRun;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.common.NeoForge;

/**
 * The couriers' runs near a mailbox (spec, Mail; MailRun): a display copy of the drekki that only this game draws, never
 * in the level's entity list (nothing to click, hit, lead or pick up, nothing saved, nothing left when a chunk unloads or
 * the player leaves). It runs along a straight line on the ground at the mailbox's height, fading (DrekkiRenderer.fade),
 * and poofs where the run starts or ends out of sight.
 */
public final class MailPuppets {
    private MailPuppets() {}

    /** one run: its packet, its display drekki, the leg length and the ticks so far */
    private static final class Run {
        final MailRun r;
        final DrekkiEntity d;
        final Level level;
        final int leg;
        int t;
        Run(MailRun r, DrekkiEntity d, Level level, int leg) { this.r = r; this.d = d; this.level = level; this.leg = leg; }
        int length() { return r.kind() == MailRun.VISIT ? leg * 2 + MailRun.PAUSE : leg; }
    }

    private static final List<Run> RUNS = new ArrayList<>();

    public static void register() {
        NeoForge.EVENT_BUS.addListener(ClientTickEvent.Post.class, e -> tick());
        NeoForge.EVENT_BUS.addListener(RenderLevelStageEvent.class, MailPuppets::render);
        NeoForge.EVENT_BUS.addListener(net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent.LoggingOut.class, e -> RUNS.clear());
        dev.frosthaven.ranchercompanion.net.DrekkiNet.onMailRun = MailPuppets::start;
    }

    /** how many runs this game shows now (the self test) */
    public static int shown() { return RUNS.size(); }

    /** the alpha of the first run now (the self test's frames), -1 without one */
    public static float firstAlpha() { return RUNS.isEmpty() ? -1 : alpha(RUNS.get(0), 0); }

    /** the self test: where the first run waits at its mailbox and the way it faces {x, y, z, yaw}, or null while none waits */
    static double[] firstWaiting() {
        if (RUNS.isEmpty()) return null;
        Run run = RUNS.get(0);
        if (run.r.kind() != MailRun.VISIT || run.t < run.leg || run.t >= run.leg + MailRun.PAUSE) return null;
        Vec3 p = pos(run, 0);
        return new double[]{p.x, p.y, p.z, run.r.direction().getOpposite().toYRot()};
    }

    /** at most this many runs show at once; more are skipped */
    static final int MAX = 6;

    static void start(MailRun r) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || RUNS.size() >= MAX) return;
        DrekkiEntity d = RancherCompanion.DREKKI.get().create(mc.level);
        if (d == null) return;
        CompoundTag look = r.look().copy();
        look.putBoolean("NoAI", true);
        d.load(look);
        d.setAnim(Anim.RUN, 0);
        Run run = new Run(r, d, mc.level, MailRun.legTicks(d.stage(), r.dist()));
        RUNS.add(run);
        if (r.kind() != MailRun.OFF) poof(run, 0);
    }

    /** where it is at tick t of its run (and the way it faces): out = 0 at the mailbox, 1 at the far end */
    private static double out(Run run, float t) {
        int leg = run.leg;
        return switch (run.r.kind()) {
            case MailRun.OFF -> Math.min(1, t / leg);
            case MailRun.IN -> 1 - Math.min(1, t / leg);
            default -> t < leg ? 1 - t / leg : t < leg + MailRun.PAUSE ? 0 : Math.min(1, (t - leg - MailRun.PAUSE) / leg);
        };
    }

    /** running away: facing out; coming in or waiting: facing the mailbox */
    private static boolean leaving(Run run, float t) {
        return run.r.kind() == MailRun.OFF || run.r.kind() == MailRun.VISIT && t >= run.leg + MailRun.PAUSE;
    }

    /** fully there at the mailbox, nothing at the far end, fading fast on the way out (a third left halfway, the poof at
     *  the end); the run in is the same backwards */
    static float alpha(Run run, float partial) {
        double o = Math.max(0, Math.min(1, out(run, run.t + partial)));
        return (float) Math.pow(1 - o, 1.5);
    }

    private static Vec3 pos(Run run, float partial) {
        var dir = run.r.direction();
        double o = out(run, run.t + partial) * run.r.dist();
        return new Vec3(run.r.x() + dir.getStepX() * o, run.r.y(), run.r.z() + dir.getStepZ() * o);
    }

    static void tick() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.isPaused()) return;
        RUNS.removeIf(run -> run.level != mc.level);
        for (var it = RUNS.iterator(); it.hasNext(); ) {
            Run run = it.next();
            run.t++;
            run.d.tickCount++;
            boolean pause = run.r.kind() == MailRun.VISIT && run.t >= run.leg && run.t < run.leg + MailRun.PAUSE;
            Anim want = pause ? Anim.IDLE : Anim.RUN;
            if (run.d.anim() != want) run.d.setAnim(want, 0);
            if (run.d.lineage().sparkle() != null) {  /* its line's effect, where it runs now (render sets the same each frame) */
                Vec3 p = pos(run, 0);
                float yaw = (leaving(run, run.t) ? run.r.direction() : run.r.direction().getOpposite()).toYRot();
                run.d.setPos(p); run.d.yBodyRot = yaw;
                DrekkiParticles.puppet(run.d, alpha(run, 0));
            }
            if (run.t >= run.length()) {
                if (run.r.kind() != MailRun.IN) poof(run, 0);
                it.remove();
            }
        }
    }

    private static void poof(Run run, float partial) {
        Vec3 p = pos(run, partial);
        var rnd = run.level.random;
        for (int i = 0; i < 12; i++)
            run.level.addParticle(ParticleTypes.POOF, p.x + (rnd.nextDouble() - .5) * .5, p.y + .3 + rnd.nextDouble() * .5, p.z + (rnd.nextDouble() - .5) * .5, 0, 0.02, 0);
        run.level.playLocalSound(p.x, p.y, p.z, SoundEvents.CHICKEN_EGG, SoundSource.NEUTRAL, 0.8f, 1.2f, false);
    }

    static void render(RenderLevelStageEvent e) {
        if (e.getStage() != RenderLevelStageEvent.Stage.AFTER_ENTITIES || RUNS.isEmpty()) return;
        Minecraft mc = Minecraft.getInstance();
        Vec3 cam = e.getCamera().getPosition();
        float partial = e.getPartialTick().getGameTimeDeltaPartialTick(false);
        PoseStack ps = e.getPoseStack();
        MultiBufferSource.BufferSource buf = mc.renderBuffers().bufferSource();
        for (Run run : RUNS) {
            float a = alpha(run, partial);
            if (a <= 0.01f) continue;
            Vec3 p = pos(run, partial);
            var dir = run.r.direction();
            float yaw = (leaving(run, run.t + partial) ? dir : dir.getOpposite()).toYRot();
            DrekkiEntity d = run.d;
            d.setPos(p);
            d.setYRot(yaw); d.yRotO = yaw; d.yBodyRot = yaw; d.yBodyRotO = yaw; d.yHeadRot = yaw; d.yHeadRotO = yaw;
            int light = LevelRenderer.getLightColor(run.level, BlockPos.containing(p.x, p.y + 0.5, p.z));
            DrekkiRenderer.fade = a;
            try {
                mc.getEntityRenderDispatcher().render(d, p.x - cam.x, p.y - cam.y, p.z - cam.z, yaw, partial, ps, buf, light);
            } finally { DrekkiRenderer.fade = 1f; }
            buf.endBatch();
        }
    }
}
