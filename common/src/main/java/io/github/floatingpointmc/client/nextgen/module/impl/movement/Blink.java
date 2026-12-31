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

import io.github.floatingpointmc.client.nextgen.event.impl.client.PacketReceiveEvent;
import io.github.floatingpointmc.client.nextgen.event.impl.client.PacketSendEvent;
import io.github.floatingpointmc.client.nextgen.module.Category;
import io.github.floatingpointmc.client.nextgen.module.Module;
import io.github.floatingpointmc.client.nextgen.module.argument.impl.CheckBox;
import io.github.vlouboos.standaloneevent.api.EventHandler;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.*;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayDeque;

public class Blink extends Module {
    private final CheckBox syncSound = new CheckBox("syncsound", true);
    private final ArrayDeque<Packet<?>> packets = new ArrayDeque<>();
    private Vec3 enablingPosition;

    public Blink() {
        super("blink", Category.MOVEMENT);
        addArguments(syncSound);
    }

    @Override
    protected void onEnable() {
        if (mc.player != null) {
            enablingPosition = mc.player.position();
        }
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

    @EventHandler
    public void onPacketReceive(PacketReceiveEvent e) {
        if (mc.player == null || !syncSound.getValue()) return;
        if (e.packet instanceof ClientboundSoundPacket packet) {
            Vec3 original = new Vec3(packet.getX(), packet.getY(), packet.getZ()).add(mc.player.position().subtract(enablingPosition));
            e.packet = new ClientboundSoundPacket(packet.getSound(), packet.getSource(), original.x, original.y, original.z, packet.getVolume(), packet.getPitch(), packet.getSeed());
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
