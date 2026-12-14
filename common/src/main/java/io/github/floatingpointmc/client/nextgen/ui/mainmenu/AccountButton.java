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
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.PlayerFaceExtractor;
import org.jetbrains.annotations.NotNull;

import java.awt.*;

public class AccountButton extends AnimatedButton {
    private static final Minecraft mc = Minecraft.getInstance();

    public AccountButton(@NotNull String key, int width, int height, @NotNull Color unhoveredFill, @NotNull Color unhoveredBorder, @NotNull Color hoveredFill, @NotNull Color hoveredBorder, @NotNull Runnable clickListener) {
        super(key, width, height, unhoveredFill, unhoveredBorder, hoveredFill, hoveredBorder, clickListener);
    }

    @Override
    public void draw(@NotNull GuiGraphicsExtractor graphics, int x, int y, int mouseX, int mouseY) {
        float fontWidth = FontRegistry.GEIST.width(mc.getUser().getName(), 6);
        if (MathUtil.isHovered(x - fontWidth - 32, y, x, y + 28, mouseX, mouseY)) {
            if (!hovered) {
                hovered = true;
                animation = FunctionUtil.linear(animation.calculate(), 1, 100);
            }
        } else if (hovered) {
            hovered = false;
            animation = FunctionUtil.linear(animation.calculate(), 0, 100);
        }
        renderBackground(graphics, x - fontWidth - 32, y, fontWidth + 32, 28);
        PlayerFaceExtractor.extractRenderState(graphics, mc.getSkinManager().createLookup(mc.getGameProfile(), false).get().body().texturePath(), (int) (x - fontWidth - 26), y + 4, 20, false, false, -1);
        FontRegistry.GEIST.drawString(graphics, mc.getUser().getName(), 6, x - fontWidth - 4, y + 6, Colors.EXTREME_LIGHT_THEME);
    }

    @Override
    public void click(float x, float y, double mouseX, double mouseY) {
        float fontWidth = FontRegistry.GEIST.width(mc.getUser().getName(), 6);
        if (MathUtil.isHovered(x - fontWidth - 32, y, x, y + 28, mouseX, mouseY)) {
            clickListener.run();
        }
    }
}
