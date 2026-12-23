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
import io.github.floatingpointmc.client.nextgen.module.argument.Argument;
import io.github.floatingpointmc.client.nextgen.ui.clickui.ClickUI;
import io.github.floatingpointmc.client.nextgen.ui.clickui.Colors;
import io.github.floatingpointmc.client.nextgen.ui.clickui.component.argument.ArgumentComponent;
import io.github.floatingpointmc.client.nextgen.ui.font.FontRegistry;
import io.github.floatingpointmc.client.nextgen.ui.font.WrappedText;
import io.github.floatingpointmc.client.nextgen.ui.component.Spring;
import io.github.floatingpointmc.client.nextgen.util.math.MathUtil;
import io.github.floatingpointmc.client.nextgen.util.render.RenderUtil;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import org.jetbrains.annotations.NotNull;

import java.text.DecimalFormat;

abstract class SliderControl<T extends Argument<Double>> extends ArgumentComponent<T> {
    protected static final DecimalFormat FORMAT = new DecimalFormat("#.####");
    private static final int SPAN = WIDTH - 4, GAP = 4;
    private WrappedText name, value;
    private int trackY;
    private boolean stacked;
    private final Spring press = new Spring(0);
    private final boolean range;
    private int dragging;
    private double grabOffset;

    SliderControl(Module parent, T argument, boolean range) {
        super(parent, argument);
        this.range = range;
    }

    protected abstract double low();
    protected abstract double high();
    protected abstract String valueLabel();
    protected abstract void update(double fraction, boolean upper);

    private int travel() {
        // Reserve a gap between the two handles when the range collapses.
        return range ? SPAN - 10 : SPAN;
    }

    private void drag(double pointer) {
        double fraction = (pointer - grabOffset - (dragging == 2 ? 10 : 0)) / travel();
        update(Math.clamp(fraction, 0, 1), dragging == 2);
    }

    @Override
    public void onPointerMove(int localX) {
        if (dragging != 0) drag(localX - 2);
    }

    @Override
    public void measure() {
        name = WrappedText.of(FontRegistry.GEIST, getArgumentName(), SIZE, WIDTH);
        value = WrappedText.of(FontRegistry.GEIST, valueLabel(), SIZE, WIDTH);
        stacked = name.multiline() || value.multiline() || name.width() + GAP + value.width() > WIDTH;
        float caption = stacked ? name.height() + 2 + value.height() : Math.max(name.height(), value.height());
        trackY = Math.max(10, (int) Math.ceil(caption)) + 6;
    }

    @Override
    public void draw(@NotNull GuiGraphicsExtractor graphics, int x, int y, int mouseX, int mouseY) {
        int alpha = ClickUI.alpha;
        float bottom = y + trackY - 6;
        float center = (y + bottom) / 2;
        name.draw(graphics, x, stacked ? y : center - name.height() / 2, MathUtil.reAlpha(Colors.CLICK_LABEL, alpha));
        value.drawRight(graphics, x + WIDTH, stacked ? bottom - value.height() : center - value.height() / 2,
                MathUtil.reAlpha(Colors.CLICK_ACTIVE, alpha));

        int track = y + trackY;
        float start = x + 2 + (float) low() * travel();
        float end = x + 2 + SPAN - (float) (1 - high()) * travel();
        RenderUtil.drawRoundedRect(graphics, x + 2, track - 1, x + 2 + SPAN, track + 1, 1,
                MathUtil.reAlpha(Colors.CLICK_HEADING, alpha / 5));
        RenderUtil.drawRoundedGradientHorizontal(graphics, start, track - 1, end, track + 1, 1,
                MathUtil.reAlpha(Colors.MAIN_THEME, alpha), MathUtil.reAlpha(Colors.CLICK_ACTIVE, alpha));
        float radius = 3.5f + press.approach(dragging != 0 ? 1 : 0);
        int color = MathUtil.reAlpha(Colors.PRIMARY, alpha);
        if (range) thumb(graphics, start, track, dragging == 2 ? 3.5f : radius, color);
        thumb(graphics, end, track, range && dragging == 1 ? 3.5f : radius, color);
    }

    private void thumb(GuiGraphicsExtractor graphics, float x, float y, float r, int color) {
        RenderUtil.drawRoundedRect(graphics, x - r, y - r, x + r, y + r, r, color);
    }

    @Override
    public void onMouseClicked(int x, int y, double mouseX, double mouseY) {
        if (!MathUtil.isHovered(x - 3, y + trackY - 6, x + WIDTH + 3, y + trackY + 6, mouseX, mouseY)) return;
        double pointer = mouseX - x - 2;
        dragging = range && pointer > 5 + travel() * (low() + high()) / 2 ? 2 : 1;
        double handle = dragging == 2 ? 10 + travel() * high() : travel() * (range ? low() : high());
        grabOffset = Math.abs(pointer - handle) < 3.5 ? pointer - handle : 0;
        drag(pointer);
    }

    @Override
    public void onMouseReleased(int mouseButton) {
        if (mouseButton == 1) dragging = 0;
    }

    @Override
    public int getHeight() {
        return trackY + 8;
    }
}
