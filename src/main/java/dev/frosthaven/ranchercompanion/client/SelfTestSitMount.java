package dev.frosthaven.ranchercompanion.client;

import static dev.frosthaven.ranchercompanion.client.SelfTest.*;
import static dev.frosthaven.ranchercompanion.client.SelfTestTraits.*;

import dev.frosthaven.ranchercompanion.entity.DrekkiEntity;
import net.minecraft.client.CameraType;
import net.minecraft.core.BlockPos;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/**
 * Mounting a resting drekki in the real game (SelfTestMature, section "sitmount"; 2026-12-07: a drekki told to Stay was
 * ridden in its sit pose and slid along): told to Stay it sits; mounted by the real click it stands and walks under the
 * rider's forward key; off its back it is still told to Stay and sits again. Asleep, the click wakes it and it is ridden
 * standing. Pictures in third person.
 */
final class SelfTestSitMount {
    private SelfTestSitMount() {}

    private static boolean riding() { return mc().player.getVehicle() instanceof DrekkiEntity; }

    private static double startX, startZ;

    static void steps(BlockPos ground) {
        quiet("sit_setup", 30, () -> { life(d -> { d.setLook(3, d.line(), d.diet(), d.astral(), d.horn()); d.applyStageHealth(true); d.setSaddle(new ItemStack(Items.SADDLE)); });
            cmd("time set 6000"); cmd("gamerule sendCommandFeedback false"); emptyHand(); near(pup()); });
        quiet("sit_stay", 30, () -> server(m -> dev.frosthaven.ranchercompanion.ranch.Follow.setStay(m, true)));
        step("ride_sitting_before_mount", 30, () -> { mc().gui.getChat().clearMessages(false); DrekkiEntity d = pup();
                if (d != null) cmd("tp @s " + (d.getX() + 4) + " " + d.getY() + " " + (d.getZ() + 3) + " facing " + d.getX() + " " + (d.getY() + 1.2) + " " + d.getZ()); },
            () -> pup() != null && pup().isStaying() && pup().sitsDown());
        step("sit_mounted", 25, () -> { emptyHand(); look(); interact("mount it"); }, () -> riding() && !pup().sitsDown());
        quiet("sit_third_person", 5, () -> { mc().options.setCameraType(CameraType.THIRD_PERSON_BACK); DrekkiEntity d = pup(); startX = d.getX(); startZ = d.getZ();
            mc().options.keyUp.setDown(true); });
        step("ride_mounted_from_sitting_stands", 20, () -> {},
            () -> riding() && !pup().sitsDown() && Math.hypot(pup().getX() - startX, pup().getZ() - startZ) > 2);
        step("ride_mid", 40, () -> {}, () -> riding() && !pup().sitsDown() && Math.hypot(pup().getX() - startX, pup().getZ() - startZ) > 6);
        quiet("sit_stop", 10, () -> mc().options.keyUp.setDown(false));
        quiet("sit_dismount", 20, () -> { mc().options.keyShift.setDown(true); after(4, () -> mc().options.keyShift.setDown(false)); });
        step("ride_off_still_stays", 30, () -> { mc().options.setCameraType(CameraType.FIRST_PERSON); DrekkiEntity d = pup();
                if (d != null) cmd("tp @s " + (d.getX() + 4) + " " + d.getY() + " " + (d.getZ() + 3) + " facing " + d.getX() + " " + (d.getY() + 1.2) + " " + d.getZ()); },
            () -> !riding() && pup() != null && pup().isStaying() && pup().sitsDown());
        /* asleep: the click wakes it and it is ridden standing */
        quiet("sleep_setup", 40, () -> { mc().options.setCameraType(CameraType.FIRST_PERSON); life(d -> d.setSleepingLoop(true)); near(pup()); });
        step("ride_asleep_before_mount", 20, () -> look(), () -> pup() != null && pup().isSleepingLoop());
        step("ride_mounted_from_sleep", 25, () -> { emptyHand(); interact("mount it asleep"); mc().options.setCameraType(CameraType.THIRD_PERSON_BACK); },
            () -> riding() && !pup().isSleepingLoop() && !pup().sitsDown());
        quiet("sleep_end", 20, () -> { mc().options.setCameraType(CameraType.FIRST_PERSON); mc().options.keyShift.setDown(true); after(4, () -> mc().options.keyShift.setDown(false));
            server(m -> dev.frosthaven.ranchercompanion.ranch.Follow.setStay(m, false)); cmd("gamerule sendCommandFeedback true"); });
    }
}
