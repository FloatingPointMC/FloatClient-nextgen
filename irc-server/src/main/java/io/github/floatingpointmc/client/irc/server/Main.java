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

import lombok.extern.log4j.Log4j2;

import java.util.Locale;
import java.util.concurrent.CountDownLatch;

@Log4j2
public class Main {
    private static String config(String key, String fallback) {
        return System.getProperty("floatserver." + key,
                System.getenv().getOrDefault("FLOATSERVER_" + key.toUpperCase(Locale.ROOT), fallback));
    }

    private static String required(String key) {
        String value = config(key, null);
        if (value == null) throw new IllegalArgumentException("Missing floatserver." + key);
        return value;
    }

    static void main(String[] args) throws Exception {
        String url = required("dburl");
        if (!url.startsWith("jdbc:mariadb://")) throw new IllegalArgumentException("Expected MariaDB JDBC URL");
        String user = required("dbuser");
        String password = required("dbpass");
        if (args.length != 0) throw new IllegalArgumentException("Usage: float-irc.jar");
        int port = Integer.parseInt(required("port"));
        if (port < 1 || port > 65535) throw new IllegalArgumentException("Invalid floatserver.port");
        String redis = required("redis");
        String host = config("host", "0.0.0.0");
        var transport = IRCServer.transport(required("cert"), required("key"));
        var stop = new CountDownLatch(1);
        var finished = new CountDownLatch(1);
        Thread hook = new Thread(() -> {
            stop.countDown();
            try {
                finished.await();
            } catch (InterruptedException interrupted) {
                Thread.currentThread().interrupt();
            }
        }, "IRC shutdown");
        Runtime.getRuntime().addShutdownHook(hook);
        try (var storage = new Storage(url, user, password);
             var sessions = new Sessions(redis);
             var sanctions = new Sanctions(url, user, password);
             var handler = new ServerMessageHandler(storage, sessions, sanctions);
             var server = new IRCServer(host, port, transport, handler);
             var console = new ConsoleThread(handler, stop)) {
            console.start();
            log.info("IRC listening on {}:{}", host, server.port());
            stop.await();
        } finally {
            finished.countDown();
        }
    }
}
