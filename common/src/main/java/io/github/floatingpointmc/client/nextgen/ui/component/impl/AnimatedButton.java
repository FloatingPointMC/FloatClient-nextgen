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
import io.github.floatingpointmc.client.nextgen.ui.component.Spring;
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
    protected final boolean accent;
    protected final @NotNull Runnable clickListener;
    private final Spring highlight = new Spring(0);
    protected boolean hovered;

    @Override
    public void draw(@NotNull GuiGraphicsExtractor graphics, int x, int y, int mouseX, int mouseY) {
        renderHovered(x, y, mouseX, mouseY);
        renderBackground(graphics, x, y, width, height);
        String text = LanguageManager.get(key);
        float fontWidth = FontRegistry.GEIST.width(text, 6);
        float fontHeight = FontRegistry.GEIST.height(text, 6);
        FontRegistry.GEIST.drawString(graphics, text, 6, x + (width - fontWidth) / 2, y + (height - fontHeight) / 2, Colors.PRIMARY, false);
    }

    @Override
    public void click(float x, float y, double mouseX, double mouseY) {
        if (MathUtil.isHovered(x, y, x + width, y + height, mouseX, mouseY)) {
            clickListener.run();
        }
    }

    protected void renderHovered(float x, float y, float mouseX, float mouseY) {
        hovered = MathUtil.isHovered(x, y, x + width, y + height, mouseX, mouseY);
    }

    protected void renderBackground(GuiGraphicsExtractor graphics, float x, float y, float width, float height) {
        float amount = highlight.approach(hovered ? 1 : 0);
        Color fill = MathUtil.interpolate(new Color(accent ? 0xDC704ABD : 0xA432284B, true),
                new Color(accent ? 0xF58F68DC : 0xCE655088, true), amount);
        RenderUtil.glass(graphics, x, y, x + width, y + height, height / 2, fill.getRGB());
    }
}
