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

import io.github.floatingpointmc.client.irc.client.IRCClient;
import io.github.floatingpointmc.client.irc.common.c2s.C2SModMessage;
import io.github.floatingpointmc.client.irc.common.s2c.S2CAcceptedMessage;
import io.github.floatingpointmc.client.irc.common.s2c.S2CChatMessage;
import io.github.floatingpointmc.client.irc.common.s2c.S2CDeniedMessage;
import io.github.floatingpointmc.fpt.protocol.message.impl.S2CMessage;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;
import java.util.UUID;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;

@EnabledIfEnvironmentVariable(named = "IRC_TEST_DBURL", matches = "jdbc:mariadb://.+")
@EnabledIfEnvironmentVariable(named = "IRC_TEST_REDIS", matches = ".+")
@EnabledIfEnvironmentVariable(named = "IRC_TEST_KEY", matches = ".+")
@EnabledIfEnvironmentVariable(named = "IRC_TEST_CERT", matches = ".+")
class GuestChatTest {
    @Test
    void operatorChangesAffectLiveChatAndPermissions() throws Exception {
        String url = System.getenv("IRC_TEST_DBURL");
        String user = System.getenv("IRC_TEST_DBUSER");
        String password = System.getenv("IRC_TEST_DBPASS");
        var transport = IRCServer.transport(System.getenv("IRC_TEST_CERT"), System.getenv("IRC_TEST_KEY"));
        String prefix = "test:" + UUID.randomUUID() + ":";
        try (var storage = new Storage(url, user, password);
             var sessions = new Sessions(System.getenv("IRC_TEST_REDIS"), prefix);
             var sanctions = new Sanctions(url, user, password);
             var handler = new ServerMessageHandler(storage, sessions, sanctions);
             var server = new IRCServer("127.0.0.1", 0, transport, handler);
             var player = new Player(server.port());
             var target = new Player(server.port())) {
            try {
                assertNotNull(handler.setOperator("bad name", true));
                assertNotNull(handler.setOperator(player.name, true));
                player.registerAndLogin();
                target.registerAndLogin();
                long id = storage.find(player.name).id();
                assertFalse(storage.loadAdminIds().contains(id));
                player.client.chat("", "before op").join();
                assertEquals(S2CChatMessage.UserRank.USER, player.next(S2CChatMessage.class).userRank);
                assertNull(handler.setOperator(player.name.toUpperCase(Locale.ROOT), true));
                assertTrue(storage.loadAdminIds().contains(id));
                player.client.chat("", "operator").join();
                assertEquals(S2CChatMessage.UserRank.ADMIN, player.next(S2CChatMessage.class).userRank);
                player.client.moderate(new C2SModMessage(target.name, 60, "test", C2SModMessage.Type.MUTE)).join();
                player.expectAccepted(S2CAcceptedMessage.Type.MOD);

                assertNull(handler.setOperator(player.name, false));
                assertFalse(storage.loadAdminIds().contains(id));
                player.client.chat("", "ordinary player").join();
                assertEquals(S2CChatMessage.UserRank.USER, player.next(S2CChatMessage.class).userRank);
                player.client.moderate(new C2SModMessage(target.name, 0, "", C2SModMessage.Type.UNMUTE)).join();
                assertEquals(S2CDeniedMessage.Type.MOD_PERMISSION_DENIED, player.next(S2CDeniedMessage.class).type());
                assertTrue(sanctions.muted(storage.find(target.name).id()));
            } finally {
                sessions.deletePrefixedKeys();
            }
        }
    }

    @Test
    void guestReceivesLiveChatBeforeLoginAndAfterLogout() throws Exception {
        String url = System.getenv("IRC_TEST_DBURL");
        String user = System.getenv("IRC_TEST_DBUSER");
        String password = System.getenv("IRC_TEST_DBPASS");
        var transport = IRCServer.transport(System.getenv("IRC_TEST_CERT"), System.getenv("IRC_TEST_KEY"));
        String prefix = "test:" + UUID.randomUUID() + ":";
        try (var storage = new Storage(url, user, password);
             var sessions = new Sessions(System.getenv("IRC_TEST_REDIS"), prefix);
             var sanctions = new Sanctions(url, user, password);
             var handler = new ServerMessageHandler(storage, sessions, sanctions);
             var server = new IRCServer("127.0.0.1", 0, transport, handler);
             var sender = new Player(server.port());
             var guest = new Player(server.port())) {
            try {
                sender.registerAndLogin();
                String message = "你好，世界 🌍 Café {} 100%";
                sender.client.chat("Player", message).join();
                guest.expectChat(message);
                String rejected = "disallowed-" + guest.name;
                guest.client.chat("", rejected).join();
                guest.expectLoginRequired();
                String log = Files.readString(Path.of("logs/latest.log"));
                String expected = "[IRC] <" + sender.name + "> [Player] " + message;
                assertEquals(1, log.lines().filter(line -> line.endsWith(expected)).count());
                assertFalse(log.contains(rejected));
                assertFalse(log.contains(sender.password));
                guest.registerAndLogin();
                guest.client.logout().join();
                guest.expectAccepted(S2CAcceptedMessage.Type.LOGOUT);
                guest.client.moderate(new C2SModMessage(sender.name, 0, "", C2SModMessage.Type.KICK)).join();
                guest.expectLoginRequired();
                // Stay idle beyond the former one-minute login deadline while answering heartbeats.
                Thread.sleep(63_000);
                sender.client.chat("Player", "after logout").join();
                guest.expectChat("after logout");
                guest.login();
                guest.client.chat("", "logged in again").join();
                guest.expectChat("logged in again");
            } finally {
                sessions.deletePrefixedKeys();
            }
        }
    }

    private static final class Player implements AutoCloseable {
        private final String name = "test_" + UUID.randomUUID().toString().replace("-", "");
        private final String password = UUID.randomUUID().toString();
        private final LinkedBlockingQueue<S2CMessage> inbox = new LinkedBlockingQueue<>();
        private final IRCClient client;

        Player(int port) throws Exception {
            client = new IRCClient("127.0.0.1", port, inbox::add, _ -> {});
            client.connect().get(10, TimeUnit.SECONDS);
        }

        void registerAndLogin() throws Exception {
            client.register(name, password, name + "@example.com", "").join();
            expectAccepted(S2CAcceptedMessage.Type.REGISTER);
            login();
        }

        void login() throws Exception {
            client.login(name, password).join();
            expectAccepted(S2CAcceptedMessage.Type.LOGIN);
        }

        <T> T next(Class<T> type) throws InterruptedException {
            return assertInstanceOf(type, inbox.poll(10, TimeUnit.SECONDS));
        }

        void expectAccepted(S2CAcceptedMessage.Type type) throws InterruptedException {
            assertEquals(type, next(S2CAcceptedMessage.class).type);
        }

        void expectLoginRequired() throws InterruptedException {
            assertEquals(S2CDeniedMessage.Type.LOGIN_REQUIRED, next(S2CDeniedMessage.class).type());
        }

        void expectChat(String text) throws InterruptedException {
            assertEquals(text, next(S2CChatMessage.class).text);
        }

        @Override
        public void close() {
            client.close();
        }
    }
}
