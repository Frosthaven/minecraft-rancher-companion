package dev.frosthaven.ranchercompanion.net;

import dev.frosthaven.ranchercompanion.RancherCompanion;
import dev.frosthaven.ranchercompanion.block.HatcheryBlockEntity;
import dev.frosthaven.ranchercompanion.ranch.Pairing;
import dev.frosthaven.ranchercompanion.ranch.Ranch;
import dev.frosthaven.ranchercompanion.ranch.Roster;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.UUIDUtil;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentSerialization;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;

/**
 * What the hatchery screen shows (server to client; opens the screen or refreshes it): the hatchery's title, the egg
 * (its incubation rides on the item, for the hover), the hatch checks that fail now, the viewer's drekki filed under the
 * place the screen shows (this hatchery, or the one its picker shows: ranch/Sites; an older game gets this hatchery's), and what
 * stops a pairing here ("" for nothing; spec, Breeding: Pairing), and the breeding in progress: its parents (null for none)
 * and the overworld day time it started (the screen counts its day from the client's day time), and the coats the viewer
 * has ever had (a bit per Lineage index: the child's preview shows only those and the muted ones), and whom this
 * hatchery's mentor raises (ranch/Mentors bits; the mentor panel's settings).
 */
public record HatcheryView(BlockPos pos, Component title, boolean named, ItemStack egg, boolean ready, List<String> problems, int here, List<Row> rows, String pairBlock, UUID breedA, UUID breedB, long breedStart, long coats, boolean breedTwin, int raise) implements CustomPacketPayload {
    /** where a drekki is, as the roster column says it */
    /** EMPLOYED (0.4.11): a game before it shows such a row as No hatchery */
    public static final int HERE = 0, WITH_YOU = 1, CARRIED = 2, ELSEWHERE = 3, NO_HATCHERY = 4, EMPLOYED = 5, TOMB = 6;

    /** rest: days of rest left after a pairing (0 none); breeding: pairing now; fit: it may be picked to pair here now; traits: what it can pass on;
     *  note: the roster column's words in place of where it is ("@Sam" for a loan, "With Sam", another owner's), empty for none;
     *  mine: the viewer owns it; both sent in HatcheryModes (HatcheryModes.Extra), not with the row */
    public record Row(UUID id, Component name, int line, int horn, int hat, int stage, int where, Component place, int rest, boolean breeding, boolean fit, List<String> traits, int astral, int astral2, int band, boolean ghost, boolean horizons, int diet, boolean mentoring, Component note, boolean mine) {
        public static final StreamCodec<RegistryFriendlyByteBuf, Row> CODEC = StreamCodec.of((b, r) -> {
            UUIDUtil.STREAM_CODEC.encode(b, r.id); ComponentSerialization.STREAM_CODEC.encode(b, r.name);
            b.writeVarInt(r.line); b.writeVarInt(r.horn); b.writeVarInt(r.hat); b.writeVarInt(r.stage); b.writeVarInt(r.where);
            ComponentSerialization.STREAM_CODEC.encode(b, r.place);
            b.writeVarInt(r.rest); b.writeBoolean(r.breeding); b.writeBoolean(r.fit); ByteBufCodecs.STRING_UTF8.apply(ByteBufCodecs.list()).encode(b, r.traits);
            b.writeVarInt(r.astral); b.writeVarInt(r.astral2); b.writeVarInt(r.band); b.writeBoolean(r.ghost); b.writeBoolean(r.horizons); b.writeVarInt(r.diet); b.writeBoolean(r.mentoring);
            /* note and mine go in HatcheryModes (optional): this packet stays as 0.9.7 reads it, so games a release apart join */
        }, b -> new Row(UUIDUtil.STREAM_CODEC.decode(b), ComponentSerialization.STREAM_CODEC.decode(b), b.readVarInt(), b.readVarInt(),
            b.readVarInt(), b.readVarInt(), b.readVarInt(), ComponentSerialization.STREAM_CODEC.decode(b),
            b.readVarInt(), b.readBoolean(), b.readBoolean(), ByteBufCodecs.STRING_UTF8.apply(ByteBufCodecs.list()).decode(b), b.readVarInt(), b.readVarInt(), b.readVarInt(), b.readBoolean(), b.readBoolean(), b.readVarInt(), b.readBoolean(), Component.empty(), true));
    }

