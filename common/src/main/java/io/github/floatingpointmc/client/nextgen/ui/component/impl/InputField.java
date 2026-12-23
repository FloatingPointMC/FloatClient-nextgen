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

package io.github.floatingpointmc.client.nextgen.ui.component.impl;

import io.github.floatingpointmc.client.nextgen.language.LanguageManager;
import io.github.floatingpointmc.client.nextgen.ui.clickui.Colors;
import io.github.floatingpointmc.client.nextgen.ui.component.FloatComponent;
import io.github.floatingpointmc.client.nextgen.ui.component.GlassStyle;
import io.github.floatingpointmc.client.nextgen.ui.font.FontRegistry;
import io.github.floatingpointmc.client.nextgen.util.render.RenderUtil;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Util;
import org.jetbrains.annotations.NotNull;

import java.util.function.Predicate;

/** Vanilla editing and text-input focus, with panel-local hit testing and Geist metrics. */
public final class InputField extends EditBox implements FloatComponent {
    private static final int PADDING = 10;
    private static final float SIZE = 7;
    private final String placeholder;
    private final Predicate<String> accepts;
    private final int limit;
    private Runnable onRejected = () -> {};
    private int anchor;
    private int scroll;
    private long blinkStart;

    public InputField(String placeholder, int width, int height, int limit, Predicate<String> accepts) {
        super(Minecraft.getInstance().font, width, height, Component.literal(LanguageManager.get(placeholder)));
        this.placeholder = placeholder;
        this.accepts = accepts;
        this.limit = limit;
        setMaxLength(limit);
        setBordered(false);
    }

    public void setOnRejected(@NotNull Runnable onRejected) {
        this.onRejected = onRejected;
    }

    @Override
    public void insertText(@NotNull String text) {
        int length = getValue().length() - getHighlighted().length() + text.length();
        if (length > limit || (!text.isEmpty() && !accepts.test(text))) {
            onRejected.run();
            return;
        }
        super.insertText(text);
    }

    @Override
    public void setHighlightPos(int position) {
        super.setHighlightPos(position);
        anchor = Math.clamp(position, 0, getValue().length());
    }

    @Override
    public void setCursorPosition(int position) {
        super.setCursorPosition(position);
        blinkStart = Util.getMillis();
    }

    private int offset(int index) {
        return Math.round(FontRegistry.GEIST.width(getValue().substring(0, index), SIZE));
    }

    private int indexAt(double localX) {
        String value = getValue();
        double target = localX - PADDING + scroll;
        int previous = 0;
        for (int i = 0; i < value.length();) {
            int next = value.offsetByCodePoints(i, 1);
            int end = offset(next);
            if (target < (previous + end) * 0.5) return i;
            previous = end;
            i = next;
        }
        return value.length();
    }

    @Override
    public void click(float x, float y, double mouseX, double mouseY) {
        click(x, y, mouseX, mouseY, false);
    }

    public void click(float x, float y, double mouseX, double mouseY, boolean doubleClick) {
        boolean inside = mouseX >= x && mouseX < x + getWidth() && mouseY >= y && mouseY < y + getHeight();
        setFocused(inside);
        if (!inside) return;
        if (doubleClick) {
            moveCursorToEnd(false);
            setHighlightPos(0);
        } else {
            moveCursorTo(indexAt(mouseX - x), false);
        }
    }

    public void drag(float x, double mouseX) {
        if (isFocused()) moveCursorTo(indexAt(mouseX - x), true);
    }

    @Override
    public void draw(@NotNull GuiGraphicsExtractor graphics, int x, int y, int mouseX, int mouseY) {
        int right = x + getWidth();
        int bottom = y + getHeight();
        RenderUtil.drawRoundedRect(graphics, x, y, right, bottom, GlassStyle.CONTROL,
                isFocused() ? 0xC81C1C26 : Colors.INSET);
        if (isFocused()) RenderUtil.drawRoundedOutline(graphics, x, y, right, bottom, GlassStyle.CONTROL, 1.25f, Colors.CLICK_ACTIVE);

        int caret = offset(getCursorPosition());
        int available = Math.max(0, getWidth() - 2 * PADDING - 1);
        scroll = Math.clamp(scroll, Math.max(0, caret - available), caret);
        scroll = Math.min(scroll, Math.max(0, offset(getValue().length()) - available));
        int left = x + PADDING - scroll;
        int textHeight = Math.round(FontRegistry.GEIST.height("Ag", SIZE));
        int top = y + (getHeight() - textHeight) / 2;
        graphics.enableScissor(x + PADDING, y, right - PADDING, bottom);
        if (isFocused() && anchor != getCursorPosition()) {
            int other = offset(Math.min(anchor, getValue().length()));
            graphics.fill(left + Math.min(caret, other), top, left + Math.max(caret, other), top + textHeight, 0x807452CC);
        }
        boolean empty = getValue().isEmpty();
        FontRegistry.GEIST.drawString(graphics, empty ? LanguageManager.get(placeholder) : getValue(),
                SIZE, left, top, empty ? Colors.CLICK_LABEL : Colors.SECONDARY);
        if (isFocused() && (Util.getMillis() - blinkStart) / 500 % 2 == 0) {
            graphics.fill(left + caret, top, left + caret + 1, top + textHeight, 0xFFFFFFFF);
        }
        graphics.disableScissor();
    }
}
