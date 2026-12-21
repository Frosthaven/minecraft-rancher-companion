package dev.frosthaven.ranchercompanion.client;

import dev.frosthaven.ranchercompanion.adventure.AdventureData;
import dev.frosthaven.ranchercompanion.adventure.Hazard;
import dev.frosthaven.ranchercompanion.adventure.QuestGen;
import dev.frosthaven.ranchercompanion.adventure.Route;
import dev.frosthaven.ranchercompanion.item.Barding;
import dev.frosthaven.ranchercompanion.item.DrekkiItems;
import dev.frosthaven.ranchercompanion.look.Astral;
import dev.frosthaven.ranchercompanion.ranch.Ranch;
import dev.frosthaven.ranchercompanion.ranch.Roster;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.GlobalPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;

/**
 * The adventure board self test's server side (SelfTestBoard): the drekki at the hatchery (records, as a ranch of
 * Mature drekki left there would be), the hand-built quests that make the shown cases certain (a knock-out and a broken
 * barding, a turned-back party), and the captions file the screenshots go with.
 */
final class SelfTestBoardKit {
    private SelfTestBoardKit() {}

    /** the drekki by name, filled on the server thread */
    static final Map<String, UUID> IDS = new java.util.concurrent.ConcurrentHashMap<>();
    /** the forced quests' slots: the tier 1 near, the tier 3 far, the knock-out, the turned-back, the recall */
    static final int NEAR = QuestGen.FORCED + 40, FAR = NEAR + 1, KO = NEAR + 2, FAIL = NEAR + 3, RECALL = NEAR + 4;

    private static final int D = 0, C = 1, B = 2, A = 3, S = 4;

    /** a drekki record at the hatchery (where HOME, or WORK at a job): line, both eyes, ranks, traits, health, barding and its damage share */
    static void drekki(MinecraftServer s, ServerPlayer p, GlobalPos home, String name, int stage, int line, int astral, int astral2, int[] ranks,
                       List<String> traits, float health, Barding barding, float worn, int hat, boolean work) {
        CompoundTag save = new CompoundTag();
        save.putInt("Stage", stage); save.putInt("Line", line); save.putInt("Astral", astral); save.putInt("Astral2", astral2);
        save.putFloat("Health", health); save.putInt("Hat", hat); save.putInt("Dye", -1); save.putInt("Dye2", -1);
        CompoundTag life = new CompoundTag();
        life.putIntArray("ranks", ranks);
        ListTag tl = new ListTag(); for (String id : traits) tl.add(StringTag.valueOf(id)); life.put("traits", tl);
        save.put("Life", life);
        save.putString("CustomName", Component.Serializer.toJson(Component.literal(name), s.registryAccess()));
        if (barding != null) {
            ItemStack b = new ItemStack(DrekkiItems.BARDING.get(barding).get());
            b.setDamageValue(Math.min(b.getMaxDamage() - 1, Math.round(b.getMaxDamage() * worn)));
            save.put("BardingItem", b.save(s.registryAccess()));
            save.putInt("Barding", barding.gearIndex());
        }
        UUID id = UUID.nameUUIDFromBytes(("selftest-board-" + name).getBytes(StandardCharsets.UTF_8));
        Roster r = Ranch.roster(s);
        if (r.get(id) != null) r.remove(id);
        Roster.Entry e = r.add(id, p.getUUID(), save, work ? Roster.Where.WORK : Roster.Where.HOME, home);
        if (work) e.role = 1;
        IDS.put(name, id);
    }

