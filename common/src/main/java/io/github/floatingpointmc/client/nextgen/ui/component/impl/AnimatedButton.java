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
import io.github.floatingpointmc.client.nextgen.ui.component.Spring;
import io.github.floatingpointmc.client.nextgen.util.math.MathUtil;
import io.github.floatingpointmc.client.nextgen.util.render.RenderUtil;
import lombok.RequiredArgsConstructor;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import org.jetbrains.annotations.NotNull;

import java.awt.Color;

@RequiredArgsConstructor
public class AnimatedButton implements FloatComponent {
    protected static final Color ACCENT = new Color(MathUtil.reAlpha(Colors.MAIN_THEME, 225), true);
    protected static final Color ACCENT_HOVER = new Color(MathUtil.reAlpha(Colors.LIGHT_THEME, 245), true);
    protected static final Color NORMAL = new Color(Colors.CONTROL, true);
    protected static final Color NORMAL_HOVER = new Color(Colors.CONTROL_HOVER, true);
    protected final @NotNull String key;
    protected final int width, height;
    protected final boolean accent;
    protected final @NotNull Runnable clickListener;
    protected final Spring highlight = new Spring(0);
    protected boolean hovered;
    protected boolean focused;
    protected float emphasis;

    public void setFocused(boolean focused) {
        this.focused = focused;
    }

    public void activate() {
        clickListener.run();
    }

    protected float radius() {
        return GlassStyle.CONTROL;
    }

    protected float fitLabel(String text, float size, float available) {
        float measured = FontRegistry.GEIST.width(text, size);
        return measured > available ? size * available / measured : size;
    }

    @Override
    public void draw(@NotNull GuiGraphicsExtractor graphics, int x, int y, int mouseX, int mouseY) {
        renderHovered(x, y, mouseX, mouseY);
        renderBackground(graphics, x, y, width, height);
        String text = LanguageManager.get(key);
        float size = fitLabel(text, 6, width - 12);
        float fontWidth = FontRegistry.GEIST.width(text, size);
        float fontHeight = FontRegistry.GEIST.height(text, size);
        FontRegistry.GEIST.drawString(graphics, text, size, x + (width - fontWidth) / 2,
                y + (height - fontHeight) / 2, accent ? Colors.MENU_ACCENT_LABEL : Colors.SECONDARY, false);
    }

    @Override
    public void click(float x, float y, double mouseX, double mouseY) {
        if (MathUtil.isHovered(x, y, x + width, y + height, mouseX, mouseY)) {
            activate();
        }
    }

    protected void renderHovered(float x, float y, float mouseX, float mouseY) {
        hovered = MathUtil.isHovered(x, y, x + width, y + height, mouseX, mouseY);
    }

    protected void renderBackground(GuiGraphicsExtractor graphics, float x, float y, float width, float height) {
        emphasis = highlight.approach(hovered ? 1 : focused ? .55f : 0);
        Color fill = MathUtil.interpolate(accent ? ACCENT : NORMAL, accent ? ACCENT_HOVER : NORMAL_HOVER, emphasis);
        float r = radius();
        RenderUtil.drawRoundedRect(graphics, x, y, x + width, y + height, r, fill.getRGB());
        if (focused) {
            RenderUtil.drawRoundedOutline(graphics, x, y, x + width, y + height, r, 1.25f, Colors.CLICK_ACTIVE);
        } else {
            RenderUtil.drawRoundedOutline(graphics, x, y, x + width, y + height, r, 0.75f, accent ? 0x30FFFFFF : 0x1AFFFFFF);
        }
    }
}
