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

package io.github.floatingpointmc.client.nextgen.account;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.sun.jna.Platform;
import com.sun.jna.platform.win32.Crypt32Util;

import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

public final class AccountCredentials {
    private static final Map<UUID, String> encrypted = new HashMap<>();
    private static final Map<UUID, Account> memoryOnly = new HashMap<>();

    private AccountCredentials() { }

    public static boolean store(Account account) {
        if (account.offline()) return true;
        UUID uuid = account.uuid();
        if (Platform.isWindows()) {
            JsonObject data = new JsonObject();
            data.addProperty("uuid", uuid.toString());
            data.addProperty("username", account.username());
            data.addProperty("accessToken", account.accessToken());
            data.addProperty("refreshToken", account.refreshToken());
            data.addProperty("expiresAt", account.expiresAt());
            try {
                byte[] protectedData = Crypt32Util.cryptProtectData(data.toString().getBytes(StandardCharsets.UTF_8));
                encrypted.put(uuid, Base64.getEncoder().encodeToString(protectedData));
                memoryOnly.remove(uuid);
                return true;
            } catch (RuntimeException | LinkageError ignored) {
                encrypted.remove(uuid);
            }
        }
        memoryOnly.put(uuid, account);
        return false;
    }

    public static Account restore(String username, UUID uuid, boolean offline, JsonObject json) {
        if (offline) return new Account(username, "", uuid);
        Account cached = memoryOnly.get(uuid);
        if (cached != null) return cached;
        Account profile = new Account(username, "", uuid, false);
        if (!json.has("protectedCredentials")) return profile;
        String encoded = json.get("protectedCredentials").getAsString();
        encrypted.put(uuid, encoded);
        if (!Platform.isWindows()) return profile;
        try {
            byte[] bytes = Crypt32Util.cryptUnprotectData(Base64.getDecoder().decode(encoded));
            JsonObject data = JsonParser.parseString(new String(bytes, StandardCharsets.UTF_8)).getAsJsonObject();
            if (!uuid.toString().equals(data.get("uuid").getAsString())) return profile;
            return new Account(data.get("username").getAsString(), data.get("accessToken").getAsString(), uuid,
                    data.get("refreshToken").getAsString(), false, data.get("expiresAt").getAsLong());
        } catch (RuntimeException | LinkageError ignored) {
            return profile;
        }
    }

    public static void write(Account account, JsonObject json) {
        if (!account.offline() && encrypted.containsKey(account.uuid())) {
            json.addProperty("protectedCredentials", encrypted.get(account.uuid()));
        }
    }

    public static void remove(Account account) {
        if (account.offline()) return;
        encrypted.remove(account.uuid());
        memoryOnly.remove(account.uuid());
    }
}
