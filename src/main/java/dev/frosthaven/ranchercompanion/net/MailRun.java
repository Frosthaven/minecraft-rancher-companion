package dev.frosthaven.ranchercompanion.net;

import dev.frosthaven.ranchercompanion.RancherCompanion;
import dev.frosthaven.ranchercompanion.look.Anim;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;

/**
 * A courier's run, shown to players near a mailbox (server to client; spec, Mail): a client-side display copy of the drekki
 * (its look only, never an entity on the server: nothing to click, nothing left when a chunk unloads). OFF: from `at`, it
 * runs `dist` blocks along `way` fading out, then poofs (the sender's courier leaving). IN: it poofs in `dist` blocks out
 * and runs to `at` fading in (its return; the real drekki then appears). VISIT: in to `at`, a pause, and out the way it
 * came, fading out (the sender's courier at the recipient's mailbox). Optional.
 */
public record MailRun(int kind, CompoundTag look, double x, double y, double z, int way, float dist) implements CustomPacketPayload {
    public static final int OFF = 0, IN = 1, VISIT = 2;
    /** players this near the mailbox see it */
    public static final double SEEN = 48;
    /** the visit's pause at the mailbox, ticks */
    public static final int PAUSE = 40;

    public static final Type<MailRun> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(RancherCompanion.ID, "mail_run"));
    public static final StreamCodec<RegistryFriendlyByteBuf, MailRun> CODEC = StreamCodec.of((b, r) -> {
        b.writeVarInt(r.kind); ByteBufCodecs.COMPOUND_TAG.encode(b, r.look); b.writeDouble(r.x); b.writeDouble(r.y); b.writeDouble(r.z); b.writeVarInt(r.way); b.writeFloat(r.dist);
    }, b -> new MailRun(b.readVarInt(), ByteBufCodecs.COMPOUND_TAG.decode(b), b.readDouble(), b.readDouble(), b.readDouble(), b.readVarInt(), b.readFloat()));

    public Direction direction() { return Direction.from2DDataValue(way); }

    /** one leg of the run: the drekki's run pace at its stage (Anim.RUN), at least a second */
    public static int legTicks(int stage, double dist) { return Math.max(20, (int) Math.round(dist / Anim.RUN.speedAt(Math.max(1, stage), 0) * 20)); }

    /** to every player near that has the packet */
    public static void send(ServerLevel level, int kind, CompoundTag look, Vec3 at, Direction way, double dist) {
        MailRun r = new MailRun(kind, look, at.x, at.y, at.z, way.get2DDataValue(), (float) dist);
        for (ServerPlayer p : level.players())
            if (p.position().distanceToSqr(at) <= SEEN * SEEN && dev.frosthaven.ranchercompanion.ranch.Ranch.takes(p, TYPE)) net.neoforged.neoforge.network.PacketDistributor.sendToPlayer(p, r);
        SENT.accept(r);
    }

    /** tests: every run sent (the GameTest server's mock players take no payloads) */
    public static java.util.function.Consumer<MailRun> SENT = r -> {};

    @Override
    public Type<? extends CustomPacketPayload> type() { return TYPE; }
}
