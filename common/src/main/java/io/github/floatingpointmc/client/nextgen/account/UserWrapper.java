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

import com.mojang.authlib.services.ProfileResult;
import lombok.Getter;
import net.minecraft.client.Minecraft;
import net.minecraft.client.User;
import net.minecraft.util.Util;
import org.jetbrains.annotations.NotNull;

import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;

public class UserWrapper extends User {
    @Getter
    private static @NotNull User holdingUser = new User("", new UUID(0, 0), "", Optional.empty(), Optional.empty());
    @Getter
    private static @NotNull CompletableFuture<ProfileResult> profileFuture = CompletableFuture.completedFuture(null);

    public UserWrapper() {
        super("", new UUID(0, 0), "", Optional.empty(), Optional.empty());
    }

    public static void set(User user) {
        holdingUser = user;
        profileFuture = CompletableFuture.supplyAsync(() -> Minecraft.getInstance().services().sessionService().fetchProfile(holdingUser.getProfileId(), true), Util.nonCriticalIoPool());
    }

    @Override
    public @NotNull String getSessionId() {
        return holdingUser.getSessionId();
    }

    @Override
    public @NotNull UUID getProfileId() {
        return holdingUser.getProfileId();
    }

    @Override
    public @NotNull String getName() {
        return holdingUser.getName();
    }

    @Override
    public @NotNull String getAccessToken() {
        return holdingUser.getAccessToken();
    }

    @Override
    public @NotNull Optional<String> getClientId() {
        return holdingUser.getClientId();
    }

    @Override
    public @NotNull Optional<String> getXuid() {
        return holdingUser.getXuid();
    }
}
