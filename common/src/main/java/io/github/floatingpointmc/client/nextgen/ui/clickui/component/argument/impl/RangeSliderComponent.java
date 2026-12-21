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
import io.github.floatingpointmc.client.nextgen.module.argument.impl.RangeSlider;
import io.github.floatingpointmc.client.nextgen.ui.clickui.ClickUI;
import io.github.floatingpointmc.client.nextgen.ui.clickui.Colors;
import io.github.floatingpointmc.client.nextgen.ui.clickui.component.argument.ArgumentComponent;
import io.github.floatingpointmc.client.nextgen.ui.font.FontRegistry;
import io.github.floatingpointmc.client.nextgen.util.math.FunctionUtil;
import io.github.floatingpointmc.client.nextgen.util.math.MathUtil;
import io.github.floatingpointmc.client.nextgen.util.render.RenderUtil;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import org.jetbrains.annotations.NotNull;
import org.jspecify.annotations.NonNull;

import java.text.DecimalFormat;

public class RangeSliderComponent extends ArgumentComponent<RangeSlider> {
    private static final DecimalFormat formatter = new DecimalFormat("#.####");
    private FunctionUtil<Float> sliderLeft, sliderRight;
    private float expectedPosLeft, expectedPosRight;
    private int dragging = 0;

    public RangeSliderComponent(@NotNull Module parent, @NonNull RangeSlider argument) {
        super(parent, argument);
        float percentage = (float) ((argument.getMinValue() - argument.getMinimum()) / (argument.getMaximum() - argument.getMinimum()));
        if (expectedPosLeft != percentage) {
            expectedPosLeft = percentage;
        }
        percentage = (float) ((argument.getMaxValue() - argument.getMinimum()) / (argument.getMaximum() - argument.getMinimum()));
        if (expectedPosRight != percentage) {
            expectedPosRight = percentage;
        }
        sliderLeft = FunctionUtil.done(expectedPosLeft);
        sliderRight = FunctionUtil.done(expectedPosRight);
    }

    @Override
    public void draw(@NotNull GuiGraphicsExtractor graphics, int x, int y, int mouseX, int mouseY) {
        int labelColor = MathUtil.reAlpha(Colors.CLICK_LABEL, ClickUI.alphaAnimation.calculate());
        int thumbColor = MathUtil.reAlpha(Colors.CLICK_HEADING, ClickUI.alphaAnimation.calculate());
        int trackColor = MathUtil.reAlpha(Colors.CLICK_HEADING, (int) (ClickUI.alphaAnimation.calculate() * 0.22f));
        FontRegistry.GEIST.drawString(graphics, getArgumentName(), 3.5f, x, y, labelColor, false);
        double min = argument.getMinimum();
        double max = argument.getMaximum();
        if (dragging == 1) {
            double percentage = Math.clamp(Math.min((mouseX - x - 2) / 58.0, expectedPosRight), 0, 1);
            double current = percentage * (max - min) + min;
            argument.setMinValue(current);
        } else if (dragging == 2) {
            double percentage = Math.clamp(Math.max((mouseX - x - 12) / 58.0, expectedPosLeft), 0, 1);
            double current = percentage * (max - min) + min;
            argument.setMaxValue(current);
        }
        float percentage = (float) ((argument.getMinValue() - min) / (max - min));
        if (expectedPosLeft != percentage) {
            expectedPosLeft = percentage;
            sliderLeft = dragging != 0 ? FunctionUtil.done(expectedPosLeft) : FunctionUtil.linear(sliderLeft.calculate(), expectedPosLeft, 40);
        }
        percentage = (float) ((argument.getMaxValue() - argument.getMinimum()) / (argument.getMaximum() - argument.getMinimum()));
        if (expectedPosRight != percentage) {
            expectedPosRight = percentage;
            sliderRight = dragging != 0 ? FunctionUtil.done(expectedPosRight) : FunctionUtil.linear(sliderRight.calculate(), expectedPosRight, 40);
        }
        float xStart = Math.round(sliderLeft.calculate() * 58), xEnd = 10 + Math.round(sliderRight.calculate() * 58);
        int leftColor = MathUtil.reAlpha(Colors.MAIN_THEME, (int) (ClickUI.alphaAnimation.calculate() * 0.7f));
        int rightColor = MathUtil.reAlpha(Colors.CLICK_ACTIVE, ClickUI.alphaAnimation.calculate());
        RenderUtil.drawRoundedGradientHorizontal(graphics, x + 2 + xStart, y + 13, x + 2 + xEnd, y + 15, 1, leftColor, rightColor);
        RenderUtil.drawRoundedRect(graphics, x + 2, y + 13, x + 70, y + 15, 1, trackColor);
        RenderUtil.glass(graphics, x + xStart - 1.5f, y + 10.5f, x + 5.5f + xStart, y + 17.5f, 3.5f, thumbColor);
        RenderUtil.glass(graphics, x + xEnd - 1.5f, y + 10.5f, x + 5.5f + xEnd, y + 17.5f, 3.5f, thumbColor);
        String text = formatter.format(argument.getMinValue()) + "-" + formatter.format(argument.getMaxValue());
        int bg = MathUtil.reAlpha(Colors.MAIN_THEME, (int) (ClickUI.alphaAnimation.calculate() * 0.42f));
        int textColor = MathUtil.reAlpha(Colors.CLICK_HEADING, ClickUI.alphaAnimation.calculate());
        float textWidth = FontRegistry.GEIST.width(text, 3.5f);
        RenderUtil.drawRoundedRect(graphics, x + 63 - textWidth, y, x + 70, y + 9, 4.5f, bg);
        FontRegistry.GEIST.drawString(graphics, text, 3.5f, x + 66 - textWidth, y, textColor, false);
    }

    @Override
    public void onMouseClicked(int x, int y, double mouseX, double mouseY) {
        if (MathUtil.isHovered(x - 2, y + 9, x + 74, y + 19, mouseX, mouseY)) {
            float mid = (expectedPosRight + expectedPosLeft) / 2 * 58 + x + 7;
            if (mouseX > mid) dragging = 2;
            else dragging = 1;
        }
    }

    @Override
    public int getHeight() {
        return 20;
    }

    @Override
    public void onMouseReleased(int mouseButton) {
        dragging = 0;
    }
}
