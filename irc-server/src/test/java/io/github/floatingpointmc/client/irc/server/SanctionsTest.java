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

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;

import java.io.IOException;
import java.util.concurrent.ThreadLocalRandom;

import static org.junit.jupiter.api.Assertions.*;

@EnabledIfEnvironmentVariable(named = "IRC_TEST_DBURL", matches = "jdbc:mariadb://.+")
class SanctionsTest {
    private final long accountId = ThreadLocalRandom.current().nextLong(100, Long.MAX_VALUE / 2);
    private final long operatorId = allocateDistinctId(accountId);

    private static long allocateDistinctId(long excluded) {
        long candidate;
        do {
            candidate = ThreadLocalRandom.current().nextLong(100, Long.MAX_VALUE / 2);
        } while (candidate == excluded);
        return candidate;
    }

    private Sanctions open() {
        return new Sanctions(System.getenv("IRC_TEST_DBURL"), System.getenv("IRC_TEST_DBUSER"),
                System.getenv("IRC_TEST_DBPASS"));
    }

    @Test
    void persistsAndWithdrawsIndependentSanctions() throws IOException {
        try (var sanctions = open()) {
            assertFalse(sanctions.banned(accountId));
            assertFalse(sanctions.banned(operatorId));
            sanctions.apply(accountId, true, 0, "永久", operatorId);
            sanctions.apply(accountId, false, 60, "mute", operatorId);
            assertEquals(new Sanctions.Status(-1, "永久"), sanctions.status(accountId, true));
            assertTrue(sanctions.status(accountId, false).seconds() > 0);
            assertFalse(sanctions.banned(operatorId));
        }
        try (var sanctions = open()) {
            assertEquals(new Sanctions.Status(-1, "永久"), sanctions.status(accountId, true));
            assertEquals("mute", sanctions.status(accountId, false).reason());
            sanctions.revoke(accountId, true, operatorId);
            assertFalse(sanctions.banned(accountId));
            assertTrue(sanctions.muted(accountId));
            sanctions.revoke(accountId, false, operatorId);
            sanctions.revoke(accountId, false, operatorId);
        }
        try (var sanctions = open()) {
            assertFalse(sanctions.banned(accountId));
            assertFalse(sanctions.muted(accountId));
        }
    }

    @Test
    void temporaryMuteExpiresWithWarmCache() throws IOException, InterruptedException {
        try (var sanctions = open()) {
            sanctions.apply(accountId, false, 1, "temporary");
            assertTrue(sanctions.muted(accountId));
            Thread.sleep(1100);
            assertFalse(sanctions.muted(accountId));
            sanctions.apply(accountId, false, 0, "permanent");
            assertEquals(new Sanctions.Status(-1, "permanent"), sanctions.status(accountId, false));
        }
    }

    @Test
    void replacingThenRevokingDoesNotRestorePreviousBan() throws IOException {
        try (var sanctions = open()) {
            sanctions.apply(accountId, true, 0, "first");
            sanctions.apply(accountId, true, 60, "second");
            assertEquals("second", sanctions.status(accountId, true).reason());
            sanctions.revoke(accountId, true);
            assertFalse(sanctions.banned(accountId));
        }
    }
}
