package dev.frosthaven.ranchercompanion.block;

import dev.frosthaven.ranchercompanion.mail.Mail;
import dev.frosthaven.ranchercompanion.mail.MailCourier;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

/**
 * A mailbox's own data (spec, Mail): who placed it (its owner: the one who sends from it, hires its courier, dyes and
 * breaks it) and its hired courier's roster id. Any player reads their own mail at it; the mail is the player's, in
 * MailData, and the mailbox keeps no letter and no item. No hatchery link since 0.11.2 (its courier eats from its own home
 * hatchery): a "Link" saved by 0.11.0 to 0.11.2 is ignored and dropped at the next save. Clients get the owner (the
 * window's Write button, the dye and break rules).
 */
public final class MailboxBlockEntity extends BlockEntity {
    private UUID owner;
    private UUID courier;

    public MailboxBlockEntity(BlockPos pos, BlockState state) { super(DrekkiBlocks.MAILBOX_ENTITY.get(), pos, state); }

    public UUID owner() { return owner; }
    public void claim(UUID p) { if (owner == null) { owner = p; changed(); } }

    /** owner data that cannot be trusted (Mail.trusted): unowned, no courier */
    public void disown() { owner = null; courier = null; changed(); }

    /** its hired courier's roster id, or null */
    public UUID courier() { return courier; }
    public void setCourier(UUID id) { courier = id; setChanged(); }

    public GlobalPos at() { return GlobalPos.of(level.dimension(), worldPosition); }

    @Override
    public void onLoad() {
        super.onLoad();
        if (level instanceof ServerLevel sl) sl.getServer().execute(() -> { if (!isRemoved()) Mail.trusted(this); });  /* not while the chunk loads */
    }

    public static void serverTick(Level level, BlockPos pos, BlockState state, MailboxBlockEntity be) {
        if ((level.getGameTime() + pos.asLong()) % 20 == 0) MailCourier.upkeep(be);
    }

    private void changed() {
        setChanged();
        if (level != null) level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), 3);
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider reg) {
        super.saveAdditional(tag, reg);
        if (owner != null) tag.putUUID("Owner", owner);
        if (courier != null) tag.putUUID("Courier", courier);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider reg) {
        super.loadAdditional(tag, reg);
        owner = tag.hasUUID("Owner") ? tag.getUUID("Owner") : null;
        courier = tag.hasUUID("Courier") ? tag.getUUID("Courier") : null;
    }

    /** the client's copy: the owner only */
    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider reg) {
        CompoundTag tag = new CompoundTag();
        if (owner != null) tag.putUUID("Owner", owner);
        return tag;
    }

    @Override
    public Packet<ClientGamePacketListener> getUpdatePacket() { return ClientboundBlockEntityDataPacket.create(this); }
}
