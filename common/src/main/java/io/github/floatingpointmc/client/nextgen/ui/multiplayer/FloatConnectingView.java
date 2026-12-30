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

package io.github.floatingpointmc.client.nextgen.ui.multiplayer;

import io.github.floatingpointmc.client.nextgen.language.LanguageManager;
import io.github.floatingpointmc.client.nextgen.ui.clickui.Colors;
import io.github.floatingpointmc.client.nextgen.ui.component.Spring;
import io.github.floatingpointmc.client.nextgen.ui.component.impl.AnimatedButton;
import io.github.floatingpointmc.client.nextgen.ui.font.FontRegistry;
import io.github.floatingpointmc.client.nextgen.util.math.MathUtil;
import io.github.floatingpointmc.client.nextgen.util.render.RenderUtil;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Util;

import java.awt.Color;
import java.util.Locale;

/** Pure Liquid Glass view rendered inside ConnectScreen via ConnectScreenMixin. */
public final class FloatConnectingView {
    private static final int CANCEL_W = 108;
    private static final int BTN_H = 26;

    private final Spring entrance;
    private final Spring heightSpring;
    private final Spring accentBlend;
    private final Color prevAccent;
    private final AnimatedButton cancelButton;

    public FloatConnectingView(Runnable cancelAction) {
        boolean continuous = ConnectionSession.isContinuousTransition(ConnectionSession.Stage.DISCONNECTED);
        entrance = new Spring(continuous ? 1f : 0f);
        heightSpring = new Spring(continuous ? ConnectionSession.lastPanelHeight() : ConnectionSession.CONNECTING_HEIGHT);
        accentBlend = new Spring(continuous ? 0f : 1f);
        prevAccent = new Color(continuous ? ConnectionSession.lastAccentColor() : ConnectionSession.STATUS_CONNECTING, true);
        cancelButton = new AnimatedButton("gui.cancel", CANCEL_W, BTN_H, false, cancelAction);
    }

    public void render(GuiGraphicsExtractor g, Minecraft mc, int width, int height, Component status) {
        float progress = Math.clamp(entrance.approach(1f), 0f, 1f);
        float panelH = heightSpring.approach(ConnectionSession.CONNECTING_HEIGHT);
        float blend = Math.clamp(accentBlend.approach(1f), 0f, 1f);
        int accent = MathUtil.interpolate(prevAccent, new Color(ConnectionSession.STATUS_CONNECTING, true), blend).getRGB();
        int alpha = Math.round(255f * progress);

        String statusStr = status != null ? status.getString() : LanguageManager.get("connection.status.connecting");
        float scale = ConnectionSession.panelScale(width, height, panelH);
        int mouseX = (int) ((g.mouseX() - ConnectionSession.panelLeft(width, scale)) / scale);
        int mouseY = (int) ((g.mouseY() - ConnectionSession.panelTop(height, panelH, scale)) / scale);

        ConnectionSession.beginSharedShell(g, mc, width, height, panelH, progress, accent,
                true, statusStr, LanguageManager.get("connection.status.connecting"));
        try {
            // Indeterminate smooth cosine progress rail
            float barLeft = ConnectionSession.PAD;
            float barRight = ConnectionSession.PANEL_WIDTH - ConnectionSession.PAD;
            float barW = barRight - barLeft;
            float barTop = 122f;
            float barBottom = barTop + 3f;
            RenderUtil.drawRoundedRect(g, barLeft, barTop, barRight, barBottom, 1.5f,
                    MathUtil.reAlpha(Colors.CONTROL_OFF, Math.round(alpha * 0.58f)));

            float pillW = barW * 0.28f;
            float phase = (float) (0.5 - 0.5 * Math.cos(Util.getMillis() / 720.0));
            float px = barLeft + (barW - pillW) * phase;
            RenderUtil.drawRoundedGradientHorizontal(g, px, barTop, px + pillW, Math.round(barBottom), 2,
                    MathUtil.reAlpha(Colors.MAIN_THEME, alpha), MathUtil.reAlpha(accent, alpha));

            // Status line + live elapsed timer
            double elapsed = Math.max(0.0, (Util.getMillis() - ConnectionSession.attemptStartedMs()) / 1000.0);
            String elapsedText = String.format(Locale.ROOT, "%.1fs", elapsed);
            FontRegistry.GEIST.drawString(g, statusStr, 4.3f, barLeft, 132f,
                    MathUtil.reAlpha(Colors.SECONDARY, alpha), false);
            float ew = FontRegistry.GEIST.width(elapsedText, 4.1f);
            FontRegistry.GEIST.drawString(g, elapsedText, 4.1f, barRight - ew, 132.5f,
                    MathUtil.reAlpha(Colors.MENU_CAPTION, alpha), false);

            // Footer divider + Cancel button
            int divY = Math.round(panelH - 50f);
            g.fill(ConnectionSession.PAD, divY, ConnectionSession.PANEL_WIDTH - ConnectionSession.PAD, divY + 1,
                    MathUtil.reAlpha(Colors.DIVIDER, Math.round((Colors.DIVIDER >>> 24) * progress)));

            int btnX = ConnectionSession.PANEL_WIDTH - ConnectionSession.PAD - CANCEL_W;
            int btnY = Math.round(panelH - 38f);
            cancelButton.draw(g, btnX, btnY, mouseX, mouseY);
        } finally {
            g.pose().popMatrix();
        }

        ConnectionSession.recordRenderFrame(ConnectionSession.Stage.CONNECTING, panelH, accent);
    }

    public boolean mouseClicked(double screenX, double screenY, int width, int height) {
        float panelH = heightSpring.approach(ConnectionSession.CONNECTING_HEIGHT);
        float scale = ConnectionSession.panelScale(width, height, panelH);
        double mx = (screenX - ConnectionSession.panelLeft(width, scale)) / scale;
        double my = (screenY - ConnectionSession.panelTop(height, panelH, scale)) / scale;
        int btnX = ConnectionSession.PANEL_WIDTH - ConnectionSession.PAD - CANCEL_W;
        int btnY = Math.round(panelH - 38f);
        cancelButton.click(btnX, btnY, mx, my);
        return true;
    }
}
