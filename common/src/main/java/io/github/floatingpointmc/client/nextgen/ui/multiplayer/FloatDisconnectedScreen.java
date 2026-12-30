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

import com.mojang.blaze3d.Blaze3D;
import io.github.floatingpointmc.client.nextgen.language.LanguageManager;
import io.github.floatingpointmc.client.nextgen.ui.clickui.Colors;
import io.github.floatingpointmc.client.nextgen.ui.component.GlassStyle;
import io.github.floatingpointmc.client.nextgen.ui.component.Spring;
import io.github.floatingpointmc.client.nextgen.ui.component.impl.AnimatedButton;
import io.github.floatingpointmc.client.nextgen.ui.component.impl.SliderComponent;
import io.github.floatingpointmc.client.nextgen.ui.font.FontRegistry;
import io.github.floatingpointmc.client.nextgen.ui.font.WrappedText;
import io.github.floatingpointmc.client.nextgen.util.math.MathUtil;
import io.github.floatingpointmc.client.nextgen.util.render.RenderUtil;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.DisconnectionDetails;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Util;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.awt.Color;
import java.net.URI;
import java.nio.file.Path;
import java.util.Locale;

/** Unified pure Liquid Glass disconnected screen with manual + auto reconnect controls. */
public final class FloatDisconnectedScreen extends Screen {
    private static final int INNER_W = ConnectionSession.PANEL_WIDTH - ConnectionSession.PAD * 2;
    private static final int REASON_TOP = 116;
    private static final int REASON_MAX_H = 88;
    private static final int REASON_PAD_X = 12;
    private static final int REASON_PAD_Y = 9;
    private static final int EXTRA_LINK_H = 22;
    private static final int AUTO_CARD_H = 66;
    private static final int BTN_H = 26;
    private static final int BACK_W = 104;
    private static final int RECONNECT_W = 126;

    private final @Nullable Screen parent;
    private final DisconnectionDetails details;
    private final Component buttonText;

    private final Spring entrance;
    private final Spring heightSpring;
    private final Spring accentBlend;
    private final Color prevAccent;
    private final Spring switchSpring;
    private final Spring scrollSpring = new Spring(0f);

    private final WrappedText reasonWrapped;
    private final int reasonBoxH;
    private final int reasonViewportH;
    private final int reasonMaxScroll;
    private int reasonScroll;

    private final SliderComponent delaySlider;
    private final AnimatedButton backButton;
    private final AnimatedButton reconnectButton;
    private final @Nullable AnimatedButton reportButton;
    private final @Nullable AnimatedButton bugLinkButton;

    private final int targetHeight;
    private float currentPanelH;
    private long countdownEndsAtMs;
    private boolean reconnecting;

    private float toggleRectX, toggleRectY, toggleRectW, toggleRectH;
    private float sliderX, sliderY;
    private float extraRowY;

    public FloatDisconnectedScreen(@Nullable Screen parent,
                                   Component title,
                                   DisconnectionDetails details,
                                   Component buttonText) {
        super(title);
        this.parent = parent;
        this.details = details;
        this.buttonText = buttonText;
        ConnectionSession.ensureFallbackFromClient(Minecraft.getInstance());

        String rawReason = details.reason() != null ? details.reason().getString() : "";
        if (rawReason.isBlank()) {
            rawReason = title != null ? title.getString() : LanguageManager.get("connection.status.disconnected");
        }
        this.reasonWrapped = WrappedText.of(FontRegistry.GEIST, rawReason, 4.6f, INNER_W - REASON_PAD_X * 2f);
        int neededH = (int) Math.ceil(reasonWrapped.height()) + REASON_PAD_Y * 2;
        this.reasonBoxH = Math.clamp(neededH, 42, REASON_MAX_H);
        this.reasonViewportH = reasonBoxH - REASON_PAD_Y * 2;
        this.reasonMaxScroll = Math.max(0, (int) Math.ceil(reasonWrapped.height()) - reasonViewportH);

        boolean hasExtra = details.report().isPresent() || details.bugReportLink().isPresent();
        int autoCardSection = ConnectionSession.canReconnect() ? (10 + AUTO_CARD_H) : 0;
        int extraSection = hasExtra ? (8 + EXTRA_LINK_H) : 0;
        this.targetHeight = REASON_TOP + reasonBoxH + extraSection + autoCardSection + 14 + 50;
        this.currentPanelH = targetHeight;

        boolean continuous = ConnectionSession.isContinuousTransition(ConnectionSession.Stage.CONNECTING);
        this.entrance = new Spring(continuous ? 1f : 0f);
        this.heightSpring = new Spring(continuous ? ConnectionSession.lastPanelHeight() : targetHeight);
        this.accentBlend = new Spring(continuous ? 0f : 1f);
        this.prevAccent = new Color(continuous ? ConnectionSession.lastAccentColor() : ConnectionSession.STATUS_DISCONNECTED, true);
        this.switchSpring = new Spring(ConnectionSession.isAutoReconnectEnabled() ? 1f : 0f);

        this.delaySlider = new SliderComponent(
                "connection.autoreconnect.delay",
                INNER_W - 24,
                1, 9, 1,
                ConnectionSession.autoReconnectSeconds(),
                "s",
                val -> {
                    ConnectionSession.setAutoReconnectSeconds((int) Math.round(val));
                    resetCountdown();
                });
        this.delaySlider.setEmphasized(ConnectionSession.isAutoReconnectEnabled());

        this.backButton = new AnimatedButton("connection.back", BACK_W, BTN_H, false, this::onClose);
        this.reconnectButton = new AnimatedButton("connection.reconnect", RECONNECT_W, BTN_H, true, this::reconnectNow);

        Path reportPath = details.report().orElse(null);
        this.reportButton = reportPath != null
                ? new AnimatedButton("connection.open_report", 110, EXTRA_LINK_H, false,
                        () -> Blaze3D.openUri(reportPath.getParent() != null ? reportPath.getParent().toUri() : reportPath.toUri()))
                : null;
        URI bugUri = details.bugReportLink().orElse(null);
        this.bugLinkButton = bugUri != null
                ? new AnimatedButton("connection.bug_report", 110, EXTRA_LINK_H, false,
                        () -> Blaze3D.openUri(bugUri))
                : null;
    }

