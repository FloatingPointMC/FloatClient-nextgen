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

package io.github.floatingpointmc.client.nextgen.ui.mainmenu;

import com.mojang.blaze3d.Blaze3D;
import io.github.floatingpointmc.client.nextgen.FloatClientNextgen;
import io.github.floatingpointmc.client.nextgen.irc.IRCGame;
import io.github.floatingpointmc.client.nextgen.language.LanguageManager;
import io.github.floatingpointmc.client.nextgen.ui.account.AccountScreen;
import io.github.floatingpointmc.client.nextgen.ui.clickui.Colors;
import io.github.floatingpointmc.client.nextgen.ui.component.GlassStyle;
import io.github.floatingpointmc.client.nextgen.ui.component.Spring;
import io.github.floatingpointmc.client.nextgen.ui.component.impl.AnimatedButton;
import io.github.floatingpointmc.client.nextgen.ui.font.FontRegistry;
import io.github.floatingpointmc.client.nextgen.ui.irc.IRCScreen;
import io.github.floatingpointmc.client.nextgen.ui.multiplayer.FloatMultiplayerScreen;
import io.github.floatingpointmc.client.nextgen.ui.world.FloatSelectWorldScreen;
import io.github.floatingpointmc.client.nextgen.util.math.MathUtil;
import io.github.floatingpointmc.client.nextgen.util.render.BlurUtil;
import io.github.floatingpointmc.client.nextgen.util.render.RenderUtil;
import net.minecraft.SharedConstants;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.options.OptionsScreen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import org.jetbrains.annotations.NotNull;

import java.awt.Color;
import java.net.URI;

public class FloatTitleScreen extends Screen {
    private static final Identifier BACKGROUND = Identifier.fromNamespaceAndPath("floatclient_nextgen", "mainmenu/background.png");
    private static final Identifier ICON = Identifier.fromNamespaceAndPath("floatclient_nextgen", "icons/icon.png");
    private static final int PANEL_WIDTH = 160;
    private static final int PANEL_HEIGHT = 143;
    private static final int PANEL_RADIUS = GlassStyle.PANEL;
    private static final int BUTTON_WIDTH = 140;
    private static final int BUTTON_X = (PANEL_WIDTH - BUTTON_WIDTH) / 2;
    static final float BUTTON_RADIUS = GlassStyle.nested(PANEL_RADIUS, BUTTON_X);
    private static final int GAP = 8;
    private static final int PLAY_Y = 42;
    private static final int MULTIPLAYER_Y = PLAY_Y + 26 + GAP;
    private static final int ACTION_Y = MULTIPLAYER_Y + 26 + GAP;
    private static final int QUIT_X = BUTTON_X + (BUTTON_WIDTH + GAP) / 2;
    private static final int ACCOUNT_Y = 10;
    private static final int UPDATE_AVAILABLE_COLOR = 0xFFEA5D6E;
    private static final int UPDATE_LATEST_COLOR = 0xFF5AD27D;
    private final TitleButton singleplayer = new TitleButton("menu.singleplayer", BUTTON_WIDTH, 26, true,
            () -> minecraft.gui.setScreen(new FloatSelectWorldScreen(new FloatTitleScreen(false))),
            Identifier.fromNamespaceAndPath("floatclient_nextgen", "mainmenu/singleplayer.png"));
    private final TitleButton multiplayer = new TitleButton("menu.multiplayer", BUTTON_WIDTH, 26, false,
            () -> minecraft.gui.setScreen(new FloatMultiplayerScreen(new FloatTitleScreen(false))),
            Identifier.fromNamespaceAndPath("floatclient_nextgen", "mainmenu/multiplayer.png"));
    private final AccountButton account = new AccountButton(() -> minecraft.gui.setScreen(new AccountScreen()));
    private final IrcButton irc = new IrcButton(() -> minecraft.gui.setScreen(new IRCScreen(this)));
    private final TitleButton settings = new TitleButton("menu.options",
            () -> minecraft.gui.setScreen(new OptionsScreen(this, minecraft.options)));
    private final TitleButton quit = new TitleButton("menu.quit", minecraft::stop);
    private final Spring entrance;
    private final AnimatedButton[] tabOrder = {singleplayer, multiplayer, settings, quit, irc, account};
    private int focused = -1;
    private int menuX, top, accountRight, ircRight;
    private float updateX, updateY, updateRight, updateBottom;
    private float scale = 1;