    public static final Type<HatcheryView> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(RancherCompanion.ID, "hatchery_view"));
    public static final StreamCodec<RegistryFriendlyByteBuf, HatcheryView> CODEC = StreamCodec.of((b, v) -> {
        b.writeBlockPos(v.pos); ComponentSerialization.STREAM_CODEC.encode(b, v.title); b.writeBoolean(v.named); ItemStack.OPTIONAL_STREAM_CODEC.encode(b, v.egg);
        b.writeBoolean(v.ready); ByteBufCodecs.STRING_UTF8.apply(ByteBufCodecs.list()).encode(b, v.problems); b.writeVarInt(v.here);
        Row.CODEC.apply(ByteBufCodecs.list()).encode(b, v.rows); ByteBufCodecs.STRING_UTF8.encode(b, v.pairBlock); b.writeLong(v.coats); b.writeVarInt(v.raise);
        b.writeBoolean(v.breedA != null);
        if (v.breedA != null) { UUIDUtil.STREAM_CODEC.encode(b, v.breedA); UUIDUtil.STREAM_CODEC.encode(b, v.breedB); b.writeVarLong(v.breedStart); b.writeBoolean(v.breedTwin); }
    }, b -> new HatcheryView(b.readBlockPos(), ComponentSerialization.STREAM_CODEC.decode(b), b.readBoolean(), ItemStack.OPTIONAL_STREAM_CODEC.decode(b),
        b.readBoolean(), ByteBufCodecs.STRING_UTF8.apply(ByteBufCodecs.list()).decode(b), b.readVarInt(), Row.CODEC.apply(ByteBufCodecs.list()).decode(b),
        ByteBufCodecs.STRING_UTF8.decode(b), null, null, 0, b.readLong(), false, b.readVarInt()).breeding(b));

    /** the breeding part, read after the rest */
    private HatcheryView breeding(RegistryFriendlyByteBuf b) {
        if (!b.readBoolean()) return this;
        return new HatcheryView(pos, title, named, egg, ready, problems, here, rows, pairBlock, UUIDUtil.STREAM_CODEC.decode(b), UUIDUtil.STREAM_CODEC.decode(b), b.readVarLong(), coats, b.readBoolean(), raise);
    }

    public boolean breeding() { return breedA != null; }

    /** the same view with its rows in another order (the client's sort icons) */
    public HatcheryView withRows(List<Row> order) {
        return new HatcheryView(pos, title, named, egg, ready, problems, here, order, pairBlock, breedA, breedB, breedStart, coats, breedTwin, raise);
    }

    @Override
    public Type<? extends CustomPacketPayload> type() { return TYPE; }

    private static Component title(HatcheryBlockEntity be) {
        return be.name() != null ? be.name() : Component.translatable("block.rancher_companion.hatchery");
    }

    /** one roster row: where (a HERE..TOMB constant) and its place words; fit: it may be picked to pair at the place shown */
    public static Row row(Roster.Entry e, int where, Component place, boolean fit, long now, boolean mentoring) { return row(e, where, place, fit, now, mentoring, Component.empty(), true); }

    public static Row row(Roster.Entry e, int where, Component place, boolean fit, long now, boolean mentoring, Component note, boolean mine) {
        return new Row(e.id, Ranch.label(e.save), e.save.getInt("Line"), e.save.getInt("Horn"), e.save.getInt("Hat"),
            Pairing.stage(e), where, place, e.breeding(now) ? 0 : e.restDays(now), e.breeding(now), fit, Pairing.traits(e),
            e.save.getInt("Astral"), e.save.getInt("Astral2"), Pairing.band(e), Pairing.ghost(e), Pairing.horizons(e), e.save.getInt("Diet"), mentoring, note, mine);
    }

    /** the view of the place the screen shows (this hatchery, unless its picker shows another; ranch/Sites) */
    public static HatcheryView of(ServerPlayer p, HatcheryBlockEntity be) {
        Ranch.lostHatcheries(p);  /* a hatchery moved without breaking (Carry On) left its drekki filed there */
        return dev.frosthaven.ranchercompanion.ranch.Sites.view(p, be);
    }
}
