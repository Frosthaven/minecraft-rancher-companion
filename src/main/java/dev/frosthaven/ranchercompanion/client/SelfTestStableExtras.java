package dev.frosthaven.ranchercompanion.client;

import static dev.frosthaven.ranchercompanion.client.SelfTest.close;
import static dev.frosthaven.ranchercompanion.client.SelfTest.cmd;
import static dev.frosthaven.ranchercompanion.client.SelfTest.mc;
import static dev.frosthaven.ranchercompanion.client.SelfTest.quiet;
import static dev.frosthaven.ranchercompanion.client.SelfTest.step;
import static dev.frosthaven.ranchercompanion.client.SelfTest.stepUntil;

import dev.frosthaven.ranchercompanion.RancherCompanion;
import dev.frosthaven.ranchercompanion.compat.minecolonies.stable.StableLiveKit;
import dev.frosthaven.ranchercompanion.compat.minecolonies.stable.StableSelfKit;
import dev.frosthaven.ranchercompanion.entity.DrekkiEntity;
import dev.frosthaven.ranchercompanion.ranch.Ranch;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;

/**
 * Part 3 in the real game, after the live colony scene (SelfTestStableLive) at a level 5 stable: the Blacksmith's and the
 * Fletcher's recipe lists with our gear, the rancher putting colony-given barding on a guard drekki and a saddlebag on a
 * courier drekki (both asked for from the warehouse, brought by the courier), repairing worn iron barding with ingots
 * from the warehouse, a colonist petting a drekki and that citizen's happiness page. Screenshots selftest_NN_extra_*.png.
 */
final class SelfTestStableExtras {
    private SelfTestStableExtras() {}

    private static <T> T on(java.util.function.Supplier<T> f) {
        var s = mc().getSingleplayerServer();
        if (s == null) return null;
        return s.isSameThread() ? f.get() : s.submit(f).join();
    }

    private static ServerPlayer sp() { var s = mc().getSingleplayerServer(); return s == null ? null : s.getPlayerList().getPlayer(mc().player.getUUID()); }

    private static void look(BlockPos from, double dy, BlockPos to) {
        cmd("tp @s " + (from.getX() + 0.5) + " " + (from.getY() + dy) + " " + (from.getZ() + 0.5) + " facing " + (to.getX() + 0.5) + " " + (to.getY() + 1) + " " + (to.getZ() + 0.5));
    }

    private static DrekkiEntity live(java.util.UUID id) { return on(() -> Ranch.liveOf(id)); }

    private static java.util.UUID[] ids;
    private static int waits;

    /** the camera a few blocks from this entity where nothing stands between them (the stall's walls), facing it */
    private static void clearLook(net.minecraft.world.entity.Entity e) {
        if (e == null) return;
        var eye = e.position().add(0, e.getBbHeight() * 0.6, 0);
        int[][] offs = {{3, 2, 3}, {-3, 2, 3}, {3, 2, -3}, {-3, 2, -3}, {0, 2, 4}, {4, 2, 0}, {-4, 2, 0}, {0, 2, -4}, {2, 1, 2}, {-2, 1, 2}, {2, 1, -2}, {-2, 1, -2}};
        for (int[] o : offs) {
            var cam = eye.add(o[0], o[1], o[2]);
            var hit = mc().level.clip(new net.minecraft.world.level.ClipContext(cam, eye, net.minecraft.world.level.ClipContext.Block.COLLIDER, net.minecraft.world.level.ClipContext.Fluid.NONE, e));
            if (hit.getType() == net.minecraft.world.phys.HitResult.Type.MISS && mc().level.getBlockState(net.minecraft.core.BlockPos.containing(cam)).isAir()) {
                cmd("tp @s " + cam.x + " " + (cam.y - 1.62) + " " + cam.z + " facing " + eye.x + " " + eye.y + " " + eye.z);
                return;
            }
        }
    }

