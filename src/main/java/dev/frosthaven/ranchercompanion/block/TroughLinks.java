package dev.frosthaven.ranchercompanion.block;

import dev.frosthaven.ranchercompanion.entity.DrekkiEntity;
import dev.frosthaven.ranchercompanion.item.DrekkiData;
import dev.frosthaven.ranchercompanion.ranch.Access;
import dev.frosthaven.ranchercompanion.ranch.Hatcheries;
import dev.frosthaven.ranchercompanion.ranch.Ranch;
import dev.frosthaven.ranchercompanion.ranch.Roster;
import dev.frosthaven.ranchercompanion.ranch.Sites;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

/**
 * Trough links (spec, Permissions, trough links and the Drekki Stable: Part 1b). Each trough links to one hatchery of its
 * owner: the one a tuned trough item names (right-click a hatchery with troughs in hand, as Create's stock links), else
 * the owner's nearest hatchery in the same dimension when it is placed. A linked trough feeds that hatchery's drekki and
 * follows its grants (Care opens and fills it); a checked-out drekki eats at any trough of its owner. A trough with no
 * hatchery of its owner stays unlinked, feeds its owner's drekki as before, and links when a hatchery exists (its load
 * and every 5 seconds); a link to a hatchery that is gone is dropped the same way. Existing troughs link on their first load.
 */
public final class TroughLinks {
    private TroughLinks() {}

    /** an unlinked trough looks for a hatchery this often (ticks) */
    static final int RETRY = 100;

    /** a hatchery of this owner the server knows (Hatcheries), at this spot */
    public static boolean valid(MinecraftServer s, UUID owner, GlobalPos at) {
        if (at == null || owner == null) return false;
        Hatcheries.Site site = Hatcheries.get(s).get(at);
        return site != null && owner.equals(site.owner);
    }

    /** a loaded spot that holds no hatchery any more (moved with Carry On, which leaves the saved record; Part 1 review):
     *  its record goes, and links to it are redone */
    static boolean gone(MinecraftServer s, GlobalPos at) {
        ServerLevel l = s.getLevel(at.dimension());
        if (l == null || !l.isLoaded(at.pos()) || l.getBlockState(at.pos()).getBlock() instanceof HatcheryBlock) return false;
        Hatcheries.get(s).remove(at);
        return true;
    }

    /** the owner's nearest hatchery in this level, or null */
    public static GlobalPos nearest(ServerLevel level, UUID owner, BlockPos pos) {
        GlobalPos best = null;
        double bd = Double.MAX_VALUE;
        for (Hatcheries.Site site : Hatcheries.get(level.getServer()).all()) {
            if (!owner.equals(site.owner) || !site.pos.dimension().equals(level.dimension())) continue;
            double d = site.pos.pos().distSqr(pos);
            if (d < bd) { bd = d; best = site.pos; }
        }
        return best;
    }

    /** an owned trough without a live link (none yet, or its hatchery gone) takes its owner's nearest hatchery */
    public static void refresh(TroughBlockEntity be) {
        if (!(be.getLevel() instanceof ServerLevel level) || be.owner() == null) return;
        if (valid(level.getServer(), be.owner(), be.link()) && !gone(level.getServer(), be.link())) return;
        GlobalPos to = nearest(level, be.owner(), be.getBlockPos());
        if (!java.util.Objects.equals(to, be.link())) be.setLink(to);
    }

    /** a trough just placed by a player: the item's tuned hatchery when it is one of theirs, else their nearest; a chat
     *  line says which */
    static void placed(ServerPlayer p, TroughBlockEntity be, ItemStack stack) {
        DrekkiData.TroughTune tune = stack.get(DrekkiData.TROUGH_TUNE.get());
        /* a tune to a hatchery in another dimension does not hold: the trough's own nearest instead (Part 1 review) */
        boolean tuned = tune != null && tune.at().dimension().equals(p.level().dimension()) && valid(p.server, be.owner(), tune.at());
        GlobalPos to = tuned ? tune.at() : nearest(p.serverLevel(), be.owner(), be.getBlockPos());
        be.setLink(to);
        if (to != null) p.sendSystemMessage(Component.translatable("message.rancher_companion.trough.linked", Sites.hatcheryName(p.server, to)));
    }

    /** the tuning gesture: troughs in hand right-clicked on a hatchery of the player's (owner only: a trough links to
     *  a hatchery of its owner, who is the player placing it) */
    public static void tune(ServerPlayer p, HatcheryBlockEntity h, ItemStack stack) {
        if (h.owner() == null) h.claim(p.getUUID());  /* an unclaimed hatchery: the first user claims it, as any use does */
        if (!Access.owner(p, h.owner())) { Ranch.say(p, "trough.tune_not_yours"); return; }
        GlobalPos at = Roster.at(p.level(), h.getBlockPos());
        Component name = Sites.hatcheryName(p.server, at);
        stack.set(DrekkiData.TROUGH_TUNE.get(), new DrekkiData.TroughTune(at, name.getString()));
        stack.set(DataComponents.ENCHANTMENT_GLINT_OVERRIDE, true);
        p.level().playSound(null, h.getBlockPos(), SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.BLOCKS, 0.8f, 1.4f);
        Ranch.say(p, "trough.tuned", name);
    }

    /** a stack with its tuning cleared (crafting the trough alone) */
    public static ItemStack untuned(ItemStack stack) {
        ItemStack out = stack.copyWithCount(1);
        out.remove(DrekkiData.TROUGH_TUNE.get());
        out.remove(DataComponents.ENCHANTMENT_GLINT_OVERRIDE);
        return out;
    }

    /** the trough window's line: "Linked to <name>" or "Not linked" */
    static Component label(MinecraftServer s, GlobalPos link) {
        return link == null ? Component.translatable("screen.rancher_companion.trough.unlinked")
            : Component.translatable("screen.rancher_companion.trough.linked", Sites.hatcheryName(s, link));
    }

    /** Care at the trough's hatchery (No hatchery while unlinked): open it and add food. Its owner always may */
    public static boolean mayCare(Player p, TroughBlockEntity be) { return mayCare(p, be, true); }

    /** the same, with the action bar's "Ask <owner> for Care here" only when told */
    public static boolean mayCare(Player p, TroughBlockEntity be, boolean say) {
        if (Access.may(p, be.owner(), be.link(), Access.Group.CARE)) return true;
        if (say && p instanceof ServerPlayer sp) Ranch.denied(sp, be.owner(), Access.Group.CARE);
        return false;
    }

    /** taking food out of a trough: its owner only (Care opens it and adds food; Part 1 review). An unowned trough
     *  from before 0.4.0 is anyone's, as before */
    public static boolean mayTake(Player p, TroughBlockEntity be) { return be.owner() == null || Access.owner(p, be.owner()); }

    /** this drekki may eat here (the owner's check is the caller's): checked out, any; at a hatchery, a trough linked
     *  to it or unlinked */
    public static boolean feeds(TroughBlockEntity be, DrekkiEntity d) {
        if (d.isOut()) return true;
        return be.link() == null || d.home() != null && be.link().equals(GlobalPos.of(d.level().dimension(), d.home()));
    }

    /** an employed drekki's meal at its base hatchery: a trough linked there or unlinked */
    public static boolean feedsBase(TroughBlockEntity be, GlobalPos base) { return be.link() == null || be.link().equals(base); }
}
