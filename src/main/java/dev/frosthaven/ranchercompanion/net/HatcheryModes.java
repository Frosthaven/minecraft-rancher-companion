package dev.frosthaven.ranchercompanion.net;

import dev.frosthaven.ranchercompanion.RancherCompanion;
import java.util.List;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.UUIDUtil;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentSerialization;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/**
 * A hatchery's permission mode for its screen (server to client; spec, Permission modes per hatchery): the mode now
 * (ranch/AccessModes), whether it is fixed (a Drekki Stable), the modes offered there (bits, 1 << mode; only the owner
 * gets more than Manual) and the viewer's groups there (Access.Group bits), which the screen grays by in a follow mode
 * (the client's held grants cannot answer for a colony or a claim), what each tier gets in the current follow mode
 * (AccessModes.tiers; the tier editor), and whether the viewer keeps drekki of their own here (a member: the window
 * shows their own list), and per roster row its note, owner flag and the viewer's groups on it (Extra). Sent with every
 * hatchery view. Optional.
 */
public record HatcheryModes(BlockPos pos, int mode, boolean fixed, int offered, int groups, int[] tiers, boolean member, List<Extra> rows) implements CustomPacketPayload {
    /** a roster row's words in place of where it is (HatcheryView.Row.note), whether the viewer owns it, and the viewer's
     *  groups on that drekki (Access.Group bits: Return home, Take ownership on the roster) */
    public record Extra(UUID id, Component note, boolean mine, int groups, int flags) {
        /** flags: out with someone other than the viewer; lent */
        public static final int AWAY = 1, LENT = 2;
        /** the viewer lent it (a Manage player's loan) and may end it (0.11.2; an older game ignores the bit) */
        public static final int LENDER = 4;
        /** the roster's eye (spec, Hidden at the hatchery; 0.11.2): EYE, the row shows it (a drekki with a hatchery, not a
         *  ghost); HIDDEN, the toggle is off (hidden at home); AWAY_EYE, it is away now and always visible, so the eye is
         *  dim and takes no click. An older server sends none, so no eye shows; an older game ignores them */
        public static final int EYE = 8, HIDDEN = 16, AWAY_EYE = 32;
        /** an employed row's kind (0.13.0; the recall's confirmation tells them apart): ADVENTURING, away on a quest with its
         *  party (AdventureNotes names the party and the quest); JOB, any other job (a seat, a colony, the mail) */
        public static final int ADVENTURING = 64, JOB = 128;
        static final StreamCodec<RegistryFriendlyByteBuf, Extra> CODEC = StreamCodec.of((b, x) -> {
            UUIDUtil.STREAM_CODEC.encode(b, x.id); ComponentSerialization.STREAM_CODEC.encode(b, x.note); b.writeBoolean(x.mine); b.writeVarInt(x.groups); b.writeVarInt(x.flags);
        }, b -> new Extra(UUIDUtil.STREAM_CODEC.decode(b), ComponentSerialization.STREAM_CODEC.decode(b), b.readBoolean(), b.readVarInt(), b.readVarInt()));
    }

    /** the rows' extras a packet carries at most (the codec's cap; GrantEdits.extras stops there) */
    public static final int MAX_EXTRAS = 256;
    public static final Type<HatcheryModes> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(RancherCompanion.ID, "hatchery_modes"));
    public static final StreamCodec<RegistryFriendlyByteBuf, HatcheryModes> CODEC = StreamCodec.of((b, v) -> {
        b.writeBlockPos(v.pos); b.writeVarInt(v.mode); b.writeBoolean(v.fixed); b.writeVarInt(v.offered); b.writeVarInt(v.groups);
        b.writeVarIntArray(v.tiers); b.writeBoolean(v.member); Extra.CODEC.apply(ByteBufCodecs.list(MAX_EXTRAS)).encode(b, v.rows);
    }, b -> new HatcheryModes(b.readBlockPos(), b.readVarInt(), b.readBoolean(), b.readVarInt(), b.readVarInt(), b.readVarIntArray(8), b.readBoolean(),
        Extra.CODEC.apply(ByteBufCodecs.list(MAX_EXTRAS)).decode(b)));

    /** a row with its note and owner flag from this packet (the view's own row has neither) */
    public HatcheryView.Row merge(HatcheryView.Row r) {
        for (Extra x : rows) if (x.id.equals(r.id())) return new HatcheryView.Row(r.id(), r.name(), r.line(), r.horn(), r.hat(), r.stage(), r.where(), r.place(), r.rest(),
            r.breeding(), r.fit(), r.traits(), r.astral(), r.astral2(), r.band(), r.ghost(), r.horizons(), r.diet(), r.mentoring(), x.note, x.mine);
        return r;
    }

    /** the viewer's groups on this row's drekki (0: not sent) */
    public int groupsOn(UUID id) { for (Extra x : rows) if (x.id.equals(id)) return x.groups; return 0; }

    /** this row's Extra flags (0: not sent) */
    public int flagsOn(UUID id) { for (Extra x : rows) if (x.id.equals(id)) return x.flags; return 0; }

    @Override
    public Type<? extends CustomPacketPayload> type() { return TYPE; }
}
