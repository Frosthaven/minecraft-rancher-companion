package dev.frosthaven.ranchercompanion.net;

import dev.frosthaven.ranchercompanion.RancherCompanion;
import dev.frosthaven.ranchercompanion.mail.MailRules;
import dev.frosthaven.ranchercompanion.mail.MailWire;
import java.util.List;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.NonNullList;
import net.minecraft.core.UUIDUtil;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;

/**
 * One opened letter (server to client, 0.13.2; spec, Mail): its text, lore letter id, courier and whole stacks, in parts
 * of at most MailWire.PART_BUDGET bytes of stacks (part 0 of parts first: the client starts the letter afresh), so the
 * real tooltips show. Sent for the letter the window last asked for (MailAct.READ), and again after every change to the
 * list while it stays asked. Optional, as MailList.
 */
public record MailLetter(BlockPos pos, UUID id, int part, int parts, int slots, String text, String loreLetter, CompoundTag courier,
                         List<MailList.Icon> stacks) implements CustomPacketPayload {

    public static final Type<MailLetter> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(RancherCompanion.ID, "mail_letter"));
    public static final StreamCodec<RegistryFriendlyByteBuf, MailLetter> CODEC = StreamCodec.of((b, v) -> {
        b.writeBlockPos(v.pos); UUIDUtil.STREAM_CODEC.encode(b, v.id); b.writeVarInt(v.part); b.writeVarInt(v.parts); b.writeVarInt(v.slots);
        b.writeUtf(MailRules.clip(v.text, MailWire.LETTER_TEXT), MailWire.LETTER_TEXT); b.writeUtf(MailRules.clip(v.loreLetter, MailWire.NAME_CHARS), MailWire.NAME_CHARS);
        ByteBufCodecs.COMPOUND_TAG.encode(b, v.courier);
        MailList.Icon.CODEC.apply(ByteBufCodecs.list(MailRules.SYSTEM_ATTACH)).encode(b, v.stacks);
    }, b -> new MailLetter(b.readBlockPos(), UUIDUtil.STREAM_CODEC.decode(b), b.readVarInt(), b.readVarInt(), b.readVarInt(), b.readUtf(MailWire.LETTER_TEXT),
        b.readUtf(MailWire.NAME_CHARS), ByteBufCodecs.COMPOUND_TAG.decode(b), MailList.Icon.CODEC.apply(ByteBufCodecs.list(MailRules.SYSTEM_ATTACH)).decode(b)));

    /** a letter as its parts came: whole once the last one did */
    public record Detail(UUID id, String text, String loreLetter, CompoundTag courier, List<ItemStack> items, int got, int parts) {
        public boolean whole() { return got >= parts; }

        /** this part on the detail so far: part 0 starts the letter afresh; a part of another letter, or out of turn, is
         *  dropped (null keeps prev) */
        public static Detail add(Detail prev, MailLetter p) {
            if (p.part == 0) prev = new Detail(p.id, p.text, p.loreLetter, p.courier, NonNullList.withSize(MailRules.slots(p.slots), ItemStack.EMPTY), 0, Math.max(1, p.parts));
            else if (prev == null || !prev.id.equals(p.id) || prev.got != p.part) return prev;
            List<ItemStack> items = prev.items;
            for (MailList.Icon i : p.stacks) if (i.slot() >= 0 && i.slot() < items.size()) items.set(i.slot(), i.stack());
            return new Detail(prev.id, prev.text, prev.loreLetter, prev.courier, items, prev.got + 1, prev.parts);
        }
    }

    @Override
    public Type<? extends CustomPacketPayload> type() { return TYPE; }
}
