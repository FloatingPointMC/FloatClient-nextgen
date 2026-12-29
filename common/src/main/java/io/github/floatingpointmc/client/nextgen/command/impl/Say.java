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

package io.github.floatingpointmc.client.nextgen.command.impl;

import io.github.floatingpointmc.client.nextgen.command.Command;
import io.github.floatingpointmc.client.nextgen.util.player.PlayerUtil;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.TextColor;
import org.jetbrains.annotations.NotNull;

import java.util.List;

public final class Say extends Command {
    public Say() {
        super(List.of("say", "s"));
    }

    @Override
    public void execute(@NotNull String @NotNull [] args) {
        assert mc.player != null;
        if (args.length == 0) {
            PlayerUtil.addMessage(Component.literal("Usage: .say <Message>").withColor(TextColor.RED));
            return;
        }
        mc.player.connection.sendChat(String.join(" ", args));
    }
}
