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
import io.github.floatingpointmc.client.nextgen.ui.component.impl.AnimatedButton;
import io.github.floatingpointmc.client.nextgen.ui.font.FontRegistry;
import io.github.floatingpointmc.client.nextgen.ui.irc.IRCScreen;
import io.github.floatingpointmc.client.nextgen.util.math.FunctionUtil;
import io.github.floatingpointmc.client.nextgen.util.math.MathUtil;
import io.github.floatingpointmc.client.nextgen.util.render.RenderUtil;
import net.minecraft.SharedConstants;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.multiplayer.JoinMultiplayerScreen;
import net.minecraft.client.gui.screens.worldselection.SelectWorldScreen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.awt.*;

public class FloatTitleScreen extends Screen {
    private static final Identifier BACKGROUND;
    private static final Identifier ICON;
    private static final TitleButton SINGLEPLAYER;
    private static final TitleButton MULTIPLAYER;
    private static final AccountButton ACCOUNT;
    private AnimatedButton irc;
    private String ircLabel;
    private int ircRight;
    private int ircLeft;
    private int fadingStage;
    private @Nullable FunctionUtil<Float> animation;

    static {
        BACKGROUND = Identifier.fromNamespaceAndPath("floatclient_nextgen", "mainmenu/background.png");
        ICON = Identifier.fromNamespaceAndPath("floatclient_nextgen", "icons/icon.png");
        SINGLEPLAYER = new TitleButton("menu.singleplayer",
                160, 28,
                new Color(Colors.MAIN_THEME),
                new Color(MathUtil.reAlpha(Colors.LIGHT_THEME, 166)),
                new Color(Colors.LIGHT_THEME),
                new Color(MathUtil.reAlpha(Colors.LIGHT_THEME, 216)),
                () -> Minecraft.getInstance().gui.setScreen(new SelectWorldScreen(new FloatTitleScreen(false))),
                Identifier.fromNamespaceAndPath("floatclient_nextgen", "mainmenu/singleplayer.png")
        );
        MULTIPLAYER = new TitleButton("menu.multiplayer",
                160, 28,
                new Color(MathUtil.reAlpha(Colors.EXTREME_DARK_THEME, 65)),
                new Color(MathUtil.reAlpha(Colors.PINK, 166)),
                new Color(MathUtil.reAlpha(Colors.DARK_THEME, 85)),
                new Color(MathUtil.reAlpha(Colors.LIGHT_THEME, 166)),
                () -> Minecraft.getInstance().gui.setScreen(new JoinMultiplayerScreen(new FloatTitleScreen(false))),
                Identifier.fromNamespaceAndPath("floatclient_nextgen", "mainmenu/multiplayer.png")
        );
        ACCOUNT = new AccountButton("account", 0, 0,
                new Color(MathUtil.reAlpha(Colors.EXTREME_DARK_THEME, 65)),
                new Color(MathUtil.reAlpha(Colors.PINK, 166)),
                new Color(MathUtil.reAlpha(Colors.DARK_THEME, 85)),
                new Color(MathUtil.reAlpha(Colors.LIGHT_THEME, 166)),
                () -> Minecraft.getInstance().gui.setScreen(new AccountScreen())
        );
    }

    public FloatTitleScreen(boolean fading) {
        super(Component.literal("Float Title Screen"));
        this.fadingStage = fading ? 0 : 2;
        animation = null;
    }

    private void updateIrcButton() {
        String username = IRCGame.onlineUsername();
        String label = username == null ? LanguageManager.get("menu.irc.guest")
                : LanguageManager.get("menu.irc").formatted(username);
        int right = width - 18 - (int) Math.ceil(ACCOUNT.buttonWidth()) - 8;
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
        irc = new AnimatedButton(label, buttonWidth, 28,
                new Color(MathUtil.reAlpha(Colors.EXTREME_DARK_THEME, 65)),
                new Color(MathUtil.reAlpha(Colors.PINK, 166)),
                new Color(MathUtil.reAlpha(Colors.DARK_THEME, 85)),
                new Color(MathUtil.reAlpha(Colors.LIGHT_THEME, 166)),
                () -> minecraft.gui.setScreen(new IRCScreen(this)));
    }

