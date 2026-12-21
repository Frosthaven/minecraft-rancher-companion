package dev.frosthaven.ranchercompanion.compat.minecolonies.stable;

import com.minecolonies.api.colony.buildings.modules.settings.ISettingKey;
import com.minecolonies.core.colony.buildings.modules.settings.SettingKey;
import com.minecolonies.core.colony.buildings.modules.settings.StringSetting;
import dev.frosthaven.ranchercompanion.RancherCompanion;
import dev.frosthaven.ranchercompanion.block.DrekkiBlocks;
import dev.frosthaven.ranchercompanion.block.HatcheryBlock;
import dev.frosthaven.ranchercompanion.block.TroughBlock;
import dev.frosthaven.ranchercompanion.look.LeatherDye;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.Property;

/**
 * The stable's color (spec, Additions: Color): a setting on the hut's Settings tab, undyed or one of the 16 dyes. It
 * recolors the building's tufted leather (blocks and slabs), its hatchery, its troughs, its mailbox and its Drekki
 * Adventure Board (their trim), inside the building's bounds, after every build or upgrade and when the setting changes. Index 0 is undyed, then the dyes in the game's
 * order (the same index as the hatchery's and trough's COLOR and DrekkiBlocks.TUFTED).
 */
public final class StableColor {
    private StableColor() {}

    public static final ISettingKey<StringSetting> SETTING = new SettingKey<>(StringSetting.class, ResourceLocation.fromNamespaceAndPath(RancherCompanion.ID, "color"));

    /** each value is its own translation key (MineColonies shows the value through the lang) */
    static StringSetting setting() {
        List<String> values = new ArrayList<>();
        values.add("com.rancher_companion.stable.color.undyed");
        for (String n : LeatherDye.NAMES) values.add("com.rancher_companion.stable.color." + n);
        return new StringSetting(values, 0);
    }

    /** the color chosen now (0 undyed, 1..16 the dyes) */
    static int chosen(StableBuilding b) {
        try { return Math.max(0, b.getSetting(SETTING).getCurrentIndex()); }
        catch (RuntimeException ex) { return 0; }
    }

    /** the leather family index of a tufted block (TUFTED or TUFTED_SLAB), or -1 */
    static int tufted(Block block) {
        for (int i = 0; i < DrekkiBlocks.TUFTED.size(); i++) if (DrekkiBlocks.TUFTED.get(i).get() == block) return i;
        for (int i = 0; i < DrekkiBlocks.TUFTED_SLAB.size(); i++) if (DrekkiBlocks.TUFTED_SLAB.get(i).get() == block) return i;
        return -1;
    }

    static boolean slab(Block block) { return DrekkiBlocks.TUFTED_SLAB.stream().anyMatch(s -> s.get() == block); }

    /** this state in color c: a tufted block swapped for its color's (properties kept), a hatchery, trough, mailbox or
     *  board's COLOR (one property, TroughBlock.COLOR, on all four) */
    static BlockState recolored(BlockState s, int c) {
        Block b = s.getBlock();
        if (b instanceof HatcheryBlock || b instanceof TroughBlock || b instanceof dev.frosthaven.ranchercompanion.block.MailboxBlock || b instanceof dev.frosthaven.ranchercompanion.block.AdventureBoardBlock)
            return s.getValue(TroughBlock.COLOR) == c ? s : s.setValue(TroughBlock.COLOR, c);
        int i = tufted(b);
        if (i < 0 || i == c) return s;
        BlockState out = (slab(b) ? DrekkiBlocks.TUFTED_SLAB.get(c) : DrekkiBlocks.TUFTED.get(c)).get().defaultBlockState();
        for (Property<?> p : s.getProperties()) out = copy(s, out, p);
        return out;
    }

    private static <T extends Comparable<T>> BlockState copy(BlockState from, BlockState to, Property<T> p) {
        return to.hasProperty(p) ? to.setValue(p, from.getValue(p)) : to;
    }

