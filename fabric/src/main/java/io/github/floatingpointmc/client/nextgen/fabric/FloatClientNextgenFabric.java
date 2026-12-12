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

package io.github.floatingpointmc.client.nextgen.fabric;

import io.github.floatingpointmc.client.nextgen.IFloat;
import net.fabricmc.api.ModInitializer;

import io.github.floatingpointmc.client.nextgen.FloatClientNextgen;
//import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.minecraft.client.KeyMapping;
import org.jetbrains.annotations.NotNull;

public final class FloatClientNextgenFabric implements ModInitializer, IFloat {
    @Override
    public void onInitialize() {
        // This code runs as soon as Minecraft is in a mod-load-ready state.
        // However, some things (like resources) may still be uninitialized.
        // Proceed with mild caution.

        // Run our common setup.
        FloatClientNextgen.init(this);
    }

    @Override
    public KeyMapping applyKeyMapping(@NotNull KeyMapping keyMapping) {
        return keyMapping;
        //return KeyMappingHelper.registerKeyMapping(keyMapping);
    }
}
