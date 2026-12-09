package dev.frosthaven.ranchercompanion.look;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Player name suggestions for a name field (the Lend popup, the mail's To; 0.11.2): as chat suggests names. Case does not
 * count. Names that start with the typed text come first, then names that hold it elsewhere; each group A to Z. A name
 * shows once (the first spelling wins). Empty text: every name.
 */
public final class NameMatch {
    private NameMatch() {}

    public static List<String> suggest(Collection<String> names, String typed, int max) {
        String q = typed == null ? "" : typed.trim().toLowerCase(Locale.ROOT);
        List<String> starts = new ArrayList<>(), holds = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        for (String n : names) {
            if (n == null || n.isEmpty()) continue;
            String low = n.toLowerCase(Locale.ROOT);
            if (!seen.add(low)) continue;
            if (low.startsWith(q)) starts.add(n);
            else if (low.contains(q)) holds.add(n);
        }
        starts.sort(String.CASE_INSENSITIVE_ORDER);
        holds.sort(String.CASE_INSENSITIVE_ORDER);
        starts.addAll(holds);
        return starts.size() > max ? List.copyOf(starts.subList(0, max)) : starts;
    }
}
