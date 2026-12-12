package dev.frosthaven.ranchercompanion.client;

import static dev.frosthaven.ranchercompanion.client.SelfTest.at;
import static dev.frosthaven.ranchercompanion.client.SelfTest.cmd;
import static dev.frosthaven.ranchercompanion.client.SelfTest.mc;
import static dev.frosthaven.ranchercompanion.client.SelfTest.quiet;
import static dev.frosthaven.ranchercompanion.client.SelfTest.step;

import dev.frosthaven.ranchercompanion.RancherCompanion;
import dev.frosthaven.ranchercompanion.entity.DrekkiEntity;
import dev.frosthaven.ranchercompanion.item.Barding;
import dev.frosthaven.ranchercompanion.item.DrekkiItems;
import dev.frosthaven.ranchercompanion.look.Astral;
import dev.frosthaven.ranchercompanion.look.Diet;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.monster.Husk;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;

/**
 * 0.10.1's combat balance in the real game (`./gradlew runSelfTestCombat`): the barding tooltip's bite and ball lines
 * (iron, netherite, wood) in the player's inventory and, worn, only the line of the drekki's family (Raw, Cooked), then a Cooked Mature in iron barding against a husk on open ground (the
 * breath dash, then keeping its distance) and inside a small fenced pen (no spot to back off to: it holds). Each step
 * logs the drekki's and the husk's places and distance.
 */
final class SelfTestCombat {
    private SelfTestCombat() {}

    private static final int HOLD = Integer.getInteger("rancher_companion.selftest.hold", 40);
    private static java.util.UUID husk;

    /** the GUI spot of a hotbar slot in the survival inventory screen (176 by 166, centered) */
    private static int[] hotbarSlot(int i) {
        var w = mc().getWindow();
        int left = (w.getGuiScaledWidth() - 176) / 2, top = (w.getGuiScaledHeight() - 166) / 2;
        return new int[]{left + 8 + i * 18 + 8, top + 142 + 8};
    }

    private static boolean tooltipHas(int slot, String key) {
        ItemStack s = mc().player.getInventory().getItem(slot);
        var lines = s.getTooltipLines(net.minecraft.world.item.Item.TooltipContext.of(mc().level), mc().player, TooltipFlag.NORMAL);
        String all = lines.stream().map(net.minecraft.network.chat.Component::getString).reduce("", (a, b) -> a + " | " + b);
        RancherCompanion.LOG.info("[selftest] tooltip of {}: {}", s.getItem(), all);
        return all.contains(net.minecraft.network.chat.Component.translatable(key, "").getString().replace("+", "").trim());
    }

    /** the worn barding slot's tooltip lines, as the hovered slot draws them */
    private static String wornLines() {
        var ds = SelfTest.ds();
        if (ds == null || ds.getSlotUnderMouse() == null || ds.getSlotUnderMouse().index != 1) return null;
        var lines = ds.getSlotUnderMouse().getItem().getTooltipLines(net.minecraft.world.item.Item.TooltipContext.of(mc().level), mc().player, TooltipFlag.NORMAL);
        String all = lines.stream().map(net.minecraft.network.chat.Component::getString).reduce("", (a, b) -> a + " | " + b);
        RancherCompanion.LOG.info("[selftest] worn barding tooltip: {}", all);
        return all;
    }

    private static String word(String key) { return net.minecraft.network.chat.Component.translatable(key, "").getString().replace("+", "").trim(); }

    /** a Mature of this diet in diamond barding; its screen's barding slot hovered: `has` shows, `not` does not */
    private static void wornTooltip(String name, Diet diet, String has, String not) {
        quiet("worn_" + name + "_setup", 30, () -> {
            SelfTest.close();
            cmd("clear @s");  /* an empty hand opens its screen */
            SelfTest.life(d -> {
                d.setLook(3, d.line(), diet.ordinal(), Astral.SOLAR, d.horn());
                d.applyStageHealth(true);
                d.setBardingItem(new ItemStack(DrekkiItems.BARDING.get(Barding.DIAMOND).get()));
            });
        });
        quiet("worn_" + name + "_open", 20, () -> { SelfTest.near(SelfTest.pup()); SelfTest.interact("open its screen"); });
        step("barding_tooltip_worn_" + name, 30, () -> {
                var ds = SelfTest.ds();
                if (ds != null) dev.frosthaven.ranchercompanion.client.screen.DrekkiScreen.testMouse = new int[]{ds.getGuiLeft() + dev.frosthaven.ranchercompanion.entity.DrekkiMenu.HAT_X + 8, ds.getGuiTop() + dev.frosthaven.ranchercompanion.entity.DrekkiMenu.BARDING_Y + 8};
            },
            () -> { String all = wornLines(); return all != null && all.contains(word(has)) && !all.contains(word(not)); });
        quiet("barding_tooltip_worn_" + name + "_hold", HOLD, () -> {});
        quiet("worn_" + name + "_close", 5, () -> { dev.frosthaven.ranchercompanion.client.screen.DrekkiScreen.testMouse = null; SelfTest.close(); });
    }