    /** the ranch: four for the main party (each counters some hazards, two at home under the sun), two weak ones, a strong
     *  one, two for the recall, one at a job, one Fledgling */
    static void ranch(MinecraftServer s, ServerPlayer p, GlobalPos h) {
        drekki(s, p, h, "Bramble", 3, 2, Astral.SOLAR, Astral.SOLAR, new int[]{A, B, B, C}, List.of("duck_cover", "web_cutter"), 60, Barding.IRON, 0.2f, 3, false);
        drekki(s, p, h, "Cinder", 3, 9, Astral.UNDERWORLD, Astral.SOLAR, new int[]{B, A, B, B}, List.of("stamp_out", "lava_walker"), 60, Barding.LEATHER, 0.4f, 0, false);
        drekki(s, p, h, "Moss", 3, 21, Astral.LUNAR, Astral.LUNAR, new int[]{B, B, A, B}, List.of("natural_repellant", "balm_salve"), 60, null, 0, 5, false);
        drekki(s, p, h, "Pebble", 3, 30, Astral.DEEP, Astral.AERO, new int[]{C, B, B, A}, List.of("night_watch", "soft_landing"), 60, Barding.STONE, 0.1f, 0, false);
        drekki(s, p, h, "Wisp", 3, 13, Astral.LUNAR, Astral.LUNAR, new int[]{D, C, C, C}, List.of(), 3, Barding.IRON, 0.99f, 0, false);
        drekki(s, p, h, "Thistle", 3, 17, Astral.SOLAR, Astral.SOLAR, new int[]{S, A, A, A}, List.of("stamp_out", "lava_walker", "hearty"), 80, Barding.DIAMOND, 0, 7, false);
        drekki(s, p, h, "Sorrel", 3, 5, Astral.AERO, Astral.AERO, new int[]{D, D, C, C}, List.of(), 4, null, 0, 0, false);
        drekki(s, p, h, "Juniper", 3, 25, Astral.END, Astral.LUNAR, new int[]{B, B, B, B}, List.of("open_road"), 60, Barding.GOLD, 0.3f, 2, false);
        drekki(s, p, h, "Fennel", 3, 33, Astral.SOLAR, Astral.DEEP, new int[]{B, C, A, B}, List.of("four_winds"), 60, null, 0, 0, false);
        drekki(s, p, h, "Sentry", 3, 1, Astral.SOLAR, Astral.SOLAR, new int[]{A, A, B, B}, List.of("predators_eye"), 60, Barding.IRON, 0, 0, true);
        drekki(s, p, h, "Ember", 2, 10, Astral.UNDERWORLD, Astral.UNDERWORLD, new int[]{B, B, B, B}, List.of(), 30, null, 0, 0, false);
    }

    static Route.Node node(Route.NodeType t, String biome, int astral, Hazard... hz) { return new Route.Node(t, biome, astral, List.of(hz)); }

    /** a hand-built quest's three routes at the configured times (QuestGen) on the book (one forced entry per route): each route's time is the base time
     *  times its share (Tuning.ROUTE_TIME), its first stop the one leg */
    @SafeVarargs
    static void three(AdventureData.Book b, int slot, String structure, String biome, int tier, boolean near, long ticks, long travel, List<Route.Node>... routes) {
        for (int r = 0; r < routes.length; r++) {
            var st = Route.Style.of(r);
            long tr = dev.frosthaven.ranchercompanion.adventure.Tuning.routeTime(travel, st), all = tr + dev.frosthaven.ranchercompanion.adventure.Tuning.routeTime(ticks - travel, st);
            b.forced.add(new Route.Quest(slot, "minecraft:overworld", structure, biome, tier, routes[r], all, near ? 1 : 2, tr, near, r));
        }
    }

    /** what earlier runs left near the board: their hatcheries (the link test's second one, the old main ones), so the new
     *  board links to this run's hatchery; every run on the same world starts the same */
    static void clearOldSites(ServerPlayer p, GlobalPos keep, net.minecraft.core.BlockPos board) {
        var sites = dev.frosthaven.ranchercompanion.ranch.Hatcheries.get(p.server);
        int n = 0;
        for (var site : List.copyOf(sites.all())) {
            if (site.pos.equals(keep) || !p.getUUID().equals(site.owner) || !site.pos.dimension().equals(p.serverLevel().dimension()) || site.pos.pos().distSqr(board) > 160 * 160) continue;
            p.serverLevel().setBlock(site.pos.pos(), net.minecraft.world.level.block.Blocks.AIR.defaultBlockState(), 3);
            sites.remove(site.pos);
            n++;
        }
        dev.frosthaven.ranchercompanion.RancherCompanion.LOG.info("[selftest] board setup: {} old hatcheries removed", n);
    }

