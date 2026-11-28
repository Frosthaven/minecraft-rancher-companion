package dev.frosthaven.ranchercompanion.ranch;

import java.util.Optional;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;
import net.minecraft.network.chat.TextColor;
import net.minecraft.util.StringUtil;

/**
 * Names typed with formatting codes (spec, Checkout: names on the hatchery screen; Shane, 2026-11-28): the name popup
 * writes the game's codes ("§c" red, "§l" bold, "§r" plain), as an anvil with Easy Anvils does, and the
 * server keeps the name as styled text, so it shows in its colors on the roster, the picker, the name tag and in chat.
 * Both sides use it: the server to make the name, the popup for its preview and to edit a styled name again.
 */
public final class Names {
    private Names() {}

    /** the most characters a name shows, and the most it may hold with its codes */
    public static final int MAX = 32, MAX_RAW = 96;
    public static final char CODE = '§';

    /** the codes as typed to styled text: a color clears bold and the rest (as the game's own codes do), plain clears
     *  all; an unknown code is dropped with its sign, as the game hides it, other characters as chat allows them, at most {@link #MAX} shown. Spaces
     *  at either end go. Null when nothing shows */
    public static MutableComponent parse(String raw) {
        if (raw == null) return null;
        String s = raw.length() > MAX_RAW ? raw.substring(0, MAX_RAW) : raw;
        MutableComponent out = Component.empty();
        Style st = Style.EMPTY;
        StringBuilder run = new StringBuilder();
        int shown = 0;
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c == CODE) {
                ChatFormatting f = i + 1 < s.length() ? ChatFormatting.getByCode(s.charAt(i + 1)) : null;
                if (f != null) {
                    if (run.length() > 0) { out.append(Component.literal(run.toString()).withStyle(st)); run.setLength(0); }
                    st = f == ChatFormatting.RESET ? Style.EMPTY : f.isColor() ? Style.EMPTY.withColor(f) : st.applyFormat(f);
                }
                i++;  /* the character after the sign goes either way, as the game shows such text */
                continue;
            }
            if (!StringUtil.isAllowedChatCharacter(c) || shown >= MAX) continue;
            run.append(c);
            shown++;
        }
        if (run.length() > 0) out.append(Component.literal(run.toString()).withStyle(st));
        return trim(out);
    }

    /** the same text without its outer spaces (each part keeps its style) */
    private static MutableComponent trim(MutableComponent c) {
        String all = c.getString(), core = all.strip();
        if (core.isEmpty()) return null;
        int from = all.indexOf(core), to = from + core.length(), at = 0;
        MutableComponent out = Component.empty();
        for (Component part : c.getSiblings()) {
            String t = part.getString();
            int a = Math.max(from, at), b = Math.min(to, at + t.length());
            if (a < b) out.append(Component.literal(t.substring(a - at, b - at)).withStyle(part.getStyle()));
            at += t.length();
        }
        return out;
    }

    /** a styled name as codes again, to edit it: each change of style starts with plain, then its color and formats */
    public static String legacy(Component c) {
        if (c == null) return "";
        StringBuilder b = new StringBuilder();
        Style[] last = {Style.EMPTY};
        c.visit((style, text) -> {
            if (text.isEmpty()) return Optional.empty();
            if (!style.equals(last[0])) { b.append(codes(style, !last[0].isEmpty())); last[0] = style; }
            b.append(text);
            return Optional.empty();
        }, Style.EMPTY);
        return b.toString();
    }

    private static String codes(Style s, boolean reset) {
        StringBuilder b = new StringBuilder();
        ChatFormatting color = named(s.getColor());
        if (color != null) b.append(CODE).append(color.getChar());
        else if (reset) b.append(CODE).append(ChatFormatting.RESET.getChar());
        if (s.isBold()) b.append(CODE).append(ChatFormatting.BOLD.getChar());
        if (s.isItalic()) b.append(CODE).append(ChatFormatting.ITALIC.getChar());
        if (s.isUnderlined()) b.append(CODE).append(ChatFormatting.UNDERLINE.getChar());
        if (s.isStrikethrough()) b.append(CODE).append(ChatFormatting.STRIKETHROUGH.getChar());
        if (s.isObfuscated()) b.append(CODE).append(ChatFormatting.OBFUSCATED.getChar());
        return b.toString();
    }

    /** the game's named color of this text color, or null (none, or a color no code names) */
    private static ChatFormatting named(TextColor c) {
        if (c == null) return null;
        for (ChatFormatting f : ChatFormatting.values()) if (f.isColor() && f.getColor() != null && f.getColor() == c.getValue()) return f;
        return null;
    }
}
