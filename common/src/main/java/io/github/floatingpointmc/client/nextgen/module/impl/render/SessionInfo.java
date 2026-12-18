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

package io.github.floatingpointmc.client.nextgen.module.impl.render;

import io.github.floatingpointmc.client.nextgen.event.impl.client.TickEvent;
import io.github.floatingpointmc.client.nextgen.event.impl.render.Render2DEvent;
import io.github.floatingpointmc.client.nextgen.language.LanguageManager;
import io.github.floatingpointmc.client.nextgen.module.Category;
import io.github.floatingpointmc.client.nextgen.module.Module;
import io.github.floatingpointmc.client.nextgen.ui.clickui.Colors;
import io.github.floatingpointmc.client.nextgen.ui.font.FontRegistry;
import io.github.floatingpointmc.client.nextgen.util.render.RenderUtil;
import io.github.vlouboos.standaloneevent.api.EventHandler;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.util.Util;

import java.util.Locale;

public class SessionInfo extends Module {
    private static final int LEFT = 6;
    private static final int TOP = 32;
    private static final int WIDTH = 128;
    private static final float ROW_SIZE = 5f;
    private ClientPacketListener connection;
    private long startedAt;
    private long elapsedSeconds = -1;
    private String playTime = "00:00:00";

    public SessionInfo() {
        super("sessioninfo", Category.RENDER);
    }

    @Override
    protected void onDisable() {
        connection = null;
    }

    @EventHandler
    public void onTick(TickEvent event) {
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

    @EventHandler
    public void onRender2D(Render2DEvent event) {
        if (mc.player == null || connection == null) return;
        GuiGraphicsExtractor graphics = event.graphics;
        RenderUtil.drawRoundedRect(graphics, LEFT, TOP, LEFT + WIDTH, TOP + 56, 4, 0xCE0F0F14);
        RenderUtil.drawRoundedRect(graphics, LEFT + 7, TOP + 6, LEFT + 10, TOP + 16, 1.5f, Colors.MAIN_THEME);
        FontRegistry.GEIST_BOLD.drawString(graphics, getName(), 5.5f, LEFT + 15, TOP + 4, Colors.PINK);
        graphics.fill(LEFT + 7, TOP + 20, LEFT + WIDTH - 7, TOP + 21, 0x24FFFFFF);
        drawRow(graphics, TOP + 23, LanguageManager.get("module.sessioninfo.kills"), Integer.toString(kills()));
        drawRow(graphics, TOP + 38, LanguageManager.get("module.sessioninfo.playtime"), playTime);
    }

    private static void drawRow(GuiGraphicsExtractor graphics, int y, String label, String value) {
        FontRegistry.GEIST.drawString(graphics, label, ROW_SIZE, LEFT + 7, y, 0xFFB4B4C0);
        float x = LEFT + WIDTH - 7 - FontRegistry.GEIST_BOLD.width(value, ROW_SIZE);
        FontRegistry.GEIST_BOLD.drawString(graphics, value, ROW_SIZE, x, y, 0xFFF5F5FA);
    }

    private int kills() {
        // TODO: Count confirmed kills for the current session.
        return 0;
    }
}
