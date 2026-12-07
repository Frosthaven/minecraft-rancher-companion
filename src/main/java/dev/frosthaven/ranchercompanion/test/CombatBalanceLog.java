package dev.frosthaven.ranchercompanion.test;

import dev.frosthaven.ranchercompanion.entity.DrekkiEntity;
import dev.frosthaven.ranchercompanion.item.Barding;
import dev.frosthaven.ranchercompanion.item.DrekkiItems;
import dev.frosthaven.ranchercompanion.life.Life;
import dev.frosthaven.ranchercompanion.life.Vitals;
import dev.frosthaven.ranchercompanion.look.Astral;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.monster.Husk;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Combat balance measurements (spec, Drekki Stables: Combat balance; report combat-balance.md). A logger, not a gate:
 * each run logs what it measured to the "combat balance" logger and always succeeds, so it is not required (it is out
 * of the required count; Phase 3 review, finding 10). A Mature, Raw diet (bite 4, Pounce 8),
 * Aggressive, with no barding, iron or diamond barding, fights 1 and then 3 unarmored zombies. Husks stand in for
 * zombies: the same stats (20 health, 2 armor, 3 damage a hit), and they do not burn if the test world's time slips
 * to day. No colony is made (fights only), so no claim overlaps another test; MineColonies is only needed for the
 * test namespace (ColonyJobTests.skip). What it cannot measure: MineColonies' own Knights and Rangers (they need a
 * colony, a tower and a citizen; see the report's "To verify in game").
 */
@GameTestHolder("rancher_colonies")
@PrefixGameTestTemplate(false)
public final class CombatBalanceLog {
    private CombatBalanceLog() {}

    private static final Logger LOG = LoggerFactory.getLogger("combat balance");
    /** where the drekki starts, and the first foe 6 blocks ahead (inside its 10-block Aggressive reach) */
    private static final BlockPos DREKKI_AT = new BlockPos(16, 1, 14), FOES_AT = new BlockPos(16, 1, 20);
    /** the measurement stops here and logs "unfinished" (the test's timeout is 2400) */
    private static final int LIMIT = 2300;

    @GameTest(template = "field", timeoutTicks = 2400, batch = "combat_balance", required = false)
    public static void bareMatureVsOneZombie(GameTestHelper t) { fight(t, null, 1); }

    @GameTest(template = "field", timeoutTicks = 2400, batch = "combat_balance", required = false)
    public static void bareMatureVsThreeZombies(GameTestHelper t) { fight(t, null, 3); }

    @GameTest(template = "field", timeoutTicks = 2400, batch = "combat_balance", required = false)
    public static void ironBardingVsOneZombie(GameTestHelper t) { fight(t, Barding.IRON, 1); }

    @GameTest(template = "field", timeoutTicks = 2400, batch = "combat_balance", required = false)
    public static void ironBardingVsThreeZombies(GameTestHelper t) { fight(t, Barding.IRON, 3); }

    @GameTest(template = "field", timeoutTicks = 2400, batch = "combat_balance", required = false)
    public static void diamondBardingVsOneZombie(GameTestHelper t) { fight(t, Barding.DIAMOND, 1); }

    @GameTest(template = "field", timeoutTicks = 2400, batch = "combat_balance", required = false)
    public static void diamondBardingVsThreeZombies(GameTestHelper t) { fight(t, Barding.DIAMOND, 3); }

    /** the "field" template is air only: a stone floor over all of it and a 2-high rim so nothing wanders off */
    private static void arena(GameTestHelper t) {
        for (int x = 0; x < 33; x++) for (int z = 0; z < 33; z++) {
            t.setBlock(new BlockPos(x, 0, z), Blocks.STONE);
            if (x == 0 || z == 0 || x == 32 || z == 32) {
                t.setBlock(new BlockPos(x, 1, z), Blocks.STONE);
                t.setBlock(new BlockPos(x, 2, z), Blocks.STONE);
            }
        }
    }

    /** one measured fight: the drekki (barding of this tier, or none) against this many zombies */
    private static void fight(GameTestHelper t, Barding tier, int count) {
        if (ColonyJobTests.skip(t)) return;
        arena(t);
        t.getLevel().setDayTime(18000);  /* a guard has a night eye (Lunar): awake at night, asleep by day */
        ServerPlayer p = ColonyJobTests.player(t, "Balance");
        DrekkiEntity d = ColonyJobTests.mature(t, p, Astral.LUNAR, DREKKI_AT);
        d.life.stance = Life.Stance.AGGRESSIVE;
        d.syncLife();
        d.applyStageHealth(true);
        if (tier != null) d.setBardingItem(new ItemStack(DrekkiItems.BARDING.get(tier).get()));
        final int bardingMax = d.bardingItem().isEmpty() ? 0 : d.bardingItem().getMaxDamage();
        final float startHealth = d.getHealth();
        final String label = (tier == null ? "no barding" : tier.name().toLowerCase(java.util.Locale.ROOT) + " barding") + " vs " + count + " zombie" + (count == 1 ? "" : "s");

        List<Husk> foes = new ArrayList<>();
        for (int i = 0; i < count; i++) {
            Husk z = t.spawn(EntityType.HUSK, FOES_AT.offset((i - count / 2) * 2, 0, 0));
            z.setTarget(d);
            foes.add(z);
        }
        LOG.info("[{}] start: health {}/{}, armor {}, barding durability {}, at home terrain {}, traits {}, asleep {}",
            label, startHealth, d.getMaxHealth(), d.getArmorValue(), bardingMax, Vitals.atHome(d), d.life.traits, d.isSleepingLoop());

        int[] tick = {0}, firstHit = {-1}, foeHits = {0};
        float[] lastHealth = {startHealth};
        int[] lastWear = {0};
        boolean[] done = {false};
        t.onEachTick(() -> {
            if (done[0]) return;
            tick[0]++;
            int alive = 0;
            for (Husk z : foes) if (z.isAlive()) {
                alive++;
                if (z.getTarget() != d) z.setTarget(d);  /* zombies hunt players; here they keep on the drekki */
                if (firstHit[0] < 0 && z.getHealth() < z.getMaxHealth()) firstHit[0] = tick[0];
            }
            /* hits taken: health down or barding worn since last tick */
            int wear = d.bardingItem().isEmpty() ? bardingMax : d.bardingItem().getDamageValue();
            if (d.getHealth() < lastHealth[0] || wear > lastWear[0]) foeHits[0]++;
            lastHealth[0] = d.getHealth();
            lastWear[0] = wear;
            boolean died = !d.isAlive() || d.life.ghost;
            if (alive == 0 || died || tick[0] >= LIMIT) {
                done[0] = true;
                String end = died ? "drekki died" : alive == 0 ? "all foes dead" : "unfinished at the limit";
                LOG.info("[{}] {} after {} ticks ({} s); first bite at tick {}; hits taken {}; health lost {} of {}; barding durability used {} of {}{}; foes left {}",
                    label, end, tick[0], String.format(java.util.Locale.ROOT, "%.2f", tick[0] / 20f), firstHit[0], foeHits[0],
                    died ? startHealth : startHealth - d.getHealth(), startHealth, wear, bardingMax,
                    bardingMax > 0 && d.bardingItem().isEmpty() ? " (broke)" : "", alive);
                for (Husk z : foes) if (z.isAlive()) z.discard();
                SiteTests.cleanUp(t, p);
                t.succeed();
            }
        });
    }
}
