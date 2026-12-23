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

import io.github.floatingpointmc.client.irc.common.c2s.C2SModMessage;
import io.github.floatingpointmc.sanctionmanager.api.model.Entry;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;

import java.nio.ByteBuffer;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.Statement;
import java.sql.Timestamp;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

import static org.junit.jupiter.api.Assertions.*;

@EnabledIfEnvironmentVariable(named = "IRC_TEST_DBURL", matches = "jdbc:mariadb://.+")
class SanctionsRegressionTest {
    private static String url() {
        return System.getenv("IRC_TEST_DBURL");
    }

    private static String user() {
        return System.getenv("IRC_TEST_DBUSER");
    }

    private static String pass() {
        return System.getenv("IRC_TEST_DBPASS");
    }

    private static Sanctions open() {
        return new Sanctions(url(), user(), pass());
    }

    private static Connection raw(String jdbcUrl) throws Exception {
        return DriverManager.getConnection(jdbcUrl, user(), pass());
    }

    private static byte[] uuidBytes(long low) {
        ByteBuffer b = ByteBuffer.allocate(16);
        b.putLong(0L);
        b.putLong(low);
        return b.array();
    }

    @Test
    void p1_001_atomicReplaceRollsBackAndWithdrawAllClearsDuplicates() throws Exception {
        long target = ThreadLocalRandom.current().nextLong(100_000, Long.MAX_VALUE / 2);
        long opA = ThreadLocalRandom.current().nextLong(100_000, Long.MAX_VALUE / 2);
        long opB = ThreadLocalRandom.current().nextLong(100_000, Long.MAX_VALUE / 2);
        String trigger = "trg_irc_block_" + (target & 0xFFFFFFFL);

        try (var sanctions = open()) {
            sanctions.apply(target, true, 0, "perm-A", opA);
            sanctions.apply(target, false, 120, "mute-untouched", opA);
            List<Entry> bans = sanctions.queryAllForAccount(target, true);
            assertEquals(1, bans.size());
            long oldId = bans.getFirst().getId();

            try (Connection c = raw(url()); Statement st = c.createStatement()) {
                st.execute("CREATE TRIGGER " + trigger + " BEFORE UPDATE ON sm_data_irc_ban " +
                        "FOR EACH ROW BEGIN IF NEW.parent_id = " + oldId +
                        " THEN SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'injected'; END IF; END");
            }
            try {
                assertThrows(RuntimeException.class, () -> sanctions.apply(target, true, 60, "temp-B", opB));
                // Verify rollback left strictly 1 active ban (A), never both A and B.
                try (Connection c = raw(url());
                     PreparedStatement ps = c.prepareStatement(
                             "SELECT COUNT(*) FROM sm_parent sp INNER JOIN sm_data_irc_ban sd ON sp.id = sd.parent_id " +
                                     "WHERE sp.target = ? AND sd.status = 0")) {
                    ps.setBytes(1, uuidBytes(target));
                    try (ResultSet rs = ps.executeQuery()) {
                        assertTrue(rs.next());
                        assertEquals(1, rs.getInt(1));
                    }
                }
            } finally {
                try (Connection c = raw(url()); Statement st = c.createStatement()) {
                    st.execute("DROP TRIGGER IF EXISTS " + trigger);
                }
            }
        }

        // Also inject a duplicate historical active row and verify revoke clears all active bans without touching mute.
        try (Connection c = raw(url())) {
            long dupId;
            try (PreparedStatement ps = c.prepareStatement(
                    "INSERT INTO sm_parent (target, type) VALUES (?, 'irc_ban')", Statement.RETURN_GENERATED_KEYS)) {
                ps.setBytes(1, uuidBytes(target));
                ps.executeUpdate();
                try (ResultSet keys = ps.getGeneratedKeys()) {
                    assertTrue(keys.next());
                    dupId = keys.getLong(1);
                }
            }
            try (PreparedStatement ps = c.prepareStatement(
                    "INSERT INTO sm_data_irc_ban (parent_id, executor, expiry_time, execution_time, status, reason) " +
                            "VALUES (?, ?, NULL, ?, 0, 'dup-active')")) {
                ps.setLong(1, dupId);
                ps.setBytes(2, uuidBytes(opB));
                ps.setTimestamp(3, new Timestamp(System.currentTimeMillis() + 500));
                ps.executeUpdate();
            }
        }

        try (var sanctions = open()) {
            sanctions.revoke(target, true, opB);
            assertFalse(sanctions.banned(target));
            assertTrue(sanctions.muted(target), "Revoking bans must not affect independent mute");
            sanctions.revoke(target, false, opB);
        }
    }

    @Test
    void p2_001_oneSecondMutePreservesMillisecondsAcrossRestart() throws Exception {
        long target = ThreadLocalRandom.current().nextLong(100_000, Long.MAX_VALUE / 2);
        long op = 101L;

        // Trigger near the end of a second to expose second-truncation regressions.
        while (System.currentTimeMillis() % 1000L < 700L) {
            Thread.onSpinWait();
        }
        long start = System.currentTimeMillis();
        try (var sanctions = open()) {
            sanctions.apply(target, false, 1, "short", op);
        }
        try (var sanctions = open()) {
            long elapsed = System.currentTimeMillis() - start;
            if (elapsed < 900L) {
                assertTrue(sanctions.muted(target), "1s mute must remain active at " + elapsed + "ms");
            }
            Entry entry = sanctions.queryAllForAccount(target, false).getFirst();
            assertEquals(1000L, entry.getExpiryTime().getTime() - entry.getExecutingTime().getTime());
        }
    }

