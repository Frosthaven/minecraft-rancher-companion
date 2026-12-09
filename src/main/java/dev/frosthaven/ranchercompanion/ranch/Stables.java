package dev.frosthaven.ranchercompanion.ranch;

import dev.frosthaven.ranchercompanion.entity.DrekkiEntity;
import java.util.function.BiPredicate;
import java.util.function.Predicate;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.Level;

/**
 * The Drekki Stable's hooks into the plain ranch (spec, Part 2: the Drekki Stable), set by the MineColonies compat
 * (compat/minecolonies/stable) as ColonyRules' hooks are, so nothing here names a MineColonies type. Without
 * MineColonies every hook answers "no stable here" and the ranch is as before.
 *
 * <p>A stable's hatchery is shared: every colony member may check in their own drekki there (Manage by rank), each sees
 * their own drekki on its screen, a drekki hatched there is the hatcher's, and its troughs feed every drekki checked in
 * there, whatever its owner.
 */
public final class Stables {
    private Stables() {}

    /** this hatchery is a Drekki Stable's (shared by its colony) */
    public static Predicate<GlobalPos> shared = at -> {
        var s = net.neoforged.neoforge.server.ServerLifecycleHooks.getCurrentServer();
        Hatcheries.Site site = s == null || at == null ? null : Hatcheries.get(s).get(at);
        return site != null && site.modeFixed && site.mode != AccessModes.MANUAL;  /* only a stable's hatchery is fixed */
    };

    /** this stable's rancher is at work: it mentors the stable's hatchery (no drekki is locked as mentor) */
    public static BiPredicate<MinecraftServer, GlobalPos> rancherMentors = (s, at) -> false;

    /** this stable's rancher colonist's name, the mentor panel's (0.11.2), or null when no rancher is at work */
    public static java.util.function.BiFunction<MinecraftServer, GlobalPos, net.minecraft.network.chat.Component> rancherName = (s, at) -> null;

    /** a spot a drekki of this stable (its hatchery first) may wander to: inside its colony's border. Asked once per
     *  chunk and only for loaded spots (the colony's claim lookup loads chunks; claims are whole chunks) */
    public static BiPredicate<GlobalPos, GlobalPos> mayRoam = (hatchery, spot) -> true;

    /** the building's own area a stable's pen keeps to (bedding and wandering; x and z only), or null for none (a plain
     *  hatchery). A stable's open yard would otherwise take bedding far outside it (Phase 3 review, finding 4) */
    public static java.util.function.Function<GlobalPos, net.minecraft.world.level.levelgen.structure.BoundingBox> penBox = at -> null;

    /** the stable's drekki stays home now (its colony is raided): no strolls, no fights, back to the hatchery */
    public static Predicate<DrekkiEntity> holdHome = d -> false;
    /** this spot is a Drekki Stable's hatchery spot (an unowned hatchery there waits for its stable, nobody claims it) */
    public static java.util.function.BiPredicate<Level, BlockPos> inStable = (l, p) -> false;
    /** colony-issued gear taken off a drekki's screen goes back to its hut (true: it went; IssuedGear) */
    public static BiPredicate<MinecraftServer, net.minecraft.world.item.ItemStack> issuedBack = (s, g) -> false;

    /** a tier of this hatchery changed (AccessModes.setTier): a stable resends its tab's grid */
    public static java.util.function.BiConsumer<MinecraftServer, GlobalPos> tiersChanged = (s, at) -> {};

    public static boolean shared(Level level, BlockPos pos) { return shared.test(GlobalPos.of(level.dimension(), pos.immutable())); }
}
