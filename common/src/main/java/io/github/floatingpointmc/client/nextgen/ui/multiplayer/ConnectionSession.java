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

import com.mojang.authlib.GameProfile;
import io.github.floatingpointmc.client.nextgen.language.LanguageManager;
import io.github.floatingpointmc.client.nextgen.module.impl.render.hud.MediaHud;
import io.github.floatingpointmc.client.nextgen.ui.clickui.Colors;
import io.github.floatingpointmc.client.nextgen.ui.component.GlassStyle;
import io.github.floatingpointmc.client.nextgen.ui.font.FontRegistry;
import io.github.floatingpointmc.client.nextgen.ui.mainmenu.FloatTitleScreen;
import io.github.floatingpointmc.client.nextgen.util.math.MathUtil;
import io.github.floatingpointmc.client.nextgen.util.render.BlurUtil;
import io.github.floatingpointmc.client.nextgen.util.render.RenderUtil;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.PlayerFaceExtractor;
import net.minecraft.client.gui.screens.ConnectScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.multiplayer.JoinMultiplayerScreen;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.multiplayer.TransferState;
import net.minecraft.client.multiplayer.resolver.ServerAddress;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Util;
import org.jetbrains.annotations.Nullable;

import java.awt.Color;
import java.util.function.Supplier;

/** Shared state and pure Liquid Glass shell linking ConnectScreen and DisconnectedScreen. */
public final class ConnectionSession {
    public static final Identifier BACKGROUND = Identifier.fromNamespaceAndPath("floatclient_nextgen", "mainmenu/background.png");
    public static final int PANEL_WIDTH = 420;
    public static final int PAD = 22;
    public static final int CONNECTING_HEIGHT = 200;
    public static final int HEADER_BOTTOM = 110;
    public static final int STATUS_CONNECTING = Colors.CLICK_ACTIVE;
    public static final int STATUS_DISCONNECTED = 0xFFEA6E7E;
    public static final int DEFAULT_AUTO_RECONNECT_SECONDS = 5;

    public enum Stage {
        NONE, CONNECTING, DISCONNECTED
    }

    private static @Nullable ServerAddress lastAddress;
    private static @Nullable ServerData lastServerData;
    private static @Nullable Screen returnParent;
    private static boolean lastQuickPlay;
    private static @Nullable TransferState lastTransferState;
    private static long attemptStartedMs = Util.getMillis();

    private static boolean autoReconnectEnabled;
    private static int autoReconnectSeconds = DEFAULT_AUTO_RECONNECT_SECONDS;

    private static Stage activeStage = Stage.NONE;
    private static long lastRenderMs;
    private static float lastPanelHeight = CONNECTING_HEIGHT;
    private static int lastAccentColor = STATUS_CONNECTING;

    private static @Nullable GameProfile cachedProfile;
    private static @Nullable Supplier<Identifier> cachedSkin;

    private ConnectionSession() {
    }

    public static void recordAttempt(@Nullable Screen parent,
                                     @Nullable ServerAddress address,
                                     @Nullable ServerData serverData,
                                     boolean quickPlay,
                                     @Nullable TransferState transferState) {
        returnParent = (parent instanceof JoinMultiplayerScreen || parent instanceof ConnectScreen
                || parent instanceof FloatDisconnectedScreen) ? null : parent;
        lastAddress = address;
        lastServerData = serverData;
        lastQuickPlay = quickPlay;
        lastTransferState = transferState;
        attemptStartedMs = Util.getMillis();
    }

    public static void ensureFallbackFromClient(Minecraft mc) {
        if (lastAddress == null && mc.getCurrentServer() != null) {
            lastServerData = mc.getCurrentServer();
            lastAddress = ServerAddress.parseString(lastServerData.ip);
        }
    }

    public static long attemptStartedMs() {
        return attemptStartedMs;
    }

    public static boolean isAutoReconnectEnabled() {
        return autoReconnectEnabled;
    }

    public static void setAutoReconnectEnabled(boolean enabled) {
        autoReconnectEnabled = enabled;
    }

    public static int autoReconnectSeconds() {
        return autoReconnectSeconds;
    }

