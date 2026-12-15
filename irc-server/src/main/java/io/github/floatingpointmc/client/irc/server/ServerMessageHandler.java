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

package io.github.floatingpointmc.client.irc.server;

import io.github.floatingpointmc.fpt.protocol.message.Message;
import io.github.floatingpointmc.fpt.server.FPTServer;
import io.github.floatingpointmc.fpt.server.ServerHandler;
import io.github.floatingpointmc.fpt.transport.Connection;
import org.jetbrains.annotations.NotNull;

public class ServerMessageHandler implements ServerHandler {
    @Override
    public void onConnectionActive(@NotNull FPTServer server, @NotNull Connection connection) {

    }

    @Override
    public void onConnectionInactive(@NotNull FPTServer server, @NotNull Connection connection) {

    }

    @Override
    public void onMessage(@NotNull FPTServer server, @NotNull Connection connection, @NotNull Message message) {

    }
}
