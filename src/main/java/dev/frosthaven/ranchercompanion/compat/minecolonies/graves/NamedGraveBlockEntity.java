package dev.frosthaven.ranchercompanion.compat.minecolonies.graves;

import dev.frosthaven.ranchercompanion.item.DrekkiData;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.component.DataComponentMap;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

/**
 * A decorative named grave's plaque (0.13.3; Shane via the coordinator, 2026-12-21): up to {@link #LINES} lines of
 * {@link #LINE_MAX} characters, as MineColonies' own named grave draws them, and who placed it. Plain text only
 * (formatting codes and control characters stripped), so every client draws it as MineColonies does. An anvil-named
 * item places it with that name; mined, the item keeps the lines. A grave placed before 0.13.3 has no block entity
 * saved; the game makes this one the first time the grave is used, with no placer.
 */
public class NamedGraveBlockEntity extends BlockEntity {
    public static final int LINES = 2, LINE_MAX = 20;

    private List<String> lines = List.of();
    private UUID placer;

    public NamedGraveBlockEntity(BlockPos pos, BlockState state) { super(ColonyGraves.NAMED_GRAVE_ENTITY.get(), pos, state); }

    public List<String> lines() { return lines; }
    public UUID placer() { return placer; }
    void setPlacer(UUID u) { placer = u; setChanged(); }

    /** text as a player typed it: at most LINES lines, each plain and cut to LINE_MAX code points; empty lines at the end go */
    public static List<String> clean(List<String> in) {
        List<String> out = new ArrayList<>();
        for (int i = 0; i < Math.min(LINES, in == null ? 0 : in.size()); i++) out.add(line(in.get(i)));
        while (!out.isEmpty() && out.get(out.size() - 1).isEmpty()) out.remove(out.size() - 1);
        return List.copyOf(out);
    }

    private static String line(String s) {
        if (s == null) return "";
        String plain = ChatFormatting.stripFormatting(s);
        StringBuilder b = new StringBuilder();
        plain.codePoints().filter(c -> c >= 0x20 && c != 0x7f && c != 0xa7 && !Character.isISOControl(c)).limit(LINE_MAX).forEach(b::appendCodePoint);
        return b.toString().strip();
    }

    /** an anvil name: words wrapped onto the lines (a word longer than a line is cut there) */
    public static List<String> wrap(String name) {
        List<String> out = new ArrayList<>();
        StringBuilder cur = new StringBuilder();
        String plain = ChatFormatting.stripFormatting(name.length() > 200 ? name.substring(0, 200) : name).strip();
        for (String w : plain.isEmpty() ? new String[0] : plain.split("\\s+")) {
            int n = cur.codePointCount(0, cur.length()), wn = w.codePointCount(0, w.length());
            if (n > 0 && n + 1 + wn <= LINE_MAX) { cur.append(' ').append(w); continue; }
            if (n > 0) { out.add(cur.toString()); cur.setLength(0); }
            if (out.size() == LINES) break;
            cur.append(w);
        }
        if (cur.length() > 0 && out.size() < LINES) out.add(cur.toString());
        return clean(out);
    }

    /** the name the item shows: the lines on one row */
    public static String joined(List<String> l) { return String.join(" ", l); }

    /** new text from the edit screen (GraveEdit checked the player) */
    public void setLines(List<String> l) {
        lines = clean(l);
        setChanged();
        if (level != null) level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), 3);
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider reg) {
        super.saveAdditional(tag, reg);
        ListTag l = new ListTag();
        for (String s : lines) l.add(StringTag.valueOf(s));
        tag.put("Lines", l);
        if (placer != null) tag.putUUID("Placer", placer);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider reg) {
        super.loadAdditional(tag, reg);
        List<String> l = new ArrayList<>();
        for (Tag x : tag.getList("Lines", Tag.TAG_STRING)) l.add(x.getAsString());
        lines = clean(l);  /* from a file, a schematic or Carry On: bounded again */
        placer = tag.hasUUID("Placer") ? tag.getUUID("Placer") : null;
    }

    /** the client gets the lines and the placer (the key hint shows "Edit name" to the placer): about 60 bytes */
    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider reg) {
        CompoundTag t = new CompoundTag();
        saveAdditional(t, reg);
        return t;
    }

    @Override
    public Packet<ClientGamePacketListener> getUpdatePacket() { return ClientboundBlockEntityDataPacket.create(this); }

    /** placed from an item: its lines when it was mined from a grave (and not renamed since), else its anvil name */
    @Override
    protected void applyImplicitComponents(BlockEntity.DataComponentInput in) {
        super.applyImplicitComponents(in);
        List<String> kept = in.get(DrekkiData.GRAVE_TEXT.get());
        Component name = in.get(DataComponents.CUSTOM_NAME);
        if (kept != null && (name == null || name.getString().equals(joined(clean(kept))))) lines = clean(kept);
        else if (name != null) lines = wrap(name.getString());
    }

    /** mined: the item keeps the lines, and shows them as its name */
    @Override
    protected void collectImplicitComponents(DataComponentMap.Builder b) {
        super.collectImplicitComponents(b);
        if (lines.isEmpty()) return;
        b.set(DrekkiData.GRAVE_TEXT.get(), lines);
        b.set(DataComponents.CUSTOM_NAME, Component.literal(joined(lines)));
    }

    @SuppressWarnings("deprecation")
    @Override
    public void removeComponentsFromTag(CompoundTag tag) { tag.remove("Lines"); }

    /** the client's guess for the key hint (haven-create-ui-ux, "Edit name"): its placer, or anyone able to build when no
     *  one placed it (a grave from before 0.13.3). The client cannot see claims, so a builder on another's grave gets no
     *  hint; the server's answer is {@link #mayEdit} */
    public boolean editHint(net.minecraft.world.entity.player.Player p) {
        return p.getUUID().equals(placer) || placer == null && p.mayBuild();
    }

    /** may this player change the text: its placer, or anyone the spot's claims let build there (ranch/BuildRights) */
    public boolean mayEdit(ServerPlayer p) {
        return p.getUUID().equals(placer) || dev.frosthaven.ranchercompanion.ranch.BuildRights.may(p, worldPosition);
    }
}
