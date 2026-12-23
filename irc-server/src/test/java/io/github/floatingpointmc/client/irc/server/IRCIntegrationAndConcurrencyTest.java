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
import io.github.floatingpointmc.client.irc.common.s2c.S2CAcceptedMessage;
import io.github.floatingpointmc.client.irc.common.s2c.S2CChatMessage;
import io.github.floatingpointmc.client.irc.common.s2c.S2CDeniedMessage;
import io.github.floatingpointmc.client.irc.common.s2c.S2CKickMessage;
import io.github.floatingpointmc.fpt.protocol.message.impl.S2CMessage;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;

@EnabledIfEnvironmentVariable(named = "IRC_TEST_DBURL", matches = "jdbc:mariadb://.+")
@EnabledIfEnvironmentVariable(named = "IRC_TEST_REDIS", matches = ".+")
@EnabledIfEnvironmentVariable(named = "IRC_TEST_KEY", matches = ".+")
@EnabledIfEnvironmentVariable(named = "IRC_TEST_CERT", matches = ".+")
class IRCIntegrationAndConcurrencyTest {
    private static String url() { return System.getenv("IRC_TEST_DBURL"); }
    private static String user() { return System.getenv("IRC_TEST_DBUSER"); }
    private static String pass() { return System.getenv("IRC_TEST_DBPASS"); }
    private static String redis() { return System.getenv("IRC_TEST_REDIS"); }

    private static final class TestClient implements AutoCloseable {
        final LinkedBlockingQueue<S2CMessage> inbox = new LinkedBlockingQueue<>();
        final CountDownLatch disconnected = new CountDownLatch(1);
        final IRCClient client;

        TestClient(int port) throws Exception {
            client = new IRCClient("127.0.0.1", port, inbox::add, _ -> disconnected.countDown());
            client.connect().get(10, TimeUnit.SECONDS);
        }

        <T extends S2CMessage> T next(Class<T> type) throws InterruptedException {
            S2CMessage msg = inbox.poll(10, TimeUnit.SECONDS);
            return assertInstanceOf(type, msg, "Expected " + type.getSimpleName() + " but got " + msg);
        }

        <T extends S2CMessage> T nextMatching(Class<T> type) throws InterruptedException {
            long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(10);
            while (true) {
                long remaining = deadline - System.nanoTime();
                if (remaining <= 0) fail("Timed out waiting for " + type.getSimpleName());
                S2CMessage msg = inbox.poll(remaining, TimeUnit.NANOSECONDS);
                if (msg == null) fail("Timed out waiting for " + type.getSimpleName());
                if (type.isInstance(msg)) return type.cast(msg);
            }
        }

        @Override
        public void close() {
            client.close();
        }
    }

    @Test
    void enforcesRegisterRateLimitOnSixthAttemptWithinIsolatedPrefix() throws Exception {
        String prefix = "test:ratelimit:" + UUID.randomUUID() + ":";
        var transport = IRCServer.transport(System.getenv("IRC_TEST_CERT"), System.getenv("IRC_TEST_KEY"));
        try (var storage = new Storage(url(), user(), pass());
             var sessions = new Sessions(redis(), prefix);
             var sanctions = new Sanctions(url(), user(), pass());
             var handler = new ServerMessageHandler(storage, sessions, sanctions);
             var server = new IRCServer("127.0.0.1", 0, transport, handler)) {
            try {
                for (int i = 0; i < 5; i++) {
                    String name = "rl_" + UUID.randomUUID().toString().replace("-", "").substring(0, 16);
                    try (var c = new TestClient(server.port())) {
                        c.client.register(name, "ValidPass123!", name + "@example.com", "").join();
                        assertEquals(S2CAcceptedMessage.Type.REGISTER, c.next(S2CAcceptedMessage.class).type);
                    }
                }
                String sixth = "rl_" + UUID.randomUUID().toString().replace("-", "").substring(0, 16);
                try (var c = new TestClient(server.port())) {
                    c.client.register(sixth, "ValidPass123!", sixth + "@example.com", "").join();
                    assertEquals(S2CKickMessage.Type.AUTH_RATE_LIMITED, c.next(S2CKickMessage.class).type());
                    assertTrue(c.disconnected.await(5, TimeUnit.SECONDS));
                }
            } finally {
                sessions.deletePrefixedKeys();
            }
        }
    }

