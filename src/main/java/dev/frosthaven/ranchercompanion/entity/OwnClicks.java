package dev.frosthaven.ranchercompanion.entity;

import dev.frosthaven.ranchercompanion.block.HatcheryBlockEntity;
import dev.frosthaven.ranchercompanion.block.TroughBlockEntity;
import dev.frosthaven.ranchercompanion.block.TroughLinks;
import dev.frosthaven.ranchercompanion.item.WhistleItem;
import dev.frosthaven.ranchercompanion.ranch.Access;
import dev.frosthaven.ranchercompanion.ranch.Ranch;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.neoforged.neoforge.common.util.TriState;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;

/**
 * An owner's click on their own drekki, and their whistle, work on land another player claimed (Shane, 2026-11-23).
 * Claim mods (FTB Chunks and MineColonies in the Haven pack) cancel a visitor's clicks there, on every entity alike.
 * These listeners run last and see cancelled events: they let the click through again where our own permission
 * answer allows it (Part 1 review: grants did nothing on claimed land). On the server that is the Access answer in
 * the hatchery's mode (Manual, colony or chunk): the owner, or Care or Handle on a drekki, any group on a hatchery,
 * Care on a trough, anyone on an owned mailbox. The client cannot know every mode's answer, so it lets a click on any owned drekki, hatchery or
 * trough go to the server, which decides (and keeps the claim's cancel when the answer is no). An employed drekki is
 * left alone: its clicks are cancelled on purpose (DrekkiInteract, Create).
 */
public final class OwnClicks {
    private OwnClicks() {}

    /** the click on this drekki goes through: an owned one with no job, and on the server a player who may Care or Handle */
    public static boolean through(Player p, Entity target) {
        if (!(target instanceof DrekkiEntity d) || d.job() != 0 || d.owner() == null) return false;
        if (p.level().isClientSide) return true;
        return p.getUUID().equals(d.owner()) || p.getUUID().equals(d.keeper()) || Access.may(p, d, Access.Group.CARE) || Access.may(p, d, Access.Group.HANDLE)
            || Access.may(p, d, Access.Group.TAKE_OUT);
    }

    /** a click on a hatchery (any group there, or at No hatchery, opens its screen) or a trough (Care) goes through; on an
     *  owned mailbox anyone's does (every mailbox is everyone's: it opens the clicker's own mail; Mail.open; a dye in hand
     *  stays its owner's, MailboxBlock.useItemOn) */
    public static boolean through(Player p, net.minecraft.world.level.Level level, net.minecraft.core.BlockPos pos) {
        var be = level.getBlockEntity(pos);
        if (be instanceof dev.frosthaven.ranchercompanion.block.MailboxBlockEntity m) return m.owner() != null && dev.frosthaven.ranchercompanion.mail.Mail.mayOpen(p);
        if (be instanceof HatcheryBlockEntity h) return level.isClientSide ? h.owner() != null : h.owner() != null && Ranch.mayView(p, h);
        if (be instanceof TroughBlockEntity t) return level.isClientSide ? t.owner() != null : t.owner() != null && TroughLinks.mayCare(p, t, false);
        return false;
    }

    public static void onEntity(PlayerInteractEvent.EntityInteract ev) {
        /* a lead keeps its own rule (DrekkiInteract.mayLead), which our own refusal there also cancels by */
        if (ev.getItemStack().is(net.minecraft.world.item.Items.LEAD) && ev.getTarget() instanceof DrekkiEntity d && !DrekkiInteract.mayLead(ev.getEntity(), d)) return;
        if (ev.getItemStack().is(net.minecraft.world.item.Items.NAME_TAG) && ev.getTarget() instanceof DrekkiEntity d && !Access.may(ev.getEntity(), d, Access.Group.HANDLE)) return;
        if (ev.isCanceled() && (through(ev.getEntity(), ev.getTarget()) || pet(ev.getEntity(), ev.getTarget(), ev.getHand()))) ev.setCanceled(false);
    }

    public static void onEntitySpecific(PlayerInteractEvent.EntityInteractSpecific ev) {
        if (ev.isCanceled() && (through(ev.getEntity(), ev.getTarget()) || pet(ev.getEntity(), ev.getTarget(), ev.getHand()))) ev.setCanceled(false);
    }

    /** anyone's pet gesture on an owned drekki with no job (Shane, 2026-12-07: anyone may pet): that exact click only, an
     *  empty main hand while sneaking, so no item use, feeding, riding, name tag or lead goes through with it. An employed
     *  one is petted in DrekkiInteract.onEntityInteractSpecific, before any cancel (review finding 1: letting the click
     *  through here gave a Handle player its screen and a pet in one click, and undid Create's cancel on a seated worker) */
    static boolean pet(Player p, Entity target, net.minecraft.world.InteractionHand hand) {
        return target instanceof DrekkiEntity d && d.owner() != null && d.job() == 0 && DrekkiInteract.petGesture(p, d, hand);
    }

    /** the whistle with a block in reach: the click goes on to the whistle, and never to the block */
    public static void onBlock(PlayerInteractEvent.RightClickBlock ev) {
        if (!ev.isCanceled()) return;
        if (!(ev.getItemStack().getItem() instanceof WhistleItem)) {
            /* our block's own use only (food, tuning, its screen): the held item's own use stays refused there (a spawn egg,
               an armor stand: Part 2 review, finding 8) */
            if (through(ev.getEntity(), ev.getLevel(), ev.getPos())) { ev.setCanceled(false); ev.setUseBlock(TriState.DEFAULT); ev.setUseItem(TriState.FALSE); }
            return;
        }
        ev.setCanceled(false);
        ev.setUseBlock(TriState.FALSE);
    }

    public static void onItem(PlayerInteractEvent.RightClickItem ev) {
        if (ev.isCanceled() && ev.getItemStack().getItem() instanceof WhistleItem) ev.setCanceled(false);
    }
}
