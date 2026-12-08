package dev.frosthaven.ranchercompanion.compat.ponder;

import dev.frosthaven.ranchercompanion.block.DrekkiBlocks;
import dev.frosthaven.ranchercompanion.block.TroughBlock;
import dev.frosthaven.ranchercompanion.block.TroughBlockEntity;
import net.createmod.catnip.math.Pointing;
import net.createmod.ponder.api.PonderPalette;
import net.createmod.ponder.api.scene.SceneBuilder;
import net.createmod.ponder.api.scene.SceneBuildingUtil;
import net.minecraft.core.Direction;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/** The trough's Ponder scenes: building a line, the four diets, how drekki eat, and links to a hatchery (the schematics
 *  are tools/ponder_scenes.py's; the texts go into en_us.json by the same tool). */
final class TroughScenes {
    private TroughScenes() {}


    static void line(SceneBuilder scene, SceneBuildingUtil util) {
        scene.title("trough_line", "Building a line of troughs");
        scene.configureBasePlate(0, 0, 13);
        scene.scaleSceneView(0.75f);
        scene.showBasePlate();
        /* each trough stands alone until the next one joins it (the schematic holds the finished line) */
        scene.world().modifyBlocks(util.select().fromTo(1, 1, 6, 10, 1, 6), st -> st.setValue(TroughBlock.LEFT, false).setValue(TroughBlock.RIGHT, false), false);
        scene.idle(10);
        scene.world().showSection(util.select().position(1, 1, 6), Direction.DOWN);
        scene.idle(10);
        scene.overlay().showText(70).text("The Drekki Trough holds food for drekki. Its low open side faces you when you place it; sneak to place it facing away")
            .pointAt(util.vector().topOf(1, 1, 6)).placeNearTarget().attachKeyFrame();
        scene.idle(80);
        for (int x = 2; x <= 10; x++) {
            scene.world().showSection(util.select().position(x, 1, 6), Direction.DOWN);
            scene.world().modifyBlock(util.select().position(x - 1, 1, 6).iterator().next(), st -> st.setValue(TroughBlock.LEFT, true), false);
            scene.world().modifyBlock(util.select().position(x, 1, 6).iterator().next(), st -> st.setValue(TroughBlock.RIGHT, true), false);
            scene.idle(4);
        }
        scene.idle(10);
        scene.overlay().showOutlineWithText(util.select().fromTo(1, 1, 6, 10, 1, 6), 90).colored(PonderPalette.GREEN)
            .text("Troughs side by side that face the same way join into one straight line, up to 10 long").placeNearTarget().attachKeyFrame();
        scene.idle(100);
        scene.world().showSection(util.select().position(11, 1, 6), Direction.DOWN);
        scene.idle(10);
        scene.overlay().showOutlineWithText(util.select().position(11, 1, 6), 70).colored(PonderPalette.RED)
            .text("An 11th stays a trough of its own, and so does one placed around a corner").placeNearTarget();
        scene.idle(80);
        scene.world().modifyBlockEntityNBT(util.select().position(4, 1, 6), TroughBlockEntity.class, nbt -> nbt.merge(DrekkiPonder.items(new ItemStack(Items.CARROT, 16))));
        scene.world().modifyBlocks(util.select().fromTo(1, 1, 6, 10, 1, 6), s -> s.setValue(TroughBlock.DIET, 4), false);
        scene.overlay().showControls(util.vector().topOf(4, 1, 6), Pointing.DOWN, 40).rightClick().withItem(new ItemStack(Items.CARROT));
        scene.idle(10);
        scene.overlay().showText(90).text("A line acts as one trough: food anywhere in it feeds a drekki at any part, and every plaque shows its diet")
            .pointAt(util.vector().topOf(8, 1, 6)).placeNearTarget().attachKeyFrame();
        scene.idle(100);
        scene.overlay().showText(70).text("Right-click with food to put it in, or with an empty hand to open the trough")
            .pointAt(util.vector().topOf(4, 1, 6)).placeNearTarget();
        scene.idle(80);
        scene.markAsFinished();
    }