    @Test
    void rejectsNewNbspOnlyRegistrationAndAllowsLegacyNbspAccountLogin() throws Exception {
        String prefix = "test:nbsp:" + UUID.randomUUID() + ":";
        var transport = IRCServer.transport(System.getenv("IRC_TEST_CERT"), System.getenv("IRC_TEST_KEY"));
        String nbspPass = "\u00A0".repeat(8);
        try (var storage = new Storage(url(), user(), pass());
             var sessions = new Sessions(redis(), prefix);
             var sanctions = new Sanctions(url(), user(), pass());
             var handler = new ServerMessageHandler(storage, sessions, sanctions);
             var server = new IRCServer("127.0.0.1", 0, transport, handler);
             var client = new TestClient(server.port())) {
            try {
                String legacy = "lg_" + UUID.randomUUID().toString().replace("-", "").substring(0, 16);
                assertTrue(storage.create(legacy, Auth.hash(nbspPass), legacy + "@example.com"));

                // Client-side register rejects all-NBSP password
                assertThrows(Exception.class, () ->
                        client.client.register("new_" + legacy, nbspPass, "a@example.com", "").join());

                // Legacy account with all-NBSP password can still log in and migrate
                client.client.login(legacy, nbspPass).join();
                assertEquals(S2CAcceptedMessage.Type.LOGIN, client.next(S2CAcceptedMessage.class).type);
            } finally {
                sessions.deletePrefixedKeys();
            }
        }
    }

    @Test
    void handlesConcurrentRegistrationAndReplacementSafely() throws Exception {
        String prefix = "test:conc:" + UUID.randomUUID() + ":";
        var transport = IRCServer.transport(System.getenv("IRC_TEST_CERT"), System.getenv("IRC_TEST_KEY"));
        try (var storage = new Storage(url(), user(), pass());
             var sessions = new Sessions(redis(), prefix);
             var sanctions = new Sanctions(url(), user(), pass());
             var handler = new ServerMessageHandler(storage, sessions, sanctions);
             var server = new IRCServer("127.0.0.1", 0, transport, handler)) {
            try {
                String sharedName = "cc_" + UUID.randomUUID().toString().replace("-", "").substring(0, 16);
                String password = "ConcurrentPass123!";
                int racers = 4;
                CountDownLatch start = new CountDownLatch(1);
                List<S2CMessage> outcomes = new CopyOnWriteArrayList<>();

                try (var pool = Executors.newVirtualThreadPerTaskExecutor()) {
                    List<Future<?>> futures = new ArrayList<>();
                    for (int i = 0; i < racers; i++) {
                        futures.add(pool.submit(() -> {
                            try (var c = new TestClient(server.port())) {
                                start.await(5, TimeUnit.SECONDS);
                                c.client.register(sharedName, password, sharedName + "@example.com", "").join();
                                outcomes.add(c.next(S2CMessage.class));
                            }
                            return null;
                        }));
                    }
                    start.countDown();
                    for (Future<?> f : futures) f.get(15, TimeUnit.SECONDS);
                }

                long accepted = outcomes.stream()
                        .filter(m -> m instanceof S2CAcceptedMessage a && a.type == S2CAcceptedMessage.Type.REGISTER)
                        .count();
                long duplicated = outcomes.stream()
                        .filter(m -> m instanceof S2CDeniedMessage d && d.type() == S2CDeniedMessage.Type.REGISTER_DUPLICATED)
                        .count();
                assertEquals(1, accepted, "Exactly one concurrent registration must succeed: " + outcomes);
                assertEquals(racers - 1, duplicated, "All other concurrent registrations must receive DUPLICATED");

                // Concurrent replacement: second login kicks first and keeps new session working.
                try (var first = new TestClient(server.port()); var second = new TestClient(server.port())) {
                    first.client.login(sharedName, password).join();
                    assertEquals(S2CAcceptedMessage.Type.LOGIN, first.next(S2CAcceptedMessage.class).type);

                    second.client.login(sharedName, password).join();
                    assertEquals(S2CAcceptedMessage.Type.LOGIN, second.next(S2CAcceptedMessage.class).type);
                    assertEquals(S2CKickMessage.Type.REPLACED, first.next(S2CKickMessage.class).type());
                    assertTrue(first.disconnected.await(5, TimeUnit.SECONDS));

                    // After old peer cleanup finishes, the new session must still chat successfully.
                    second.client.chat("Player", "still-alive 你好 🌍").join();
                    assertEquals("still-alive 你好 🌍", second.next(S2CChatMessage.class).text);
                }
            } finally {
                sessions.deletePrefixedKeys();
            }
        }
    }

