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
import io.github.floatingpointmc.client.nextgen.ui.component.GlassStyle;
import io.github.floatingpointmc.client.nextgen.ui.component.Spring;
import io.github.floatingpointmc.client.nextgen.ui.font.FontRegistry;
import io.github.floatingpointmc.client.nextgen.ui.font.WrappedText;
import io.github.floatingpointmc.client.nextgen.util.math.MathUtil;
import io.github.floatingpointmc.client.nextgen.util.render.RenderUtil;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import org.jetbrains.annotations.NotNull;

public class CheckBoxComponent extends ArgumentComponent<CheckBox> {
    private final Spring position;
    private WrappedText name;
    private int switchY;

    @Override
    public void measure() {
        name = WrappedText.of(FontRegistry.GEIST, getArgumentName(), SIZE, WIDTH);
        switchY = name.multiline() || name.width() > WIDTH - 20 ? (int) Math.ceil(name.height()) + 2 : 0;
    }


    public CheckBoxComponent(@NotNull Module parent, @NotNull CheckBox argument) {
        super(parent, argument);
        position = new Spring(argument.getValue() ? 1 : 0);
    }

    @Override
    public void draw(@NotNull GuiGraphicsExtractor graphics, int x, int y, int mouseX, int mouseY) {
        int alpha = ClickUI.alpha;
        boolean on = argument.getValue();
        int trackX = x + WIDTH - 16;
        float thumb = trackX + 1 + position.approach(on ? 1 : 0) * 6;
        name.draw(graphics, x, switchY == 0 ? y + 8 - name.height() / 2 : y + 2,
                MathUtil.reAlpha(on ? Colors.CLICK_HEADING : Colors.CLICK_LABEL, alpha));
        y += switchY;
        RenderUtil.drawRoundedRect(graphics, trackX, y + 3, trackX + 16, y + 13, GlassStyle.SMALL,
                MathUtil.reAlpha(on ? Colors.LIGHT_THEME : Colors.CONTROL_OFF, alpha));
        RenderUtil.drawRoundedRect(graphics, thumb, y + 4, thumb + 8, y + 12, GlassStyle.nested(GlassStyle.SMALL, 1),
                MathUtil.reAlpha(Colors.PRIMARY, alpha));
    }

    @Override
    public void onMouseClicked(int x, int y, double mouseX, double mouseY) {
        if (MathUtil.isHovered(x, y, x + WIDTH, y + getHeight(), mouseX, mouseY)) argument.setValue(!argument.getValue());
    }

    @Override
    public int getHeight() {
        return switchY + 16;
    }
}
