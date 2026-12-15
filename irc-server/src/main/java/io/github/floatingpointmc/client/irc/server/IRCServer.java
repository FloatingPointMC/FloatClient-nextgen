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

import com.zaxxer.hikari.HikariConfig;
import com.zaxxer.hikari.HikariDataSource;
import io.github.floatingpointmc.client.irc.common.IRC;
import io.github.floatingpointmc.fpt.server.FPTServer;
import io.github.floatingpointmc.fpt.server.FPTServerFactory;
import io.github.floatingpointmc.fpt.transport.netty.websocket.WebSocketTransport;
import lombok.extern.log4j.Log4j2;

import java.io.IOException;

@Log4j2
public class IRCServer {
    public static IRCServer INSTANCE;
    private final Storage storage;
    private final FPTServer server;

    public IRCServer(String portStr, String dbUrl, String dbUser, String dbPass) {
        INSTANCE = this;
        HikariConfig hikariConfig = new HikariConfig();
        hikariConfig.setJdbcUrl(dbUrl);
        hikariConfig.setUsername(dbUser);
        hikariConfig.setPassword(dbPass);
        storage = new Storage(this, new HikariDataSource(hikariConfig));
        try {
            int port = Integer.parseInt(portStr);
            log.info("Starting server...");
            server = FPTServerFactory.create("0.0.0.0", port, IRC.PROTOCOL)
                    .transport(new WebSocketTransport())
                    .handler(new ServerMessageHandler())
                    .run();
        } catch (NumberFormatException e) {
            log.error("Invalid port number: {}", portStr);
            throw e;
        }
    }

    public void run() throws IOException {
        new ConsoleThread().start();
        log.info("Done.");
        while (server.isRunning()) {
            Thread.onSpinWait();
        }
    }

    public void stopServer() {
        log.info("Stopping server...");
        server.stop();
        storage.stop();
    }
}
