package dev.frosthaven.ranchercompanion.adventure;

import dev.frosthaven.ranchercompanion.adventure.Route.Event;
import dev.frosthaven.ranchercompanion.adventure.Route.Kind;
import dev.frosthaven.ranchercompanion.adventure.Route.Member;
import dev.frosthaven.ranchercompanion.adventure.Route.Node;
import dev.frosthaven.ranchercompanion.adventure.Route.NodeType;
import dev.frosthaven.ranchercompanion.adventure.Route.Quest;
import dev.frosthaven.ranchercompanion.adventure.Route.Step;
import dev.frosthaven.ranchercompanion.adventure.Route.Timeline;
import dev.frosthaven.ranchercompanion.item.Barding;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.item.ItemStack;

/** The adventure records as NBT (AdventureData's save): quests, members, timelines and item lists. */
public final class AdventureNbt {
    private AdventureNbt() {}

    static ListTag strings(List<String> l) { ListTag t = new ListTag(); for (String s : l) t.add(StringTag.valueOf(s)); return t; }

    static List<String> strings(ListTag t) { List<String> l = new ArrayList<>(); for (int i = 0; i < t.size(); i++) l.add(t.getString(i)); return l; }

    public static CompoundTag quest(Quest q) {
        CompoundTag t = new CompoundTag();
        t.putInt("slot", q.slot()); t.putString("dim", q.dimension()); if (q.structure() != null) t.putString("structure", q.structure());
        t.putString("biome", q.biome()); t.putInt("tier", q.tier()); t.putLong("ticks", q.ticks());
        t.putInt("legs", q.legs()); t.putLong("travel", q.travel()); t.putBoolean("near", q.near()); t.putInt("route", q.route());
        ListTag nodes = new ListTag();
        for (Node n : q.nodes()) {
            CompoundTag c = new CompoundTag();
            c.putString("type", n.type().name()); c.putString("biome", n.biome()); c.putInt("astral", n.astral());
            c.put("hazards", strings(n.hazards().stream().map(Hazard::id).toList()));
            nodes.add(c);
        }
        t.put("nodes", nodes);
        return t;
    }

    public static Quest quest(CompoundTag t) {
        List<Node> nodes = new ArrayList<>();
        for (Tag x : t.getList("nodes", Tag.TAG_COMPOUND)) {
            CompoundTag c = (CompoundTag) x;
            List<Hazard> hz = new ArrayList<>();
            for (String id : strings(c.getList("hazards", Tag.TAG_STRING))) { Hazard h = Hazard.byId(id); if (h != null) hz.add(h); }
            nodes.add(new Node(NodeType.valueOf(c.getString("type")), c.getString("biome"), c.getInt("astral"), List.copyOf(hz)));
        }
        return new Quest(t.getInt("slot"), t.getString("dim"), t.contains("structure") ? t.getString("structure") : null, t.getString("biome"),
            t.getInt("tier"), List.copyOf(nodes), t.getLong("ticks"), t.contains("legs") ? t.getInt("legs") : 1,
            t.contains("travel") ? t.getLong("travel") : t.getLong("ticks") / 4, !t.contains("near") || t.getBoolean("near"),
            t.getInt("route"));  /* a quest saved before routes has none: route 0 */
    }

    public static CompoundTag member(Member m) {
        CompoundTag t = new CompoundTag();
        t.putUUID("id", m.id()); t.putString("name", m.name()); t.putInt("stage", m.stage()); t.putFloat("health", m.health());
        t.putFloat("max", m.maxHealth()); t.putIntArray("ranks", m.ranks()); t.put("traits", strings(m.traits()));
        t.putInt("astral", m.astral()); t.putInt("astral2", m.astral2()); t.putInt("barding", m.barding() == null ? -1 : m.barding().ordinal());
        t.putInt("dur", m.durability()); t.putInt("maxDur", m.maxDurability());
        return t;
    }

