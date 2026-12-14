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

import com.viaversion.viaversion.api.protocol.version.ProtocolVersion;
import io.github.floatingpointmc.client.nextgen.FloatClientNextgen;
import net.minecraft.client.Minecraft;
import net.minecraft.network.protocol.game.ServerboundPunchPacket;
import net.minecraft.world.InteractionHand;
import org.jetbrains.annotations.NotNull;

public abstract class FullAccessor implements ViaVersionSupport {
    @Override
    public boolean isLegacySwing() {
        return getClientVersion().olderThanOrEqualTo(ProtocolVersion.v1_8);
    }

    @Override
    public void sendUsingSwingPacket() {
        if (getClientVersion().olderThan(ProtocolVersion.v26_1))
            mc.player.connection.send(ServerboundPunchPacket.INSTANCE);
    }
}
