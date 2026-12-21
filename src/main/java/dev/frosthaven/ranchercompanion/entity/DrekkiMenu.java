package dev.frosthaven.ranchercompanion.entity;

import dev.frosthaven.ranchercompanion.block.DrekkiMenus;
import dev.frosthaven.ranchercompanion.item.BardingItem;
import dev.frosthaven.ranchercompanion.item.DrekkiBag;
import dev.frosthaven.ranchercompanion.item.DrekkiItems;
import dev.frosthaven.ranchercompanion.life.Life;
import dev.frosthaven.ranchercompanion.look.Gear;
import dev.frosthaven.ranchercompanion.ranch.Access;
import dev.frosthaven.ranchercompanion.ranch.Ranch;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

/**
 * The drekki screen (spec, Drekki screen): its equipment and the player's inventory. The hat slot is the drekki's hat;
 * from stage 2 a barding slot (barding of its own stage) and an accessory slot (a bag; spec, Accessory). Putting an item
 * in wears it, taking it out takes it off. Menu buttons: the stances 0..2 (Aggressive, Reactive, Passive), the trait
 * offer's yes and no 3 and 4, and the bag 5 (a right-click on the bag in the accessory slot opens it), sent by the game's
 * own button packet. A ghost's screen is read-only: its slots and stance are locked (spec, Ghost drekki).
 */
public final class DrekkiMenu extends AbstractContainerMenu {
    /** where the slots sit on the screen's texture (tools/screen_textures.py drekki; DrekkiScreen draws the same layout) */
    public static final int HAT_X = 8, HAT_Y = 27, BARDING_Y = 47, ACCESSORY_Y = 67, SADDLE_Y = 87;
    /** the inventory: vanilla's 176 wide, centered under the 220-wide top */
    public static final int INV_X = 22 + 8, INV_Y = 137;

    public final DrekkiEntity drekki;
    /** the layout this menu was opened with: the barding and accessory slots from stage 2 */
    public final boolean gear;
    /** a Mature's saddle slot, under the accessory */
    public final boolean saddled;
    /** opened from the chat offer: the screen starts on its Traits tab */
    public final boolean traitsTab;
    /** client: the viewer's groups on this drekki as the server sent them when it opened (Access.Group bits; -1 unknown) */
    public int viewerGroups = -1;
    private final SimpleContainer hat = new SimpleContainer(1), barding = new SimpleContainer(1), accessory = new SimpleContainer(1), saddle = new SimpleContainer(1);

    public DrekkiMenu(int id, Inventory inv, DrekkiEntity d) { this(id, inv, d, false); }

    public DrekkiMenu(int id, Inventory inv, DrekkiEntity d, boolean traitsTab) {
        super(DrekkiMenus.DREKKI.get(), id);
        this.drekki = d;
        this.traitsTab = traitsTab;
        this.gear = d != null && d.stage() >= 2;
        this.saddled = d != null && d.stage() >= 3;
        if (d != null) {
            hat.setItem(0, d.hat() > 0 ? DrekkiItems.hatStack(d.hat()) : ItemStack.EMPTY);
            barding.setItem(0, d.bardingItem());
            accessory.setItem(0, d.accessory());
            saddle.setItem(0, d.saddle());
        }
        if (d != null && !d.level().isClientSide) {
            hat.addListener(c -> {
                int now = DrekkiItems.hatIndex(c.getItem(0));
                if (now != d.hat()) { d.setGear(now, d.barding(), d.dye()); Ranch.touch(d); }
            });
            barding.addListener(c -> { if (c.getItem(0) != d.bardingItem()) { d.setBardingItem(c.getItem(0)); Ranch.touch(d); } });
            accessory.addListener(c -> { if (c.getItem(0) != d.accessory()) { d.setAccessory(c.getItem(0)); Ranch.touch(d); } });
            saddle.addListener(c -> { if (c.getItem(0) != d.saddle()) { d.setSaddle(c.getItem(0)); Ranch.touch(d); } });
        }
        addSlot(new Slot(hat, 0, HAT_X, HAT_Y) {
            @Override public boolean mayPlace(ItemStack s) { return !locked() && DrekkiItems.hatIndex(s) > 0; }
            @Override public boolean mayPickup(Player p) { return !gearLocked(p); }
            @Override public int getMaxStackSize() { return 1; }
        });
        if (gear) {
            addSlot(new Slot(barding, 0, HAT_X, BARDING_Y) {
                @Override public boolean mayPlace(ItemStack s) { return !locked() && fitsBarding(d, s); }
                @Override public boolean mayPickup(Player p) { return !slotLocked(p, 1) && !issued(getItem()) && !dev.frosthaven.ranchercompanion.item.BardingEnchants.bound(getItem(), p); }
                @Override public int getMaxStackSize() { return 1; }
            });
            addSlot(new Slot(accessory, 0, HAT_X, ACCESSORY_Y) {
                /* a mail courier's bag is neither taken nor swapped (courierBag) */
                @Override public boolean mayPlace(ItemStack s) { return !locked() && fitsAccessory(d, s) && !(courierBag() && hasItem()); }
                /* a guest with Handle puts a bag on, and takes one off only while it is empty, unless they may open it
                   (Manage, 0.11.2): what is in it is the owner's */
                @Override public boolean mayPickup(Player p) { return !gearLocked(p) && !issued(getItem()) && !courierBag() && (mayOpenBag(p) || bagEmpty(d)); }
                @Override public int getMaxStackSize() { return 1; }
            });
        }
        if (saddled) addSlot(new Slot(saddle, 0, HAT_X, SADDLE_Y) {
            @Override public boolean mayPlace(ItemStack s) { return !locked() && s.is(net.minecraft.world.item.Items.SADDLE); }
            @Override public boolean mayPickup(Player p) { return !gearLocked(p); }
            @Override public int getMaxStackSize() { return 1; }
        });
        for (int r = 0; r < 3; r++) for (int c = 0; c < 9; c++) addSlot(new Slot(inv, c + r * 9 + 9, INV_X + c * 18, INV_Y + r * 18));
        for (int c = 0; c < 9; c++) addSlot(new Slot(inv, c, INV_X + c * 18, INV_Y + 58));
    }

