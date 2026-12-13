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

package io.github.floatingpointmc.client.nextgen.ui.mainmenu;

import io.github.floatingpointmc.client.nextgen.ui.clickui.Colors;
import io.github.floatingpointmc.client.nextgen.ui.component.impl.AnimatedButton;
import io.github.floatingpointmc.client.nextgen.ui.font.FontRegistry;
import io.github.floatingpointmc.client.nextgen.util.math.FunctionUtil;
import io.github.floatingpointmc.client.nextgen.util.math.MathUtil;
import io.github.floatingpointmc.client.nextgen.util.render.RenderUtil;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import org.jetbrains.annotations.NotNull;

import java.awt.*;

public class TitleButton extends AnimatedButton {
    private final Identifier icon;
    private final Color unhoveredFill, unhoveredBorder, hoveredFill, hoveredBorder;
    private boolean hovered;
    private FunctionUtil<Float> animation;

    public TitleButton(String key, float width, float height, @NotNull Runnable clickListener, @NotNull Identifier icon, @NotNull Color unhoveredFill, @NotNull Color unhoveredBorder, @NotNull Color hoveredFill, @NotNull Color hoveredBorder) {
        super(key, width, height, clickListener);
        this.icon = icon;
        this.unhoveredFill = unhoveredFill;
        this.unhoveredBorder = unhoveredBorder;
        this.hoveredFill = hoveredFill;
        this.hoveredBorder = hoveredBorder;
        animation = FunctionUtil.done(0f);
        hovered = false;
    }

    @Override
    public void draw(@NotNull GuiGraphicsExtractor graphics, int x, int y, int mouseX, int mouseY) {
        if (MathUtil.isHovered(x, y, x + width, y + height, mouseX, mouseY)) {
            if (!hovered) {
                hovered = true;
                animation = FunctionUtil.linear(animation.calculate(), 1, 100);
            }
        } else if (hovered) {
            hovered = false;
            animation = FunctionUtil.linear(animation.calculate(), 0, 100);
        }
        Color border = MathUtil.interpolate(unhoveredBorder, hoveredBorder, animation.calculate());
        Color fill = MathUtil.interpolate(unhoveredFill, hoveredFill, animation.calculate());
        RenderUtil.drawRoundedRect(graphics, x + 1, y + 1, x + width - 1, y + height - 1, 4.5f, fill.getRGB());
        RenderUtil.drawRoundedOutline(graphics, x, y, x + width, y + height, 6, 1, border.getRGB());
        RenderUtil.drawRoundedRect(graphics, x + 6.5f, y + 6.5f, x + height - 6.5f, y + height - 6.5f, 3, MathUtil.reAlpha(Colors.DARK_THEME, 89));
        RenderUtil.drawRoundedOutline(graphics, x + 6, y + 6, height - 6, y + height - 6, 3, 0.5f, MathUtil.reAlpha(Colors.LIGHT_THEME, 189));
        RenderUtil.drawImage(graphics, icon, x + 10, y + 10, (int) (height - 20), (int) (height - 20));
        FontRegistry.GEIST.drawString(graphics, Component.translatable(key).getString(), 6, x + 28, y + 6, Colors.EXTREME_LIGHT_THEME, true);
    }
}
