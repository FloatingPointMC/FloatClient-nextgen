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

import io.github.floatingpointmc.sanctionmanager.api.credential.Credential;
import io.github.floatingpointmc.sanctionmanager.api.model.Entry;
import io.github.floatingpointmc.sanctionmanager.api.model.EntryType;
import io.github.floatingpointmc.sanctionmanager.api.model.EntryWrapper;
import io.github.floatingpointmc.sanctionmanager.core.SanctionManagerCore;
import io.github.floatingpointmc.sanctionmanager.core.SanctionManagerFactory;
import io.github.floatingpointmc.sanctionmanager.core.config.CoreConfig;
import io.github.floatingpointmc.sanctionmanager.core.config.cache.CacheConfig;
import io.github.floatingpointmc.sanctionmanager.core.config.cache.MemoryCacheConfig;
import io.github.floatingpointmc.sanctionmanager.core.config.storage.DatabaseConfig;
import io.github.floatingpointmc.sanctionmanager.core.config.storage.StorageConfig;

import java.io.IOException;
import java.time.Duration;
import java.util.Date;
import java.util.UUID;

public final class Sanctions implements AutoCloseable {
    private static final String BAN = "irc_ban";
    private static final String MUTE = "irc_mute";
    private final SanctionManagerCore manager;

    public Sanctions(String dbUrl, String dbUser, String dbPass) {
        var storage = StorageConfig.database(DatabaseConfig.of(dbUrl, 4, consumer -> {
            try (var credential = new Credential(dbUser, dbPass.toCharArray())) {
                consumer.accept(credential);
            }
        }));
        var cache = CacheConfig.memory(MemoryCacheConfig.of(4096, 4096));
        manager = SanctionManagerFactory.create(CoreConfig.of(storage, cache))
                .types(EntryType.of(BAN), EntryType.of(MUTE)).initialize();
    }

    @Override
    public void close() throws IOException {
        manager.shutdown();
    }

    public boolean banned(long accountId) {
        return status(accountId, true).seconds() != 0;
    }

    public boolean muted(long accountId) {
        return status(accountId, false).seconds() != 0;
    }

    record Status(long seconds, String reason) {
        static final Status NONE = new Status(0, "");
    }

    synchronized Status status(long accountId, boolean ban) {
        Entry entry = manager.getEntryService().queryLatestActive(new UUID(0, accountId), ban ? BAN : MUTE).orElse(null);
        if (entry == null) return Status.NONE;
        long now = System.currentTimeMillis();
        if (entry.getExecutingTime().getTime() > now) return Status.NONE;
        Date expiry = entry.getExpiryTime();
        if (expiry != null && expiry.getTime() <= now) return Status.NONE;
        long seconds = expiry == null ? -1 : Math.ceilDiv(expiry.getTime() - now, 1000L);
        return new Status(seconds, entry.getReason() == null ? "" : entry.getReason());
    }

    public void apply(long accountId, boolean ban, long seconds, String reason) {
        apply(accountId, ban, seconds, reason, 0);
    }

    synchronized void apply(long accountId, boolean ban, long seconds, String reason, long operatorId) {
        if (seconds < 0 || seconds > 315_360_000 || reason == null || reason.codePointCount(0, reason.length()) > 256) {
            throw new IllegalArgumentException("Invalid sanction duration or reason length");
        }
        var target = new UUID(0, accountId);
        var operator = new UUID(0, operatorId);
        String type = ban ? BAN : MUTE;
        var service = manager.getEntryService();
        var previous = service.queryLatestActive(target, type);
        var entry = manager.getEntryFactory().create(type, target, operator, reason,
                seconds == 0 ? null : Duration.ofSeconds(seconds));
        service.execute(entry);
        previous.ifPresent(old -> withdraw(old, operator, "Replaced"));
    }

    public void revoke(long accountId, boolean ban) {
        revoke(accountId, ban, 0);
    }

    synchronized void revoke(long accountId, boolean ban, long operatorId) {
        var service = manager.getEntryService();
        service.queryLatestActive(new UUID(0, accountId), ban ? BAN : MUTE)
                .ifPresent(entry -> withdraw(entry, new UUID(0, operatorId), "Revoked"));
    }

    private void withdraw(Entry entry, UUID operator, String reason) {
        var wrapper = entry instanceof EntryWrapper wrapped ? wrapped : manager.getEntryFactory().wrap(entry);
        manager.getEntryService().withdraw(wrapper, operator, reason);
    }
}
