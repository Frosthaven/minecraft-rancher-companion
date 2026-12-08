package dev.frosthaven.ranchercompanion.block;

/**
 * A block linked to one hatchery of its owner (TroughLinks): a trough, a mailbox. Its BlockEntity's own getLevel and
 * getBlockPos answer the last two.
 */
public interface Linked {
    java.util.UUID owner();
    net.minecraft.core.GlobalPos link();
    void setLink(net.minecraft.core.GlobalPos at);
    net.minecraft.world.level.Level getLevel();
    net.minecraft.core.BlockPos getBlockPos();
}
