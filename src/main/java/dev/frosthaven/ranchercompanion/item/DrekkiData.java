package dev.frosthaven.ranchercompanion.item;

import com.mojang.serialization.Codec;
import dev.frosthaven.ranchercompanion.RancherCompanion;
import java.util.UUID;
import net.minecraft.core.UUIDUtil;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.codec.ByteBufCodecs;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

/** The mod's item data: an egg's incubation ticks, and which drekki a carrier holds (its roster id). */
public final class DrekkiData {
    private DrekkiData() {}

    public static final DeferredRegister.DataComponents COMPONENTS = DeferredRegister.createDataComponents(Registries.DATA_COMPONENT_TYPE, RancherCompanion.ID);

    public static final DeferredHolder<DataComponentType<?>, DataComponentType<Long>> INCUBATION = COMPONENTS.registerComponentType("incubation",
        b -> b.persistent(Codec.LONG).networkSynchronized(ByteBufCodecs.VAR_LONG));
    /** the drekki in a carrier: its roster id; the drekki itself is the roster's record */
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<UUID>> CARRIED = COMPONENTS.registerComponentType("carried",
        b -> b.persistent(UUIDUtil.CODEC).networkSynchronized(UUIDUtil.STREAM_CODEC));
    /** this carry's one-time code, also on the roster record: only the newest carrier of a drekki matches it, so a carrier
     *  left behind (lost, given away, or from an earlier carry) is empty once the drekki has been checked in without it */
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<UUID>> CARRY_TOKEN = COMPONENTS.registerComponentType("carry_token",
        b -> b.persistent(UUIDUtil.CODEC).networkSynchronized(UUIDUtil.STREAM_CODEC));
    /** a full carrier's owner and their name: anyone else's use does nothing, and their tooltip says whose it is */
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<UUID>> CARRIED_OWNER = COMPONENTS.registerComponentType("carried_owner",
        b -> b.persistent(UUIDUtil.CODEC).networkSynchronized(UUIDUtil.STREAM_CODEC));
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<String>> CARRIED_OWNER_NAME = COMPONENTS.registerComponentType("carried_owner_name",
        b -> b.persistent(Codec.STRING).networkSynchronized(ByteBufCodecs.STRING_UTF8));
    /** the trim's dye (barding rims, bag flaps and strap), beside vanilla's dyed color for the main part (spec, Dyeing) */
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<Integer>> TRIM_COLOR = COMPONENTS.registerComponentType("trim_color",
        b -> b.persistent(Codec.INT).networkSynchronized(ByteBufCodecs.INT));
    /** a tombstone's drekki and the date it died, MM-dd-yyyy (spec, Tombstone) */
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<String>> TOMB_NAME = COMPONENTS.registerComponentType("tomb_name",
        b -> b.persistent(Codec.STRING).networkSynchronized(ByteBufCodecs.STRING_UTF8));
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<String>> TOMB_DATE = COMPONENTS.registerComponentType("tomb_date",
        b -> b.persistent(Codec.STRING).networkSynchronized(ByteBufCodecs.STRING_UTF8));
    /** a decorative tombstone's message (Shane, 2026-11-26): typed in its screen, shown by Jade and on the item */
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<String>> TOMB_MESSAGE = COMPONENTS.registerComponentType("tomb_message",
        b -> b.persistent(Codec.STRING).networkSynchronized(ByteBufCodecs.STRING_UTF8));
    /** a decorative named grave's plaque (0.13.3): its lines, as the item keeps them when mined (graves/NamedGraveBlockEntity) */
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<java.util.List<String>>> GRAVE_TEXT = COMPONENTS.registerComponentType("grave_text",
        b -> b.persistent(Codec.STRING.listOf(0, 2)).networkSynchronized(ByteBufCodecs.stringUtf8(256).apply(ByteBufCodecs.list(2))));
    /** a tombstone's drekki record (its look, life and traits; not its gear, which is in the tombstone), kept for later
     *  and never shown (spec, Tombstone) */
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<net.minecraft.nbt.CompoundTag>> TOMB_DREKKI = COMPONENTS.registerComponentType("tomb_drekki",
        b -> b.persistent(net.minecraft.nbt.CompoundTag.CODEC).networkSynchronized(ByteBufCodecs.COMPOUND_TAG));
    /** what the carrier shows on hover: the drekki's name or bloodline */
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<String>> CARRIED_NAME = COMPONENTS.registerComponentType("carried_name",
        b -> b.persistent(Codec.STRING).networkSynchronized(ByteBufCodecs.STRING_UTF8));
    /** a trough item tuned to a hatchery (spec, Permissions: Part 1b, trough links): the hatchery it links to where it is
     *  placed, and its name for the tooltip. The item glows while tuned (the glint override); crafting it alone clears both */
    public record TroughTune(net.minecraft.core.GlobalPos at, String name) {
        public static final Codec<TroughTune> CODEC = com.mojang.serialization.codecs.RecordCodecBuilder.create(i -> i.group(
            net.minecraft.core.GlobalPos.CODEC.fieldOf("at").forGetter(TroughTune::at), Codec.STRING.fieldOf("name").forGetter(TroughTune::name)).apply(i, TroughTune::new));
        public static final net.minecraft.network.codec.StreamCodec<io.netty.buffer.ByteBuf, TroughTune> STREAM = net.minecraft.network.codec.StreamCodec.composite(
            net.minecraft.core.GlobalPos.STREAM_CODEC, TroughTune::at, ByteBufCodecs.STRING_UTF8, TroughTune::name, TroughTune::new);
    }
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<TroughTune>> TROUGH_TUNE = COMPONENTS.registerComponentType("trough_tune",
        b -> b.persistent(TroughTune.CODEC).networkSynchronized(TroughTune.STREAM));
    /** colony-issued gear (Phase 3 review, finding 2): barding or a bag a Drekki Stable's rancher put on a drekki at a colony
     *  job. Its stable (the hut's spot and colony), and the drekki and hire it was put on for (none, 0: in the hut's stock).
     *  It goes back into that hut whenever it leaves the drekki, never into a player's inventory */
    public record ColonyIssued(net.minecraft.core.GlobalPos hut, int colony, UUID drekki, long hiredAt) {
        public static final UUID NONE = new UUID(0, 0);
        public static final Codec<ColonyIssued> CODEC = com.mojang.serialization.codecs.RecordCodecBuilder.create(i -> i.group(
            net.minecraft.core.GlobalPos.CODEC.fieldOf("hut").forGetter(ColonyIssued::hut), Codec.INT.fieldOf("colony").forGetter(ColonyIssued::colony),
            UUIDUtil.CODEC.fieldOf("drekki").forGetter(ColonyIssued::drekki), Codec.LONG.fieldOf("hired_at").forGetter(ColonyIssued::hiredAt)).apply(i, ColonyIssued::new));
        public static final net.minecraft.network.codec.StreamCodec<io.netty.buffer.ByteBuf, ColonyIssued> STREAM = net.minecraft.network.codec.StreamCodec.composite(
            net.minecraft.core.GlobalPos.STREAM_CODEC, ColonyIssued::hut, ByteBufCodecs.VAR_INT, ColonyIssued::colony, UUIDUtil.STREAM_CODEC, ColonyIssued::drekki,
            ByteBufCodecs.VAR_LONG, ColonyIssued::hiredAt, ColonyIssued::new);
        /** the same gear back in the hut's stock: no drekki, no hire */
        public ColonyIssued stocked() { return new ColonyIssued(hut, colony, NONE, 0); }
    }
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<ColonyIssued>> COLONY_ISSUED = COMPONENTS.registerComponentType("colony_issued",
        b -> b.persistent(ColonyIssued.CODEC).networkSynchronized(ColonyIssued.STREAM));
    /** a bred egg's child (spec, Breeding): its line, horn and inherited traits, and the parents' names for the tooltip */
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<net.minecraft.nbt.CompoundTag>> BRED = COMPONENTS.registerComponentType("bred",
        b -> b.persistent(net.minecraft.nbt.CompoundTag.CODEC).networkSynchronized(ByteBufCodecs.COMPOUND_TAG));
}
