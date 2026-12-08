package dev.frosthaven.ranchercompanion.block;

import dev.frosthaven.ranchercompanion.mail.Mail;
import dev.frosthaven.ranchercompanion.mail.MailCourier;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

/**
 * A mailbox's own data (spec, Mail): who placed it (its owner, whose one mail list it shows), the hatchery it links to
 * (TroughLinks, as a trough: its Mail grants and its courier's meals), and its hired courier's roster id. The mail itself
 * is the player's, in MailData; the mailbox keeps no letter and no item. Clients get the owner and link for the marker
 * (shown only to who may open it).
 */
public final class MailboxBlockEntity extends BlockEntity implements Linked {
    private UUID owner;
    private GlobalPos link;
    private UUID courier;

    public MailboxBlockEntity(BlockPos pos, BlockState state) { super(DrekkiBlocks.MAILBOX_ENTITY.get(), pos, state); }

    @Override public UUID owner() { return owner; }
    public void claim(UUID p) { if (owner == null) { owner = p; changed(); } }
    @Override public GlobalPos link() { return link; }
    @Override public void setLink(GlobalPos at) { link = at; changed(); }

    /** owner data that cannot be trusted (Mail.trusted): unowned, no link, no courier */
    public void disown() { owner = null; link = null; courier = null; changed(); }

    /** its hired courier's roster id, or null */
    public UUID courier() { return courier; }
    public void setCourier(UUID id) { courier = id; setChanged(); }

    public GlobalPos at() { return GlobalPos.of(level.dimension(), worldPosition); }

    @Override
    public void onLoad() {
        super.onLoad();
        if (level instanceof ServerLevel sl) sl.getServer().execute(() -> { if (!isRemoved()) { Mail.trusted(this); TroughLinks.refresh(this); } });  /* not while the chunk loads */
    }

    public static void serverTick(Level level, BlockPos pos, BlockState state, MailboxBlockEntity be) {
        long t = level.getGameTime() + pos.asLong();
        if (t % TroughLinks.RETRY == 0) TroughLinks.refresh(be);  /* unlinked: links once a hatchery exists; a gone one is redone */
        if (t % 20 == 0) MailCourier.upkeep(be);
    }

    private void changed() {
        setChanged();
        if (level != null) level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), 3);
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider reg) {
        super.saveAdditional(tag, reg);
        if (owner != null) tag.putUUID("Owner", owner);
        if (link != null) GlobalPos.CODEC.encodeStart(NbtOps.INSTANCE, link).result().ifPresent(t -> tag.put("Link", t));
        if (courier != null) tag.putUUID("Courier", courier);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider reg) {
        super.loadAdditional(tag, reg);
        owner = tag.hasUUID("Owner") ? tag.getUUID("Owner") : null;
        link = tag.contains("Link") ? GlobalPos.CODEC.parse(NbtOps.INSTANCE, tag.get("Link")).result().orElse(null) : null;
        courier = tag.hasUUID("Courier") ? tag.getUUID("Courier") : null;
    }

    /** the client's copy: owner and link only (the marker asks who may open it) */
    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider reg) {
        CompoundTag tag = new CompoundTag();
        if (owner != null) tag.putUUID("Owner", owner);
        if (link != null) GlobalPos.CODEC.encodeStart(NbtOps.INSTANCE, link).result().ifPresent(t -> tag.put("Link", t));
        return tag;
    }

    @Override
    public Packet<ClientGamePacketListener> getUpdatePacket() { return ClientboundBlockEntityDataPacket.create(this); }
}
