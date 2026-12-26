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

import net.minecraft.tags.FluidTags;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

public class EmptyAccessor implements ViaVersionSupport {
    private final String modName;
    private final String modrinthUrl;

    public EmptyAccessor() {
        this("ViaFabricPlus", "https://modrinth.com/mod/viafabricplus");
    }

    public EmptyAccessor(@NotNull String modName, @NotNull String modrinthUrl) {
        this.modName = modName;
        this.modrinthUrl = modrinthUrl;
    }

    @Override
    public boolean hasViaVersion() {
        return false;
    }

    @Override
    public @NotNull String viaModName() {
        return modName;
    }

    @Override
    public @NotNull String viaModrinthUrl() {
        return modrinthUrl;
    }

    @Override
    public boolean isLegacySwing() {
        return false;
    }

    @Override
    public void sendUsingSwingPacket() {
    }

    @Override
    public void sendStopSneaking() {
    }

    @Override
    public void sendStartSneaking() {
    }

    @Override
    public boolean canStartSprinting() {
        assert mc.player != null;
        return !mc.player.isSprinting()
                && mc.player.input.hasForwardImpulse()
                && mc.player.isSprintingPossible(mc.player.getAbilities().flying)
                && !mc.player.isSlowDueToUsingItem()
                && (!mc.player.isFallFlying() || mc.player.isEyeInFluid(FluidTags.SWIMMABLE))
                && (!mc.player.isMovingSlowly() || mc.player.isEyeInFluid(FluidTags.SWIMMABLE));
    }

    @Override
    public boolean shouldStopSprinting() {
        return false;
    }

    @Override
    public @Nullable Vec3 patchStep(@NotNull Entity instance, @NotNull Vec3 movement) {
        return null;
    }
}
