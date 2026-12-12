package dev.frosthaven.ranchercompanion.entity;

import dev.frosthaven.ranchercompanion.look.Diet;

import dev.frosthaven.ranchercompanion.DrekkiSounds;
import dev.frosthaven.ranchercompanion.item.DrekkiItems;
import dev.frosthaven.ranchercompanion.ranch.Access;
import dev.frosthaven.ranchercompanion.ranch.Ranch;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/**
 * A player's right-click on a live drekki (spec, Pup release): sneak with an empty hand pets it; a hat in hand puts it
 * on; an empty hand opens the drekki screen (its hat slot). Name tags and carriers are the items' own interactions.
 * Each asks the permission question (ranch/Access; spec, Permissions): petting needs none (anyone may pet, Shane
 * 2026-12-07), feeding is Care, hats, riding, the
 * screen and names Handle; carriers and the Potion of Horizons stay its owner's. Null passes to the vanilla mob
 * interactions. The client asks its held grants, so only the arm swing can differ from the server's answer.
 */
public final class DrekkiInteract {
    private DrekkiInteract() {}

    static InteractionResult interact(DrekkiEntity d, Player player, InteractionHand hand) {
        /* an abandoned stable's stray: fed what its diet eats, it becomes the feeder's (Ranch.tameWild) */
        if (!d.live() && d.wildHome() != null && !d.guardian() && hand == InteractionHand.MAIN_HAND
            && dev.frosthaven.ranchercompanion.life.Vitals.eats(d, player.getItemInHand(hand))) {
            if (player instanceof net.minecraft.server.level.ServerPlayer sp) Ranch.tameWild(sp, d, player.getItemInHand(hand));
            return InteractionResult.sidedSuccess(d.level().isClientSide);
        }
        if (!d.live()) return null;  /* live() is synched, so the client agrees and swings the arm on a click that does something */
        /* at work every click of ours is handled first (onEntityInteractSpecific); a plain click it left is its job's
           (Create: a schedule handed over or taken back, a stock keeper's order screen) */
        if (d.job() > 0 && !player.isSecondaryUseActive()) return null;
        ItemStack stack = player.getItemInHand(hand);
        boolean mine = Access.owner(player, d.owner());
        boolean care = Access.may(player, d, Access.Group.CARE), handle = Access.may(player, d, Access.Group.HANDLE);
        if (petGesture(player, d, hand)) {  /* anyone may pet any drekki (Shane, 2026-12-07): no permission asked */
            if (d.job() > 0) return null;  /* at work the pet, or the screen, came with the sneak click's first event (onEntityInteractSpecific) */
            if (hand != InteractionHand.MAIN_HAND) return InteractionResult.PASS;
            if (!d.level().isClientSide) pet(d);
            return InteractionResult.sidedSuccess(d.level().isClientSide);
        }
        if (stack.getItem() instanceof dev.frosthaven.ranchercompanion.item.CarrierItem && !mine && !(d.isOut() && dev.frosthaven.ranchercompanion.ranch.Keep.mayCarry(player, d))) {
            if (!d.level().isClientSide) player.displayClientMessage(Component.translatable("message.rancher_companion.not_yours", Ranch.ownerName(d)), true);
            return InteractionResult.sidedSuccess(d.level().isClientSide);
        }
        int hat = DrekkiItems.hatIndex(stack);
        if (hat > 0 && handle && !d.ghost()) {
            if (!d.level().isClientSide) {
                int old = d.hat();
                d.setGear(hat, d.barding(), d.dye());
                stack.consume(1, player);
                if (old > 0) player.getInventory().placeItemBackInInventory(DrekkiItems.hatStack(old));
                d.playSound(net.minecraft.sounds.SoundEvents.ARMOR_EQUIP_LEATHER.value(), 0.8f, 1.2f);
                Ranch.touch(d);
            }
            return InteractionResult.sidedSuccess(d.level().isClientSide);
        }
        /* the Potion of Horizons, from its owner's hand: one more trait slot, once (spec, Traits: caps) */
        if (mine && hand == InteractionHand.MAIN_HAND && !d.ghost() && dev.frosthaven.ranchercompanion.item.DrekkiPotions.horizons(stack)) {
            if (!d.level().isClientSide) dev.frosthaven.ranchercompanion.item.DrekkiPotions.feed(d, player, stack);
            return InteractionResult.sidedSuccess(d.level().isClientSide);
        }
        /* hand feeding (spec, Hunger: the player's hand at any time): its owner, with food it eats, while it has any room.
           (while its shank bar is not full). Food it will not take now says why on the action bar instead of opening the screen */
        if (care && hand == InteractionHand.MAIN_HAND && !d.ghost() && !handFeeds(d, stack) && foodDiet(d, stack) != null) {
            /* the diet first, then fullness (review finding 6: a full, hurt pup offered another diet's food heard "Not
               hungry", though it takes its own food while hurt) */
            if (!d.level().isClientSide) player.displayClientMessage(eatsDiet(d, stack)
                ? Component.translatable("message.rancher_companion.not_hungry")
                : Component.translatable("message.rancher_companion.wrong_diet", Diet.of(dev.frosthaven.ranchercompanion.life.DietPick.wants(d)).label), true);  /* a pup with a pick: its pick's */
            return InteractionResult.sidedSuccess(d.level().isClientSide);
        }
        if (care && hand == InteractionHand.MAIN_HAND && !d.ghost() && handFeeds(d, stack)) return feed(d, player, stack);
        /* a saddled Mature takes its owner on its back at a click, whatever the hand holds, but for an item with a use of
           its own on a drekki (above, and opensScreen). Its screen: the inventory key while riding, or a sneak click
           with an item in hand (spec, Stage 3) */
        if (handle && hand == InteractionHand.MAIN_HAND && opensScreen(stack) && !player.isSecondaryUseActive() && d.rideable() && !d.isVehicle() && !player.isPassenger()) {
            if (!d.level().isClientSide) { d.setSleepingLoop(false); d.getNavigation().stop(); d.setTarget(null); player.startRiding(d); }
            return InteractionResult.sidedSuccess(d.level().isClientSide);
        }
        /* the drekki screen (its hat slot and your inventory): with an empty hand or any item that does nothing else to a drekki */
        if (d.job() == 0 && (handle || Access.may(player, d, Access.Group.OWNER) || Access.may(player, d, Access.Group.MANAGE)) && hand == InteractionHand.MAIN_HAND && opensScreen(stack)) {  /* Owner rights alone: Take ownership; Manage alone: Lend, the bag */
            if (player instanceof net.minecraft.server.level.ServerPlayer sp) openScreen(sp, d, false);
            return InteractionResult.sidedSuccess(d.level().isClientSide);
        }
        return null;
    }