    /**
     * The camera beside two things (a petter and its drekki, the rancher and its trough), both in frame: off to one side
     * of the line between them and a little up, the first side with a clear view of both.
     */
    static void pairLook(net.minecraft.world.phys.Vec3 a, net.minecraft.world.phys.Vec3 b) {
        var mid = a.add(b).scale(0.5);
        double dx = b.x - a.x, dz = b.z - a.z, len = Math.sqrt(dx * dx + dz * dz);
        double px = len < 0.3 ? 0 : -dz / len, pz = len < 0.3 ? 1 : dx / len, back = 3.5 + len / 2;
        double[][] sides = {{px, pz}, {-px, -pz}, {0, 1}, {1, 0}, {-1, 0}, {0, -1}};
        for (double[] d : sides) for (double k : new double[]{back, back * 0.7}) {
            var cam = mid.add(d[0] * k, 1.8, d[1] * k);
            if (!mc().level.getBlockState(net.minecraft.core.BlockPos.containing(cam)).isAir()) continue;
            boolean clear = true;
            for (var t : new net.minecraft.world.phys.Vec3[]{a, b})
                if (mc().level.clip(new net.minecraft.world.level.ClipContext(cam, t, net.minecraft.world.level.ClipContext.Block.COLLIDER, net.minecraft.world.level.ClipContext.Fluid.NONE,
                    net.minecraft.world.phys.shapes.CollisionContext.empty())).getType() != net.minecraft.world.phys.HitResult.Type.MISS) clear = false;
            if (!clear) continue;
            cmd("tp @s " + cam.x + " " + (cam.y - 1.62) + " " + cam.z + " facing " + mid.x + " " + mid.y + " " + mid.z);
            return;
        }
    }

    /** the camera 5 blocks off and 3 up from this drekki, facing it, then a shot */
    private static void show(String name, int i) {
        /* held still for the shot, the camera placed by the server's copy (the client may not have a far guard loaded) */
        quiet(name + "_camera", 20, () -> { DrekkiEntity d = live(ids[i]); if (d != null) { on(() -> { d.setNoAi(true); return null; }); clearLook(d); } });
        step(name, 30, () -> {}, () -> { DrekkiEntity d = live(ids[i]); return d != null && mc().level.getEntity(d.getId()) != null; });
        quiet(name + "_free", 1, () -> { DrekkiEntity d = live(ids[i]); if (d != null) on(() -> { d.setNoAi(false); return null; }); });
    }

