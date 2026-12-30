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
import io.github.floatingpointmc.client.nextgen.ui.component.Spring;
import io.github.floatingpointmc.client.nextgen.ui.font.FontRegistry;
import io.github.floatingpointmc.client.nextgen.util.math.MathUtil;
import io.github.floatingpointmc.client.nextgen.util.render.RenderUtil;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import org.jetbrains.annotations.NotNull;

import java.awt.Color;
import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.util.Locale;
import java.util.function.DoubleConsumer;
import java.util.function.Function;

/** Reusable standalone slider for screens outside ClickUI's Module/Argument system. */
public class SliderComponent implements FloatComponent {
    public static final int HEIGHT = 28;
    private static final DecimalFormat DEFAULT_FORMAT = new DecimalFormat("0.##", DecimalFormatSymbols.getInstance(Locale.ROOT));
    private static final float TRACK_Y_OFFSET = 19f;
    private static final float TRACK_HEIGHT = 3f;
    private static final float THUMB_BASE_R = 4.0f;
    private static final float HIT_PAD_Y = 7f;

    private static final Color TRACK_IDLE = new Color(0x30FFFFFF, true);
    private static final Color TRACK_DIM = new Color(0x1EFFFFFF, true);
    private static final Color ACCENT_START = new Color(Colors.MAIN_THEME, true);
    private static final Color ACCENT_END = new Color(Colors.CLICK_ACTIVE, true);
    private static final Color MUTED_FILL = new Color(0x908E8E9E, true);
    private static final Color LABEL_ACTIVE = new Color(Colors.SECONDARY, true);
    private static final Color LABEL_DIM = new Color(Colors.MENU_CAPTION, true);

    private final @NotNull String labelKey;
    private final int width;
    private final double min;
    private final double max;
    private final double step;
    private final @NotNull Function<Double, String> formatter;
    private final @NotNull DoubleConsumer onChange;

    private final Spring fillSpring;
    private final Spring hoverSpring = new Spring(0f);
    private final Spring pressSpring = new Spring(0f);
    private final Spring emphasisSpring = new Spring(1f);

    private double value;
    private boolean dragging;
    private boolean emphasized = true;
    private double grabOffset;

    public SliderComponent(@NotNull String labelKey, int width,
                           double min, double max, double step, double initialValue,
                           @NotNull String unitSuffix, @NotNull DoubleConsumer onChange) {
        this(labelKey, width, min, max, step, initialValue,
                v -> DEFAULT_FORMAT.format(v) + unitSuffix, onChange);
    }

    public SliderComponent(@NotNull String labelKey, int width,
                           double min, double max, double step, double initialValue,
                           @NotNull Function<Double, String> formatter, @NotNull DoubleConsumer onChange) {
        this.labelKey = labelKey;
        this.width = width;
        this.min = min;
        this.max = Math.max(min, max);
        this.step = step > 0.0 ? step : 1.0;
        this.formatter = formatter;
        this.onChange = onChange;
        this.value = quantize(initialValue);
        this.fillSpring = new Spring(fractionOf(this.value));
    }

    public int width() {
        return width;
    }

    public int height() {
        return HEIGHT;
    }

    public double getValue() {
        return value;
    }

    public void setValue(double newValue) {
        this.value = quantize(newValue);
    }

    public boolean isDragging() {
        return dragging;
    }

    public void setEmphasized(boolean emphasized) {
        this.emphasized = emphasized;
    }

    private double quantize(double raw) {
        if (!Double.isFinite(raw)) return min;
        double clamped = Math.clamp(raw, min, max);
        double snapped = min + Math.round((clamped - min) / step) * step;
        return Math.clamp(snapped, min, max);
    }

    private float fractionOf(double v) {
        double span = max - min;
        return span <= 1e-9 ? 0f : Math.clamp((float) ((v - min) / span), 0f, 1f);
    }

    private float trackLeft(float x) {
        return x + THUMB_BASE_R + 1f;
    }

    private float trackWidth() {
        return Math.max(12f, width - (THUMB_BASE_R + 1f) * 2f);
    }

    @Override
    public void draw(@NotNull GuiGraphicsExtractor graphics, int x, int y, int mouseX, int mouseY) {
        draw(graphics, x, y, mouseX, mouseY, 1f);
    }