    /** one item from the hand of a player who may Care: a meal and a little health */
    private static InteractionResult feed(DrekkiEntity d, Player player, ItemStack stack) {
        if (!d.level().isClientSide) {
            handFeed(d, stack);
            stack.consume(1, player);
        }
        return InteractionResult.sidedSuccess(d.level().isClientSide);
    }

    /** a meal from a hand (a player's, or a Drekki Stable's rancher): one of this food, a little health, the feed loop.
     *  The food is not used up here */
    public static void handFeed(DrekkiEntity d, ItemStack food) {
        dev.frosthaven.ranchercompanion.life.Vitals.eat(d, food.copyWithCount(1), true);
        dev.frosthaven.ranchercompanion.life.Vitals.ownHeal(d, dev.frosthaven.ranchercompanion.life.Life.HAND_HEAL);
        d.act(dev.frosthaven.ranchercompanion.look.Anim.FEED, 30);
        Ranch.touch(d);
    }

    /** the drekki screen for its owner; traits: open on the Traits tab (the chat offer) */
    public static void openScreen(net.minecraft.server.level.ServerPlayer sp, DrekkiEntity d, boolean traits) {
        if (Ranch.TEST_SCREENS.contains(sp.getUUID())) { sp.containerMenu = new DrekkiMenu(1, sp.getInventory(), d, traits); return; }
        sp.openMenu(new net.minecraft.world.SimpleMenuProvider((id, inv, p) -> new DrekkiMenu(id, inv, d, traits),
            d.hasCustomName() ? d.getCustomName() : Component.literal(d.lineage().name())), buf -> { buf.writeVarInt(d.getId()); buf.writeBoolean(traits);
                var e = d.drekkiId() == null ? null : Ranch.roster(sp.server).get(d.drekkiId());
                buf.writeVarInt(e == null ? 0 : dev.frosthaven.ranchercompanion.ranch.GrantEdits.groupsOn(sp, e)); });
    }

