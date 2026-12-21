package dev.frosthaven.ranchercompanion.compat.ponder;

import dev.frosthaven.ranchercompanion.RancherCompanion;
import dev.frosthaven.ranchercompanion.block.AdventureBoardBlock;
import dev.frosthaven.ranchercompanion.entity.DrekkiEntity;
import dev.frosthaven.ranchercompanion.item.Barding;
import dev.frosthaven.ranchercompanion.look.Anim;
import dev.frosthaven.ranchercompanion.look.Astral;
import net.createmod.catnip.math.Pointing;
import net.createmod.ponder.api.PonderPalette;
import net.createmod.ponder.api.element.ElementLink;
import net.createmod.ponder.api.element.EntityElement;
import net.createmod.ponder.api.scene.SceneBuilder;
import net.createmod.ponder.api.scene.SceneBuildingUtil;
import net.createmod.ponder.api.scene.Selection;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;

/**
 * The Drekki Adventure Board's Ponder scenes (spec, "Drekki Adventure Board"): placing it (the link, the trim), reading a
 * quest, building a party, and a party's trip from the send to its report letter. The schematic is tools/ponder_scenes.py's
 * board/board; the texts go into en_us.json by the same tool.
 */
final class BoardScenes {
    private BoardScenes() {}

    /* tools/ponder_scenes.py board(): the board's master at (6, 1, 8) facing north, toward Ponder's camera (parts x 5..7,
       y 1..2), the closest hatchery at (3, 1, 4), another at (10, 1, 3), a mailbox at (10, 1, 9) facing north; 13 x 13 grass */
    private static final BlockPos NEAR = new BlockPos(3, 1, 4), FAR = new BlockPos(10, 1, 3), BOX = new BlockPos(10, 1, 9);

    private static Selection board(SceneBuildingUtil util) { return util.select().fromTo(5, 1, 8, 7, 2, 8); }

    private static Vec3 face() { return new Vec3(6.5, 2.2, 8.7); }

    /** every part of the board changed alike */
    private static void each(SceneBuilder scene, java.util.function.UnaryOperator<net.minecraft.world.level.block.state.BlockState> f) {
        for (int x = 5; x <= 7; x++) for (int y = 1; y <= 2; y++) scene.world().modifyBlock(new BlockPos(x, y, 8), f, false);
    }

    /** after the scene's title and plate (literal in each scene: tools/ponder_scenes.py reads them) */
    private static void start(SceneBuilder scene, SceneBuildingUtil util, boolean all) {
        scene.scaleSceneView(0.8f);
        scene.showBasePlate();
        scene.idle(10);
        if (!all) return;
        scene.world().showSection(util.select().position(NEAR), Direction.DOWN);
        scene.world().showSection(board(util), Direction.DOWN);
        scene.idle(15);
    }

    /** a Mature drekki standing at a spot, facing a yaw: its line, eyes and barding */
    static ElementLink<EntityElement> drekki(SceneBuilder scene, Vec3 at, float yaw, int line, int astral, Barding barding) {
        return scene.world().createEntity(level -> {
            DrekkiEntity d = RancherCompanion.DREKKI.get().create(level);
            d.setLook(3, line, 2, astral, 1);
            d.setNoAi(true);
            d.setGear(0, barding == null ? 0 : barding.gearIndex(), -1);
            d.setAnim(Anim.IDLE, 0);
            d.moveTo(at.x, at.y, at.z, yaw, 0);
            d.setYBodyRot(yaw); d.setYHeadRot(yaw); d.yBodyRotO = yaw; d.yHeadRotO = yaw;
            return d;
        });
    }

    /** placing it: the closest hatchery's link, another hatchery picked in the screen, the trim's dye */
    static void place(SceneBuilder scene, SceneBuildingUtil util) {
        scene.title("board_place", "Placing an adventure board");
        scene.configureBasePlate(0, 0, 13);
        start(scene, util, false);
        scene.world().showSection(util.select().position(NEAR), Direction.DOWN);
        scene.world().showSection(util.select().position(FAR), Direction.DOWN);
        scene.idle(10);
        scene.world().showSection(board(util), Direction.DOWN);
        scene.idle(10);
        scene.overlay().showText(90).text("The Drekki Adventure Board is 3 wide and 2 high. It faces you when you place it")
            .pointAt(face()).placeNearTarget().attachKeyFrame();
        scene.idle(100);
        scene.overlay().showOutline(PonderPalette.GREEN, "near", util.select().position(NEAR), 90);
        scene.overlay().showText(90).text("It links to your closest hatchery. That hatchery's drekki go on its quests")
            .pointAt(util.vector().topOf(NEAR)).placeNearTarget().attachKeyFrame();
        scene.idle(100);
        scene.overlay().showControls(face(), Pointing.DOWN, 50).rightClick();
        scene.overlay().showOutline(PonderPalette.BLUE, "far", util.select().position(FAR), 90);
        scene.overlay().showText(90).text("To link another of your hatcheries, open the board and pick it in the header")
            .pointAt(util.vector().topOf(FAR)).placeNearTarget().attachKeyFrame();
        scene.idle(100);
        scene.overlay().showControls(face(), Pointing.DOWN, 50).rightClick().withItem(new ItemStack(Items.LIGHT_BLUE_DYE));
        scene.idle(10);
        each(scene, st -> st.setValue(dev.frosthaven.ranchercompanion.block.TroughBlock.COLOR, 4));
        scene.overlay().showText(90).text("Its leather trim takes dye: right-click with a dye")
            .pointAt(face()).placeNearTarget().attachKeyFrame();
        scene.idle(100);
        scene.markAsFinished();
    }

