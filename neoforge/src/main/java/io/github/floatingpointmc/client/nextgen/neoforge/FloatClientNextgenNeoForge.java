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

import com.viaversion.viaversion.api.connection.UserConnection;
import com.viaversion.viaversion.api.protocol.version.ProtocolVersion;
import io.github.floatingpointmc.client.nextgen.FloatClientNextgen;
import io.github.floatingpointmc.client.nextgen.IFloat;
import io.github.floatingpointmc.client.nextgen.viaversion.EmptyAccessor;
import io.github.floatingpointmc.client.nextgen.viaversion.FullAccessor;
import io.github.floatingpointmc.client.nextgen.viaversion.ViaVersionSupport;
import lombok.extern.log4j.Log4j2;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.gui.screens.Screen;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.client.event.lifecycle.ClientStartedEvent;
import net.neoforged.neoforge.common.NeoForge;
import org.jetbrains.annotations.NotNull;

import java.lang.reflect.Method;

@Log4j2
@Mod("floatclient_nextgen")
public final class FloatClientNextgenNeoForge implements IFloat {
    private static final String MOD_NAME = "ViaNeoForgePlus";
    private static final String MODRINTH_URL = "https://modrinth.com/mod/vianeoforgeplus";
    private @NotNull ViaVersionSupport accessor = new EmptyAccessor(MOD_NAME, MODRINTH_URL);

    public FloatClientNextgenNeoForge() {
        NeoForge.EVENT_BUS.register(this);
    }

    @SubscribeEvent
    public void onClientStarted(ClientStartedEvent e) {
        tryDetectViaNeoForgePlus();
        // Run our common setup.
        FloatClientNextgen.init(this);
    }

    private void tryDetectViaNeoForgePlus() {
        try {
            Class<?> vfpClass = Class.forName("com.viaversion.viafabricplus.ViaFabricPlus");
            Method apiMethod = vfpClass.getMethod("api");
            Object api = apiMethod.invoke(null);
            if (api == null) return;
            Method targetMethod = api.getClass().getMethod("targetVersion");
            Method setTargetMethod = api.getClass().getMethod("setTargetVersion", ProtocolVersion.class);
            Method userConnMethod = api.getClass().getMethod("userConnection");
            Class<?> ptClass = Class.forName("com.viaversion.viafabricplus.api.protocoltranslator.ProtocolTranslation");
            ProtocolVersion autoDetect = (ProtocolVersion) ptClass.getField("AUTO_DETECT_VERSION").get(null);
            Method screensMethod = api.getClass().getMethod("screens");
            Object screens = screensMethod.invoke(api);
            Method openSettingsMethod = screens.getClass().getMethod("openSettingsScreen", Screen.class);
            log.info("Found {}.", MOD_NAME);
            accessor = new FullAccessor(
                    () -> {
                        try {
                            return (ProtocolVersion) targetMethod.invoke(api);
                        } catch (ReflectiveOperationException ex) {
                            throw new RuntimeException(ex);
                        }
                    },
                    () -> {
                        try {
                            return (UserConnection) userConnMethod.invoke(api);
                        } catch (ReflectiveOperationException ex) {
                            return null;
                        }
                    },
                    version -> {
                        try {
                            setTargetMethod.invoke(api, version);
                        } catch (ReflectiveOperationException ex) {
                            log.warn("Failed to set {} target version", MOD_NAME, ex);
                        }
                    },
                    () -> autoDetect,
                    parent -> {
                        try {
                            openSettingsMethod.invoke(screens, parent);
                        } catch (ReflectiveOperationException ex) {
                            log.warn("Failed to open {} settings screen", MOD_NAME, ex);
                        }
                    },
                    MOD_NAME,
                    MODRINTH_URL);
        } catch (ReflectiveOperationException | LinkageError ignored) {
        }
    }

    @Override
    public @NotNull KeyMapping applyKeyMapping(@NotNull KeyMapping keyMapping) {
        return keyMapping;
    }

    @Override
    public @NotNull ViaVersionSupport getViaVersionAccessor() {
        return accessor;
    }
}
