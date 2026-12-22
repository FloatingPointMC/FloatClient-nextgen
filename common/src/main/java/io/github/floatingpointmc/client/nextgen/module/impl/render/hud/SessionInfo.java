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
import io.github.floatingpointmc.client.nextgen.ui.font.FontRegistry;
import io.github.floatingpointmc.client.nextgen.ui.shader.state.OperationRenderState;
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
    private long startedAt;
    private long elapsedSeconds = -1;
    private String playTime = "00:00:00";

    public void reset() {
        connection = null;
    }

    public void update(Minecraft mc) {
        ClientPacketListener current = mc.getConnection();
        if (current == null) {
            connection = null;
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
        return RenderUtil.glassMask(graphics, LEFT, TOP, LEFT + WIDTH, TOP + 56, 12, 255);
    }

    public void draw(GuiGraphicsExtractor graphics) {
        if (connection == null) return;
        RenderUtil.glass(graphics, LEFT, TOP, LEFT + WIDTH, TOP + 56, 12, Colors.HUD);
        RenderUtil.drawRoundedRect(graphics, LEFT + 7, TOP + 9, LEFT + 11, TOP + 13, 2, Colors.PINK);
        FontRegistry.GEIST_BOLD.drawString(graphics, LanguageManager.get("module.hud.sessioninfo"), 5.5f, LEFT + 15, TOP + 4, Colors.PINK);
        graphics.fill(LEFT + 7, TOP + 20, LEFT + WIDTH - 7, TOP + 21, 0x18FFFFFF);
        drawRow(graphics, TOP + 23, LanguageManager.get("module.hud.sessioninfo.kills"), Integer.toString(kills()));
        drawRow(graphics, TOP + 38, LanguageManager.get("module.hud.sessioninfo.playtime"), playTime);
    }

    private static void drawRow(GuiGraphicsExtractor graphics, int y, String label, String value) {
        FontRegistry.GEIST.drawString(graphics, label, ROW_SIZE, LEFT + 7, y, Colors.SECONDARY);
        float x = LEFT + WIDTH - 7 - FontRegistry.GEIST_BOLD.width(value, ROW_SIZE);
        FontRegistry.GEIST_BOLD.drawString(graphics, value, ROW_SIZE, x, y, Colors.PRIMARY);
    }

    private int kills() {
        // TODO: Count confirmed kills for the current session.
        return 0;
    }
}
