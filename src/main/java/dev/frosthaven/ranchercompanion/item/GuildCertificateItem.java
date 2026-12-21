package dev.frosthaven.ranchercompanion.item;

import dev.frosthaven.ranchercompanion.adventure.Guild;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;

/**
 * The Guild Invitation Certificate (spec, "Drekki Adventure Board": the guild): a use makes its holder a member of the Drekki
 * Adventurers Guild and the certificate is spent; a member's use does nothing and keeps it. Not craftable; it can be
 * given or traded before it is used.
 */
public final class GuildCertificateItem extends Item {
    public GuildCertificateItem(Properties p) { super(p); }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (level.isClientSide || !(player instanceof ServerPlayer p)) return InteractionResultHolder.success(stack);
        if (Guild.member(p.server, p.getUUID())) {
            p.displayClientMessage(Component.translatable("message.rancher_companion.guild.already"), true);
            return InteractionResultHolder.fail(stack);
        }
        Guild.setMember(p.server, p.getUUID(), true);
        stack.consume(1, p);
        p.displayClientMessage(Component.translatable("message.rancher_companion.guild.joined"), true);
        level.playSound(null, p.blockPosition(), net.minecraft.sounds.SoundEvents.PLAYER_LEVELUP, net.minecraft.sounds.SoundSource.PLAYERS, 0.6f, 1.2f);
        return InteractionResultHolder.consume(stack);
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext ctx, List<Component> lines, TooltipFlag flag) {
        lines.add(Component.translatable(getDescriptionId() + ".desc").withStyle(ChatFormatting.GRAY));
    }
}