    @Override
    protected void init() {
        resetCountdown();
    }

    private void resetCountdown() {
        countdownEndsAtMs = Util.getMillis() + ConnectionSession.autoReconnectSeconds() * 1000L;
    }

    private void reconnectNow() {
        if (reconnecting || !ConnectionSession.canReconnect()) return;
        reconnecting = true;
        ConnectionSession.reconnect(minecraft, parent);
    }

    @Override
    public void extractRenderState(@NotNull GuiGraphicsExtractor g) {
        float progress = Math.clamp(entrance.approach(1f), 0f, 1f);
        currentPanelH = heightSpring.approach(targetHeight);
        float blend = Math.clamp(accentBlend.approach(1f), 0f, 1f);
        int accent = MathUtil.interpolate(prevAccent, new Color(ConnectionSession.STATUS_DISCONNECTED, true), blend).getRGB();
        int alpha = Math.round(255f * progress);

        boolean canReconnect = ConnectionSession.canReconnect();
        boolean autoEnabled = ConnectionSession.isAutoReconnectEnabled() && canReconnect;
        long remainingMs = 0L;
        if (autoEnabled && !reconnecting && !delaySlider.isDragging()) {
            remainingMs = Math.max(0L, countdownEndsAtMs - Util.getMillis());
            if (remainingMs <= 0L) {
                reconnectNow();
            }
        } else if (autoEnabled && delaySlider.isDragging()) {
            remainingMs = ConnectionSession.autoReconnectSeconds() * 1000L;
        }

        float scale = ConnectionSession.panelScale(width, height, currentPanelH);
        int mouseX = (int) ((g.mouseX() - ConnectionSession.panelLeft(width, scale)) / scale);
        int mouseY = (int) ((g.mouseY() - ConnectionSession.panelTop(height, currentPanelH, scale)) / scale);

        String subtitle = title != null ? title.getString() : LanguageManager.get("connection.status.disconnected");
        ConnectionSession.beginSharedShell(g, minecraft, width, height, currentPanelH, progress, accent,
                false, subtitle, LanguageManager.get("connection.status.disconnected"));
        try {
            int pad = ConnectionSession.PAD;
            float left = pad;
            float right = ConnectionSession.PANEL_WIDTH - pad;

            // Scrollable disconnect reason card
            RenderUtil.drawRoundedRect(g, left, REASON_TOP, right, REASON_TOP + reasonBoxH, GlassStyle.CONTROL,
                    MathUtil.reAlpha(Colors.INSET, Math.round((Colors.INSET >>> 24) * progress * 0.9f)));
            RenderUtil.drawRoundedOutline(g, left, REASON_TOP, right, REASON_TOP + reasonBoxH, GlassStyle.CONTROL, 0.75f,
                    MathUtil.reAlpha(accent, Math.round(alpha * 0.22f)));

            float displayScroll = Math.clamp(scrollSpring.approach(reasonScroll), 0f, reasonMaxScroll);
            g.enableScissor(Math.round(left + REASON_PAD_X - 2f), REASON_TOP + REASON_PAD_Y,
                    Math.round(right - REASON_PAD_X + 2f), REASON_TOP + reasonBoxH - REASON_PAD_Y);
            try {
                float textY = REASON_TOP + REASON_PAD_Y - displayScroll;
                if (reasonWrapped.height() < reasonViewportH) {
                    textY = REASON_TOP + (reasonBoxH - reasonWrapped.height()) * 0.5f;
                }
                reasonWrapped.draw(g, left + REASON_PAD_X, textY, MathUtil.reAlpha(Colors.PRIMARY, alpha));
            } finally {
                g.disableScissor();
            }

            if (reasonMaxScroll > 0) {
                float track = reasonViewportH;
                float total = (float) Math.ceil(reasonWrapped.height());
                float thumb = Math.max(10f, track * track / total);
                float thumbY = REASON_TOP + REASON_PAD_Y + (track - thumb) * displayScroll / reasonMaxScroll;
                RenderUtil.drawRoundedRect(g, right - 5f, thumbY, right - 3.5f, thumbY + thumb, 0.75f,
                        MathUtil.reAlpha(Colors.SECONDARY, Math.round(alpha * 0.45f)));
            }

            float cursorY = REASON_TOP + reasonBoxH;

            // Optional crash report / bug report buttons
            if (reportButton != null || bugLinkButton != null) {
                cursorY += 8f;
                extraRowY = cursorY;
                float rx = left;
                if (reportButton != null) {
                    reportButton.draw(g, Math.round(rx), Math.round(extraRowY), mouseX, mouseY);
                    rx += 116f;
                }
                if (bugLinkButton != null) {
                    bugLinkButton.draw(g, Math.round(rx), Math.round(extraRowY), mouseX, mouseY);
                }
                cursorY += EXTRA_LINK_H;
            }

            // Auto Reconnect control card with abstracted SliderComponent (1..9s)
            if (canReconnect) {
                cursorY += 10f;
                float cardTop = cursorY;
                float cardBottom = cardTop + AUTO_CARD_H;
                RenderUtil.drawRoundedRect(g, left, cardTop, right, cardBottom, GlassStyle.CONTROL,
                        MathUtil.reAlpha(Colors.INSET, Math.round((Colors.INSET >>> 24) * progress * 0.92f)));
                RenderUtil.drawRoundedOutline(g, left, cardTop, right, cardBottom, GlassStyle.CONTROL, 0.75f,
                        MathUtil.reAlpha(autoEnabled ? Colors.CLICK_ACTIVE : Colors.DIVIDER,
                                Math.round(alpha * (autoEnabled ? 0.42f : 0.20f))));

                // Toggle header row
                float toggleX = right - 12f - 22f;
                float toggleY = cardTop + 10f;
                toggleRectX = left + 12f;
                toggleRectY = cardTop + 6f;
                toggleRectW = INNER_W - 24f;
                toggleRectH = 20f;

                String autoLabel = LanguageManager.get("connection.autoreconnect");
                FontRegistry.GEIST_BOLD.drawString(g, autoLabel, 4.7f, left + 12f, cardTop + 10.5f,
                        MathUtil.reAlpha(autoEnabled ? Colors.PRIMARY : Colors.SECONDARY, alpha), false);

                String stateText = autoEnabled
                        ? String.format(Locale.ROOT, LanguageManager.get("connection.autoreconnect.countdown"), remainingMs / 1000.0)
                        : LanguageManager.get("connection.autoreconnect.off");
                float sw = FontRegistry.GEIST.width(stateText, 4.1f);
                FontRegistry.GEIST.drawString(g, stateText, 4.1f, toggleX - sw - 8f, cardTop + 11.5f,
                        MathUtil.reAlpha(autoEnabled ? Colors.CLICK_ACTIVE : Colors.MENU_CAPTION, alpha), false);

                float knobT = Math.clamp(switchSpring.approach(autoEnabled ? 1f : 0f), 0f, 1f);
                int trackCol = MathUtil.interpolate(new Color(Colors.CONTROL_OFF, true),
                        new Color(Colors.CLICK_ACTIVE, true), knobT).getRGB();
                RenderUtil.drawRoundedRect(g, toggleX, toggleY, toggleX + 22f, toggleY + 12f, 6f,
                        MathUtil.reAlpha(trackCol, alpha));
                float knobX = toggleX + 2f + 10f * knobT;
                RenderUtil.drawRoundedRect(g, knobX, toggleY + 2f, knobX + 8f, toggleY + 10f, 4f,
                        MathUtil.reAlpha(Colors.PRIMARY, alpha));

                // Abstracted SliderComponent (1..9s, default 5s)
                sliderX = left + 12f;
                sliderY = cardTop + 31f;
                delaySlider.setEmphasized(autoEnabled);
                delaySlider.draw(g, Math.round(sliderX), Math.round(sliderY), mouseX, mouseY, progress);

                // Subtle bottom countdown drain hairline
                if (autoEnabled) {
                    float totalMs = Math.max(1f, ConnectionSession.autoReconnectSeconds() * 1000f);
                    float ratio = Math.clamp(remainingMs / totalMs, 0f, 1f);
                    float barLeft = left + 8f;
                    float barRight = barLeft + (INNER_W - 16f) * ratio;
                    if (ratio > 0.005f) {
                        RenderUtil.drawRoundedGradientHorizontal(g, barLeft, cardBottom - 2f, Math.max(barLeft + 2f, barRight),
                                Math.round(cardBottom - 0.5f), 1,
                                MathUtil.reAlpha(Colors.MAIN_THEME, alpha), MathUtil.reAlpha(Colors.CLICK_ACTIVE, alpha));
                    }
                }
            }

            // Footer divider + buttons
            int divY = Math.round(currentPanelH - 50f);
            g.fill(pad, divY, ConnectionSession.PANEL_WIDTH - pad, divY + 1,
                    MathUtil.reAlpha(Colors.DIVIDER, Math.round((Colors.DIVIDER >>> 24) * progress)));

            int btnY = Math.round(currentPanelH - 38f);
            backButton.draw(g, pad, btnY, mouseX, mouseY);
            if (canReconnect) {
                reconnectButton.draw(g, ConnectionSession.PANEL_WIDTH - pad - RECONNECT_W, btnY, mouseX, mouseY);
            }
        } finally {
            g.pose().popMatrix();
        }

        ConnectionSession.recordRenderFrame(ConnectionSession.Stage.DISCONNECTED, currentPanelH, accent);
    }