    public static void setAutoReconnectSeconds(int seconds) {
        autoReconnectSeconds = Math.clamp(seconds, 1, 9);
    }

    public static boolean isContinuousTransition(Stage fromExpected) {
        return activeStage == fromExpected && (Util.getMillis() - lastRenderMs) < 1500L;
    }

    public static float lastPanelHeight() {
        return lastPanelHeight;
    }

    public static int lastAccentColor() {
        return lastAccentColor;
    }

    public static void recordRenderFrame(Stage stage, float panelHeight, int accentColor) {
        activeStage = stage;
        lastRenderMs = Util.getMillis();
        lastPanelHeight = panelHeight;
        lastAccentColor = accentColor;
    }

    public static boolean canReconnect() {
        return lastAddress != null && lastServerData != null;
    }

    public static @Nullable Screen returnParent() {
        return returnParent;
    }

    public static Screen resolveReturnScreen(@Nullable Screen candidate) {
        Screen chosen = candidate;
        if (chosen == null || chosen instanceof JoinMultiplayerScreen
                || chosen instanceof ConnectScreen || chosen instanceof FloatDisconnectedScreen) {
            chosen = returnParent;
        }
        if (chosen == null || chosen instanceof JoinMultiplayerScreen
                || chosen instanceof ConnectScreen || chosen instanceof FloatDisconnectedScreen) {
            return new FloatMultiplayerScreen(new FloatTitleScreen(false));
        }
        return chosen;
    }

    public static void reconnect(Minecraft mc, @Nullable Screen fallbackParent) {
        if (!canReconnect()) return;
        ConnectScreen.startConnecting(resolveReturnScreen(fallbackParent), mc,
                lastAddress, lastServerData, lastQuickPlay, lastTransferState);
    }

    public static String displayServerName() {
        if (lastServerData != null && lastServerData.name != null && !lastServerData.name.isBlank()) {
            return lastServerData.name;
        }
        if (lastAddress != null && lastAddress.getHost() != null && !lastAddress.getHost().isBlank()) {
            return lastAddress.getHost();
        }
        return LanguageManager.get("connection.unknown_server");
    }

    public static String displayAddressAndPort() {
        ServerAddress addr = lastAddress;
        if (addr == null && lastServerData != null && lastServerData.ip != null && !lastServerData.ip.isBlank()) {
            addr = ServerAddress.parseString(lastServerData.ip);
        }
        if (addr == null || addr.getHost() == null || addr.getHost().isBlank()) {
            return "—";
        }
        return addr.getHost() + ":" + addr.getPort();
    }

    public static Identifier playerSkin(Minecraft mc) {
        GameProfile current = mc.getGameProfile();
        if (cachedSkin == null || !current.equals(cachedProfile)) {
            cachedProfile = current;
            var lookup = mc.getSkinManager().createLookup(current, false);
            cachedSkin = () -> lookup.get().body().texturePath();
        }
        return cachedSkin.get();
    }

    public static float panelScale(int screenW, int screenH, float panelH) {
        float sx = Math.max(1f, screenW - 24f) / PANEL_WIDTH;
        float sy = Math.max(1f, screenH - 24f) / Math.max(1f, panelH);
        return Math.min(1f, Math.min(sx, sy));
    }

    public static float panelLeft(int screenW, float scale) {
        return (screenW - PANEL_WIDTH * scale) * 0.5f;
    }

    public static float panelTop(int screenH, float panelH, float scale) {
        return (screenH - panelH * scale) * 0.5f;
    }