    /** the screen: the day's quests, the route, the rewards */
    static void quests(SceneBuilder scene, SceneBuildingUtil util) {
        scene.title("board_quests", "Reading a quest");
        scene.configureBasePlate(0, 0, 13);
        start(scene, util, true);
        scene.overlay().showControls(face(), Pointing.DOWN, 50).rightClick();
        scene.overlay().showText(90).text("Right-click the board: it lists 5 quests a day. A taken quest leaves the list until the next day")
            .pointAt(face()).placeNearTarget().attachKeyFrame();
        scene.idle(100);
        scene.overlay().showControls(face(), Pointing.LEFT, 70).withItem(new ItemStack(Items.FILLED_MAP));
        scene.overlay().showText(90).text("Each quest goes to a place: a structure or a biome. Its tier (1 to 3) says how hard it is. Near places are quick; far ones go through other lands")
            .pointAt(face()).placeNearTarget().attachKeyFrame();
        scene.idle(100);
        scene.overlay().showControls(face(), Pointing.RIGHT, 70).withItem(new ItemStack(Items.COMPASS));
        scene.overlay().showText(100).text("Each quest has three routes to the same place. Click a route to choose it: a gold frame marks it")
            .pointAt(face()).placeNearTarget().attachKeyFrame();
        scene.idle(110);
        scene.overlay().showControls(face(), Pointing.RIGHT, 70).withItem(new ItemStack(Items.IRON_SWORD));
        scene.overlay().showText(100).text("A route is a row of stops from left to right. Red frames are fights, green ones gathering, orange ones hazards, blue ones travel. The flag is the destination")
            .pointAt(face()).placeNearTarget().attachKeyFrame();
        scene.idle(110);
        scene.overlay().showControls(face(), Pointing.RIGHT, 70).withItem(new ItemStack(Items.WHEAT));
        scene.overlay().showText(100).text("The Short cut is quick but fights more. The Safe road takes longer and meets fewer dangers. Foraging stops to gather and finds more")
            .pointAt(face()).placeNearTarget().attachKeyFrame();
        scene.idle(110);
        scene.overlay().showControls(face(), Pointing.LEFT, 70).withItem(new ItemStack(Items.COBWEB));
        scene.overlay().showText(100).text("Under the routes, the chosen route's stops by name. Point at a stop to see its hazards and the traits that counter them")
            .pointAt(face()).placeNearTarget().attachKeyFrame();
        scene.idle(110);
        scene.overlay().showControls(face(), Pointing.DOWN, 70).withItem(new ItemStack(Items.CHEST));
        scene.overlay().showText(90).text("On the right: what the quest can bring back, and the chosen route's time, risk and finds")
            .pointAt(face()).placeNearTarget().attachKeyFrame();
        scene.idle(100);
        scene.overlay().showText(90).text("Quests can be completed by all who are members of the Drekki Adventurers Guild.")
            .pointAt(face()).placeNearTarget().attachKeyFrame();
        scene.idle(100);
        scene.markAsFinished();
    }

