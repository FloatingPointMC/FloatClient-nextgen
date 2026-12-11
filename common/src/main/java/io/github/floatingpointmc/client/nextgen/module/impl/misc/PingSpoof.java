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

package io.github.floatingpointmc.client.nextgen.module.impl.misc;

import io.github.floatingpointmc.client.nextgen.event.impl.client.PacketReceiveEvent;
import io.github.floatingpointmc.client.nextgen.event.impl.client.TickEvent;
import io.github.floatingpointmc.client.nextgen.module.Category;
import io.github.floatingpointmc.client.nextgen.module.Module;
import io.github.floatingpointmc.client.nextgen.module.argument.impl.Slider;
import io.github.vlouboos.standaloneevent.api.EventHandler;
import it.unimi.dsi.fastutil.Pair;
import net.minecraft.network.protocol.common.ClientboundKeepAlivePacket;

import java.util.ArrayDeque;
import java.util.Objects;

public class PingSpoof extends Module {
    private final Slider delay = new Slider("delay", 500, 100, 5000, 100);
    private final ArrayDeque<Pair<ClientboundKeepAlivePacket, Long>> packets = new ArrayDeque<>();

    public PingSpoof() {
        super("pingspoof", Category.MISC);
        addArguments(delay);
    }

    @Override
    protected void onDisable() {
        assert mc.player != null;
        while (!packets.isEmpty()) {
            packets.poll().key().handle(mc.player.connection);
        }
    }

    @EventHandler
    public void onTick(TickEvent e) {
        if (mc.player == null) {
            packets.clear();
            return;
        }
        if (!packets.isEmpty() && packets.peek().value() >= System.currentTimeMillis()) {
            Objects.requireNonNull(packets.poll()).key().handle(mc.player.connection);
        }
    }

    @EventHandler
    public void onPacketReceive(PacketReceiveEvent event) {
        if (event.packet instanceof ClientboundKeepAlivePacket p) {
            packets.add(Pair.of(p, System.currentTimeMillis() + delay.getValue().longValue()));
            event.canceled = true;
        }
    }
}