    static void diets(SceneBuilder scene, SceneBuildingUtil util) {
        scene.title("trough_diets", "The four diets");
        scene.configureBasePlate(0, 0, 9);
        scene.showBasePlate();
        scene.idle(10);
        ItemStack[] food = {new ItemStack(Items.PORKCHOP, 8), new ItemStack(Items.COOKED_CHICKEN, 8), new ItemStack(Items.WHEAT_SEEDS, 8), new ItemStack(Items.CARROT, 8)};
        for (int i = 0; i < 4; i++) {
            int x = 1 + i * 2, k = i;
            scene.world().showSection(util.select().position(x, 1, 4), Direction.DOWN);
            scene.world().modifyBlockEntityNBT(util.select().position(x, 1, 4), TroughBlockEntity.class, nbt -> nbt.merge(DrekkiPonder.items(food[k])));
            scene.idle(8);
        }
        scene.overlay().showText(80).text("Every trough, or line, holds one diet. The first food put in sets it, and food of another diet is refused")
            .pointAt(util.vector().topOf(4, 1, 4)).placeNearTarget().attachKeyFrame();
        scene.idle(90);
        scene.overlay().showText(55).text("Raw: raw meat and fish").pointAt(util.vector().topOf(1, 1, 4)).placeNearTarget();
        scene.idle(60);
        scene.overlay().showText(55).text("Cooked: cooked meat and fish").pointAt(util.vector().topOf(3, 1, 4)).placeNearTarget();
        scene.idle(60);
        scene.overlay().showText(55).text("Seed: seeds, and crops grown from a seed").pointAt(util.vector().topOf(5, 1, 4)).placeNearTarget();
        scene.idle(60);
        scene.overlay().showText(55).text("Root: roots, berries, and crops planted as themselves").pointAt(util.vector().topOf(7, 1, 4)).placeNearTarget();
        scene.idle(60);
        scene.overlay().showText(110).text("A pup has no diet yet: what it eats most decides it. It eats from its troughs at random, so to steer it, give it troughs of only the diet you want")
            .pointAt(util.vector().topOf(1, 1, 4)).placeNearTarget().attachKeyFrame();
        scene.idle(120);
        scene.overlay().showText(70).text("Once it is a fledgling its diet is set, and it eats only from troughs holding that diet")
            .pointAt(util.vector().topOf(5, 1, 4)).placeNearTarget();
        scene.idle(80);
        scene.markAsFinished();
    }

    static void feeding(SceneBuilder scene, SceneBuildingUtil util) {
        scene.title("trough_feeding", "How drekki eat from a trough");
        scene.configureBasePlate(0, 0, 9);
        scene.showBasePlate();
        scene.idle(10);
        scene.world().showSection(util.select().fromTo(2, 1, 4, 6, 1, 4), Direction.DOWN);
        scene.idle(15);
        for (int x : new int[]{2, 3, 4, 6}) DrekkiPonder.pup(scene, x + 0.5, 1, 3.3, 0, 1, (x * 4) % 36);
        scene.idle(15);
        scene.overlay().showText(90).text("Pups and fledglings eat through the low open side, standing in front of it")
            .pointAt(util.vector().of(3.5, 1.4, 3.3)).placeNearTarget().attachKeyFrame();
        scene.idle(100);
        scene.overlay().showOutlineWithText(util.select().fromTo(2, 1, 4, 6, 1, 4), 90).colored(PonderPalette.GREEN)
            .text("Each trough has a spot in front of it, one drekki at a time, so a line feeds many at once as long as each has room to stand")
            .placeNearTarget();
        scene.idle(100);
        scene.world().showSection(util.select().position(5, 1, 3), Direction.DOWN);
        scene.idle(10);
        scene.overlay().showOutlineWithText(util.select().position(5, 1, 4), 80).colored(PonderPalette.RED)
            .text("A blocked open side feeds no pup or fledgling there: keep the spot in front clear").placeNearTarget().attachKeyFrame();
        scene.idle(90);
        DrekkiPonder.pup(scene, 4.5, 1, 5.9, 180, 3, 8);
        DrekkiPonder.pup(scene, 7.6, 1, 4.5, 90, 3, 20);
        scene.idle(15);
        scene.overlay().showText(100).text("Mature drekki eat over the wall: a spot behind each trough, and one at each end of a line. A lone trough feeds up to four")
            .pointAt(util.vector().of(4.5, 2.6, 5.9)).placeNearTarget().attachKeyFrame();
        scene.idle(110);
        scene.overlay().showText(90).text("A meal is one item. Then the drekki steps away and waits a moment, so another drekki gets the spot")
            .pointAt(util.vector().topOf(3, 1, 4)).placeNearTarget();
        scene.idle(100);
        scene.overlay().showText(90).text("Drekki eat only from their owner's troughs: the player who placed a trough owns it, and it feeds the drekki of the hatchery it links to")
            .pointAt(util.vector().topOf(2, 1, 4)).placeNearTarget().attachKeyFrame();
        scene.idle(100);
        scene.overlay().showText(90).text("Drekki that live at a hatchery use the troughs inside their wander area, so place troughs along your paths and bedding")
            .pointAt(util.vector().topOf(6, 1, 4)).placeNearTarget();
        scene.idle(100);
        scene.markAsFinished();
    }

