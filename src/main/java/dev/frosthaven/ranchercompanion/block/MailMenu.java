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
 * The mail window's container (spec, Mail): the three compose slots of a letter being written, then the player's
 * inventory. The compose slots are the player's own items until Send takes them (Mail.send, in one server step);
 * closing the window gives them back. Everything else in the window (the letters, their attachments) is the MailSync the
 * server sends; a letter's attachment is taken by a packet, never through a slot, so no slot trick can reach the list.
 * Menu buttons: 0 the list views, 1 the compose view (shift-click fills the compose slots only while it shows).
 */
public final class MailMenu extends AbstractContainerMenu {
    /** where things sit on the screen's texture (tools/screen_textures.py mail; MailScreen uses the same numbers) */
    public static final int W = 232, TOP = 144, H = TOP + 89, INV_X = (W - 176) / 2 + 8, INV_Y = TOP + 9, SLOT_X = 16, SLOT_Y = 99, COMPOSE = 3;

    public final BlockPos pos;
    /** whose mail list the window shows (server: the mailbox's owner) */
    public UUID listOwner;
    private final SimpleContainer compose = new SimpleContainer(COMPOSE);
    /** the compose view shows: its slots take items */
    public boolean composing;

    public MailMenu(int id, Inventory inv, BlockPos pos) {
        super(DrekkiMenus.MAIL.get(), id);
        this.pos = pos;
        for (int i = 0; i < COMPOSE; i++)
            addSlot(new Slot(compose, i, SLOT_X + i * 20, SLOT_Y) {
                @Override public boolean isActive() { return composing; }
                @Override public boolean mayPlace(ItemStack s) { return composing; }
            });
        for (int r = 0; r < 3; r++) for (int c = 0; c < 9; c++) addSlot(new Slot(inv, 9 + r * 9 + c, INV_X + c * 18, INV_Y + r * 18));
        for (int c = 0; c < 9; c++) addSlot(new Slot(inv, c, INV_X + c * 18, INV_Y + 58));
    }

    public static MailMenu client(int id, Inventory inv, RegistryFriendlyByteBuf buf) { return new MailMenu(id, inv, buf.readBlockPos()); }

    public static void open(ServerPlayer p, MailboxBlockEntity be) {
        BlockPos pos = be.getBlockPos();
        if (dev.frosthaven.ranchercompanion.ranch.Ranch.TEST_SCREENS.contains(p.getUUID())) {  /* GameTests: the menu without a packet (as the hatchery's) */
            MailMenu m = new MailMenu(1, p.getInventory(), pos);
            m.listOwner = be.owner();
            p.containerMenu = m;
            return;
        }
        p.openMenu(new SimpleMenuProvider((id, inv, pl) -> {
            MailMenu m = new MailMenu(id, inv, pos);
            m.listOwner = be.owner();
            return m;
        }, net.minecraft.network.chat.Component.translatable("block.rancher_companion.mailbox")), buf -> buf.writeBlockPos(pos));
    }

    /** the compose slots' items, taken out in one step (Send) */
    public java.util.List<ItemStack> takeCompose() {
        java.util.List<ItemStack> out = new java.util.ArrayList<>();
        for (int i = 0; i < COMPOSE; i++) out.add(compose.removeItemNoUpdate(i));
        broadcastChanges();
        return out;
    }

    public boolean composeEmpty() { return compose.isEmpty(); }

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
        if (index < COMPOSE) { if (!moveItemStackTo(st, COMPOSE, slots.size(), true)) return ItemStack.EMPTY; }
        else if (!composing || !moveItemStackTo(st, 0, COMPOSE, false)) return ItemStack.EMPTY;
        if (st.isEmpty()) s.setByPlayer(ItemStack.EMPTY); else s.setChanged();
        return before;
    }

    @Override
    public boolean stillValid(Player p) {
        if (p.distanceToSqr(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5) > 64) return false;
        if (p.level().isClientSide) return p.level().getBlockEntity(pos) instanceof MailboxBlockEntity;
        return p.level().getBlockEntity(pos) instanceof MailboxBlockEntity be && listOwner != null && listOwner.equals(be.owner())
            && dev.frosthaven.ranchercompanion.mail.Mail.mayUse(p, be);
    }

    @Override
    public void removed(Player p) {
        super.removed(p);
        clearContainer(p, compose);  /* a letter not sent: its items back */
    }
}