    public FloatTitleScreen(boolean fading) {
        super(Component.literal("Float Title Screen"));
        entrance = new Spring(fading ? 0 : 1);
        UpdateChecker.checkAsync();
    }

    private static final class IrcButton extends AnimatedButton {
        private static final int STATUS_ONLINE = 0xFF5AD27D;
        private static final int STATUS_BUSY = 0xFFE6B450;

        IrcButton(@NotNull Runnable action) {
            super("irc", 0, AccountButton.HEIGHT, false, action);
        }

        private String label() {
            String username = IRCGame.onlineUsername();
            return username == null ? LanguageManager.get("menu.irc.guest")
                    : LanguageManager.get("menu.irc").formatted(username);
        }

        private float pillWidth(float maxWidth) {
            String text = fitLabel(label(), Math.max(0f, maxWidth - 28f));
            return Math.min(maxWidth, FontRegistry.GEIST.width(text, 5.2f) + 28f);
        }

        private String fitLabel(String text, float maxTextW) {
            if (FontRegistry.GEIST.width(text, 5.2f) <= maxTextW) return text;
            String ellipsis = LanguageManager.get("gui.ellipsis");
            int end = text.length();
            while (end > 0 && FontRegistry.GEIST.width(text.substring(0, end) + ellipsis, 5.2f) > maxTextW) {
                end--;
            }
            return text.substring(0, end) + ellipsis;
        }

        @Override
        protected float radius() {
            return AccountButton.HEIGHT / 2f;
        }

        void drawPill(GuiGraphicsExtractor graphics, int right, int y, int mouseX, int mouseY, float maxWidth) {
            float w = pillWidth(maxWidth);
            float left = right - w;
            hovered = MathUtil.isHovered(left, y, right, y + AccountButton.HEIGHT, mouseX, mouseY);
            emphasis = highlight.approach(hovered ? 1 : focused ? .55f : 0);
            Color fill = MathUtil.interpolate(new Color(0x3612141E, true), new Color(0x58242838, true), emphasis);
            RenderUtil.glass(graphics, left, y, right, y + AccountButton.HEIGHT, radius(), fill.getRGB());
            if (focused) {
                RenderUtil.drawRoundedOutline(graphics, left, y, right, y + AccountButton.HEIGHT,
                        radius(), 1.25f, Colors.CLICK_ACTIVE);
            }
            int dotColor = IRCGame.onlineUsername() != null ? STATUS_ONLINE
                    : IRCGame.hasSession() ? STATUS_BUSY : Colors.CLICK_ICON;
            float dotY = y + AccountButton.HEIGHT / 2f;
            RenderUtil.drawRoundedRect(graphics, left + 9, dotY - 2.5f, left + 14, dotY + 2.5f, 2.5f, dotColor);
            String text = fitLabel(label(), Math.max(0f, w - 28f));
            FontRegistry.GEIST.drawString(graphics, text, 5.2f, left + 19,
                    y + (AccountButton.HEIGHT - FontRegistry.GEIST.height(text, 5.2f)) / 2f, Colors.MENU_LABEL, false);
        }

        void clickPill(int right, int y, double mouseX, double mouseY, float maxWidth) {
            float left = right - pillWidth(maxWidth);
            if (MathUtil.isHovered(left, y, right, y + AccountButton.HEIGHT, mouseX, mouseY)) {
                activate();
            }
        }
    }

