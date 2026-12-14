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

package io.github.floatingpointmc.client.nextgen.util.player;

import io.github.floatingpointmc.client.nextgen.event.impl.client.KeyboardInputEvent;
import io.github.floatingpointmc.client.nextgen.event.impl.client.TickEvent;
import io.github.vlouboos.standaloneevent.api.EventHandler;
import io.github.vlouboos.standaloneevent.api.StandaloneEventAPI;
import lombok.Getter;
import lombok.experimental.UtilityClass;
import lombok.extern.log4j.Log4j2;

@Log4j2
@UtilityClass
public class SprintUtil {
    @Getter
    private static boolean clientSprinting;
    @Getter
    private static boolean stoppingSprinting;

    static {
        StandaloneEventAPI.getApi().register(SprintUtil.class);
    }

    public static void init() {
        log.info("Loaded sprint utilities.");
    }

    public static void trySprinting() {
        clientSprinting = true;
    }

    public static void requestStopSprinting() {
        stoppingSprinting = true;
    }

    @EventHandler(1)
    public static void onTick(TickEvent event) {
        clientSprinting = stoppingSprinting = false;
    }

    @EventHandler(1)
    public static void onKeyboardInput(KeyboardInputEvent e) {
        clientSprinting |= e.keyPresses.sprint();
    }
}
