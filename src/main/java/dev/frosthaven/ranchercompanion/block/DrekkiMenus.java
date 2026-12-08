package dev.frosthaven.ranchercompanion.block;

import dev.frosthaven.ranchercompanion.RancherCompanion;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.inventory.MenuType;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.extensions.IMenuTypeExtension;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

/** The mod's container screens: the trough, the drekki, its bag, the tombstone and the hatchery. */
public final class DrekkiMenus {
    private DrekkiMenus() {}

    public static final DeferredRegister<MenuType<?>> MENUS = DeferredRegister.create(Registries.MENU, RancherCompanion.ID);

    public static final DeferredHolder<MenuType<?>, MenuType<TroughMenu>> TROUGH = MENUS.register("trough",
        () -> IMenuTypeExtension.create((id, inv, buf) -> {
            net.minecraft.core.BlockPos pos = buf.readBlockPos();
            int sent = buf.isReadable() ? buf.readVarInt() : -1;
            /* the hatchery it links to (trough links); a server before them sends none */
            return new TroughMenu(id, inv, pos, sent, buf.isReadable() ? net.minecraft.network.chat.ComponentSerialization.TRUSTED_STREAM_CODEC.decode(buf) : null);
        }));

    public static final DeferredHolder<MenuType<?>, MenuType<dev.frosthaven.ranchercompanion.entity.DrekkiMenu>> DREKKI = MENUS.register("drekki",
        () -> IMenuTypeExtension.create((id, inv, buf) -> {
            var m = new dev.frosthaven.ranchercompanion.entity.DrekkiMenu(id, inv,
                inv.player.level().getEntity(buf.readVarInt()) instanceof dev.frosthaven.ranchercompanion.entity.DrekkiEntity d ? d : null,
                buf.isReadable() && buf.readBoolean());
            m.viewerGroups = buf.isReadable() ? buf.readVarInt() : -1;  /* the viewer's groups on it (a server before: -1, unknown) */
            return m;
        }));

    /** the bag a drekki wears (spec, Accessory: bags) */
    public static final DeferredHolder<MenuType<?>, MenuType<dev.frosthaven.ranchercompanion.entity.BagMenu>> BAG = MENUS.register("drekki_bag",
        () -> IMenuTypeExtension.create(dev.frosthaven.ranchercompanion.entity.BagMenu::client));

    /** a drekki's tombstone (spec, Tombstone) */
    public static final DeferredHolder<MenuType<?>, MenuType<TombstoneMenu>> TOMBSTONE = MENUS.register("tombstone",
        () -> IMenuTypeExtension.create((id, inv, buf) -> new TombstoneMenu(id, inv, buf.readBlockPos(), buf.readBoolean(), buf.isReadable() ? buf.readLong() : 0,
            buf.isReadable() ? buf.readVarInt() - 1 : -1, buf.isReadable() ? buf.readVarInt() - 1 : -1, buf.isReadable() && buf.readBoolean())));

    /** the hatchery (spec, Checkout: Roster; Breeding): the player's inventory and the tonic slot; the rest comes as HatcheryView */
    public static final DeferredHolder<MenuType<?>, MenuType<HatcheryMenu>> HATCHERY = MENUS.register("hatchery",
        () -> IMenuTypeExtension.create(HatcheryMenu::client));

    /** the mailbox's mail window (spec, Mail): the compose slots and the inventory; the letters come as MailSync */
    public static final DeferredHolder<MenuType<?>, MenuType<MailMenu>> MAIL = MENUS.register("mail", () -> IMenuTypeExtension.create(MailMenu::client));

    public static void register(IEventBus modBus) { MENUS.register(modBus); }
}
