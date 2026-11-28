package dev.frosthaven.ranchercompanion.item;

import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.block.Block;

/** A mined tombstone (spec, Tombstone): its drekki's name and the date it died, on hover. */
public final class TombstoneItem extends BlockItem {
    public TombstoneItem(Block block, Properties p) { super(block, p); }

    @Override
    public void appendHoverText(ItemStack s, TooltipContext ctx, List<Component> lines, TooltipFlag flag) {
        var rec = s.get(DrekkiData.TOMB_DREKKI.get());
        lines.addAll(lines(s.get(DrekkiData.TOMB_NAME.get()), rec == null ? "" : rec.getString("TombBorn"), s.get(DrekkiData.TOMB_DATE.get()), s.get(DrekkiData.TOMB_MESSAGE.get())));
    }

    public static List<Component> lines(String name, String date) { return lines(name, "", date, null); }

    public static List<Component> lines(String name, String date, String message) { return lines(name, "", date, message); }

    /** the name and date lines (a decorative one's message instead), shared by the item and Jade's hover on a placed tombstone */
    /** born: a wild drekki's born date ("" for a death's tombstone, which shows the day it died only) */
    public static List<Component> lines(String name, String born, String date, String message) {
        List<Component> out = new java.util.ArrayList<>();
        if (name != null && !name.isEmpty()) out.add(Component.translatable("screen.rancher_companion.tombstone.title", styled(name)).withStyle(ChatFormatting.GRAY));
        if (date != null && !date.isEmpty()) out.add(Component.literal(born == null || born.isEmpty() ? date : born + " \u2013 " + date).withStyle(ChatFormatting.DARK_GRAY));
        if (message != null && !message.isEmpty())
            out.add(Component.empty().withStyle(ChatFormatting.GRAY, ChatFormatting.ITALIC).append("\u201C").append(styled(message)).append("\u201D"));
        return out;
    }

    /** a name or message with its formatting codes as style (ranch/Names) */
    public static Component styled(String raw) {
        Component c = dev.frosthaven.ranchercompanion.ranch.Names.parse(raw);
        return c == null ? Component.empty() : c;
    }
}
