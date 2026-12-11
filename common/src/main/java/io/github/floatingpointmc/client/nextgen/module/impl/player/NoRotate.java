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

package io.github.floatingpointmc.client.nextgen.module.impl.player;

import io.github.floatingpointmc.client.nextgen.event.impl.client.PacketReceiveEvent;
import io.github.floatingpointmc.client.nextgen.module.Category;
import io.github.floatingpointmc.client.nextgen.module.Module;
import io.github.vlouboos.standaloneevent.api.EventHandler;
import net.minecraft.network.protocol.game.ClientboundPlayerPositionPacket;
import net.minecraft.network.protocol.game.ClientboundPlayerRotationPacket;
import net.minecraft.network.protocol.game.ServerboundMovePlayerPacket;
import net.minecraft.world.entity.PositionMoveRotation;
import net.minecraft.world.entity.Relative;

import java.util.Set;

public class NoRotate extends Module {
    public static boolean disabled = true;

    public NoRotate() {
        super("norotate", Category.PLAYER);
    }

    @Override
    protected void onEnable() {
        disabled = false;
    }

    @Override
    protected void onDisable() {
        disabled = true;
    }

    @EventHandler
    public void onPacketReceive(PacketReceiveEvent event) {
        if (mc.player == null) return;
        if (event.packet instanceof ClientboundPlayerRotationPacket packet) {
            mc.player.connection.send(new ServerboundMovePlayerPacket.Rot(packet.yRot(), packet.xRot(), false, false));
            event.canceled = true;
        }
    }
}
