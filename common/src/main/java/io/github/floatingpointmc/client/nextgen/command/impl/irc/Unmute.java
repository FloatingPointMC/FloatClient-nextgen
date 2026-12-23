package io.github.floatingpointmc.client.nextgen.command.impl.irc;

import io.github.floatingpointmc.client.irc.common.c2s.C2SModMessage;
import io.github.floatingpointmc.client.nextgen.command.Command;
import io.github.floatingpointmc.client.nextgen.irc.IRCGame;
import io.github.floatingpointmc.client.nextgen.language.LanguageManager;
import io.github.floatingpointmc.client.nextgen.util.player.PlayerUtil;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.TextColor;
import org.jetbrains.annotations.NotNull;

import java.util.List;

public final class Unmute extends Command {
    public Unmute() {
        super(List.of("unmute"));
    }

    @Override
    public void execute(@NotNull String @NotNull [] args) {
        if (args.length != 1) {
            PlayerUtil.addMessage(Component.literal(LanguageManager.get("command.revoke.usage").formatted(aliases.getFirst())).withColor(TextColor.RED));
            return;
        }
        IRCGame.moderate(new C2SModMessage(args[0], 0, "", C2SModMessage.Type.UNMUTE));
    }
}
