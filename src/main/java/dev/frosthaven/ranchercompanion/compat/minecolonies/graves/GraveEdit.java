package dev.frosthaven.ranchercompanion.compat.minecolonies.graves;

import dev.frosthaven.ranchercompanion.net.GraveText;
import java.util.List;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * The named grave's text window, server side (0.13.3): a click by a player who may change the text sends them the
 * window; their Enter or Done comes back as {@link GraveText}, checked again (reach, the same right) and cleaned
 * (NamedGraveBlockEntity.clean). A game without the payload (before 0.13.3) gets no window.
 */
public final class GraveEdit {
    private GraveEdit() {}

    /** the click: true when the window went to the player */
    public static boolean open(ServerPlayer p, NamedGraveBlockEntity be) {
        if (!be.mayEdit(p) || !p.connection.hasChannel(GraveText.TYPE)) return false;
        PacketDistributor.sendToPlayer(p, new GraveText(be.getBlockPos(), be.lines()));
        return true;
    }

    /** the window's text: within reach, from a player who may change it; false when refused */
    public static boolean receive(ServerPlayer p, GraveText m) {
        if (!p.blockPosition().closerThan(m.pos(), 8) || !p.level().isLoaded(m.pos())) return false;
        if (!(p.level().getBlockEntity(m.pos()) instanceof NamedGraveBlockEntity be) || !be.mayEdit(p)) return false;
        List<String> clean = NamedGraveBlockEntity.clean(m.lines());
        if (!clean.equals(be.lines())) be.setLines(clean);
        return true;
    }
}