    /** barding of the drekki's own stage (spec, Barding: split by stage) */
    public static boolean fitsBarding(DrekkiEntity d, ItemStack s) { return d != null && d.stage() >= 2 && s.getItem() instanceof BardingItem; }

    /** a bag the drekki is old enough to wear: the satchel from stage 2, a saddlebag from stage 3 */
    /** the bag it wears holds nothing (or it wears none) */
    public static boolean bagEmpty(DrekkiEntity d) {
        var b = d.bagStorage();
        if (b == null) return true;
        for (int i = 0; i < b.getSlots(); i++) if (!b.getStackInSlot(i).isEmpty()) return false;
        return true;
    }

    public static boolean fitsAccessory(DrekkiEntity d, ItemStack s) {
        int kind = DrekkiBag.kindOf(s);
        return d != null && kind > 0 && Gear.BAG_STAGE[kind] <= d.stage();
    }

    private int invStart() { return saddled ? 4 : gear ? 3 : 1; }

    /** how many gear slots come before the inventory (hat, barding, accessory, saddle) */
    public int gearSlots() { return invStart(); }

    /** hired for mail, its bag stays on until it is dismissed (Shane, 2026-12-11): the hire needs it. Every way off goes
     *  through the slot's mayPickup and mayPlace (click, shift-click, number keys, the drop key, double-click) or clicked's
     *  issued path; what is in the bag is not held. The job is synced, so the client agrees */
    public boolean courierBag() { return drekki != null && drekki.job() == dev.frosthaven.ranchercompanion.mail.MailCourier.ROLE; }

    /** a ghost's screen is read-only (spec, Ghost drekki): no gear on or off, no stance */
    public boolean locked() { return drekki != null && drekki.ghost(); }

    /** this gear slot (its index) stays as it is for this player: gearLocked, but a borrower takes the barding off and
     *  puts it back (to repair it; Shane, 2026-12-08) */
    public boolean slotLocked(Player p, int slot) {
        if (gear && slot == 1 && !locked() && drekki != null && Access.borrower(p, drekki)) return false;
        return gearLocked(p);
    }

    /** this viewer may open the bag it wears (Access.mayBag); a client asks the server's answer from the opening */
    public boolean mayOpenBag(Player p) {
        if (p == null || drekki == null) return false;
        if (Access.owner(p, drekki.owner()) || Access.borrower(p, drekki)) return true;
        if (p.level().isClientSide && viewerGroups >= 0) return (viewerGroups & Access.Group.MANAGE.bit) != 0;
        return Access.mayBag(p, drekki);
    }