    @Override
    public void extractRenderState(@NotNull GuiGraphicsExtractor graphics) {
        RenderUtil.drawImage(graphics, BACKGROUND, 0, 0, width, height);
        graphics.fill(0, 0, width, height, 0x420A0A10);
        // Keep the profile, menu and footer in separate bands on compact windows.
        scale = Math.min(1f, Math.min(width / 320f, height / 228f));
        int canvasWidth = Math.round(width / scale), canvasHeight = Math.round(height / scale);
        graphics.pose().pushMatrix();
        graphics.pose().scale(scale);
        float progress = entrance.approach(1);
        menuX = Math.round(canvasWidth * 0.09f - 16 * (1 - progress));
        top = (canvasHeight - PANEL_HEIGHT) / 2;
        accountRight = canvasWidth - 16;
        ircRight = accountRight - (int) Math.ceil(account.profileWidth()) - 8;
        float ircMaxW = Math.max(64f, ircRight - 16f);
        float ircW = irc.pillWidth(ircMaxW);
        int mouseX = (int) (graphics.mouseX() / scale), mouseY = (int) (graphics.mouseY() / scale);
        BlurUtil.liquidGlassPanel(graphics,
                RenderUtil.glassMask(graphics, menuX, top, menuX + PANEL_WIDTH, top + PANEL_HEIGHT, PANEL_RADIUS, 255),
                RenderUtil.glassMask(graphics, accountRight - account.profileWidth(), ACCOUNT_Y, accountRight,
                        ACCOUNT_Y + AccountButton.HEIGHT, account.radius(), 255),
                RenderUtil.glassMask(graphics, ircRight - ircW, ACCOUNT_Y, ircRight,
                        ACCOUNT_Y + AccountButton.HEIGHT, irc.radius(), 255));
        RenderUtil.glass(graphics, menuX, top, menuX + PANEL_WIDTH, top + PANEL_HEIGHT, PANEL_RADIUS, Colors.PANEL);
        RenderUtil.drawImage(graphics, ICON, menuX + 13, top + 10, 26, 26);
        FontRegistry.GEIST_BOLD.drawString(graphics, "Float", 7.5f, menuX + 42, top + 6, Colors.MENU_TITLE);
        FontRegistry.GEIST.drawString(graphics, "Nextgen", 3.5f, menuX + 43, top + 25, Colors.MENU_CAPTION);
        account.draw(graphics, accountRight, ACCOUNT_Y, mouseX, mouseY);
        irc.drawPill(graphics, ircRight, ACCOUNT_Y, mouseX, mouseY, ircMaxW);
        singleplayer.draw(graphics, menuX + BUTTON_X, top + PLAY_Y, mouseX, mouseY);
        multiplayer.draw(graphics, menuX + BUTTON_X, top + MULTIPLAYER_Y, mouseX, mouseY);
        settings.draw(graphics, menuX + BUTTON_X, top + ACTION_Y, mouseX, mouseY);
        quit.draw(graphics, menuX + QUIT_X, top + ACTION_Y, mouseX, mouseY);
        String clientVer = "%s %s%s".formatted(FloatClientNextgen.NAME, FloatClientNextgen.EDITION, FloatClientNextgen.VERSION);
        String mcSuffix = "  ·  Minecraft " + SharedConstants.getCurrentVersion().name();
        UpdateChecker.Status updateStatus = UpdateChecker.status();
        String statusText = switch (updateStatus) {
            case UPDATE_AVAILABLE -> LanguageManager.get("menu.update.available");
            case LATEST -> LanguageManager.get("menu.update.latest");
            default -> null;
        };
        String fullLine = statusText != null ? clientVer + " (" + statusText + ")" + mcSuffix : clientVer + mcSuffix;
        float size = Math.min(3f, 3f * (canvasWidth - 32) / FontRegistry.GEIST.width(fullLine, 3));
        float vx = 16f;
        float vy = canvasHeight - 29f;
        FontRegistry.GEIST.drawString(graphics, clientVer, size, vx, vy, Colors.MENU_CAPTION, false);
        vx += FontRegistry.GEIST.width(clientVer, size);
        updateX = updateY = updateRight = updateBottom = 0f;
        if (statusText != null) {
            String openParen = " (";
            FontRegistry.GEIST.drawString(graphics, openParen, size, vx, vy, Colors.MENU_CAPTION, false);
            vx += FontRegistry.GEIST.width(openParen, size);
            int statusColor = updateStatus == UpdateChecker.Status.UPDATE_AVAILABLE
                    ? UPDATE_AVAILABLE_COLOR
                    : UPDATE_LATEST_COLOR;
            FontRegistry.GEIST.drawString(graphics, statusText, size, vx, vy, statusColor, false);
            float statusW = FontRegistry.GEIST.width(statusText, size);
            if (updateStatus == UpdateChecker.Status.UPDATE_AVAILABLE) {
                updateX = vx;
                updateY = vy;
                updateRight = vx + statusW;
                updateBottom = vy + FontRegistry.GEIST.height(statusText, size) + 2f;
            }
            vx += statusW;
            String closeParen = ")";
            FontRegistry.GEIST.drawString(graphics, closeParen, size, vx, vy, Colors.MENU_CAPTION, false);
            vx += FontRegistry.GEIST.width(closeParen, size);
        }
        FontRegistry.GEIST.drawString(graphics, mcSuffix, size, vx, vy, Colors.MENU_CAPTION, false);
        FontRegistry.GEIST.drawString(graphics, "© 2026 FloatingPoint-MC", 3, 16, canvasHeight - 19, Colors.MENU_CAPTION, false);
        String credits = Component.translatable("title.credits").getString();
        FontRegistry.GEIST.drawString(graphics, credits, 3, canvasWidth - FontRegistry.GEIST.width(credits, 3) - 16,
                canvasHeight - 19, Colors.MENU_CAPTION, false);
        graphics.pose().popMatrix();
    }

