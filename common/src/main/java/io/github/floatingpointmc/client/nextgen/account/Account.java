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

import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.UUID;

public record Account(@NotNull String username, @NotNull String accessToken, @NotNull UUID uuid,
                      @Nullable String refreshToken, boolean offline, long expiresAt) {
    public Account(@NotNull String username, @NotNull String accessToken, @NotNull UUID uuid,
                   @Nullable String refreshToken, boolean offline) {
        this(username, accessToken, uuid, refreshToken, offline, 0);
    }

    public boolean needsRefresh() {
        return !offline && (accessToken.isBlank() || System.currentTimeMillis() >= expiresAt);
    }

    public Account(@NotNull String username, @NotNull String accessToken, @NotNull UUID uuid) {
        this(username, accessToken, uuid, true);
    }

    public Account(@NotNull String username, @NotNull String accessToken, @NotNull UUID uuid, boolean offline) {
        this(username, accessToken, uuid, null, offline);
    }
}
