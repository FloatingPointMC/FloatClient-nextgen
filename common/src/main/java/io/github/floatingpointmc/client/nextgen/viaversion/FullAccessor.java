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

import com.viaversion.viaversion.api.connection.UserConnection;
import com.viaversion.viaversion.api.protocol.packet.PacketWrapper;
import com.viaversion.viaversion.api.protocol.version.ProtocolVersion;
import com.viaversion.viaversion.api.type.Types;
import com.viaversion.viaversion.protocols.v1_8to1_9.packet.ServerboundPackets1_8;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import net.minecraft.network.protocol.game.ServerboundPunchPacket;

public abstract class FullAccessor implements ViaVersionSupport {
    @Override
    public boolean isLegacySwing() {
        return getClientVersion().olderThanOrEqualTo(ProtocolVersion.v1_8);
    }

    @Override
    public void sendUsingSwingPacket() {
        if (getClientVersion().olderThan(ProtocolVersion.v26_1)) {
            assert mc.player != null;
            mc.player.connection.send(ServerboundPunchPacket.INSTANCE);
        }
    }

    @Override
    public void sendStopSneaking() {
        UserConnection connection = getUserConnection().get();
        if (connection != null) {
            assert mc.player != null;
            PacketWrapper wrapper = switch (getClientVersion().getVersion()) {
                case 47 -> { // 1.8
                    PacketWrapper packet = PacketWrapper.create(ServerboundPackets1_8.PLAYER_COMMAND, connection);
                    packet.write(Types.VAR_INT, mc.player.getId());
                    packet.write(Types.VAR_INT, 1); // STOP_SNEAKING
                    packet.write(Types.VAR_INT, 0);
                    yield packet;
                }
                default -> null;
            };
            if (wrapper != null) {
                ByteBuf buf = Unpooled.buffer();
                wrapper.writeToBuffer(buf);
                connection.sendRawPacketToServer(buf);
            }
        }
    }

    @Override
    public void sendStartSneaking() {
        UserConnection connection = getUserConnection().get();
        if (connection != null) {
            assert mc.player != null;
            PacketWrapper wrapper = switch (getClientVersion().getVersion()) {
                case 47 -> { // 1.8
                    PacketWrapper packet = PacketWrapper.create(ServerboundPackets1_8.PLAYER_COMMAND, connection);
                    packet.write(Types.VAR_INT, mc.player.getId());
                    packet.write(Types.VAR_INT, 0); // START_SNEAKING
                    packet.write(Types.VAR_INT, 0);
                    yield packet;
                }
                default -> null;
            };
            if (wrapper != null) {
                ByteBuf buf = Unpooled.buffer();
                wrapper.writeToBuffer(buf);
                connection.sendRawPacketToServer(buf);
            }
        }
    }
}