    private double[] toLocal(double screenX, double screenY) {
        float scale = ConnectionSession.panelScale(width, height, currentPanelH);
        return new double[]{
                (screenX - ConnectionSession.panelLeft(width, scale)) / scale,
                (screenY - ConnectionSession.panelTop(height, currentPanelH, scale)) / scale
        };
    }

    @Override
    public boolean mouseClicked(@NotNull MouseButtonEvent event, boolean doubleClick) {
        if (!event.isLeftMouse()) return false;
        double[] p = toLocal(event.x(), event.y());
        double mx = p[0];
        double my = p[1];

        if (ConnectionSession.canReconnect()) {
            if (MathUtil.isHovered(toggleRectX, toggleRectY, toggleRectX + toggleRectW, toggleRectY + toggleRectH, mx, my)) {
                boolean next = !ConnectionSession.isAutoReconnectEnabled();
                ConnectionSession.setAutoReconnectEnabled(next);
                resetCountdown();
                return true;
            }
            if (delaySlider.mouseClicked(sliderX, sliderY, mx, my)) {
                return true;
            }
            reconnectButton.click(ConnectionSession.PANEL_WIDTH - ConnectionSession.PAD - RECONNECT_W,
                    Math.round(currentPanelH - 38f), mx, my);
        }

        float rx = ConnectionSession.PAD;
        if (reportButton != null) {
            reportButton.click(rx, extraRowY, mx, my);
            rx += 116f;
        }
        if (bugLinkButton != null) {
            bugLinkButton.click(rx, extraRowY, mx, my);
        }

        backButton.click(ConnectionSession.PAD, Math.round(currentPanelH - 38f), mx, my);
        return true;
    }

    @Override
    public boolean mouseDragged(@NotNull MouseButtonEvent event, double dragX, double dragY) {
        if (delaySlider.isDragging()) {
            double[] p = toLocal(event.x(), event.y());
            return delaySlider.mouseDragged(sliderX, p[0]);
        }
        return super.mouseDragged(event, dragX, dragY);
    }

    @Override
    public boolean mouseReleased(@NotNull MouseButtonEvent event) {
        delaySlider.mouseReleased();
        return super.mouseReleased(event);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        if (reasonMaxScroll > 0) {
            reasonScroll = Math.clamp(reasonScroll - (int) Math.round(scrollY * 14.0), 0, reasonMaxScroll);
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
    }

    @Override
    public boolean keyPressed(@NotNull KeyEvent event) {
        if (event.isEscape()) {
            onClose();
            return true;
        }
        if (event.isConfirmation() && ConnectionSession.canReconnect()) {
            reconnectNow();
            return true;
        }
        return super.keyPressed(event);
    }

    @Override
    public void onClose() {
        minecraft.gui.setScreen(ConnectionSession.resolveReturnScreen(parent));
    }

    @Override
    public @NotNull Component getNarrationMessage() {
        return Component.empty().append(title).append(": ").append(details.reason());
    }
}
