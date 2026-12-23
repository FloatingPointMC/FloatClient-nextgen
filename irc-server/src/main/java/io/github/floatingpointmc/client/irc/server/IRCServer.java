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

import io.github.floatingpointmc.client.irc.common.IRC;
import io.github.floatingpointmc.fpt.server.FPTServer;
import io.github.floatingpointmc.fpt.server.FPTServerFactory;
import io.github.floatingpointmc.fpt.transport.TransportProvider;
import io.github.floatingpointmc.fpt.transport.netty.NettyProvider;
import io.netty.handler.ssl.SslContextBuilder;
import io.netty.handler.ssl.SslProvider;

import javax.net.ssl.SSLException;
import java.io.File;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

public final class IRCServer implements AutoCloseable {
    private static final int TICK_MILLIS = 50;
    private final FPTServer server;
    private final ScheduledExecutorService ticker = Executors.newSingleThreadScheduledExecutor(
            Thread.ofPlatform().name("IRC tick").factory());

    IRCServer(String host, int port, TransportProvider transport, ServerMessageHandler handler) {
        server = FPTServerFactory.create(host, port, IRC.PROTOCOL).transport(transport).handler(handler).run();
        ticker.scheduleAtFixedRate(handler::tick, TICK_MILLIS, TICK_MILLIS, TimeUnit.MILLISECONDS);
    }

    static TransportProvider transport(String cert, String key) throws SSLException {
        var websocket = new NettyProvider("websocket", IRCWebSocket::install);
        return websocket.tls(SslContextBuilder.forServer(new File(cert), new File(key))
                .sslProvider(SslProvider.JDK).protocols("TLSv1.3", "TLSv1.2").build());
    }

    int port() {
        return server.getPort();
    }

    @Override
    public void close() {
        ticker.close();
        server.stop();
    }
}
