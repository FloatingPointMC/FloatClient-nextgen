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

package io.github.floatingpointmc.client.nextgen.neoforge;

import dev.architectury.registry.client.keymappings.neoforge.KeyMappingRegistryImpl;
import io.github.floatingpointmc.client.nextgen.FloatClientNextgen;
import io.github.floatingpointmc.client.nextgen.IFloat;
import io.github.floatingpointmc.client.nextgen.viaversion.EmptyAccessor;
import io.github.floatingpointmc.client.nextgen.viaversion.ViaVersionSupport;
import net.minecraft.client.KeyMapping;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.client.event.lifecycle.ClientStartedEvent;
import net.neoforged.neoforge.common.NeoForge;
import org.apache.logging.log4j.LogManager;
import org.jetbrains.annotations.NotNull;

@Mod("floatclient_nextgen")
public final class FloatClientNextgenNeoForge implements IFloat {
    private final @NotNull ViaVersionSupport accessor = new EmptyAccessor();

    public FloatClientNextgenNeoForge() {
        NeoForge.EVENT_BUS.register(this);
    }

    @SubscribeEvent
    public void onClientStarted(ClientStartedEvent e) {
        // Run our common setup.
        FloatClientNextgen.init(this);
    }

    @Override
    public @NotNull KeyMapping applyKeyMapping(@NotNull KeyMapping keyMapping) {
        KeyMappingRegistryImpl.register(keyMapping);
        return keyMapping;
    }

    @Override
    public @NotNull ViaVersionSupport getViaVersionAccessor() {
        return accessor;
    }
}
