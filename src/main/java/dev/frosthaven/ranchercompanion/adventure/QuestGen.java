package dev.frosthaven.ranchercompanion.adventure;

import dev.frosthaven.ranchercompanion.DrekkiConfig;
import dev.frosthaven.ranchercompanion.adventure.Route.Node;
import dev.frosthaven.ranchercompanion.adventure.Route.Quest;
import java.util.ArrayList;
import java.util.List;
import java.util.SplittableRandom;
import java.util.UUID;
import net.minecraft.core.GlobalPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;

/**
 * A board's quests of the day (spec, "Drekki Adventure Board": quest list): {@code quests_per_day} quests (5 by default,
 * tiers 1, 1, 2, 2, 3) from a seed of the world seed, the owner, the hatchery and the Minecraft day, so every board of
 * that owner and hatchery shows the same list and a restart changes nothing. A taken quest leaves the list until the next
 * day. Forced quests (the debug command) come after, slots 100 and up.
 */
public final class QuestGen {
    private QuestGen() {}

    public static final int FORCED = 100;

    public static long day(MinecraftServer s) { return Math.floorDiv(s.overworld().getDayTime(), 24000L); }

    public static long ticks(int tier) { return Math.round(DrekkiConfig.QUEST_MINUTES[Math.max(1, Math.min(3, tier)) - 1].get() * 60 * 20); }

    static long seed(MinecraftServer s, UUID owner, GlobalPos h, long day, int slot) {
        long x = s.overworld().getSeed();
        x = x * 31 + owner.getMostSignificantBits(); x = x * 31 + owner.getLeastSignificantBits();
        x = x * 31 + h.dimension().location().hashCode(); x = x * 31 + h.pos().asLong();
        x = x * 31 + day; x = x * 31 + slot;
        return new SplittableRandom(x).nextLong();
    }

    /** the quest of one slot of the day, or null when the dimension has nowhere to go */
    public static Quest make(MinecraftServer s, UUID owner, GlobalPos h, long day, int slot) {
        ServerLevel level = s.getLevel(h.dimension());
        if (level == null) return null;
        int tier = RouteGen.DAY_TIERS[slot % RouteGen.DAY_TIERS.length];
        SplittableRandom r = new SplittableRandom(seed(s, owner, h, day, slot));
        Destinations.World w = Destinations.of(level);
        List<String> near = Destinations.near(level, h.pos());
        boolean structure = r.nextInt(10) < 7;
        RouteGen.Destination d = pick(structure ? w.structures() : w.biomes(), tier, near, r);
        if (d == null) d = pick(structure ? w.biomes() : w.structures(), tier, near, r);
        if (d == null) return null;
        List<String> in = new ArrayList<>(d.biomes());
        if (tier == 1) in.retainAll(near);
        String biome = in.get(r.nextInt(in.size()));
        return build(level, slot, tier, d, biome, near, r);
    }

    private static RouteGen.Destination pick(List<RouteGen.Destination> from, int tier, List<String> near, SplittableRandom r) {
        List<RouteGen.Destination> ok = new ArrayList<>();
        for (RouteGen.Destination d : from) if (d.fits(tier) && (tier > 1 || d.biomes().stream().anyMatch(near::contains))) ok.add(d);
        return ok.isEmpty() ? null : ok.get(r.nextInt(ok.size()));
    }

    static Quest build(ServerLevel level, int slot, int tier, RouteGen.Destination d, String biome, List<String> near, SplittableRandom r) {
        Quest q = RouteGen.make(slot, tier, d, biome, b -> Destinations.place(level, b), tier == 1 ? near : List.of(),
            level.dimension().location().toString(), ticks(tier), r);
        Node last = q.last();
        int astral = Destinations.destinationAstral(d.structure(), last.astral());
        if (astral == last.astral()) return q;
        List<Node> nodes = new ArrayList<>(q.nodes());
        nodes.set(nodes.size() - 1, new Node(last.type(), last.biome(), astral, last.hazards()));
        return new Quest(q.slot(), q.dimension(), q.structure(), q.biome(), q.tier(), List.copyOf(nodes), q.ticks());
    }

    /** a forced quest to this structure (or biome) at this tier, null when the dimension has no such place */
    public static Quest forced(MinecraftServer s, GlobalPos h, String target, int tier, int slot, long seed) {
        ServerLevel level = s.getLevel(h.dimension());
        if (level == null) return null;
        Destinations.World w = Destinations.of(level);
        SplittableRandom r = new SplittableRandom(seed);
        for (RouteGen.Destination d : w.structures()) if (d.structure().equals(target))
            return build(level, slot, tier, d, d.biomes().get(r.nextInt(d.biomes().size())), Destinations.near(level, h.pos()), r);
        for (RouteGen.Destination d : w.biomes()) if (d.biomes().get(0).equals(target))
            return build(level, slot, tier, d, target, Destinations.near(level, h.pos()), r);
        return null;
    }

    /** the day's quests not yet taken, then the forced ones; a new day clears the taken list */
    public static List<Quest> available(MinecraftServer s, AdventureData.Book b) {
        long day = day(s);
        AdventureData data = AdventureData.get(s);
        if (b.day != day) { b.day = day; b.taken.clear(); data.setDirty(); }
        List<Quest> out = new ArrayList<>();
        for (int i = 0; i < DrekkiConfig.QUESTS_PER_DAY.get(); i++) {
            if (b.taken.contains(i)) continue;
            Quest q = make(s, b.owner, b.hatchery, day, i);
            if (q != null) out.add(q);
        }
        out.addAll(b.forced);
        return out;
    }

    /** a structure's or biome's shown name: its translation when a mod has one, else words from its id */
    public static Component name(String id, boolean structure) {
        ResourceLocation rl = ResourceLocation.tryParse(id);
        if (rl == null) return Component.literal(id);
        String key = (structure ? "structure." : "biome.") + rl.getNamespace() + "." + rl.getPath().replace('/', '.');
        return Component.translatableWithFallback(key, words(rl.getPath()));
    }

    static String words(String path) {
        String last = path.substring(path.lastIndexOf('/') + 1);
        StringBuilder b = new StringBuilder();
        for (String w : last.split("_")) if (!w.isEmpty()) b.append(b.isEmpty() ? "" : " ").append(Character.toUpperCase(w.charAt(0))).append(w.substring(1));
        return b.toString();
    }
}
