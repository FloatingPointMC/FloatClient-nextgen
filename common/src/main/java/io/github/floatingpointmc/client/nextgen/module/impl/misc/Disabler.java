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

import io.github.floatingpointmc.client.nextgen.FloatClientNextgen;
import io.github.floatingpointmc.client.nextgen.event.impl.client.PacketReceiveEvent;
import io.github.floatingpointmc.client.nextgen.event.impl.client.PacketSendEvent;
import io.github.floatingpointmc.client.nextgen.event.impl.client.TickEvent;
import io.github.floatingpointmc.client.nextgen.event.impl.client.WorldLoadEvent;
import io.github.floatingpointmc.client.nextgen.event.impl.player.PostMotionEvent;
import io.github.floatingpointmc.client.nextgen.event.impl.player.PreMotionEvent;
import io.github.floatingpointmc.client.nextgen.module.Category;
import io.github.floatingpointmc.client.nextgen.module.Module;
import io.github.floatingpointmc.client.nextgen.module.argument.Argument;
import io.github.floatingpointmc.client.nextgen.module.argument.impl.SelectionList;
import io.github.floatingpointmc.client.nextgen.util.container.Timer;
import io.github.floatingpointmc.client.nextgen.util.player.PlayerUtil;
import io.github.vlouboos.standaloneevent.api.EventHandler;
import it.unimi.dsi.fastutil.Pair;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.TextColor;
import net.minecraft.network.protocol.common.ServerboundKeepAlivePacket;
import net.minecraft.network.protocol.game.ClientboundPlayerPositionPacket;
import net.minecraft.network.protocol.game.ClientboundTeleportEntityPacket;
import net.minecraft.network.protocol.game.ServerboundMovePlayerPacket;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.PositionMoveRotation;
import net.minecraft.world.entity.Relative;
import org.jetbrains.annotations.Nullable;
import org.jspecify.annotations.NonNull;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Set;
import java.util.concurrent.ThreadLocalRandom;

public class Disabler extends Module {
    // hypixel.today - its prior name was `HmXix`
    private final SelectionList mode = new SelectionList("mode", "hypixeltoday", "hypixeltoday") {
        @Override
        public void setValue(@NonNull String value) {
            disabled = true;
            super.setValue(value);
        }
    };
    private final ArrayDeque<Pair<ServerboundKeepAlivePacket, Long>> keepAlivePackets = new ArrayDeque<>();
    private final Timer antiKick = new Timer();
    private boolean lagged;
    private boolean sneaked;
    private int lagCount;
    private boolean disabled;

    public Disabler() {
        super("disabler", Category.MISC);
        addArguments(mode);
    }

    @Override
    public @Nullable Argument<?> getSuffix() {
        return mode;
    }

    @EventHandler
    public void onPreMotion(PreMotionEvent e) {
        if (disabled || mc.isLocalServer()) return;
        switch (mode.getValue()) {
            case "hypixeltoday" -> {
                // Remove it if you want to be lagged any time xD - OK I forgot why I wrote this line long ago
                // Oh I fucking remembered. I sent sneaking before.
                assert mc.player != null;
                if (sneaked) {
                    FloatClientNextgen.client.getViaVersionAccessor().sendStopSneaking();
                    sneaked = false;
                }
            }
        }
    }

    @EventHandler
    public void onPostMotion(PostMotionEvent e) {
        if (disabled || mc.isLocalServer()) return;
        assert mc.player != null;
        switch (mode.getValue()) {
            case "hypixeltoday" -> {
                // Post Keep Alive PingSpoof
                ArrayList<Pair<ServerboundKeepAlivePacket, Long>> toAdd = new ArrayList<>();
                while (!keepAlivePackets.isEmpty()) {
                    Pair<ServerboundKeepAlivePacket, Long> pair = keepAlivePackets.poll();
                    if (System.currentTimeMillis() - pair.value() >= ThreadLocalRandom.current().nextInt(1300, 17000)) {
                        mc.player.connection.getConnection().send(pair.key(), null);
                    } else {
                        toAdd.add(pair);
                    }
                }
                keepAlivePackets.addAll(toAdd);
            }
        }
    }

