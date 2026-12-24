/*
 * FloatClient-nextgen - A free auxiliary mod for Minecraft Java Edition.
 * Copyright (C) 2026  FloatingPoint-MC
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU Affero General Public License as
 * published by the Free Software Foundation, either version 3 of the
 * License, or (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU Affero General Public License for more details.
 *
 * You should have received a copy of the GNU Affero General Public License
 * along with this program.  If not, see <https://www.gnu.org/licenses/>.
 */

package io.github.floatingpointmc.client.nextgen.ui.font;

import io.github.floatingpointmc.client.nextgen.ui.shader.state.impl.TextRenderState;
import net.minecraft.client.gui.GuiGraphicsExtractor;

import java.text.BreakIterator;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** Fixed-size text. Measurement and drawing share the exact same shaped lines. */
public final class WrappedText {
    private record Key(Font font, String text, float size, float width) {}
    private static final Map<Key, WrappedText> CACHE = GuiTextLayout.bounded(256);
    private final List<GuiTextLayout> lines = new ArrayList<>(1);
    private float width, height;

    static void clear() { CACHE.clear(); }

    public static WrappedText of(Font font, String text, float size, float maxWidth) {
        return CACHE.computeIfAbsent(new Key(font, text, size, maxWidth), WrappedText::new);
    }

    private WrappedText(Key key) {
        if (key.text.indexOf('\n') < 0) wrap(key, key.text);
        else for (String line : key.text.split("\n", -1)) wrap(key, line);
    }

    private void wrap(Key key, String text) {
        GuiTextLayout whole = key.font.layout(text, key.size);
        if (whole.width() <= key.width) {
            add(whole);
            return;
        }
        BreakIterator words = BreakIterator.getLineInstance(Locale.ROOT);
        BreakIterator clusters = BreakIterator.getCharacterInstance(Locale.ROOT);
        words.setText(text);
        clusters.setText(text);
        for (int start = 0; start < text.length();) {
            int end = clusters.following(start);
            // Keep a word intact when possible. Fall back to grapheme boundaries
            // for unbroken identifiers, decimal ranges and localized text.
            for (int next = clusters.next(); next != BreakIterator.DONE; next = clusters.next()) {
                if (key.font.width(text.substring(start, next).stripTrailing(), key.size) > key.width) break;
                end = next;
            }
            if (end < text.length() && !words.isBoundary(end)) {
                int boundary = words.preceding(end);
                if (boundary > start) end = boundary;
            }
            add(key.font.layout(text.substring(start, end).stripTrailing(), key.size));
            start = end;
        }
    }

    private void add(GuiTextLayout line) {
        lines.add(line);
        width = Math.max(width, line.width());
        height += line.height();
    }

    public float width() { return width; }
    public float height() { return height; }
    public boolean multiline() { return lines.size() > 1; }

    public void draw(GuiGraphicsExtractor graphics, float left, float top, int color) {
        draw(graphics, left, top, color, false);
    }

    public void drawRight(GuiGraphicsExtractor graphics, float right, float top, int color) {
        draw(graphics, right, top, color, true, false);
    }

    public void drawRight(GuiGraphicsExtractor graphics, float right, float top, int color, boolean shadow) {
        draw(graphics, right, top, color, true, shadow);
    }

    private void draw(GuiGraphicsExtractor graphics, float x, float top, int color, boolean right) {
        draw(graphics, x, top, color, right, false);
    }

    private void draw(GuiGraphicsExtractor graphics, float x, float top, int color, boolean right, boolean shadow) {
        for (GuiTextLayout line : lines) {
            new TextRenderState(graphics, line, right ? x - line.width() : x, top, color, shadow).submit(graphics);
            top += line.height();
        }
    }
}
