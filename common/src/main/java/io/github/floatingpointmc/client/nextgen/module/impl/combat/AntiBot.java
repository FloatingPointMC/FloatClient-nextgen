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

package io.github.floatingpointmc.client.nextgen.module.impl.combat;

import io.github.floatingpointmc.client.nextgen.event.impl.client.PacketReceiveEvent;
import io.github.floatingpointmc.client.nextgen.event.impl.player.PlayerTickedEvent;
import io.github.floatingpointmc.client.nextgen.module.Category;
import io.github.floatingpointmc.client.nextgen.module.Module;
import io.github.floatingpointmc.client.nextgen.module.argument.Argument;
import io.github.floatingpointmc.client.nextgen.module.argument.impl.SelectionList;
import io.github.vlouboos.standaloneevent.api.EventHandler;
import net.minecraft.network.protocol.game.*;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import org.jetbrains.annotations.Nullable;

import java.util.*;

public class AntiBot extends Module {
    // Yes, 2k27 still watchdog!
    private static final SelectionList mode = new SelectionList("mode", "watchdog", "watchdog", "matrix");
    private final List<UUID> duplicate = new ArrayList<>();
    private final Map<Integer, Float> lastDamageVl = new HashMap<>();
    private final Map<Integer, Integer> lastDamage = new HashMap<>();
    private List<Player> tabList;

    public AntiBot() {
        super("antibot", Category.COMBAT);
        addArguments(mode);
    }

    @Override
    public @Nullable Argument<?> getSuffix() {
        return mode;
    }

    @EventHandler
    public void onTicked(PlayerTickedEvent event) {
        assert mc.level != null && mc.player != null;
        if (mc.hasSingleplayerServer()) return;
        tabList = getTabPlayerList();
        for (Entity entity : mc.level.entitiesForRendering()) {
            if (entity == mc.player) continue;
            if (entity instanceof Player player) {
                if (isBot(player))
                    mc.level.removeEntity(player.getId(), Entity.RemovalReason.UNLOADED_WITH_PLAYER);
            }
        }
    }

    @EventHandler
    public void onPacketReceive(PacketReceiveEvent e) {
        assert mc.level != null;
        if (mode.isCurrent("matrix")) {
            if (e.packet instanceof ClientboundPlayerInfoUpdatePacket packet) {
                packet.newEntries().forEach(entry -> {
                    if (entry.profile() == null) return;
                    if (mc.level.players().stream().anyMatch(entityPlayer -> Objects.equals(entityPlayer.nameAndId().name(), entry.profile().name())) ||
                            tabList.stream().anyMatch(entity -> Objects.equals(entity.nameAndId().name(), entry.profile().name()))) {
                        duplicate.add(entry.profile().id());
                    }
                });
            } else if (e.packet instanceof ClientboundEntityEventPacket eventPacket && eventPacket.getEventId() == 2) {
                processMatrixVL(eventPacket.getEntity(mc.level));
            } else if (e.packet instanceof ClientboundHurtAnimationPacket hurtPacket) {
                processMatrixVL(mc.level.getEntity(hurtPacket.id()));
            }
        }
    }

    public boolean isBot(Player player) {
        return switch (mode.getValue()) {
            case "watchdog" -> player.getSharedFlag(5) &&
                    player.tickCount >= 105 &&
                    tabList != null && !tabList.contains(player);
            case "matrix" ->
                    lastDamageVl.getOrDefault(player.getId(), 0f) > 0 || duplicate.contains(player.getUUID());
            default -> throw new IllegalArgumentException("Won't happen");
        };
    }

    private void processMatrixVL(Entity entity) {
        if (entity instanceof Player player) {
            lastDamageVl.put(player.getId(), lastDamageVl.getOrDefault(player.getId(), 0f) + player.tickCount - lastDamage.getOrDefault(player.getId(), 0) <= 4 ? 1.0f : -0.5f);
            lastDamage.put(player.getId(), player.tickCount);
        }
    }

    private List<Player> getTabPlayerList() {
        assert mc.player != null && mc.level != null;
        return mc.player.connection.getOnlinePlayerIds().stream().map(mc.level::getEntity).map(Player.class::cast).toList();
    }

    public static boolean shouldNotAttack(Player player) {
        switch (mode.getValue()) {
            case "watchdog" -> {
                String name = player.nameAndId().name();
                return name.contains("\2478[NPC] ");
            }
        }
        return false;
    }
}