    @EventHandler
    public void onWorldLoad(WorldLoadEvent e) {
        lagCount = 0;
        disabled = false;
    }

    @EventHandler
    public void onPacketSend(PacketSendEvent e) {
        if (mc.player == null || disabled || mc.isLocalServer()) return;
        switch (mode.getValue()) {
            case "hypixeltoday" -> {
                // PingSpoof
                if (e.packet instanceof ServerboundKeepAlivePacket packet) {
                    keepAlivePackets.add(Pair.of(packet, System.currentTimeMillis()));
                    e.canceled = true;
                } else if (e.packet instanceof ServerboundMovePlayerPacket packet) {
                    if (lagged) {
                        if (packet.hasPosition()) {
                            // Adapt to reduce the lags
                            FloatClientNextgen.client.getViaVersionAccessor().sendStartSneaking();
                            lagged = false;
                            sneaked = true;
                        }
                    } else if (antiKick.isComplete(1500)) {
                        if (lagCount >= 9) {
                            PlayerUtil.addMessage(Component.literal("Set backs relieved.").withColor(TextColor.GREEN));
                        }
                        lagCount = 0;
                    }
                    // Reduce the packet of position
                    if (!packet.hasPosition() && !packet.hasRotation()) {
                        e.canceled = true;
                    }
                    // This causes extreme lags on hypixel.today
                    // else if (packet.hasPosition()) {
                    //     e.packet = new ServerboundMovePlayerPacket.Pos(
                    //             packet.getX(0) + MathUtil.random(-0.01, 0.01),
                    //             packet.getY(0),
                    //             packet.getZ(0) + MathUtil.random(-0.01, 0.01),
                    //             packet.isOnGround(),
                    //             packet.horizontalCollision()
                    //     );
                    // }
                }
            }
        }
    }

    @EventHandler
    public void onPacketReceive(PacketReceiveEvent e) {
        if (mc.player == null || mc.level == null || disabled || mc.isLocalServer()) return;
        switch (mode.getValue()) {
            case "hypixeltoday" -> {
                if (e.packet instanceof ClientboundPlayerPositionPacket packet) {
                    if (mc.player.tickCount < 59) {
                        return;
                    }
                    e.canceled = processLagBack(packet.change(), packet.relatives(), false);
                } else if (e.packet instanceof ClientboundTeleportEntityPacket packet) {
                    if (mc.player.tickCount < 59) {
                        return;
                    }
                    if (packet.id() != mc.player.getId()) return;
                    Entity entity = mc.level.getEntity(packet.id());
                    if (entity == null) return;
                    boolean hasRelative = packet.relatives().contains(Relative.X) || packet.relatives().contains(Relative.Y) || packet.relatives().contains(Relative.Z);
                    boolean interpolate = mc.level.isTickingEntity(entity) || !entity.isLocalInstanceAuthoritative() || hasRelative;
                    e.canceled = processLagBack(packet.change(), packet.relatives(), interpolate);
                }
            }
        }
    }

    @EventHandler
    public void onTick(TickEvent e) {
        if (mc.player == null || mc.level == null || disabled || mc.isLocalServer()) return;
        switch (mode.getValue()) {
            case "hypixeltoday" -> {
                if (lagCount == 0) {
                    antiKick.reset();
                }
            }
        }
    }

    private boolean processLagBack(PositionMoveRotation change, Set<Relative> relatives, boolean interpolate) {
        assert mc.player != null;
        double xDist = change.position().x - mc.player.getX();
        double zDist = change.position().z - mc.player.getZ();
        double yDist = Math.abs(change.position().y - mc.player.getY());
        if (Math.hypot(xDist, zDist) <= 0.3D && yDist <= 0.2D) {
            lagCount++;
            // Avoid being kicked
            if (lagCount >= 9) {
                antiKick.reset();
                if (lagCount == 9) {
                    ClientPacketListener.setValuesFromPositionPacket(change, relatives, mc.player, interpolate);
                    PlayerUtil.addMessage(Component.literal("Linked set back detected, processing Anti-Kick.").withColor(TextColor.RED));
                }
                lagged = true;
                return true;
            }
        }
        return false;
    }
}
