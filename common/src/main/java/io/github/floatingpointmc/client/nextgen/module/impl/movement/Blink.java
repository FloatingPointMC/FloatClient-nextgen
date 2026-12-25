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

package io.github.floatingpointmc.client.nextgen.module.impl.movement;

import io.github.floatingpointmc.client.nextgen.event.impl.client.PacketSendEvent;
import io.github.floatingpointmc.client.nextgen.module.Category;
import io.github.floatingpointmc.client.nextgen.module.Module;
import io.github.vlouboos.standaloneevent.api.EventHandler;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.*;

import java.util.ArrayDeque;

public class Blink extends Module {
    private final ArrayDeque<Packet<?>> packets = new ArrayDeque<>();

    public Blink() {
        super("blink", Category.MOVEMENT);
    }

    @Override
    protected void onDisable() {
        release();
    }

    @EventHandler
    public void onPacketSend(PacketSendEvent e) {
        if (e.packet instanceof ServerboundMovePlayerPacket
                || e.packet instanceof ServerboundUseItemPacket
                || e.packet instanceof ServerboundPunchPacket
                || e.packet instanceof ServerboundPlayerActionPacket
                || e.packet instanceof ServerboundPlayerInputPacket
                || e.packet instanceof ServerboundAttackPacket
                || e.packet instanceof ServerboundPlayerCommandPacket) {
            packets.add(e.packet);
            e.canceled = true;
        }
    }

    private void release() {
        if (mc.player != null) {
            while (!packets.isEmpty()) {
                mc.player.connection.send(packets.poll());
            }
        }
    }
}