    private static void server(java.util.function.Consumer<ServerLevel> act) {
        var server = mc().getSingleplayerServer();
        if (server != null) server.execute(() -> act.accept(server.overworld()));
    }

    /** the drekki and the husk as the server has them, in the log */
    private static void report(String when) {
        DrekkiEntity c = SelfTest.pup();
        if (c == null) return;
        java.util.UUID id = c.getUUID(), h = husk;
        server(l -> {
            if (!(l.getEntity(id) instanceof DrekkiEntity d)) return;
            var e = h == null ? null : l.getEntity(h);
            RancherCompanion.LOG.info("[selftest] combat {}: drekki at {} health {} barding wear {} ability ready {}; husk {} health {} distance {}",
                when, d.blockPosition(), d.getHealth(), d.bardingItem().isEmpty() ? -1 : d.bardingItem().getDamageValue(),
                dev.frosthaven.ranchercompanion.combat.Abilities.ready(d), e == null ? "none" : e.blockPosition(),
                e instanceof Husk z ? z.getHealth() : -1, e == null ? -1 : String.format("%.1f", Math.hypot(d.getX() - e.getX(), d.getZ() - e.getZ())));
        });
    }

    /** a husk with plenty of health `dx` blocks east of the drekki; the drekki ordered to fight it (as the whistle does) */
    private static void foe(BlockPos at, int dx) {
        mc().gui.getChat().clearMessages(false);
        DrekkiEntity c = SelfTest.pup();
        if (c == null) return;
        java.util.UUID id = c.getUUID();
        server(l -> {
            if (!(l.getEntity(id) instanceof DrekkiEntity d)) return;
            if (husk != null && l.getEntity(husk) != null) l.getEntity(husk).discard();
            d.moveTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5, -90, 0);  /* it walked to its owner meanwhile: back to the spot in view */
            d.getNavigation().stop();
            Husk z = EntityType.HUSK.create(l);
            if (z == null) return;
            z.moveTo(d.getX() + dx, d.getY(), d.getZ(), 90, 0);
            z.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.MAX_HEALTH).setBaseValue(200);
            z.setHealth(200);
            z.setPersistenceRequired();
            l.addFreshEntity(z);
            z.setTarget(d);
            husk = z.getUUID();
            d.abilityAt = 0;
            d.ordered = z;
            d.setTarget(z);
        });
    }

    /** the owner's view: 10 blocks north of the fight, 3 up, facing south over the drekki's way back (west) */
    private static void cam(BlockPos f) { cmd("tp @s " + (f.getX() - 1.5) + " " + (f.getY() + 3) + " " + (f.getZ() - 9.5) + " 0 18"); }

    static void steps(BlockPos o) {
        quiet("combat_quiet_chat", 10, () -> { cmd("gamerule sendCommandFeedback false"); mc().gui.getChat().clearMessages(false); });
        /* the tooltips, in survival (creative opens its own inventory) */
        quiet("combat_items", 20, () -> {
            cmd("gamemode survival");
            SelfTest.hotbar(0, "rancher_companion:iron_barding");
            SelfTest.hotbar(1, "rancher_companion:netherite_barding");
            SelfTest.hotbar(2, "rancher_companion:wood_barding");
        });
        step("barding_tooltip_bite_bonus", 20, () -> { mc().setScreen(new net.minecraft.client.gui.screens.inventory.InventoryScreen(mc().player)); SelfTest.hover(hotbarSlot(0)); },
            () -> mc().screen instanceof net.minecraft.client.gui.screens.inventory.InventoryScreen && tooltipHas(0, "tooltip.rancher_companion.barding.bite") && tooltipHas(0, "tooltip.rancher_companion.barding.ball"));
        quiet("barding_tooltip_bite_bonus_hold", HOLD, () -> SelfTest.hover(hotbarSlot(0)));
        step("barding_tooltip_netherite", 20, () -> SelfTest.hover(hotbarSlot(1)), () -> tooltipHas(1, "tooltip.rancher_companion.barding.bite"));
        quiet("barding_tooltip_netherite_hold", HOLD, () -> SelfTest.hover(hotbarSlot(1)));
        step("barding_tooltip_wood", 20, () -> SelfTest.hover(hotbarSlot(2)), () -> !tooltipHas(2, "tooltip.rancher_companion.barding.bite") && !tooltipHas(2, "tooltip.rancher_companion.barding.ball"));
        quiet("barding_tooltip_wood_hold", HOLD, () -> SelfTest.hover(hotbarSlot(2)));
        /* worn: the drekki screen's barding slot shows only the line of the drekki's own family (0.11.11) */
        wornTooltip("bite", Diet.RAW, "tooltip.rancher_companion.barding.bite", "tooltip.rancher_companion.barding.ball");
        wornTooltip("ball", Diet.COOKED, "tooltip.rancher_companion.barding.ball", "tooltip.rancher_companion.barding.bite");
        /* the fight: a Cooked Mature in iron barding; its owner watches from the north, a little up, near enough that the
           back-off spots to the west stay within its 14 blocks */
        BlockPos f = o.offset(0, 0, 30);
        quiet("combat_arena", 40, () -> {
            SelfTest.close();
            cmd("gamemode creative");
            cmd("clear @s");
            cmd("fill " + at(f.offset(-24, -1, -12)) + " " + at(f.offset(24, -1, 12)) + " grass_block");
            cmd("fill " + at(f.offset(-24, 0, -12)) + " " + at(f.offset(24, 6, 12)) + " air");
            cmd("time set 6000");
            cmd("difficulty easy");  /* the test world is peaceful: a husk would vanish at once */
            cmd("kill @e[type=husk]");
            SelfTest.life(d -> {
                d.setLook(3, d.line(), Diet.COOKED.ordinal(), Astral.SOLAR, d.horn());
                d.applyStageHealth(true);
                d.setBardingItem(new ItemStack(DrekkiItems.BARDING.get(Barding.IRON).get()));
                d.life.stance = dev.frosthaven.ranchercompanion.life.Life.Stance.PASSIVE;
                d.moveTo(f.getX() + 0.5, f.getY(), f.getZ() + 0.5, -90, 0);
            });
            cam(f);
        });
        quiet("combat_foe", 20, () -> foe(f, 8));
        int[] dash = {10, 10, 15, 25};
        for (int i = 0; i < dash.length; i++) {
            int n = i + 1;
            step("breath_dash_" + n, dash[i], () -> report("dash " + n), () -> SelfTest.pup() != null);
        }
        int[] keep = {40, 40, 60, 60, 60};
        for (int i = 0; i < keep.length; i++) {
            int n = i + 1;
            step("ranged_keeps_distance_" + n, keep[i], () -> report("open ground " + n), () -> SelfTest.pup() != null);
        }
        /* a small fenced pen (9 by 9): no spot 9 blocks off inside the owner's reach and the fence: it must hold */
        quiet("combat_pen", 40, () -> {
            cmd("kill @e[type=husk]");
            cmd("fill " + at(f.offset(-4, 0, -4)) + " " + at(f.offset(4, 0, 4)) + " oak_fence");
            cmd("fill " + at(f.offset(-3, 0, -3)) + " " + at(f.offset(3, 0, 3)) + " air");
            SelfTest.life(d -> { d.moveTo(f.getX() - 2.5, f.getY(), f.getZ() + 0.5, -90, 0); d.getNavigation().stop(); });
            cam(f);
        });
        quiet("combat_pen_foe", 20, () -> foe(f.offset(-2, 0, 0), 5));
        for (int i = 0; i < 4; i++) {
            int n = i + 1;
            step("ranged_keeps_distance_pen_" + n, 50, () -> report("pen " + n), () -> SelfTest.pup() != null);
        }
        /* barding as armor (0.11.0): mid-fight its screen shows the hearts below full with the barding still worn */
        step("drekki_health_drops_with_barding", 20, () -> { SelfTest.near(SelfTest.pup()); SelfTest.interact("open its screen mid-fight");
                dev.frosthaven.ranchercompanion.client.screen.DrekkiScreen.testMouse = new int[]{2, 2}; },  /* the pointer off the window: no stray tooltip */
            () -> SelfTest.ds() != null && SelfTest.pup() != null && SelfTest.pup().getHealth() < SelfTest.pup().getMaxHealth() && !SelfTest.pup().bardingItem().isEmpty());
        quiet("combat_screen_close", 5, () -> { dev.frosthaven.ranchercompanion.client.screen.DrekkiScreen.testMouse = null; SelfTest.close(); });
        quiet("combat_end", 10, () -> { cmd("kill @e[type=husk]"); cmd("difficulty peaceful"); cmd("fill " + at(f.offset(-4, 0, -4)) + " " + at(f.offset(4, 0, 4)) + " air"); });
    }
}