    private void focus(int index) {
        if (focused >= 0) tabOrder[focused].setFocused(false);
        focused = index;
        if (focused >= 0) tabOrder[focused].setFocused(true);
    }

    @Override
    public boolean keyPressed(@NotNull KeyEvent event) {
        if (event.isCycleFocus()) {
            int start = focused < 0 && event.hasShiftDown() ? 0 : focused;
            focus(Math.floorMod(start + (event.hasShiftDown() ? -1 : 1), tabOrder.length));
            return true;
        }
        if (focused >= 0 && event.isSelection()) {
            if (!event.repeat()) tabOrder[focused].activate();
            return true;
        }
        return super.keyPressed(event);
    }

    @Override
    public boolean mouseClicked(@NotNull MouseButtonEvent event, boolean doubleClick) {
        if (!event.isLeftMouse()) return false;
        focus(-1);
        double x = event.x() / scale, y = event.y() / scale;
        if (UpdateChecker.status() == UpdateChecker.Status.UPDATE_AVAILABLE
                && updateRight > updateX
                && MathUtil.isHovered(updateX, updateY, updateRight, updateBottom, x, y)) {
            String url = UpdateChecker.releaseUrl();
            if (url != null && !url.isBlank()) {
                Blaze3D.openUri(URI.create(url));
                return true;
            }
        }
        account.click(accountRight, ACCOUNT_Y, x, y);
        irc.clickPill(ircRight, ACCOUNT_Y, x, y, Math.max(64f, ircRight - 16f));
        singleplayer.click(menuX + BUTTON_X, top + PLAY_Y, x, y);
        multiplayer.click(menuX + BUTTON_X, top + MULTIPLAYER_Y, x, y);
        settings.click(menuX + BUTTON_X, top + ACTION_Y, x, y);
        quit.click(menuX + QUIT_X, top + ACTION_Y, x, y);
        return true;
    }

    @Override
    public boolean shouldCloseOnEsc() {
        return false;
    }
}
