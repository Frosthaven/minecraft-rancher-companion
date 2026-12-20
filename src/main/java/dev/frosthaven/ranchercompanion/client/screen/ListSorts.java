package dev.frosthaven.ranchercompanion.client.screen;

import dev.frosthaven.ranchercompanion.look.ListSort;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.core.GlobalPos;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Client: each drekki list's sort, remembered per player on this game, per list kind and per hatchery (Shane, 2026-12-20:
 * "sort order should be remembered for each hatchery"). Kept in {@code rancher_companion/list_sorts.txt} in the game
 * folder, one line per list: {@code <world>|<dimension>|<x,y,z>|<kind>} TAB {@code name:asc}. Only a list the player sorted
 * has a line; the least recently used lines past {@link #CAP} are dropped, so broken or moved hatcheries do not pile up.
 * Nothing goes to the server: other players' lists are not touched.
 */
public final class ListSorts {
    private ListSorts() {}

    static final Logger LOG = LoggerFactory.getLogger("rancher_companion/list_sorts");
    /** the most lists remembered */
    static final int CAP = 256;
    /** the list kinds: a hatchery's roster, its breeding pick list */
    public static final String ROSTER = "roster", BREED = "breed";

    /** access order: the last read or set is last, the first goes past the cap */
    private static LinkedHashMap<String, String> sorts;

    /** the key of a list at a place (null: No hatchery, one key per world) */
    public static String key(GlobalPos at, String kind) {
        String place = at == null ? "none" : at.dimension().location() + "|" + at.pos().getX() + "," + at.pos().getY() + "," + at.pos().getZ();
        return world() + "|" + place + "|" + kind;
    }

    /** this world: the server's address, or the save folder's name in single player */
    static String world() {
        Minecraft mc = Minecraft.getInstance();
        var sp = mc.getSingleplayerServer();
        if (sp != null) {
            Path root = sp.getWorldPath(net.minecraft.world.level.storage.LevelResource.ROOT).toAbsolutePath().normalize();
            return "sp:" + root.getFileName();
        }
        var server = mc.getCurrentServer();
        return server != null ? "mp:" + server.ip : "unknown";
    }

    public static ListSort.State get(String key) {
        String v = load().get(key);
        return v == null ? ListSort.State.DEFAULT : ListSort.State.read(v);
    }

    public static void set(String key, ListSort.State st) {
        LinkedHashMap<String, String> m = load();
        m.put(key, st.write());
        while (m.size() > CAP) m.remove(m.keySet().iterator().next());
        save(m);
    }

    /** the self test: this world's lists forgotten (a fresh start), or the file read again as a new game would */
    public static void forgetWorld() { String w = world() + "|"; LinkedHashMap<String, String> m = load(); m.keySet().removeIf(k -> k.startsWith(w)); save(m); }

    public static void reloadForTest() { sorts = null; }

    private static Path file() { return Minecraft.getInstance().gameDirectory.toPath().resolve("rancher_companion").resolve("list_sorts.txt"); }

    private static LinkedHashMap<String, String> load() {
        if (sorts != null) return sorts;
        sorts = new LinkedHashMap<>(16, 0.75f, true);
        Path f = file();
        if (!Files.exists(f)) return sorts;
        try {
            for (String line : Files.readAllLines(f, StandardCharsets.UTF_8)) {
                int t = line.indexOf('\t');
                if (t > 0) sorts.put(line.substring(0, t), line.substring(t + 1));
            }
        } catch (IOException e) {
            LOG.warn("[list sorts] could not read {}: {}", f, e.toString());
        }
        return sorts;
    }

    private static void save(Map<String, String> m) {
        Path f = file();
        List<String> lines = new ArrayList<>(m.size());
        m.forEach((k, v) -> lines.add(k + "\t" + v));
        try {
            Files.createDirectories(f.getParent());
            Files.write(f, lines, StandardCharsets.UTF_8);
        } catch (IOException e) {
            LOG.warn("[list sorts] could not write {}: {}", f, e.toString());
        }
    }
}
