package dev.frosthaven.ranchercompanion.block;

import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

/**
 * The mail window's container (spec, Mail): the compose slots of a letter being written (MailRules.PLAYER_ATTACH for a
 * game that has 0.13.1's MailTakeAll channel, the three of 0.13.0 for an older one: both sides must build the same slots),
 * then the player's inventory. The compose slots are the player's own items until Send takes them (Mail.send, in one server step);
 * closing the window gives them back. Everything else in the window (the letters, their attachments) is the list the
 * server sends (MailList, and MailLetter for the opened letter; MailSync for an older game); a letter's attachment is taken by a packet, never through a slot, so no slot trick can reach the list.
 * Menu buttons: 0 the list views, 1 the compose view (shift-click fills the compose slots only while it shows).
 */
public final class MailMenu extends AbstractContainerMenu {
    /** where things sit on the screen's texture (tools/screen_textures.py mail; MailScreen uses the same numbers) */
    public static final int W = 232, TOP = 144, H = TOP + 89, INV_X = (W - 176) / 2 + 8, INV_Y = TOP + 9, SLOT_X = 16, SLOT_Y = 99;

    public final BlockPos pos;
    /** whose mail list the window shows (server: always the viewer's own, at any mailbox) */
    public UUID listOwner;
    private final SimpleContainer compose;
    /** the compose view shows: its slots take items */
    public boolean composing;
    /** server: the letter this window last asked to read (MailAct.READ): its whole contents follow every list (MailLetter) */
    public UUID reading;

    public MailMenu(int id, Inventory inv, BlockPos pos, int composeSlots) {
        super(DrekkiMenus.MAIL.get(), id);
        this.pos = pos;
        compose = new SimpleContainer(Math.max(dev.frosthaven.ranchercompanion.mail.MailRules.ATTACH, Math.min(dev.frosthaven.ranchercompanion.mail.MailRules.PLAYER_ATTACH, composeSlots)));
        for (int i = 0; i < compose.getContainerSize(); i++)
            addSlot(new Slot(compose, i, SLOT_X + i * 20, SLOT_Y) {
                @Override public boolean isActive() { return composing; }
                @Override public boolean mayPlace(ItemStack s) { return composing; }
            });
        for (int r = 0; r < 3; r++) for (int c = 0; c < 9; c++) addSlot(new Slot(inv, 9 + r * 9 + c, INV_X + c * 18, INV_Y + r * 18));
        for (int c = 0; c < 9; c++) addSlot(new Slot(inv, c, INV_X + c * 18, INV_Y + 58));
    }

    /** the client's copy: the pos, then the compose slots when the server wrote them (0.13.1; else the three of 0.13.0) */
    public static MailMenu client(int id, Inventory inv, RegistryFriendlyByteBuf buf) {
        BlockPos pos = buf.readBlockPos();
        return new MailMenu(id, inv, pos, buf.isReadable() ? buf.readVarInt() : dev.frosthaven.ranchercompanion.mail.MailRules.ATTACH);
    }

    /** the compose slots this window has */
    public int composeSlots() { return compose.getContainerSize(); }

    public static void open(ServerPlayer p, MailboxBlockEntity be) {
        BlockPos pos = be.getBlockPos();
        if (dev.frosthaven.ranchercompanion.ranch.Ranch.TEST_SCREENS.contains(p.getUUID())) {  /* GameTests: the menu without a packet (as the hatchery's) */
            MailMenu m = new MailMenu(1, p.getInventory(), pos, dev.frosthaven.ranchercompanion.mail.MailRules.PLAYER_ATTACH);
            m.listOwner = p.getUUID();
            p.containerMenu = m;
            return;
        }
        boolean six = dev.frosthaven.ranchercompanion.ranch.Ranch.takes(p, dev.frosthaven.ranchercompanion.net.MailTakeAll.TYPE);
        int slots = six ? dev.frosthaven.ranchercompanion.mail.MailRules.PLAYER_ATTACH : dev.frosthaven.ranchercompanion.mail.MailRules.ATTACH;
        p.openMenu(new SimpleMenuProvider((id, inv, pl) -> {
            MailMenu m = new MailMenu(id, inv, pos, slots);
            m.listOwner = p.getUUID();
            return m;
        }, net.minecraft.network.chat.Component.translatable("block.rancher_companion.mailbox")), buf -> { buf.writeBlockPos(pos); if (six) buf.writeVarInt(slots); });
    }

    /** the compose slots' items, taken out in one step (Send) */
    public java.util.List<ItemStack> takeCompose() {
        java.util.List<ItemStack> out = new java.util.ArrayList<>();
        for (int i = 0; i < compose.getContainerSize(); i++) out.add(compose.removeItemNoUpdate(i));
        broadcastChanges();
        return out;
    }

    public boolean composeEmpty() { return compose.isEmpty(); }

    /** the compose slots' items as they lie (not copies: read only) */
    public java.util.List<ItemStack> composeItems() { return compose.getItems(); }

    @Override
    public boolean clickMenuButton(Player p, int id) {
        if (id != 0 && id != 1) return false;
        composing = id == 1;
        return true;
    }

    @Override
    public ItemStack quickMoveStack(Player p, int index) {
        Slot s = slots.get(index);
        if (!s.hasItem()) return ItemStack.EMPTY;
        ItemStack st = s.getItem(), before = st.copy();
        int c = composeSlots();
        if (index < c) { if (!moveItemStackTo(st, c, slots.size(), true)) return ItemStack.EMPTY; }
        else if (!composing || !moveItemStackTo(st, 0, c, false)) return ItemStack.EMPTY;
        if (st.isEmpty()) s.setByPlayer(ItemStack.EMPTY); else s.setChanged();
        return before;
    }

    @Override
    public boolean stillValid(Player p) {
        if (p.distanceToSqr(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5) > 64) return false;
        if (p.level().isClientSide) return p.level().getBlockEntity(pos) instanceof MailboxBlockEntity;
        return p.level().getBlockEntity(pos) instanceof MailboxBlockEntity && p.getUUID().equals(listOwner)
            && dev.frosthaven.ranchercompanion.mail.Mail.mayOpen(p);
    }

    @Override
    public void removed(Player p) {
        super.removed(p);
        clearContainer(p, compose);  /* a letter not sent: its items back */
    }
}
