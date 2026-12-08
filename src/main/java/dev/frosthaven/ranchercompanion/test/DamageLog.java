package dev.frosthaven.ranchercompanion.test;

import dev.frosthaven.ranchercompanion.RancherCompanion;
import dev.frosthaven.ranchercompanion.combat.CombatGoals;
import dev.frosthaven.ranchercompanion.entity.DrekkiEntity;
import dev.frosthaven.ranchercompanion.item.Barding;
import dev.frosthaven.ranchercompanion.item.DrekkiItems;
import dev.frosthaven.ranchercompanion.life.Life;
import dev.frosthaven.ranchercompanion.look.Anim;
import dev.frosthaven.ranchercompanion.look.Diet;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Husk;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** Logged fights for the damage report (not gates; the "damage log" logger): a Mature's damage a second against a
 *  husk with no armor and plenty of health, and the time a breath costs a Cooked drekki's throwing. */
@GameTestHolder(RancherCompanion.ID)
@PrefixGameTestTemplate(false)
public final class DamageLog {
    private DamageLog() {}

    private static final org.slf4j.Logger LOG = org.slf4j.LoggerFactory.getLogger("damage log");
    private static final BlockPos MID = RangedMoveTests.MID;

    private static CombatGoals.Attack attack(DrekkiEntity d) {
        for (var w : d.goalSelector.getAvailableGoals()) if (w.getGoal() instanceof CombatGoals.Attack a) return a;
        return null;
    }

    /** a Mature of this diet in netherite on a husk for `ticks` after its first hit: damage a second; the husk walks at it
     *  (ai) or stands */
    private static void dps(GameTestHelper t, Diet diet, boolean ai, int ticks) {
        RangedMoveTests.arena(t);
        ServerPlayer p = LifeTests.player(t);
        DrekkiEntity d = RangedMoveTests.drekki(t, p, diet, MID, MID.offset(0, 0, 3));
        d.setBardingItem(new ItemStack(DrekkiItems.BARDING.get(Barding.NETHERITE).get()));
        d.abilityAt = 0;
        Husk h = RangedMoveTests.husk(t, MID.offset(0, 0, diet == Diet.COOKED ? -11 : -3), ai);
        h.getAttribute(Attributes.ARMOR).setBaseValue(0);
        h.getAttribute(Attributes.MAX_HEALTH).setBaseValue(1000);
        h.setHealth(1000);
        h.getAttribute(Attributes.ATTACK_DAMAGE).setBaseValue(0);  /* it walks at the drekki but does not wear it down */
        RangedMoveTests.order(d, h);
        int[] first = {-1}, now = {0};
        t.onEachTick(() -> {
            now[0]++;
            d.setHealth(d.getMaxHealth());
            if (h.getTarget() != d) h.setTarget(d);
            if (first[0] < 0 && h.getHealth() < 1000) first[0] = now[0];
            if (first[0] >= 0 && now[0] - first[0] >= ticks) {
                LOG.info("{} netherite, all B, husk {}: {} damage in {} s = {} a second", diet, ai ? "walking at it" : "standing",
                    1000 - h.getHealth(), ticks / 20f, String.format("%.2f", (1000 - h.getHealth()) / (ticks / 20f)));
                h.discard();
                t.succeed();
                first[0] = Integer.MIN_VALUE / 2;
            }
        });
    }

    @GameTest(template = "field", timeoutTicks = 1500, required = false, batch = "damage_log")
    public static void rawNetheriteWithPounce(GameTestHelper t) { dps(t, Diet.RAW, false, 1200); }

    @GameTest(template = "field", timeoutTicks = 1500, required = false, batch = "damage_log")
    public static void cookedNetheriteWithDash(GameTestHelper t) { dps(t, Diet.COOKED, true, 1200); }

    /** the time a breath costs a Cooked Mature's throwing: from the dash's start until it starts its next throw */
    @GameTest(template = "field", timeoutTicks = 1200, required = false, batch = "damage_log")
    public static void breathCost(GameTestHelper t) {
        RangedMoveTests.arena(t);
        ServerPlayer p = LifeTests.player(t);
        DrekkiEntity d = RangedMoveTests.drekki(t, p, Diet.COOKED, MID, MID.offset(0, 0, 3));
        d.setBardingItem(new ItemStack(DrekkiItems.BARDING.get(Barding.IRON).get()));
        Husk h = RangedMoveTests.husk(t, MID.offset(0, 0, -12), true);
        h.getAttribute(Attributes.MAX_HEALTH).setBaseValue(1000);
        h.setHealth(1000);
        h.getAttribute(Attributes.ATTACK_DAMAGE).setBaseValue(0);
        RangedMoveTests.order(d, h);
        int[] now = {0}, dashAt = {-1}, breathAt = {-1}, runs = {0};
        long[] sum = {0};
        boolean[] wasBall = {false};
        t.onEachTick(() -> {
            now[0]++;
            d.setHealth(d.getMaxHealth());
            if (h.getTarget() != d) h.setTarget(d);
            if (now[0] == 60) d.abilityAt = 0;  /* a throw or two first, then the breath is ready */
            var a = attack(d);
            if (dashAt[0] < 0 && a != null && a.dashing()) dashAt[0] = now[0];
            if (dashAt[0] >= 0 && breathAt[0] < 0 && d.action() == Anim.BREATH) breathAt[0] = now[0];
            boolean ball = d.action() == Anim.BALL;
            if (ball && !wasBall[0] && dashAt[0] >= 0 && breathAt[0] >= 0) {
                LOG.info("breath cost: dash {} ticks, breath to next throw {} ticks, {} ticks in all (distance at the throw {})", breathAt[0] - dashAt[0],
                    now[0] - breathAt[0], now[0] - dashAt[0], String.format("%.1f", RangedMoveTests.flat(d, h)));
                sum[0] += now[0] - dashAt[0];
                dashAt[0] = -1; breathAt[0] = -1;
                if (++runs[0] == 3) {
                    LOG.info("breath cost: {} ticks on average over 3", sum[0] / 3f);
                    h.discard();
                    t.succeed();
                } else d.abilityAt = 0;
            }
            wasBall[0] = ball;
        });
    }
}
