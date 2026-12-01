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

package io.github.floatingpointmc.client.nextgen.util.world;

import io.github.floatingpointmc.client.nextgen.event.impl.client.TickEvent;
import io.github.vlouboos.standaloneevent.api.EventHandler;
import io.github.vlouboos.standaloneevent.api.StandaloneEventAPI;
import lombok.Getter;
import lombok.experimental.UtilityClass;
import lombok.extern.log4j.Log4j2;
import net.minecraft.client.Minecraft;

@Log4j2
@UtilityClass
public class TimerUtil {
    @Getter
    private static float msPerTick;
    private static float timerSpeed;

    static {
        msPerTick = 50;
        timerSpeed = 1;
        StandaloneEventAPI.getApi().register(TimerUtil.class);
    }

    public static void init() {
        log.info("Loaded timer utilities.");
    }

    public static void append(float speed) {
        timerSpeed *= speed;
        msPerTick = 50 / timerSpeed;
    }

    @EventHandler
    public static void onTick(TickEvent event) {
        msPerTick = Minecraft.getInstance().getTickTargetMillis(20);
        timerSpeed = 50 / msPerTick;
    }
}
