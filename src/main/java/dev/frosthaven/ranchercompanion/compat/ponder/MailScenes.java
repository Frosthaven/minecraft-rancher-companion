package dev.frosthaven.ranchercompanion.compat.ponder;

import dev.frosthaven.ranchercompanion.RancherCompanion;
import dev.frosthaven.ranchercompanion.block.DrekkiBlocks;
import dev.frosthaven.ranchercompanion.block.MailboxBlock;
import dev.frosthaven.ranchercompanion.block.MailboxBlockEntity;
import dev.frosthaven.ranchercompanion.entity.DrekkiEntity;
import dev.frosthaven.ranchercompanion.look.Anim;
import dev.frosthaven.ranchercompanion.look.Astral;
import net.createmod.catnip.math.Pointing;
import net.createmod.ponder.api.PonderPalette;
import net.createmod.ponder.api.element.ElementLink;
import net.createmod.ponder.api.element.EntityElement;
import net.createmod.ponder.api.scene.SceneBuilder;
import net.createmod.ponder.api.scene.SceneBuildingUtil;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;

/** The mailbox's Ponder scenes (spec, Mail): placing and linking it, hiring a courier and sending, receiving. The
 *  schematics are tools/ponder_scenes.py's (mailbox/*); the texts go into en_us.json by the same tool. */
final class MailScenes {
    private MailScenes() {}

    /* tools/ponder_scenes.py mailbox_link(): hatchery A at (2, 1, 5), B at (10, 1, 5); a mailbox near A at (4, 1, 7) and
       one tuned to B at (8, 1, 7), both facing south (centered on the 13 x 13 plate) */
    private static final BlockPos HA = new BlockPos(2, 1, 5), HB = new BlockPos(10, 1, 5), NEAR = new BlockPos(4, 1, 7), TUNED = new BlockPos(8, 1, 7);
    /* mailbox/courier (send): the mailbox at (5, 1, 2) facing south, Straw Bedding at (5, 1, 3), a hatchery at (2, 1, 1); the run off goes 8 blocks
       south from (5.5, 3.6) to (5.5, 11.6), on the 13 x 13 plate. mailbox/receive: the mailbox at (5, 1, 6), a hatchery at
       (2, 1, 5); the visit runs along z 7.6 from x 12.5 */
    private static final BlockPos BOX = new BlockPos(5, 1, 2), RBOX = new BlockPos(5, 1, 6);

    /** the nearest-hatchery rule and the tuning gesture, as a trough's */
    static void link(SceneBuilder scene, SceneBuildingUtil util) {
        scene.title("mailbox_link", "Placing a mailbox");
        scene.configureBasePlate(0, 0, 13);
        scene.scaleSceneView(0.8f);
        scene.showBasePlate();
        scene.idle(10);
        scene.world().showSection(util.select().position(HA), Direction.DOWN);
        scene.world().showSection(util.select().position(HB), Direction.DOWN);
        scene.idle(15);
        scene.world().showSection(util.select().position(NEAR), Direction.DOWN);
        scene.idle(10);
        scene.overlay().showText(80).text("The Mailbox holds your mail. Every mailbox you place shows the same one list of letters")
            .pointAt(util.vector().topOf(NEAR)).placeNearTarget().attachKeyFrame();
        scene.idle(90);
        scene.overlay().showOutline(PonderPalette.GREEN, "near", util.select().position(HA).add(util.select().position(NEAR)), 90);
        scene.overlay().showText(90).text("Placed, it links to your nearest hatchery: its courier eats from that hatchery's troughs")
            .pointAt(util.vector().topOf(HA)).placeNearTarget().attachKeyFrame();
        scene.idle(100);
        ItemStack tuned = new ItemStack(DrekkiBlocks.MAILBOX.get());
        tuned.set(net.minecraft.core.component.DataComponents.ENCHANTMENT_GLINT_OVERRIDE, true);
        scene.overlay().showControls(util.vector().topOf(HB), Pointing.DOWN, 60).rightClick().withItem(tuned);
        scene.idle(10);
        scene.overlay().showText(90).text("For another hatchery, right-click it with a mailbox in hand: it is tuned to it and glows")
            .pointAt(util.vector().topOf(HB)).placeNearTarget().attachKeyFrame();
        scene.idle(100);
        scene.world().showSection(util.select().position(TUNED), Direction.DOWN);
        scene.idle(10);
        scene.overlay().showOutline(PonderPalette.BLUE, "tuned", util.select().position(HB).add(util.select().position(TUNED)), 90);
        scene.overlay().showText(90).text("A tuned mailbox links to that hatchery wherever you place it. Crafting it alone clears the tuning")
            .pointAt(util.vector().topOf(TUNED)).placeNearTarget().attachKeyFrame();
        scene.idle(100);
        scene.overlay().showText(90).text("A partner with Mail in that hatchery's permissions may read your letters, take their items and send for you")
            .pointAt(util.vector().topOf(NEAR)).placeNearTarget();
        scene.idle(100);
        scene.overlay().showControls(util.vector().topOf(NEAR), Pointing.DOWN, 50).rightClick().withItem(new ItemStack(Items.LIGHT_BLUE_DYE));
        scene.idle(10);
        scene.world().modifyBlock(NEAR, st -> st.setValue(MailboxBlock.COLOR, 4), false);
        scene.overlay().showText(90).text("Its purple leather takes dye as a hatchery's does: right-click with a dye or craft it with one. A water cauldron washes it")
            .pointAt(util.vector().topOf(NEAR)).placeNearTarget().attachKeyFrame();
        scene.idle(100);
        scene.markAsFinished();
    }