    public void draw(@NotNull GuiGraphicsExtractor graphics, int x, int y, int mouseX, int mouseY, float alphaProgress) {
        float a = Math.clamp(alphaProgress, 0f, 1f);
        int alpha = Math.round(255f * a);
        if (alpha <= 1) return;

        float tLeft = trackLeft(x);
        float tWidth = trackWidth();
        float tCenterY = y + TRACK_Y_OFFSET;

        boolean hovered = dragging || MathUtil.isHovered(
                x, tCenterY - HIT_PAD_Y, x + width, tCenterY + HIT_PAD_Y, mouseX, mouseY);
        float hover = Math.clamp(hoverSpring.approach(hovered ? 1f : 0f), 0f, 1f);
        float press = Math.clamp(pressSpring.approach(dragging ? 1f : 0f), 0f, 1f);
        float emph = Math.clamp(emphasisSpring.approach(emphasized ? 1f : 0f), 0f, 1f);
        float liveFrac = Math.clamp(fillSpring.approach(fractionOf(value)), 0f, 1f);

        String label = LanguageManager.get(labelKey);
        String valueText = formatter.apply(value);
        int labelColor = MathUtil.reAlpha(
                MathUtil.interpolate(LABEL_DIM, LABEL_ACTIVE, Math.max(emph * 0.85f, hover * 0.5f)).getRGB(), alpha);
        int valColor = MathUtil.reAlpha(
                MathUtil.interpolate(LABEL_DIM, ACCENT_END, Math.max(emph, hover * 0.6f)).getRGB(), alpha);

        FontRegistry.GEIST.drawString(graphics, label, 4.4f, x, y + 1f, labelColor, false);
        float vw = FontRegistry.GEIST_BOLD.width(valueText, 4.6f);
        FontRegistry.GEIST_BOLD.drawString(graphics, valueText, 4.6f, x + width - vw, y + 0.5f, valColor, false);

        // Recessed track rail
        float halfH = TRACK_HEIGHT * 0.5f;
        int railColor = MathUtil.interpolate(TRACK_DIM, TRACK_IDLE, Math.max(emph, hover * 0.6f)).getRGB();
        RenderUtil.drawRoundedRect(graphics, tLeft, tCenterY - halfH, tLeft + tWidth, tCenterY + halfH, halfH,
                MathUtil.reAlpha(railColor, Math.round(((railColor >>> 24) & 0xFF) * a)));

        // Subtle discrete stop ticks for compact integer ranges (e.g. 1..9s)
        long stepCount = Math.round((max - min) / step);
        if (stepCount >= 1 && stepCount <= 12) {
            int tickBaseAlpha = Math.round(alpha * (0.20f + 0.14f * hover));
            for (int i = 0; i <= stepCount; i++) {
                float tx = tLeft + tWidth * (i / (float) stepCount);
                RenderUtil.drawRoundedRect(graphics, tx - 0.75f, tCenterY - 0.75f, tx + 0.75f, tCenterY + 0.75f, 0.75f,
                        MathUtil.reAlpha(0xFFFFFFFF, tickBaseAlpha));
            }
        }

        // Active gradient fill
        float thumbX = tLeft + tWidth * liveFrac;
        if (liveFrac > 0.004f) {
            Color fillLeft = MathUtil.interpolate(MUTED_FILL, ACCENT_START, Math.max(emph, hover * 0.4f));
            Color fillRight = MathUtil.interpolate(MUTED_FILL, ACCENT_END, Math.max(emph, hover * 0.4f));
            RenderUtil.drawRoundedGradientHorizontal(graphics, tLeft, tCenterY - halfH, Math.max(tLeft + TRACK_HEIGHT, thumbX),
                    Math.round(tCenterY + halfH), 2,
                    MathUtil.reAlpha(fillLeft.getRGB(), Math.round(fillLeft.getAlpha() * a)),
                    MathUtil.reAlpha(fillRight.getRGB(), Math.round(fillRight.getAlpha() * a)));
        }

        // Thumb halo + crisp handle
        float thumbR = THUMB_BASE_R + hover * 0.45f + press * 0.75f;
        if (hover > 0.05f || press > 0.05f) {
            float haloR = thumbR + 2.5f + press * 1.2f;
            int haloA = Math.round(alpha * (0.14f * hover + 0.16f * press));
            RenderUtil.drawRoundedRect(graphics, thumbX - haloR, tCenterY - haloR, thumbX + haloR, tCenterY + haloR, haloR,
                    MathUtil.reAlpha(Colors.CLICK_ACTIVE, haloA));
        }
        int thumbColor = MathUtil.reAlpha(MathUtil.interpolate(LABEL_ACTIVE, Color.WHITE, Math.max(emph, hover)).getRGB(), alpha);
        RenderUtil.drawRoundedRect(graphics, thumbX - thumbR, tCenterY - thumbR, thumbX + thumbR, tCenterY + thumbR, thumbR, thumbColor);
        RenderUtil.drawRoundedOutline(graphics, thumbX - thumbR, tCenterY - thumbR, thumbX + thumbR, tCenterY + thumbR, thumbR,
                0.75f, MathUtil.reAlpha(0x38080A12, Math.round(0x38 * a)));
    }

    @Override
    public void click(float x, float y, double mouseX, double mouseY) {
        mouseClicked(x, y, mouseX, mouseY);
    }

    public boolean mouseClicked(float x, float y, double mouseX, double mouseY) {
        float tCenterY = y + TRACK_Y_OFFSET;
        if (!MathUtil.isHovered(x - 2f, tCenterY - HIT_PAD_Y, x + width + 2f, tCenterY + HIT_PAD_Y, mouseX, mouseY)) {
            return false;
        }
        float tLeft = trackLeft(x);
        float tWidth = trackWidth();
        float handleX = tLeft + tWidth * fractionOf(value);
        grabOffset = Math.abs(mouseX - handleX) <= THUMB_BASE_R + 3f ? mouseX - handleX : 0.0;
        dragging = true;
        applyPointer(tLeft, tWidth, mouseX);
        return true;
    }

    public boolean mouseDragged(float x, double mouseX) {
        if (!dragging) return false;
        applyPointer(trackLeft(x), trackWidth(), mouseX);
        return true;
    }

    public void mouseReleased() {
        dragging = false;
    }

    private void applyPointer(float tLeft, float tWidth, double mouseX) {
        double frac = Math.clamp((mouseX - grabOffset - tLeft) / tWidth, 0.0, 1.0);
        double next = quantize(min + frac * (max - min));
        if (Math.abs(next - value) > 1e-9) {
            value = next;
            onChange.accept(value);
        }
    }
}
