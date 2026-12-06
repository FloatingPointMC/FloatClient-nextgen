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

package io.github.floatingpointmc.client.nextgen.event.impl.player;

import io.github.floatingpointmc.client.nextgen.util.player.PlayerUtil;
import io.github.vlouboos.standaloneevent.api.Event;
import lombok.AllArgsConstructor;
import net.minecraft.client.Minecraft;
import net.minecraft.world.phys.Vec2;
import net.minecraft.world.phys.Vec3;

@AllArgsConstructor
public final class MoveEvent extends Event {
    public Vec3 moveVector;

    public void setSpeed(double moveSpeed) {
        assert Minecraft.getInstance().player != null;
        Vec2 move = PlayerUtil.getPlayerInput();
        moveVector = new Vec3(move.x * moveSpeed, moveVector.y, move.y * moveSpeed);
    }
}
