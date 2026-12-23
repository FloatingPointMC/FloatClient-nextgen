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

package io.github.floatingpointmc.client.nextgen.command.impl.irc;

import io.github.floatingpointmc.client.nextgen.command.Command;
import io.github.floatingpointmc.client.nextgen.irc.IRCGame;
import io.github.floatingpointmc.client.nextgen.irc.IRCInputPolicy;
import io.github.floatingpointmc.client.nextgen.language.LanguageManager;
import io.github.floatingpointmc.client.nextgen.util.player.PlayerUtil;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.TextColor;
import org.jetbrains.annotations.NotNull;

import java.util.List;
import java.util.Locale;

public final class IRC extends Command {
    public IRC() {
        super(List.of("irc"));
    }

    @Override
    public void execute(@NotNull String @NotNull [] args) {
        String text = String.join(" ", args);
        String[] parts = IRCInputPolicy.splitFirstToken(IRCInputPolicy.stripBlank(text));
        String action = parts[0].toLowerCase(Locale.ROOT);
        switch (action) {
            case "login", "register" -> {
                if (parts.length == 1) IRCGame.openLogin(action.equals("register"));
                else PlayerUtil.addMessage(Component.literal(LanguageManager.get("command.irc.credentials").formatted(action)).withColor(TextColor.RED));
            }
            case "" -> PlayerUtil.addMessage(Component.literal(LanguageManager.get("command.irc.usage")).withColor(TextColor.RED));
            case "logout" -> {
                if (parts.length == 1) IRCGame.logout();
                else IRCGame.chat(text);
            }
            default -> IRCGame.chat(text);
        }
    }
}
