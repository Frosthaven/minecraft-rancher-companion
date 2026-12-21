package dev.frosthaven.ranchercompanion.mail;

/**
 * The mail's numbers and pure rules (spec, Mail), no Minecraft types: delivery time by the courier's Speed rank, the
 * Inbox cap, the 7 real days before unopened mail goes back, and a letter's text.
 */
public final class MailRules {
    private MailRules() {}

    /** a game minute of server ticks */
    public static final long MINUTE = 1200;
    /** the item stacks of a letter saved before 0.13.1 and of an older game's window (its compose slots); a letter shows
     *  at least this many cells */
    public static final int ATTACH = 3;
    /** a letter a player sends holds this many stacks (the compose slots; Shane, 2026-12-21: "Maybe 6 items cap to players") */
    public static final int PLAYER_ATTACH = 6;
    /** a lore sender's letter (a quest's report, a colony's supplies, the Benefactor's, the D.A.G.'s) holds up to this
     *  many: the most a quest brought home, so a report is one letter (more loot: more letters, numbered) */
    public static final int SYSTEM_ATTACH = 27;

    /** the slots a letter keeps for this many stacks: ATTACH at least, at most SYSTEM_ATTACH */
    public static int slots(int stacks) { return Math.max(ATTACH, Math.min(SYSTEM_ATTACH, stacks)); }
    /** a player's Inbox holds at most this many mails (mail in flight to them counts; archived lore does not) */
    public static final int INBOX_CAP = 54;
    /** a player's Sent view keeps at most this many (the oldest empty, read copy goes first) */
    public static final int SENT_CAP = 54;
    /** letters one sender may have waiting unopened with one recipient */
    public static final int UNOPENED_PER_SENDER = 5;
    /** a view sends at most this many letters to a window, newest first (the rest wait their turn) */
    public static final int SYNC_PER_VIEW = 200;
    /** a letter's text, in characters */
    public static final int TEXT_MAX = 256;
    /** unopened mail goes back to its sender after this long, wall-clock */
    public static final long EXPIRE_MS = 7L * 24 * 60 * 60 * 1000;

    /** Speed rank (Ranks: D 0 .. S 4) to minutes on the road: S 1, A 2, B 3, C 4, D 5; distance does not count */
    public static int minutes(int speedRank) { return 5 - Math.max(0, Math.min(4, speedRank)); }

    public static long deliveryTicks(int speedRank) { return minutes(speedRank) * MINUTE; }

    /** the same for a courier this many times as fast (the Open Road: 1.1), to the nearest tick */
    public static long deliveryTicks(int speedRank, double pace) { return Math.round(minutes(speedRank) * MINUTE / pace); }

    /** the minutes as shown: whole at the plain pace ("3"), else to a tenth ("2.7") */
    public static String minutesText(int speedRank, double pace) {
        double m = minutes(speedRank) / pace;
        return Math.abs(m - Math.rint(m)) < 1e-9 ? String.valueOf((long) Math.rint(m)) : String.format(java.util.Locale.ROOT, "%.1f", m);
    }

    /** room for one more mail to a player who has this many */
    public static boolean room(int held) { return held < INBOX_CAP; }

    /** sent at sentMs and still unopened at nowMs: back to its sender */
    public static boolean expired(long sentMs, long nowMs) { return nowMs - sentMs >= EXPIRE_MS; }

    /** s cut to at most this many chars (a pair of surrogates is never split), for a packet's string with a fixed maximum:
     *  writeUtf throws past its maximum, so every string a mail packet writes goes through this first */
    public static String clip(String s, int chars) {
        if (s == null) return "";
        if (s.length() <= chars) return s;
        int end = Math.max(0, chars);
        if (end > 0 && Character.isHighSurrogate(s.charAt(end - 1))) end--;
        return s.substring(0, end);
    }

    /** a letter's text as kept: formatting codes and control characters out, line breaks kept as spaces, trimmed, at most
     *  TEXT_MAX characters (whole code points) */
    public static String clean(String raw) {
        if (raw == null) return "";
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < raw.length(); ) {
            int c = raw.codePointAt(i);
            i += Character.charCount(c);
            if (c == '§') { if (i < raw.length()) i += Character.charCount(raw.codePointAt(i)); continue; }
            if (c == '\n' || c == '\r' || c == '\t') c = ' ';
            if (Character.isISOControl(c)) continue;
            b.appendCodePoint(c);
        }
        String s = b.toString().strip();
        return s.codePointCount(0, s.length()) <= TEXT_MAX ? s : s.substring(0, s.offsetByCodePoints(0, TEXT_MAX));
    }
}