    /** items with their own use on a drekki keep it: carriers, name tags, leads, spawn eggs, Create's train schedule (handed
     *  to a drekki on a train seat, it makes it the conductor; hats are handled above) */
    public static boolean opensScreen(ItemStack stack) {
        return stack.isEmpty() || !(stack.getItem() instanceof dev.frosthaven.ranchercompanion.item.CarrierItem
            || stack.is(Items.NAME_TAG) || stack.is(Items.LEAD) || stack.getItem() instanceof net.minecraft.world.item.SpawnEggItem
            || SCHEDULE.equals(net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(stack.getItem())));
    }

    private static final net.minecraft.resources.ResourceLocation SCHEDULE = net.minecraft.resources.ResourceLocation.parse("create:schedule");

    /**
     * Employed, the clicks match a drekki off duty (Shane, 2026-12-11: an owner could not pet a mail courier): anyone's
     * empty-hand sneak click pets it; a plain click with its food feeds it (Care); a player with Handle (or Owner rights)
     * gets its screen (Recall from job) by a plain click, or by a sneak click with an item in hand. A Create job keeps the
     * plain click for Create (a schedule handed over or taken back, a stock keeper's order screen), so there only the
     * sneak click with an item opens the screen. Before Create's own handler (this one runs at HIGH) and before a claim's
     * cancel: each click handled here is done, and nothing lets it through to the entity's own interaction (review finding 1).
     */
    public static void onEntityInteractSpecific(net.neoforged.neoforge.event.entity.player.PlayerInteractEvent.EntityInteractSpecific ev) {
        Player p = ev.getEntity();
        if (!(ev.getTarget() instanceof DrekkiEntity d) || d.job() == 0) return;
        boolean client = ev.getLevel().isClientSide, main = ev.getHand() == InteractionHand.MAIN_HAND;
        if (petGesture(p, d, ev.getHand())) {  /* anyone, the owner too */
            if (!client) pet(d);
            done(ev, InteractionResult.sidedSuccess(client));
            return;
        }
        boolean sneak = p.isSecondaryUseActive();
        if (!sneak) {
            /* at work it is still fed by hand (Care; Shane, 2026-12-04: guards starved, and food in hand did nothing) */
            if (main && !d.ghost() && handFeeds(d, ev.getItemStack()) && Access.may(p, d, Access.Group.CARE)) { done(ev, feed(d, p, ev.getItemStack())); return; }
            if (createJob(d.job()) || !opensScreen(ev.getItemStack())) return;  /* Create's click; a name tag's or lead's own use */
        }
        if (!Access.may(p, d, Access.Group.HANDLE) && !Access.may(p, d, Access.Group.OWNER)) return;  /* its screen at work: Handle (Owner rights: Take ownership) */
        if (main && p instanceof net.minecraft.server.level.ServerPlayer sp) openScreen(sp, d, false);
        done(ev, main ? InteractionResult.sidedSuccess(client) : InteractionResult.PASS);
    }

    private static void done(net.neoforged.neoforge.event.entity.player.PlayerInteractEvent.EntityInteractSpecific ev, InteractionResult r) {
        ev.setCancellationResult(r);
        ev.setCanceled(true);
    }

    /** a Create job (a seat's role): Create owns the plain click on the sitter */
    public static boolean createJob(int job) {
        return job >= dev.frosthaven.ranchercompanion.ranch.Seats.EMPLOYED && job <= dev.frosthaven.ranchercompanion.ranch.Seats.STOCK_KEEPER;
    }

    /** the pet gesture: a sneak click with an empty main hand on a live drekki that is not a ghost (Recently pet only
     *  starts over, so many players petting add nothing). The one click OwnClicks lets through for anyone on claimed land */
    public static boolean petGesture(Player p, DrekkiEntity d, InteractionHand hand) {
        return hand == InteractionHand.MAIN_HAND && p.getItemInHand(InteractionHand.MAIN_HAND).isEmpty() && p.isSecondaryUseActive() && d.live() && !d.ghost();
    }