    /**
     * No gear comes off for this player: a ghost; a viewer with Owner rights but not Handle (the screen opens for Take
     * ownership); a borrower (a Lend needs no trust: they ride, feed, pet and command it, the gear stays on; review 3b,
     * finding 5)
     */
    public boolean gearLocked(Player p) {
        if (locked()) return true;
        if (drekki == null || Access.owner(p, drekki.owner())) return false;
        if (drekki.lent() && p.getUUID().equals(drekki.keeper())) return true;
        if (p.level().isClientSide && viewerGroups >= 0) return (viewerGroups & Access.Group.HANDLE.bit) == 0;  /* the server's answer (a tier too) */
        return !Access.may(p, drekki, Access.Group.HANDLE);
    }

    /** this viewer may pick the pup's diet (life/DietPick): its owner, or Breed; a client asks the server's answer from the opening */
    public boolean mayPickDiet(Player p) {
        if (p == null || drekki == null || !dev.frosthaven.ranchercompanion.life.DietPick.open(drekki)) return false;
        if (Access.owner(p, drekki.owner())) return true;
        if (p.level().isClientSide && viewerGroups >= 0) return (viewerGroups & Access.Group.BREED.bit) != 0;
        return dev.frosthaven.ranchercompanion.life.DietPick.may(p, drekki);
    }

    /** colony-issued gear (a Drekki Stable's): never picked up from the slot; a shift-click sends it back to its hut */
    public static boolean issued(ItemStack s) { return !s.isEmpty() && s.has(dev.frosthaven.ranchercompanion.item.DrekkiData.COLONY_ISSUED.get()); }

    @Override
    public void clicked(int slotId, int button, net.minecraft.world.inventory.ClickType type, Player player) {
        if (gear && (slotId == 1 || slotId == 2 && !courierBag()) && type == net.minecraft.world.inventory.ClickType.QUICK_MOVE && issued(slots.get(slotId).getItem())
            && !gearLocked(player) && player instanceof net.minecraft.server.level.ServerPlayer sp) {
            ItemStack g = slots.get(slotId).getItem().copy();
            slots.get(slotId).set(ItemStack.EMPTY);  /* off the drekki first: the hut's opt-out sees it no longer worn */
            if (!dev.frosthaven.ranchercompanion.ranch.Stables.issuedBack.test(sp.server, g)) sp.getInventory().placeItemBackInInventory(g);  /* its stable is gone: plain gear */
            return;
        }
        super.clicked(slotId, button, type, player);
    }

