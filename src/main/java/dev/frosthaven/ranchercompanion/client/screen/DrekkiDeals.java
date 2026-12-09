package dev.frosthaven.ranchercompanion.client.screen;

import dev.frosthaven.ranchercompanion.entity.DrekkiEntity;
import dev.frosthaven.ranchercompanion.net.LendAct;
import dev.frosthaven.ranchercompanion.ranch.Access;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * The drekki screen's deals (spec, Owner decides how far access goes): who it is out with when that is not its owner
 * ("Lent to Sam" for the owner, "Lent by Alex" for the borrower, "With Sam" for a Take out), a label under the mood line;
 * one button left of Return home: Lend (its owner or a player with Manage, the drekki at home or out with them; the
 * player's name through the name popup, with the names of the players online as suggestions) or Take ownership (a player with Owner rights). The server decides each (ranch/Lends, ranch/Keep).
 */
final class DrekkiDeals {
    /** the button's place in the info well's foot (DrekkiScreen.moveX(-2)) and its size */
    static final int X = 149, Y = 106, S = 14;
    private static final ResourceLocation SPR = ResourceLocation.fromNamespaceAndPath(dev.frosthaven.ranchercompanion.RancherCompanion.ID, "textures/gui/drekki_sprites.png");

    private final DrekkiScreen screen;
    NameDialog lending;

    DrekkiDeals(DrekkiScreen screen) { this.screen = screen; }

    private static net.minecraft.world.entity.player.Player me() { return Minecraft.getInstance().player; }
    private static boolean owns(DrekkiEntity d) { return Access.owner(me(), d.owner()); }
    private static boolean held(DrekkiEntity d) { return d.keeper() != null && !d.keeper().equals(d.owner()); }

    /** Lend shows to its owner on one at home or out with them, and to a player with Manage on one at home or out with
     *  them by Take out; not a ghost, not at work (the server asks again, Lends) */
    static boolean lendShown(DrekkiEntity d) {
        if (d.ghost() || d.job() != 0) return false;
        if (owns(d)) return !held(d);
        if (!groups(d, Access.Group.MANAGE)) return false;
        return held(d) ? me().getUUID().equals(d.keeper()) && !d.lent() : !d.isOut();
    }

    /** the viewer's group on this drekki: the server's answer when the screen opened (a tier too), else the held grants */
    private static boolean groups(DrekkiEntity d, Access.Group grp) {
        int g = me().containerMenu instanceof dev.frosthaven.ranchercompanion.entity.DrekkiMenu m && m.drekki == d ? m.viewerGroups : -1;
        return g >= 0 ? (g & grp.bit) != 0 : Access.may(me(), d, grp);
    }
    /** Take ownership shows to a player with Owner rights (the server's answer when the screen opened) */
    static boolean takeShown(DrekkiEntity d) {
        if (owns(d) || d.ghost()) return false;
        return groups(d, Access.Group.OWNER);
    }

    /** the label under the name, or null */
    static Component label(DrekkiEntity d) {
        if (!held(d)) return null;
        boolean mine = owns(d), borrower = me().getUUID().equals(d.keeper());
        if (d.lent()) return mine || !borrower ? Component.translatable("screen.rancher_companion.drekki.lent_to", d.dealName("kn"))
            : Component.translatable("screen.rancher_companion.drekki.lent_by", d.dealName("on"));
        return Component.translatable("screen.rancher_companion.drekki.with", borrower ? me().getGameProfile().getName() : d.dealName("kn"));
    }

    /** draws the button (screen-relative), returns the hover tip or null */
    List<Component> draw(GuiGraphics g, Font font, DrekkiEntity d, int rx, int ry) {
        List<Component> tip = null;
        boolean lend = lendShown(d), take = !lend && takeShown(d);
        if (!lend && !take) return null;
        boolean over = Art.in(rx, ry, X, Y, S, S);
        g.blit(SPR, X, Y, (over ? 2 : 0) * S, 40, S, S);
        if (lend) Art.people(g, X + 3, Y + 4, over ? Art.GLOW : Art.THREAD);
        else Art.key(g, X + 3, Y + 5, over ? Art.GLOW : Art.THREAD);
        if (over) {
            String k = lend ? "lend" : "take";
            tip = List.of(Component.translatable("screen.rancher_companion.drekki." + k).withStyle(ChatFormatting.WHITE),
                Component.translatable("screen.rancher_companion.drekki." + k + ".desc").withStyle(ChatFormatting.GRAY));
        }
        return tip;
    }

    /** a click on the button (screen-relative): Lend opens the name popup, Take ownership asks the server */
    boolean click(DrekkiEntity d, double rx, double ry) {
        if (d == null || !Art.in(rx, ry, X, Y, S, S)) return false;  /* the client knows its entity UUID, not its roster id */
        if (lendShown(d)) {
            int x = screen.getGuiLeft() + (220 - NameDialog.W) / 2, y = screen.getGuiTop() + 40;
            lending = NameDialog.plain(x, y, Component.translatable("screen.rancher_companion.drekki.lend_title"), NameDialog::online, name -> {
                lending = null;
                if (name != null && !name.isBlank()) PacketDistributor.sendToServer(new LendAct(d.getUUID(), LendAct.LEND, name.trim()));
            });
            return true;
        }
        if (takeShown(d)) { PacketDistributor.sendToServer(new LendAct(d.getUUID(), LendAct.TAKE, "")); return true; }
        return false;
    }

    /** the self test: a name typed into the open popup (kept or not) */
    void lendTo(String name, boolean keep) { if (lending != null) { lending.set(name); if (keep) lending.keep(); } }

    /** a guest's try at the bag: "Opening its bag needs Manage from <owner>" on the action bar (the owner's name from the player list) */
    static void bagRefused(DrekkiEntity d) {
        var minecraft = Minecraft.getInstance();
        var c = minecraft == null ? null : minecraft.getConnection();
        var info = c == null || d.owner() == null ? null : c.getPlayerInfo(d.owner());
        if (minecraft != null && minecraft.player != null) minecraft.player.displayClientMessage(
            Component.translatable("screen.rancher_companion.bag_owner_only", info == null ? "?" : info.getProfile().getName()), true);
    }

}