    public static Member member(CompoundTag t) {
        int b = t.getInt("barding");
        return new Member(t.getUUID("id"), t.getString("name"), t.getInt("stage"), t.getFloat("health"), t.getFloat("max"), t.getIntArray("ranks"),
            strings(t.getList("traits", Tag.TAG_STRING)), t.getInt("astral"), t.getInt("astral2"), b < 0 ? null : Barding.values()[b],
            t.getInt("dur"), t.getInt("maxDur"));
    }

    public static CompoundTag timeline(Timeline tl) {
        CompoundTag t = new CompoundTag();
        ListTag steps = new ListTag();
        for (Step s : tl.steps()) {
            CompoundTag c = new CompoundTag();
            c.putInt("node", s.node()); c.putLong("at", s.at()); c.putBoolean("cleared", s.cleared());
            c.putInt("astral", s.astral()); c.putByteArray("home", bytes(s.home())); c.putInt("rolls", s.bonusRolls());
            c.put("damage", floats(s.damage())); c.putIntArray("wear", s.wear());
            ListTag ev = new ListTag();
            for (Event e : s.events()) {
                CompoundTag x = new CompoundTag();
                x.putString("kind", e.kind().name()); x.putInt("member", e.member());
                if (e.hazard() != null) x.putString("hazard", e.hazard().id());
                if (e.trait() != null) x.putString("trait", e.trait());
                ev.add(x);
            }
            c.put("events", ev);
            steps.add(c);
        }
        t.put("steps", steps);
        t.putBoolean("success", tl.success()); t.putLong("back", tl.returnAt());
        t.put("health", floats(tl.health())); t.putIntArray("dur", tl.durability());
        t.putByteArray("broke", bytes(tl.broke())); t.putByteArray("ko", bytes(tl.knockedOut()));
        return t;
    }

    public static Timeline timeline(CompoundTag t) {
        List<Step> steps = new ArrayList<>();
        for (Tag x : t.getList("steps", Tag.TAG_COMPOUND)) {
            CompoundTag c = (CompoundTag) x;
            List<Event> ev = new ArrayList<>();
            for (Tag y : c.getList("events", Tag.TAG_COMPOUND)) {
                CompoundTag e = (CompoundTag) y;
                ev.add(new Event(Kind.valueOf(e.getString("kind")), e.getInt("member"), e.contains("hazard") ? Hazard.byId(e.getString("hazard")) : null,
                    e.contains("trait") ? e.getString("trait") : null));
            }
            steps.add(new Step(c.getInt("node"), c.getLong("at"), c.getBoolean("cleared"), c.getInt("astral"), bools(c.getByteArray("home")),
                floats(c.getList("damage", Tag.TAG_FLOAT)), c.getIntArray("wear"), c.getInt("rolls"), List.copyOf(ev)));
        }
        return new Timeline(List.copyOf(steps), t.getBoolean("success"), t.getLong("back"), floats(t.getList("health", Tag.TAG_FLOAT)),
            t.getIntArray("dur"), bools(t.getByteArray("broke")), bools(t.getByteArray("ko")));
    }

    static ListTag floats(float[] a) { ListTag t = new ListTag(); for (float f : a) t.add(net.minecraft.nbt.FloatTag.valueOf(f)); return t; }

    static float[] floats(ListTag t) { float[] a = new float[t.size()]; for (int i = 0; i < a.length; i++) a[i] = t.getFloat(i); return a; }

    static byte[] bytes(boolean[] a) { byte[] b = new byte[a.length]; for (int i = 0; i < a.length; i++) b[i] = (byte) (a[i] ? 1 : 0); return b; }

    static boolean[] bools(byte[] b) { boolean[] a = new boolean[b.length]; for (int i = 0; i < a.length; i++) a[i] = b[i] != 0; return a; }

    public static ListTag items(List<ItemStack> l, HolderLookup.Provider reg) {
        ListTag t = new ListTag();
        for (ItemStack s : l) if (!s.isEmpty()) t.add(s.save(reg));
        return t;
    }

    public static List<ItemStack> items(ListTag t, HolderLookup.Provider reg) {
        List<ItemStack> l = new ArrayList<>();
        for (Tag x : t) ItemStack.parse(reg, x).ifPresent(l::add);  /* an item of a removed mod is dropped, the rest kept */
        return l;
    }
}
