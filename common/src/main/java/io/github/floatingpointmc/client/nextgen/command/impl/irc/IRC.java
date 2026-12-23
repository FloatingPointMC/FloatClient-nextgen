package io.github.floatingpointmc.client.nextgen.command.impl.irc;

import io.github.floatingpointmc.client.nextgen.command.Command;
import io.github.floatingpointmc.client.nextgen.irc.IRCGame;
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
        String[] parts = text.strip().split("\\p{javaWhitespace}+", 2);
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