    /** the hand-built quests on the board's book (old ones of this test gone first) */
    static void quests(MinecraftServer s, ServerPlayer p, GlobalPos h) {
        AdventureData.Book b = AdventureData.get(s).book(p.getUUID(), h);
        b.forced.removeIf(q -> q.slot() >= NEAR);
        b.parties.clear();
        b.taken.clear();  /* the day is the same each run (time set 1000): last run's sends must not hide quests */
        int SF = Route.SURFACE;
        var T = Route.NodeType.TRAVEL; var HZ = Route.NodeType.HAZARD; var F = Route.NodeType.FIGHT; var G = Route.NodeType.GATHER; var DS = Route.NodeType.DESTINATION;
        /* the near village: the shortcut fights through the forest, the safe road walks the meadow, the foraging trail
         * gathers and fords a river (deep water: nobody in the main party counters it) */
        Route.Node villageEnd = node(DS, "minecraft:plains", SF, Hazard.FIRE);
        three(b, NEAR, "minecraft:village_plains", "minecraft:plains", 1, true, dev.frosthaven.ranchercompanion.adventure.QuestGen.ticks(1, true), dev.frosthaven.ranchercompanion.adventure.QuestGen.travel(1, true),
            List.of(node(T, "minecraft:plains", SF), node(F, "minecraft:plains", SF, Hazard.WOUNDS, Hazard.CREEPERS), node(HZ, "minecraft:forest", SF, Hazard.AMBUSH, Hazard.WEBS), villageEnd),
            List.of(node(T, "minecraft:plains", SF), node(T, "minecraft:meadow", Astral.AERO), node(G, "minecraft:meadow", Astral.AERO), villageEnd),
            List.of(node(T, "minecraft:plains", SF), node(G, "minecraft:forest", SF), node(HZ, "minecraft:river", SF, Hazard.DEEP_WATER), node(G, "minecraft:meadow", Astral.AERO), villageEnd));
        /* the far ancient city, eight stops on its foraging trail */
        Route.Node cityEnd = node(DS, "minecraft:deep_dark", Astral.DEEP, Hazard.DARKNESS, Hazard.AMBUSH);
        three(b, FAR, "minecraft:ancient_city", "minecraft:deep_dark", 3, false, dev.frosthaven.ranchercompanion.adventure.QuestGen.ticks(3, false), dev.frosthaven.ranchercompanion.adventure.QuestGen.travel(3, false),
            List.of(node(T, "minecraft:taiga", SF, Hazard.LONG_ROAD), node(HZ, "minecraft:snowy_slopes", SF, Hazard.COLD, Hazard.FALLS), node(F, "minecraft:dark_forest", SF, Hazard.WOUNDS, Hazard.AMBUSH),
                node(HZ, "minecraft:dripstone_caves", Astral.DEEP, Hazard.DARKNESS, Hazard.WEBS), node(F, "minecraft:deep_dark", Astral.DEEP, Hazard.WOUNDS), cityEnd),
            List.of(node(T, "minecraft:taiga", SF, Hazard.LONG_ROAD), node(T, "minecraft:plains", SF, Hazard.LONG_ROAD), node(T, "minecraft:dripstone_caves", Astral.DEEP, Hazard.DARKNESS),
                node(F, "minecraft:deep_dark", Astral.DEEP, Hazard.WOUNDS), node(G, "minecraft:lush_caves", Astral.DEEP), cityEnd),
            List.of(node(T, "minecraft:taiga", SF, Hazard.LONG_ROAD), node(HZ, "minecraft:snowy_slopes", SF, Hazard.COLD), node(T, "minecraft:dripstone_caves", Astral.DEEP, Hazard.DARKNESS),
                node(G, "minecraft:lush_caves", Astral.DEEP), node(HZ, "minecraft:lush_caves", Astral.DEEP, Hazard.DEEP_WATER), node(F, "minecraft:deep_dark", Astral.DEEP, Hazard.WOUNDS, Hazard.DARKNESS),
                node(G, "minecraft:deep_dark", Astral.DEEP, Hazard.WEBS), cityEnd));
        /* the knock-out, the turned-back and the recall: the case is the shortcut; the other two routes for the rows */
        Route.Node pyramid = node(DS, "minecraft:desert", SF, Hazard.LAVA);
        three(b, KO, "minecraft:desert_pyramid", "minecraft:desert", 2, true, dev.frosthaven.ranchercompanion.adventure.QuestGen.ticks(2, true), dev.frosthaven.ranchercompanion.adventure.QuestGen.travel(2, true),
            List.of(node(HZ, "minecraft:desert", SF, Hazard.CREEPERS, Hazard.AMBUSH, Hazard.WEBS, Hazard.WOUNDS), node(F, "minecraft:desert", SF), pyramid),
            List.of(node(T, "minecraft:desert", SF), node(F, "minecraft:desert", SF, Hazard.WOUNDS), pyramid),
            List.of(node(G, "minecraft:desert", SF), node(F, "minecraft:desert", SF, Hazard.WOUNDS), node(G, "minecraft:desert", SF), pyramid));
        Route.Node hold = node(DS, "minecraft:plains", SF, Hazard.VOID);
        three(b, FAIL, "minecraft:stronghold", "minecraft:plains", 3, true, dev.frosthaven.ranchercompanion.adventure.QuestGen.ticks(3, true), dev.frosthaven.ranchercompanion.adventure.QuestGen.travel(3, true),
            List.of(node(F, "minecraft:plains", SF, Hazard.CREEPERS, Hazard.AMBUSH), node(F, "minecraft:plains", SF), hold),
            List.of(node(T, "minecraft:plains", SF), node(F, "minecraft:plains", SF), hold),
            List.of(node(G, "minecraft:plains", SF), node(F, "minecraft:plains", SF), node(G, "minecraft:plains", SF), hold));
        Route.Node outpost = node(DS, "minecraft:savanna", SF);
        three(b, RECALL, "minecraft:pillager_outpost", "minecraft:savanna", 1, true, dev.frosthaven.ranchercompanion.adventure.QuestGen.ticks(1, true), dev.frosthaven.ranchercompanion.adventure.QuestGen.travel(1, true),
            List.of(node(T, "minecraft:savanna", SF), node(F, "minecraft:savanna", SF, Hazard.AMBUSH), outpost),
            List.of(node(T, "minecraft:savanna", SF), node(T, "minecraft:savanna", SF), outpost),
            List.of(node(T, "minecraft:savanna", SF), node(G, "minecraft:savanna", SF), node(G, "minecraft:savanna", SF), outpost));
        AdventureData.get(s).setDirty();
        dev.frosthaven.ranchercompanion.adventure.Adventures.onChanged.accept(s, p.getUUID());
    }