    /** a drekki standing at a spot facing a yaw, in its look and gear, playing a fixed loop */
    static ElementLink<EntityElement> courier(SceneBuilder scene, Vec3 at, float yaw, int stage, int line, int hat, boolean courier) {
        return scene.world().createEntity(level -> {
            DrekkiEntity d = RancherCompanion.DREKKI.get().create(level);
            d.setLook(stage, line, 2, Astral.SOLAR, 1);
            d.setNoAi(true);
            d.setAccessory(new ItemStack(dev.frosthaven.ranchercompanion.item.DrekkiItems.BAGS.get(stage >= 3 ? 1 : 0).get()));
            d.setGear(hat, 0, -1);
            if (courier) d.setJob(dev.frosthaven.ranchercompanion.mail.MailCourier.ROLE);
            d.setAnim(Anim.IDLE, 0);
            d.moveTo(at.x, at.y, at.z, yaw, 0);
            d.setYBodyRot(yaw); d.setYHeadRot(yaw); d.yBodyRotO = yaw; d.yHeadRotO = yaw;
            return d;
        });
    }

    /** a straight run from a to b over the ticks (running loop), facing its way */
    static void run(SceneBuilder scene, ElementLink<EntityElement> d, Vec3 a, Vec3 b, int ticks) {
        float yaw = (float) Math.toDegrees(Math.atan2(-(b.x - a.x), b.z - a.z));
        scene.world().modifyEntity(d, e -> { if (e instanceof DrekkiEntity k) k.setAnim(Anim.RUN, 0); turn(e, yaw); });
        for (int i = 1; i <= ticks; i++) {
            Vec3 p = a.lerp(b, i / (double) ticks);
            scene.world().modifyEntity(d, e -> e.setPos(p));
            scene.idle(1);
        }
        scene.world().modifyEntity(d, e -> { if (e instanceof DrekkiEntity k) k.setAnim(Anim.IDLE, 0); });
    }

    static void turn(net.minecraft.world.entity.Entity e, float yaw) {
        e.setYRot(yaw); e.yRotO = yaw;
        if (e instanceof DrekkiEntity k) { k.setYBodyRot(yaw); k.setYHeadRot(yaw); k.yBodyRotO = yaw; k.yHeadRotO = yaw; }
    }

    static void poof(SceneBuilder scene, Vec3 at) {
        scene.effects().emitParticles(at.add(0, 0.4, 0), scene.effects().simpleParticleEmitter(ParticleTypes.POOF, new Vec3(0, 0.03, 0)), 12, 1);
    }

    /** hiring the courier and sending a letter */
    static void send(SceneBuilder scene, SceneBuildingUtil util) {
        scene.title("mailbox_courier", "A courier carries the mail");
        scene.configureBasePlate(0, 0, 13);
        scene.scaleSceneView(0.8f);
        scene.showBasePlate();
        scene.idle(10);
        scene.world().showSection(util.select().position(BOX), Direction.DOWN);
        scene.world().showSection(util.select().position(2, 1, 1), Direction.DOWN);
        scene.idle(10);
        Vec3 spot = new Vec3(5.5, 1, 3.5);  /* on the bedding */
        var c = courier(scene, new Vec3(9.5, 1, 6.5), 135, 2, 4 + 2, 0, false);
        scene.idle(10);
        scene.overlay().showText(90).text("A courier drekki carries your mail: your own Fledgling wearing a satchel, or a Mature wearing a saddlebag")
            .pointAt(new Vec3(9.5, 1.6, 6.5)).placeNearTarget().attachKeyFrame();
        scene.idle(100);
        scene.world().showSection(util.select().position(5, 1, 3), Direction.DOWN);
        scene.idle(10);
        scene.overlay().showText(100).text("First place Straw Bedding within 2 blocks of the mailbox: the courier sits on it. Without free bedding there, Hire is refused. Each courier needs its own")
            .pointAt(util.vector().topOf(5, 1, 3)).placeNearTarget().attachKeyFrame();
        scene.idle(100);
        run(scene, c, new Vec3(9.5, 1, 6.5), spot, 30);
        scene.overlay().showControls(util.vector().topOf(BOX), Pointing.DOWN, 50).rightClick();
        scene.idle(10);
        scene.overlay().showText(90).text("With it out with you, open the mailbox and press Hire. It sits on the bedding facing the mailbox and sleeps there at its bedtime. When hungry it eats from its bag, then from the linked hatchery's troughs")
            .pointAt(util.vector().topOf(BOX)).placeNearTarget().attachKeyFrame();
        scene.world().modifyEntity(c, e -> { if (e instanceof DrekkiEntity k) { k.setJob(dev.frosthaven.ranchercompanion.mail.MailCourier.ROLE); k.sitView = true; } turn(e, 180); });  /* sits on its bedding, facing the mailbox */
        scene.idle(100);
        scene.overlay().showText(80).text("At work it wears a News Cap, unless it already wears a hat of its own")
            .pointAt(spot.add(0, 1, 0)).placeNearTarget();
        scene.idle(90);
        scene.overlay().showText(100).text("Press Write: pick a player who has joined this world, write up to 256 characters, put up to 3 stacks in, and press Send")
            .pointAt(util.vector().topOf(BOX)).placeNearTarget().attachKeyFrame();
        scene.idle(110);
        Vec3 out = spot.add(0, 0, 8);  /* ponder place 5.5, 11.6 */
        scene.world().modifyEntity(c, e -> { if (e instanceof DrekkiEntity k) k.sitView = false; });  /* up, and off */
        run(scene, c, spot, out, 40);
        poof(scene, out);
        scene.world().modifyEntity(c, net.minecraft.world.entity.Entity::discard);
        scene.overlay().showText(100).text("The courier runs off with it. By its Speed rank the letter arrives in S 1, A 2, B 3, C 4 or D 5 minutes, however far")
            .pointAt(util.vector().topOf(BOX)).placeNearTarget().attachKeyFrame();
        scene.idle(110);
        scene.overlay().showText(90).text("Send more while it is away: there is no limit. It comes back when its trip is over")
            .pointAt(util.vector().topOf(BOX)).placeNearTarget();
        scene.idle(100);
        scene.overlay().showText(90).text("Dismiss sends it home to its hatchery. Breaking the mailbox or its bedding does too; your letters stay yours")
            .pointAt(util.vector().topOf(BOX)).placeNearTarget();
        scene.idle(100);
        scene.markAsFinished();
    }

