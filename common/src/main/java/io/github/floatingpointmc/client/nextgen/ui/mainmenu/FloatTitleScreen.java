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
import io.github.floatingpointmc.client.nextgen.util.render.BlurUtil;
import io.github.floatingpointmc.client.nextgen.util.render.RenderUtil;
import net.minecraft.SharedConstants;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.multiplayer.JoinMultiplayerScreen;
import net.minecraft.client.gui.screens.options.OptionsScreen;
import net.minecraft.client.gui.screens.worldselection.SelectWorldScreen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import org.jetbrains.annotations.NotNull;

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
    private final TitleButton singleplayer = new TitleButton("menu.singleplayer", BUTTON_WIDTH, 26, true,
            () -> minecraft.gui.setScreen(new SelectWorldScreen(new FloatTitleScreen(false))),
            Identifier.fromNamespaceAndPath("floatclient_nextgen", "mainmenu/singleplayer.png"));
    private final TitleButton multiplayer = new TitleButton("menu.multiplayer", BUTTON_WIDTH, 26, false,
            () -> minecraft.gui.setScreen(new JoinMultiplayerScreen(new FloatTitleScreen(false))),
            Identifier.fromNamespaceAndPath("floatclient_nextgen", "mainmenu/multiplayer.png"));
    private final AccountButton account = new AccountButton(() -> minecraft.gui.setScreen(new AccountScreen()));
    private final TitleButton settings = new TitleButton("menu.options",
            () -> minecraft.gui.setScreen(new OptionsScreen(this, minecraft.options)));
    private final TitleButton quit = new TitleButton("menu.quit", minecraft::stop);
    private final Spring entrance;
    private AnimatedButton irc;
    private String ircLabel;
    private int ircRight;
    private int ircLeft;
    private final AnimatedButton[] tabOrder = {singleplayer, multiplayer, settings, quit, account};
    private int focused = -1;
    private int menuX, top, accountRight;
    private float scale = 1;

    public FloatTitleScreen(boolean fading) {
        super(Component.literal("Float Title Screen"));
        entrance = new Spring(fading ? 0 : 1);
    }

    private void updateIrcButton() {
        String username = IRCGame.onlineUsername();
        String label = username == null ? LanguageManager.get("menu.irc.guest")
                : LanguageManager.get("menu.irc").formatted(username);
        int right = width - 18 - (int) Math.ceil(account.buttonWidth()) - 8;
        if (right == ircRight && label.equals(ircLabel)) return;
        ircRight = right;
        ircLabel = label;

        int logoRight = 46 + (int) Math.ceil(FontRegistry.GEIST.width(FloatClientNextgen.NAME, 6));
        int available = right - logoRight - 8 - 16;
        if (FontRegistry.GEIST.width(label, 6) > available) {
            String ellipsis = LanguageManager.get("gui.ellipsis");
            int end = label.length();
            while (end > 0 && FontRegistry.GEIST.width(label.substring(0, end) + ellipsis, 6) > available) {
                end--;
            }
            label = label.substring(0, end) + ellipsis;
        }
        int buttonWidth = (int) Math.ceil(FontRegistry.GEIST.width(label, 6)) + 16;
        ircLeft = right - buttonWidth;
        irc = new AnimatedButton(label, buttonWidth, 28, true,
                () -> minecraft.gui.setScreen(new IRCScreen(this)));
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
        int mouseX = (int) (graphics.mouseX() / scale), mouseY = (int) (graphics.mouseY() / scale);
        BlurUtil.blurKawase(graphics, 2, 2,
                RenderUtil.glassMask(graphics, menuX, top, menuX + PANEL_WIDTH, top + PANEL_HEIGHT, PANEL_RADIUS, 255),
                RenderUtil.glassMask(graphics, accountRight - account.profileWidth(), ACCOUNT_Y, accountRight,
                        ACCOUNT_Y + AccountButton.HEIGHT, account.radius(), 255));
        RenderUtil.glass(graphics, menuX, top, menuX + PANEL_WIDTH, top + PANEL_HEIGHT, PANEL_RADIUS, Colors.PANEL);
        RenderUtil.drawImage(graphics, ICON, menuX + 13, top + 10, 26, 26);
        FontRegistry.GEIST_BOLD.drawString(graphics, "Float", 7.5f, menuX + 42, top + 6, Colors.MENU_TITLE);
        FontRegistry.GEIST.drawString(graphics, "Nextgen", 3.5f, menuX + 43, top + 25, Colors.MENU_CAPTION);
        account.draw(graphics, accountRight, ACCOUNT_Y, mouseX, mouseY);
        updateIrcButton();
        irc.draw(graphics, ircLeft, 10, mouseX, mouseY);
        singleplayer.draw(graphics, menuX + BUTTON_X, top + PLAY_Y, mouseX, mouseY);
        multiplayer.draw(graphics, menuX + BUTTON_X, top + MULTIPLAYER_Y, mouseX, mouseY);
        settings.draw(graphics, menuX + BUTTON_X, top + ACTION_Y, mouseX, mouseY);
        quit.draw(graphics, menuX + QUIT_X, top + ACTION_Y, mouseX, mouseY);
        String version = "%s%s%s  ·  Minecraft %s".formatted(FloatClientNextgen.NAME, FloatClientNextgen.EDITION,
                FloatClientNextgen.VERSION, SharedConstants.getCurrentVersion().name());
        float size = Math.min(3f, 3f * (canvasWidth - 32) / FontRegistry.GEIST.width(version, 3));
        FontRegistry.GEIST.drawString(graphics, version, size, 16, canvasHeight - 29, Colors.MENU_CAPTION, false);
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
        account.click(accountRight, ACCOUNT_Y, x, y);
        if (irc != null) irc.click(ircLeft, 10, x, y);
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