    /** the screenshots' captions, in order: step name, title, caption, section */
    static final List<String[]> CAPTIONS = new ArrayList<>();

    static void caption(String step, String section, String title, String caption) { CAPTIONS.add(new String[]{step, title, caption, section}); }

    /** run/board_captions.json: the steps' captions (the run script maps each step to its screenshot) */
    static void writeCaptions() {
        StringBuilder b = new StringBuilder("[\n");
        for (int i = 0; i < CAPTIONS.size(); i++) {
            String[] c = CAPTIONS.get(i);
            b.append("  {\"step\": ").append(q(c[0])).append(", \"title\": ").append(q(c[1])).append(", \"caption\": ").append(q(c[2]))
                .append(", \"section\": ").append(q(c[3])).append(i < CAPTIONS.size() - 1 ? "},\n" : "}\n");
        }
        b.append("]\n");
        try { Files.writeString(Path.of("board_captions.json"), b.toString()); }
        catch (java.io.IOException e) { dev.frosthaven.ranchercompanion.RancherCompanion.LOG.warn("[selftest] captions not written", e); }
    }

    private static String q(String s) { return "\"" + s.replace("\\", "\\\\").replace("\"", "\\\"") + "\""; }

    /** the drekki's ids in the board's picker order are found there; this one by name */
    static UUID id(String name) { return IDS.get(name); }
}