    @Test
    void shutdownWithActiveClientsAndRestartRestoresAccountAdminAndSanctionState() throws Exception {
        String prefix = "test:restart:" + UUID.randomUUID() + ":";
        var transport = IRCServer.transport(System.getenv("IRC_TEST_CERT"), System.getenv("IRC_TEST_KEY"));
        String adminName = "ad_" + UUID.randomUUID().toString().replace("-", "").substring(0, 16);
        String userName = "us_" + UUID.randomUUID().toString().replace("-", "").substring(0, 16);
        String password = "RestartPass123!";
        CountDownLatch clientDisconnectedOnShutdown = new CountDownLatch(1);

        try (var storage = new Storage(url(), user(), pass());
             var sessions = new Sessions(redis(), prefix);
             var sanctions = new Sanctions(url(), user(), pass());
             var handler = new ServerMessageHandler(storage, sessions, sanctions);
             var server = new IRCServer("127.0.0.1", 0, transport, handler)) {
            var activeClient = new IRCClient("127.0.0.1", server.port(), _ -> {}, _ -> clientDisconnectedOnShutdown.countDown());
            try {
                activeClient.connect().get(10, TimeUnit.SECONDS);
                try (var admin = new TestClient(server.port()); var target = new TestClient(server.port())) {
                    admin.client.register(adminName, password, adminName + "@example.com", "").join();
                    assertEquals(S2CAcceptedMessage.Type.REGISTER, admin.next(S2CAcceptedMessage.class).type);
                    target.client.register(userName, password, userName + "@example.com", "").join();
                    assertEquals(S2CAcceptedMessage.Type.REGISTER, target.next(S2CAcceptedMessage.class).type);
                    assertNull(handler.setOperator(adminName, true));
                    assertNull(handler.moderateForConsole(
                            new Moderation(io.github.floatingpointmc.client.irc.common.c2s.C2SModMessage.Type.BAN, userName, 300, "restart-ban")).error());
                }
            } finally {
                // Close server while activeClient is still connected to verify graceful shutdown.
                server.close();
                handler.close();
                assertTrue(clientDisconnectedOnShutdown.await(5, TimeUnit.SECONDS), "Active client must observe server shutdown");
                activeClient.close();
            }
        }

        // Restart fresh server components against the same database and verify persisted state.
        try (var storage = new Storage(url(), user(), pass());
             var sessions = new Sessions(redis(), prefix);
             var sanctions = new Sanctions(url(), user(), pass());
             var handler = new ServerMessageHandler(storage, sessions, sanctions);
             var server = new IRCServer("127.0.0.1", 0, transport, handler)) {
            try {
                try (var admin = new TestClient(server.port()); var banned = new TestClient(server.port())) {
                    admin.client.login(adminName, password).join();
                    assertEquals(S2CAcceptedMessage.Type.LOGIN, admin.next(S2CAcceptedMessage.class).type);
                    admin.client.chat("Admin", "after-restart").join();
                    assertEquals(S2CChatMessage.UserRank.ADMIN, admin.next(S2CChatMessage.class).userRank);

                    banned.client.login(userName, password).join();
                    assertEquals(S2CDeniedMessage.Type.LOGIN_BANNED, banned.nextMatching(S2CDeniedMessage.class).type());
                    assertNull(handler.moderateForConsole(
                            new Moderation(io.github.floatingpointmc.client.irc.common.c2s.C2SModMessage.Type.UNBAN, userName, 0, "")).error());
                    banned.client.login(userName, password).join();
                    assertEquals(S2CAcceptedMessage.Type.LOGIN, banned.nextMatching(S2CAcceptedMessage.class).type);
                }
            } finally {
                sessions.deletePrefixedKeys();
            }
        }
    }
}
