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

import io.lettuce.core.ClientOptions;
import io.lettuce.core.KeyScanCursor;
import io.lettuce.core.RedisClient;
import io.lettuce.core.RedisURI;
import io.lettuce.core.ScanArgs;
import io.lettuce.core.ScanCursor;
import io.lettuce.core.ScriptOutputType;
import io.lettuce.core.SetArgs;
import io.lettuce.core.SocketOptions;
import io.lettuce.core.TimeoutOptions;
import io.lettuce.core.api.StatefulRedisConnection;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Duration;
import java.util.Base64;

public final class Sessions implements SessionStore {
    private static final Duration TIMEOUT = Duration.ofSeconds(3);
    private static final long TTL_SECONDS = 60;
    private static final long RENEW_THRESHOLD_MILLIS = Duration.ofSeconds(30).toMillis();
    private static final SecureRandom RANDOM = new SecureRandom();
    private static final Base64.Encoder ENCODER = Base64.getUrlEncoder().withoutPadding();
    private static final String VALID = """
            if redis.call('GET', KEYS[1]) ~= ARGV[1] then
                return 0
            end
            local remaining = redis.call('PTTL', KEYS[1])
            if remaining < 0 then
                return 0
            end
            if remaining <= tonumber(ARGV[2]) then
                return redis.call('EXPIRE', KEYS[1], ARGV[3])
            end
            return 1
            """;
    private static final String REVOKE = """
            if redis.call('GET', KEYS[1]) == ARGV[1] then
                return redis.call('DEL', KEYS[1])
            end
            return 0
            """;
    private static final String ALLOW = """
            local count = redis.call('GET', KEYS[1])
            if not count then
                redis.call('SET', KEYS[1], 1, 'EX', ARGV[2])
            elseif tonumber(count) >= tonumber(ARGV[1]) then
                return 0
            else
                redis.call('INCR', KEYS[1])
            end
            return 1
            """;

    private final RedisClient client;
    private final StatefulRedisConnection<String, String> connection;
    private final String keyPrefix;

    public Sessions(String redisUri) {
        this(redisUri, "");
    }

    Sessions(String redisUri, String keyPrefix) {
        this.keyPrefix = keyPrefix == null ? "" : keyPrefix;
        var uri = RedisURI.create(redisUri);
        uri.setTimeout(TIMEOUT);
        client = RedisClient.create(uri);
        try {
            client.setOptions(ClientOptions.builder()
                    .requestQueueSize(1024)
                    .disconnectedBehavior(ClientOptions.DisconnectedBehavior.REJECT_COMMANDS)
                    .socketOptions(SocketOptions.builder().connectTimeout(TIMEOUT).build())
                    .timeoutOptions(TimeoutOptions.enabled(TIMEOUT))
                    .build());
            connection = client.connect();
        } catch (RuntimeException | Error failure) {
            client.shutdown();
            throw failure;
        }
    }

    @Override
    public String issue(long accountId) {
        byte[] bytes = new byte[32];
        RANDOM.nextBytes(bytes);
        String token = ENCODER.encodeToString(bytes);
        String result = connection.sync().set(sessionKey(accountId), digest(token), SetArgs.Builder.ex(TTL_SECONDS));
        if (!"OK".equals(result)) {
            throw new IllegalStateException("Redis did not store the session");
        }
        return token;
    }

    @Override
    public boolean valid(long accountId, String token) {
        if (token == null || token.length() != 43) return false;
        Long valid = connection.sync().eval(VALID, ScriptOutputType.INTEGER, new String[]{sessionKey(accountId)},
                digest(token), Long.toString(RENEW_THRESHOLD_MILLIS), Long.toString(TTL_SECONDS));
        return valid == 1L;
    }

    @Override
    public void revoke(long accountId, String token) {
        if (token != null && token.length() == 43) {
            connection.sync().eval(REVOKE, ScriptOutputType.INTEGER, new String[]{sessionKey(accountId)}, digest(token));
        }
    }

    @Override
    public void invalidate(long accountId) {
        connection.sync().del(sessionKey(accountId));
    }

    @Override
    public boolean allow(String bucket, int max, int seconds) {
        if (bucket == null || bucket.isBlank() || max <= 0 || seconds <= 0) {
            throw new IllegalArgumentException("Expected a nonblank bucket and positive limit and window");
        }
        Long allowed = connection.sync().eval(ALLOW, ScriptOutputType.INTEGER, new String[]{keyPrefix + "irc:rate:" + digest(bucket)},
                Integer.toString(max), Integer.toString(seconds));
        return allowed == 1L;
    }

    void deletePrefixedKeys() {
        if (keyPrefix.isEmpty()) {
            throw new IllegalStateException("Refusing to scan keys without an isolation prefix");
        }
        var sync = connection.sync();
        ScanCursor cursor = ScanCursor.INITIAL;
        ScanArgs args = ScanArgs.Builder.matches(keyPrefix + "*").limit(200);
        do {
            KeyScanCursor<String> page = sync.scan(cursor, args);
            if (!page.getKeys().isEmpty()) {
                sync.del(page.getKeys().toArray(new String[0]));
            }
            cursor = page;
        } while (!cursor.isFinished());
    }

    private String sessionKey(long accountId) {
        return keyPrefix + "irc:session:" + accountId;
    }

    private static String digest(String value) {
        try {
            byte[] hash = MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8));
            return ENCODER.encodeToString(hash);
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException(exception);
        }
    }

    @Override
    public void close() {
        try {
            connection.close();
        } finally {
            client.shutdown();
        }
    }
}
