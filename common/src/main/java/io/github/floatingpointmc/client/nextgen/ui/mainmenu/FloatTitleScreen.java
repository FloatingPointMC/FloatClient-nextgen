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
import io.github.floatingpointmc.client.nextgen.ui.account.AccountScreen;
import io.github.floatingpointmc.client.nextgen.ui.clickui.Colors;
import io.github.floatingpointmc.client.nextgen.ui.font.FontRegistry;
import io.github.floatingpointmc.client.nextgen.ui.component.Spring;
import io.github.floatingpointmc.client.nextgen.util.render.BlurUtil;
import io.github.floatingpointmc.client.nextgen.util.render.RenderUtil;
import net.minecraft.SharedConstants;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.multiplayer.JoinMultiplayerScreen;
import net.minecraft.client.gui.screens.options.OptionsScreen;
import net.minecraft.client.gui.screens.worldselection.SelectWorldScreen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import org.jetbrains.annotations.NotNull;

public class FloatTitleScreen extends Screen {
    private static final Identifier BACKGROUND;
    private static final Identifier ICON;
    private static final TitleButton SINGLEPLAYER;
    private static final TitleButton MULTIPLAYER;
    private static final AccountButton ACCOUNT;
    private static final int PANEL_WIDTH = 160;
    private static final int PANEL_HEIGHT = 143;
    private static final int PANEL_RADIUS = 20;
    private static final int BUTTON_WIDTH = 140;
    private static final int BUTTON_X = (PANEL_WIDTH - BUTTON_WIDTH) / 2;
    private static final int PLAY_Y = 44;
    private static final int MULTIPLAYER_Y = PLAY_Y + 33;
    private static final int ACTION_Y = MULTIPLAYER_Y + 33;
    private static final int QUIT_X = BUTTON_X + (BUTTON_WIDTH + 8) / 2;
    private final TitleButton settings = new TitleButton("menu.options",
            () -> minecraft.gui.setScreen(new OptionsScreen(this, minecraft.options)));
    private final TitleButton quit = new TitleButton("menu.quit", () -> minecraft.stop());
    private final Spring entrance;
    private int menuX;

    static {
        BACKGROUND = Identifier.fromNamespaceAndPath("floatclient_nextgen", "mainmenu/background.png");
        ICON = Identifier.fromNamespaceAndPath("floatclient_nextgen", "icons/icon.png");
        SINGLEPLAYER = new TitleButton("menu.singleplayer",
                BUTTON_WIDTH, 26, true,
                () -> Minecraft.getInstance().gui.setScreen(new SelectWorldScreen(new FloatTitleScreen(false))),
                Identifier.fromNamespaceAndPath("floatclient_nextgen", "mainmenu/singleplayer.png")
        );
        MULTIPLAYER = new TitleButton("menu.multiplayer",
                BUTTON_WIDTH, 26, false,
                () -> Minecraft.getInstance().gui.setScreen(new JoinMultiplayerScreen(new FloatTitleScreen(false))),
                Identifier.fromNamespaceAndPath("floatclient_nextgen", "mainmenu/multiplayer.png")
        );
        ACCOUNT = new AccountButton("account", 0, 0, false,
                () -> Minecraft.getInstance().gui.setScreen(new AccountScreen())
        );
    }

    public FloatTitleScreen(boolean fading) {
        super(Component.literal("Float Title Screen"));
        entrance = new Spring(fading ? 0 : 1);
    }

    @Override
    public void extractRenderState(@NotNull GuiGraphicsExtractor graphics) {
        RenderUtil.drawImage(graphics, BACKGROUND, 0, 0, width, height);
        graphics.fill(0, 0, width, height, 0x32100822);
        float progress = entrance.approach(1);
        menuX = Math.round(width * 0.09f - 16 * (1 - progress));
        int top = (height - PANEL_HEIGHT) / 2;
        int mouseX = graphics.mouseX(), mouseY = graphics.mouseY();
        float profileWidth = ACCOUNT.profileWidth();
        BlurUtil.blurKawase(graphics, 2, 2,
                RenderUtil.glassMask(graphics, menuX, top, menuX + PANEL_WIDTH, top + PANEL_HEIGHT, PANEL_RADIUS, 255),
                RenderUtil.glassMask(graphics, width - 18 - profileWidth, 10, width - 18, 38, 14, 255));
        RenderUtil.glass(graphics, menuX, top, menuX + PANEL_WIDTH, top + PANEL_HEIGHT, PANEL_RADIUS, Colors.PANEL);
        RenderUtil.drawImage(graphics, ICON, menuX + 13, top + 10, 26, 26);
        FontRegistry.GEIST_BOLD.drawString(graphics, "Float", 7.5f, menuX + 42, top + 6, Colors.MENU_TITLE);
        FontRegistry.SANS.drawString(graphics, "Nextgen", 3.5f, menuX + 43, top + 25, Colors.MENU_CAPTION);
        ACCOUNT.draw(graphics, width - 18, 10, mouseX, mouseY);
        SINGLEPLAYER.draw(graphics, menuX + BUTTON_X, top + PLAY_Y, mouseX, mouseY);
        MULTIPLAYER.draw(graphics, menuX + BUTTON_X, top + MULTIPLAYER_Y, mouseX, mouseY);
        settings.draw(graphics, menuX + BUTTON_X, top + ACTION_Y, mouseX, mouseY);
        quit.draw(graphics, menuX + QUIT_X, top + ACTION_Y, mouseX, mouseY);
        String version = "%s%s%s  ·  Minecraft %s".formatted(FloatClientNextgen.NAME, FloatClientNextgen.EDITION,
                FloatClientNextgen.VERSION, SharedConstants.getCurrentVersion().name());
        FontRegistry.SANS.drawString(graphics, version, 3, 16, height - 29, Colors.MENU_CAPTION, true);
        FontRegistry.SANS.drawString(graphics, "© 2026 FloatingPoint-MC", 3, 16, height - 19, Colors.MENU_CAPTION, true);
        String credits = Component.translatable("title.credits").getString();
        FontRegistry.SANS.drawString(graphics, credits, 3, width - FontRegistry.SANS.width(credits, 3) - 16,
                height - 19, Colors.MENU_CAPTION, true);
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        int top = (height - PANEL_HEIGHT) / 2;
        if (event.button() != 1) return false;
        ACCOUNT.click(width - 18, 10, event.x(), event.y());
        SINGLEPLAYER.click(menuX + BUTTON_X, top + PLAY_Y, event.x(), event.y());
        MULTIPLAYER.click(menuX + BUTTON_X, top + MULTIPLAYER_Y, event.x(), event.y());
        settings.click(menuX + BUTTON_X, top + ACTION_Y, event.x(), event.y());
        quit.click(menuX + QUIT_X, top + ACTION_Y, event.x(), event.y());
        return true;
    }

    @Override
    public boolean shouldCloseOnEsc() {
        return false;
    }
}
