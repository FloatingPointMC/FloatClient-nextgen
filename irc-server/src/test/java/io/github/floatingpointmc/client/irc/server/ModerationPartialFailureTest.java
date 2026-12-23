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
import io.github.floatingpointmc.client.irc.common.s2c.S2CKickMessage;
import io.github.floatingpointmc.fpt.protocol.message.impl.S2CMessage;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;

import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;

@EnabledIfEnvironmentVariable(named = "IRC_TEST_DBURL", matches = "jdbc:mariadb://.+")
@EnabledIfEnvironmentVariable(named = "IRC_TEST_REDIS", matches = ".+")
class ModerationPartialFailureTest {
    private static final class FaultySessionStore implements SessionStore {
        private final Sessions delegate;
        private final AtomicBoolean failInvalidate;
        private final AtomicInteger invalidateCalls = new AtomicInteger();

        FaultySessionStore(Sessions delegate, AtomicBoolean failInvalidate) {
            this.delegate = delegate;
            this.failInvalidate = failInvalidate;
        }

        @Override
        public String issue(long accountId) {
            return delegate.issue(accountId);
        }

        @Override
        public boolean valid(long accountId, String token) {
            return delegate.valid(accountId, token);
        }

        @Override
        public void revoke(long accountId, String token) {
            delegate.revoke(accountId, token);
        }

        @Override
        public void invalidate(long accountId) {
            invalidateCalls.incrementAndGet();
            if (failInvalidate.get()) {
                throw new RuntimeException("Simulated Redis outage");
            }
            delegate.invalidate(accountId);
        }

        @Override
        public boolean allow(String bucket, int max, int seconds) {
            return delegate.allow(bucket, max, seconds);
        }

        @Override
        public void close() {
            delegate.close();
        }
    }

    @Test
    void reportsPartialFailureWhenRedisCleanupFailsAndRetriesSafely() throws Exception {
        String url = System.getenv("IRC_TEST_DBURL");
        String user = System.getenv("IRC_TEST_DBUSER");
        String pass = System.getenv("IRC_TEST_DBPASS");
        String redis = System.getenv("IRC_TEST_REDIS");
        String prefix = "test:partial:" + UUID.randomUUID() + ":";
        AtomicBoolean failInvalidate = new AtomicBoolean(true);

        try (var storage = new Storage(url, user, pass);
             var realSessions = new Sessions(redis, prefix);
             var sessions = new FaultySessionStore(realSessions, failInvalidate);
             var sanctions = new Sanctions(url, user, pass);
             var handler = new ServerMessageHandler(storage, sessions, sanctions)) {
            try {
                String targetName = "pf_" + UUID.randomUUID().toString().replace("-", "").substring(0, 16);
                assertTrue(storage.create(targetName, Auth.hash("TestPass123!"), targetName + "@example.com"));
                long accountId = storage.find(targetName).id();
                String oldToken = realSessions.issue(accountId);
                assertTrue(realSessions.valid(accountId, oldToken));

                var outcome = handler.moderateForConsole(
                        new Moderation(C2SModMessage.Type.BAN, targetName, 90, "partial-test"));
                assertNull(outcome.error(), "Committed ban must not be reported as a plain failure");
                assertNotNull(outcome.warning(), "Partial Redis cleanup failure must emit a clear warning");
                assertTrue(outcome.warning().contains("封禁已在数据库生效"), outcome.warning());
                assertTrue(outcome.warning().contains("无需重复封禁"), outcome.warning());
                assertTrue(sanctions.banned(accountId));
                assertEquals(1, sanctions.queryAllForAccount(accountId, true).size());
                assertEquals(1, handler.pendingCleanupCount());

                // Once Redis recovers, retry cleans up the stale lease.
                failInvalidate.set(false);
                handler.retryPendingCleanups();
                assertEquals(0, handler.pendingCleanupCount());
                assertFalse(realSessions.valid(accountId, oldToken), "Stale lease must be invalidated on retry");

                // Unban and re-issue a fresh lease to confirm no late cleanup touches it.
                assertNull(handler.moderateForConsole(
                        new Moderation(C2SModMessage.Type.UNBAN, targetName, 0, "")).error());
                String newToken = realSessions.issue(accountId);
                handler.retryPendingCleanups();
                assertTrue(realSessions.valid(accountId, newToken), "New session must remain valid");
            } finally {
                realSessions.deletePrefixedKeys();
            }
        }
    }