    /** a letter arrives: the visit, the flag and marker, opening and taking the items */
    static void receive(SceneBuilder scene, SceneBuildingUtil util) {
        scene.title("mailbox_receive", "Receiving mail");
        scene.configureBasePlate(0, 0, 13);
        scene.scaleSceneView(0.8f);
        scene.showBasePlate();
        scene.idle(10);
        scene.world().showSection(util.select().position(RBOX), Direction.DOWN);
        scene.world().showSection(util.select().position(2, 1, 5), Direction.DOWN);
        /* the viewer's own mailbox, so the marker shows for them as it would in their world */
        var me = net.minecraft.client.Minecraft.getInstance().player;
        if (me != null) scene.world().modifyBlockEntityNBT(util.select().position(RBOX), MailboxBlockEntity.class, nbt -> nbt.putUUID("Owner", me.getUUID()));
        scene.idle(15);
        Vec3 far = new Vec3(12.5, 1, 7.6), near = new Vec3(6.6, 1, 7.6);
        poof(scene, far);
        var c = courier(scene, far, 90, 3, 8 + 3, 1, false);
        scene.overlay().showText(80).text("When a letter comes, the sender's courier runs up to your mailbox")
            .pointAt(far.add(0, 1.5, 0)).placeNearTarget().attachKeyFrame();
        run(scene, c, far, near, 40);
        scene.world().modifyBlock(RBOX, st -> st.setValue(MailboxBlock.FLAG, true), false);
        scene.idle(40);
        run(scene, c, near, far, 40);
        poof(scene, far);
        scene.world().modifyEntity(c, net.minecraft.world.entity.Entity::discard);
        scene.idle(10);
        scene.overlay().showText(90).text("The flag goes up while you have unread mail. The envelope over it shows only to you and players with Mail")
            .pointAt(util.vector().topOf(RBOX)).placeNearTarget().attachKeyFrame();
        scene.idle(100);
        scene.overlay().showText(80).text("Chat says who sent it. At login, a line counts your unread letters")
            .pointAt(util.vector().topOf(RBOX)).placeNearTarget();
        scene.idle(90);
        scene.overlay().showControls(util.vector().topOf(RBOX), Pointing.DOWN, 50).rightClick();
        scene.idle(10);
        scene.overlay().showText(90).text("Open the mailbox and click a letter to read it. Click an item under the text to take it")
            .pointAt(util.vector().topOf(RBOX)).placeNearTarget().attachKeyFrame();
        scene.world().modifyBlock(RBOX, st -> st.setValue(MailboxBlock.FLAG, false), false);
        scene.idle(100);
        scene.overlay().showText(90).text("Until you open it, the sender may recall it. Unopened for 7 days, it goes back to the sender with its items")
            .pointAt(util.vector().topOf(RBOX)).placeNearTarget();
        scene.idle(100);
        scene.overlay().showText(90).text("Delete a letter once its items are taken. Letters from The Benefactor stay: archive them, and they wait in the Quest view")
            .pointAt(util.vector().topOf(RBOX)).placeNearTarget();
        scene.idle(100);
        scene.markAsFinished();
    }
}
