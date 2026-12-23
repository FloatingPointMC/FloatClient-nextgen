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

package io.github.floatingpointmc.client.nextgen.ui.irc;

import io.github.floatingpointmc.client.nextgen.irc.IRCGame;
import io.github.floatingpointmc.client.nextgen.language.LanguageManager;
import io.github.floatingpointmc.client.nextgen.util.render.RenderUtil;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import org.jetbrains.annotations.NotNull;

public final class IRCScreen extends Screen {
    private static final Identifier BACKGROUND = Identifier.fromNamespaceAndPath("floatclient_nextgen", "mainmenu/background.png");
    private final Screen parent;
    private boolean hasSession;

    public IRCScreen(Screen parent) {
        super(Component.literal("IRC"));
        this.parent = parent;
    }

    @Override
    protected void init() {
        int left = width / 2 - 100;
        int top = height / 2;
        hasSession = IRCGame.hasSession();
        if (hasSession) {
            addRenderableWidget(Button.builder(Component.literal(LanguageManager.get("irc.logout")), _ -> IRCGame.logout())
                    .bounds(left, top, 200, 20).build());
        } else {
            addRenderableWidget(Button.builder(Component.literal(LanguageManager.get("irc.login")), _ -> IRCGame.openLogin(false))
                    .bounds(left, top, 96, 20).build());
            addRenderableWidget(Button.builder(Component.literal(LanguageManager.get("irc.register")), _ -> IRCGame.openLogin(true))
                    .bounds(left + 104, top, 96, 20).build());
        }
        addRenderableWidget(Button.builder(Component.literal(LanguageManager.get("gui.back")), _ -> onClose())
                .bounds(left, top + 28, 200, 20).build());
    }

    @Override
    public void tick() {
        if (hasSession != IRCGame.hasSession()) rebuildWidgets();
    }

    @Override
    public void extractRenderState(@NotNull GuiGraphicsExtractor graphics) {
        RenderUtil.drawImage(graphics, BACKGROUND, 0, 0, width, height);
        super.extractRenderState(graphics);
        var lines = font.split(Component.literal(IRCGame.status()), width - 36);
        int y = height / 2 - 22 - (lines.size() - 1) * (font.lineHeight + 2);
        graphics.centeredText(font, title, width / 2, y - 22, 0xFFFFFFFF);
        for (var line : lines) {
            graphics.centeredText(font, line, width / 2, y, 0xFFFFFFFF);
            y += font.lineHeight + 2;
        }
    }

    @Override
    public void onClose() {
        minecraft.gui.setScreen(parent);
    }
}