    @Test
    @EnabledIfEnvironmentVariable(named = "IRC_TEST_CERT", matches = ".+")
    @EnabledIfEnvironmentVariable(named = "IRC_TEST_KEY", matches = ".+")
    void lateCleanupAfterUnbanAndReloginDoesNotInvalidateLiveSession() throws Exception {
        String url = System.getenv("IRC_TEST_DBURL");
        String user = System.getenv("IRC_TEST_DBUSER");
        String pass = System.getenv("IRC_TEST_DBPASS");
        String redis = System.getenv("IRC_TEST_REDIS");
        String prefix = "test:partial:e2e:" + UUID.randomUUID() + ":";
        AtomicBoolean failInvalidate = new AtomicBoolean(false);
        var transport = IRCServer.transport(System.getenv("IRC_TEST_CERT"), System.getenv("IRC_TEST_KEY"));

        try (var storage = new Storage(url, user, pass);
             var realSessions = new Sessions(redis, prefix);
             var sessions = new FaultySessionStore(realSessions, failInvalidate);
             var sanctions = new Sanctions(url, user, pass);
             var handler = new ServerMessageHandler(storage, sessions, sanctions);
             var server = new IRCServer("127.0.0.1", 0, transport, handler)) {
            try {
                String targetName = "pe_" + UUID.randomUUID().toString().replace("-", "").substring(0, 16);
                String password = "PartialE2EPass!1";
                LinkedBlockingQueue<S2CMessage> inbox1 = new LinkedBlockingQueue<>();
                CountDownLatch disc1 = new CountDownLatch(1);
                try (IRCClient c1 = new IRCClient("127.0.0.1", server.port(), inbox1::add, _ -> disc1.countDown())) {
                    c1.connect().get(10, TimeUnit.SECONDS);
                    c1.register(targetName, password, targetName + "@example.com", "").join();
                    assertEquals(S2CAcceptedMessage.Type.REGISTER,
                            assertInstanceOf(S2CAcceptedMessage.class, inbox1.poll(10, TimeUnit.SECONDS)).type);
                    c1.login(targetName, password).join();
                    assertEquals(S2CAcceptedMessage.Type.LOGIN,
                            assertInstanceOf(S2CAcceptedMessage.class, inbox1.poll(10, TimeUnit.SECONDS)).type);

                    // Simulate Redis outage during ban cleanup.
                    failInvalidate.set(true);
                    var banOutcome = handler.moderateForConsole(
                            new Moderation(C2SModMessage.Type.BAN, targetName, 90, "redis-down"));
                    assertNull(banOutcome.error());
                    assertNotNull(banOutcome.warning());
                    assertTrue(banOutcome.warning().contains("封禁已在数据库生效"), banOutcome.warning());
                    assertEquals(S2CKickMessage.Type.BANNED,
                            assertInstanceOf(S2CKickMessage.class, inbox1.poll(10, TimeUnit.SECONDS)).type());
                    assertTrue(disc1.await(5, TimeUnit.SECONDS));
                    assertEquals(1, handler.pendingCleanupCount());
                    assertEquals(1, sanctions.queryAllForAccount(storage.find(targetName).id(), true).size());
                }

                // Unban while Redis cleanup is still pending, then let the player log back in.
                assertNull(handler.moderateForConsole(
                        new Moderation(C2SModMessage.Type.UNBAN, targetName, 0, "")).error());

                LinkedBlockingQueue<S2CMessage> inbox2 = new LinkedBlockingQueue<>();
                try (IRCClient c2 = new IRCClient("127.0.0.1", server.port(), inbox2::add, _ -> {})) {
                    c2.connect().get(10, TimeUnit.SECONDS);
                    c2.login(targetName, password).join();
                    assertEquals(S2CAcceptedMessage.Type.LOGIN,
                            assertInstanceOf(S2CAcceptedMessage.class, inbox2.poll(10, TimeUnit.SECONDS)).type);

                    // Redis recovers and delayed cleanup runs; the new session must remain intact.
                    failInvalidate.set(false);
                    handler.retryPendingCleanups();
                    assertEquals(0, handler.pendingCleanupCount());

                    c2.chat("Player", "after-late-cleanup").join();
                    S2CChatMessage chat = assertInstanceOf(S2CChatMessage.class, inbox2.poll(10, TimeUnit.SECONDS));
                    assertEquals("after-late-cleanup", chat.text);
                }
            } finally {
                realSessions.deletePrefixedKeys();
            }
        }
    }
}