    /** the bag slot goes to the client with its contents as item and count only (0.13.3, item/LightSync) */
    @Override
    public void setSynchronizer(net.minecraft.world.inventory.ContainerSynchronizer s) {
        super.setSynchronizer(new dev.frosthaven.ranchercompanion.item.LightSync(s, i -> slots.get(i).container == accessory, i -> false));
    }

    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        Slot slot = slots.get(index);
        if (!slot.hasItem()) return ItemStack.EMPTY;
        ItemStack s = slot.getItem(), copy = s.copy();
        int inv = invStart();
        if (locked()) return ItemStack.EMPTY;
        if (index < inv && !slot.mayPickup(player)) return ItemStack.EMPTY;
        if (index >= inv && gearLocked(player) && !(fitsBarding(drekki, s) && !slots.get(1).hasItem() && !slotLocked(player, 1))) return ItemStack.EMPTY;  /* a borrower's barding back on */
        if (index < inv) { if (!moveItemStackTo(s, inv, slots.size(), true)) return ItemStack.EMPTY; }
        else if (DrekkiItems.hatIndex(s) > 0 && !slots.get(0).hasItem()) { if (!moveItemStackTo(s, 0, 1, false)) return ItemStack.EMPTY; }
        else if (gear && fitsBarding(drekki, s) && !slots.get(1).hasItem()) { if (!moveItemStackTo(s, 1, 2, false)) return ItemStack.EMPTY; }
        else if (gear && fitsAccessory(drekki, s) && !slots.get(2).hasItem()) { if (!moveItemStackTo(s, 2, 3, false)) return ItemStack.EMPTY; }
        else if (saddled && s.is(net.minecraft.world.item.Items.SADDLE) && !slots.get(3).hasItem()) { if (!moveItemStackTo(s, 3, 4, false)) return ItemStack.EMPTY; }
        else return ItemStack.EMPTY;
        if (s.isEmpty()) slot.setByPlayer(ItemStack.EMPTY); else slot.setChanged();
        return copy;
    }

    /** RECALL is Return home (Shane, 2026-11-28; was Recall from job): off a job if it has one, back to its hatchery;
     *  CHECK_OUT: one at its hatchery comes with its owner (the one out goes home first) */
    public static final int LEARN = 3, PASS = 4, BAG = 5, STAY = 6, FOLLOW = 7, RECALL = 8, CHECK_OUT = 9, STOP_MENTORING = 10;

    /** the stance buttons (stage 2 on; spec, Combat), the offer's yes and no, and the bag */
    @Override
    public boolean clickMenuButton(Player player, int id) {
        if (drekki == null) return false;
        if (dev.frosthaven.ranchercompanion.life.DietPick.button(player, drekki, id)) return true;  /* a pup's diet pick: the server checks who and when */
        if (id == LEARN || id == PASS) return Access.owner(player, drekki.owner()) && dev.frosthaven.ranchercompanion.trait.Traits.answer(drekki, id == LEARN);  /* the offer is its owner's */
        if (id == BAG) {
            if (!(player instanceof net.minecraft.server.level.ServerPlayer sp) || drekki.bagStorage() == null || !Access.mayBag(sp, drekki)) return false;  /* the bag's contents: owner, Manage, borrower */
            BagMenu.open(sp, drekki);
            return true;
        }
        if (id == STOP_MENTORING) {  /* its hatchery's mentor steps down (Return home's place on a mentor's screen) */
            if (player instanceof net.minecraft.server.level.ServerPlayer sp && drekki != null && drekki.drekkiId() != null) {
                var e = Ranch.roster(sp.server).get(drekki.drekkiId());
                if (e != null && Access.may(sp, e, Access.Group.MANAGE) && dev.frosthaven.ranchercompanion.ranch.Mentors.mentoring(sp.server, e)) {
                    dev.frosthaven.ranchercompanion.ranch.Mentors.clear(sp, e.home);
                    drekki.setMentoring(false);
                }
            }
            return true;
        }
        if (id == RECALL || id == CHECK_OUT) {  /* Return home (off its job first if employed), or Check out */
            /* its owner, Take out, or the player it is out with sending it back (Checkout asks) */
            if (locked() || !(player instanceof net.minecraft.server.level.ServerPlayer sp)) return false;
            if (id == RECALL) dev.frosthaven.ranchercompanion.ranch.Checkout.returnHome(sp, drekki); else dev.frosthaven.ranchercompanion.ranch.Checkout.checkOutHere(sp, drekki);
            sp.closeContainer();
            return true;
        }
        if (id == STAY || id == FOLLOW) {  /* every stage; a checked-out one, by its owner or a player granted Handle (a command) */
            if (locked() || !drekki.isOut() || !(player instanceof net.minecraft.server.level.ServerPlayer sp) || !Access.may(sp, drekki, Access.Group.HANDLE)) return false;
            if (dev.frosthaven.ranchercompanion.ranch.Jobs.employed(drekki)) { Ranch.tell(sp, "gohere.employed", drekki); return true; }  /* recalled at its hatchery */
            /* stay and follow are about the player it is out with (with them, beside them): their state, from whoever pressed it */
            var owner = sp.server.getPlayerList().getPlayer(drekki.keeper());
            if (owner != null) dev.frosthaven.ranchercompanion.ranch.Follow.setStay(owner, id == STAY);
            return true;
        }
        if (locked() || drekki.stage() < 2 || id < 0 || id >= Life.Stance.values().length || !Access.may(player, drekki, Access.Group.HANDLE)) return false;
        if (player instanceof net.minecraft.server.level.ServerPlayer sp && dev.frosthaven.ranchercompanion.ranch.Jobs.employed(drekki)) { Ranch.tell(sp, "gohere.employed", drekki); return true; }  /* Passive at work */
        drekki.setStance(Life.Stance.values()[id]);
        Ranch.touch(drekki);
        return true;
    }

    @Override
    public void removed(Player player) {
        super.removed(player);
        if (drekki != null && !drekki.level().isClientSide) Ranch.touch(drekki);
    }

    /** 12 blocks: the chat offer opens it from as far as the 10 it learns in */
    @Override
    public boolean stillValid(Player player) {
        return drekki != null && drekki.isAlive() && !drekki.isRemoved() && player.distanceToSqr(drekki) <= 144
            && (Access.may(player, drekki, Access.Group.HANDLE) || Access.may(player, drekki, Access.Group.OWNER) || Access.may(player, drekki, Access.Group.MANAGE));  /* Owner rights alone: Take ownership; Manage alone: Lend, the bag */
    }
}
