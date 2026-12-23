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

import io.github.floatingpointmc.client.irc.common.RequestRules;
import io.github.floatingpointmc.client.irc.common.c2s.C2SModMessage;
import io.github.floatingpointmc.client.nextgen.command.Command;
import io.github.floatingpointmc.client.nextgen.irc.IRCGame;
import io.github.floatingpointmc.client.nextgen.language.LanguageManager;
import io.github.floatingpointmc.client.nextgen.util.player.PlayerUtil;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.TextColor;
import org.jetbrains.annotations.NotNull;

import java.util.Arrays;
import java.util.List;

abstract class TimedSanction extends Command {
    private final C2SModMessage.Type type;

    TimedSanction(String alias, C2SModMessage.Type type) {
        super(List.of(alias));
        this.type = type;
    }

    @Override
    public final void execute(@NotNull String @NotNull [] args) {
        long seconds = 0;
        String reason = "";
        if (args.length >= 3) {
            reason = String.join(" ", Arrays.copyOfRange(args, 2, args.length));
            try {
                seconds = Long.parseLong(args[1]);
            } catch (NumberFormatException ignored) {
                seconds = 0;
            }
        }
        if (RequestRules.isBlank(reason) || (seconds != -1 && (seconds < 1 || seconds > 315360000))) {
            PlayerUtil.addMessage(Component.literal(LanguageManager.get("command.sanction.usage").formatted(aliases.getFirst())).withColor(TextColor.RED));
            return;
        }
        IRCGame.moderate(new C2SModMessage(args[0], seconds, reason, type));
    }
}
