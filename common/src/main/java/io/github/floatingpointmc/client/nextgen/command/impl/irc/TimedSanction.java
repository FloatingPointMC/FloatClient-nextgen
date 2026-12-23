package io.github.floatingpointmc.client.nextgen.command.impl.irc;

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
        if (reason.isBlank() || (seconds != -1 && (seconds < 1 || seconds > 315360000))) {
            PlayerUtil.addMessage(Component.literal(LanguageManager.get("command.sanction.usage").formatted(aliases.getFirst())).withColor(TextColor.RED));
            return;
        }
        IRCGame.moderate(new C2SModMessage(args[0], seconds, reason, type));
    }
}