    /* tools/ponder_scenes.py links(): hatchery A at (2, 1, 5), hatchery B at (10, 1, 5) facing north; troughs at (4, 1, 7)
       (near A) and (6, 1, 7) (tuned to B), facing north: centered on the 13 x 13 plate */
    private static final int[] HA = {2, 1, 5}, HB = {10, 1, 5}, NEAR = {4, 1, 7}, TUNED = {6, 1, 7};

    /** the nearest-hatchery rule and the tuning gesture (spec, trough links) */
    static void links(SceneBuilder scene, SceneBuildingUtil util) {
        scene.title("trough_links", "Linking a trough to a hatchery");
        scene.configureBasePlate(0, 0, 13);
        scene.scaleSceneView(0.8f);
        scene.showBasePlate();
        scene.idle(10);
        scene.world().showSection(util.select().position(HA[0], HA[1], HA[2]), Direction.DOWN);
        scene.world().showSection(util.select().position(HB[0], HB[1], HB[2]), Direction.DOWN);
        scene.idle(15);
        scene.overlay().showText(80).text("Each trough links to one of your hatcheries and feeds that hatchery's drekki")
            .pointAt(util.vector().topOf(HA[0], HA[1], HA[2])).placeNearTarget().attachKeyFrame();
        scene.idle(90);
        scene.world().showSection(util.select().position(NEAR[0], NEAR[1], NEAR[2]), Direction.DOWN);
        scene.idle(10);
        scene.overlay().showOutline(PonderPalette.GREEN, "near", util.select().position(HA[0], HA[1], HA[2]).add(util.select().position(NEAR[0], NEAR[1], NEAR[2])), 90);
        scene.overlay().showText(90).text("Placed, it links to your nearest hatchery. A chat line names it, and so does the trough's window")
            .pointAt(util.vector().topOf(NEAR[0], NEAR[1], NEAR[2])).placeNearTarget().attachKeyFrame();
        scene.idle(100);
        ItemStack tuned = new ItemStack(DrekkiBlocks.TROUGH.get());
        tuned.set(net.minecraft.core.component.DataComponents.ENCHANTMENT_GLINT_OVERRIDE, true);
        scene.overlay().showControls(util.vector().topOf(HB[0], HB[1], HB[2]), Pointing.DOWN, 60).rightClick().withItem(tuned);
        scene.idle(10);
        scene.overlay().showText(90).text("For another hatchery, right-click it with troughs in hand: they are tuned to it and glow")
            .pointAt(util.vector().topOf(HB[0], HB[1], HB[2])).placeNearTarget().attachKeyFrame();
        scene.idle(100);
        scene.world().showSection(util.select().position(TUNED[0], TUNED[1], TUNED[2]), Direction.DOWN);
        scene.idle(10);
        scene.overlay().showOutline(PonderPalette.BLUE, "tuned", util.select().position(HB[0], HB[1], HB[2]).add(util.select().position(TUNED[0], TUNED[1], TUNED[2])), 100);
        scene.overlay().showText(100).text("A tuned trough links to that hatchery wherever you place it, unless it joins a line of yours")
            .pointAt(util.vector().topOf(TUNED[0], TUNED[1], TUNED[2])).placeNearTarget().attachKeyFrame();
        scene.idle(110);
        scene.overlay().showText(90).text("A trough that joins a line of yours takes that line's link, tuned or not. Another player's trough never joins")
            .pointAt(util.vector().topOf(NEAR[0], NEAR[1], NEAR[2])).placeNearTarget().attachKeyFrame();
        scene.idle(100);
        scene.overlay().showText(90).text("To change a placed trough's link, break it, tune it and place it again. Crafting a trough alone clears its tuning")
            .pointAt(util.vector().topOf(TUNED[0], TUNED[1], TUNED[2])).placeNearTarget();
        scene.idle(100);
        scene.overlay().showText(90).text("A drekki out with you eats at any of your troughs. Other players need Care at the hatchery to open and fill it")
            .pointAt(util.vector().topOf(NEAR[0], NEAR[1], NEAR[2])).placeNearTarget();
        scene.idle(100);
        scene.markAsFinished();
    }
}
