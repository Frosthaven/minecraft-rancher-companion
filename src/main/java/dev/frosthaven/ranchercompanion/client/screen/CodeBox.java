package dev.frosthaven.ranchercompanion.client.screen;

import dev.frosthaven.ranchercompanion.ranch.Names;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;
import net.minecraft.util.FormattedCharSequence;

/** the field: a "§" goes in with or without Unlocked Typing; a code shows dimmed, the text after it in its style */
final class CodeBox extends EditBox {
    private static final char HOLD = '';

    CodeBox(Font font, int x, int y, int w, int h) {
        super(font, x, y, w, h, Component.translatable("screen.rancher_companion.name"));
        setFormatter(this::format);
    }

    @Override
    public void insertText(String text) {
        if (text.indexOf(Names.CODE) < 0) { super.insertText(text); return; }
        super.insertText(text.replace(Names.CODE, HOLD));  /* the game's filter drops the sign: in under a stand-in */
        int at = getCursorPosition();
        setValue(getValue().replace(HOLD, Names.CODE));
        setCursorPosition(at);
        setHighlightPos(at);
    }

    @Override
    public boolean charTyped(char c, int mods) {
        if (c == Names.CODE && isActive()) { insertText(String.valueOf(c)); return true; }
        return super.charTyped(c, mods);
    }

    /** the shown part of the text from offset `from`: the style the codes before it set, each code dimmed */
    private FormattedCharSequence format(String part, Integer from) {
        String all = getValue();
        Style st = styleAt(all, from);
        return sink -> {
            Style cur = st;
            for (int i = 0; i < part.length(); i++) {
                char c = part.charAt(i);
                int abs = from + i;
                if (c == Names.CODE || abs > 0 && all.charAt(abs - 1) == Names.CODE && ChatFormatting.getByCode(c) != null) {
                    if (c != Names.CODE) cur = apply(cur, ChatFormatting.getByCode(c));
                    if (!sink.accept(abs, Style.EMPTY.withColor(0x6F6650), c)) return false;
                    continue;
                }
                if (!sink.accept(abs, cur, c)) return false;
            }
            return true;
        };
    }

    /** the style the codes before offset `end` set */
    private static Style styleAt(String s, int end) {
        Style st = Style.EMPTY;
        for (int i = 0; i + 1 < Math.min(end, s.length()); i++)
            if (s.charAt(i) == Names.CODE) st = apply(st, ChatFormatting.getByCode(s.charAt(i + 1)));
        return st;
    }

    private static Style apply(Style st, ChatFormatting f) {
        return f == null ? st : f == ChatFormatting.RESET ? Style.EMPTY : f.isColor() ? Style.EMPTY.withColor(f) : st.applyFormat(f);
    }
}