    /**
     * Draws the backdrop, Liquid Glass shell, persistent header, and SERVER/IGN metadata strip.
     * Caller is responsible for popping {@code graphics.pose()} after drawing body and footer.
     */
    public static void beginSharedShell(GuiGraphicsExtractor g, Minecraft mc,
                                        int screenW, int screenH, float panelH,
                                        float progress, int accentColor,
                                        boolean connecting, String subtitle, String pillLabel) {
        RenderUtil.drawImage(g, BACKGROUND, 0, 0, screenW, screenH);
        g.fill(0, 0, screenW, screenH, 0x4C0A0A10);

        float scale = panelScale(screenW, screenH, panelH);
        float lift = (1f - progress) * 8f;
        int alpha = Math.round(255f * progress);

        g.pose().pushMatrix();
        g.pose().translate(panelLeft(screenW, scale), panelTop(screenH, panelH, scale) + lift).scale(scale);

        BlurUtil.liquidGlassPanel(g, RenderUtil.glassMask(g, 0, 0, PANEL_WIDTH, panelH, GlassStyle.PANEL, alpha));
        RenderUtil.glass(g, 0, 0, PANEL_WIDTH, panelH, GlassStyle.PANEL,
                MathUtil.reAlpha(Colors.PANEL, Math.round((Colors.PANEL >>> 24) * progress)));

        // Top accent hairline tying the state transition cleanly across both screens
        RenderUtil.drawRoundedRect(g, PAD, 0f, PANEL_WIDTH - PAD, 1.5f, 0.75f,
                MathUtil.reAlpha(accentColor, Math.round(alpha * 0.65f)));

        // Left 28x28 status emblem
        float iconX = PAD;
        float iconY = 21f;
        float iconSize = 28f;
        Color accentCol = new Color(accentColor, true);
        RenderUtil.drawRoundedRect(g, iconX, iconY, iconX + iconSize, iconY + iconSize, GlassStyle.CONTROL,
                MathUtil.reAlpha(MathUtil.interpolate(new Color(Colors.INSET, true), accentCol, 0.16f).getRGB(),
                        Math.round(alpha * 0.85f)));
        RenderUtil.drawRoundedOutline(g, iconX, iconY, iconX + iconSize, iconY + iconSize, GlassStyle.CONTROL, 0.75f,
                MathUtil.reAlpha(accentColor, Math.round(alpha * 0.36f)));

        if (connecting) {
            double t = Util.getMillis() / 220.0;
            float barW = 2.6f;
            float gap = 2.4f;
            float startX = iconX + (iconSize - (barW * 3 + gap * 2)) * 0.5f;
            float centerY = iconY + iconSize * 0.5f;
            for (int i = 0; i < 3; i++) {
                float wave = (float) (0.35 + 0.65 * (0.5 + 0.5 * Math.sin(t - i * 1.15)));
                float h = 4.5f + 8.5f * wave;
                float bx = startX + i * (barW + gap);
                RenderUtil.drawRoundedRect(g, bx, centerY - h * 0.5f, bx + barW, centerY + h * 0.5f, barW * 0.5f,
                        MathUtil.reAlpha(accentColor, Math.round(alpha * (0.65f + 0.35f * wave))));
            }
        } else {
            float cx = iconX + iconSize * 0.5f;
            RenderUtil.drawRoundedRect(g, cx - 1.3f, iconY + 7f, cx + 1.3f, iconY + 16.5f, 1.3f,
                    MathUtil.reAlpha(accentColor, alpha));
            RenderUtil.drawRoundedRect(g, cx - 1.4f, iconY + 19.2f, cx + 1.4f, iconY + 22f, 1.4f,
                    MathUtil.reAlpha(accentColor, alpha));
        }

        // Top-right status capsule pill
        float pillTextW = FontRegistry.GEIST_BOLD.width(pillLabel, 4.0f);
        float pillW = pillTextW + 20f;
        float pillH = 16f;
        float pillX = PANEL_WIDTH - PAD - pillW;
        float pillY = 23f;
        RenderUtil.drawRoundedRect(g, pillX, pillY, pillX + pillW, pillY + pillH, 8f,
                MathUtil.reAlpha(accentColor, Math.round(alpha * 0.16f)));
        RenderUtil.drawRoundedOutline(g, pillX, pillY, pillX + pillW, pillY + pillH, 8f, 0.75f,
                MathUtil.reAlpha(accentColor, Math.round(alpha * 0.48f)));
        float pulse = connecting ? (float) (0.55 + 0.45 * Math.sin(Util.getMillis() / 320.0)) : 1f;
        RenderUtil.drawRoundedRect(g, pillX + 6f, pillY + 5.75f, pillX + 10.5f, pillY + 10.25f, 2.25f,
                MathUtil.reAlpha(accentColor, Math.round(alpha * pulse)));
        FontRegistry.GEIST_BOLD.drawString(g, pillLabel, 4.0f, pillX + 14f,
                pillY + (pillH - FontRegistry.GEIST_BOLD.height(pillLabel, 4.0f)) * 0.5f,
                MathUtil.reAlpha(accentColor, alpha), false);

        // Server name + subtitle
        float titleX = PAD + 38f;
        float titleMaxW = Math.max(40f, pillX - titleX - 10f);
        String serverName = MediaHud.fitText(FontRegistry.GEIST_BOLD, displayServerName(), 7.2f, titleMaxW);
        FontRegistry.GEIST_BOLD.drawString(g, serverName, 7.2f, titleX, 18.5f,
                MathUtil.reAlpha(Colors.MENU_TITLE, alpha), false);
        String subFitted = MediaHud.fitText(FontRegistry.GEIST, subtitle, 4.4f, titleMaxW);
        FontRegistry.GEIST.drawString(g, subFitted, 4.4f, titleX, 36f,
                MathUtil.reAlpha(Colors.MENU_CAPTION, alpha), false);

        // Persistent 2-column metadata strip: Server Address:Port | IGN
        float metaTop = 62f;
        float metaH = 44f;
        float metaLeft = PAD;
        float metaRight = PANEL_WIDTH - PAD;
        float metaW = metaRight - metaLeft;
        RenderUtil.drawRoundedRect(g, metaLeft, metaTop, metaRight, metaTop + metaH, GlassStyle.CONTROL,
                MathUtil.reAlpha(Colors.INSET, Math.round((Colors.INSET >>> 24) * progress)));
        RenderUtil.drawRoundedOutline(g, metaLeft, metaTop, metaRight, metaTop + metaH, GlassStyle.CONTROL, 0.75f,
                MathUtil.reAlpha(Colors.DIVIDER, Math.round((Colors.DIVIDER >>> 24) * progress)));

        float divX = metaLeft + Math.round(metaW * 0.59f);
        g.fill(Math.round(divX), Math.round(metaTop + 9f), Math.round(divX) + 1, Math.round(metaTop + metaH - 9f),
                MathUtil.reAlpha(Colors.DIVIDER, Math.round((Colors.DIVIDER >>> 24) * progress)));

        // Left: Server Address & Port
        float leftColX = metaLeft + 12f;
        float leftColMaxW = divX - leftColX - 10f;
        FontRegistry.GEIST.drawString(g, LanguageManager.get("connection.meta.server"), 3.4f,
                leftColX, metaTop + 9f, MathUtil.reAlpha(Colors.MENU_CAPTION, alpha), false);
        String addrText = MediaHud.fitText(FontRegistry.GEIST_BOLD, displayAddressAndPort(), 4.8f, leftColMaxW);
        FontRegistry.GEIST_BOLD.drawString(g, addrText, 4.8f,
                leftColX, metaTop + 21f, MathUtil.reAlpha(Colors.PRIMARY, alpha), false);

        // Right: Player IGN + avatar
        float rightColX = divX + 12f;
        float rightColMaxW = metaRight - rightColX - 12f;
        FontRegistry.GEIST.drawString(g, LanguageManager.get("connection.meta.ign"), 3.4f,
                rightColX, metaTop + 9f, MathUtil.reAlpha(Colors.MENU_CAPTION, alpha), false);
        if (progress > 0.25f) {
            int faceTint = MathUtil.reAlpha(0xFFFFFFFF, alpha);
            PlayerFaceExtractor.extractRenderState(g, playerSkin(mc),
                    Math.round(rightColX), Math.round(metaTop + 21.5f), 12, true, false, faceTint);
            RenderUtil.drawRoundedOutline(g, rightColX, metaTop + 21.5f, rightColX + 12f, metaTop + 33.5f, 1.5f, 0.75f,
                    MathUtil.reAlpha(0x36FFFFFF, Math.round(0x36 * progress)));
        }
        String ignText = MediaHud.fitText(FontRegistry.GEIST_BOLD, mc.getUser().getName(), 4.8f,
                Math.max(20f, rightColMaxW - 18f));
        FontRegistry.GEIST_BOLD.drawString(g, ignText, 4.8f,
                rightColX + 17f, metaTop + 21f, MathUtil.reAlpha(Colors.PRIMARY, alpha), false);
    }
}
