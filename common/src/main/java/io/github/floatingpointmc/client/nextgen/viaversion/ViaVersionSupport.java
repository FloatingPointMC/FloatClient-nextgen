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

package io.github.floatingpointmc.client.nextgen.viaversion;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.List;

public interface ViaVersionSupport {
    @NotNull Minecraft mc = Minecraft.getInstance();

    record ProtocolEntry(String id, String name, int protocol, boolean autoDetect, boolean snapshot) {}

    boolean hasViaVersion();

    default @NotNull String viaModName() {
        return "ViaFabricPlus";
    }

    default @NotNull String viaModrinthUrl() {
        return "https://modrinth.com/mod/viafabricplus";
    }

    default @NotNull String targetVersionId() {
        return "";
    }

    default @NotNull String targetVersionName() {
        return "";
    }

    default @NotNull List<ProtocolEntry> availableVersions() {
        return List.of();
    }

    default void setTargetVersion(@NotNull String id) {
    }

    default boolean supportsNativeSettings() {
        return false;
    }

    default void openNativeSettings(@NotNull Screen parent) {
    }

    boolean isLegacySwing();

    void sendUsingSwingPacket();

    void sendStopSneaking();

    void sendStartSneaking();

    boolean canStartSprinting();

    boolean shouldStopSprinting();

    @Nullable Vec3 patchStep(@NotNull Entity instance, @NotNull Vec3 movement);
}