    /** a party: traits against hazards, astral ground, stats, health and barding */
    static void party(SceneBuilder scene, SceneBuildingUtil util) {
        scene.title("board_party", "Building a party");
        scene.configureBasePlate(0, 0, 13);
        start(scene, util, true);
        Vec3[] at = {new Vec3(4.5, 1, 6.5), new Vec3(5.8, 1, 5.9), new Vec3(7.2, 1, 5.9), new Vec3(8.5, 1, 6.5)};
        int[] lines = {2, 9, 21, 30};
        int[] eyes = {Astral.SOLAR, Astral.UNDERWORLD, Astral.LUNAR, Astral.DEEP};
        Barding[] gear = {Barding.IRON, Barding.LEATHER, null, Barding.STONE};
        for (int i = 0; i < 4; i++) { drekki(scene, at[i], 180, lines[i], eyes[i], gear[i]); scene.idle(5); }
        scene.overlay().showText(90).text("Click a party slot and pick 1 to 4 Mature drekki at home at the linked hatchery")
            .pointAt(new Vec3(6.5, 1.8, 6)).placeNearTarget().attachKeyFrame();
        scene.idle(100);
        scene.overlay().showControls(new Vec3(4.5, 2.4, 6.5), Pointing.DOWN, 70).withItem(new ItemStack(Items.SHEARS));
        scene.overlay().showText(100).text("Traits counter hazards: Web Cutter clears webs, Stamp Out puts out fire. A countered hazard does no damage and its mark turns green")
            .pointAt(new Vec3(4.5, 2, 6.5)).placeNearTarget().attachKeyFrame();
        scene.idle(110);
        scene.overlay().showControls(new Vec3(8.5, 2.4, 6.5), Pointing.DOWN, 70).withItem(new ItemStack(Items.ENDER_EYE));
        scene.overlay().showText(100).text("A drekki whose eyes match a stop's astral ground is at home there: less damage, stronger in fights, more finds")
            .pointAt(new Vec3(8.5, 2, 6.5)).placeNearTarget().attachKeyFrame();
        scene.idle(110);
        scene.overlay().showText(100).text("Stats count: Power wins fights, Toughness takes less damage, Stamina goes longer before it tires, Speed brings the party home sooner")
            .pointAt(new Vec3(5.8, 2, 5.9)).placeNearTarget().attachKeyFrame();
        scene.idle(110);
        scene.overlay().showControls(new Vec3(7.2, 2.4, 5.9), Pointing.DOWN, 70).withItem(new ItemStack(Items.IRON_CHESTPLATE));
        scene.overlay().showText(100).text("Barding takes part of each hit and wears down; it can break. A drekki at 0 health is knocked out and comes home to rest")
            .pointAt(new Vec3(7.2, 2, 5.9)).placeNearTarget().attachKeyFrame();
        scene.idle(110);
        scene.overlay().showText(90).text("The bar beside each party member shows the health it should have left at the end of the chosen route. Red is the expected loss")
            .pointAt(face()).placeNearTarget().attachKeyFrame();
        scene.idle(100);
        scene.markAsFinished();
    }

    /** the send, the board while away, recalls, the report letter */
    static void send(SceneBuilder scene, SceneBuildingUtil util) {
        scene.title("board_send", "Sending a party");
        scene.configureBasePlate(0, 0, 13);
        start(scene, util, true);
        scene.world().showSection(util.select().position(BOX), Direction.DOWN);
        scene.idle(5);
        Vec3 a = new Vec3(5.5, 1, 6.5), b = new Vec3(7.5, 1, 6.5);
        var d1 = drekki(scene, a, 180, 2, Astral.SOLAR, Barding.IRON);
        var d2 = drekki(scene, b, 180, 21, Astral.LUNAR, null);
        scene.idle(10);
        scene.overlay().showText(80).text("Press Send: the party leaves at once")
            .pointAt(face()).placeNearTarget().attachKeyFrame();
        scene.idle(60);
        MailScenes.run(scene, d1, a, new Vec3(0.5, 1, 6.5), 25);
        MailScenes.run(scene, d2, b, new Vec3(1.5, 1, 5.5), 30);
        MailScenes.poof(scene, new Vec3(0.5, 1, 6));
        scene.world().modifyEntity(d1, net.minecraft.world.entity.Entity::discard);
        scene.world().modifyEntity(d2, net.minecraft.world.entity.Entity::discard);
        each(scene, st -> st.setValue(AdventureBoardBlock.STATUS, AdventureBoardBlock.Status.ACTIVE));
        scene.idle(10);
        scene.overlay().showText(90).text("While a party is out, the board shows a route map and its lantern is lit")
            .pointAt(new Vec3(5.2, 2.6, 8.4)).placeNearTarget().attachKeyFrame();
        scene.idle(100);
        scene.overlay().showControls(face(), Pointing.DOWN, 50).rightClick();
        scene.overlay().showText(100).text("The Active tab shows each party: the stops passed, what happened there, its health and the time left")
            .pointAt(face()).placeNearTarget().attachKeyFrame();
        scene.idle(110);
        scene.overlay().showOutline(PonderPalette.RED, "recall", util.select().position(NEAR), 90);
        scene.overlay().showText(100).text("Recall on the board, or Check in at the hatchery, calls the whole party home. The quest ends")
            .pointAt(util.vector().topOf(NEAR)).placeNearTarget().attachKeyFrame();
        scene.idle(110);
        each(scene, st -> st.setValue(AdventureBoardBlock.STATUS, AdventureBoardBlock.Status.IDLE));
        var c = drekki(scene, new Vec3(12.5, 1, 7.5), 90, 2, Astral.SOLAR, Barding.IRON);
        MailScenes.run(scene, c, new Vec3(12.5, 1, 7.5), new Vec3(10.5, 1, 7.5), 20);
        scene.world().modifyEntity(c, e -> MailScenes.turn(e, 0));
        scene.overlay().showText(100).text("Back home, a party member brings the report to your mailbox: the stops cleared and the finds")
            .pointAt(util.vector().topOf(BOX)).placeNearTarget().attachKeyFrame();
        scene.idle(110);
        scene.markAsFinished();
    }
}
