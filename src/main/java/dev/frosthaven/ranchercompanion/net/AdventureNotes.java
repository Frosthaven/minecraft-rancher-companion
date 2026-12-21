package dev.frosthaven.ranchercompanion.net;

import dev.frosthaven.ranchercompanion.RancherCompanion;
import dev.frosthaven.ranchercompanion.adventure.AdventureData;
import dev.frosthaven.ranchercompanion.adventure.Adventures;
import dev.frosthaven.ranchercompanion.adventure.QuestGen;
import dev.frosthaven.ranchercompanion.adventure.Route.Member;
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

/**
 * The roster's adventuring rows (spec, "Drekki Adventure Board": recall): for each, the quest's name and every party
 * member's name, so the recall's confirmation can say that the whole party comes home and the quest ends. Sent with every
 * hatchery view (GrantEdits.modes). Server to client, optional.
 */
public record AdventureNotes(BlockPos pos, List<Note> rows) implements CustomPacketPayload {
    /** a row's drekki, its quest's name, its party (itself included) and the party's id */
    public record Note(UUID id, Component quest, List<Component> party, UUID partyId) {
        static final StreamCodec<RegistryFriendlyByteBuf, Note> CODEC = StreamCodec.of((b, n) -> {
            UUIDUtil.STREAM_CODEC.encode(b, n.id); ComponentSerialization.STREAM_CODEC.encode(b, n.quest);
            ComponentSerialization.STREAM_CODEC.apply(ByteBufCodecs.list(8)).encode(b, n.party); UUIDUtil.STREAM_CODEC.encode(b, n.partyId);
        }, b -> new Note(UUIDUtil.STREAM_CODEC.decode(b), ComponentSerialization.STREAM_CODEC.decode(b),
            ComponentSerialization.STREAM_CODEC.apply(ByteBufCodecs.list(8)).decode(b), UUIDUtil.STREAM_CODEC.decode(b)));
    }

    public static final Type<AdventureNotes> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(RancherCompanion.ID, "adventure_notes"));
    public static final StreamCodec<RegistryFriendlyByteBuf, AdventureNotes> CODEC = StreamCodec.of((b, v) -> {
        b.writeBlockPos(v.pos); Note.CODEC.apply(ByteBufCodecs.list(256)).encode(b, v.rows);
    }, b -> new AdventureNotes(b.readBlockPos(), Note.CODEC.apply(ByteBufCodecs.list(256)).decode(b)));

    @Override
    public Type<? extends CustomPacketPayload> type() { return TYPE; }

    /** the notes of the shown rows that are away on a quest */
    public static List<Note> of(ServerPlayer p, List<HatcheryView.Row> shown) {
        List<Note> out = new ArrayList<>();
        Roster r = Ranch.roster(p.server);
        for (var row : shown) {
            Roster.Entry e = r.get(row.id());
            if (!Adventures.away(e)) continue;
            AdventureData.Party party = Adventures.partyOf(p.server, e.id);
            if (party == null) continue;
            List<Component> names = new ArrayList<>();
            for (Member m : party.members) names.add(Component.literal(m.name()));
            out.add(new Note(e.id, questName(party.quest), names, party.id));
        }
        return out;
    }

    public static Component questName(dev.frosthaven.ranchercompanion.adventure.Route.Quest q) {
        return QuestGen.name(q.structure() != null ? q.structure() : q.biome(), q.structure() != null);
    }

    public static void send(ServerPlayer p, BlockPos pos, List<HatcheryView.Row> shown) {
        if (!Ranch.takes(p, TYPE)) return;
        net.neoforged.neoforge.network.PacketDistributor.sendToPlayer(p, new AdventureNotes(pos, of(p, shown)));
    }
}
