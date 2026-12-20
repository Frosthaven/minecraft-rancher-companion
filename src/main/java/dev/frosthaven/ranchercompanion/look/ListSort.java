package dev.frosthaven.ranchercompanion.look;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.function.Function;

/**
 * The sort of a drekki list (the sort icons over every drekki list; Shane, 2026-12-20): by name, by coat or by the status
 * line, each ascending or descending. Pure: rows come in with the text they show. Name: case ignored, formatting codes
 * stripped. Coat and Status: that text, then the name. Descending turns only the key round; rows with equal keys keep the
 * order they came in (the server's A to Z by name, then id), so every sort is stable.
 */
public final class ListSort {
    private ListSort() {}

    public enum Key { NAME, COAT, STATUS }

    /** a list's sort: its key and direction */
    public record State(Key key, boolean descending) {
        /** a list never sorted: the server's own order, which is name A to Z */
        public static final State DEFAULT = new State(Key.NAME, false);

        /** a click on an icon: another key sorts ascending by it; the active key turns round */
        public State click(Key k) { return k == key ? new State(k, !descending) : new State(k, false); }

        public String write() { return key.name().toLowerCase(Locale.ROOT) + ":" + (descending ? "desc" : "asc"); }

        /** a stored value back; DEFAULT for anything it cannot read */
        public static State read(String s) {
            if (s == null) return DEFAULT;
            int c = s.indexOf(':');
            if (c < 0) return DEFAULT;
            try { return new State(Key.valueOf(s.substring(0, c).toUpperCase(Locale.ROOT)), s.substring(c + 1).equals("desc")); }
            catch (IllegalArgumentException e) { return DEFAULT; }
        }
    }

    /** the text of a row as the sort reads it: formatting codes ("§" and the next character) out, lower case */
    public static String plain(String s) {
        if (s == null) return "";
        StringBuilder b = new StringBuilder(s.length());
        for (int i = 0; i < s.length(); i++) {
            char ch = s.charAt(i);
            if (ch == '§') { i++; continue; }
            b.append(ch);
        }
        return b.toString().toLowerCase(Locale.ROOT);
    }

    /** the rows in the sort's order, a new list; name, coat and status give each row's shown text */
    public static <T> List<T> sort(List<T> rows, State st, Function<T, String> name, Function<T, String> coat, Function<T, String> status) {
        Comparator<T> byName = Comparator.comparing(r -> plain(name.apply(r)));
        Comparator<T> key = switch (st.key()) {
            case NAME -> byName;
            case COAT -> Comparator.comparing(r -> plain(coat.apply(r)));
            case STATUS -> Comparator.comparing(r -> plain(status.apply(r)));
        };
        if (st.descending()) key = key.reversed();
        if (st.key() != Key.NAME) key = key.thenComparing(byName);
        List<T> out = new ArrayList<>(rows);
        out.sort(key);  /* List.sort is stable: equal rows keep the order they came in */
        return out;
    }
}
