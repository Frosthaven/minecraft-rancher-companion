package dev.frosthaven.ranchercompanion.ranch;

import dev.frosthaven.ranchercompanion.RancherCompanion;
import dev.frosthaven.ranchercompanion.block.HatcheryBlockEntity;
import dev.frosthaven.ranchercompanion.entity.DrekkiEntity;
import dev.frosthaven.ranchercompanion.item.DrekkiData;
import dev.frosthaven.ranchercompanion.item.DrekkiItems;
import dev.frosthaven.ranchercompanion.look.Astral;
import dev.frosthaven.ranchercompanion.look.Incubation;
import dev.frosthaven.ranchercompanion.look.Lineage;
import dev.frosthaven.ranchercompanion.ranch.Roster.Entry;
import dev.frosthaven.ranchercompanion.ranch.Roster.Where;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

/** Carriers (spec, Carriers): a checked-out drekki into a carrier and out again; the carrier's code matches only the
 *  latest carry. Split from Ranch. */
public final class Carriers {
    private Carriers() {}

    // ---- carriers ----

    static ItemStack carrierOf(Player p, Entry e) {
        for (ItemStack s : p.getInventory().items) if (holds(s, e)) return s;
        for (ItemStack s : p.getInventory().offhand) if (holds(s, e)) return s;
        return null;
    }

    /** the carrier holds this drekki now: the drekki is carried, by this carry (an older carrier's code no longer matches) */
    private static boolean holds(ItemStack c, Entry e) {
        return e != null && e.where == Where.CARRIED && e.id.equals(c.get(DrekkiData.CARRIED.get()))
            && java.util.Objects.equals(e.carry, c.get(DrekkiData.CARRY_TOKEN.get()));
    }

    static void clearCarrier(ItemStack c) {
        c.remove(DrekkiData.CARRIED.get());
        c.remove(DrekkiData.CARRIED_NAME.get());
        c.remove(DrekkiData.CARRY_TOKEN.get());
        c.remove(DrekkiData.CARRIED_OWNER.get());
        c.remove(DrekkiData.CARRIED_OWNER_NAME.get());
    }

    public static void carry(ServerPlayer p, DrekkiEntity d, ItemStack carrier) {
        Roster r = Ranch.roster(p.server);
        Entry e = r.get(d.drekkiId());
        if (e == null) return;
        if (e.where == Where.WORK && ColonyRules.colonyRole(e.role)) { Ranch.msg(p, "colony.no_carry", Ranch.label(e.save)); return; }  /* at a colony job: dismiss it first */
        r.snapshot(e, Ranch.save(d));
        r.move(e, Where.CARRIED, null);
        e.carry = UUID.randomUUID();
        carrier.set(DrekkiData.CARRIED.get(), e.id);
        carrier.set(DrekkiData.CARRY_TOKEN.get(), e.carry);
        carrier.set(DrekkiData.CARRIED_OWNER.get(), e.keeper());  /* who may let it out: the player it is out with */
        carrier.set(DrekkiData.CARRIED_OWNER_NAME.get(), p.getGameProfile().getName());
        carrier.set(DrekkiData.CARRIED_NAME.get(), Ranch.label(e.save).getString());
        Ranch.poof((ServerLevel) d.level(), d.getX(), d.getY(), d.getZ());
        p.level().playSound(null, p.blockPosition(), SoundEvents.BUNDLE_INSERT, SoundSource.PLAYERS, 1f, 0.8f);
        d.discard();
    }

    public static void letOut(ServerPlayer p, ItemStack carrier, BlockPos at) {
        Roster r = Ranch.roster(p.server);
        Entry e = r.get(carrier.get(DrekkiData.CARRIED.get()));
        if (!holds(carrier, e)) { clearCarrier(carrier); Ranch.msg(p, "carrier.empty_now"); return; }
        if (!p.getUUID().equals(e.keeper())) {  /* only the player it is out with lets it out (its owner, or a holder with Take out) */
            Ranch.msg(p, "not_yours", GrantEdits.name(p.server, e.owner));
            return;
        }
        DrekkiEntity d = Ranch.spawn(p.serverLevel(), e, at, null);
        if (d == null) return;
        if (!p.level().noCollision(d)) d.teleportNear(p.blockPosition());
        r.move(e, Where.OUT, null);
        clearCarrier(carrier);
        Ranch.add(p.serverLevel(), d);
        p.level().playSound(null, at, SoundEvents.BUNDLE_DROP_CONTENTS, SoundSource.PLAYERS, 1f, 1f);
    }

}
