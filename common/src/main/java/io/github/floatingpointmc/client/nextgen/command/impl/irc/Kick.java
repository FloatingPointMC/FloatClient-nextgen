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

public final class Kick extends Command {
    public Kick() {
        super(List.of("kick"));
    }

    @Override
    public void execute(@NotNull String @NotNull [] args) {
        if (args.length == 0) {
            PlayerUtil.addMessage(Component.literal(LanguageManager.get("command.kick.usage")).withColor(TextColor.RED));
            return;
        }
        String reason = String.join(" ", Arrays.copyOfRange(args, 1, args.length));
        IRCGame.moderate(new C2SModMessage(args[0], 0, reason, C2SModMessage.Type.KICK));
    }
}
