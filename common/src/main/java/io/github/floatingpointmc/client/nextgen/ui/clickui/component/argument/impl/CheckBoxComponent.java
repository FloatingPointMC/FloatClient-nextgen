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

package io.github.floatingpointmc.client.nextgen.ui.clickui.component.argument.impl;

import io.github.floatingpointmc.client.nextgen.module.Module;
import io.github.floatingpointmc.client.nextgen.module.argument.impl.CheckBox;
import io.github.floatingpointmc.client.nextgen.ui.clickui.ClickUI;
import io.github.floatingpointmc.client.nextgen.ui.clickui.Colors;
import io.github.floatingpointmc.client.nextgen.ui.clickui.component.argument.ArgumentComponent;
import io.github.floatingpointmc.client.nextgen.ui.font.FontRegistry;
import io.github.floatingpointmc.client.nextgen.ui.component.Spring;
import io.github.floatingpointmc.client.nextgen.util.math.MathUtil;
import io.github.floatingpointmc.client.nextgen.util.render.RenderUtil;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import org.jetbrains.annotations.NotNull;

public class CheckBoxComponent extends ArgumentComponent<CheckBox> {
    private final Spring position;

    public CheckBoxComponent(@NotNull Module parent, @NotNull CheckBox argument) {
        super(parent, argument);
        position = new Spring(argument.getValue() ? 1 : 0);
    }

    @Override
    public void draw(@NotNull GuiGraphicsExtractor graphics, int x, int y, int mouseX, int mouseY) {
        int alpha = ClickUI.alphaAnimation.calculate();
        boolean on = argument.getValue();
        float thumb = x + 57 + position.approach(on ? 1 : 0) * 6;
        FontRegistry.GEIST.drawString(graphics, getArgumentName(), 3.5f, x, y + 1,
                MathUtil.reAlpha(on ? Colors.CLICK_HEADING : Colors.CLICK_LABEL, alpha), false);
        RenderUtil.glass(graphics, x + 56, y + 1, x + 72, y + 11, 5,
                MathUtil.reAlpha(on ? Colors.LIGHT_THEME : 0x514961, alpha));
        RenderUtil.glass(graphics, thumb, y + 2, thumb + 8, y + 10, 4, MathUtil.reAlpha(Colors.CLICK_HEADING, alpha));
    }

    @Override
    public void onMouseClicked(int x, int y, double mouseX, double mouseY) {
        if (MathUtil.isHovered(x, y, x + 72, y + 13, mouseX, mouseY)) argument.setValue(!argument.getValue());
    }

    @Override
    public int getHeight() {
        return 14;
    }
}