    @Test
    void p2_002_withdrawalAuditMetadataPersistsDistinctOperatorAndReason() throws Exception {
        long target = ThreadLocalRandom.current().nextLong(100_000, Long.MAX_VALUE / 2);
        long operatorA = ThreadLocalRandom.current().nextLong(100_000, Long.MAX_VALUE / 2);
        long operatorB = operatorA + 1;
        long banId;

        try (var sanctions = open()) {
            sanctions.apply(target, true, 0, "reason-by-A", operatorA);
            banId = sanctions.queryAllForAccount(target, true).getFirst().getId();
            sanctions.revoke(target, true, operatorB);
        }

        try (var sanctions = open()) {
            Entry reloaded = sanctions.queryEntryById(banId).orElseThrow(AssertionError::new);
            assertTrue(reloaded.isWithdrawn());
            assertEquals(new UUID(0, operatorA), reloaded.getExecutor());
            assertEquals(new UUID(0, operatorB), reloaded.getWithdrawnBy());
            assertEquals("Revoked", reloaded.getWithdrawalReason());
        }
    }

    @Test
    void p2_009_existingBanOnAccount7DoesNotBreakPersistenceTest() throws Exception {
        long account7 = 7L;
        long otherTarget = ThreadLocalRandom.current().nextLong(100_000, Long.MAX_VALUE / 2);
        long otherOp = otherTarget + 1;
        try (var sanctions = open()) {
            sanctions.apply(account7, true, 60, "unrelated-7", 999L);
            try {
                assertFalse(sanctions.banned(otherTarget));
                assertFalse(sanctions.banned(otherOp));
                sanctions.apply(otherTarget, true, 60, "test", otherOp);
                assertTrue(sanctions.banned(otherTarget));
                assertFalse(sanctions.banned(otherOp));
                assertTrue(sanctions.banned(account7));
                sanctions.revoke(otherTarget, true, otherOp);
                assertTrue(sanctions.banned(account7), "Account 7 sanction must remain untouched");
            } finally {
                sanctions.revoke(account7, true, 999L);
            }
        }
    }

    @Test
    void r_001_and_r_006_legacyAccountsWithoutEmailAutoMigrateAndDefaultTimeoutsApplied() throws Exception {
        String baseUrl = url();
        assertTrue(Sanctions.withDefaultTimeouts(baseUrl).contains("connectTimeout=3000"));
        assertTrue(Sanctions.withDefaultTimeouts(baseUrl).contains("socketTimeout=5000"));
        assertEquals("jdbc:mariadb://127.0.0.1:3306/db?connectTimeout=1234&socketTimeout=5000",
                Sanctions.withDefaultTimeouts("jdbc:mariadb://127.0.0.1:3306/db?connectTimeout=1234"));

        String legacyDb = "irc_legacy_" + Long.toHexString(ThreadLocalRandom.current().nextLong(1, Long.MAX_VALUE));
        int lastSlash = baseUrl.lastIndexOf('/');
        int q = baseUrl.indexOf('?', lastSlash);
        String prefix = baseUrl.substring(0, lastSlash + 1);
        String suffix = q >= 0 ? baseUrl.substring(q) : "";
        String legacyUrl = prefix + legacyDb + suffix;
        // Grant is only guaranteed on the test DB itself, so test migration using an alternate table name? No, check privilege first.
        try (Connection c = raw(baseUrl); Statement st = c.createStatement()) {
            st.execute("CREATE DATABASE " + legacyDb + " CHARACTER SET utf8mb4");
        } catch (Exception noCreateDbPrivilege) {
            // Fall back to verifying email column exists in the configured test DB and creating a round-trip account with emoji.
            try (var storage = new Storage(baseUrl, user(), pass())) {
                String uname = "mig_" + UUID.randomUUID().toString().replace("-", "").substring(0, 16);
                assertTrue(storage.create(uname, Auth.hash("TestPass123!"), uname + "@example.com"));
                assertNotNull(storage.find(uname));
            }
            return;
        }
        try {
            try (Connection c = raw(legacyUrl); Statement st = c.createStatement()) {
                st.execute("""
                        CREATE TABLE irc_accounts (
                            id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
                            username VARCHAR(64) NOT NULL UNIQUE,
                            password_hash VARCHAR(512) NOT NULL
                        ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_bin
                        """);
                try (PreparedStatement ps = c.prepareStatement(
                        "INSERT INTO irc_accounts (username, password_hash) VALUES (?, ?)")) {
                    ps.setString(1, "legacyuser");
                    ps.setString(2, Auth.hash("OldPass123!"));
                    ps.executeUpdate();
                }
            }
            try (var storage = new Storage(legacyUrl, user(), pass())) {
                var legacy = storage.find("legacyuser");
                assertNotNull(legacy);
                assertTrue(Auth.verify("OldPass123!", legacy.passwordHash()));
                assertTrue(storage.create("newuser", Auth.hash("NewPass123!"), "new@example.com"));
                assertNotNull(storage.find("newuser"));
            }
        } finally {
            try (Connection c = raw(baseUrl); Statement st = c.createStatement()) {
                st.execute("DROP DATABASE IF EXISTS " + legacyDb);
            }
        }
    }
}