    /** the stable's own blocks to color: its tagged hatchery and troughs, its tagged mailbox while the colony owner's, the
     *  six parts of its tagged board while ownerless, and the tufted leather its blueprint places (never a player's own
     *  hatchery, trough, mailbox, board or leather inside the bounds: Part 2 review, finding 14); null when the blueprint
     *  did not load (its leather is not known) */
    static java.util.List<BlockPos> own(StableBuilding b, ServerLevel l) {
        java.util.List<BlockPos> out = new java.util.ArrayList<>();
        java.util.UUID owner = StableSite.realOwner(b);
        if (b.hatchery() != null && l.getBlockEntity(b.hatchery()) instanceof dev.frosthaven.ranchercompanion.block.HatcheryBlockEntity h && java.util.Objects.equals(h.owner(), owner)) out.add(b.hatchery());
        for (BlockPos t : b.troughs()) if (l.getBlockEntity(t) instanceof dev.frosthaven.ranchercompanion.block.TroughBlockEntity tb && java.util.Objects.equals(tb.owner(), owner)) out.add(t);
        for (BlockPos m : b.getLocationsFromTag("mailbox"))
            if (l.isLoaded(m) && l.getBlockEntity(m) instanceof dev.frosthaven.ranchercompanion.block.MailboxBlockEntity mb && java.util.Objects.equals(mb.owner(), owner)) out.add(m);
        for (BlockPos m : b.getLocationsFromTag("adventure_board"))
            if (l.isLoaded(m) && l.getBlockEntity(m) instanceof dev.frosthaven.ranchercompanion.block.AdventureBoardBlockEntity be && be.owner() == null) {
                var facing = l.getBlockState(m).getValue(dev.frosthaven.ranchercompanion.block.AdventureBoardBlock.FACING);
                for (int i = 0; i < 6; i++) out.add(dev.frosthaven.ranchercompanion.block.AdventureBoardBlock.part(m, facing, i));
            }
        /* the blueprint of the level built now (the path may still name the last level when an upgrade completes) */
        String path = b.getBlueprintPath() == null ? StableCompat.PATH + "1.blueprint" : b.getBlueprintPath();
        path = path.replaceAll("\\d(?=\\.blueprint$)", Integer.toString(b.getBuildingLevel()));
        var bp = com.ldtteam.structurize.storage.StructurePacks.getBlueprint(b.getStructurePack(), path, l.registryAccess());
        if (bp == null) return null;
        bp.setRotationMirror(b.getRotationMirror(), l);
        BlockPos zero = b.getPosition().subtract(bp.getPrimaryBlockOffset());
        for (var info : bp.getBlockInfoAsList()) if (tufted(info.getState().getBlock()) >= 0) out.add(zero.offset(info.getPos()));
        return out;
    }

    /** recolors the stable's own blocks to the chosen color; the color counts as applied only when every block was
     *  reached (a block not loaded, or a blueprint that did not load, leaves it for the next colony tick: Phase 3
     *  review, finding 9) */
    static void apply(StableBuilding b) {
        ServerLevel l = StableSite.level(b);
        if (l == null || b.getBuildingLevel() < 1) return;
        int c = chosen(b);
        int n = 0;
        var own = own(b, l);
        boolean all = own != null;
        for (BlockPos p : own == null ? java.util.List.<BlockPos>of() : own) {
            if (!l.isLoaded(p)) { all = false; continue; }
            BlockState s = l.getBlockState(p);
            if (!s.hasProperty(TroughBlock.COLOR) && tufted(s.getBlock()) < 0) continue;  /* a board part gone (it removes its whole board) */
            BlockState to = recolored(s, c);
            if (to != s) { l.setBlock(p, to, Block.UPDATE_ALL); n++; }
        }
        if (all && b.appliedColor != c) { b.appliedColor = c; b.markDirty(); }
        if (!all) b.colorRetry = l.getGameTime() + 600;  /* the blueprint is read again in 30 s, not every colony tick */
        if (n > 0) StableCompat.LOG.info("[drekki stable] {}: {} blocks recolored to color {}", b.getColony().getName(), n, c);
    }
}
