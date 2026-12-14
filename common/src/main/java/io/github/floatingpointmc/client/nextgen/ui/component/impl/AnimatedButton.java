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
import io.github.floatingpointmc.client.nextgen.ui.font.FontRegistry;
import io.github.floatingpointmc.client.nextgen.util.math.FunctionUtil;
import io.github.floatingpointmc.client.nextgen.util.math.MathUtil;
import io.github.floatingpointmc.client.nextgen.util.render.RenderUtil;
import lombok.RequiredArgsConstructor;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import org.jetbrains.annotations.NotNull;

import java.awt.*;

@RequiredArgsConstructor
public class AnimatedButton implements FloatComponent {
    protected final @NotNull String key;
    protected final int width, height;
    protected final @NotNull Color unhoveredFill, unhoveredBorder, hoveredFill, hoveredBorder;
    protected final @NotNull Runnable clickListener;
    protected @NotNull FunctionUtil<Float> animation = FunctionUtil.done(0f);
    protected boolean hovered = false;

    @Override
    public void draw(@NotNull GuiGraphicsExtractor graphics, int x, int y, int mouseX, int mouseY) {
        renderHovered(x, y, mouseX, mouseY);
        renderBackground(graphics, x, y, width, height);
        String text = LanguageManager.get(key);
        float fontWidth = FontRegistry.GEIST.width(text, 6);
        float fontHeight = FontRegistry.GEIST.height(text, 6);
        FontRegistry.GEIST.drawString(graphics, text, 6, x + (width - fontWidth) / 2, y + (height - fontHeight) / 2, Colors.EXTREME_LIGHT_THEME, true);
    }

    @Override
    public void click(float x, float y, double mouseX, double mouseY) {
        if (MathUtil.isHovered(x, y, x + width, y + height, mouseX, mouseY)) {
            clickListener.run();
        }
    }

    protected void renderHovered(float x, float y, float mouseX, float mouseY) {
        if (MathUtil.isHovered(x, y, x + width, y + height, mouseX, mouseY)) {
            if (!hovered) {
                hovered = true;
                animation = FunctionUtil.linear(animation.calculate(), 1, 100);
            }
        } else if (hovered) {
            hovered = false;
            animation = FunctionUtil.linear(animation.calculate(), 0, 100);
        }
    }

    protected void renderBackground(@NotNull GuiGraphicsExtractor graphics, float x, float y, float width, float height) {
        Color border = MathUtil.interpolate(unhoveredBorder, hoveredBorder, animation.calculate());
        Color fill = MathUtil.interpolate(unhoveredFill, hoveredFill, animation.calculate());
        RenderUtil.drawRoundedRect(graphics, x + 1, y + 1, x + width - 1, y + height - 1, 4.5f, fill.getRGB());
        RenderUtil.drawRoundedOutline(graphics, x, y, x + width, y + height, 6, 1, border.getRGB());
    }
}
