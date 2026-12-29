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

package io.github.floatingpointmc.client.nextgen.command;

import io.github.floatingpointmc.client.nextgen.command.impl.Bind;
import io.github.floatingpointmc.client.nextgen.command.impl.Say;
import io.github.floatingpointmc.client.nextgen.command.impl.Teleport;
import io.github.floatingpointmc.client.nextgen.command.impl.Toggle;
import io.github.floatingpointmc.client.nextgen.command.impl.irc.Ban;
import io.github.floatingpointmc.client.nextgen.command.impl.irc.IRC;
import io.github.floatingpointmc.client.nextgen.command.impl.irc.Kick;
import io.github.floatingpointmc.client.nextgen.command.impl.irc.Mute;
import io.github.floatingpointmc.client.nextgen.command.impl.irc.Unban;
import io.github.floatingpointmc.client.nextgen.command.impl.irc.Unmute;
import io.github.floatingpointmc.client.nextgen.event.impl.player.ChatEvent;
import io.github.floatingpointmc.client.nextgen.irc.IRCInputPolicy;
import io.github.floatingpointmc.client.nextgen.language.LanguageManager;
import io.github.floatingpointmc.client.nextgen.util.player.PlayerUtil;
import io.github.vlouboos.standaloneevent.api.EventHandler;
import io.github.vlouboos.standaloneevent.api.StandaloneEventAPI;
import it.unimi.dsi.fastutil.objects.ReferenceOpenHashBigSet;
import it.unimi.dsi.fastutil.objects.ReferenceSet;
import it.unimi.dsi.fastutil.objects.ReferenceSets;
import lombok.extern.log4j.Log4j2;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.TextColor;
import org.jetbrains.annotations.NotNull;

import java.util.Locale;

@Log4j2
public final class CommandRegistry {
    private static final @NotNull ReferenceSet<Command> commands;

    static {
        ReferenceSet<Command> cmdSet = new ReferenceOpenHashBigSet<>();
        cmdSet.add(new Bind());
        cmdSet.add(new Say());
        cmdSet.add(new Teleport());
        cmdSet.add(new Toggle());
        cmdSet.add(new IRC());
        cmdSet.add(new Ban());
        cmdSet.add(new Unban());
        cmdSet.add(new Mute());
        cmdSet.add(new Unmute());
        cmdSet.add(new Kick());
        commands = ReferenceSets.unmodifiable(cmdSet);
        StandaloneEventAPI.getApi().register(CommandRegistry.class);
    }

    public static void init() {
        log.info("Loaded {} commands.", commands.size());
    }

    @EventHandler
    public static void onChat(@NotNull ChatEvent e) {
        if (!IRCInputPolicy.allowChatHistory(e.message)) {
            e.addToHistory = false;
        }
        String input = IRCInputPolicy.stripLeadingBlank(e.message);
        if (input.startsWith(".") && input.length() > 1 && !IRCInputPolicy.stripLeadingBlank(input.substring(1)).isEmpty()) {
            e.canceled = true;
            String[] cmd = IRCInputPolicy.splitFirstToken(input.substring(1));
            String command = cmd[0].toLowerCase(Locale.ROOT);
            String body = cmd.length == 2 ? cmd[1] : "";
            String[] args = switch (command) {
                case "irc" -> new String[]{body};
                case "kick" -> body.isBlank() ? new String[0] : IRCInputPolicy.splitFirstToken(IRCInputPolicy.stripLeadingBlank(body));
                case "ban", "mute" -> sanctionArgs(body);
                default -> IRCInputPolicy.stripBlank(body).isEmpty() ? new String[0] : IRCInputPolicy.stripBlank(body).split("\\s+");
            };
            for (Command impl : commands) {
                if (impl.aliases.contains(command)) {
                    impl.execute(args);
                    return;
                }
            }
            PlayerUtil.addMessage(Component.literal(LanguageManager.get("command.unknown").formatted(command)).withColor(TextColor.RED));
        }
    }

    private static String[] sanctionArgs(String body) {
        String[] target = body.stripLeading().split("\\s+", 2);
        if (target.length < 2) return target;
        String[] duration = target[1].split("\\s", 2);
        if (duration.length < 2) return target;
        return new String[]{target[0], duration[0], duration[1]};
    }
}
