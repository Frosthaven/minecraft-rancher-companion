package dev.frosthaven.ranchercompanion.item;

import java.util.ArrayList;
import java.util.List;
import java.util.function.IntPredicate;
import net.minecraft.core.NonNullList;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerSynchronizer;
import net.minecraft.world.item.ItemStack;

/**
 * A menu's sync to its player with a drekki's bag kept light (0.13.3), as 0.13.2 did for a placed bag and a tombstone's
 * update tag. The server's slots keep the whole stacks; only what goes to the client changes:
 * <ul>
 * <li>shown slots (the drekki screen's bag slot, a tombstone's gear) carry the bag with its contents as item and
 *     count only (BagItem.light): the player is not looking inside it, and a bag of 63 written books was about 19 MB;</li>
 * <li>alone slots (a bag's own contents) go one slot a packet, never all in the window's first packet, and a stack in
 *     them that holds items (a bundle) goes as BagItem.light too. A packet then holds one stack whose contents are item
 *     and count only: at most about 310 kB, a stack of written books of 100 pages a player signed (one stack, its book
 *     encoded once; a bag takes no shulker box).</li>
 * </ul>
 * Taking a stack out gives the real one (the server's). The carried stack and data slots go as they are.
 */
public final class LightSync implements ContainerSynchronizer {
    private final ContainerSynchronizer in;
    private final IntPredicate shown, alone;

    public LightSync(ContainerSynchronizer in, IntPredicate shown, IntPredicate alone) { this.in = in; this.shown = shown; this.alone = alone; }

    /** the stack as the client gets it in this slot */
    ItemStack sent(int slot, ItemStack s) { return shown.test(slot) || alone.test(slot) ? BagItem.light(s) : s; }

    @Override
    public void sendInitialData(AbstractContainerMenu menu, NonNullList<ItemStack> items, ItemStack carried, int[] data) {
        NonNullList<ItemStack> first = NonNullList.withSize(items.size(), ItemStack.EMPTY);
        List<Integer> later = new ArrayList<>();
        for (int i = 0; i < items.size(); i++) {
            ItemStack s = items.get(i);
            if (alone.test(i) && !s.isEmpty()) later.add(i);
            else first.set(i, sent(i, s));
        }
        in.sendInitialData(menu, first, carried, data);
        for (int i : later) in.sendSlotChange(menu, i, sent(i, items.get(i)));
    }

    @Override
    public void sendSlotChange(AbstractContainerMenu menu, int slot, ItemStack s) { in.sendSlotChange(menu, slot, sent(slot, s)); }

    @Override
    public void sendCarriedChange(AbstractContainerMenu menu, ItemStack s) { in.sendCarriedChange(menu, s); }

    @Override
    public void sendDataChange(AbstractContainerMenu menu, int id, int value) { in.sendDataChange(menu, id, value); }
}