    @Override
    public void extractRenderState(@NotNull GuiGraphicsExtractor graphics) {
        RenderUtil.drawImage(graphics, BACKGROUND, 0, 0, graphics.guiWidth(), graphics.guiHeight());
        switch (fadingStage) {
            case 0 -> {
                if (animation == null) animation = FunctionUtil.linear(0f, 1, 200);
                else if (Math.abs(animation.calculate() - 1) < 1e-4) {
                    animation = null;
                    fadingStage = 1;
                }
            }
            case 1 -> {
                if (animation == null) animation = FunctionUtil.cubicBezier(0f, 200, 600, 0.39f, 1.5f, 0.68f, 1);
                else if (Math.abs(animation.calculate() - 200) < 1e-4) {
                    fadingStage = 2;
                }
            }
            case 2 -> {
                animation = FunctionUtil.done(200f);
                fadingStage = 3;
            }
        }
        if (fadingStage < 1 || animation == null) return;
        int centerY = height / 2;
        int startX = (int) (width * 0.05f + animation.calculate() - 200);
        int mouseX = (int) minecraft.mouseHandler.getScaledXPos(minecraft.getWindow());
        int mouseY = (int) minecraft.mouseHandler.getScaledYPos(minecraft.getWindow());
        RenderUtil.drawImage(graphics, ICON, 18, 8, 28, 28);
        FontRegistry.GEIST.drawString(graphics, FloatClientNextgen.NAME, 6, 46, 10, Colors.EXTREME_LIGHT_THEME, true);
        FontRegistry.SANS.drawString(graphics, "Nextgen", 3, 46.5f, 24, Colors.EXTREME_LIGHT_THEME, true);
        ACCOUNT.draw(graphics, width - 18, 10, mouseX, mouseY);
        updateIrcButton();
        irc.draw(graphics, ircLeft, 10, mouseX, mouseY);
        SINGLEPLAYER.draw(graphics, startX + 20, centerY - 60, mouseX, mouseY);
        MULTIPLAYER.draw(graphics, startX + 20, centerY - 20, mouseX, mouseY);
        String version = "%s%s%s | Minecraft %s".formatted(FloatClientNextgen.NAME,
                FloatClientNextgen.EDITION, FloatClientNextgen.VERSION, SharedConstants.getCurrentVersion().name());
        FontRegistry.SANS.drawString(graphics, version, 3, 18, height - 30, Colors.EXTREME_LIGHT_THEME, true);
        FontRegistry.SANS.drawString(graphics, "© 2026 FloatingPoint-MC", 3, 18, height - 20, Colors.EXTREME_LIGHT_THEME, true);
        String mojang = Component.translatable("title.credits").getString();
        FontRegistry.SANS.drawString(graphics, mojang, 3, width - FontRegistry.GEIST.width(mojang, 3) - 18, height - 20, Colors.EXTREME_LIGHT_THEME, true);
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        double mouseX = event.x(), mouseY = event.y();
        int centerY = height / 2;
        if (fadingStage < 1 || animation == null) return true;
        ACCOUNT.click(width - 18, 10, mouseX, mouseY);
        if (irc != null) irc.click(ircLeft, 10, mouseX, mouseY);
        int startX = (int) (width * 0.05f + animation.calculate() - 200);
        SINGLEPLAYER.click(startX + 20, centerY - 60, mouseX, mouseY);
        MULTIPLAYER.click(startX + 20, centerY - 20, mouseX, mouseY);
        return true;
    }

    @Override
    public boolean shouldCloseOnEsc() {
        return false;
    }
}
