package dev.frosthaven.ranchercompanion.client.screen;

import dev.frosthaven.ranchercompanion.ranch.Access;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;

/**
 * What the viewer of a hatchery screen may do (spec, Permissions: Part 1), asked of the held grants the server sent
 * (Access on the client): the owner may do all; a granted player sees the owner's drekki and gets the grayed controls'
 * reasons ("Ask <owner> for <group>", "Only <owner> can do this"). The server decides each action. Also the header's
 * permissions button, which only the owner sees.
 */
final class ScreenAccess {
    private final HatcheryScreen s;

    ScreenAccess(HatcheryScreen s) { this.s = s; }

    /** the hatchery's owner, from its synced block entity; null for an unclaimed one */
    java.util.UUID owner() {
        var level = Minecraft.getInstance().level;
        return level != null && level.getBlockEntity(s.view.pos()) instanceof dev.frosthaven.ranchercompanion.block.HatcheryBlockEntity be ? be.owner() : null;
    }

    boolean isOwner() { java.util.UUID o = owner(); return o == null || Minecraft.getInstance().player == null || o.equals(Minecraft.getInstance().player.getUUID()); }

    /** this hatchery as a place */
    net.minecraft.core.GlobalPos here() { return net.minecraft.core.GlobalPos.of(Minecraft.getInstance().level.dimension(), s.view.pos()); }

    /** the place the screen shows: this hatchery, another, or No hatchery (null) */
    net.minecraft.core.GlobalPos shownPlace() { return s.sites == null || s.sites.shownPlace() == null ? here() : s.sites.shownPlace().at(); }

    /** the owner's name as the viewer's grants carry it */
    String ownerName() {
        java.util.UUID o = owner();
        for (var g : Access.held) if (g.who.equals(o)) return g.name;
        return "?";
    }

    /** why the viewer may not do this group at the shown place ("Ask <owner> for <group>"), or null */
    Component need(Access.Group g) {
        /* a Drekki Stable lists the viewer's own drekki: Care and Handle on them are theirs; Manage and Breed at the
           stable go by the colony's rank (the server's groups) */
        if (stable() && (g == Access.Group.CARE || g == Access.Group.HANDLE)) return null;
        if (isOwner() || followHere() && (s.modesHere().groups() & g.bit) != 0
            || !followHere() && Access.may(Minecraft.getInstance().player, owner(), shownPlace(), g)) return null;
        Component group = Component.translatable("screen.rancher_companion.access." + g.name().toLowerCase(java.util.Locale.ROOT));
        if (followHere()) return Component.translatable("screen.rancher_companion.need_mode." + s.modesHere().mode(), group);  /* the colony's rank or the claim's team decides */
        return Component.translatable("screen.rancher_companion.need", ownerName(), group);
    }

    /** check out, call back, release, on a row: the viewer's own drekki or the hatchery owner's view need nothing; else
     *  the group (Take out, Owner rights) at the shown place. Another owner's row asks the server */
    Component need(Access.Group g, dev.frosthaven.ranchercompanion.net.HatcheryView.Row r) {
        if (r != null && r.mine() || isOwner() || r != null && !r.note().getString().isEmpty() && stable()) return null;
        return need(g);
    }

    /** a Drekki Stable's hatchery (its mode fixed to the colony): the screen lists the viewer's own drekki */
    boolean stable() { var m = s.modesHere(); return m != null && m.fixed(); }

    /** a member of this hatchery who is not its owner: drekki of their own here (the window shows their own list) */
    boolean member() { var m = s.modesHere(); return m != null && m.member(); }

    /** the permissions button shows: the owner's screen, or a member's (their own list), against a server that takes
     *  the window's edits */
    boolean permsShown() {
        var c = Minecraft.getInstance().getConnection();
        return s.sites != null && (isOwner() || member()) && owner() != null && c != null && c.hasChannel(dev.frosthaven.ranchercompanion.net.GrantEdit.TYPE);
    }

    /** the viewer's groups at this hatchery (all for its owner): the nest and tonic slots ask the menu */
    int groupsHere() {
        if (isOwner()) return Access.Group.ALL_BITS;
        var m = s.modesHere();
        return m != null && m.mode() != dev.frosthaven.ranchercompanion.ranch.AccessModes.MANUAL ? m.groups() : Access.groups(Minecraft.getInstance().player, owner(), here());
    }

    /** the screen shows this hatchery and the server says it follows a colony or a claim: the server's groups answer
     *  (the held grants cannot) */
    boolean followHere() {
        var m = s.modesHere();
        return m != null && m.mode() != dev.frosthaven.ranchercompanion.ranch.AccessModes.MANUAL && here().equals(shownPlace());
    }

    private int bx() { return s.getGuiLeft() + SitePicker.X + s.picker.w() + 2; }
    private int by() { return s.getGuiTop() + SitePicker.Y; }

    /** the header's permissions button, beside the picker: the owner's only */
    void button(GuiGraphics g, int mx, int my) {
        if (!permsShown()) return;
        int bx = bx(), by = by(), w = PermissionsWindow.BUTTON, th = HatcheryScreen.TAB_H;
        boolean hover = !s.picker.open && Art.in(mx, my, bx, by, w, th);
        int v = s.permissions != null ? th : hover ? th * 2 : 0;
        g.blit(HatcheryScreen.TABS, bx, by, 0, v, w - 3, th);
        g.blit(HatcheryScreen.TABS, bx + w - 3, by, 37, v, 3, th);
        Art.people(g, bx + (w - 9) / 2, by + 3, hover || s.permissions != null ? Art.THREAD : Art.DIM);
        if (hover) s.tip = List.of(Component.translatable("screen.rancher_companion.perms.button"));
    }

    boolean buttonClicked(double mx, double my) { return permsShown() && !s.picker.open && Art.in(mx, my, bx(), by(), PermissionsWindow.BUTTON, HatcheryScreen.TAB_H); }
}
