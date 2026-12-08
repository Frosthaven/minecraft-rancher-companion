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

/** The hatchery's nest (spec, Hatchery: Hatching): putting an egg in, taking it back, hatching it. Split from Ranch. */
public final class Nest {
    private Nest() {}

    public static void putEgg(ServerPlayer p, BlockPos pos, ItemStack stack) {
        HatcheryBlockEntity be = Ranch.hatchery(p, pos);
        if (be == null || !Ranch.allowed(p, be, Access.Group.MANAGE)) return;
        if (be.hasEgg()) { Ranch.msg(p, "hatchery.has_egg"); return; }
        if (be.breeding()) { Ranch.msg(p, "hatchery.breeding"); return; }  /* the nest is kept for the breeding egg */
        if (Ranch.shared(be)) be.putEgg(stack, p.getUUID()); else be.putEgg(stack);  /* at a stable the egg is the putter's */
        stack.consume(1, p);
        p.level().playSound(null, pos, SoundEvents.CHICKEN_EGG, SoundSource.BLOCKS, 0.7f, 0.8f);
        Ranch.msg(p, "hatchery.egg_in");
    }

    /** an egg not Ready yet back into its owner's hand, its incubation and parents kept (a Ready egg hatches instead) */
    public static void takeEgg(ServerPlayer p, BlockPos pos) {
        HatcheryBlockEntity be = Ranch.hatchery(p, pos);
        if (be == null || !be.hasEgg() || Incubation.ready(be.incubation()) || !Ranch.eggAllowed(p, be)) return;
        p.getInventory().placeItemBackInInventory(be.takeEgg());
        p.level().playSound(null, pos, SoundEvents.CHICKEN_EGG, SoundSource.BLOCKS, 0.7f, 1.1f);
        Ranch.msg(p, "hatchery.egg_out");
    }

    /** the hatch checks that fail now, as message keys (spec, Hatchery: Hatching) */
    public static List<String> hatchProblems(ServerLevel level, BlockPos pos) {
        List<String> out = new ArrayList<>();
        Ground g = new Ground(level);
        if (!g.ceiling(pos)) out.add("ceiling");
        if (!g.lit(pos)) out.add("light");
        if (Ranch.roster(level.getServer()).at(Roster.at(level, pos)).size() >= HatcheryBlockEntity.CAP) out.add("full");
        else if (g.place(pos, 1) == null) out.add("room");
        return out;
    }

    public static void hatch(ServerPlayer p, BlockPos pos) {
        HatcheryBlockEntity be = Ranch.hatchery(p, pos);
        if (be == null || !be.hasEgg() || !Incubation.ready(be.incubation()) || !Ranch.eggAllowed(p, be)) return;
        ServerLevel level = p.serverLevel();
        UUID owner = be.eggOwner();  /* the egg's owner: the hatchery's, or at a stable the one who put it in or whose pair laid it */
        List<String> bad = hatchProblems(level, pos);
        if (!bad.isEmpty()) {
            Component why = Component.translatable("message.rancher_companion.hatch." + bad.get(0));
            p.displayClientMessage(Component.translatable("message.rancher_companion.hatch.failed", why), true);
            return;
        }
        BlockPos at = new Ground(level).place(pos, 1);
        if (be.egg().has(DrekkiData.CARRIED.get())) {  /* a Phoenix egg from before 0.7: its drekki came back at the update */
            be.takeEgg();
            Ranch.msg(p, "hatch.phoenix_gone");
            Ranch.refresh(p, pos);
            return;
        }
        CompoundTag bred = be.egg().get(DrekkiData.BRED.get());
        be.takeEgg();
        /* a trader egg: a random bloodline at its muted tier, random horns, dormant eyes (spec, Egg) */
        DrekkiEntity d = RancherCompanion.DREKKI.get().create(level);
        if (d == null) return;
        if (bred != null) Pairing.hatchBred(d, bred, level.random);  /* a bred egg: its parents' child (spec, Breeding) */
        else {
            int fam = level.random.nextInt(Lineage.FAMILIES);
            d.setLook(1, fam * Lineage.TIERS, 0, Astral.DORMANT, level.random.nextInt(5));
            d.life.rareBlood = d.lineage().rare();  /* a parentless egg carries only as a rare line */
            d.life.ranks = dev.frosthaven.ranchercompanion.life.Ranks.fresh(dev.frosthaven.ranchercompanion.life.Ranks.coat(d.line(), d.life.rareBlood), Pairing.rng(level.random));  /* no known parents */
        }
        d.setBirth(dev.frosthaven.ranchercompanion.life.Places.CATEGORIES.indexOf(dev.frosthaven.ranchercompanion.life.Places.category(level, pos)));  /* where the egg hatched: its foot tint for life */
        d.applyStageHealth(true);
        d.ranksChanged();  /* its speed from its new ranks */
        UUID id = UUID.randomUUID();
        d.bind(owner, id, pos);
        d.moveTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5, level.random.nextFloat() * 360, 0);
        Ranch.roster(p.server).add(id, owner, Ranch.save(d), Where.HOME, Roster.at(level, pos));
        Ranch.add(level, d);
        Ranch.poof(level, pos.getX() + 0.5, pos.getY() + 0.8, pos.getZ() + 0.5);
        level.playSound(null, pos, net.minecraft.sounds.SoundEvents.TURTLE_EGG_HATCH, SoundSource.BLOCKS, 1f, 1.1f);
        Ranch.msg(p, "hatch.done");
        Ranch.refresh(p, pos);
    }

}