    /** who may put a lead on it: its owner, or Handle on one that is out */
    public static boolean mayLead(Player p, DrekkiEntity d) { return Access.owner(p, d.owner()) || d.isOut() && Access.may(p, d, Access.Group.HANDLE); }

    /** a name tag runs before the mob's own interaction, so who may name it (Handle) is checked on the event */
    public static void onEntityInteract(net.neoforged.neoforge.event.entity.player.PlayerInteractEvent.EntityInteract ev) {
        /* a lead: vanilla leashes any mob before its own interaction runs, so a stranger led a home drekki away (Part 1
           review). Its owner may, and a player with Handle on one that is out (it still goes back to its owner) */
        if (ev.getTarget() instanceof DrekkiEntity ld && ld.owned() && ev.getItemStack().is(Items.LEAD) && !ld.isLeashed()
            && !mayLead(ev.getEntity(), ld)) {
            if (!ld.level().isClientSide) ev.getEntity().displayClientMessage(Component.translatable("message.rancher_companion.not_yours", Ranch.ownerName(ld)), true);
            ev.setCanceled(true);
            ev.setCancellationResult(InteractionResult.sidedSuccess(ld.level().isClientSide));
            return;
        }
        if (!(ev.getTarget() instanceof DrekkiEntity d) || !d.owned() || !ev.getItemStack().is(Items.NAME_TAG)) return;
        if (Access.may(ev.getEntity(), d, Access.Group.HANDLE)) {
            if (!d.level().isClientSide) d.level().getServer().execute(() -> Ranch.touch(d));  /* after the tag applies */
            return;
        }
        if (!d.level().isClientSide) ev.getEntity().displayClientMessage(Component.translatable("message.rancher_companion.not_yours", Ranch.ownerName(d)), true);
        ev.setCanceled(true);
        ev.setCancellationResult(InteractionResult.sidedSuccess(d.level().isClientSide));
    }

    /** food it eats now: its diet's (any diet while open), while its shank bar is not full; the client predicts from the default lists */
    public static boolean handFeeds(DrekkiEntity d, ItemStack stack) {
        /* the bar is not full (half a shank or more missing), or it is hurt: a food from the hand also heals */
        if (d.food() > dev.frosthaven.ranchercompanion.life.Life.FOOD_MAX - 0.5 && d.getHealth() >= d.getMaxHealth()) return false;
        return eatsDiet(d, stack);
    }

    /** a food of the diet it eats now: its own diet's, a pup's pick's, any diet's for a Random pup */
    private static boolean eatsDiet(DrekkiEntity d, ItemStack stack) {
        var diet = foodDiet(d, stack);
        int want = dev.frosthaven.ranchercompanion.life.DietPick.wants(d);  /* -1: a Random pup eats any */
        return diet != null && (want < 0 || diet.ordinal() == want);
    }

    /** the diet a food belongs to (any diet's), or null for no food */
    private static Diet foodDiet(DrekkiEntity d, ItemStack stack) {
        return d.level().isClientSide ? dev.frosthaven.ranchercompanion.FoodDiets.byDefault(stack) : dev.frosthaven.ranchercompanion.FoodDiets.of(stack);
    }

    /** a happy sound, hearts and a short lean-in; Recently pet starts over each time (spec, Mood) */
    public static void pet(DrekkiEntity d) {
        dev.frosthaven.ranchercompanion.life.Vitals.pet(d);
        if (d.petTicks() > 0) return;
        d.pet();
        d.level().playSound(null, d.getX(), d.getY(), d.getZ(), DrekkiSounds.CALL.get(), SoundSource.NEUTRAL, 0.6f, 1.5f + d.getRandom().nextFloat() * 0.2f);
        if (d.level() instanceof ServerLevel sl)
            sl.sendParticles(ParticleTypes.HEART, d.getX(), d.getY() + d.getBbHeight() + 0.2, d.getZ(), 3, 0.25, 0.1, 0.25, 0.02);
    }
}
