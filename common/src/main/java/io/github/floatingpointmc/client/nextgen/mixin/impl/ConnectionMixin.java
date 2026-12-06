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

package io.github.floatingpointmc.client.nextgen.mixin.impl;

import io.github.floatingpointmc.client.nextgen.event.impl.client.PacketReceiveEvent;
import io.github.floatingpointmc.client.nextgen.event.impl.client.PacketSendEvent;
import io.github.vlouboos.standaloneevent.api.StandaloneEventAPI;
import io.netty.channel.ChannelFutureListener;
import net.minecraft.network.Connection;
import net.minecraft.network.PacketListener;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientboundBundlePacket;
import net.minecraft.server.RunningOnDifferentThreadException;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin(Connection.class)
public class ConnectionMixin {
    @Shadow
    private static <T extends PacketListener> void genericsFtw(Packet<T> packet, PacketListener listener) {
        throw new UnsupportedOperationException("Implemented via mixin");
    }

    @Redirect(method = "send(Lnet/minecraft/network/protocol/Packet;)V", at = @At(value = "INVOKE", target = "Lnet/minecraft/network/Connection;send(Lnet/minecraft/network/protocol/Packet;Lio/netty/channel/ChannelFutureListener;)V"))
    private void onSend(Connection instance, Packet<?> packet, @Nullable ChannelFutureListener listener) {
        PacketSendEvent e = new PacketSendEvent(packet);
        StandaloneEventAPI.getApi().call(e);
        if (e.canceled) return;
        instance.send(e.packet, null);
    }

    @SuppressWarnings("unchecked")
    @Redirect(method = "genericsFtw", at = @At(value = "INVOKE", target = "Lnet/minecraft/network/protocol/Packet;handle(Lnet/minecraft/network/PacketListener;)V"))
    private static <T extends PacketListener> void onGenericsFtw(Packet<T> packet, T listener) {
        if (packet instanceof ClientboundBundlePacket p) {
            for (Packet<?> packetInBundle : p.subPackets()) {
                try {
                    genericsFtw(packetInBundle, listener);
                } catch (RunningOnDifferentThreadException ignored) {
                }
            }
            return;
        }

        PacketReceiveEvent e = new PacketReceiveEvent(packet);
        StandaloneEventAPI.getApi().call(e);
        if (e.canceled) return;
        ((Packet<T>) e.packet).handle(listener);
    }
}
