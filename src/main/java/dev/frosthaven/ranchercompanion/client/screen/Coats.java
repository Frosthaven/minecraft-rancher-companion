package dev.frosthaven.ranchercompanion.client.screen;

import dev.frosthaven.ranchercompanion.look.Lineage;
import dev.frosthaven.ranchercompanion.net.RowCoats;
import java.util.LinkedHashMap;
import java.util.UUID;

/** Client: the coats RowCoats sent, by drekki id (the MineColonies lists' Coat sort); the last 2048 kept */
public final class Coats {
    private Coats() {}

    private static final int CAP = 2048;
    private static final LinkedHashMap<UUID, Integer> LINES = new LinkedHashMap<>(64, 0.75f, true);

    public static void accept(RowCoats m) {
        for (RowCoats.Row r : m.rows()) LINES.put(r.id(), r.line());
        while (LINES.size() > CAP) LINES.remove(LINES.keySet().iterator().next());
    }

    /** a drekki's coat name, as the hatchery's lists show it; "" when the server sent none (a game before RowCoats) */
    public static String name(UUID id) {
        Integer line = id == null ? null : LINES.get(id);
        return line == null ? "" : Lineage.of(line).name();
    }
}
