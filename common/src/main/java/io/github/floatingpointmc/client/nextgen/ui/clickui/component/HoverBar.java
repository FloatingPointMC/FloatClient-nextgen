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

package io.github.floatingpointmc.client.nextgen.ui.clickui.component;

import io.github.floatingpointmc.client.nextgen.ui.clickui.Colors;
import io.github.floatingpointmc.client.nextgen.ui.component.GlassStyle;
import io.github.floatingpointmc.client.nextgen.ui.component.Spring;
import io.github.floatingpointmc.client.nextgen.ui.font.FontRegistry;
import io.github.floatingpointmc.client.nextgen.ui.font.WrappedText;
import io.github.floatingpointmc.client.nextgen.util.math.MathUtil;
import io.github.floatingpointmc.client.nextgen.util.render.BlurUtil;
import io.github.floatingpointmc.client.nextgen.util.render.RenderUtil;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

public final class HoverBar {
    public record Target(String context, String title, String description) {}

    private static final float TOP_MARGIN = 12f;
    private static final float PAD_Y = 7f;
    private static final float ACCENT_X = 9f;
    private static final float ACCENT_W = 2f;
    private static final float CONTENT_LEFT = 16f;
    private static final float PAD_RIGHT = 12f;
    private static final float ROW_GAP = 2.5f;
    private static final float MIN_WIDTH = 120f;
    private static final float MAX_WIDTH = 340f;
    private static final float TITLE_SIZE = 4.1f;
    private static final float CONTEXT_SIZE = 3.6f;
    private static final float DESC_SIZE = 3.85f;
    private static final String CONTEXT_SEPARATOR = " \u00B7 ";

    private Spring presence = new Spring(0f);
    private @Nullable Spring widthSpring;
    private @Nullable Spring heightSpring;
    private @Nullable Target displayed;
    private float lastPresence;

    public void reset() {
        presence = new Spring(0f);
        widthSpring = null;
        heightSpring = null;
        displayed = null;
        lastPresence = 0f;
    }

    public void draw(@NotNull GuiGraphicsExtractor graphics, int screenWidth, @Nullable Target candidate,
                     float clickUiProgress, float clickUiLift) {
        boolean shouldShow = candidate != null && !candidate.description().isBlank();
        if (shouldShow && (displayed == null || !displayed.equals(candidate))) {
            displayed = candidate;
            if (lastPresence < 0.02f) {
                widthSpring = null;
                heightSpring = null;
            }
        }

        float p = Math.clamp(presence.approach(shouldShow ? 1f : 0f), 0f, 1f);
        lastPresence = p;
        int barAlpha = Math.round(p * 255f * clickUiProgress);
        if (displayed == null || barAlpha <= 1) {
            if (!shouldShow && p < 0.005f) {
                displayed = null;
                widthSpring = null;
                heightSpring = null;
            }
            return;
        }

        float maxBarW = Math.max(MIN_WIDTH, Math.min(MAX_WIDTH, screenWidth - 28f));
        float maxInnerW = maxBarW - CONTENT_LEFT - PAD_RIGHT;
        String title = displayed.title();
        String context = displayed.context();
        float titleW = FontRegistry.GEIST_BOLD.width(title, TITLE_SIZE);
        float titleH = FontRegistry.GEIST_BOLD.height(title, TITLE_SIZE);
        String contextText = (context != null && !context.isBlank()) ? CONTEXT_SEPARATOR + context : "";
        float contextW = contextText.isEmpty() ? 0f : FontRegistry.GEIST.width(contextText, CONTEXT_SIZE);
        float contextH = contextText.isEmpty() ? 0f : FontRegistry.GEIST.height(contextText, CONTEXT_SIZE);
        boolean showContext = !contextText.isEmpty() && titleW + contextW <= maxInnerW;
        float headerW = Math.min(maxInnerW, showContext ? titleW + contextW : titleW);
        WrappedText desc = WrappedText.of(FontRegistry.GEIST, displayed.description(), DESC_SIZE, maxInnerW);

        float targetW = Math.clamp(Math.max(headerW, desc.width()) + CONTENT_LEFT + PAD_RIGHT, MIN_WIDTH, maxBarW);
        float targetH = PAD_Y + titleH + ROW_GAP + desc.height() + PAD_Y;

        if (widthSpring == null) widthSpring = new Spring(targetW);
        if (heightSpring == null) heightSpring = new Spring(targetH);
        float w = Math.clamp(widthSpring.approach(targetW), MIN_WIDTH, maxBarW);
        float h = Math.max(24f, heightSpring.approach(targetH));

        float slideY = (1f - p) * -6f;
        float x = (screenWidth - w) * 0.5f;
        float y = TOP_MARGIN + clickUiLift + slideY;
        float radius = GlassStyle.radius(GlassStyle.CARD, w, h);

        BlurUtil.liquidGlassPanel(graphics, RenderUtil.glassMask(graphics, x, y, x + w, y + h, radius, barAlpha));
        RenderUtil.glass(graphics, x, y, x + w, y + h, radius, 0x00000000, barAlpha);

        int clipLeft = (int) Math.floor(x + 2f);
        int clipTop = (int) Math.floor(y + 2f);
        int clipRight = (int) Math.ceil(x + w - 2f);
        int clipBottom = (int) Math.ceil(y + h - 2f);
        if (clipRight <= clipLeft || clipBottom <= clipTop) return;

        graphics.enableScissor(clipLeft, clipTop, clipRight, clipBottom);
        try {
            float accentInset = Math.min(7f, h * 0.22f);
            RenderUtil.drawRoundedRect(graphics, x + ACCENT_X, y + accentInset,
                    x + ACCENT_X + ACCENT_W, y + h - accentInset, 1f,
                    MathUtil.reAlpha(Colors.CLICK_ACTIVE, Math.round(barAlpha * 0.92f)));
            FontRegistry.GEIST_BOLD.drawString(graphics, title, TITLE_SIZE,
                    x + CONTENT_LEFT, y + PAD_Y, MathUtil.reAlpha(Colors.PRIMARY, barAlpha), false);
            if (showContext) {
                FontRegistry.GEIST.drawString(graphics, contextText, CONTEXT_SIZE,
                        x + CONTENT_LEFT + titleW, y + PAD_Y + (titleH - contextH) * 0.5f,
                        MathUtil.reAlpha(Colors.CLICK_LABEL, Math.round(barAlpha * 0.9f)), false);
            }
            desc.draw(graphics, x + CONTENT_LEFT, y + PAD_Y + titleH + ROW_GAP,
                    MathUtil.reAlpha(Colors.SECONDARY, Math.round(barAlpha * 0.96f)));
        } finally {
            graphics.disableScissor();
        }
    }
}