    static void steps(BlockPos c) {
        BlockPos h = c.offset(5, 0, -3);
        quiet("extra_setup", 100, () -> { close(); cmd("tick rate 20"); on(() -> { StableLiveKit.extrasSetup(sp().serverLevel(), c); return null; }); });
        /* the crafters' lists: MineColonies' own windows, the pre-taught recipes included */
        quiet("extra_smith_walk", 20, () -> look(StableLiveKit.smith.offset(2, 0, 2), 1.6, StableLiveKit.smith));
        stepUntil("extra_blacksmith_open", 40, 90, () -> {}, () -> { int n = StableSelfKit.anyWindow() ? 1 : StableSelfKit.openCrafter(StableLiveKit.smith);  /* the recipes come on its colony tick */
            if (n > 0) RancherCompanion.LOG.info("[selftest] blacksmith window open"); return n > 0; });
        step("extra_blacksmith_recipes", 20, StableSelfKit::scrollToOurs, StableSelfKit::anyWindow);
        quiet("extra_fletcher_walk", 20, () -> { close(); look(StableLiveKit.fletcher.offset(2, 0, 2), 1.6, StableLiveKit.fletcher); });
        stepUntil("extra_fletcher_open", 40, 90, () -> {}, () -> { int n = StableSelfKit.anyWindow() ? 1 : StableSelfKit.openCrafter(StableLiveKit.fletcher);
            if (n > 0) RancherCompanion.LOG.info("[selftest] fletcher window open"); return n > 0; });
        step("extra_fletcher_recipes", 20, StableSelfKit::scrollToOurs, StableSelfKit::anyWindow);
        if (Boolean.getBoolean("rancher_companion.selftest.crafters")) return;  /* -Prancher_crafters: the crafter windows only */
        /* gear and repair through the colony */
        quiet("extra_drekki", 40, () -> { close(); ids = on(() -> StableLiveKit.extrasDrekki(sp().serverLevel(), sp())); cmd("tick rate 60"); });
        stepUntil("extra_guard_barding", 40, 1500, () -> {}, () -> {
            on(() -> { StableLiveKit.feed(); return null; });
            DrekkiEntity g = live(ids[0]);
            if (g != null) look(g.blockPosition().offset(3, 0, 3), 1.6, g.blockPosition());
            if (waits++ % 10 == 0) RancherCompanion.LOG.info("[selftest] extra gear: guard {}, courier {}, rancher {}", g == null ? "-" : g.bardingSeen(),
                live(ids[1]) == null ? "-" : live(ids[1]).accessory(), (String) on(() -> StableSelfKit.rancherInfo(StableLiveKit.live().stable())));
            return g != null && !g.bardingSeen().isEmpty(); });
        show("extra_guard_barding_shot", 0);
        stepUntil("extra_courier_bag", 40, 1500, () -> {}, () -> {
            on(() -> { StableLiveKit.feed(); return null; });
            DrekkiEntity k = live(ids[1]);
            if (k != null) look(k.blockPosition().offset(3, 0, 3), 1.6, k.blockPosition());
            return k != null && on(() -> !Ranch.liveOf(ids[1]).accessory().isEmpty()); });
        show("extra_courier_bag_shot", 1);
        stepUntil("extra_repaired", 40, 1500, () -> {}, () -> {
            on(() -> { StableLiveKit.feed(); return null; });
            DrekkiEntity r = live(ids[2]);
            if (r != null) look(r.blockPosition().offset(3, 0, 3), 1.6, r.blockPosition());
            return r != null && on(() -> { var b = Ranch.liveOf(ids[2]).bardingItem(); return b.getDamageValue() < b.getMaxDamage() * 3 / 4; }); });
        show("extra_repaired_shot", 2);
        /* a colonist with nothing to do pets a drekki */
        quiet("extra_petter", 40, () -> { cmd("tick rate 20"); on(() -> { StableLiveKit.petterAt(sp().serverLevel(), h.offset(0, 0, 5)); return null; }); });
        stepUntil("extra_colonist_pets", 10, 1200, () -> {}, () -> {
            Integer pid = on(StableLiveKit::petterEntityId);
            if (pid != null && pid >= 0) clearLook(mc().level.getEntity(pid));
            for (var e : on(() -> Ranch.roster(sp().server).at(dev.frosthaven.ranchercompanion.ranch.Roster.at(sp().serverLevel(), h))))
                on(() -> { var d = Ranch.liveOf(e.id); if (d != null) dev.frosthaven.ranchercompanion.compat.minecolonies.ColonyTestKit.petDue(d); return null; });
            return on(StableLiveKit::petterHappiness) > 1; });
        quiet("extra_pet_camera", 1, () -> { var d = mc().level.getEntity(dev.frosthaven.ranchercompanion.compat.minecolonies.CitizenPets.lastPetDrekki);
            Integer pid = on(StableLiveKit::petterEntityId);
            var p = pid == null || pid < 0 ? null : mc().level.getEntity(pid);
            if (d != null && p != null) pairLook(p.position().add(0, 1.2, 0), d.position().add(0, d.getBbHeight() * 0.5, 0)); else if (d != null) clearLook(d); });
        step("extra_colonist_pets_close", 8, () -> {}, () -> true);
        quiet("extra_happiness_sync", 60, () -> {});  /* the citizen's view is sent a moment later */
        step("extra_happiness_window", 40, () -> StableSelfKit.openHappiness(on(StableLiveKit::colonyId), on(StableLiveKit::petterId)), StableSelfKit::happinessShown);
        /* the builder takes the stable down (a survival builder mines our blocks): no hatchery left, the jobs end */
        quiet("extra_deconstruct", 20, () -> { close(); on(() -> { StableLiveKit.requestRemoval(sp()); return null; }); cmd("tick rate 100"); });
        stepUntil("extra_deconstructed", 40, 1500, () -> look(h.offset(8, 8, 16), 0, h), () -> {
            on(() -> { StableLiveKit.feed(); return null; });
            String why = on(() -> StableLiveKit.removed(sp().serverLevel(), ids[0]));
            if (waits++ % 10 == 0) RancherCompanion.LOG.info("[selftest] extra deconstruction: {}; {}", why, (String) on(StableLiveKit::progress));
            return why == null; });
        quiet("extra_end", 20, () -> { close(); cmd("tick rate 20"); });
    }
}
