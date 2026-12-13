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

import io.github.floatingpointmc.client.nextgen.ui.clickui.Colors;
import io.github.floatingpointmc.client.nextgen.ui.font.FontRegistry;
import io.github.floatingpointmc.client.nextgen.util.math.FunctionUtil;
import io.github.floatingpointmc.client.nextgen.util.math.MathUtil;
import io.github.floatingpointmc.client.nextgen.util.render.RenderUtil;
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
    private int fadingStage;
    private @Nullable FunctionUtil<Float> animation;

    static {
        BACKGROUND = Identifier.fromNamespaceAndPath("floatclient_nextgen", "mainmenu/background.png");
        ICON = Identifier.fromNamespaceAndPath("floatclient_nextgen", "icons/icon.png");
        SINGLEPLAYER = new TitleButton("menu.singleplayer",
                160, 28,
                () -> Minecraft.getInstance().gui.setScreen(new SelectWorldScreen(new FloatTitleScreen(false))),
                Identifier.fromNamespaceAndPath("floatclient_nextgen", "mainmenu/singleplayer.png"),
                new Color(Colors.MAIN_THEME),
                new Color(MathUtil.reAlpha(Colors.LIGHT_THEME, 166)),
                new Color(Colors.LIGHT_THEME),
                new Color(MathUtil.reAlpha(Colors.LIGHT_THEME, 216))
        );
        MULTIPLAYER = new TitleButton("menu.multiplayer",
                160, 28,
                () -> Minecraft.getInstance().gui.setScreen(new JoinMultiplayerScreen(new FloatTitleScreen(false))),
                Identifier.fromNamespaceAndPath("floatclient_nextgen", "mainmenu/multiplayer.png"),
                new Color(MathUtil.reAlpha(Colors.EXTREME_DARK_THEME, 65)),
                new Color(MathUtil.reAlpha(Colors.PINK, 166)),
                new Color(MathUtil.reAlpha(Colors.DARK_THEME, 85)),
                new Color(MathUtil.reAlpha(Colors.LIGHT_THEME, 166))
        );
    }

    public FloatTitleScreen(boolean fading) {
        super(Component.literal("Float Title Screen"));
        this.fadingStage = fading ? 0 : 2;
        animation = null;
    }

    @Override
    protected void init() {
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
        FontRegistry.GEIST.drawString(graphics, "Float", 6, 46, 10, Colors.EXTREME_LIGHT_THEME, true);
        FontRegistry.SANS.drawString(graphics, "Nextgen", 3, 46.5f, 24, Colors.EXTREME_LIGHT_THEME, true);
        SINGLEPLAYER.draw(graphics, startX + 20, centerY - 60, mouseX, mouseY);
        MULTIPLAYER.draw(graphics, startX + 20, centerY - 20, mouseX, mouseY);
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        double mouseX = event.x(), mouseY = event.y();
        int centerY = height / 2;
        if (fadingStage < 1 || animation == null) return true;
        SINGLEPLAYER.click(animation.calculate() - 160, centerY - 60, mouseX, mouseY);
        MULTIPLAYER.click(animation.calculate() - 160, centerY - 20, mouseX, mouseY);
        return true;
    }
}
