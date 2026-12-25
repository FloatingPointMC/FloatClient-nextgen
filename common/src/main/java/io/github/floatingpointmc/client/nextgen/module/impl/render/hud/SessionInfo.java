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

package io.github.floatingpointmc.client.nextgen.module.impl.render.hud;

import io.github.floatingpointmc.client.nextgen.language.LanguageManager;
import io.github.floatingpointmc.client.nextgen.ui.clickui.Colors;
import io.github.floatingpointmc.client.nextgen.ui.component.GlassStyle;
import io.github.floatingpointmc.client.nextgen.ui.component.Spring;
import io.github.floatingpointmc.client.nextgen.ui.font.FontRegistry;
import io.github.floatingpointmc.client.nextgen.ui.shader.state.OperationRenderState;
import io.github.floatingpointmc.client.nextgen.util.math.MathUtil;
import io.github.floatingpointmc.client.nextgen.util.render.RenderUtil;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.util.Util;

import java.util.Locale;

public final class SessionInfo {
    private static final int LEFT = 6;
    private static final int TOP = 40;
    private static final int WIDTH = 128;
    private static final float ROW_SIZE = 5f;
    private ClientPacketListener connection;
    private Spring presence = new Spring(0);
    private float progress;
    private long startedAt;
    private long elapsedSeconds = -1;
    private String playTime = "00:00:00";

    public void reset() {
        connection = null;
        presence = new Spring(0);
        progress = 0f;
    }

    public void update(Minecraft mc) {
        ClientPacketListener current = mc.getConnection();
        if (current == null) {
            reset();
            return;
        }
        if (mc.player == null) return;
        long now = Util.getMillis();
        if (current != connection) {
            connection = current;
            startedAt = now;
        }
        long seconds = (now - startedAt) / 1000;
        if (seconds != elapsedSeconds) {
            elapsedSeconds = seconds;
            playTime = String.format(Locale.ROOT, "%02d:%02d:%02d", seconds / 3600, seconds / 60 % 60, seconds % 60);
        }
    }

    public OperationRenderState mask(GuiGraphicsExtractor graphics) {
        if (connection == null) return null;
        progress = Math.clamp(presence.approach(1f), 0f, 1f);
        int alpha = Math.round(255 * progress);
        if (alpha <= 1) return null;
        float top = TOP + (1f - progress) * 4f;
        return RenderUtil.glassMask(graphics, LEFT, top, LEFT + WIDTH, top + 56, GlassStyle.CARD, alpha);
    }

    public void draw(GuiGraphicsExtractor graphics) {
        if (connection == null) return;
        int alpha = Math.round(255 * progress);
        if (alpha <= 1) return;
        float top = TOP + (1f - progress) * 4f;
        int tint = MathUtil.reAlpha(Colors.HUD, Math.round((Colors.HUD >>> 24) * progress));
        RenderUtil.glass(graphics, LEFT, top, LEFT + WIDTH, top + 56, GlassStyle.CARD, tint);
        float pulse = (float) (0.5 + 0.5 * Math.sin(Util.getMillis() / 420.0));
        RenderUtil.drawRoundedRect(graphics, LEFT + 7, top + 9, LEFT + 11, top + 13, 2,
                MathUtil.reAlpha(Colors.CLICK_ACTIVE, Math.round(alpha * (0.45f + 0.55f * pulse))));
        FontRegistry.GEIST_BOLD.drawString(graphics, LanguageManager.get("module.hud.sessioninfo"), 5.5f,
                LEFT + 15, top + 4, MathUtil.reAlpha(Colors.PRIMARY, alpha), true);
        int dividerY = Math.round(top + 20);
        graphics.fill(LEFT + 7, dividerY, LEFT + WIDTH - 7, dividerY + 1,
                MathUtil.reAlpha(Colors.DIVIDER, Math.round((Colors.DIVIDER >>> 24) * progress)));
        drawRow(graphics, top + 23, LanguageManager.get("module.hud.sessioninfo.kills"), Integer.toString(kills()), alpha);
        drawRow(graphics, top + 38, LanguageManager.get("module.hud.sessioninfo.playtime"), playTime, alpha);
    }

    private static void drawRow(GuiGraphicsExtractor graphics, float y, String label, String value, int alpha) {
        FontRegistry.GEIST.drawString(graphics, label, ROW_SIZE, LEFT + 7, y, MathUtil.reAlpha(Colors.SECONDARY, alpha), true);
        float x = LEFT + WIDTH - 7 - FontRegistry.GEIST_BOLD.width(value, ROW_SIZE);
        FontRegistry.GEIST_BOLD.drawString(graphics, value, ROW_SIZE, x, y, MathUtil.reAlpha(Colors.PRIMARY, alpha), true);
    }

    private int kills() {
        // TODO: Count confirmed kills for the current session.
        return 0;
    }
}
